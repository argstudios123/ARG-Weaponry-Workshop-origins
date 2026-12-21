package com.arg_studios.arg_weaponry.optimization;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Writes weapon meshes through Sodium's public bulk-vertex API ({@code net.caffeinemc.mods.sodium.api}).
 *
 * <h2>Why it is bound by name</h2>
 * <p>The common module never compiles against Sodium (see {@code gradle.properties}), and NeoForge's Sodium jar nests its
 * classes jar-in-jar, so even the NeoForge module cannot see them at compile time. The four API members this class needs are
 * therefore looked up once, by name, when the class is first initialised - which only happens after a loader has confirmed
 * that Sodium is installed. If any of them is missing or has a different signature, initialisation fails, the loader's
 * registration catches it, and the feature simply stays off. The handles are {@code static final}, so the JIT treats the
 * calls like direct ones.</p>
 *
 * <p>The members used, checked against Sodium 0.9.2 for 26.3 (Fabric {@code bAZQdGpg} and NeoForge {@code VHtnT9Q4}, whose
 * API packages are byte-identical):</p>
 * <ul>
 *   <li>{@code VertexBufferWriter.tryOf(VertexConsumer)} - {@code null} when the consumer cannot be written in bulk;</li>
 *   <li>{@code VertexBufferWriter#push(MemoryStack, long, int, VertexFormat)};</li>
 *   <li>{@code EntityVertex.write(long, float, float, float, int, float, float, int, int, int)},
 *   {@code EntityVertex.STRIDE} and {@code EntityVertex.FORMAT} (which is {@code DefaultVertexFormat.ENTITY}).</li>
 * </ul>
 *
 * <h2>What it writes</h2>
 * <p>This is the same API Sodium itself uses for vanilla's entity models: vertices are packed in the vanilla entity layout
 * into a small scratch block on LWJGL's thread stack and handed to {@code push}, which copies them into the buffer in one go
 * - and converts them when a shader mod such as Iris has extended the buffer's layout. The bytes are the ones the vanilla
 * path writes:</p>
 * <ul>
 *   <li>position: the pose matrix applied as {@code VertexConsumer#addVertex(Matrix4fc, ...)} applies it;</li>
 *   <li>colour: opaque white, as {@code setColor(255, 255, 255, 255)};</li>
 *   <li>UV, overlay ({@code NO_OVERLAY}) and light: unchanged;</li>
 *   <li>normal: the pose's normal matrix applied and normalised, then packed with {@code BufferBuilder}'s own
 *   clamp-and-scale rule ({@link #packNormal}).</li>
 * </ul>
 * <p>The corner order is the renderer's own table, passed in, so both paths emit the same primitives.</p>
 */
final class SodiumBulkVertexWriter implements FastVertexWriter {

    /**
     * Vertices packed per push. A multiple of four, so a primitive is never split between two pushes, and small enough
     * (9 KiB of scratch) to stay far below LWJGL's default 64 KiB thread stack. {@code push} reserves its space in the
     * destination buffer and converts straight into it (Iris registers the entity-layout conversion), so it adds nothing
     * to the stack.
     */
    static final int BATCH_VERTICES = 256;

    /** Opaque white; every byte is 0xFF, so the value is the same in any channel order. */
    private static final int WHITE = 0xFFFFFFFF;

    private static final String VERTEX_BUFFER_WRITER = "net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter";
    private static final String ENTITY_VERTEX = "net.caffeinemc.mods.sodium.api.vertex.format.common.EntityVertex";

    /** {@code (VertexConsumer) -> Object}: {@code VertexBufferWriter.sodium$tryOf} (0.9.4+) or {@code tryOf}. */
    private static final MethodHandle TRY_OF;
    /** {@code (Object, MemoryStack, long, int, VertexFormat) -> void}: {@code VertexBufferWriter#sodium$push} or {@code push}. */
    private static final MethodHandle PUSH;
    /** {@code (long, float, float, float, int, float, float, int, int, int) -> void}: {@code EntityVertex.write}. */
    private static final MethodHandle WRITE;
    private static final int STRIDE;
    private static final VertexFormat FORMAT;

    static {
        try {
            ClassLoader loader = SodiumBulkVertexWriter.class.getClassLoader();
            Class<?> writerClass = Class.forName(VERTEX_BUFFER_WRITER, false, loader);
            Class<?> entityVertexClass = Class.forName(ENTITY_VERTEX, false, loader);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            // Sodium 0.9.4 renamed the interface's methods with a "sodium$" prefix (so they cannot clash with the methods of
            // the vertex consumers it is mixed into); 0.9.2 and earlier use the plain names. Both are accepted.
            TRY_OF = findStatic(lookup, writerClass, MethodType.methodType(writerClass, VertexConsumer.class),
                    "sodium$tryOf", "tryOf")
                    .asType(MethodType.methodType(Object.class, VertexConsumer.class));
            PUSH = findVirtual(lookup, writerClass, MethodType.methodType(void.class, MemoryStack.class, long.class,
                            int.class, VertexFormat.class), "sodium$push", "push")
                    .asType(MethodType.methodType(void.class, Object.class, MemoryStack.class, long.class, int.class,
                            VertexFormat.class));
            WRITE = lookup.findStatic(entityVertexClass, "write", MethodType.methodType(void.class, long.class, float.class,
                    float.class, float.class, int.class, float.class, float.class, int.class, int.class, int.class));
            STRIDE = (int) lookup.findStaticGetter(entityVertexClass, "STRIDE", int.class).invoke();
            FORMAT = (VertexFormat) lookup.findStaticGetter(entityVertexClass, "FORMAT", VertexFormat.class).invoke();
        } catch (Throwable failure) {
            throw new ExceptionInInitializerError(failure);
        }
        if (STRIDE <= 0 || FORMAT == null || FORMAT.getVertexSize() != STRIDE) {
            throw new ExceptionInInitializerError("Sodium's EntityVertex layout (" + STRIDE + " bytes) does not match "
                    + "the vanilla entity format; the bulk writer is not used");
        }
    }

    /** @return the first of {@code names} that exists with {@code type} */
    private static MethodHandle findStatic(MethodHandles.Lookup lookup, Class<?> owner, MethodType type, String... names)
            throws ReflectiveOperationException {
        ReflectiveOperationException last = null;
        for (String name : names) {
            try {
                return lookup.findStatic(owner, name, type);
            } catch (NoSuchMethodException | IllegalAccessException missing) {
                last = missing;
            }
        }
        throw last;
    }

    /** @return the first of {@code names} that exists with {@code type} */
    private static MethodHandle findVirtual(MethodHandles.Lookup lookup, Class<?> owner, MethodType type, String... names)
            throws ReflectiveOperationException {
        ReflectiveOperationException last = null;
        for (String name : names) {
            try {
                return lookup.findVirtual(owner, name, type);
            } catch (NoSuchMethodException | IllegalAccessException missing) {
                last = missing;
            }
        }
        throw last;
    }

    static final SodiumBulkVertexWriter INSTANCE = new SodiumBulkVertexWriter();

    private SodiumBulkVertexWriter() {
    }

    /**
     * Resolves the writer. Only to be called after the loader has confirmed Sodium is installed.
     *
     * @return the writer
     * @throws LinkageError when Sodium's API does not match what this class expects
     */
    public static FastVertexWriter bind() {
        return INSTANCE;
    }

    @Override
    public boolean write(BoneMesh mesh, PoseStack.Pose pose, VertexConsumer buffer, int lightCoords, int[] cornerOrder) {
        try {
            return writeUnchecked(mesh, pose, buffer, lightCoords, cornerOrder);
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            // invokeExact declares Throwable; the API itself throws nothing checked.
            throw new IllegalStateException(failure);
        }
    }

    private boolean writeUnchecked(BoneMesh mesh, PoseStack.Pose pose, VertexConsumer buffer, int lightCoords,
                                   int[] cornerOrder) throws Throwable {
        Object writer = (Object) TRY_OF.invokeExact(buffer);
        if (writer == null) {
            // A wrapped or foreign consumer: the vanilla path handles it.
            return false;
        }
        int[] corners = mesh.quadCornerIndicesUnsafe();
        int total = corners.length;
        if (total == 0) {
            return true;
        }
        float[] positions = mesh.positionsUnsafe();
        float[] normals = mesh.normalsUnsafe();
        float[] uvs = mesh.uvsUnsafe();

        Matrix4f m = pose.pose();
        float m00 = m.m00(), m01 = m.m01(), m02 = m.m02();
        float m10 = m.m10(), m11 = m.m11(), m12 = m.m12();
        float m20 = m.m20(), m21 = m.m21(), m22 = m.m22();
        float m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
        Matrix3f n = pose.normal();
        float n00 = n.m00(), n01 = n.m01(), n02 = n.m02();
        float n10 = n.m10(), n11 = n.m11(), n12 = n.m12();
        float n20 = n.m20(), n21 = n.m21(), n22 = n.m22();
        int overlay = OverlayTexture.NO_OVERLAY;

        try (MemoryStack stack = MemoryStack.stackPush()) {
            int batch = Math.min(BATCH_VERTICES, total);
            long scratch = stack.nmalloc(64, batch * STRIDE);
            for (int start = 0; start < total; start += batch) {
                int count = Math.min(batch, total - start);
                long pointer = scratch;
                for (int slot = start, end = start + count; slot < end; slot++) {
                    int corner = MeshCornerOrder.cornerAt(corners, cornerOrder, slot);
                    int p = corner * 3;
                    float x = positions[p];
                    float y = positions[p + 1];
                    float z = positions[p + 2];
                    float nx = normals[p];
                    float ny = normals[p + 1];
                    float nz = normals[p + 2];

                    float tx = m00 * x + m10 * y + m20 * z + m30;
                    float ty = m01 * x + m11 * y + m21 * z + m31;
                    float tz = m02 * x + m12 * y + m22 * z + m32;

                    float tnx = n00 * nx + n10 * ny + n20 * nz;
                    float tny = n01 * nx + n11 * ny + n21 * nz;
                    float tnz = n02 * nx + n12 * ny + n22 * nz;
                    float lengthSquared = tnx * tnx + tny * tny + tnz * tnz;
                    if (lengthSquared > 0.0F) {
                        float inverse = (float) (1.0 / Math.sqrt(lengthSquared));
                        tnx *= inverse;
                        tny *= inverse;
                        tnz *= inverse;
                    }

                    int uv = corner * 2;
                    WRITE.invokeExact(pointer, tx, ty, tz, WHITE, uvs[uv], uvs[uv + 1], overlay, lightCoords,
                            packNormal(tnx, tny, tnz));
                    pointer += STRIDE;
                }
                PUSH.invokeExact(writer, stack, scratch, count, FORMAT);
            }
        }
        return true;
    }

    /**
     * Packs a normal exactly as {@code BufferBuilder#setNormal} does: each component clamped to {@code [-1, 1]}, scaled by
     * 127, truncated to a signed byte, in {@code x, y, z} byte order (lowest byte first).
     */
    static int packNormal(float x, float y, float z) {
        return normalByte(x) | normalByte(y) << 8 | normalByte(z) << 16;
    }

    private static int normalByte(float component) {
        float clamped = component < -1.0F ? -1.0F : Math.min(component, 1.0F);
        return (int) (clamped * 127.0F) & 0xFF;
    }

    @Override
    public String name() {
        return "Sodium bulk";
    }
}
