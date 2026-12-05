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
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.ChannelKind;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.ArmPoseComposition;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * The attachment screen's start -> loop -> end sequence, composed over the dynamic attachment grip.
 *
 * <p>This is the sequence that exposed the regression: the screen owns its own playback object, and the renderer used to
 * draw its pose <em>raw</em>. Without a grip the raw pose is exactly the authored animation, so it looked right; with a grip
 * the hand was not on the attachment locator at all, opening/closing the screen jumped between the grip base and the
 * authored absolute rest, and - once composed - the old track-edge release dragged the authored hold back to the grip before
 * the clip had even ended.</p>
 */
class AttachmentScreenSequenceTest {

    private static final String START = "anim.model.attachments_screen_position_start";
    private static final String LOOP = "anim.model.attachments_screen_position_loop";
    private static final String END = "anim.model.attachments_screen_position_end";

    /** The last frame the controller renders before it switches clips (the exact clip length wraps in the sampler). */
    private static final double START_LAST = 0.37;
    private static final double LOOP_LAST = 3.37;
    private static final double END_LAST = 0.49;

    @Test
    void theScreenOpensFromTheGripBaseWithoutAJump(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose gameplay = fixture.compose("anim.model.idle", 0.0);
        WeaponPose first = fixture.composeScreen(START, 0.0, true);

        assertNear(gameplay.bone(LEFT).position(), first.bone(LEFT).position(), 1.0E-4,
                "the first screen frame is the same grip base the gameplay pose was drawn with");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), gameplay.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), first.bone(LEFT).rotation()),
                "and the same orientation");
        fixture.assertPalmOnLocator(first, fixture.placement(fixture.sample(START, 0.0)),
                "the first screen frame keeps the palm on the locator");

        // The old path drew the raw pose: that is the jump the grip installation introduced.
        WeaponPose raw = fixture.sample(START, 0.0);
        WeaponPose withoutGrip = ArmPoseComposition.compose(fixture.weapon, raw, fixture.reference(), null, null,
                BoneInfluence.NONE, 0.0F, 0.0F);
        assertTrue(distance(withoutGrip.bone(LEFT).position(), first.bone(LEFT).position()) > 1.0F,
                "the raw absolute pose is more than a unit away from the grip base - exactly the old open jump");
    }

    @Test
    void theStartHoldIsNotPulledBackToTheGrip(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        Vec3 reference = fixture.reference().bone(LEFT).position();
        double[] holdTimes = {0.32, 0.35, START_LAST};
        for (double time : holdTimes) {
            WeaponPose raw = fixture.sample(START, time);
            WeaponPose held = fixture.composeScreen(START, time, true);
            assertNear(raw.bone(LEFT).position(), held.bone(LEFT).position(), 1.0E-4,
                    "the authored hold at " + time + "s is drawn as authored");
            assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), raw.bone(LEFT).rotation()),
                    rotationMatrix(fixture.weapon.bone(LEFT), held.bone(LEFT).rotation()),
                    "and so is the authored hold rotation at " + time + "s");

            // The historic release rule at the last keyframe is the twitch this fix removes: it drags the hand back towards
            // the grip while the clip still draws the hold.
            WeaponPose released = fixture.composeScreen(START, time, false);
            assertTrue(distance(released.bone(LEFT).position(), held.bone(LEFT).position()) > 0.5F,
                    "the old release rule differs by more than half a unit at " + time + "s");
        }
        // At the last authored keyframe both rules agree; the divergence only exists after it.
        WeaponPose atKeyframe = fixture.composeScreen(START, 0.2917, false);
        assertNear(fixture.composeScreen(START, 0.2917, true).bone(LEFT).position(),
                atKeyframe.bone(LEFT).position(), 1.0E-4,
                "at the keyframe itself the two rules still agree");
        assertEquals(1.0F, fixture.screenInfluence(START, 0.35, true).weight(LEFT, ChannelKind.POSITION), 1.0E-4F,
                "the position track holds full influence through the authored hold");
        assertEquals(1.0F, fixture.screenInfluence(START, 0.35, true).weight(LEFT, ChannelKind.ROTATION), 1.0E-4F,
                "and so does the rotation track");
    }

    @Test
    void startToLoopIsContinuous(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose startEnd = fixture.composeScreen(START, START_LAST, true);
        WeaponPose loopStart = fixture.composeScreen(LOOP, 0.0, false);
        assertNear(startEnd.bone(LEFT).position(), loopStart.bone(LEFT).position(), 1.0E-4,
                "Start's last drawn pose is Loop's first pose (position)");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), startEnd.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), loopStart.bone(LEFT).rotation()),
                "Start's last drawn pose is Loop's first pose (rotation)");
        assertNear(startEnd.bone(LEFT).scale(), loopStart.bone(LEFT).scale(), 1.0E-6,
                "and the authored scale is identical on both sides");
    }

    @Test
    void loopToEndIsContinuous(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose loopEnd = fixture.composeScreen(LOOP, LOOP_LAST, false);
        WeaponPose endStart = fixture.composeScreen(END, 0.0, true);
        assertNear(loopEnd.bone(LEFT).position(), endStart.bone(LEFT).position(), 1.0E-2,
                "Loop's last drawn pose is End's first pose (position)");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), loopEnd.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), endStart.bone(LEFT).rotation()),
                "Loop's last drawn pose is End's first pose (rotation)");
    }

    @Test
    void theScreenClosesOnTheGripBaseWithoutAJump(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose end = fixture.composeScreen(END, END_LAST, true);
        WeaponPose gameplay = fixture.compose("anim.model.idle", 0.0);
        assertNear(gameplay.bone(LEFT).position(), end.bone(LEFT).position(), 1.0E-4,
                "the last End frame is the grip base the gameplay pose resumes with");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), gameplay.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), end.bone(LEFT).rotation()),
                "and the same orientation");
        fixture.assertPalmOnPosedLocator(end, "End completion restores the locator base pose");
    }

    @Test
    void theBasePoseIsStableAcrossTheClipChanges(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        SampledBone startBase = fixture.base(fixture.sample(START, START_LAST)).bone(LEFT);
        SampledBone loopBase = fixture.base(fixture.sample(LOOP, 0.0)).bone(LEFT);
        assertNear(startBase.position(), loopBase.position(), 1.0E-5,
                "the locator base position is identical at the Start -> Loop switch");
        assertNear(com.arg_studios.arg_weaponry.weapon.model.Vec3.ZERO,
                startBase.rotation() == null ? com.arg_studios.arg_weaponry.weapon.model.Vec3.ZERO
                        : startBase.rotation(), 1.0E-5,
                "Start's base orientation is the unrotated locator");
        assertNear(startBase.position(), loopBase.position(), 1.0E-5,
                "and it does not change when Loop begins");

        SampledBone loopEndBase = fixture.base(fixture.sample(LOOP, LOOP_LAST)).bone(LEFT);
        SampledBone endBase = fixture.base(fixture.sample(END, 0.0)).bone(LEFT);
        assertNear(loopEndBase.position(), endBase.position(), 1.0E-2,
                "the locator base position is identical at the Loop -> End switch");
        assertNear(startBase.scale(), loopBase.scale(), 1.0E-6,
                "the base scale is the same rest scale across the clips");
    }

    @Test
    void compositionIsPureAndNeverAccumulates(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose first = fixture.composeScreen(START, 0.35, true);
        WeaponPose again = fixture.composeScreen(START, 0.35, true);
        assertEquals(first.bone(LEFT), again.bone(LEFT),
                "sampling the same pose twice produces exactly the same composed arm");

        // Composing End after Start must be identical to composing End on its own: the runtime must not feed a previous
        // composed pose back into the next base solve.
        fixture.composeScreen(START, 0.2, true);
        WeaponPose endAfterStart = fixture.composeScreen(END, 0.2, true);
        WeaponPose endAlone = fixture.composeScreen(END, 0.2, true);
        assertEquals(endAlone.bone(LEFT), endAfterStart.bone(LEFT),
                "no transform from the previous clip accumulates into the next one");
    }

    @Test
    void theOtherArmAndTheAuthoredScaleAreUntouched(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        Vec3 referenceRight = fixture.reference().bone(RIGHT).position();
        Vec3 referenceRightRotation = fixture.reference().bone(RIGHT).rotation() == null
                ? Vec3.ZERO : fixture.reference().bone(RIGHT).rotation();
        for (String clip : new String[] {START, LOOP, END}) {
            for (double time : new double[] {0.0, 0.2, 0.35}) {
                WeaponPose raw = fixture.sample(clip, time);
                WeaponPose pose = fixture.composeScreen(clip, time, !LOOP.equals(clip));
                assertNear(raw.bone(LEFT).scale(), pose.bone(LEFT).scale(), 1.0E-6,
                        clip + " keeps the authored left arm scale at " + time + "s");
                assertNear(raw.bone(RIGHT).scale(), pose.bone(RIGHT).scale(), 1.0E-6,
                        clip + " keeps the authored right arm scale at " + time + "s");
                assertNear(referenceRight, pose.bone(RIGHT).position(), 1.0E-6,
                        clip + " leaves the right (unkeyed) arm on its base position");
                assertNear(referenceRightRotation, pose.bone(RIGHT).rotation(), 1.0E-4,
                        clip + " leaves the right arm's orientation on its base");
            }
        }
    }

    @Test
    void aGripOverrideComposesWithTheScreenPose(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose override = fixture.sample("anim.model.grip_pose", 0.0);
        Vec3 reference = fixture.reference().bone(LEFT).position();

        // At the first screen frame the screen offset is zero, so the pose must equal the gameplay pose with the same
        // override: the override refines the locator base, it does not fight the screen clip.
        WeaponPose idleWithOverride = fixture.compose(fixture.sample("anim.model.idle", 0.0),
                fixture.influence("anim.model.idle", 0.0), fixture.base(), override, 1.0F, 1.0F);
        WeaponPose screenStart = fixture.sample(START, 0.0);
        WeaponPose screenWithOverride = fixture.compose(screenStart, fixture.screenInfluence(START, 0.0, true),
                fixture.base(screenStart), override, 1.0F, 1.0F);
        assertNear(idleWithOverride.bone(LEFT).position(), screenWithOverride.bone(LEFT).position(), 1.0E-4,
                "the override composes identically on the screen's first frame");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), idleWithOverride.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), screenWithOverride.bone(LEFT).rotation()),
                "and so does its rotation");

        // Mid-screen both offsets are present, each exactly once.
        WeaponPose screenMid = fixture.sample(LOOP, 0.5);
        WeaponPose withOverride = fixture.compose(screenMid, fixture.screenInfluence(LOOP, 0.5, false),
                fixture.base(screenMid), override, 1.0F, 1.0F);
        assertNear(screenMid.bone(LEFT).position(), withOverride.bone(LEFT).position(), 1.0E-4,
                "a screen clip that carries the arm away from rest is drawn as authored, override or not");
        assertNear(screenMid.bone(LEFT).scale(), withOverride.bone(LEFT).scale(), 1.0E-5,
                "the authored scale is preserved through the override composition");

        // blend_out removes the override again without disturbing the authored screen frame.
        WeaponPose withoutOverride = fixture.compose(screenMid, fixture.screenInfluence(LOOP, 0.5, false),
                fixture.base(screenMid), override, 0.0F, 1.0F);
        assertNear(screenMid.bone(LEFT).position(), withoutOverride.bone(LEFT).position(), 1.0E-4,
                "an override at weight zero leaves the authored screen frame untouched");
    }

    @Test
    void aDifferentLocatorMovesTheRestPoseAndNothingElse(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        Vec3 shift = new Vec3(0.0F, 4.0F, 2.0F);
        Vec3 reference = fixture.reference().bone(LEFT).position();
        int moving = 0;
        int atRest = 0;
        for (String clip : new String[] {START, LOOP, END}) {
            for (double time : new double[] {0.0, 0.2}) {
                WeaponPose raw = fixture.sample(clip, time);
                WeaponPose shipped = fixture.compose(raw, fixture.screenInfluence(clip, time, !LOOP.equals(clip)),
                        fixture.base(raw), null, 0.0F, 1.0F);
                WeaponPose moved = fixture.compose(raw, fixture.screenInfluence(clip, time, !LOOP.equals(clip)),
                        fixture.base(raw, fixture.shiftedLocator(shift)), null, 0.0F, 1.0F);
                boolean awayFromRest = raw.bone(LEFT).position() != null
                        && distance(raw.bone(LEFT).position(), reference) > 4.0;
                if (awayFromRest) {
                    moving++;
                    // The authored frame does not depend on where the grip is: that is the whole point of drawing it.
                    assertNear(shipped.bone(LEFT).position(), raw.bone(LEFT).position(), 1.0E-4,
                            clip + " draws its authored frame on the shipped locator");
                    assertNear(moved.bone(LEFT).position(), raw.bone(LEFT).position(), 1.0E-4,
                            clip + " draws its authored frame on a moved locator too");
                } else {
                    atRest++;
                    assertNear(add(shipped.bone(LEFT).position(), shift), moved.bone(LEFT).position(), 1.0E-3,
                            clip + " follows a different attachment locator by the locator shift while at rest");
                }
                assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), shipped.bone(LEFT).rotation()),
                        rotationMatrix(fixture.weapon.bone(LEFT), moved.bone(LEFT).rotation()),
                        clip + " keeps one orientation on both locators");
                assertNear(shipped.bone(LEFT).scale(), moved.bone(LEFT).scale(), 1.0E-6,
                        clip + " keeps the authored scale on both locators");
            }
        }
        assertTrue(moving > 0 && atRest > 0, "the sequence has to cover a moving frame and a rest frame");
    }

    @Test
    void reloadAndInspectStillComposeRelativeToTheBase(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        Vec3 base = fixture.base(fixture.sample("anim.model.reload", 1.1)).bone(LEFT).position();
        Vec3 reference = fixture.reference().bone(LEFT).position();
        WeaponPose authored = fixture.sample("anim.model.reload", 1.1);

        // The gameplay controller plays the reload once, so its track holds its last authored pose for the whole clip.
        WeaponPose composed = fixture.compose(authored,
                fixture.screenInfluence("anim.model.reload", 1.1, true), fixture.base(authored), null, 0.0F, 1.0F);
        assertNear(authored.bone(LEFT).position(), composed.bone(LEFT).position(), 1.0E-4,
                "the reload is drawn as its authored frame on the grip base");
        assertSameRotation(rotationMatrix(fixture.weapon.bone(LEFT), authored.bone(LEFT).rotation()),
                rotationMatrix(fixture.weapon.bone(LEFT), composed.bone(LEFT).rotation()),
                "and its orientation is the authored one (unrotated locator)");
        assertNear(authored.bone(LEFT).scale(), composed.bone(LEFT).scale(), 1.0E-6,
                "and its authored scale is preserved");
    }
}
