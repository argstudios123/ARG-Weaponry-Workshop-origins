package com.arg_studios.arg_weaponry.optimization;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.optimization.vbo.StaticWeaponBatch;
import com.arg_studios.arg_weaponry.optimization.vbo.WeaponVbo;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;

import java.util.function.BooleanSupplier;

/**
 * The single entry point the renderer talks to.
 *
 * <p>Both questions it answers default to "no": until a loader has registered the settings and its bridges, and whenever a
 * bridge is missing or has failed, the renderer takes exactly the path it took before this feature existed. See the package
 * documentation for why nothing here can conflict with another rendering mod.</p>
 *
 * <p>Everything is read on the render thread; the fields are volatile only so a registration made during client start is
 * visible to the first frame.</p>
 */
public final class RenderOptimization {

    /** Until a loader calls {@link #configure}, nothing is optimized. */
    private static volatile RenderOptimizationSettings settings = RenderOptimizationSettings.DISABLED;

    /** Sodium's bulk writer, registered by a loader only when Sodium is installed. */
    private static volatile FastVertexWriter fastVertexWriter;

    /** Answers "is Iris drawing its shadow map right now", registered by a loader only when Iris is installed. */
    private static volatile BooleanSupplier shadowPassProbe;

    /** Set once a bridge has failed, so a broken bridge is switched off for the session instead of failing every frame. */
    private static volatile boolean fastVertexWriterFailed;
    private static volatile boolean shadowPassProbeFailed;

    private RenderOptimization() {
    }

    /**
     * Installs the settings. Called once by each loader's client setup.
     *
     * @param newSettings the settings, {@code null} turns the feature off
     */
    public static void configure(RenderOptimizationSettings newSettings) {
        settings = newSettings == null ? RenderOptimizationSettings.DISABLED : newSettings;
        WeaponVbo.configure(settings.enabled() && settings.vboEnabled(), settings.vboMinTriangles(),
                settings.vboWithShaderPacks());
    }

    /** @return the settings in use */
    public static RenderOptimizationSettings settings() {
        return settings;
    }

    /**
     * Registers the bulk vertex writer. Only called by a loader that has confirmed Sodium is installed.
     *
     * @param writer the writer, {@code null} to remove it
     */
    public static void registerFastVertexWriter(FastVertexWriter writer) {
        fastVertexWriter = writer;
        fastVertexWriterFailed = false;
    }

    /**
     * Binds Sodium's public bulk-vertex API and registers it as the fast writer. Only called by a loader that has confirmed
     * Sodium is installed; if Sodium's API is not the one this build was checked against, the writer simply stays off.
     */
    public static void registerSodiumBulkWriter() {
        try {
            registerFastVertexWriter(SodiumBulkVertexWriter.bind());
        } catch (LinkageError failure) {
            registerFastVertexWriter(null);
            Constants.LOG.warn("[ARG] Render optimization: Sodium's vertex API is not the one this build expects; weapons "
                    + "keep the vanilla vertex path", failure);
        }
    }

    /**
     * Registers the shadow-pass probe. Only called by a loader that has confirmed Iris is installed.
     *
     * @param probe the probe, {@code null} to remove it
     */
    public static void registerShadowPassProbe(BooleanSupplier probe) {
        shadowPassProbe = probe;
        shadowPassProbeFailed = false;
        WeaponVbo.registerShadowPassProbe(probe);
    }

    /**
     * [render_optimization] Called by {@code MeshVertexWriter} before a mesh is submitted.
     *
     * <p>Only ever answers {@code true} while Iris draws its shadow map, and only for what the settings allow to be left out
     * of it. The visible pass is never affected.</p>
     *
     * @param mesh      the mesh about to be submitted
     * @param poseStack the pose stack carrying the bone's transform
     * @return {@code true} when the mesh does not need to be submitted
     */
    public static boolean skips(BoneMesh mesh, PoseStack poseStack) {
        RenderOptimizationSettings current = settings;
        if (!current.enabled() || (!current.shadowSkipSmallParts() && !current.shadowSkipWeapons())) {
            return false;
        }
        BooleanSupplier probe = shadowPassProbe;
        if (probe == null || shadowPassProbeFailed || mesh == null || poseStack == null) {
            return false;
        }
        boolean shadowPass;
        try {
            shadowPass = probe.getAsBoolean();
        } catch (RuntimeException | LinkageError failure) {
            shadowPassProbeFailed = true;
            Constants.LOG.warn("[ARG] Render optimization: the Iris shadow-pass check failed and is switched off for this "
                    + "session; weapons keep casting their full shadow", failure);
            return false;
        }
        if (!shadowPass) {
            return false;
        }
        Matrix4f pose = poseStack.last().pose();
        float scale = ShadowPassDetailPolicy.maxAxisScale(pose.m00(), pose.m01(), pose.m02(),
                pose.m10(), pose.m11(), pose.m12(), pose.m20(), pose.m21(), pose.m22());
        return ShadowPassDetailPolicy.skip(current, true, MeshExtent.diagonalOf(mesh), scale);
    }

    /**
     * Tells the GPU path which Iris is installed. Only called by a loader that has confirmed Iris is installed.
     *
     * @param version Iris' version as the loader reports it, e.g. {@code 1.12.3+mc26.3}; empty when unknown
     */
    public static void registerIrisVersion(String version) {
        WeaponVbo.registerIrisVersion(version);
    }

    /**
     * Registers the shader-pack check of the GPU path. Only called by a loader that has confirmed Iris is installed.
     *
     * @param probe answers whether an Iris shader pack is in use
     */
    public static void registerShaderPackProbe(BooleanSupplier probe) {
        WeaponVbo.registerShaderPackProbe(probe);
    }

    /**
     * [render_optimization] Called by {@code GameRendererFirstPersonMixin} around the first-person weapon pass.
     *
     * <p>With an Iris shader pack in use, this mod's own shader may only draw the held weapon: Iris sends any draw that is not
     * one of its own programs, during the world pass, to the vanilla screen buffer, which the pack's final image then covers.
     * The first-person pass is drawn after that, so it is not affected; weapons in the world use vanilla's pipelines instead
     * (see {@code StaticWeaponBatch}). Always use it in a try-with-resources block.</p>
     *
     * @return the scope to close once the first-person weapons have been submitted
     */
    public static WeaponVbo.FirstPersonScope firstPersonPass() {
        return WeaponVbo.enterFirstPerson();
    }

    /**
     * [render_optimization] Called by {@code MeshVertexWriter} before the mesh is submitted the normal way.
     *
     * <p>Submits the mesh for drawing from the GPU when the experimental GPU path is on and every one of its conditions holds
     * (see {@link WeaponVbo}); otherwise does nothing and returns {@code false}.</p>
     *
     * @param mesh        the mesh
     * @param poseStack   the pose stack carrying the bone's transform
     * @param collector   the collector the mesh would otherwise be submitted to
     * @param renderType  the render type the mesh is submitted with
     * @param lightCoords the packed light
     * @param cornerOrder the renderer's corner order within each primitive of four
     * @return {@code true} when the mesh was submitted here and must not be submitted again
     */
    public static boolean submitToGpu(BoneMesh mesh, PoseStack poseStack, OrderedSubmitNodeCollector collector,
                                      RenderType renderType, int lightCoords, int[] cornerOrder) {
        return WeaponVbo.trySubmit(mesh, poseStack, collector, renderType, lightCoords, cornerOrder);
    }

    /**
     * [render_optimization] Called by {@code WeaponRenderer#submitStatic} around the submission of one static weapon (on the
     * ground, in an item frame, on a shelf, in another player's hand).
     *
     * <p>With the experimental GPU path on, the weapon's meshes are recorded while the batch is open and drawn as one shared,
     * baked buffer when it is closed (see {@link StaticWeaponBatch}). Otherwise the returned batch does nothing and the
     * weapon is submitted exactly as before. Always use it in a try-with-resources block.</p>
     *
     * @param poseStack the pose stack, positioned at the weapon
     * @param collector the collector the weapon is submitted to
     * @return the batch to close once the weapon has been submitted
     */
    public static StaticWeaponBatch.Batch batchStaticWeapon(PoseStack poseStack, OrderedSubmitNodeCollector collector) {
        try {
            return StaticWeaponBatch.begin(poseStack, collector);
        } catch (RuntimeException | LinkageError failure) {
            Constants.LOG.error("[ARG] Render optimization: a static weapon could not be batched; it is drawn normally",
                    failure);
            return () -> {
            };
        }
    }

    /**
     * [render_optimization] Called by {@code MeshVertexWriter} inside the custom-geometry callback.
     *
     * <p>Writes the mesh through the registered bulk writer when everything needed is in place; otherwise writes nothing and
     * returns {@code false}, and the caller writes the mesh the vanilla way.</p>
     *
     * @param mesh        the mesh to write
     * @param pose        the pose handed to the callback
     * @param buffer      the consumer handed to the callback
     * @param renderType  the render type the mesh is submitted with
     * @param lightCoords the packed light of the draw
     * @param cornerOrder the renderer's corner order within each primitive of four
     * @return {@code true} when the mesh was written here
     */
    public static boolean writeFast(BoneMesh mesh, PoseStack.Pose pose, VertexConsumer buffer, RenderType renderType,
                                    int lightCoords, int[] cornerOrder) {
        RenderOptimizationSettings current = settings;
        FastVertexWriter writer = fastVertexWriter;
        if (writer == null || fastVertexWriterFailed || !current.enabled() || !current.fastVertexWriting()) {
            return false;
        }
        if (mesh == null || pose == null || buffer == null || renderType == null || cornerOrder == null
                || cornerOrder.length != 4) {
            return false;
        }
        // The bulk writer packs the vanilla entity layout. Any other layout - a render type some other mod swapped in, a
        // future pipeline - is left to the vanilla path, which writes whatever layout the buffer has.
        if (!isEntityFormat(renderType.format())) {
            return false;
        }
        try {
            return writer.write(mesh, pose, buffer, lightCoords, cornerOrder);
        } catch (RuntimeException | LinkageError failure) {
            fastVertexWriterFailed = true;
            Constants.LOG.error("[ARG] Render optimization: the {} vertex writer failed and is switched off for this session; "
                    + "weapons are drawn the vanilla way from now on", writer.name(), failure);
            return false;
        }
    }

    private static boolean isEntityFormat(VertexFormat format) {
        return format == DefaultVertexFormat.ENTITY || DefaultVertexFormat.ENTITY.equals(format);
    }

    /** Logs, once at client start, what is active and why the rest is not. */
    public static void logSummary() {
        RenderOptimizationSettings current = settings;
        if (!current.enabled()) {
            Constants.LOG.info("[ARG] Render optimization: off");
            return;
        }
        String fast = !current.fastVertexWriting() ? "off in settings"
                : fastVertexWriter == null ? "inactive (Sodium not installed)"
                : "active (" + fastVertexWriter.name() + ")";
        String shadow = !current.shadowSkipSmallParts() && !current.shadowSkipWeapons() ? "off in settings"
                : shadowPassProbe == null ? "inactive (Iris not installed)"
                : current.shadowSkipWeapons() ? "active (weapons cast no shadow)"
                : "active (parts under " + current.shadowMinPartSize() + " blocks cast no shadow)";
        Constants.LOG.info("[ARG] Render optimization: fast vertex writing {}; Iris shadow-pass detail skip {}; GPU weapon "
                + "meshes {}", fast, shadow, WeaponVbo.describe());
    }

    /** Forgets every registration; used by tests so one case cannot see another's state. */
    static void reset() {
        configure(RenderOptimizationSettings.DISABLED);
        WeaponVbo.registerShaderPackProbe(null);
        fastVertexWriter = null;
        shadowPassProbe = null;
        fastVertexWriterFailed = false;
        shadowPassProbeFailed = false;
    }
}
