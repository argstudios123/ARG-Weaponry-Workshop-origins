package com.arg_studios.arg_weaponry.attachment.client.animation;

import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.ChannelKind;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseBlend;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lets the hand keyframes the Attachments screen authored drive the drawn hands.
 *
 * <h2>What this fixes</h2>
 * <p>While the screen is open its start/loop/end clips are the pose that is drawn, but the arms of that pose are still
 * owned by the grip composition ({@code GripPoseRuntime} -> {@code ArmPoseComposition}): it derives the arm channels
 * from the installed attachment's locator and from the weapon's <em>rest</em> pose, and only hands a channel over to the
 * authored frame in proportion to the clip's coverage and to how far that frame deviates from the rest. When the grip is
 * not applied - which is exactly what the screen asks for, so the support arm stops sticking to the locator - the
 * composition has no base to give the arm, so its fallback is the rest pose: the support hand sits at the weapon's
 * default position beside the magazine and the screen's own hand keyframes never reach the drawn arm.</p>
 *
 * <h2>What this does</h2>
 * <p>It overlays the authored arm channels of the screen's own pose onto the composed pose, channel by channel, for the
 * arm bones only, weighted by the clip's coverage and by the screen's hand weight.</p>
 * <ul>
 *     <li>weight {@code 0} returns the composed pose untouched, so the hand still on the grip (or the gameplay pose) is
 *     drawn exactly as before - that is the state before the screen's clips start and after they have handed the arm
 *     back;</li>
 *     <li>weight {@code 1} draws the authored frame; a channel the clip does not key keeps the composed value;</li>
 *     <li>a clip that authors no hand keyframes at all has no arm coverage, so nothing is overlaid and the current
 *     behaviour is kept;</li>
 *     <li>the authored channels are absolute (the space the clips are authored in), never a delta against the rest pose,
 *     so the placement the creator keyed is the placement that is drawn.</li>
 * </ul>
 *
 * <p>Pure: no clock, no Minecraft type. Pose in, pose out, asserted headlessly.</p>
 */
public final class AttachmentScreenHands {

    /** The scale a channel that neither pose animates is measured from: the identity multiplier. */
    private static final Vec3 UNIT_SCALE = new Vec3(1.0F, 1.0F, 1.0F);

    private AttachmentScreenHands() {
    }

    /**
     * Overlays the screen's authored hand keyframes on a pose that has already been composed for the screen.
     *
     * @param composed the pose the grip composition produced this frame, may be {@code null}
     * @param authored the pose the screen timeline produced this frame - the pose whose arm channels are the authored
     *                 placement, including the locomotion and jump layer composed over it - may be {@code null}
     * @param coverage how much of every arm channel the screen clips move this frame, may be {@code null}
     * @param weight   how much of the screen's hand placement to draw, {@code 0..1}
     * @return the pose to draw; {@code composed} itself when nothing is overlaid
     */
    public static WeaponPose apply(WeaponPose composed, WeaponPose authored, BoneInfluence coverage, float weight) {
        float amount = clamp(weight);
        if (composed == null) {
            return null;
        }
        if (authored == null || authored.isEmpty() || coverage == null || coverage.isEmpty() || amount <= 0.0F) {
            return composed;
        }
        Map<String, SampledBone> bones = new LinkedHashMap<>(composed.bones());
        boolean overlaid = false;
        for (Map.Entry<String, SampledBone> entry : authored.bones().entrySet()) {
            String bone = entry.getKey();
            if (!ModelBoneNames.isArmBone(bone)) {
                // Only the player's arms belong to this layer: the weapon, its root, bolt, magazine and the camera are the
                // clips' own business and the composition already drew them.
                continue;
            }
            float positionWeight = amount * coverage.weight(bone, ChannelKind.POSITION);
            float rotationWeight = amount * coverage.weight(bone, ChannelKind.ROTATION);
            float scaleWeight = amount * coverage.weight(bone, ChannelKind.SCALE);
            if (positionWeight <= 0.0F && rotationWeight <= 0.0F && scaleWeight <= 0.0F) {
                continue;
            }
            SampledBone target = entry.getValue();
            SampledBone drawn = composed.bone(bone);
            Vec3 position = target.position() == null ? channel(drawn, ChannelKind.POSITION)
                    : lerp(channel(drawn, ChannelKind.POSITION), target.position(), positionWeight);
            Vec3 rotation = target.rotation() == null ? channel(drawn, ChannelKind.ROTATION)
                    : WeaponPoseBlend.blendRotation(channel(drawn, ChannelKind.ROTATION), target.rotation(),
                    rotationWeight);
            Vec3 scale = target.scale() == null ? channel(drawn, ChannelKind.SCALE)
                    : lerp(channel(drawn, ChannelKind.SCALE), target.scale(), scaleWeight);
            bones.put(bone, new SampledBone(bone, rotation, position, scale == null ? UNIT_SCALE : scale));
            overlaid = true;
        }
        if (!overlaid) {
            return composed;
        }
        return new WeaponPose(composed.animationName(), composed.timeSeconds(), bones, composed.issues());
    }

    /**
     * @param bone a drawn bone, may be {@code null}
     * @param kind the channel
     * @return that channel's value, or {@code null} when the pose does not animate it
     */
    private static Vec3 channel(SampledBone bone, ChannelKind kind) {
        return bone == null ? null : bone.channel(kind);
    }

    /**
     * Interpolates one channel from what was drawn towards the authored value.
     *
     * <p>A channel the composed pose does not animate contributes the model's own rest value - a zero offset for a
     * position, the identity multiplier for a scale - exactly like {@link WeaponPoseBlend#blendRotation} treats a missing
     * rotation as the identity delta. The blend therefore never invents a third value: at {@code 0} it is what was drawn
     * and at {@code 1} it is the authored value.</p>
     *
     * @param from   the drawn value, may be {@code null} for the rest value
     * @param to     the authored value, never {@code null}
     * @param weight the blend position, {@code 0..1}
     * @return the interpolated value
     */
    private static Vec3 lerp(Vec3 from, Vec3 to, float weight) {
        Vec3 start = from == null ? Vec3.ZERO : from;
        if (weight <= 0.0F) {
            return start;
        }
        if (weight >= 1.0F) {
            return to;
        }
        return new Vec3(start.x() + (to.x() - start.x()) * weight,
                start.y() + (to.y() - start.y()) * weight,
                start.z() + (to.z() - start.z()) * weight);
    }

    private static float clamp(float weight) {
        return Float.isFinite(weight) ? Math.max(0.0F, Math.min(1.0F, weight)) : 0.0F;
    }
}
