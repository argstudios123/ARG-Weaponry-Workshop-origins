package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderTypes;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityResolver;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderState;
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
 *
 * <h2>{@code model_part_visibility}</h2>
 * <p>This is the <em>standalone</em> render of an attachment: every display context of the item itself - first and third
 * person hand, GUI/inventory, ground, item frame/fixed, shelf, head - and the display editor's preview, which submits
 * through this same renderer. A bone the definition hides while the item is <em>not</em> on a gun
 * ({@code "is_attached_to_the_weapon": false}) is therefore skipped here, and the identical model on a gun is drawn by
 * {@code AttachmentRenderer}, which asks the same {@link ModelPartVisibilityResolver} for the on-weapon answer. One
 * definition, one resolver, two states.</p>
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
        // Compiled once per attachment and model and shared with the on-weapon renderer, so the two states can never
        // disagree about which bones a model contains.
        ModelPartVisibilityResolver visibility = visibilityOf(target);
        poseStack.pushPose();
        try {
            ViewBoneTransform.applyStaticItem(poseStack);
            RenderType body = AttachmentRenderTypes.body(target.texture());
            for (ModelBone root : target.model().roots()) {
                submitBone(root, poseStack, submitNodeCollector, body, lightCoords, visibility);
            }
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * @param target a standalone attachment draw
     * @return the resolver of that attachment's {@code model_part_visibility} rules, never {@code null}
     */
    private static ModelPartVisibilityResolver visibilityOf(Target target) {
        AttachmentItem item = target.item();
        AttachmentDefinition definition = item == null ? null : item.definition();
        if (definition == null) {
            return ModelPartVisibilityResolver.none();
        }
        return ModelPartVisibilityResolver.of(definition.idString(), target.model(),
                () -> definition.feature(ModelPartVisibilityFeature.class));
    }

    private static void submitBone(ModelBone bone, PoseStack poseStack, SubmitNodeCollector collector,
                                   RenderType renderType, int lightCoords,
                                   ModelPartVisibilityResolver visibility) {
        poseStack.pushPose();
        try {
            AnimatedBoneTransform.apply(poseStack, bone, null);
            // [model_part_visibility] Hidden here means hidden with everything below it: the bone's cubes, its meshes
            // and every child bone. That is what keeps a standalone optic from showing the opaque plate its overlay
            // bone only exists to position.
            if (!visibility.isBoneVisible(bone.name(), RenderState.STANDALONE)) {
                return;
            }
            for (BoneMesh mesh : bone.meshes()) {
                switch (mesh.source()) {
                    case CUBE -> BedrockCubeRenderer.submit(mesh, poseStack, collector, renderType, lightCoords);
                    case POLY_MESH -> PolyMeshRenderer.submit(mesh, poseStack, collector, renderType, lightCoords);
                }
            }
            for (ModelBone child : bone.children()) {
                submitBone(child, poseStack, collector, renderType, lightCoords, visibility);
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
