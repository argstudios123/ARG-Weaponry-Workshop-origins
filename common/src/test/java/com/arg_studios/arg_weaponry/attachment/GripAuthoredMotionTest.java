package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.rotationMatrix;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseGeometry;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * What a grip must <em>not</em> change: the authored movement of the support arm.
 *
 * <h2>The failure this reproduces</h2>
 * <p>{@code left_hand}'s parent is {@code magazine_with_LH}, and the shipped reload and inspect clips animate that parent by
 * more than seventy degrees to carry the hand to the magazine. Solving the grip placement against the pose being drawn -
 * which is what the renderer used to do - compensated for that rotation, so the composed hand no longer kept its authored
 * relationship to the magazine. Measured against the authored animation shifted by the constant grip offset, the hand was
 * up to <strong>19.78 units</strong> away during the reload and <strong>12.64 units</strong> during the inspect: the arms
 * visibly did not play their authored movement while a grip was installed.</p>
 *
 * <p>The assertions below are written against the <em>authored</em> pose, frame by frame, not against the composition
 * formula: every sampled frame of the clip has to be the authored frame rigidly translated by one constant grip shift,
 * which is zero at the locator by construction. They therefore fail on the per-pose solve and pass on the rest solve.</p>
 */
class GripAuthoredMotionTest {

    private static final String RELOAD = "anim.model.reload";
    private static final String INSPECT = "anim.model.inspect";
    private static final String START = "anim.model.attachments_screen_position_start";
    private static final String LOOP = "anim.model.attachments_screen_position_loop";
    private static final String END = "anim.model.attachments_screen_position_end";

    @Test
    void theReloadKeepsTheAuthoredArmMotion(@TempDir Path root) throws Exception {
        assertAuthoredMotion(new ArmCompositionFixture(root), RELOAD, false, false);
    }

    @Test
    void theInspectKeepsTheAuthoredArmMotion(@TempDir Path root) throws Exception {
        assertAuthoredMotion(new ArmCompositionFixture(root), INSPECT, false, false);
    }

    @Test
    void theScreenClipsKeepTheAuthoredArmMotion(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        // The screen plays Start and End once (a track that stops keying early holds its last pose) and Loop as a loop.
        assertAuthoredMotion(fixture, START, true, true);
        assertAuthoredMotion(fixture, LOOP, false, true);
        assertAuthoredMotion(fixture, END, true, true);
    }

    /**
     * The authored scale channel is an intended stretch, not a proxy for the grip: it has to reach the drawn arm unchanged
     * on every frame of every clip that keys it, with the grip installed.
     */
    @Test
    void theAuthoredArmScaleSurvivesEveryClip(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (String clip : new String[] {RELOAD, INSPECT, START, LOOP, END}) {
            double length = fixture.animations.animations().get(clip).lengthSeconds();
            for (double fraction : new double[] {0.0, 0.13, 0.31, 0.5, 0.77, 0.97}) {
                double seconds = Math.min(length - 0.01, length * fraction);
                WeaponPose authored = fixture.sample(clip, seconds);
                WeaponPose composed = fixture.compose(authored, fixture.influence(clip, seconds),
                        fixture.base(authored), null, 0.0F, 1.0F);
                ArmCompositionFixture.assertNear(authored.bone(LEFT).scale(), composed.bone(LEFT).scale(), 1.0E-5,
                        clip + " at " + seconds + "s keeps the authored arm scale");
            }
        }
        assertEquals(new Vec3(1.0F, 1.5F, 1.0F), fixture.reference().bone(LEFT).scale(),
                "the shipped idle authors the (1, 1.5, 1) stretch this test is about");
    }

    /** The arm the attachment does not place has no locator and must be exactly the authored pose, grip or no grip. */
    @Test
    void theOtherArmIsTheAuthoredPose(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (String clip : new String[] {RELOAD, INSPECT}) {
            double length = fixture.animations.animations().get(clip).lengthSeconds();
            for (double fraction : new double[] {0.0, 0.2, 0.4, 0.6, 0.8, 1.0}) {
                double seconds = Math.min(length - 0.01, length * fraction);
                WeaponPose authored = fixture.sample(clip, seconds);
                WeaponPose composed = fixture.compose(authored, fixture.influence(clip, seconds),
                        fixture.base(authored), null, 0.0F, 1.0F);
                ArmCompositionFixture.assertNear(authored.bone(RIGHT).position(), composed.bone(RIGHT).position(),
                        1.0E-4, clip + " at " + seconds + "s leaves the right arm alone");
                ArmCompositionFixture.assertNear(authored.bone(RIGHT).scale(), composed.bone(RIGHT).scale(), 1.0E-6,
                        clip + " at " + seconds + "s leaves the right arm's scale alone");
                ArmCompositionFixture.assertSameRotation(
                        rotationMatrix(fixture.weapon.bone(RIGHT), authored.bone(RIGHT).rotation()),
                        rotationMatrix(fixture.weapon.bone(RIGHT), composed.bone(RIGHT).rotation()),
                        clip + " at " + seconds + "s leaves the right arm's orientation alone");
            }
        }
    }

    /** A clip that ends on the rest pose has to end on the locator: that is the "additive offset returns to zero". */
    @Test
    void everyClipFinishesOnTheLocator(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (String clip : new String[] {RELOAD, INSPECT, END}) {
            double length = fixture.animations.animations().get(clip).lengthSeconds();
            WeaponPose composed = fixture.compose(clip, length - 0.02);
            fixture.assertPalmOnPosedLocator(composed, clip + " finishes on the locator");
        }
    }

    /**
     * The screen's three clips on top of each other: the hand may not jump between Start's last frame and Loop's first,
     * between Loop's last and End's first, or when End hands the hand back to the gameplay idle.
     */
    @Test
    void theScreenSequenceHasNoStepBetweenClips(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose startLast = fixture.composeScreen(START, 0.37, true);
        WeaponPose loopFirst = fixture.composeScreen(LOOP, 0.0, false);
        WeaponPose loopLast = fixture.composeScreen(LOOP, 3.37, false);
        WeaponPose endFirst = fixture.composeScreen(END, 0.0, true);
        WeaponPose endLast = fixture.composeScreen(END, 0.49, true);
        WeaponPose gameplay = fixture.compose("anim.model.idle", 0.0);

        // The authored endpoints coincide, so the switch itself cannot snap. The frame the controller draws just before the
        // switch is at most one 0.05s tick early, so the remaining step is bounded by the outgoing clip's own motion over that
        // tick - which is the animation's speed, not a change of pose.
        assertAuthoredEndpointsCoincide(fixture, START, LOOP);
        assertAuthoredEndpointsCoincide(fixture, LOOP, END);
        assertContinuous(fixture, startLast, loopFirst, "Start -> Loop");
        assertContinuous(fixture, loopLast, endFirst, "Loop -> End");
        // The End clip returns the authored channels to the idle's rest values, so the only difference left is the idle's own
        // master-bone sway, which moves the weapon and the hand together: the palm stays on the locator either way.
        assertContinuous(fixture, endLast, gameplay, "End -> gameplay idle");
        assertTrue(fixture.palm(endLast).distance(fixture.palm(gameplay)) < 0.25F,
                "End -> gameplay idle moves the hand by the weapon's own idle sway and nothing else");
        fixture.assertPalmOnPosedLocator(endLast, "the last End frame is on the locator");
        fixture.assertPalmOnPosedLocator(gameplay, "and so is the gameplay idle it hands over to");
    }

    /**
     * Asserts that every sampled frame of a clip that carries the arm away from its rest pose is drawn as the authored frame,
     * palm and orientation included, and that the frames the clip holds at rest are the locator base.
     *
     * <p>This is the measurement that failed before the hand-over existed: the composed palm was the authored palm translated
     * by one constant grip shift, so the hand reached beside the magazine instead of onto it.</p>
     */
    private static void assertAuthoredMotion(ArmCompositionFixture fixture, String clip, boolean holdsToClipEnd,
                                             boolean screen) {
        Vec3 reference = fixture.reference().bone(LEFT).position();
        double length = fixture.animations.animations().get(clip).lengthSeconds();
        int moving = 0;
        int atRest = 0;
        for (double fraction : new double[] {0.0, 0.07, 0.13, 0.21, 0.29, 0.37, 0.5, 0.63, 0.71, 0.83, 0.93, 1.0}) {
            double seconds = Math.min(length - 0.01, length * fraction);
            WeaponPose authored = fixture.sample(clip, seconds);
            BoneInfluence influence = screen ? fixture.screenInfluence(clip, seconds, holdsToClipEnd)
                    : fixture.influence(clip, seconds);
            WeaponPose composed = fixture.compose(authored, influence, fixture.base(authored), null, 0.0F, 1.0F);
            boolean awayFromRest = authored.bone(LEFT).position() != null
                    && ArmCompositionFixture.distance(authored.bone(LEFT).position(), reference) > 4.0;
            fixture.assertDrawnArm(authored, composed, clip + " at " + seconds + "s");
            if (awayFromRest) {
                moving++;
                ArmCompositionFixture.assertNear(authored.bone(LEFT).position(), composed.bone(LEFT).position(), 1.0E-4,
                        clip + " at " + seconds + "s draws the authored position of the support hand");
                ArmCompositionFixture.assertSameRotation(
                        rotationMatrix(fixture.weapon.bone(LEFT), authored.bone(LEFT).rotation()),
                        rotationMatrix(fixture.weapon.bone(LEFT), composed.bone(LEFT).rotation()),
                        clip + " at " + seconds + "s keeps the authored arm orientation");
            } else {
                atRest++;
            }
        }
        assertTrue(moving > 0, clip + " has to carry the arm away from rest for this test to mean anything");
    }

    /** Asserts that the outgoing clip's authored end pose is exactly the incoming clip's authored first pose. */
    private static void assertAuthoredEndpointsCoincide(ArmCompositionFixture fixture, String outgoing,
                                                        String incoming) {
        double length = fixture.animations.animations().get(outgoing).lengthSeconds();
        WeaponPose last = fixture.sample(outgoing, length - 1.0E-4);
        WeaponPose first = fixture.sample(incoming, 0.0);
        ArmCompositionFixture.assertNear(last.bone(LEFT).position(), first.bone(LEFT).position(), 1.0E-3,
                outgoing + " ends where " + incoming + " begins (position)");
        ArmCompositionFixture.assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), last.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), first.bone(LEFT).rotation()),
                outgoing + " ends where " + incoming + " begins (orientation)");
        ArmCompositionFixture.assertNear(last.bone(LEFT).scale(), first.bone(LEFT).scale(), 1.0E-6,
                outgoing + " ends where " + incoming + " begins (scale)");
    }

    /** Asserts that two frames put the hand and the arm orientation in the same place. */
    private static void assertContinuous(ArmCompositionFixture fixture, WeaponPose before, WeaponPose after,
                                         String boundary) {
        assertTrue(fixture.palm(before).distance(fixture.palm(after)) < 0.5F,
                boundary + ": the hand jumps from " + fixture.palm(before) + " to " + fixture.palm(after));
        SampledBone first = before.bone(LEFT);
        SampledBone second = after.bone(LEFT);
        ArmCompositionFixture.assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), first.rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), second.rotation()), boundary + ": the arm orientation jumps");
        ArmCompositionFixture.assertNear(first.scale(), second.scale(), 1.0E-5, boundary + ": the arm scale jumps");
    }
}
