package com.arg_studios.arg_weaponry.optimization.vbo;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.function.BooleanSupplier;

/**
 * Decides, per mesh, whether it is drawn from the GPU, and does the submitting.
 *
 * <p>Every condition below has to hold; if any does not, {@link #trySubmit} returns {@code false} and the caller takes the
 * normal path, unchanged. The checks are ordered cheapest first.</p>
 * <ol>
 *   <li>the GPU path is switched on in the settings and has not failed this session;</li>
 *   <li>the renderer has been registered with at least one dispatcher (by the loader's official API);</li>
 *   <li>the mesh is large enough to be worth a draw of its own ({@code min_triangles});</li>
 *   <li>no Iris shader pack is in use, or the first-person pass ({@link #mode()}) - a shader pack replaces vanilla's entity
 *   shaders, and the twin's vertex shader would
 *   bypass it;</li>
 *   <li>the render type's pipeline has a twin that compiles on this device ({@link VboPipelines});</li>
 *   <li>the collector is vanilla's own (a {@link SubmitNodeCollection} or {@link SubmitNodeStorage}), so the submit lands in
 *   the same opaque phase vanilla would put the mesh's custom geometry in;</li>
 *   <li>the mesh's GPU copy exists or can be made.</li>
 * </ol>
 *
 * <p>Any failure switches the GPU path off for the session and is logged once.</p>
 *
 * <p>Render thread only.</p>
 */
public final class WeaponVbo {

    private static volatile boolean enabled;
    private static volatile int minTriangles = Integer.MAX_VALUE;
    private static volatile boolean failed;
    /** Test switch: keep the GPU path on while an Iris shader pack is in use. */
    private static volatile boolean withShaderPacks;
    /** Answers "is Iris drawing its shadow map right now"; registered by a loader only when Iris is installed. */
    private static volatile BooleanSupplier shadowPassProbe;
    /** [shader pack] Whether Iris turns normals by each draw's model-view matrix (1.12+); see StaticWeaponState. */
    private static volatile boolean irisNormalsFromDrawMatrix = true;
    /** How many first-person passes are open; only touched on the render thread. */
    private static int firstPersonDepth;

    /** The scope returned by {@link #enterFirstPerson()}; closing it never throws. */
    public interface FirstPersonScope extends AutoCloseable {
        @Override
        void close();
    }

    /** Answers "is an Iris shader pack in use"; registered by a loader only when Iris is installed. */
    private static volatile BooleanSupplier shaderPackProbe;

    private WeaponVbo() {
    }

    /**
     * Applies the settings. Called by {@code RenderOptimization.configure}.
     *
     * @param on        whether the GPU path is wanted
     * @param triangles the smallest mesh drawn from the GPU
     * @param shaders   keep the GPU path on while an Iris shader pack is in use (test switch)
     */
    public static void configure(boolean on, int triangles, boolean shaders) {
        enabled = on;
        withShaderPacks = shaders;
        minTriangles = Math.max(1, triangles);
        if (!on) {
            release();
        }
    }

    /** How weapons may be drawn from the GPU at this moment. */
    enum Mode {
        /** Not at all: the normal path. */
        OFF,
        /** With this mod's own vertex shader ({@link VboPipelines}): no shader pack, or the first-person pass. */
        OWN_SHADER,
        /**
         * [test setting] With vanilla's own entity pipelines, so Iris swaps in the shader pack's programs: static weapons in
         * the world while a shader pack is in use (see {@link StaticWeaponBatch}).
         */
        SHADER_PACK
    }

    /**
     * @return how weapons may be drawn from the GPU right now: switched on, not failed, registered with a dispatcher, and -
     *         while an Iris shader pack is in use - only with the test setting, never in the shadow pass
     */
    static Mode mode() {
        if (!enabled || failed || !WeaponVboFeatureRenderer.isRegistered()) {
            return Mode.OFF;
        }
        if (!shaderPackInUse()) {
            return Mode.OWN_SHADER;
        }
        if (!withShaderPacks) {
            return Mode.OFF;
        }
        if (inShadowPass()) {
            // Iris 1.12+ draws vanilla's pipelines into the shadow map with the pack's shadow programs too, so static weapons
            // can be baked for it as well; with Iris 1.11 the shadow map keeps the normal path.
            return irisNormalsFromDrawMatrix ? Mode.SHADER_PACK : Mode.OFF;
        }
        // The first-person pass is drawn after the pack's final image, so the own shader shows there as it is. Elsewhere
        // Iris sends a draw that is not one of its own programs to the vanilla screen buffer, which that image covers.
        return firstPersonDepth > 0 ? Mode.OWN_SHADER : Mode.SHADER_PACK;
    }

    /** @return whether a static weapon may be batched right now, in either mode */
    static boolean canDraw() {
        return mode() != Mode.OFF;
    }

    /**
     * @param probe answers whether an Iris shader pack is in use; {@code null} when Iris is not installed
     */
    public static void registerShaderPackProbe(BooleanSupplier probe) {
        shaderPackProbe = probe;
    }

    /**
     * @param version Iris' version as the loader reports it
     */
    public static void registerIrisVersion(String version) {
        irisNormalsFromDrawMatrix = StaticWeaponState.irisNormalsFromDrawMatrix(version);
        Constants.LOG.info("[ARG] Render optimization: Iris {} - shader-pack bakes keep their normals {}", version,
                irisNormalsFromDrawMatrix ? "in the weapon's space (one bake per state and light; the shadow map is baked "
                        + "too)" : "turned to the weapon's orientation (the shadow map keeps the normal path)");
    }

    /** @return whether Iris turns a shader-pack bake's normals by each draw's model-view matrix (1.12 and later) */
    static boolean irisNormalsFromDrawMatrix() {
        return irisNormalsFromDrawMatrix;
    }

    /**
     * @param probe answers whether Iris is drawing its shadow map; {@code null} when Iris is not installed
     */
    public static void registerShadowPassProbe(BooleanSupplier probe) {
        shadowPassProbe = probe;
    }

    /** @return whether the GPU path is switched on and has not failed */
    static boolean isUsable() {
        return enabled && !failed;
    }

    /** @return a short state description for the start-up log */
    public static String describe() {
        if (!enabled) {
            return "off in settings";
        }
        if (failed) {
            return "switched off after a failure";
        }
        return "on (animated weapons: meshes of " + minTriangles + "+ triangles; static weapons: baked whole and shared)"
                + (shaderPackProbe == null ? ""
                : withShaderPacks ? ", kept on with Iris shader packs (test setting: the held weapon with the own shader, "
                + "static weapons with the pack's entity programs, the shadow map the normal way)"
                : ", paused while an Iris shader pack is in use");
    }

    /**
     * Opens the first-person pass. See {@code RenderOptimization#firstPersonPass}.
     *
     * @return the scope to close when the pass is over
     */
    public static FirstPersonScope enterFirstPerson() {
        firstPersonDepth++;
        boolean[] closed = new boolean[1];
        return () -> {
            if (!closed[0]) {
                closed[0] = true;
                firstPersonDepth = Math.max(0, firstPersonDepth - 1);
            }
        };
    }

    private static boolean inShadowPass() {
        BooleanSupplier probe = shadowPassProbe;
        if (probe == null) {
            return false;
        }
        try {
            return probe.getAsBoolean();
        } catch (RuntimeException | LinkageError failure) {
            fail("checking for Iris' shadow pass", failure);
            return true;
        }
    }

    /**
     * [render_optimization] Submits the mesh for drawing from the GPU, when every condition holds.
     *
     * @param mesh        the mesh
     * @param poseStack   the pose stack carrying the bone's transform
     * @param collector   the collector the mesh would otherwise be submitted to
     * @param renderType  the render type the mesh is submitted with
     * @param lightCoords the packed light
     * @param cornerOrder the renderer's corner order
     * @return {@code true} when the mesh was submitted here and the caller must not submit it again
     */
    public static boolean trySubmit(BoneMesh mesh, PoseStack poseStack, OrderedSubmitNodeCollector collector,
                                    RenderType renderType, int lightCoords, int[] cornerOrder) {
        if (!enabled || failed || !WeaponVboFeatureRenderer.isRegistered()) {
            return false;
        }
        if (mesh == null || poseStack == null || collector == null || renderType == null || cornerOrder == null
                || cornerOrder.length != 4) {
            return false;
        }
        try {
            // A static weapon (ground, item frame, shelf, another player's hand) is baked whole, small parts included: the
            // point there is one draw for the weapon, not one per part. See StaticWeaponBatch.
            if (StaticWeaponBatch.isRecording()
                    && StaticWeaponBatch.record(mesh, poseStack, collector, renderType, lightCoords, cornerOrder)) {
                return true;
            }
            if (mesh.triangleCount() < minTriangles) {
                return false;
            }
            // An animated mesh has no shader-pack variant: only the own shader draws it from the GPU.
            if (mode() != Mode.OWN_SHADER) {
                return false;
            }
            SubmitNodeCollection target = collector instanceof SubmitNodeCollection collection ? collection
                    : collector instanceof SubmitNodeStorage storage ? storage.order(0) : null;
            if (target == null) {
                return false;
            }
            RenderPipeline twin = VboPipelines.twinOf(renderType.pipeline());
            if (twin == null) {
                return false;
            }
            VboMesh gpuMesh = VboMeshCache.getOrUpload(mesh, cornerOrder);
            // Where SubmitNodeCollection#submitCustomGeometry puts an opaque render type's geometry.
            target.solid.submit(new WeaponVboSubmit(poseStack.last().copy(), renderType, twin, mesh, gpuMesh,
                    lightCoords, null));
            return true;
        } catch (RuntimeException | LinkageError failure) {
            fail("submitting", failure);
            return false;
        }
    }

    private static boolean shaderPackInUse() {
        BooleanSupplier probe = shaderPackProbe;
        if (probe == null) {
            return false;
        }
        try {
            return probe.getAsBoolean();
        } catch (RuntimeException | LinkageError failure) {
            // Without knowing, assume a pack could be active: the GPU path stays off from now on.
            fail("checking for an Iris shader pack", failure);
            return true;
        }
    }

    /**
     * Switches the GPU path off for the rest of the session.
     *
     * @param step    what was being done, for the log
     * @param failure what went wrong
     */
    static void fail(String step, Throwable failure) {
        if (failed) {
            return;
        }
        failed = true;
        Constants.LOG.error("[ARG] Render optimization: the GPU weapon path failed while {} and is switched off for this "
                + "session; weapons are drawn the normal way from now on", step, failure);
        // The buffers are deliberately not closed here: this may run in the middle of a frame that still references them.
        // They are small and are released with the game.
    }

    private static void release() {
        try {
            VboMeshCache.clear();
            StaticWeaponBatch.clear();
            VboPipelines.clear();
        } catch (RuntimeException | LinkageError ignored) {
            // Releasing is best effort; the path is off either way.
        }
    }
}
