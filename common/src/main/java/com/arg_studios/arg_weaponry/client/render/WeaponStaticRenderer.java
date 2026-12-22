package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.features.model_part_visibility.GunLiveState;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.joml.Vector3fc;

import java.util.function.Consumer;
import java.util.function.Supplier;


public final class WeaponStaticRenderer implements SpecialModelRenderer<WeaponStaticRenderer.Target> {
    public static final WeaponStaticRenderer INSTANCE = new WeaponStaticRenderer();
    /**
     * What a static weapon layer draws.
     *
     * <p>The attachment tree and the ammunition count travel with the target because the stack is only available where
     * vanilla hands it over - the item model's {@code update}. Carrying the resolved values here keeps the submit phase
     * free of any player lookup, so a dropped weapon, a shelved weapon and another player's weapon each draw their own
     * configuration - and a {@code model_part_visibility} rule conditioned on what is fitted or on {@code ammoCount} sees
     * exactly that stack's state.</p>
     *
     * @param item        the weapon item
     * @param model       its resolved geometry
     * @param texture     its uploaded texture
     * @param attachments the attachments installed on the stack this target was built for
     * @param ammoCount   the ammunition count of that stack, or the value that means "not known"
     * @param liveState   the live gun state this display context knows, never {@code null}
     */
    public record Target(WeaponItem item, WeaponModel model, Identifier texture,
                         com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments,
                         int ammoCount, GunLiveState liveState) {

        public Target {
            attachments = attachments == null
                    ? com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree.EMPTY : attachments;
            liveState = liveState == null ? GunLiveState.UNKNOWN : liveState;
        }

        /**
         * A target that knows the stack's attachments and ammunition count, but no live gun state.
         *
         * @param item        the weapon item
         * @param model       its resolved geometry
         * @param texture     its uploaded texture
         * @param attachments the attachments installed on the stack this target was built for
         * @param ammoCount   the ammunition count of that stack, or the value that means "not known"
         */
        public Target(WeaponItem item, WeaponModel model, Identifier texture,
                      com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments, int ammoCount) {
            this(item, model, texture, attachments, ammoCount, GunLiveState.UNKNOWN);
        }

        /**
         * A target whose stack state is only partly known: the attachments are drawn, and a rule that asks about the
         * ammunition count is skipped rather than guessed.
         *
         * @param item        the weapon item
         * @param model       its resolved geometry
         * @param texture     its uploaded texture
         * @param attachments the attachments installed on the stack this target was built for
         */
        public Target(WeaponItem item, WeaponModel model, Identifier texture,
                      com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree attachments) {
            this(item, model, texture, attachments,
                    com.arg_studios.arg_weaponry.features.model_part_visibility.RenderState.UNKNOWN_AMMO_COUNT);
        }
    }

    private WeaponStaticRenderer() {
    }

    @Override
    public void submit(@Nullable Target target, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
                       int lightCoords, int overlayCoords, boolean hasFoil, int outlineColor) {
        if (target == null || poseStack == null || submitNodeCollector == null) {
            return;
        }
        poseStack.pushPose();
        try {
            // Bedrock model units -> item block space, the one Bedrock X handedness conversion, and the alignment of the
            // model's item origin (the centre of the 16-unit block) onto (0, 0, 0) - exactly what Blockbench's Display mode
            // does with Project.model_3d. The display-context transform is already in the pose stack; the first-person 0.42
            // scale and default_view anchor are not part of a static display context.
            ViewBoneTransform.applyStaticItem(poseStack);
            WeaponRenderer.submitStatic(target.item(), poseStack, submitNodeCollector, lightCoords,
                    target.attachments(), target.ammoCount(), target.liveState());
        } finally {
            poseStack.popPose();
        }
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        // The layer carries the per-model extents (see extents); a renderer-wide constant would be wrong for every model whose
        // geometry is not a unit cube.
    }

    @Override
    public @Nullable Target extractArgument(ItemStack stack) {
        // Only the baked-JSON path uses this; this renderer is installed directly by WeaponStaticItemModel.
        return null;
    }

    /**
     * @param model a weapon model, may be {@code null}
     * @return a supplier of that model's bounding-box corners, in the space this renderer draws in
     */
    public static Supplier<Vector3fc[]> extents(WeaponModel model) {
        return () -> extentsOf(model);
    }

    /**
     * The eight corners of the model's real bounding box, transformed into the renderer's space.
     *
     * <p>Vanilla uses the reported extents for the dropped-item hover height ({@code ItemEntityRenderer}), the shelf alignment
     * and stacking ({@code ShelfRenderer}) and the oversized-GUI bounds, so a box that matches the geometry keeps a dropped gun
     * sitting on the ground and a shelved gun resting on the shelf. The box is built from the drawn vertices themselves - every
     * mesh corner after its authored bone chain - by {@link WeaponStaticBounds}, not from the bone pivots: a weapon's stock,
     * muzzle and sights routinely extend far past the pivots, and a pivot box would report a completely different height than
     * the model the player sees.</p>
     *
     * @param model a weapon model, may be {@code null}
     * @return the corners, or an empty array when the model has no drawable geometry
     */
    public static Vector3fc[] extentsOf(WeaponModel model) {
        return WeaponStaticBounds.of(model);
    }

    /** @return how many models have cached extents; for diagnostics and tests. */
    public static int cachedExtentCount() {
        return WeaponStaticBounds.cachedCount();
    }

    /** Forgets the computed extents, e.g. on a resource reload. */
    public static void clearExtents() {
        WeaponStaticBounds.clear();
    }
}
