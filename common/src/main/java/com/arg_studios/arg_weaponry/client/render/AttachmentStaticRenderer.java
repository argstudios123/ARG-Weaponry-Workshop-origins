package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderTypes;
import com.arg_studios.arg_weaponry.item.AttachmentItem;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/**
 * Draws a standalone attachment item as a static Bedrock model.
 *
 * <p>Weapons go through {@link WeaponStaticRenderer} because they also draw installed attachments. An attachment item
 * is one model of its own, so this renderer submits that geometry with the same item-space normalisation weapons use
 * ({@link ViewBoneTransform#applyStaticItem}) and the attachment body's cutout pipeline.</p>
 */
public final class AttachmentStaticRenderer implements SpecialModelRenderer<AttachmentStaticRenderer.Target> {

    public static final AttachmentStaticRenderer INSTANCE = new AttachmentStaticRenderer();

    /**
     * @param item    the attachment item
     * @param model   its resolved geometry
     * @param texture its uploaded texture
     */
    public record Target(AttachmentItem item, WeaponModel model, Identifier texture) {
    }

    private AttachmentStaticRenderer() {
    }

    @Override
    public void submit(@Nullable Target target, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
                       int lightCoords, int overlayCoords, boolean hasFoil, int outlineColor) {
        if (target == null || poseStack == null || submitNodeCollector == null || target.model() == null
                || target.texture() == null) {
            return;
        }
        poseStack.pushPose();
        try {
            ViewBoneTransform.applyStaticItem(poseStack);
            RenderType body = AttachmentRenderTypes.body(target.texture());
            for (ModelBone root : target.model().roots()) {
                submitBone(root, poseStack, submitNodeCollector, body, lightCoords);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void submitBone(ModelBone bone, PoseStack poseStack, SubmitNodeCollector collector,
                                   RenderType renderType, int lightCoords) {
        poseStack.pushPose();
        try {
            AnimatedBoneTransform.apply(poseStack, bone, null);
            for (BoneMesh mesh : bone.meshes()) {
                switch (mesh.source()) {
                    case CUBE -> BedrockCubeRenderer.submit(mesh, poseStack, collector, renderType, lightCoords);
                    case POLY_MESH -> PolyMeshRenderer.submit(mesh, poseStack, collector, renderType, lightCoords);
                }
            }
            for (ModelBone child : bone.children()) {
                submitBone(child, poseStack, collector, renderType, lightCoords);
            }
        } finally {
            poseStack.popPose();
        }
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
    }

    @Override
    public @Nullable Target extractArgument(ItemStack stack) {
        return null;
    }
}
