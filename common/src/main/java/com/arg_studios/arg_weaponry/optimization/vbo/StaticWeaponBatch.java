package com.arg_studios.arg_weaponry.optimization.vbo;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.optimization.RenderOptimization;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Draws a weapon that is not animated - on the ground, in an item frame, on a shelf, in another player's hand - as one
 * baked buffer per render type, shared by every identical copy in the world.
 *
 * <h2>Why this is possible</h2>
 * <p>A weapon drawn statically uses only the authored transform of each bone (see {@code WeaponRenderer#submitStatic}), so
 * every part sits in the same place relative to the weapon every frame and for every copy. The first time a weapon in a given
 * state (model, installed attachments, visible parts) is drawn, its parts are transformed into the weapon's own space and
 * written into one GPU buffer per render type - the "bake". From then on that weapon, and every other copy in the same state,
 * is one draw per render type (normally one) instead of one per part. This is what the TacZ mesh loader achieved by batching
 * the draws of many identical guns.</p>
 *
 * <h2>How a weapon's state is recognised</h2>
 * <p>While {@code WeaponRenderer#submitStatic} runs, the meshes it submits are recorded instead of drawn (only those the GPU
 * path can draw; any other part is drawn normally at once). Afterwards the bakes with the same meshes and render types, in
 * the same order, are looked up, and one whose parts sit at the same transforms relative to the weapon - within
 * {@link StaticWeaponState#TOLERANCE}, so float rounding that depends on the weapon's position in the world never splits one state
 * into many - is reused. The renderer's own traversal decides
 * what is visible, so attachments, hidden parts and ammunition-dependent parts are always exactly what it submitted: a
 * different state simply makes a different bake.</p>
 *
 * <h2>Lifetime</h2>
 * <p>A bake not used for {@link #UNUSED_RELEASE_NANOS} is released, so a resource reload or a weapon that left the world does
 * not keep GPU memory. A bake used this frame is never released this frame.</p>
 *
 * <h2>With a shader pack (test setting)</h2>
 * <p>While an Iris shader pack is in use, a bake is written for vanilla's own entity pipeline instead of this mod's twin:
 * in the vertex layout that pipeline reports (Iris' extended entity layout, whose extra values Iris' own vertex writer fills
 * in), as quads, with colour, overlay and light in the vertices. Iris then draws it with the pack's entity program into its
 * own buffers, like any vanilla entity. Two things the own shader computes per draw are therefore part of such a bake: the
 * light (a bake per light value) and the weapon's orientation in the normals, because the pack applies only the camera's
 * rotation to them - a bake is reused within {@link StaticWeaponState#ORIENTATION_TOLERANCE_DEGREES} of the orientation (the
 * weapon's normal matrix, scale included) it was written for, a new one is written with its heading snapped to a grid ({@link StaticWeaponState#snapHeading}), so a weapon
 * spinning on the ground needs 24 for a full turn, and one weapon state keeps at most {@link #MAX_SHADER_PACK_VARIANTS}.</p>
 *
 * <p>Render thread only.</p>
 */
public final class StaticWeaponBatch {

    /** A bake unused for this long is released. */
    static final long UNUSED_RELEASE_NANOS = 30_000_000_000L;

    /** [shader pack] The most bakes kept for one weapon state (orientations and light values together). */
    static final int MAX_SHADER_PACK_VARIANTS = 32;

    /**
     * The most bakes kept for one weapon state when its parts' transforms never change (the own-shader case). One bake
     * is the normal case, and a second only exists when two copies of the same weapon disagree by more than
     * {@link StaticWeaponState#TOLERANCE}; the cap keeps a state that somehow keeps drifting from piling up bakes and
     * their GPU buffers - the weapon is then drawn the normal way for the frames that would have added one.
     */
    static final int MAX_OWN_SHADER_VARIANTS = 4;

    /** Render types whose "no GPU pipeline for this part" line has already been logged, bit per mode. */
    private static final Map<RenderPipeline, Integer> REPORTED_REJECTS = new java.util.IdentityHashMap<>();

    /** [shader pack] A bake not drawn for this long may be replaced when a state has its maximum of bakes. */
    private static final long REPLACEABLE_AFTER_NANOS = 1_000_000_000L;

    /** How often unused bakes are looked for. */
    private static final long SWEEP_INTERVAL_NANOS = 5_000_000_000L;


    /** Returned when nothing is batched; closing it does nothing. */
    private static final Batch NONE = () -> {
    };

    /** Bakes by the identities of their parts; a list because two states may share parts but not their placement. */
    private static final Map<Key, List<Bake>> BAKES = new HashMap<>();
    private static Capture active;
    private static long lastSweep;

    private StaticWeaponBatch() {
    }

    /** What {@code WeaponRenderer#submitStatic} holds while it runs; closing it draws the weapon. */
    @FunctionalInterface
    public interface Batch extends AutoCloseable {
        @Override
        void close();
    }

    /**
     * Starts recording one static weapon.
     *
     * @param poseStack the pose stack, positioned at the weapon (the display-context transform already applied)
     * @param collector the collector the weapon is submitted to
     * @return the batch to close when the weapon has been submitted; a no-op batch when the weapon is drawn normally
     */
    public static Batch begin(PoseStack poseStack, OrderedSubmitNodeCollector collector) {
        VboDiagnostics.tick();
        WeaponVbo.Mode mode = WeaponVbo.mode();
        if (active != null || mode == WeaponVbo.Mode.OFF) {
            // Nested weapons belong to the outer one's bake; anything else is drawn normally.
            VboDiagnostics.notBatched++;
            return NONE;
        }
        SubmitNodeCollection target = resolve(collector);
        if (target == null || poseStack == null) {
            return NONE;
        }
        Capture capture = new Capture(poseStack.last().copy(), target, collector, mode == WeaponVbo.Mode.SHADER_PACK);
        active = capture;
        return capture;
    }

    /**
     * Records a mesh of the weapon being batched, when it can be baked.
     *
     * @return {@code true} when the mesh was recorded and must not be submitted again
     */
    static boolean record(BoneMesh mesh, PoseStack poseStack, OrderedSubmitNodeCollector collector, RenderType renderType,
                          int lightCoords, int[] cornerOrder) {
        Capture capture = active;
        if (capture == null || resolve(collector) != capture.target) {
            return false;
        }
        // [shader pack] The render type's own (vanilla) pipeline, which Iris replaces; otherwise this mod's twin of it.
        RenderPipeline pipeline = capture.shaderPack
                ? (VboPipelines.drawsWithShaderPack(renderType.pipeline()) ? renderType.pipeline() : null)
                : VboPipelines.twinOf(renderType.pipeline());
        if (pipeline == null) {
            // Reported once per render type and mode. The guard is an identity lookup, so a part that keeps being
            // rejected (a glowing part, a flash, a render type another mod swapped in) costs no string building per frame.
            int mode = capture.shaderPack ? 2 : 1;
            Integer reported = REPORTED_REJECTS.get(renderType.pipeline());
            if (reported == null || (reported & mode) == 0) {
                REPORTED_REJECTS.put(renderType.pipeline(), (reported == null ? 0 : reported) | mode);
                VboDiagnostics.once("reject:" + capture.shaderPack + ":" + renderType.pipeline().getLocation(),
                        "a part of a static weapon is drawn the normal way ({} path): its render type {} uses the pipeline {}",
                        capture.shaderPack ? "shader-pack" : "own-shader", renderType,
                        renderType.pipeline().getLocation());
            }
            return false;
        }
        if (capture.records.isEmpty()) {
            capture.lightCoords = lightCoords;
            capture.cornerOrder = cornerOrder;
        }
        capture.records.add(new Record(mesh, renderType, pipeline, poseStack.last().copy(), lightCoords));
        return true;
    }

    /** @return the batch currently recording, or {@code null} */
    static boolean isRecording() {
        return active != null;
    }

    private static void finish(Capture capture) {
        if (active == capture) {
            active = null;
        }
        if (capture.records.isEmpty()) {
            return;
        }
        try {
            Bake bake = bakeFor(capture);
            if (bake == null) {
                VboDiagnostics.drawnOnCpu++;
                submitOnCpu(capture);
                return;
            }
            if (capture.shaderPack) {
                VboDiagnostics.batchedShaderPack++;
            } else {
                VboDiagnostics.batchedOwnShader++;
            }
            for (Part part : bake.parts) {
                capture.target.solid.submit(new WeaponVboSubmit(capture.root, part.renderType, part.pipeline, null,
                        part.mesh, capture.lightCoords, bake.format));
            }
            sweep(bake.lastUsed);
        } catch (RuntimeException | LinkageError failure) {
            WeaponVbo.fail("baking a weapon", failure);
            submitOnCpu(capture);
        }
    }

    /** @return the bake for the recorded weapon, made now if this state was never seen; {@code null} if it cannot be */
    private static Bake bakeFor(Capture capture) {
        Matrix4f rootInverse = new Matrix4f(capture.root.pose()).invert();
        if (!rootInverse.isFinite()) {
            return null;
        }
        int count = capture.records.size();
        Object[] identities = new Object[count * 2];
        float[] relativeValues = new float[count * 16];
        // The state key is worked out in double precision and the per-part matrices are only built when a bake really is
        // written, so the frames that reuse a bake allocate no matrix at all (see StaticWeaponState#relative).
        float[] rootInverseValues = rootInverse.get(new float[16]);
        float[] partPose = new float[16];
        for (int i = 0; i < count; i++) {
            Record record = capture.records.get(i);
            StaticWeaponState.relative(rootInverseValues, record.pose.pose().get(partPose), relativeValues, i * 16);
            identities[i * 2] = record.mesh;
            identities[i * 2 + 1] = record.renderType;
        }
        if (!StaticWeaponState.allFinite(relativeValues)) {
            return null;
        }
        float[] orientation = null;
        VertexFormat format = null;
        if (capture.shaderPack) {
            float[] normal = new float[9];
            capture.root.normal().get(normal);
            orientation = StaticWeaponState.orientation(normal);
            format = capture.records.getFirst().pipeline.getVertexFormatBinding(0);
            if (orientation == null || format == null) {
                return null;
            }
            // Iris' own layout means Iris draws the bake with the pack's program; Iris 1.12+ turns its normals by the draw's
            // model-view matrix, which carries the weapon's pose, so the normals stay in the weapon's space and one bake
            // serves every orientation. Vanilla's layout (no pack program, e.g. outside the world) or Iris 1.11 need the
            // weapon's orientation in the normals, as the normal path writes them.
            if (!format.equals(DefaultVertexFormat.ENTITY) && WeaponVbo.irisNormalsFromDrawMatrix()) {
                orientation = StaticWeaponState.NO_ORIENTATION;
            }
        }
        Key key = new Key(identities);
        List<Bake> variants = BAKES.computeIfAbsent(key, ignored -> new ArrayList<>(1));
        Bake bake = null;
        Bake nearest = null;
        float nearestCos = -2.0F;
        int packVariants = 0;
        for (Bake variant : variants) {
            if (variant.shaderPack != capture.shaderPack || !StaticWeaponState.same(variant.relative, relativeValues)) {
                continue;
            }
            if (!capture.shaderPack) {
                bake = variant;
                break;
            }
            packVariants++;
            if (variant.light != capture.lightCoords || !variant.format.equals(format)) {
                continue;
            }
            float cos = StaticWeaponState.similarity(variant.orientation, orientation);
            if (cos > nearestCos) {
                nearestCos = cos;
                nearest = variant;
            }
        }
        if (bake == null && capture.shaderPack) {
            if (nearest != null && StaticWeaponState.closeOrientation(nearest.orientation, orientation)) {
                bake = nearest;
            } else if (packVariants >= MAX_SHADER_PACK_VARIANTS) {
                if (!replaceOldest(variants, System.nanoTime())) {
                    if (nearest != null && nearestCos > 0.0F) {
                        // Every slot is in use right now: the closest orientation, slightly off, rather than no batching.
                        bake = nearest;
                    } else {
                        return null;
                    }
                }
            }
        } else if (bake == null && variants.size() >= MAX_OWN_SHADER_VARIANTS) {
            // An own-shader state whose parts keep disagreeing with every bake it already has: release the oldest idle
            // one, or draw this weapon the normal way this frame rather than keeping another GPU buffer alive.
            if (!replaceOldest(variants, System.nanoTime())) {
                return null;
            }
        }
        if (bake == null) {
            // [shader pack] The first bake of a state (per light) is written for its exact orientation - an item frame or
            // the inventory then shades exactly as before. Only once the orientation has moved on (a weapon spinning on the
            // ground, one in another player's hand) are new bakes snapped to the heading grid, which bounds their number.
            bake = capture.shaderPack
                    ? buildForShaderPack(capture, relativeValues,
                    nearest == null ? orientation : StaticWeaponState.snapHeading(orientation), format)
                    : build(capture, relativeValues);
            if (bake == null) {
                return null;
            }
            variants.add(bake);
        }
        bake.lastUsed = System.nanoTime();
        return bake;
    }

    /**
     * Releases the oldest bake of one state that has been idle long enough to be replaced.
     *
     * @param variants the bakes of that state, at its cap
     * @param now      the current time
     * @return whether one was released, so a new bake may take its place
     */
    private static boolean replaceOldest(List<Bake> variants, long now) {
        long[] lastUsed = new long[variants.size()];
        for (int i = 0; i < lastUsed.length; i++) {
            lastUsed[i] = variants.get(i).lastUsed;
        }
        int index = StaticWeaponState.leastRecentReplaceable(lastUsed, now, REPLACEABLE_AFTER_NANOS);
        if (index < 0) {
            return false;
        }
        variants.remove(index).close();
        return true;
    }

    /** Writes the recorded meshes, transformed into the weapon's space, into one buffer per render type. */
    private static Bake build(Capture capture, float[] relativeValues) {
        List<Part> parts = new ArrayList<>();
        List<RenderType> order = new ArrayList<>();
        for (Record record : capture.records) {
            if (!containsIdentity(order, record.renderType)) {
                order.add(record.renderType);
            }
        }
        Matrix4f relative = new Matrix4f();
        for (RenderType renderType : order) {
            int vertices = 0;
            RenderPipeline pipeline = null;
            for (Record record : capture.records) {
                if (record.renderType == renderType) {
                    vertices += VboVertexData.vertexCount(record.mesh);
                    pipeline = record.pipeline;
                }
            }
            if (vertices == 0) {
                continue;
            }
            ByteBuffer data = ByteBuffer.allocate(vertices * VboVertexData.STRIDE).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < capture.records.size(); i++) {
                Record record = capture.records.get(i);
                if (record.renderType == renderType) {
                    relative.set(relativeValues, i * 16);
                    Matrix3f normal = new Matrix3f().set(relative).invert().transpose();
                    VboVertexData.packTransformed(record.mesh, capture.cornerOrder, relative, normal, data);
                }
            }
            data.flip();
            parts.add(new Part(renderType, pipeline, upload(data, vertices)));
        }
        return new Bake(parts, relativeValues, false, 0, null, null);
    }

    /**
     * [shader pack] Writes the recorded meshes for vanilla's entity pipeline: weapon-space positions, normals through the
     * weapon's normal matrix, light, overlay and colour in the vertices, quads in the renderer's corner order - the same
     * vertices {@code MeshVertexWriter} writes, only relative to the weapon. Vanilla's vertex writer is used, so Iris fills
     * in the values its extended layout adds (tangents, texture-coordinate centres, ids), exactly as for the normal path.
     */
    private static Bake buildForShaderPack(Capture capture, float[] relativeValues,
                                           float[] orientation, VertexFormat format) {
        Matrix3f rotation = new Matrix3f().set(orientation);
        List<Part> parts = new ArrayList<>();
        for (RenderType renderType : renderTypesInOrder(capture)) {
            int vertices = 0;
            RenderPipeline pipeline = null;
            for (Record record : capture.records) {
                if (record.renderType == renderType) {
                    vertices += record.mesh.quadCornerIndicesUnsafe().length;
                    pipeline = record.pipeline;
                }
            }
            if (vertices == 0) {
                continue;
            }
            VboMesh mesh = writeForShaderPack(capture, renderType, relativeValues, rotation, format, vertices);
            if (mesh == null) {
                for (Part part : parts) {
                    part.mesh.close();
                }
                return null;
            }
            parts.add(new Part(renderType, pipeline, mesh));
        }
        return new Bake(parts, relativeValues, true, capture.lightCoords, orientation, format);
    }

    private static VboMesh writeForShaderPack(Capture capture, RenderType renderType, float[] relativeValues,
                                              Matrix3f rotation, VertexFormat format, int vertices) {
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(vertices * format.getVertexSize())) {
            BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, format);
            Matrix4f relative = new Matrix4f();
            for (int i = 0; i < capture.records.size(); i++) {
                Record record = capture.records.get(i);
                if (record.renderType == renderType) {
                    writeShaderPackVertices(record.mesh, relative.set(relativeValues, i * 16), rotation,
                            record.lightCoords, capture.cornerOrder, builder);
                }
            }
            try (MeshData data = builder.build()) {
                // The layout Iris' writer really produced has to be the one the pipeline reports, or the pack's program
                // would read the vertices wrongly; otherwise this weapon is simply not baked.
                if (data == null || !format.equals(data.drawState().format())) {
                    VboDiagnostics.once("pack-format", "a static weapon could not be baked for the shader pack: the vertex "
                                    + "writer produced the layout {} but the pipeline reports {}; such weapons are drawn the "
                                    + "normal way", data == null ? "none" : data.drawState().format(), format);
                    return null;
                }
                VboDiagnostics.shaderPackBakes++;
                VboDiagnostics.once("pack-first", "first static weapon baked for the shader pack: {} vertices, {} bytes per "
                        + "vertex, layout {}", data.drawState().vertexCount(), format.getVertexSize(), format);
                GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "ARG baked weapon (shader pack)",
                        GpuBuffer.USAGE_VERTEX, data.vertexBuffer());
                return new VboMesh(buffer, data.drawState().vertexCount());
            }
        }
    }

    /**
     * [shader pack] Writes one part: positions in the weapon's space, normals turned to {@code rotation}, everything else as
     * {@code MeshVertexWriter#writeQuads} writes it, in the same corner order.
     *
     * @param mesh        the part's mesh
     * @param toWeapon    the part's transform relative to the weapon
     * @param rotation    the weapon orientation the normals are written for
     * @param light       the packed light
     * @param cornerOrder the renderer's corner order
     * @param out         where the vertices go
     */
    static void writeShaderPackVertices(BoneMesh mesh, Matrix4f toWeapon, Matrix3f rotation, int light, int[] cornerOrder,
                                        VertexConsumer out) {
        Vector3f position = new Vector3f();
        Vector3f normal = new Vector3f();
        Matrix3f normalTransform = new Matrix3f(rotation).mul(new Matrix3f().set(toWeapon).invert().transpose());
        float[] positions = mesh.positionsUnsafe();
        float[] normals = mesh.normalsUnsafe();
        float[] uvs = mesh.uvsUnsafe();
        int[] corners = mesh.quadCornerIndicesUnsafe();
        for (int base = 0; base < corners.length; base += 4) {
            for (int offset : cornerOrder) {
                int corner = corners[base + offset];
                toWeapon.transformPosition(positions[corner * 3], positions[corner * 3 + 1], positions[corner * 3 + 2],
                        position);
                normalTransform.transform(normals[corner * 3], normals[corner * 3 + 1], normals[corner * 3 + 2], normal);
                if (normal.lengthSquared() > 1.0E-12F) {
                    normal.normalize();
                }
                out.addVertex(position.x, position.y, position.z)
                        .setColor(255, 255, 255, 255)
                        .setUv(uvs[corner * 2], uvs[corner * 2 + 1])
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light)
                        .setNormal(normal.x, normal.y, normal.z);
            }
        }
    }

    private static List<RenderType> renderTypesInOrder(Capture capture) {
        List<RenderType> order = new ArrayList<>();
        for (Record record : capture.records) {
            if (!containsIdentity(order, record.renderType)) {
                order.add(record.renderType);
            }
        }
        return order;
    }

    private static VboMesh upload(ByteBuffer data, int vertices) {
        ByteBuffer direct = MemoryUtil.memAlloc(data.remaining());
        try {
            direct.put(data).flip();
            GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "ARG baked weapon", GpuBuffer.USAGE_VERTEX, direct);
            return new VboMesh(buffer, vertices);
        } finally {
            MemoryUtil.memFree(direct);
        }
    }

    /** Releases bakes nobody has drawn for a while. */
    private static void sweep(long now) {
        if (now - lastSweep < SWEEP_INTERVAL_NANOS) {
            return;
        }
        lastSweep = now;
        Iterator<List<Bake>> groups = BAKES.values().iterator();
        while (groups.hasNext()) {
            List<Bake> variants = groups.next();
            Iterator<Bake> bakes = variants.iterator();
            while (bakes.hasNext()) {
                Bake bake = bakes.next();
                if (now - bake.lastUsed > UNUSED_RELEASE_NANOS) {
                    bakes.remove();
                    bake.close();
                }
            }
            if (variants.isEmpty()) {
                groups.remove();
            }
        }
    }

    /** Releases every bake; called when the GPU path is switched off at start-up. */
    static void clear() {
        for (List<Bake> variants : BAKES.values()) {
            for (Bake bake : variants) {
                bake.close();
            }
        }
        BAKES.clear();
        REPORTED_REJECTS.clear();
        active = null;
    }

    /** @return how many weapon states are baked; for the log */
    static int size() {
        int size = 0;
        for (List<Bake> variants : BAKES.values()) {
            size += variants.size();
        }
        return size;
    }

    /**
     * The fallback when a weapon could not be baked: every recorded mesh is submitted exactly as the renderer would have
     * submitted it - vanilla custom geometry, written with the same corner order and values as
     * {@code MeshVertexWriter#writeQuads} (or Sodium's bulk writer, as there).
     */
    private static void submitOnCpu(Capture capture) {
        for (Record record : capture.records) {
            PoseStack poseStack = new PoseStack();
            poseStack.last().set(record.pose);
            int[] cornerOrder = capture.cornerOrder;
            capture.collector.submitCustomGeometry(poseStack, record.renderType, (pose, buffer) -> {
                if (!RenderOptimization.writeFast(record.mesh, pose, buffer, record.renderType, record.lightCoords,
                        cornerOrder)) {
                    writeVanilla(record.mesh, pose, buffer, record.lightCoords, cornerOrder);
                }
            });
        }
    }

    /** The same vertices {@code MeshVertexWriter#writeQuads} writes. */
    private static void writeVanilla(BoneMesh mesh, PoseStack.Pose pose, VertexConsumer buffer, int lightCoords,
                                     int[] cornerOrder) {
        float[] positions = mesh.positionsUnsafe();
        float[] normals = mesh.normalsUnsafe();
        float[] uvs = mesh.uvsUnsafe();
        int[] corners = mesh.quadCornerIndicesUnsafe();
        for (int base = 0; base < corners.length; base += 4) {
            for (int offset : cornerOrder) {
                int corner = corners[base + offset];
                buffer.addVertex(pose, positions[corner * 3], positions[corner * 3 + 1], positions[corner * 3 + 2])
                        .setColor(255, 255, 255, 255)
                        .setUv(uvs[corner * 2], uvs[corner * 2 + 1])
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(lightCoords)
                        .setNormal(pose, normals[corner * 3], normals[corner * 3 + 1], normals[corner * 3 + 2]);
            }
        }
    }

    private static SubmitNodeCollection resolve(OrderedSubmitNodeCollector collector) {
        return collector instanceof SubmitNodeCollection collection ? collection
                : collector instanceof SubmitNodeStorage storage ? storage.order(0) : null;
    }

    private static boolean containsIdentity(List<RenderType> list, RenderType value) {
        for (RenderType element : list) {
            if (element == value) {
                return true;
            }
        }
        return false;
    }

    /** One static weapon being recorded. */
    private static final class Capture implements Batch {
        private final PoseStack.Pose root;
        private final SubmitNodeCollection target;
        private final OrderedSubmitNodeCollector collector;
        private final List<Record> records = new ArrayList<>();
        /** [shader pack] Whether this weapon is baked for vanilla's entity pipeline (see the class description). */
        private final boolean shaderPack;
        private int lightCoords;
        private int[] cornerOrder;

        private Capture(PoseStack.Pose root, SubmitNodeCollection target, OrderedSubmitNodeCollector collector,
                        boolean shaderPack) {
            this.root = root;
            this.target = target;
            this.collector = collector;
            this.shaderPack = shaderPack;
        }

        @Override
        public void close() {
            finish(this);
        }
    }

    private record Record(BoneMesh mesh, RenderType renderType, RenderPipeline pipeline, PoseStack.Pose pose,
                          int lightCoords) {
    }

    private record Part(RenderType renderType, RenderPipeline pipeline, VboMesh mesh) {
    }

    /** A baked weapon state. */
    private static final class Bake {
        private final List<Part> parts;
        /** Every part's transform relative to the weapon when the bake was made, 16 values per part. */
        private final float[] relative;
        /** [shader pack] Whether this bake is for vanilla's entity pipeline; the three fields below are only set then. */
        private final boolean shaderPack;
        /** [shader pack] The light written into the vertices. */
        private final int light;
        /** [shader pack] The orientation the normals were turned to, column-major. */
        private final float[] orientation;
        /** [shader pack] The vertex layout the bake was written in; {@code null} for a bake for the own shader. */
        private final VertexFormat format;
        private long lastUsed;

        private Bake(List<Part> parts, float[] relative, boolean shaderPack, int light, float[] orientation,
                     VertexFormat format) {
            this.parts = parts;
            this.relative = relative;
            this.shaderPack = shaderPack;
            this.light = light;
            this.orientation = orientation;
            this.format = format;
        }

        private void close() {
            for (Part part : parts) {
                try {
                    part.mesh.close();
                } catch (RuntimeException ignored) {
                    // Already unusable; nothing more to release.
                }
            }
        }
    }

    /**
     * Identity of every mesh and render type, in recording order.
     *
     * <p>Package-private so a unit test can pin the reuse contract of the bake cache: a key rebuilt from the same
     * meshes and render types in the same order finds the state's bakes again, while a different order - or a part
     * appearing or disappearing - is a different state.</p>
     */
    static final class Key {
        private final Object[] identities;
        private final int hash;

        Key(Object[] identities) {
            this.identities = identities;
            int h = identities.length;
            for (Object identity : identities) {
                h = h * 31 + System.identityHashCode(identity);
            }
            this.hash = h;
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Key key) || key.hash != hash || key.identities.length != identities.length) {
                return false;
            }
            for (int i = 0; i < identities.length; i++) {
                if (identities[i] != key.identities[i]) {
                    return false;
                }
            }
            return true;
        }
    }
}
