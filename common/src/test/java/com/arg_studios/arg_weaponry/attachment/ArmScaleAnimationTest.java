package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.add;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertSameRotation;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.rotationMatrix;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.subtract;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.ArmPoseComposition;
import com.arg_studios.arg_weaponry.weapon.model.BoneTransformPolicy;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Authored Blockbench arm scaling inside the additive grip architecture.
 *
 * <p>The stretch of an arm rig bone is an intentional authoring feature: Blockbench previews it, the renderer applies it to the
 * drawn skin arm, and the additive grip composition must preserve it while moving the arm relative to the locator. These tests
 * assert the scale of the final composed pose and the transform the renderer executes, using the shipped M100 data plus
 * synthetic clips for the scale movements the shipped content does not contain.</p>
 */
class ArmScaleAnimationTest {

    /** The shipped idle arm scale: the rest scale every shipped clip authors on its arm bones. */
    private static final Vec3 REST = new Vec3(1.0F, 1.5F, 1.0F);

    @Test
    void constantAuthoredArmScaleReachesBothArms(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        assertEquals(REST, fixture.referenceScale(), "the shipped idle authors the 1.5x arm stretch");

        for (String clip : List.of("anim.model.idle", "anim.model.fire", "anim.model.reload",
                "anim.model.inspect", "anim.model.draw", "anim.model.holster")) {
            WeaponPose authored = fixture.sample(clip, 0.5);
            WeaponPose pose = fixture.compose(authored, fixture.influence(clip, 0.5),
                    fixture.base(authored), null, 0.0F, 1.0F);
            assertNear(authored.bone(LEFT).scale(), pose.bone(LEFT).scale(), 1.0E-6,
                    clip + " keeps the authored left arm scale");
            assertNear(authored.bone(RIGHT).scale(), pose.bone(RIGHT).scale(), 1.0E-6,
                    clip + " keeps the authored right arm scale");
        }
    }

    @Test
    void animatedArmScaleFollowsEveryKeyframe(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation clip = ArmCompositionFixture.syntheticClip("anim.test.scale_sweep", """
                {"animation_length": 3.0,
                 "bones": {"left_hand": {"scale": {"0.0": [1, 1.5, 1], "1.0": [1, 0.75, 1],
                                                  "2.0": [1, 2.5, 1], "3.0": [1, 1.5, 1]}}}}
                """);
        for (double time : new double[] {0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0}) {
            WeaponPose authored = ArmCompositionFixture.sample(clip, time);
            WeaponPose pose = fixture.compose(authored, ArmCompositionFixture.influence(clip, time),
                    fixture.base(authored), null, 0.0F, 1.0F);
            assertNear(authored.bone(LEFT).scale(), pose.bone(LEFT).scale(), 1.0E-5,
                    "the composed scale follows the authored scale at " + time + "s");
        }
        assertNear(new Vec3(1.0F, 0.75F, 1.0F), fixture.compose(ArmCompositionFixture.sample(clip, 1.0),
                ArmCompositionFixture.influence(clip, 1.0), fixture.base(), null, 0.0F, 1.0F)
                .bone(LEFT).scale(), 1.0E-5, "the authored squash at 1s is preserved");
        assertNear(new Vec3(1.0F, 2.5F, 1.0F), fixture.compose(ArmCompositionFixture.sample(clip, 2.0),
                ArmCompositionFixture.influence(clip, 2.0), fixture.base(), null, 0.0F, 1.0F)
                .bone(LEFT).scale(), 1.0E-5, "the authored stretch at 2s is preserved");
    }

    @Test
    void scaleComposesWithAnimatedPosition(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation clip = ArmCompositionFixture.syntheticClip("anim.test.scale_position", """
                {"animation_length": 1.0,
                 "bones": {"left_hand": {
                   "position": {"0.0": [0.40388, -1.02659, 0.76725], "1.0": [4.40388, -3.02659, 5.76725]},
                   "scale": {"0.0": [1, 1.5, 1], "1.0": [1, 2.5, 1]}}}}
                """);
        WeaponPose authored = ArmCompositionFixture.sample(clip, 1.0);
        WeaponPose pose = fixture.compose(authored, ArmCompositionFixture.influence(clip, 1.0),
                fixture.base(authored), null, 0.0F, 1.0F);
        assertNear(authored.bone(LEFT).position(), pose.bone(LEFT).position(), 1.0E-4,
                "the authored frame is drawn while the arm is scaled");
        assertNear(authored.bone(LEFT).scale(), pose.bone(LEFT).scale(), 1.0E-5,
                "the authored scale is preserved next to the animated position");
    }

    @Test
    void scaleComposesWithAnimatedRotation(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation clip = ArmCompositionFixture.syntheticClip("anim.test.scale_rotation", """
                {"animation_length": 1.0,
                 "bones": {"left_hand": {
                   "rotation": {"0.0": [0, 0, 0], "1.0": [25, -20, 40]},
                   "scale": {"0.0": [1, 1.5, 1], "1.0": [1, 2.0, 1]}}}}
                """);
        WeaponPose authored = ArmCompositionFixture.sample(clip, 1.0);
        WeaponPose pose = fixture.compose(authored, ArmCompositionFixture.influence(clip, 1.0),
                fixture.base(authored), null, 0.0F, 1.0F);
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), authored.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), pose.bone(LEFT).rotation()),
                "the rotation offset is unchanged by the scale channel");
        assertNear(new Vec3(1.0F, 2.0F, 1.0F), pose.bone(LEFT).scale(), 1.0E-5,
                "the authored scale is preserved next to the animated rotation");
    }

    @Test
    void scaleAndTheDynamicGripBaseShareTheSamePalm(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample("anim.model.idle", 0.0);
        WeaponPose base = fixture.base(authored);
        WeaponPose pose = fixture.compose(authored, fixture.influence("anim.model.idle", 0.0), base, null,
                0.0F, 1.0F);

        assertNear(REST, pose.bone(LEFT).scale(), 1.0E-6, "the base grip carries the authored rest scale");
        fixture.assertPalmOnLocator(pose, fixture.placement(authored),
                "a 1.5x stretched arm still lands its palm on the locator");

        // The scaled palm must also follow a different attachment locator.
        Vec3 shift = new Vec3(0.0F, 4.0F, 2.0F);
        WeaponPose movedBase = fixture.base(authored, fixture.shiftedLocator(shift));
        WeaponPose moved = fixture.compose(authored, fixture.influence("anim.model.idle", 0.0), movedBase, null,
                0.0F, 1.0F);
        fixture.assertPalmOnLocator(moved, fixture.placement(authored, fixture.shiftedLocator(shift)),
                "the stretched arm follows the moved locator");
        assertNear(REST, moved.bone(LEFT).scale(), 1.0E-6, "the base pose does not change the authored scale");
    }

    @Test
    void scaleIsPreservedDuringReloadAndInspect(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (String clip : List.of("anim.model.reload", "anim.model.reload_empty", "anim.model.inspect",
                "anim.model.inspect_empty")) {
            for (double time : new double[] {0.0, 1.1, 3.125}) {
                BedrockAnimation animation = fixture.animations.animations().get(clip);
                double sampled = Math.min(time, animation.lengthSeconds());
                WeaponPose authored = fixture.sample(clip, sampled);
                WeaponPose pose = fixture.compose(authored, fixture.influence(clip, sampled),
                        fixture.base(authored), null, 0.0F, 1.0F);
                assertNear(authored.bone(LEFT).scale(), pose.bone(LEFT).scale(), 1.0E-5,
                        clip + " at " + sampled + "s keeps the authored left arm scale");
                assertNear(authored.bone(RIGHT).scale(), pose.bone(RIGHT).scale(), 1.0E-5,
                        clip + " at " + sampled + "s keeps the authored right arm scale");
            }
        }
    }

    @Test
    void scaleReturnsToTheBaseAtAnimationCompletion(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        // The scale track starts and ends on the rest scale. At the last keyframe the authored scale is the rest scale, and
        // the offset is exactly the identity.
        BedrockAnimation returns = ArmCompositionFixture.syntheticClip("anim.test.scale_return", """
                {"animation_length": 2.0,
                 "bones": {"left_hand": {"scale": {"0.0": [1, 1.5, 1], "1.0": [1, 2.5, 1], "1.5": [1, 1.5, 1]}}}}
                """);
        assertNear(new Vec3(1.0F, 2.5F, 1.0F), fixture.compose(
                ArmCompositionFixture.sample(returns, 1.0), ArmCompositionFixture.influence(returns, 1.0),
                fixture.base(), null, 0.0F, 1.0F).bone(LEFT).scale(), 1.0E-5,
                "the authored stretch is applied during the track");
        for (double time : new double[] {1.5, 1.8, 2.0}) {
            assertNear(REST, fixture.compose(ArmCompositionFixture.sample(returns, time),
                    ArmCompositionFixture.influence(returns, time), fixture.base(), null, 0.0F, 1.0F)
                    .bone(LEFT).scale(), 1.0E-5,
                    "the scale offset is the identity at " + time + "s, so the base scale is restored");
        }

        // A track that stops while holding a different scale: the influence releases the channel after the last keyframe, so
        // the offset returns to the identity and the arm is back on the base scale.
        BedrockAnimation holds = ArmCompositionFixture.syntheticClip("anim.test.scale_hold", """
                {"animation_length": 2.0,
                 "bones": {"left_hand": {"scale": {"0.0": [1, 1.5, 1], "1.0": [1, 2.5, 1], "1.5": [1, 2.5, 1]}}}}
                """);
        double afterTrack = 1.5 + BoneInfluence.EDGE_SECONDS + 0.05;
        assertNear(REST, fixture.compose(ArmCompositionFixture.sample(holds, afterTrack),
                ArmCompositionFixture.influence(holds, afterTrack), fixture.base(), null, 0.0F, 1.0F)
                .bone(LEFT).scale(), 1.0E-5,
                "once the scale track releases the arm, the base scale is restored");
    }

    @Test
    void scaleIsPreservedDuringGripPoseOverrides(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample("anim.model.idle", 0.0);
        BoneInfluence influence = fixture.influence("anim.model.idle", 0.0);
        WeaponPose base = fixture.base(authored);
        WeaponPose shippedOverride = fixture.sample("anim.model.grip_pose", 0.0);
        for (float weight : new float[] {0.0F, 1.0F}) {
            assertNear(REST, fixture.compose(authored, influence, base, shippedOverride, weight, 1.0F)
                    .bone(LEFT).scale(), 1.0E-6,
                    "the shipped override holds the rest scale, so the arm keeps the authored stretch");
        }

        // An override that authors a stronger scale refines the base grip scale multiplicatively, and blend_out restores it.
        BedrockAnimation stronger = ArmCompositionFixture.syntheticClip("anim.test.override_scale", """
                {"animation_length": 1.0, "bones": {"left_hand": {"scale": [1, 2, 1]}}}
                """);
        Vec3 overrideScale = new Vec3(1.0F, 2.0F, 1.0F);
        WeaponPose override = ArmCompositionFixture.sample(stronger, 0.0);
        assertNear(overrideScale, fixture.compose(authored, influence, base, override, 1.0F, 1.0F)
                .bone(LEFT).scale(), 1.0E-5, "the override's authored scale is applied over the base");
        assertNear(new Vec3(1.0F, 1.75F, 1.0F), fixture.compose(authored, influence, base, override, 0.5F, 1.0F)
                .bone(LEFT).scale(), 1.0E-5, "the override scale offset is weighted");
        assertNear(REST, fixture.compose(authored, influence, base, override, 0.0F, 1.0F)
                .bone(LEFT).scale(), 1.0E-6, "weight zero restores the base scale exactly");
    }

    @Test
    void leftAndRightArmScaleIndependently(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation leftOnly = ArmCompositionFixture.syntheticClip("anim.test.scale_left", """
                {"animation_length": 1.0, "bones": {"left_hand": {"scale": [1, 2, 1]}}}
                """);
        WeaponPose leftAuthored = ArmCompositionFixture.sample(leftOnly, 0.5);
        WeaponPose leftPose = fixture.compose(leftAuthored, ArmCompositionFixture.influence(leftOnly, 0.5),
                fixture.base(), null, 0.0F, 1.0F);
        assertNear(new Vec3(1.0F, 2.0F, 1.0F), leftPose.bone(LEFT).scale(), 1.0E-5,
                "the left arm receives its own authored scale");
        assertNear(REST, leftPose.bone(RIGHT).scale(), 1.0E-6,
                "the right arm keeps its base scale while only the left arm is scaled");

        BedrockAnimation rightOnly = ArmCompositionFixture.syntheticClip("anim.test.scale_right", """
                {"animation_length": 1.0, "bones": {"right_hand": {"scale": [1, 0.75, 1]}}}
                """);
        WeaponPose rightAuthored = ArmCompositionFixture.sample(rightOnly, 0.5);
        WeaponPose rightPose = fixture.compose(rightAuthored, ArmCompositionFixture.influence(rightOnly, 0.5),
                fixture.base(), null, 0.0F, 1.0F);
        assertNear(new Vec3(1.0F, 0.75F, 1.0F), rightPose.bone(RIGHT).scale(), 1.0E-5,
                "the right arm receives its own authored scale");
        assertNear(REST, rightPose.bone(LEFT).scale(), 1.0E-6,
                "the left arm keeps its base scale while only the right arm is scaled");
    }

    @Test
    void weaponAndChildGeometryKeepTheirOwnScaleTransforms(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation clip = ArmCompositionFixture.syntheticClip("anim.test.scale_children", """
                {"animation_length": 1.0,
                 "bones": {"bolt2": {"scale": [1, 2, 1]},
                           "left_hand": {"scale": [1, 2.5, 1]}}}
                """);
        WeaponPose authored = ArmCompositionFixture.sample(clip, 0.5);
        WeaponPose pose = fixture.compose(authored, ArmCompositionFixture.influence(clip, 0.5),
                fixture.base(), null, 0.0F, 1.0F);

        SampledBone authoredBolt = authored.bone("bolt2");
        SampledBone drawnBolt = pose.bone("bolt2");
        assertNotNull(authoredBolt, "the clip does scale a weapon bone");
        assertNotNull(drawnBolt, "the weapon bone survives the arm composition");
        assertNear(new Vec3(1.0F, 2.0F, 1.0F), drawnBolt.scale(), 1.0E-6,
                "a non-arm bone keeps exactly the authored scale");
        assertEquals(authoredBolt, drawnBolt, "and is not rewritten at all");

        ModelBone bolt = fixture.weapon.bone("bolt2");
        BoneTransformPolicy.Step boltScale = BoneTransformPolicy.steps(bolt, drawnBolt.position(),
                        drawnBolt.rotation(), drawnBolt.scale()).stream()
                .filter(step -> step.kind() == BoneTransformPolicy.Kind.SCALE)
                .findFirst().orElse(null);
        assertNotNull(boltScale, "the weapon-side transform still executes the authored scale step");
        assertNear(new Vec3(1.0F, 2.0F, 1.0F), boltScale.value(), 1.0E-6,
                "with the authored scale value");

        ModelBone armBone = fixture.weapon.bone(LEFT);
        assertTrue(BoneTransformPolicy.steps(armBone, pose.bone(LEFT).position(), pose.bone(LEFT).rotation(),
                        pose.bone(LEFT).scale()).stream()
                        .anyMatch(step -> step.kind() == BoneTransformPolicy.Kind.SCALE),
                "the arm bone's frame - which its children inherit - keeps the authored scale step");
    }

    @Test
    void aZeroOrMissingReferenceScaleIsHandledSafely(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        BedrockAnimation clip = ArmCompositionFixture.syntheticClip("anim.test.scale_safe", """
                {"animation_length": 1.0, "bones": {"left_hand": {"scale": [1, 2, 1]}}}
                """);
        WeaponPose authored = ArmCompositionFixture.sample(clip, 0.5);

        // A reference with no scale channel at all: the base is the identity, so the authored scale is preserved as-is.
        WeaponPose noScaleReference = new WeaponPose("rest", 0.0, Map.of(LEFT,
                new SampledBone(LEFT, Vec3.ZERO, new Vec3(0.40388F, -1.02659F, 0.76725F), null)), List.of());
        WeaponPose composed = ArmPoseComposition.compose(fixture.weapon, authored, noScaleReference, null, null,
                ArmCompositionFixture.influence(clip, 0.5), 0.0F, 1.0F);
        assertNear(new Vec3(1.0F, 2.0F, 1.0F), composed.bone(LEFT).scale(), 1.0E-6,
                "a missing reference scale leaves the authored scale intact");

        // A reference component of zero cannot define a ratio: the offset stays the identity for that component.
        WeaponPose zeroScaleReference = new WeaponPose("rest", 0.0, Map.of(LEFT,
                new SampledBone(LEFT, Vec3.ZERO, new Vec3(0.40388F, -1.02659F, 0.76725F),
                        new Vec3(0.0F, 1.5F, 1.0F))), List.of());
        WeaponPose zeroComposed = ArmPoseComposition.compose(fixture.weapon, authored, zeroScaleReference, null, null,
                ArmCompositionFixture.influence(clip, 0.5), 0.0F, 1.0F);
        assertNear(new Vec3(1.0F, 2.0F, 1.0F), zeroComposed.bone(LEFT).scale(), 1.0E-6,
                "a reference component of zero cannot divide anything: the authored scale is used as-is");
    }
}
