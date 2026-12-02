package com.arg_studios.arg_weaponry.client.recoil;

import com.arg_studios.arg_weaponry.client.render.ViewBoneTransform;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The single application point of the weapon-pose recoil channels.
 *
 * <p>Gameplay ({@code FirstPersonWeaponPass}) and the sustained-recoil previewer both call this method, so the two cannot
 * drift apart: the preview cannot show a different backward axis, a different model-unit conversion or a different pitch
 * direction than the weapon experiences while firing. The composition and its order are exactly those the gameplay pass
 * has always used:</p>
 * <ol>
 *   <li>backward displacement along the placement's own longitudinal axis, in blocks;</li>
 *   <li>vertical displacement authored in model units, converted once with the renderer's model-to-view scale;</li>
 *   <li>muzzle rotation around the camera-space X axis, in degrees.</li>
 * </ol>
 *
 * <p>This helper only touches the pose stack. It never reads or writes recoil state, player angles or weapon data.</p>
 */
public final class WeaponRecoilPose {

    private WeaponRecoilPose() {
    }

    /**
     * Applies one frame's recoil displacement and rotation to a camera-space weapon pose.
     *
     * @param poseStack             the camera-space pose stack
     * @param placement             the placement the weapon is drawn with, source of the backward axis; may be
     *                              {@code null} for an identity placement
     * @param backwardBlocks        backward displacement in blocks
     * @param verticalModelUnits    vertical displacement in model units
     * @param pitchDegrees          muzzle rotation in degrees
     */
    public static void apply(PoseStack poseStack, Matrix4f placement, float backwardBlocks,
                             float verticalModelUnits, float pitchDegrees) {
        if (poseStack == null) {
            return;
        }
        if (backwardBlocks != 0.0F) {
            Vector3f backward = WeaponKickbackAxis.offset(placement, backwardBlocks);
            poseStack.translate(backward.x, backward.y, backward.z);
        }
        if (verticalModelUnits != 0.0F) {
            // The authored vertical channel is in model units. Convert it with the same model-to-view scale the geometry
            // uses, once, at the render boundary; the camera-space translation is then in blocks.
            float verticalBlocks = verticalModelUnits
                    * ViewBoneTransform.SCALE / ViewBoneTransform.MODEL_UNITS_PER_BLOCK;
            poseStack.translate(0.0F, verticalBlocks, 0.0F);
        }
        if (pitchDegrees != 0.0F) {
            // Sustained pitch is part of the weapon pose, exactly as in Point Blank's GunRecoilAnimationController:
            // it rotates the gun around the camera-space X axis and never touches the player's view angles.
            poseStack.mulPose(new Matrix4f().rotationX((float) Math.toRadians(pitchDegrees)));
        }
    }
}
