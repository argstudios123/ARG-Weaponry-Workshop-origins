package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames.ArmSide;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.EnumSet;


public final class PlayerArmRig {

    /** Sides whose solved placement has already been written to the log since the last resource reload. */
    private static final EnumSet<ArmSide> reportedSubmits = EnumSet.noneOf(ArmSide.class);

    private static boolean reportedMissing;

    private PlayerArmRig() {
    }

    /**
     * Everything one arm submit needs, resolved once per rendered frame from the frame's render state.
     *
     * <p>These are exactly the values vanilla's own first-person pass uses
     * ({@code FirstPersonHandsAndItemsRenderer} reads {@code avatarRenderState.skin},
     * {@code showRightSleeve}/{@code showLeftSleeve} and the avatar renderer), which is what makes classic and slim
     * skins, custom skins and the sleeve settings work without any assumption about arm width.</p>
     *
     * @param skin        the player's skin, whose {@code model()} reports classic or slim
     * @param rightSleeve whether the right sleeve layer is shown
     * @param leftSleeve  whether the left sleeve layer is shown
     */
    public record Rig(PlayerSkin skin, boolean rightSleeve, boolean leftSleeve) {

        /**
         * Builds the rig of one frame, or {@code null} when the frame has no avatar to take a skin from.
         *
         * <p>Only the skin and the two sleeve flags are needed: the geometry comes from
         * {@link PlayerArmModels#get(net.minecraft.world.entity.player.PlayerModelType)}, which picks the classic or slim
         * layer from {@code skin.model()}. The frame's {@code AvatarRenderer} is deliberately no longer used - see
         * {@link PlayerArmModels} for why sharing its model parts was the source of the unwanted arm transformations.</p>
         *
         * @param state the avatar render state of the local player, may be {@code null}
         * @return the rig, or {@code null} when arms cannot be drawn this frame
         */
        public static Rig of(AvatarRenderState state) {
            if (state == null || state.skin == null || state.skin.body() == null) {
                return null;
            }
            return new Rig(state.skin, state.showRightSleeve, state.showLeftSleeve);
        }
    }

    /**
     * Draws the skin arm of one side at the current pose.
     *
     * <p>The caller has already applied the bone's transform, so this method only measures the native arm, solves the
     * placement against that bone's reference cube, applies it and submits the arm. The pose stack is popped and the
     * player-model values {@code renderHand} writes for the <em>other</em> limb are restored; the submitted arm keeps
     * the state the placement was solved for - see the class documentation for why that is required.</p>
     *
     * @param rig         the frame's arm rig, may be {@code null} when the frame has no avatar
     * @param side        the arm to draw, never {@link ArmSide#NONE}
     * @param bone        the arm rig bone whose cubes are the reference frame
     * @param poseStack   the pose stack positioned at the arm bone
     * @param collector   the submit node collector of the first-person pass
     * @param lightCoords the packed light of the player
     * @return {@code true} when an arm was submitted
     */
    public static boolean submit(Rig rig, ArmSide side, ModelBone bone, PoseStack poseStack,
                                 SubmitNodeCollector collector, int lightCoords) {
        if (side == null || side == ArmSide.NONE || poseStack == null || collector == null) {
            return false;
        }
        if (rig == null) {
            reportMissing("this frame has no avatar render state");
            return false;
        }
        if (rig.skin() == null || rig.skin().body() == null || rig.skin().body().texturePath() == null) {
            reportMissing("the player has no skin texture");
            return false;
        }
        PlayerModel model = PlayerArmModels.get(rig.skin().model());
        if (model == null) {
            reportMissing("a private player model for the " + rig.skin().model() + " skin type could not be baked");
            return false;
        }
        ArmPlacement.Box reference = ArmPlacement.referenceBox(bone);
        if (reference == null) {
            reportMissing("the arm rig bone '" + bone.name() + "' carries no cube geometry to align with");
            return false;
        }

        boolean rightArm = side == ArmSide.RIGHT;
        ModelPart arm = rightArm ? model.rightArm : model.leftArm;
        ModelPart sleeve = rightArm ? model.rightSleeve : model.leftSleeve;
        boolean showSleeve = rightArm ? rig.rightSleeve() : rig.leftSleeve();

        // The pose the placement is solved for is the pose that will be drawn. Nothing can change it afterwards,
        // because these model parts belong to this class alone (PlayerArmModels).
        resetToPlacedPose(arm);
        sleeve.visible = showSleeve;
        // Measured with the sleeve hidden: the sleeve is inflated by a quarter of a pixel on every side, so including it would
        // report an arm that is 4.5 x 12.5 x 4.5 pixels instead of the authored 4 x 12 x 4 - the exact box the arm rig bone
        // declares. The centre would not move, but a box that does not describe the arm is the kind of error that turns into a
        // visible offset the day a pack authors an asymmetric rig.
        ArmPlacement.Box nativeBox = measuredArmBox(arm, sleeve);
        ArmPlacement.Placement placement = ArmPlacement.solve(reference, nativeBox);
        if (placement == null) {
            reportMissing("the native arm geometry could not be measured");
            return false;
        }

        poseStack.pushPose();
        try {
            placement.apply(poseStack);
            arm.visible = true;
            // Submitted directly instead of through AvatarRenderer#renderRightHand, so vanilla's own hand posing (the
            // +-0.1 radian lean and the forced sleeve flags) never reaches this model part. The render type, the light
            // and the overlay match what renderHand uses, so the arm looks exactly like the vanilla first-person arm.
            // Cutout, the same family the weapon uses. A translucent pass is drawn after the cutout weapon without writing
            // depth, so an arm that is behind the receiver was still drawn on top of it - the reported "the arm lies across
            // the gun". Skin textures are opaque, so nothing is lost by cutting them out instead.
            collector.submitModelPart(arm, poseStack, RenderTypes.entityCutout(rig.skin().body().texturePath()),
                    lightCoords, OverlayTexture.NO_OVERLAY, null);
        } finally {
            poseStack.popPose();
        }
        reportPlacement(rig, side, bone, placement, showSleeve);
        return true;
    }

    /**
     * Puts one arm into the pose the placement is derived for: the model's initial arm pose with no lean.
     *
     * <p>{@code renderHand} resets the pose itself and then applies a {@code +-0.1} radian {@code zRot} lean. That lean
     * tilts the arm about the shoulder and would move its centre out of the reference cube, so it is cleared here -
     * the same thing TaCZ's {@code RenderHelper#resetFirstPersonArmLean} does - which keeps the measured box, the
     * solved placement and the drawn pose identical.</p>
     *
     * @param arm the arm part about to be submitted
     */
    private static void resetToPlacedPose(ModelPart arm) {
        arm.resetPose();
        arm.zRot = 0.0F;
    }

    /**
     * Measures the arm box Minecraft's own player model defines, in blocks, with the pose created by
     * {@link #resetToPlacedPose(ModelPart)}.
     *
     * <p>{@code ModelPart#getExtentsForGui} is the only public API that reports a part's geometry with the part's own
     * transform applied, and it reports it in the same unit Minecraft draws it in: {@code ModelPart.Vertex#worldX}
     * divides by 16 and {@code translateAndRotate} translates by {@code x / 16}. That is why the result is in blocks
     * and why {@link ArmPlacement} has to convert it. The sleeve child is included by that API, but it is inflated
     * symmetrically, so it cannot move the centre the placement uses.</p>
     *
     * @param arm the arm part
     * @return the box, or {@code null} when the part reports no geometry
     */
    private static ArmPlacement.Box measuredArmBox(ModelPart arm, ModelPart sleeve) {
        boolean wasVisible = sleeve.visible;
        sleeve.visible = false;
        try {
            return measuredBox(arm);
        } finally {
            sleeve.visible = wasVisible;
        }
    }

    /**
     * Measures an arm part, including whatever children are visible.
     *
     * @param arm the arm part
     * @return the box, or {@code null} when the part reports no geometry
     */
    private static ArmPlacement.Box measuredBox(ModelPart arm) {
        float[] bounds = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        arm.getExtentsForGui(new PoseStack(), corner -> {
            bounds[0] = Math.min(bounds[0], corner.x());
            bounds[1] = Math.min(bounds[1], corner.y());
            bounds[2] = Math.min(bounds[2], corner.z());
            bounds[3] = Math.max(bounds[3], corner.x());
            bounds[4] = Math.max(bounds[4], corner.y());
            bounds[5] = Math.max(bounds[5], corner.z());
        });
        if (!Float.isFinite(bounds[0]) || bounds[0] > bounds[3]) {
            return null;
        }
        return new ArmPlacement.Box(new Vec3(bounds[0], bounds[1], bounds[2]),
                new Vec3(bounds[3], bounds[4], bounds[5]));
    }

    /**
     * Reports the solved placement of one side once, so a log shows exactly which numbers the arm is drawn with.
     *
     * @param rig         the frame's arm rig
     * @param side        the arm that was submitted
     * @param bone        its rig bone
     * @param placement   the solved placement
     * @param showSleeve  whether the sleeve was submitted
     */
    private static void reportPlacement(Rig rig, ArmSide side, ModelBone bone, ArmPlacement.Placement placement,
                                        boolean showSleeve) {
        if (!reportedSubmits.add(side)) {
            return;
        }
        PlayerModelType type = rig.skin().model();
        Vec3 referenceCentre = placement.reference().centre();
        Vec3 referenceSize = placement.reference().size();
        Vec3 nativeCentre = placement.nativeBox().centre();
        Vec3 nativeSize = placement.nativeBox().size();
        Vec3 offset = placement.offset();
        Constants.LOG.info("[ARG] First-person {} arm '{}' is drawn from the player skin: skin model {}, sleeve {}, "
                        + "reference cube {} x {} x {} at ({}, {}, {}), native arm {} x {} x {} blocks at ({}, {}, {}), "
                        + "unit scale {}, offset ({}, {}, {})",
                side, bone.name(), type == null ? "unknown" : type, showSleeve,
                referenceSize.x(), referenceSize.y(), referenceSize.z(),
                referenceCentre.x(), referenceCentre.y(), referenceCentre.z(),
                nativeSize.x(), nativeSize.y(), nativeSize.z(),
                nativeCentre.x(), nativeCentre.y(), nativeCentre.z(),
                placement.scale(), offset.x(), offset.y(), offset.z());
    }

    private static void reportMissing(String reason) {
        if (!reportedMissing) {
            reportedMissing = true;
            Constants.LOG.warn("[ARG] Player-skin arms are unavailable because {}; the model's arm placeholder "
                    + "cubes stay hidden instead of being painted with the weapon texture", reason);
        }
    }

    /** Allows a resource reload to report the conditions again. */
    public static void resetDiagnostics() {
        reportedMissing = false;
        reportedSubmits.clear();
    }
}
