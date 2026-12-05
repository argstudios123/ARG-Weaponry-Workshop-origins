package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertSameRotation;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.rotationMatrix;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.AnimationSampler;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * The contract the grip base must satisfy with an attachment installed: the authored animation is what is drawn, the locator
 * is what is drawn when the animation is at rest, and the hand passes between the two without a step.
 *
 * <h2>The failure these tests reproduce</h2>
 * <p>The composition used to add one constant locator offset to every authored arm frame. The support hand therefore followed
 * the authored <em>motion</em> but not the authored <em>path</em>: during the shipped reload it stayed 2.69 model units to the
 * side of the magazine the clip reaches for (measured in game, {@code |shift| = 2.6910} on every frame of the reload), so the
 * reload and the inspection visibly stopped looking like the animations the pack ships. These tests assert the rendered arm
 * against the authored frame itself - the no-grip behaviour - not against the composition formula, so they fail on the offset
 * and pass on the hand-over.</p>
 */
class GripAuthoredBehaviourTest {

    private static final String RELOAD = "anim.model.reload";
    private static final String INSPECT = "anim.model.inspect";

    @Test
    void theReloadIsDrawnExactlyAsAuthored(@TempDir Path root) throws Exception {
        assertDrawnAsAuthored(new ArmCompositionFixture(root), RELOAD);
    }

    @Test
    void theInspectIsDrawnExactlyAsAuthored(@TempDir Path root) throws Exception {
        assertDrawnAsAuthored(new ArmCompositionFixture(root), INSPECT);
    }

    @Test
    void theIdleStaysOnTheLocator(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (double time : new double[] {0.0, 0.75, 1.5, 2.25, 3.0}) {
            WeaponPose authored = fixture.sample("anim.model.idle", time);
            WeaponPose composed = fixture.compose(authored, fixture.influence("anim.model.idle", time),
                    fixture.base(authored), null, 0.0F, 1.0F);
            assertNear(fixture.base(authored).bone(LEFT).position(), composed.bone(LEFT).position(), 1.0E-5,
                    "idle at " + time + "s is the locator base, not the authored rest channel");
            fixture.assertPalmOnPosedLocator(composed, "idle at " + time + "s keeps the palm on the locator");
        }
    }

    @Test
    void theClipsReturnToTheLocatorWhenTheyEnd(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (String clip : new String[] {RELOAD, INSPECT}) {
            double length = fixture.animations.animations().get(clip).lengthSeconds();
            WeaponPose composed = fixture.compose(clip, length - 0.02);
            fixture.assertPalmOnPosedLocator(composed, clip + " hands the hand back to the locator");
        }
    }

    @Test
    void theAuthoredScaleIsNeverNormalisedAway(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        // The shipped clips author (1, 1.5, 1) on both arm bones next to their motion; that stretch is intended.
        for (String clip : new String[] {RELOAD, INSPECT}) {
            double length = fixture.animations.animations().get(clip).lengthSeconds();
            for (double fraction : new double[] {0.1, 0.3, 0.5, 0.7, 0.9}) {
                double time = length * fraction;
                WeaponPose authored = fixture.sample(clip, time);
                WeaponPose composed = fixture.compose(authored, fixture.influence(clip, time),
                        fixture.base(authored), null, 0.0F, 1.0F);
                assertNear(authored.bone(LEFT).scale(), composed.bone(LEFT).scale(), 1.0E-5,
                        clip + " at " + time + "s keeps the authored arm scale");
                assertNear(new Vec3(1.0F, 1.5F, 1.0F), composed.bone(LEFT).scale(), 1.0E-5,
                        clip + " at " + time + "s draws the authored (1, 1.5, 1) stretch");
            }
        }

        // And an authored stretch that is deliberately different from the rest scale is drawn as authored too.
        BedrockAnimation stretch = ArmCompositionFixture.syntheticClip("anim.test.arm_stretch", """
                {"animation_length": 1.0,
                 "bones": {"left_hand": {"scale": {"0.0": [1, 1.5, 1], "1.0": [1, 3, 1]}}}}
                """);
        WeaponPose authored = ArmCompositionFixture.sample(stretch, 1.0);
        WeaponPose composed = fixture.compose(authored, ArmCompositionFixture.influence(stretch, 1.0),
                fixture.base(authored), null, 0.0F, 1.0F);
        assertNear(new Vec3(1.0F, 3.0F, 1.0F), composed.bone(LEFT).scale(), 1.0E-5,
                "a deliberate 2x arm stretch reaches the renderer unchanged");
    }

    @Test
    void bothArmsComposeIndependently(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(INSPECT, 10.25);
        WeaponPose composed = fixture.compose(authored, fixture.influence(INSPECT, 10.25),
                fixture.base(authored), null, 0.0F, 1.0F);
        // The support arm is the one the attachment places; it is drawn as its authored frame here because the clip carries
        // it away from rest. The other arm has no locator and must simply be the authored pose.
        assertTrue(distance(authored.bone(LEFT).position(), fixture.reference().bone(LEFT).position()) > 4.0F,
                "the inspection really moves the support arm at this time");
        assertNear(authored.bone(LEFT).position(), composed.bone(LEFT).position(), 1.0E-4,
                "the support arm is the authored frame");
        assertNear(authored.bone(RIGHT).position(), composed.bone(RIGHT).position(), 1.0E-4,
                "the other arm is the authored frame");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(RIGHT), authored.bone(RIGHT).rotation()),
                rotationMatrix(fixture.weapon.bone(RIGHT), composed.bone(RIGHT).rotation()),
                "the other arm keeps its authored orientation");
    }


    @Test
    void theHandOverBetweenTheLocatorAndTheAnimationHasNoStep(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (String clip : new String[] {RELOAD, INSPECT}) {
            double length = fixture.animations.animations().get(clip).lengthSeconds();
            Vec3 previous = null;
            double previousAuthored = 0.0;
            for (double time = 0.0; time <= length; time += 0.05) {
                WeaponPose authored = fixture.sample(clip, time);
                WeaponPose composed = fixture.compose(authored, fixture.influence(clip, time),
                        fixture.base(authored), null, 0.0F, 1.0F);
                Vec3 arm = composed.bone(LEFT).position();
                double authoredStep = distance(authored.bone(LEFT).position(),
                        fixture.sample(clip, previousAuthored).bone(LEFT).position());
                if (previous != null) {
                    double step = distance(previous, arm);
                    // The hand may not move further in one frame than the animation itself plus the part of the grip offset
                    // that is being handed over; a jump between two unrelated poses is far larger than this bound.
                    assertTrue(step <= authoredStep + 1.8,
                            clip + " at " + time + "s moves the arm " + step + " units in one frame (authored "
                                    + authoredStep + ")");
                }
                previous = arm;
                previousAuthored = time;
            }
        }
    }

    /**
     * Asserts that every frame in which the clip has deliberately moved the arm is the authored frame, and that the first and
     * last frames - where the clip holds the rest pose - are the locator base.
     */
    private static void assertDrawnAsAuthored(ArmCompositionFixture fixture, String clip) {
        double length = fixture.animations.animations().get(clip).lengthSeconds();
        Vec3 reference = fixture.reference().bone(LEFT).position();
        int moving = 0;
        for (double time = 0.0; time <= length - 0.01; time += 0.05) {
            WeaponPose authored = fixture.sample(clip, time);
            WeaponPose composed = fixture.compose(authored, fixture.influence(clip, time),
                    fixture.base(authored), null, 0.0F, 1.0F);
            double authoredDeviation = distance(authored.bone(LEFT).position(), reference);
            if (authoredDeviation > 4.0) {
                moving++;
                assertNear(authored.bone(LEFT).position(), composed.bone(LEFT).position(), 1.0E-4,
                        clip + " at " + time + "s draws the authored position, not an offset copy of it");
                assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), authored.bone(LEFT).rotation()),
                        rotationMatrix(fixture.weapon.bone(LEFT), composed.bone(LEFT).rotation()),
                        clip + " at " + time + "s draws the authored orientation");
            }
        }
        assertTrue(moving > 4, clip + " has to move the support arm away from rest for this test to mean anything");

        // The frames the clip holds at rest are the locator base: that is the "the offset returns to zero" half.
        WeaponPose idleAuthored = fixture.sample(clip, 0.0);
        WeaponPose idleComposed = fixture.compose(idleAuthored, fixture.influence(clip, 0.0),
                fixture.base(idleAuthored), null, 0.0F, 1.0F);
        assertNear(fixture.base(idleAuthored).bone(LEFT).position(), idleComposed.bone(LEFT).position(), 1.0E-4,
                clip + " starts on the locator base");
        WeaponPose lastAuthored = fixture.sample(clip, length - 0.01);
        WeaponPose lastComposed = fixture.compose(lastAuthored, fixture.influence(clip, length - 0.01),
                fixture.base(lastAuthored), null, 0.0F, 1.0F);
        fixture.assertPalmOnPosedLocator(lastComposed, clip + " ends on the locator");
    }

    /** The reference scale really is the (1, 1.5, 1) stretch these tests are about. */
    @Test
    void theShippedRestScaleIsTheIntentionalStretch(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose idle = WeaponPose.fromSampledAnimation(AnimationSampler.sample(
                fixture.animations.animations().get("anim.model.idle"), 0.0));
        assertEquals(new Vec3(1.0F, 1.5F, 1.0F), idle.bone(LEFT).scale(),
                "the shipped idle authors the (1, 1.5, 1) arm stretch this contract keeps");
    }
}
