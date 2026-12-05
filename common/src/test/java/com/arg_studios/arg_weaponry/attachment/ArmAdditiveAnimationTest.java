package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.add;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertSameRotation;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.rotationMatrix;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.subtract;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.ChannelKind;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.BoneTransformPolicy;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.joml.Matrix3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The additive animation layer over the dynamic grip base, asserted with the shipped M100 clips.
 *
 * <p>Every assertion is about the final composed transform: the arm's position channel (which the renderer translates in
 * parent space), its rotation matrix (which the renderer composes as {@code Rz * Ry * Rx}) and its scale channel. A test that
 * only checked an ownership weight would pass while the hand still jumped.</p>
 */
class ArmAdditiveAnimationTest {

    private static final double EPSILON = 1.0E-4;

    @Test
    void idlePreservesTheDynamicGripBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        Vec3 referenceRight = fixture.reference().bone(RIGHT).position();
        for (double time : new double[] {0.0, 1.0, 2.0, 3.0}) {
            WeaponPose authored = fixture.sample("anim.model.idle", time);
            Vec3 basePosition = fixture.base(authored).bone(LEFT).position();
            WeaponPose pose = fixture.compose(authored, fixture.influence("anim.model.idle", time),
                    fixture.base(authored), null, 0.0F, 1.0F);
            assertNear(basePosition, pose.bone(LEFT).position(), 1.0E-6,
                    "idle at " + time + "s keeps the locator base position");
            assertNear(Vec3.ZERO, pose.bone(LEFT).rotation(), 1.0E-4,
                    "idle at " + time + "s keeps the base orientation");
            assertNear(referenceRight, pose.bone(RIGHT).position(), 1.0E-6,
                    "the right arm's base is the authored rest pose");
            assertNear(fixture.referenceScale(), pose.bone(LEFT).scale(), 1.0E-6,
                    "the arm keeps the authored rest scale (the base scale)");
            fixture.assertPalmOnPosedLocator(pose, "idle at " + time + "s puts the palm on the locator");
        }
    }

    @Test
    void reloadMovesTheArmToItsAuthoredFrame(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample("anim.model.reload", 1.1);
        Vec3 base = fixture.base(authored).bone(LEFT).position();
        WeaponPose pose = fixture.compose(authored, fixture.influence("anim.model.reload", 1.1),
                fixture.base(authored), null, 0.0F, 1.0F);

        assertNear(authored.bone(LEFT).position(), pose.bone(LEFT).position(), EPSILON,
                "a clip that carries the arm away from rest is drawn as the authored frame");
        assertTrue(distance(pose.bone(LEFT).position(), base) > 1.0F,
                "the reload really does move the hand away from the grip");

        // The locator is unrotated, so the composed orientation has to be exactly the authored orientation: the base
        // orientation and the reference cancel through the relative rotation.
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), authored.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), pose.bone(LEFT).rotation()),
                "the reload orientation is the authored orientation, composed relative to the base");
    }

    @Test
    void reloadCompletionReturnsExactlyToTheBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        // The shipped reload's last arm keyframe is at 2.52s and its clip ends at 2.9s. The track's offset is already zero
        // at the last keyframe, and the influence has released the arm by the end of the clip.
        for (double time : new double[] {2.52, 2.6, 2.9}) {
            WeaponPose authored = fixture.sample("anim.model.reload", time);
            Vec3 base = fixture.base(authored).bone(LEFT).position();
            WeaponPose pose = fixture.compose(authored, fixture.influence("anim.model.reload", time),
                    fixture.base(authored), null, 0.0F, 1.0F);
            assertNear(base, pose.bone(LEFT).position(), 1.0E-5,
                    "reload at " + time + "s is back on the exact locator base");
            assertNear(Vec3.ZERO, pose.bone(LEFT).rotation(), 1.0E-4,
                    "reload at " + time + "s is back on the base orientation");
            assertNear(fixture.referenceScale(), pose.bone(LEFT).scale(), 1.0E-6,
                    "the arm returns to the authored rest scale at the end of the clip");
            fixture.assertPalmOnPosedLocator(pose, "reload at " + time + "s puts the palm on the locator");
        }
    }

    @Test
    void inspectStartsAndEndsOnTheBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose mid = fixture.compose("anim.model.inspect", 3.125);
        assertTrue(distance(mid.bone(LEFT).position(), fixture.base(fixture.sample("anim.model.inspect", 3.125))
                .bone(LEFT).position()) > 1.0F, "the inspection moves the support hand");
        for (double time : new double[] {0.0, 10.75, 11.7}) {
            WeaponPose authored = fixture.sample("anim.model.inspect", time);
            WeaponPose pose = fixture.compose(authored, fixture.influence("anim.model.inspect", time),
                    fixture.base(authored), null, 0.0F, 1.0F);
            assertNear(fixture.base(authored).bone(LEFT).position(), pose.bone(LEFT).position(), 1.0E-5,
                    "inspect at " + time + "s is on the exact locator base");
        }
        // The right arm is only animated around 10.08-10.5s; while it is, it moves relative to its own base too.
        WeaponPose rightMid = fixture.compose("anim.model.inspect", 10.25);
        Vec3 referenceRight = fixture.reference().bone(RIGHT).position();
        Vec3 referenceLeft = fixture.reference().bone(LEFT).position();
        WeaponPose authoredMid = fixture.sample("anim.model.inspect", 10.25);
        Vec3 leftBase = fixture.base(authoredMid).bone(LEFT).position();
        assertTrue(distance(rightMid.bone(RIGHT).position(), referenceRight) > 0.1F,
                "the inspection really animates the right hand in its last window");
        assertNear(authoredMid.bone(LEFT).position(), rightMid.bone(LEFT).position(), EPSILON,
                "the right arm's motion does not disturb the left arm's authored frame");
    }

    @Test
    void fireDrawHolsterAndMeleePreserveTheBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        Vec3 referenceRight = fixture.reference().bone(RIGHT).position();
        for (String clip : List.of("anim.model.fire", "anim.model.fire_last", "anim.model.draw",
                "anim.model.holster", "anim.model.melee_1", "anim.model.melee_2")) {
            WeaponPose authored = fixture.sample(clip, 0.0);
            WeaponPose pose = fixture.compose(authored, fixture.influence(clip, 0.0),
                    fixture.base(authored), null, 0.0F, 1.0F);
            assertNear(fixture.base(authored).bone(LEFT).position(), pose.bone(LEFT).position(), 1.0E-5,
                    clip + " does not animate the support arm, so it keeps the grip base");
            assertNear(referenceRight, pose.bone(RIGHT).position(), 1.0E-5,
                    clip + " keeps the other arm's base too");
        }
    }

    @Test
    void aLeftArmOnlyClipLeavesTheRightArmOnItsBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        Vec3 referenceRight = fixture.reference().bone(RIGHT).position();
        Vec3 referenceRightRotation = channelOrZero(fixture.reference().bone(RIGHT).rotation());
        for (double time : new double[] {0.24, 1.1, 1.88, 2.3}) {
            WeaponPose pose = fixture.compose("anim.model.reload", time);
            assertNear(referenceRight, pose.bone(RIGHT).position(), 1.0E-6,
                    "reload at " + time + "s leaves the right hand where its base puts it");
            assertNear(referenceRightRotation, pose.bone(RIGHT).rotation(), 1.0E-4,
                    "reload at " + time + "s leaves the right hand's orientation alone");
        }
    }

    @Test
    void aMissingPositionChannelDoesNotResetTheOtherChannels(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation clip = ArmCompositionFixture.syntheticClip("anim.test.rotation_only", """
                {"animation_length": 2.0,
                 "bones": {"left_hand": {"rotation": {"0.0": [0, 0, 0], "1.0": [25, -20, 40], "2.0": [0, 0, 0]}}}}
                """);
        WeaponPose authored = ArmCompositionFixture.sample(clip, 1.0);
        Vec3 base = fixture.base(authored).bone(LEFT).position();
        Vec3 baseRotation = channelOrZero(fixture.base(authored).bone(LEFT).rotation());
        WeaponPose pose = fixture.compose(authored, ArmCompositionFixture.influence(clip, 1.0),
                fixture.base(authored), null, 0.0F, 1.0F);
        assertNear(base, pose.bone(LEFT).position(), 1.0E-6,
                "a rotation-only track leaves the position base untouched");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), authored.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), pose.bone(LEFT).rotation()),
                "a rotation-only track takes its orientation from the base and the authored rotation");
        assertNear(baseRotation, Vec3.ZERO, 1.0E-6, "the base orientation is unchanged (unrotated locator)");
    }

    @Test
    void aClipWithoutArmTracksDisturbsNeitherArm(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample("anim.model.walk_forward", 0.3);
        WeaponPose pose = fixture.compose(authored, fixture.influence("anim.model.walk_forward", 0.3),
                fixture.base(authored), null, 0.0F, 1.0F);
        assertNear(fixture.base(authored).bone(LEFT).position(), pose.bone(LEFT).position(), 1.0E-6,
                "a locomotion clip cannot move the support hand");
        assertNear(fixture.reference().bone(RIGHT).position(), pose.bone(RIGHT).position(), 1.0E-6,
                "it cannot move the right hand either");
        assertNotNull(authored.bone(ArmCompositionFixture.ROOT), "the locomotion clip does animate the weapon root");
        assertEquals(authored.bone(ArmCompositionFixture.ROOT).position(),
                pose.bone(ArmCompositionFixture.ROOT).position(),
                "non-arm bones keep exactly the authored channel");
    }

    @Test
    void weaponAnimationScaleReachesTheNativeArm(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        SampledBone authoredArm = fixture.sample("anim.model.idle", 0.0).bone(LEFT);
        assertNotNull(authoredArm.scale(), "the shipped idle clip really does author an arm scale");
        assertEquals(1.5F, authoredArm.scale().y(), 1.0E-6F, "and that scale is the authored 1.5x arm stretch");

        WeaponPose pose = fixture.compose("anim.model.idle", 0.0);
        assertNear(authoredArm.scale(), pose.bone(LEFT).scale(), 1.0E-6,
                "the composed arm receives exactly the authored scale");

        ModelBone armBone = fixture.weapon.bone(LEFT);
        List<BoneTransformPolicy.Step> steps = BoneTransformPolicy.steps(armBone, authoredArm.position(),
                authoredArm.rotation(), pose.bone(LEFT).scale());
        BoneTransformPolicy.Step scaleStep = steps.stream()
                .filter(step -> step.kind() == BoneTransformPolicy.Kind.SCALE)
                .findFirst().orElse(null);
        assertNotNull(scaleStep, "the transform the arm is submitted with contains the SCALE step");
        assertNear(authoredArm.scale(), scaleStep.value(), 1.0E-6, "and that step is the authored arm scale");
    }

    @Test
    void aRightArmOnlyClipLeavesTheSupportArmOnItsBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation clip = ArmCompositionFixture.syntheticClip("anim.test.right_only", """
                {"animation_length": 2.0,
                 "bones": {"right_hand": {
                   "rotation": {"0.0": [0, 0, 0], "1.0": [18, -12, 30], "2.0": [0, 0, 0]},
                   "position": {"0.0": [0, 0, 0], "1.0": [2, 1, -3], "2.0": [0, 0, 0]}}}}
                """);
        Vec3 base = fixture.base().bone(LEFT).position();
        Vec3 referenceRight = fixture.reference().bone(RIGHT).position();
        for (double time : new double[] {0.0, 0.5, 1.0, 1.5, 2.0}) {
            WeaponPose authored = ArmCompositionFixture.sample(clip, time);
            WeaponPose pose = fixture.compose(authored, ArmCompositionFixture.influence(clip, time), fixture.base(),
                    null, 0.0F, 1.0F);
            assertNear(base, pose.bone(LEFT).position(), 1.0E-6,
                    "a right-arm-only clip at " + time + "s cannot move the support hand");
            assertNear(Vec3.ZERO, pose.bone(LEFT).rotation(), 1.0E-4,
                    "a right-arm-only clip at " + time + "s cannot rotate the support hand");
            if (time == 1.0) {
                assertTrue(distance(pose.bone(RIGHT).position(), referenceRight) > 1.0F,
                        "the right arm really is animated by that clip");
            }
        }
    }

    @Test
    void positionOffsetsComposeInTheBasesOwnSpace(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation clip = ArmCompositionFixture.syntheticClip("anim.test.position", """
                {"animation_length": 1.0,
                 "bones": {"left_hand": {
                   "position": {"0.0": [0.40388, -1.02659, 0.76725], "1.0": [4.40388, -3.02659, 5.76725]}}}}
                """);
        WeaponPose authored = ArmCompositionFixture.sample(clip, 1.0);
        WeaponPose pose = fixture.compose(authored, ArmCompositionFixture.influence(clip, 1.0),
                fixture.base(authored), null, 0.0F, 1.0F);
        assertNear(authored.bone(LEFT).position(), pose.bone(LEFT).position(), EPSILON,
                "a position-only track is drawn as the authored frame once it moves the arm");
        assertNear(new Vec3(4.40388F, -3.02659F, 5.76725F), pose.bone(LEFT).position(), EPSILON,
                "the authored parent-space position reaches the renderer unchanged");
        assertNear(Vec3.ZERO, pose.bone(LEFT).rotation(), 1.0E-4,
                "a missing rotation channel does not reset the base orientation");
    }

    @Test
    void rotationOffsetsComposeAsQuaternionsNotEulerSums(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        ModelBone armBone = fixture.weapon.bone(LEFT);
        ModelBone rotatedLocator = new ModelBone(fixture.locator.name(), fixture.locator.parent(),
                fixture.locator.pivot(), new Vec3(0.0F, 45.0F, 0.0F), fixture.locator.meshes(),
                fixture.locator.children());
        Vec3 baseRotation = new Vec3(0.0F, 45.0F, 0.0F);
        WeaponPose authored = fixture.sample("anim.model.reload", 1.1);
        WeaponPose base = fixture.base(authored, rotatedLocator);
        Vec3 basePosition = base.bone(LEFT).position();

        WeaponPose pose = fixture.compose(authored, fixture.influence("anim.model.reload", 1.1), base, null,
                0.0F, 1.0F);
        assertNear(authored.bone(LEFT).position(), pose.bone(LEFT).position(), EPSILON,
                "a rotated locator does not change the authored position the arm is drawn at");

        Matrix3f rAuthored = rotationMatrix(armBone, authored.bone(LEFT).rotation());
        Matrix3f actual = rotationMatrix(armBone, pose.bone(LEFT).rotation());
        assertSameRotation(rAuthored, actual,
                "an authored rotation away from rest is drawn as authored, rotated locator or not");

        Vec3 naiveEuler = add(baseRotation, subtract(authored.bone(LEFT).rotation(),
                fixture.reference().bone(LEFT).rotation()));
        assertTrue(ArmCompositionFixture.maxDifference(rotationMatrix(armBone, naiveEuler), actual) > 0.1F,
                "adding Euler angles is a different rotation, which is why the composition is a quaternion product");
    }

    @Test
    void constantAndSingleKeyframeTracksHoldTheirOffsetForTheWholeClip(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        Vec3 reference = fixture.reference().bone(LEFT).position();
        Vec3 base = fixture.base().bone(LEFT).position();

        BedrockAnimation constant = ArmCompositionFixture.syntheticClip("anim.test.constant", """
                {"animation_length": 1.0,
                 "bones": {"left_hand": {"rotation": [30, -20, 40], "position": [7.40388, -6.02659, 9.76725]}}}
                """);
        for (double time : new double[] {0.0, 0.5, 1.0}) {
            WeaponPose authored = ArmCompositionFixture.sample(constant, time);
            WeaponPose pose = fixture.compose(authored, ArmCompositionFixture.influence(constant, time),
                    fixture.base(), null, 0.0F, 1.0F);
            assertNear(authored.bone(LEFT).position(), pose.bone(LEFT).position(), EPSILON,
                    "a constant non-rest position is drawn as authored at " + time + "s");
            assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), authored.bone(LEFT).rotation()),
                    rotationMatrix(fixture.weapon.bone(LEFT), pose.bone(LEFT).rotation()),
                    "a constant non-rest rotation is an additive offset at " + time + "s");
            assertNear(reference, fixture.reference().bone(LEFT).position(), 1.0E-6,
                    "the reference pose itself is unchanged");
        }

        BedrockAnimation single = ArmCompositionFixture.syntheticClip("anim.test.single", """
                {"animation_length": 1.0,
                 "bones": {"left_hand": {"rotation": {"0.5": [30, -20, 40]},
                                         "position": {"0.5": [7.40388, -6.02659, 9.76725]}}}}
                """);
        for (double time : new double[] {0.0, 0.2, 0.5, 0.9}) {
            WeaponPose authored = ArmCompositionFixture.sample(single, time);
            WeaponPose pose = fixture.compose(authored, ArmCompositionFixture.influence(single, time),
                    fixture.base(), null, 0.0F, 1.0F);
            assertNear(authored.bone(LEFT).position(), pose.bone(LEFT).position(), EPSILON,
                    "a single-keyframe position is held by the sampler and drawn as authored at " + time + "s");
            assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), authored.bone(LEFT).rotation()),
                    rotationMatrix(fixture.weapon.bone(LEFT), pose.bone(LEFT).rotation()),
                    "a single-keyframe rotation is held by the sampler and applied at " + time + "s");
        }

        // The rest-valued constant the shipped idle uses must evaluate to exactly no offset, whatever its weight is.
        WeaponPose idleAuthored = fixture.sample("anim.model.idle", 0.4);
        WeaponPose idle = fixture.compose(idleAuthored, fixture.influence("anim.model.idle", 0.4),
                fixture.base(idleAuthored), null, 0.0F, 1.0F);
        assertNear(Vec3.ZERO, idle.bone(LEFT).rotation(), 1.0E-6,
                "a constant channel that holds the rest value contributes a zero offset");
        assertNear(fixture.base(idleAuthored).bone(LEFT).position(), idle.bone(LEFT).position(), 1.0E-6,
                "and therefore keeps the base exactly");
    }

    @Test
    void authoredTrackEndsBlendTheirOffsetBackToZero(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation clip = ArmCompositionFixture.syntheticClip("anim.test.window", """
                {"animation_length": 2.0,
                 "bones": {"left_hand": {
                   "position": {"1.0": [4.40388, -3.02659, 5.76725], "1.5": [4.40388, -3.02659, 5.76725]},
                   "rotation": {"1.0": [20, -10, 30], "1.5": [20, -10, 30]}}}}
                """);
        Vec3 base = fixture.base().bone(LEFT).position();
        double edge = BoneInfluence.EDGE_SECONDS;

        // Before the first keyframe the authored value is already held by the sampler, but the influence is still zero.
        assertNear(base, composedPosition(fixture, clip, 1.0 - edge - 0.05), 1.0E-6,
                "before the authored track the locator base is what is drawn");
        Vec3 halfway = composedPosition(fixture, clip, 1.0 - edge * 0.5);
        Vec3 inside = composedPosition(fixture, clip, 1.25);
        assertTrue(distance(halfway, base) < distance(inside, base),
                "the hand-over walks from the locator base towards the authored frame, it cannot jump");
        assertNear(ArmCompositionFixture.sample(clip, 1.25).bone(LEFT).position(), inside, 1.0E-4,
                "inside the track the authored frame is what is drawn");
        assertNear(base, composedPosition(fixture, clip, 1.5 + edge + 0.05), 1.0E-6,
                "after the authored track the locator base is fully restored");
        assertTrue(BoneInfluence.of(List.of(new BoneInfluence.Track(clip, 1.2, 1.0F)))
                        .weight(LEFT, ChannelKind.POSITION) >= 0.999F,
                "the influence reaches one inside the authored span");
    }

    private static Vec3 composedPosition(ArmCompositionFixture fixture, BedrockAnimation clip, double time) {
        WeaponPose authored = ArmCompositionFixture.sample(clip, time);
        WeaponPose pose = fixture.compose(authored, ArmCompositionFixture.influence(clip, time), fixture.base(),
                null, 0.0F, 1.0F);
        return pose.bone(LEFT).position();
    }

    private static Vec3 scale(Vec3 value, float factor) {
        return new Vec3(value.x() * factor, value.y() * factor, value.z() * factor);
    }

    @Test
    void anUnrotatedLocatorKeepsTheRestOrientation(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        // A pack whose idle clip authors a non-zero arm rotation: the rest orientation is part of the base, so an unrotated
        // locator must keep it rather than falling back to the bone's raw authored rotation.
        Vec3 restRotation = new Vec3(0.0F, 20.0F, 0.0F);
        Vec3 restPosition = new Vec3(1.0F, 2.0F, 3.0F);
        WeaponPose rest = new WeaponPose("rest", 0.0, Map.of(LEFT,
                new SampledBone(LEFT, restRotation, restPosition, null)), List.of());

        WeaponPose composed = com.arg_studios.arg_weaponry.weapon.grip.ArmPoseComposition.compose(
                fixture.weapon, rest, rest, null, null, BoneInfluence.NONE, 0.0F, 1.0F);
        assertNear(restPosition, composed.bone(LEFT).position(), 1.0E-6,
                "the rest position is the base position when no locator places the arm");
        assertNear(restRotation, composed.bone(LEFT).rotation(), 1.0E-4,
                "an unrotated locator keeps the rest orientation as the base");

        WeaponPose rotatedBase = new WeaponPose("grip_base", 0.0, Map.of(LEFT,
                new SampledBone(LEFT, new Vec3(0.0F, 45.0F, 0.0F), restPosition, null)), List.of());
        WeaponPose rotated = com.arg_studios.arg_weaponry.weapon.grip.ArmPoseComposition.compose(
                fixture.weapon, rest, rest, rotatedBase, null, BoneInfluence.NONE, 0.0F, 1.0F);
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), new Vec3(0.0F, 45.0F, 0.0F)),
                rotationMatrix(fixture.weapon.bone(LEFT), rotated.bone(LEFT).rotation()),
                "a rotated locator defines the base orientation");
    }

    private static Vec3 channelOrZero(Vec3 channel) {
        return channel == null ? Vec3.ZERO : channel;
    }
}
