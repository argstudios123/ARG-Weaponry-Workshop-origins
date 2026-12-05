package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.Constants;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * The foreground aperture ring's own render pass: one depth buffer of its own, drawn at the end of the hand stage.
 *
 * <h2>Why the ring needs a buffer of its own</h2>
 * <p>The ring is the creator's authored border around the bore, and it is solid three-dimensional geometry - the shipped one
 * is eight cubes, a quarter of a unit thick. Drawing it <em>over</em> the optical contents and drawing it with a correct
 * depth test are two requirements the shared hand depth buffer cannot satisfy at the same time:</p>
 * <ul>
 *   <li>the lens punch ({@link ScopeLens}) writes the opening's plane into that buffer, and that plane is derived from the
 *   <em>eye-most vertex of the whole optic</em> plus a margin - by construction it is in front of every surface the model
 *   has, the ring included. Any comparison against that buffer rejects the bezel exactly where the opening is, which is
 *   where most of it lives;</li>
 *   <li>without a comparison, every fragment of the ring is blended in submission order, so its far side, its inner walls
 *   and the back faces of its cubes are painted over its front - the dark triangles and the visible internal surfaces.</li>
 * </ul>
 *
 * <p>So the ring is rendered here instead: into the same colour target, through the same pipeline and the same submitted
 * vertices, but against a depth texture that nothing else writes. That buffer is cleared to the far plane once per frame,
 * which lets an ordinary depth test resolve the ring against <em>itself</em> - front surfaces hide rear surfaces, internal
 * geometry cannot show through the exterior - while the pass runs after the whole hand stage, which is what puts the ring in
 * the foreground.</p>
 *
 * <h2>What is reused, and what is not</h2>
 * <p>No geometry is captured, rebuilt or uploaded a second time. The attachment walk submits the ring's own meshes, in their
 * own pose, into a {@link SubmitNodeStorage} that belongs to this class, with the very same render type the optic's body
 * uses; vanilla's own {@link FeatureRenderDispatcher} then draws that storage. The light, the texture, the UVs, the normals,
 * the fog and the projection are the hand pass's, captured when the ring was submitted, so the ring is shaded exactly as the
 * same geometry is on the optic. Nothing is allocated per frame; the depth texture is created once and reused until the
 * window size changes.</p>
 *
 * <p>This is not a second camera, not a picture-in-picture and not a world pass: the pass draws a handful of quads into the
 * main colour attachment, in the projection the weapon is already drawn with.</p>
 */
public final class ForegroundRingPass {

    /** The far plane of this version's reversed depth buffer ({@code 0.0} is far, {@code 1.0} is near). */
    public static final double FAR = 0.0D;

    /**
     * The depth texture's usage, exactly the set {@code RenderTarget#createBuffers} asks for, so a backend accepts it on the
     * same terms it accepts vanilla's own depth attachments.
     */
    private static final int DEPTH_USAGE = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC
            | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT;

    /** The one storage the ring's meshes are submitted into; drained by every frame that draws it. */
    private static final SubmitNodeStorage STORAGE = new SubmitNodeStorage();

    /** Whether the first-person walk is running, i.e. whether a ring submitted right now can be drawn. */
    private static boolean open;

    /** Whether something was submitted into {@link #STORAGE} since the last draw. */
    private static boolean collected;

    /** The draw state the ring was submitted under, captured once on the first ring of the frame. */
    private static DrawState state;

    private static GpuTexture depth;
    private static GpuTextureView depthView;
    private static int depthWidth;
    private static int depthHeight;

    /** Set when the content generation changed; the texture is replaced on the render thread, never by the caller. */
    private static volatile boolean depthDirty;

    /** The failure already reported, so a backend that refuses the pass cannot flood the log. */
    private static String reported;

    private ForegroundRingPass() {
    }

    /**
     * Opens the sink for one first-person submission.
     *
     * <p>Called by {@code FirstPersonWeaponPass} immediately before it walks the hands, so only the first-person weapon pass
     * can lift a ring: the display editor, the attachment screen's preview, the recoil preview and every world-space weapon
     * draw keep their ring inside the optic, exactly as they drew it before this pass existed.</p>
     */
    public static void begin() {
        if (open) {
            return;
        }
        open = true;
        collected = false;
        if (state != null || !STORAGE.getSubmitsPerOrder().isEmpty()) {
            // Nothing may survive a frame: a pass that never ran (a screenshot frame, a lost device) must not draw the
            // previous frame's ring in the previous frame's pose, nor replay the previous frame's captured uniforms.
            state = null;
            drain();
        }
    }

    /** Closes the sink; called in a {@code finally} so a throwing walk can never leave it open. */
    public static void end() {
        open = false;
    }

    /**
     * @return the collector a ring's meshes are submitted to, or {@code null} when no first-person pass is collecting - in
     *         which case the ring stays ordinary attachment geometry
     */
    public static SubmitNodeCollector collector() {
        return open ? STORAGE : null;
    }

    /**
     * Records that one optic's ring was submitted this frame and captures the state it was submitted under.
     *
     * <p>Claimed once per frame: the state is the hand pass's model-view, projection, fog, lights and globals, which the
     * ring pass replays so its geometry is shaded exactly as the optic's body is. Capturing them here - during the
     * submission, not at draw time - is what makes the pass independent of where in the frame it is executed.</p>
     */
    public static void noteCollected() {
        collected = true;
        if (state == null) {
            state = DrawState.capture();
        }
    }

    /** @return whether a depth texture is currently allocated, for diagnostics. */
    public static boolean hasDepth() {
        return depth != null && !depth.isClosed();
    }

    /**
     * Draws the frame's foreground rings, if any were submitted.
     *
     * @param target     the target whose colour the hand stage draws into
     * @param dispatcher the frame's feature dispatcher, the only owner of the prepared-frame lifecycle
     */
    public static void render(RenderTarget target, FeatureRenderDispatcher dispatcher) {
        if (!collected) {
            return;
        }
        collected = false;
        if (target == null || dispatcher == null) {
            state = null;
            drain();
            return;
        }
        DrawState ringState = state == null ? DrawState.capture() : state;
        state = null;
        DrawState previous = DrawState.capture();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {
            ringState.apply();
            if (prepareDepth(target)) {
                draw(target, dispatcher);
            }
        } catch (RuntimeException e) {
            report(e);
        } finally {
            modelView.popMatrix();
            previous.apply();
            // The storage must never carry geometry into the next frame, whatever happened above.
            drain();
        }
    }

    /**
     * Records the ring's geometry into a pass of its own and executes it.
     *
     * @param target     the colour target of the pass
     * @param dispatcher the frame's feature dispatcher
     */
    private static void draw(RenderTarget target, FeatureRenderDispatcher dispatcher) {
        FeatureRenderDispatcher.PreparedFrame frame = dispatcher.prepareFrame(STORAGE);
        try {
            if (frame.isEmpty()) {
                return;
            }
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            // The pass loads the colour the hand stage already drew and starts from a far-plane depth of its own, which is
            // the whole point: the ring is depth tested against itself and against nothing else.
            encoder.clearDepthTexture(depth, FAR);
            try (RenderPass pass = encoder.createRenderPass(
                    () -> "arg_weaponry/scope_aperture_ring",
                    target.getColorTextureView(), Optional.empty(), depthView, OptionalDouble.empty())) {
                RenderSystem.bindDefaultUniforms(pass);
                FeatureRenderDispatcher.renderAllFeatures(pass, frame);
            }
        } finally {
            frame.close();
        }
    }

    /**
     * Makes sure the pass has a depth texture of the colour attachment's size.
     *
     * @param target the colour target of the pass
     * @return whether there is a usable depth attachment
     */
    private static boolean prepareDepth(RenderTarget target) {
        int width = target.width;
        int height = target.height;
        if (width <= 0 || height <= 0) {
            return false;
        }
        if (depth != null && (depthDirty || depth.isClosed() || width != depthWidth || height != depthHeight)) {
            closeDepth();
        }
        depthDirty = false;
        if (depth == null) {
            GpuDevice device = RenderSystem.tryGetDevice();
            if (device == null) {
                return false;
            }
            depth = device.createTexture(() -> "ARG scope aperture ring depth",
                    DEPTH_USAGE, GpuFormat.D32_FLOAT, width, height, 1, 1);
            depthView = device.createTextureView(depth);
            depthWidth = width;
            depthHeight = height;
            Constants.LOG.info("[ARG] The aperture ring now draws in its own pass: one {}x{} depth buffer, reused until"
                    + " the window changes size", width, height);
        }
        return depthView != null;
    }

    /** Releases the depth texture; render thread only. */
    private static void closeDepth() {
        if (depth != null && !depth.isClosed()) {
            depth.close();
        }
        depth = null;
        depthView = null;
        depthWidth = 0;
        depthHeight = 0;
    }

    /** Drops every submitted node without drawing it. */
    private static void drain() {
        STORAGE.drainPhases(phase -> {
        });
    }

    /**
     * Forgets the depth texture on the next render-thread pass.
     *
     * <p>GPU resources are never released by a caller that may not be the render thread, so a resource reload only asks for
     * the replacement; {@link #prepareDepth} closes and recreates it on the next frame that draws a ring.</p>
     */
    public static void invalidate() {
        depthDirty = true;
        reported = null;
        state = null;
        collected = false;
        drain();
    }

    private static void report(RuntimeException e) {
        String reason = String.valueOf(e);
        if (reason.equals(reported)) {
            return;
        }
        reported = reason;
        Constants.LOG.warn("[ARG] The aperture ring's own depth pass could not be drawn ({}); the ring keeps drawing with"
                + " the optic instead", reason);
    }

    /**
     * The uniform state one ring submission happens under, so the pass can replay it.
     *
     * <p>Only references and one matrix: no geometry, no texture and no per-draw data. {@code bindDefaultUniforms} reads
     * exactly these values, so replaying them is what makes the ring's lighting, fog and projection identical to the optic's
     * rather than merely similar.</p>
     *
     * @param projection     the projection matrix buffer
     * @param projectionType the projection type
     * @param fog            the fog buffer
     * @param lights         the light directions buffer
     * @param globals        the global settings uniform
     * @param modelView      the model-view matrix the ring's vertices were submitted against
     */
    private record DrawState(GpuBufferSlice projection, ProjectionType projectionType, GpuBufferSlice fog,
                             GpuBufferSlice lights, GpuBuffer globals, Matrix4f modelView) {

        private static DrawState capture() {
            return new DrawState(RenderSystem.getProjectionMatrixBuffer(), RenderSystem.getProjectionType(),
                    RenderSystem.getShaderFog(), RenderSystem.getShaderLights(),
                    RenderSystem.getGlobalSettingsUniform(), RenderSystem.getModelViewMatrixCopy());
        }

        /** Replays this state; the model-view goes on the matrix stack, which the caller pops. */
        private void apply() {
            RenderSystem.setProjectionMatrix(projection, projectionType);
            RenderSystem.setShaderFog(fog);
            RenderSystem.setShaderLights(lights);
            RenderSystem.setGlobalSettingsUniform(globals);
            RenderSystem.getModelViewStack().identity().mul(modelView);
        }
    }
}
