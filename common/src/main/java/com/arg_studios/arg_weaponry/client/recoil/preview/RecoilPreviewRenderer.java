package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.client.aiming.WeaponAiming;
import com.arg_studios.arg_weaponry.client.recoil.SustainedRecoilController;
import com.arg_studios.arg_weaponry.client.recoil.WeaponRecoilPose;
import com.arg_studios.arg_weaponry.client.render.PlayerArmRig;
import com.arg_studios.arg_weaponry.client.render.ViewPlacement;
import com.arg_studios.arg_weaponry.client.render.WeaponRenderer;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.aiming.AdsConstraint;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Draws the selected weapon through the real first-person renderer while the previewer is open.
 *
 * <p>This is a substitution at the single existing render entry point, not a second renderer. It resolves the same
 * display, model, texture, anchor placement, aiming placement and ADS pose constraint as gameplay, and applies the
 * preview session's {@link SustainedRecoilController.Offsets} through the same {@link WeaponRecoilPose} helper the
 * gameplay pass uses.</p>
 *
 * <p>Three things are deliberately absent while previewing:</p>
 * <ul>
 *   <li>the per-shot kickback and the player-view layers, because they belong to the equipped weapon's actual shots and
 *   are not part of {@code sustained_firing_recoil};</li>
 *   <li>weapon sway and the camera-bone animation, which are driven by the player's live mouse and equipped weapon, not by
 *   the previewed one; keeping them out makes the recoil readable and avoids borrowing another weapon's motion.</li>
 * </ul>
 *
 * <p>Nothing is written to the player, the equipped stack, the visual-weapon registry, the recoil controllers or any
 * cache. The method returns {@code false} only when the preview is not active; while the previewer is open it owns the
 * first-person pass even if the selected weapon cannot be resolved, so the equipped weapon can never appear instead.</p>
 */
public final class RecoilPreviewRenderer {

    private RecoilPreviewRenderer() {
    }

    /**
     * Submits the preview weapon, when the previewer owns this frame.
     *
     * @param playerState the frame's player render state
     * @param cameraState the camera render state, the source of camera space
     * @param collector   the first-person submit node collector
     * @return {@code true} when the preview drew the frame and the gameplay pass must stop
     */
    public static boolean render(PlayerRenderState playerState, CameraRenderState cameraState,
                                 SubmitNodeCollector collector) {
        RecoilPreview preview = RecoilPreview.instance();
        if (!preview.isActive()) {
            return false;
        }
        if (playerState == null || cameraState == null || collector == null) {
            return true;
        }
        RecoilPreview.Weapon weapon = preview.selectedWeapon();
        RecoilPreviewSession session = preview.session();
        if (weapon == null || session == null || playerState.avatarRenderState == null) {
            // The preview still owns the pass: drawing nothing is safer than letting the equipped weapon appear behind the
            // panel while the selected preview cannot be resolved.
            return true;
        }

        WeaponItem item = weapon.item();
        float partialTick = cameraState.cameraEntityPartialTicks;
        int lightCoords = playerState.avatarRenderState.lightCoords;
        WeaponModel model = WeaponAiming.modelFor(item);
        float aimProgress = (float) session.easedAimProgress(partialTick);

        // The pose is the selected weapon's own animated pose, constrained by the same ADS implementation gameplay uses.
        // The preview progress is passed explicitly, so no gameplay aiming state is read.
        WeaponPose pose = preview.poseFor(partialTick);
        if (pose != null && weapon.definition().aiming() != null) {
            pose = AdsConstraint.apply(pose, model, weapon.definition().aiming().adsConstraint(), aimProgress);
        }

        Matrix4f placement = model == null ? null
                : ViewPlacement.placement(model, ModelBoneNames.DEFAULT_VIEW);
        if (aimProgress > 0.0F && WeaponAiming.hasAimingBone(model)) {
            placement = ViewPlacement.blend(placement,
                    ViewPlacement.placement(model, ModelBoneNames.AIMING_VIEW), aimProgress);
        }

        PoseStack poseStack = cameraSpace(cameraState);
        PlayerArmRig.Rig armRig = PlayerArmRig.Rig.of(playerState.avatarRenderState);
        poseStack.pushPose();
        try {
            SustainedRecoilController.Offsets offsets = session.sample(partialTick);
            WeaponRecoilPose.apply(poseStack, placement, offsets.backwardBlocks(), offsets.verticalModelUnits(),
                    offsets.pitchDegrees());
            WeaponRenderer.submitFirstPerson(item, poseStack, collector, lightCoords, pose, armRig, placement,
                    List.of());
            // The preview owns this frame even when the selected weapon's resources are broken; falling back to the
            // gameplay pass would show the equipped weapon instead of the selected one.
            return true;
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * @param cameraState the frame's camera render state
     * @return a fresh pose stack in camera space, built from the same inverse view rotation the gameplay pass uses
     */
    private static PoseStack cameraSpace(CameraRenderState cameraState) {
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(new Matrix4f(cameraState.viewRotationMatrix).invert());
        return poseStack;
    }
}
