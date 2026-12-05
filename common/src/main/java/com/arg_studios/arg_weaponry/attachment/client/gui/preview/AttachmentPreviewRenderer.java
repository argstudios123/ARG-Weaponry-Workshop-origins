package com.arg_studios.arg_weaponry.attachment.client.gui.preview;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderTypes;
import com.arg_studios.arg_weaponry.client.render.BedrockCubeRenderer;
import com.arg_studios.arg_weaponry.client.render.AnimatedBoneTransform;
import com.arg_studios.arg_weaponry.client.render.PolyMeshRenderer;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import org.joml.Matrix4f;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws the selected attachment's model in the customization panel.
 *
 * <p>A picture-in-picture renderer, exactly like the display editor's preview: vanilla renders it into its own texture and
 * composites it into the GUI rectangle, so the preview never touches the world, the camera, the held weapon or the first-person
 * pass. It deliberately does not call {@code WeaponRenderer} or {@code AttachmentRenderer} - the geometry is submitted with the
 * two primitive renderers those classes use ({@code BedrockCubeRenderer} / {@code PolyMeshRenderer}) and the attachment
 * subsystem's own render type, so nothing about weapon rendering changes and an installed attachment's world transform is
 * untouched.</p>
 *
 * <h2>Failure</h2>
 * <p>A broken model or a missing texture leaves the rectangle empty and is reported once; a preview must never take a frame
 * down.</p>
 */
public final class AttachmentPreviewRenderer extends PictureInPictureRenderer<AttachmentPreviewState> {

    /** Fully lit, so the optic reads the same in a dark room and in daylight. */
    private static final int LIGHT = 0xF000F0;

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    @Override
    protected String getTextureLabel() {
        return "ARG attachment preview";
    }

    @Override
    public Class<AttachmentPreviewState> getRenderStateClass() {
        return AttachmentPreviewState.class;
    }

    @Override
    protected void renderToTexture(AttachmentPreviewState state, PoseStack poseStack, SubmitNodeCollector collector) {
        if (state == null || state.model() == null || state.texture() == null || state.framing() == null) {
            return;
        }
        if (!state.framing().drawable()) {
            return;
        }
        try {
            // The PIP base already flipped Z; this yields +Y up and +Z toward the viewer, like the GUI item atlas.
            poseStack.scale(1.0F, -1.0F, -1.0F);
            float scale = state.framing().scale();
            poseStack.scale(scale, scale, scale);
            poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(state.framing().yaw()))
                    .rotateX((float) Math.toRadians(state.framing().pitch())));
            poseStack.translate(-state.framing().centreX(), -state.framing().centreY(), -state.framing().centreZ());
            for (ModelBone root : state.model().roots()) {
                submitBone(root, poseStack, collector, AttachmentRenderTypes.body(state.texture()));
            }
        } catch (RuntimeException exception) {
            if (REPORTED.add(String.valueOf(state.texture()))) {
                Constants.LOG.warn("[ARG] The attachment preview could not be drawn: {}", exception.getMessage());
            }
        }
    }

    /**
     * Submits one bone and its children, with the authored transform only.
     *
     * @param bone      the bone
     * @param poseStack the pose stack, already framed
     * @param collector the PIP submit collector
     * @param renderType the attachment render type
     */
    private static void submitBone(ModelBone bone, PoseStack poseStack, SubmitNodeCollector collector,
                                   net.minecraft.client.renderer.rendertype.RenderType renderType) {
        poseStack.pushPose();
        try {
            AnimatedBoneTransform.apply(poseStack, bone, null);
            for (BoneMesh mesh : bone.meshes()) {
                switch (mesh.source()) {
                    case CUBE -> BedrockCubeRenderer.submit(mesh, poseStack, collector, renderType, LIGHT);
                    case POLY_MESH -> PolyMeshRenderer.submit(mesh, poseStack, collector, renderType, LIGHT);
                }
            }
            for (ModelBone child : bone.children()) {
                submitBone(child, poseStack, collector, renderType);
            }
        } finally {
            poseStack.popPose();
        }
    }
}
