package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderTypes;
import com.arg_studios.arg_weaponry.attachment.client.render.OverlaySpaces;
import com.arg_studios.arg_weaponry.attachment.client.render.ReticleGlow;
import com.arg_studios.arg_weaponry.attachment.client.scope.ScopeParallaxController;
import com.arg_studios.arg_weaponry.attachment.client.scope.ScopeRenderer;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws a configured texture as one textured quad on a bone of a model.
 *
 * <h2>Generic by construction</h2>
 * <p>This is the whole overlay feature, and it knows nothing about attachments, scopes or reticles. Its inputs are a bone,
 * a texture, an optional size, an optional parallax flag and an alpha; its caller is whatever model walk happens to stand
 * on that bone. That makes it reusable for a weapon model, an attachment model, a future model-based feature or a second
 * overlay on the same bone - none of which needs a new renderer.</p>
 *
 * <h2>Where the quad goes</h2>
 * <p>The quad lies on the reference bone's eye-side face and takes the bone's own extent, so it exactly covers the plate
 * the creator modelled - whose ordinary geometry the caller hides, which is what lets the world show through. The bone's
 * transform still positions the quad, so it follows the weapon, the animation, the aim blend and the attachment mount.</p>
 *
 * <h2>Parallax</h2>
 * <p>When the feature asks for it, the quad is displaced inside the lens by {@link ScopeParallaxController}, which is also
 * where the smoothing state lives. This renderer only supplies the lens rectangle and the bone's current pose, so the
 * optical behaviour has one implementation and the renderer stays stateless.</p>
 *
 * <h2>Glow</h2>
 * <p>When the feature asks for it, the quad is emissive (the caller resolves {@code AttachmentRenderTypes.glow}), sits a little
 * further in front of its reference plate and is submitted at a late order, so a reticle reads as illuminated - in front of the
 * glass, unaffected by sky or block light, and never composited over by the artwork around it. The vertices are the same
 * either way: every overlay is already written at full brightness, because an overlay is not a surface the world light falls
 * on.</p>
 *
 * <h2>Render-state discipline</h2>
 * <p>Nothing here touches the render state. The quad is submitted through the frame's
 * {@link OrderedSubmitNodeCollector} with a
 * vanilla translucent entity pipeline, inside the pose the caller already built, with no state left behind. Using the same
 * pipeline a shader pack already handles is what keeps the overlay working under Iris without a custom program.</p>
 *
 * <h2>When it draws</h2>
 * <p>Only when the caller resolved a texture, the alpha is visible and the model contains the bone. A missing texture is a
 * silent no-draw plus one diagnostic per key and bone, never an exception and never a placeholder texture.</p>
 */
public final class BoneOverlayRenderer {

    /** Packed light for a fully lit vertex: an overlay is a light-emitting element, not lit metal. */
    private static final int FULL_BRIGHT = 0xF000F0;

    /** Reported once per key and bone, so a broken overlay cannot flood the log every frame. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** One reusable lens rectangle per overlay, so a frame allocates nothing here. */
    private static final Map<String, float[]> RECTS = new ConcurrentHashMap<>();

    private BoneOverlayRenderer() {
    }

    /**
     * Submits one overlay quad.
     *
     * @param key         a stable key for diagnostics and the parallax state
     * @param boneName    the configured bone name, used for diagnostics and the parallax key
     * @param texture     the uploaded overlay texture, or {@code null} when it could not be resolved
     * @param bone        the bone the quad follows, already the one the caller matched
     * @param size        an explicit edge length in model units, or {@code 0} to take it from the bone's geometry
     * @param parallax    whether the quad drifts with the eye instead of being pinned to the bone
     * @param depthOffset how far in front of the bone's eye-side face the quad sits, in model units
     * @param alpha       {@code 0..1}; below {@link ScopeRenderer#MIN_VISIBLE_ALPHA} nothing is submitted
     * @param aimProgress the eased aim progress, used to fade the parallax with the aim transition
     * @param poseStack   the pose stack, positioned at that bone
     * @param collector   the frame's submit collector, or one of its submit orders
     */
    public static void submit(String key, String boneName, Identifier texture, ModelBone bone, double size,
                              boolean parallax, float depthOffset, float alpha, float aimProgress,
                              RenderType renderType, PoseStack poseStack, OrderedSubmitNodeCollector collector) {
        if (bone == null || collector == null || poseStack == null || !(alpha >= ScopeRenderer.MIN_VISIBLE_ALPHA)) {
            return;
        }
        String stateKey = key + "@" + boneName;
        if (texture == null) {
            reportOnce(stateKey, "The overlay texture of '" + key + "' on bone '" + boneName
                    + "' could not be resolved, so no overlay is drawn there");
            return;
        }
        float[] rect = RECTS.computeIfAbsent(stateKey, ignored -> new float[BoneOverlayQuad.RECT_FLOATS]);
        BoneOverlayQuad.rectInto(bone, size, depthOffset, rect);
        float centreX = (rect[0] + rect[1]) * 0.5F;
        float centreY = (rect[2] + rect[3]) * 0.5F;
        float halfX = (rect[1] - rect[0]) * 0.5F;
        float halfY = (rect[3] - rect[2]) * 0.5F;
        float[] offset = ScopeParallaxController.instance().offsetFor(stateKey, poseStack.last().pose(), rect[4],
                centreX, centreY, halfX, halfY, parallax, aimProgress);
        float left = rect[0] + offset[0];
        float right = rect[1] + offset[0];
        float bottom = rect[2] + offset[1];
        float top = rect[3] + offset[1];
        float z = rect[4];
        int colour = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));

        RenderType pipeline = renderType != null ? renderType : AttachmentRenderTypes.overlay(texture);
        collector.submitCustomGeometry(poseStack, pipeline,
                (pose, buffer) -> write(pose, buffer, left, right, bottom, top, z, colour));
    }

    /**
     * Submits one overlay from its parsed feature and its already-computed alpha.
     *
     * <p>A feature that asks for a glow also decides where its quad sits: in front of the plate an ordinary reticle is
     * painted on (see {@link ReticleGlow}). Everything else about the submission - the bone, the parallax, the light, the
     * pipeline the caller resolved - is the same, so the only thing a glow changes here is one float.</p>
     *
     * @param key         a stable key for diagnostics and the parallax state
     * @param feature     the parsed overlay feature
     * @param texture     the uploaded overlay texture, or {@code null}
     * @param bone        the bone the walk stands on
     * @param alpha       {@code 0..1}; see {@link ScopeRenderer#alphaFor(BoneOverlayFeature, float)}
     * @param aimProgress the eased aim progress
     * @param poseStack   the pose stack, positioned at that bone
     * @param collector   the frame's submit collector, or one of its submit orders
     */
    public static void submit(String key, BoneOverlayFeature feature, Identifier texture, ModelBone bone, float alpha,
                              float aimProgress, RenderType renderType, PoseStack poseStack,
                              OrderedSubmitNodeCollector collector) {
        if (feature == null) {
            return;
        }
        float depthOffset = feature.glow() ? ReticleGlow.DEPTH_OFFSET : BoneOverlayQuad.DEPTH_OFFSET;
        submit(key, feature.overlayBone(), texture, bone, feature.overlaySize(), OverlaySpaces.parallaxes(feature),
                depthOffset, alpha, aimProgress, renderType, poseStack, collector);
    }

    /**
     * Writes the four corners as one quad.
     *
     * <p>The normal is {@code +Z} because the quad lies in the bone's {@code X}/{@code Y} plane; it only keeps the vertex
     * complete for the format, since a translucent entity pipeline is not lit by it. Full brightness is deliberate: an
     * illuminated overlay is not a surface the world light falls on. The alpha is the overlay's own, which is how the scope
     * mask fades with the aim transition.</p>
     *
     * @param pose   the pose the collector captured
     * @param buffer the vertex buffer of the custom geometry node
     * @param left   the quad's left edge
     * @param right  the quad's right edge
     * @param bottom the quad's bottom edge
     * @param top    the quad's top edge
     * @param z      the plane the quad lies on
     * @param alpha  the vertex alpha, {@code 0..255}
     */
    private static void write(PoseStack.Pose pose, VertexConsumer buffer, float left, float right, float bottom,
                              float top, float z, int alpha) {
        vertex(buffer, pose, left, bottom, z, 0.0F, 1.0F, alpha);
        vertex(buffer, pose, right, bottom, z, 1.0F, 1.0F, alpha);
        vertex(buffer, pose, right, top, z, 1.0F, 0.0F, alpha);
        vertex(buffer, pose, left, top, z, 0.0F, 0.0F, alpha);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                               int alpha) {
        buffer.addVertex(pose, x, y, z)
                .setColor(255, 255, 255, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }

    private static void reportOnce(String key, String message) {
        if (REPORTED.add(key)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }

    /** Forgets the reported overlays, the lens rectangles and every smoothed parallax offset. */
    public static void invalidate() {
        REPORTED.clear();
        RECTS.clear();
        ScopeParallaxController.instance().reset();
    }
}
