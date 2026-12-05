package com.arg_studios.arg_weaponry.weapon.grip;

import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.ChannelKind;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseBlend;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.RotationConvention;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The one composition every rendered player arm goes through: <em>the dynamic grip base handing over to the authored
 * animation</em>.
 *
 * <h2>The model</h2>
 * <pre>
 *   FinalArmPose = locator base (refined by the grip override) handing over to the authored clip
 * </pre>
 * <p>Each term is a transform, not three unrelated numbers:</p>
 * <ul>
 *     <li><strong>The base</strong> is the installed attachment's {@code hand_grip} placement: the support arm's palm on the
 *     locator, oriented by the locator. For an arm the attachment does not place, the base is the weapon's authored rest pose
 *     - the pose the clips were authored against - so both arms share the same architecture and neither needs a locator.</li>
 *     <li><strong>The override offset</strong> is the weapon's {@code grip_pose_overrides} clip evaluated as a pose and
 *     expressed relative to the rest pose. It refines <em>where the grip is</em> for the installed attachment group; it is
 *     applied to the base, never to the authored animation, so an ordinary clip does not have to know it exists.</li>
 *     <li><strong>The authored clip</strong> is the pose the animation system produced. While it holds the rest pose it
 *     contributes nothing and the base is drawn; once it deliberately carries the arm away from the rest pose the base
 *     <em>yields</em> to it, so a reload or an inspection is drawn exactly as it is drawn without an attachment. The hand-over
 *     is a continuous function of the authored deviation, so the arm leaves and rejoins the locator along the animation's own
 *     curve and no frame can jump.</li>
 * </ul>
 *
 * <h2>Why the base yields instead of offsetting the authored pose</h2>
 * <p>The shipped clips are authored as <em>poses</em>: a reload keys {@code left_hand} to reach the magazine, and it is that
 * absolute pose that puts the hand on the magazine. Adding a constant locator offset on top of such a clip keeps the shape of
 * the movement but moves its whole path off the weapon - the hand reaches beside the magazine by the size of the offset. That
 * is what made the arms stop matching their authored animation as soon as a grip was installed. Here the authored frame is
 * what is drawn whenever the clip is away from rest, which is exactly the no-grip behaviour the animator authored, and the
 * locator is what is drawn whenever the clip is at rest.</p>
 *
 * <h2>Channels</h2>
 * <ul>
 *     <li><strong>Position</strong> is composed in parent space, which is the space the renderer's position channel already
 *     lives in, and the hand-over is a linear blend towards the authored value. A channel the clip does not key cannot reset
 *     the base.</li>
 *     <li><strong>Rotation</strong> is composed as a quaternion product, never by adding Euler angles, and the hand-over
 *     slerps towards the authored orientation.</li>
 *     <li><strong>Scale</strong> is multiplied per axis, and an authored stretch is finally drawn as authored instead of being
 *     replaced by the rest scale. Scale is never treated as a position and never forced to {@code (1, 1, 1)}.</li>
 * </ul>
 *
 * <p>Pure: no {@code PoseStack}, no client type, no clock. The whole composition is asserted headlessly against the shipped
 * M100 animation file.</p>
 */
public final class ArmPoseComposition {

    /** The identity of a scale channel: the authored scale, unchanged. */
    private static final Vec3 UNIT_SCALE = new Vec3(1.0F, 1.0F, 1.0F);

    /**
     * Position deviation, in model units, at which an authored track fully replaces the locator base.
     *
     * <p>Below {@link #POSITION_DEAD_ZONE} the track is held to be at rest and the locator base is drawn unchanged; between
     * the two the base yields along a zero-velocity curve. The shipped reload carries the support hand more than ten units
     * away from the rest pose, so it hands over within its first frames, while an idle clip - or a clip that only breathes a
     * few tenths of a unit - stays on the base and keeps the grip.</p>
     */
    private static final float POSITION_DEAD_ZONE = 0.1F;

    /** Everything this many units away from the rest position is fully authored. */
    private static final float POSITION_FULL = 4.0F;

    /** Rotation deviation, in degrees, below which an authored track is treated as holding the rest orientation. */
    private static final float ROTATION_DEAD_ZONE = 1.0F;

    /** Everything this many degrees away from the rest orientation is fully authored. */
    private static final float ROTATION_FULL = 24.0F;

    /** Scale deviation (the length of the difference from the rest scale triple) below which the rest scale is drawn. */
    private static final float SCALE_DEAD_ZONE = 0.02F;

    /** Everything this far from the rest scale is fully authored, so an intentional stretch is never normalised away. */
    private static final float SCALE_FULL = 0.2F;

    /** A reference scale component at or below this magnitude cannot define a ratio, so the offset stays the identity. */
    private static final float SCALE_EPSILON = 1.0E-6F;

    private ArmPoseComposition() {
    }

    /**
     * Composes the rendered arms of one weapon.
     *
     * @param model          the weapon model, used to find the bones the player arms are drawn at; may be {@code null}
     * @param authored       the pose the animation system produced this frame, may be {@code null}
     * @param reference      the rest pose the clips were authored against, may be {@code null}
     * @param base           the dynamic grip base channels, may be {@code null} (every arm then uses {@code reference})
     * @param override       the grip override clip's pose, may be {@code null}
     * @param coverage       how much of every bone and channel the visible clips currently move, may be {@code null}
     * @param overrideWeight how much of the override offset to apply, {@code 0..1}
     * @param gripWeight     how much of the composed pose to apply over the raw authored pose, {@code 0..1}
     * @return the pose to draw; the authored pose itself when nothing can be composed
     */
    public static WeaponPose compose(WeaponModel model, WeaponPose authored, WeaponPose reference, WeaponPose base,
                                     WeaponPose override, BoneInfluence coverage, float overrideWeight,
                                     float gripWeight) {
        WeaponPose source = authored == null ? WeaponPose.NONE : authored;
        float grip = clamp(gripWeight);
        if (model == null || grip <= 0.0F) {
            return source;
        }
        List<ModelBone> arms = armRigBones(model);
        if (arms.isEmpty()) {
            return source;
        }
        WeaponPose rest = reference == null ? WeaponPose.NONE : reference;
        WeaponPose basePose = base == null ? WeaponPose.NONE : base;
        WeaponPose overridePose = override == null ? WeaponPose.NONE : override;
        BoneInfluence influence = coverage == null ? BoneInfluence.NONE : coverage;
        float overrideAmount = clamp(overrideWeight);

        Map<String, SampledBone> bones = new LinkedHashMap<>(source.bones());
        for (ModelBone bone : arms) {
            bones.put(bone.name(), composeBone(bone, source.bone(bone.name()), rest.bone(bone.name()),
                    basePose.bone(bone.name()), overridePose.bone(bone.name()), influence, overrideAmount, grip));
        }
        return new WeaponPose(source.animationName(), source.timeSeconds(), bones, source.issues());
    }

    /**
     * Composes one arm bone.
     *
     * <p>The order is base, then the override offset, then the hand-over to the authored pose. Composing the override first
     * means it refines the grip the weapon actually has; the hand-over then replaces that grip with the authored frame in
     * proportion to how far the clip has carried the arm away from its rest pose, and the outer grip weight slerps towards the
     * raw authored channel so attaching or removing an attachment fades instead of snapping.</p>
     */
    private static SampledBone composeBone(ModelBone bone, SampledBone authored, SampledBone reference,
                                           SampledBone base, SampledBone override, BoneInfluence coverage,
                                           float overrideWeight, float gripWeight) {
        Vec3 authoredPositionChannel = channel(authored, ChannelKind.POSITION);
        Vec3 referencePositionChannel = channel(reference, ChannelKind.POSITION);
        Vec3 basePositionChannel = base == null ? null : base.position();
        Vec3 overridePositionChannel = channel(override, ChannelKind.POSITION);

        // A missing authored channel means "the clip leaves the rest value alone", which is a zero offset - not the authored
        // zero. That is the whole reason the reference pose is needed, and why a channel the clip does not key can never
        // replace the grip base.
        Vec3 referencePosition = referencePositionChannel == null ? Vec3.ZERO : referencePositionChannel;
        Vec3 authoredPosition = authoredPositionChannel == null ? referencePosition : authoredPositionChannel;
        Vec3 basePosition = basePositionChannel == null ? referencePosition : basePositionChannel;

        float positionWeight = coverage.weight(bone.name(), ChannelKind.POSITION);
        float rotationWeight = coverage.weight(bone.name(), ChannelKind.ROTATION);

        Vec3 gripPosition = basePosition;
        if (overridePositionChannel != null) {
            gripPosition = add(gripPosition,
                    scaled(subtract(overridePositionChannel, referencePosition), overrideWeight));
        }
        // The authored position this frame, with the clip's ownership applied, and then the locator offset next to it. The
        // offset is what fades, never the authored motion: at full yield the arm is exactly the authored frame, at zero yield
        // it is the old additive composition, and in between it is the authored frame carrying a fading part of the grip.
        Vec3 authoredNow = add(referencePosition,
                scaled(subtract(authoredPosition, referencePosition), positionWeight));
        float positionYield = positionWeight
                * yieldWeight(deviation(authoredPosition, referencePosition), POSITION_DEAD_ZONE, POSITION_FULL);
        Vec3 position = add(authoredNow, scaled(subtract(gripPosition, referencePosition), 1.0F - positionYield));

        // The effective rotation the renderer builds is toRenderSpace(authoredRest + channel). Every step below is in that
        // same space, so the composition does not depend on the bone's authored rest rotation being small.
        Vec3 referenceRotationChannel = channel(reference, ChannelKind.ROTATION);
        Vec3 baseRotationChannel = base == null || base.rotation() == null
                ? referenceRotationChannel : base.rotation();
        Vec3 authoredEffective = effective(bone, channel(authored, ChannelKind.ROTATION));
        Vec3 referenceEffective = effective(bone, referenceRotationChannel);
        Vec3 baseEffective = effective(bone, baseRotationChannel);
        Vec3 overrideEffective = effective(bone, channel(override, ChannelKind.ROTATION));

        Vec3 rotation = baseEffective;
        if (channel(override, ChannelKind.ROTATION) != null) {
            rotation = WeaponPoseBlend.compose(rotation,
                    WeaponPoseBlend.scaleDelta(WeaponPoseBlend.relative(referenceEffective, overrideEffective),
                            overrideWeight));
        }
        if (channel(authored, ChannelKind.ROTATION) != null) {
            rotation = WeaponPoseBlend.compose(rotation,
                    WeaponPoseBlend.scaleDelta(WeaponPoseBlend.relative(referenceEffective, authoredEffective),
                            rotationWeight));
        }
        // The same hand-over for the orientation: once the clip rotates the wrist away from the rest orientation the drawn
        // rotation is the authored one, so the clip looks exactly like it does without an attachment.
        float rotationYield = rotationWeight * yieldWeight(
                (float) WeaponPoseBlend.angleDegrees(authoredEffective, referenceEffective),
                ROTATION_DEAD_ZONE, ROTATION_FULL);
        rotation = WeaponPoseBlend.blendRotation(rotation, authoredEffective, rotationYield);

        // The base weight blends the composed pose towards the raw authored pose. It is 1 in every steady state; it only
        // exists so attaching or removing a grip fades instead of snapping, and it can never introduce a different grip.
        Vec3 blendedPosition = blend(authoredPositionChannel == null ? Vec3.ZERO : authoredPositionChannel, position,
                gripWeight);
        Vec3 blendedRotation = WeaponPoseBlend.blendRotation(authoredEffective, rotation, gripWeight);

        // Scale is multiplicative, never positional. The authored channel is an absolute multiplier on the arm rig bone; the
        // additive movement it contributes is the ratio between it and the rest pose, weighted from the identity (1,1,1) and
        // applied to the base scale. With a rest scale of (1, 1.5, 1) and an authored scale of (1, 1.5, 1) the ratio is the
        // identity, so the authored stretch survives untouched; an authored (1, 0.75, 1) becomes a half-of-the-rest offset.
        Vec3 referenceScaleChannel = channel(reference, ChannelKind.SCALE);
        Vec3 referenceScale = referenceScaleChannel == null ? UNIT_SCALE : referenceScaleChannel;
        Vec3 baseScale = base == null || base.scale() == null ? referenceScale : base.scale();
        Vec3 authoredScaleChannel = channel(authored, ChannelKind.SCALE);
        Vec3 overrideScaleChannel = channel(override, ChannelKind.SCALE);
        float scaleWeight = coverage.weight(bone.name(), ChannelKind.SCALE);

        Vec3 scale = baseScale;
        if (overrideScaleChannel != null) {
            scale = multiply(scale, blend(UNIT_SCALE, ratio(overrideScaleChannel, referenceScale), overrideWeight));
        }
        if (authoredScaleChannel != null) {
            scale = multiply(scale, blend(UNIT_SCALE, ratio(authoredScaleChannel, referenceScale), scaleWeight));
        }
        // And for the scale: an authored stretch is drawn as authored, never normalised away or applied on top of the rest
        // stretch. A clip that holds the rest scale (the shipped (1, 1.5, 1)) keeps the base scale untouched.
        Vec3 authoredScale = authoredScaleChannel == null ? referenceScale : authoredScaleChannel;
        float scaleYield = scaleWeight
                * yieldWeight(deviation(authoredScale, referenceScale), SCALE_DEAD_ZONE, SCALE_FULL);
        scale = blend(scale, authoredScale, scaleYield);
        Vec3 blendedScale = blend(authoredScaleChannel == null ? UNIT_SCALE : authoredScaleChannel, scale, gripWeight);

        return new SampledBone(bone.name(), toChannel(bone, blendedRotation), blendedPosition, blendedScale);
    }

    /**
     * Divides one absolute scale channel by the reference scale, component by component, to obtain the additive offset.
     *
     * <p>Scale is multiplicative: the movement an authored {@code scale} channel contributes relative to the pose it was
     * authored against is {@code authored / reference}. A component whose reference is zero (a collapsed bone) or not
     * finite cannot define a ratio, so that component contributes the identity - the base scale is preserved instead of a
     * division by zero producing an unusable arm.</p>
     *
     * @param authored  the authored scale channel
     * @param reference the rest-pose scale channel
     * @return the per-component scale offset, never {@code null}
     */
    private static Vec3 ratio(Vec3 authored, Vec3 reference) {
        return new Vec3(ratio(authored.x(), reference.x()), ratio(authored.y(), reference.y()),
                ratio(authored.z(), reference.z()));
    }

    /**
     * @param authored  the value the clip draws this frame
     * @param reference the value the clip was authored against
     * @return how far apart they are, in the channel's own unit (model units for a position, a scale ratio difference for a
     *         scale); {@code 0} when either is missing, because a missing channel is the rest value
     */
    private static float deviation(Vec3 authored, Vec3 reference) {
        if (authored == null || reference == null) {
            return 0.0F;
        }
        return (float) Math.sqrt(Math.pow(authored.x() - reference.x(), 2.0)
                + Math.pow(authored.y() - reference.y(), 2.0)
                + Math.pow(authored.z() - reference.z(), 2.0));
    }

    /**
     * Turns a deviation into the weight with which the authored pose replaces the locator base.
     *
     * <p>Zero inside the dead zone, one past {@code full}, and a smoothstep in between, so the transition has zero velocity at
     * both ends: no frame can jump, and a value that returns to the rest pose hands the arm back to exactly the base.</p>
     *
     * @param deviation how far the authored value is from the rest value
     * @param deadZone  the deviation treated as "still at rest"
     * @param full      the deviation at which the authored value owns the channel completely
     * @return the weight in {@code [0, 1]}
     */
    private static float yieldWeight(float deviation, float deadZone, float full) {
        if (!Float.isFinite(deviation)) {
            return 0.0F;
        }
        if (!(full > deadZone)) {
            return deviation >= full ? 1.0F : 0.0F;
        }
        float progress = (deviation - deadZone) / (full - deadZone);
        if (progress <= 0.0F) {
            return 0.0F;
        }
        if (progress >= 1.0F) {
            return 1.0F;
        }
        return progress * progress * (3.0F - 2.0F * progress);
    }

    private static float ratio(float authored, float reference) {
        if (!Float.isFinite(authored) || !Float.isFinite(reference) || Math.abs(reference) <= SCALE_EPSILON) {
            return 1.0F;
        }
        return authored / reference;
    }

    private static Vec3 multiply(Vec3 a, Vec3 b) {
        return new Vec3(a.x() * b.x(), a.y() * b.y(), a.z() * b.z());
    }

    /**
     * @return the authored rest rotation plus an animated channel, converted to the space the renderer composes in
     */
    private static Vec3 effective(ModelBone bone, Vec3 channel) {
        return RotationConvention.toRenderSpace(add(bone.rotation(), channel == null ? Vec3.ZERO : channel));
    }

    /**
     * Converts an effective rotation back into the channel the renderer adds to the bone's authored rotation.
     *
     * <p>The renderer builds {@code toRenderSpace(authored + channel)}. The conversion is its own inverse and linear, so the
     * channel that produces an effective rotation {@code e} is {@code toRenderSpace(e) - authored}. This is the step that
     * keeps the authored rest rotation from being applied twice.</p>
     */
    private static Vec3 toChannel(ModelBone bone, Vec3 effective) {
        Vec3 authored = RotationConvention.toRenderSpace(effective);
        return new Vec3(authored.x() - bone.rotation().x(), authored.y() - bone.rotation().y(),
                authored.z() - bone.rotation().z());
    }

    /**
     * @param model a weapon model
     * @return every bone the player's skin arm is drawn at, in model order
     */
    public static List<ModelBone> armRigBones(WeaponModel model) {
        List<ModelBone> bones = new ArrayList<>(2);
        if (model == null) {
            return bones;
        }
        for (ModelBone bone : model.bonesInOrder()) {
            if (ModelBoneNames.armSideOf(bone.name()) == ModelBoneNames.ArmSide.NONE) {
                continue;
            }
            for (BoneMesh mesh : bone.meshes()) {
                if (mesh.source() == BoneMesh.Source.CUBE) {
                    bones.add(bone);
                    break;
                }
            }
        }
        return bones;
    }

    private static Vec3 channel(SampledBone bone, ChannelKind kind) {
        return bone == null ? null : bone.channel(kind);
    }

    private static Vec3 add(Vec3 a, Vec3 b) {
        return new Vec3(a.x() + b.x(), a.y() + b.y(), a.z() + b.z());
    }

    private static Vec3 subtract(Vec3 a, Vec3 b) {
        return new Vec3(a.x() - b.x(), a.y() - b.y(), a.z() - b.z());
    }

    private static Vec3 scaled(Vec3 value, float scale) {
        if (scale == 1.0F) {
            return value;
        }
        return new Vec3(value.x() * scale, value.y() * scale, value.z() * scale);
    }

    private static Vec3 blend(Vec3 from, Vec3 to, float weight) {
        if (weight >= 1.0F) {
            return to;
        }
        if (weight <= 0.0F) {
            return from;
        }
        return new Vec3(from.x() + (to.x() - from.x()) * weight,
                from.y() + (to.y() - from.y()) * weight,
                from.z() + (to.z() - from.z()) * weight);
    }

    private static float clamp(float weight) {
        return Float.isFinite(weight) ? Math.max(0.0F, Math.min(1.0F, weight)) : 0.0F;
    }
}
