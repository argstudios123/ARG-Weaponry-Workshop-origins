package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.RIGHT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.grip.ArmPoseComposition;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseBlend;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * The grip pose IK blended with the Attachments screen's authored hand keyframes.
 *
 * <h2>What is pinned here</h2>
 * <p>The screen's start/loop/end clips animate the gun <em>and</em> the two hands, and the first-person pass draws them
 * through the weapon's grip runtime. Both halves must survive:</p>
 * <ul>
 *     <li>the <strong>IK stays applied</strong> while the screen owns the pose (it is never switched off), so wherever a
 *     screen clip holds the rest pose - the first frames of {@code _start}, the last frames of {@code _end} - the support
 *     hand is on the installed grip's locator and follows the gun;</li>
 *     <li>the clips' <strong>authored hand frames are drawn</strong> where the clip carries the hand away from the rest
 *     pose, because the screen clip's arm coverage is handed to the composition. With no coverage the hands freeze on the
 *     gun and the animations never play.</li>
 * </ul>
 *
 * <p>These assertions use the shipped M100 DMR, its shipped screen clips and its shipped skeleton grip, and mirror what
 * the grip runtime does with the screen pose: the base solved against the pose being drawn, the screen clip's own arm
 * coverage, and the attachment's blend ramp.</p>
 */
class AttachmentScreenGripPoseTest {

    private static final String START = "anim.model.attachments_screen_position_start";
    private static final String LOOP = "anim.model.attachments_screen_position_loop";
    private static final String END = "anim.model.attachments_screen_position_end";
    private static final String IDLE = "anim.model.idle";
    private static final String RELOAD = "anim.model.reload";
    private static final double BLEND = 0.2;

    /**
     * @return the pose the grip runtime draws for a screen clip: IK base solved under that pose, the clip's own arm
     *         coverage, and the grip fully applied - exactly what {@code composeScreenPose} passes
     */
    private static WeaponPose drawnScreenPose(ArmCompositionFixture fixture, String clip, double seconds,
                                              boolean holds) {
        WeaponPose authored = fixture.sample(clip, seconds);
        return fixture.compose(authored, fixture.screenInfluence(clip, seconds, holds), fixture.base(authored), null,
                0.0F, 1.0F);
    }

    /** The hands follow {@code left_hand} / {@code right_hand} of the opening clip. */
    @Test
    void theHandsFollowTheStartKeyframesOfBothHands(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (double seconds : new double[] {0.125, 0.1667, 0.25, 0.2917, 0.32}) {
            WeaponPose authored = fixture.sample(START, seconds);
            WeaponPose drawn = drawnScreenPose(fixture, START, seconds, true);
            assertTrue(distance(authored.bone(LEFT).position(), fixture.reference().bone(LEFT).position()) > 4.0F,
                    "the opening clip carries the support hand away from the rest pose at " + seconds + "s");
            assertNear(authored.bone(LEFT).position(), drawn.bone(LEFT).position(), 1.0E-4,
                    "left_hand follows the start clip at " + seconds + "s");
            assertNear(authored.bone(RIGHT).position(), drawn.bone(RIGHT).position(), 1.0E-4,
                    "right_hand follows the start clip at " + seconds + "s");
            fixture.assertDrawnArm(authored, drawn, "the start clip at " + seconds + "s");
        }
        // The opening frame is the IK hand-over: the clip's first keyframe is the rest pose, which the grip takes over, so
        // the screen opens on the same grip base the gameplay pose was drawn with instead of jumping to the rest position.
        WeaponPose first = drawnScreenPose(fixture, START, 0.0, true);
        WeaponPose gameplay = fixture.compose(IDLE, 0.0);
        assertNear(gameplay.bone(LEFT).position(), first.bone(LEFT).position(), 1.0E-4,
                "the first frame of the opening clip is the same grip base the gameplay pose was drawn with");
        fixture.assertPalmOnPosedLocator(first, "and its palm is on the grip the gun carries");
        assertNear(fixture.sample(START, 0.0).bone(RIGHT).position(), first.bone(RIGHT).position(), 1.0E-4,
                "right_hand starts on its own authored frame");
    }

    /** The hands follow {@code left_hand} / {@code right_hand} of the closing clip and finish on the grip. */
    @Test
    void theHandsFollowTheEndKeyframesOfBothHands(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (double seconds : new double[] {0.0, 0.0833, 0.1667, 0.25}) {
            WeaponPose authored = fixture.sample(END, seconds);
            WeaponPose drawn = drawnScreenPose(fixture, END, seconds, true);
            assertTrue(distance(authored.bone(LEFT).position(), fixture.reference().bone(LEFT).position()) > 4.0F,
                    "the closing clip still carries the support hand at " + seconds + "s");
            assertNear(authored.bone(LEFT).position(), drawn.bone(LEFT).position(), 1.0E-4,
                    "left_hand follows the end clip at " + seconds + "s");
            assertNear(authored.bone(RIGHT).position(), drawn.bone(RIGHT).position(), 1.0E-4,
                    "right_hand follows the end clip at " + seconds + "s");
            fixture.assertDrawnArm(authored, drawn, "the end clip at " + seconds + "s");
        }
        // The end clip's last authored keyframe is the rest pose, and the IK maps that back onto the grip: the sequence
        // finishes on the grip it started from, not on the rest position beside the magazine.
        WeaponPose last = drawnScreenPose(fixture, END, 0.45, true);
        fixture.assertPalmOnPosedLocator(last, "the closing clip finishes with the hand on the grip");
        WeaponPose gameplay = fixture.compose(IDLE, 0.0);
        assertNear(gameplay.bone(LEFT).position(), last.bone(LEFT).position(), 1.0E-4,
                "and on exactly the grip base the gameplay pose resumes with");
        assertTrue(distance(fixture.sample(END, 0.45).bone(LEFT).position(),
                        fixture.reference().bone(LEFT).position()) < 1.0F,
                "the end clip's last keyframe is the rest pose the IK takes the hand over from");
    }

    /** The IK is never switched off for the screen: wherever the clip holds the rest, the hand is on the grip. */
    @Test
    void theGripPoseIkStaysAppliedWhileTheScreenIsOpen(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        // The rest frames of the screen sequence: the opening clip's first frame and the closing clip's last frames.
        for (Object[] frame : new Object[][] {{START, 0.0, true}, {END, 0.35, true}, {END, 0.45, true}}) {
            String clip = (String) frame[0];
            double seconds = (Double) frame[1];
            WeaponPose drawn = drawnScreenPose(fixture, clip, seconds, (Boolean) frame[2]);
            fixture.assertPalmOnPosedLocator(drawn,
                    clip + " at " + seconds + "s has the clip at rest, so the IK holds the hand on the grip");
            assertTrue(distance(drawn.bone(LEFT).position(), fixture.reference().bone(LEFT).position()) > 0.1F,
                    "the drawn arm is the grip base, not the weapon's rest position beside the magazine");
        }
        // The IK base is still solved for every clip of the sequence while the screen owns the pose.
        for (String clip : new String[] {START, LOOP, END}) {
            SampledBone base = fixture.base(fixture.sample(clip, 0.1)).bone(LEFT);
            assertNotNull(base, clip + " still has a grip IK base solved while the screen is open");
        }
    }

    /**
     * The hands are not frozen on the gun: the authored keyframes move the drawn arms, and it is the screen clip's arm
     * coverage that carries them. Without it the same frame draws the IK base instead.
     */
    @Test
    void theAuthoredHandKeyframesMoveTheHandsInsteadOfFreezingThem(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(LOOP, 0.5);
        WeaponPose drawn = drawnScreenPose(fixture, LOOP, 0.5, false);
        assertNear(authored.bone(LEFT).position(), drawn.bone(LEFT).position(), 1.0E-4,
                "the loop clip's authored left_hand frame is drawn");
        assertTrue(distance(drawn.bone(LEFT).position(), fixture.base(authored).bone(LEFT).position()) > 4.0F,
                "the drawn hand is not the grip base: the animation plays instead of freezing the hand on the gun");

        // The regression this pins: with no arm coverage the composition keeps only the IK base.
        WeaponPose frozen = fixture.compose(authored, BoneInfluence.NONE, fixture.base(authored), null, 0.0F, 1.0F);
        assertNear(fixture.base(authored).bone(LEFT).position(), frozen.bone(LEFT).position(), 1.0E-4,
                "without the screen clip's arm coverage the hand is frozen on the grip");
        assertTrue(distance(frozen.bone(LEFT).position(), drawn.bone(LEFT).position()) > 4.0F,
                "which is what the screen clips' coverage restores");
    }

    /** Walking the whole sequence at frame time: the hands move, and no frame steps by a visible jump. */
    @Test
    void theHandOverAcrossTheWholeSequenceHasNoSnap(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        double step = 1.0 / 60.0;
        Vec3 previousStart = null;
        // Build the three clips back to back, as the screen timeline plays them: start once, loop, end once.
        java.util.List<double[]> sequence = new java.util.ArrayList<>();
        sequence.add(new double[] {0, fixture.animations.animations().get(START).lengthSeconds() - 0.01});
        sequence.add(new double[] {1, 0.5});
        sequence.add(new double[] {2, fixture.animations.animations().get(END).lengthSeconds() - 0.01});
        String[] clips = {START, LOOP, END};
        boolean[] holds = {true, false, true};
        double biggestStep = 0.0;
        double travelled = 0.0;
        for (double[] part : sequence) {
            int clip = (int) part[0];
            for (double t = 0.0; t <= part[1]; t += step) {
                WeaponPose drawn = drawnScreenPose(fixture, clips[clip], t, holds[clip]);
                Vec3 current = drawn.bone(LEFT).position();
                if (previousStart != null) {
                    double jump = distance(current, previousStart);
                    biggestStep = Math.max(biggestStep, jump);
                    travelled += jump;
                }
                previousStart = current;
            }
        }
        assertTrue(travelled > 4.0F, "the hands actually travel through the sequence: " + travelled);
        assertTrue(biggestStep < 4.0F, "no frame of the hand-over steps by a visible jump: " + biggestStep);
    }

    /** The attachment's own blend_in / blend_out is the ramp the screen path shares, so nothing snaps in or out. */
    @Test
    void theAttachmentBlendInAndBlendOutKeepTheHandOverSmooth(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample(START, 0.0);
        WeaponPose base = fixture.base(authored);
        GripPoseBlend blend = new GripPoseBlend();

        // A grip installed while the screen is open fades in over its own blend_in, and stays at full weight while the
        // screen's clips play - so the hand never steps between the IK and the authored frames.
        float halfway = blend.advance(BLEND / 2.0, true, BLEND, BLEND);
        assertTrue(halfway > 0.0F && halfway < 1.0F, "the grip blends in instead of snapping: " + halfway);
        assertEquals(1.0F, blend.advance(BLEND, true, BLEND, BLEND), 1.0E-6F, "and reaches full weight");
        for (int tick = 0; tick < 6; tick++) {
            assertEquals(1.0F, blend.advance(0.05, true, BLEND, BLEND), 1.0E-6F,
                    "the weight stays at one for the whole screen sequence");
        }
        // A grip removed during the screen fades out over its blend_out instead of cutting the arm free.
        float fadingOut = blend.advance(BLEND / 2.0, false, BLEND, BLEND);
        assertTrue(fadingOut > 0.0F && fadingOut < 1.0F, "the grip blends out instead of snapping: " + fadingOut);
        assertEquals(0.0F, blend.advance(BLEND, false, BLEND, BLEND), 1.0E-6F, "and reaches zero");

        // Mid-fade, at the clip's rest frame, the arm is between the drawn (IK) arm and the authored frame.
        WeaponPose composed = ArmPoseComposition.compose(fixture.weapon, authored, fixture.reference(), base, null,
                fixture.screenInfluence(START, 0.0, true), 0.0F, 0.5F);
        Vec3 authoredPosition = authored.bone(LEFT).position();
        Vec3 gripPosition = base.bone(LEFT).position();
        assertNear(new Vec3((authoredPosition.x() + gripPosition.x()) * 0.5F,
                        (authoredPosition.y() + gripPosition.y()) * 0.5F,
                        (authoredPosition.z() + gripPosition.z()) * 0.5F),
                composed.bone(LEFT).position(), 1.0E-2,
                "mid-fade the arm is between the authored frame and the grip");
    }

    /** The dedicated jump / off-ground screen clips go through the same hand path as the position clips. */
    @Test
    void theJumpAndOffGroundScreenClipsUseTheSameHandPath(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        for (String clip : new String[] {"anim.model.attachments_screen_jump_start",
                "anim.model.attachments_screen_jump_loop", "anim.model.attachments_screen_off_ground",
                "anim.model.attachments_screen_jump_end"}) {
            assertNotNull(fixture.animations.animations().get(clip), clip + " is a shipped clip");
            WeaponPose authored = fixture.sample(clip, 0.1);
            WeaponPose drawn = drawnScreenPose(fixture, clip, 0.1, false);
            assertTrue(distance(authored.bone(LEFT).position(), fixture.reference().bone(LEFT).position()) > 4.0F,
                    clip + " authors the support hand away from the rest pose");
            assertNear(authored.bone(LEFT).position(), drawn.bone(LEFT).position(), 1.0E-4,
                    clip + " draws its authored left_hand frame");
            assertNear(authored.bone(RIGHT).position(), drawn.bone(RIGHT).position(), 1.0E-4,
                    clip + " draws its authored right_hand frame");
            assertTrue(distance(drawn.bone(LEFT).position(), fixture.base(authored).bone(LEFT).position()) > 4.0F,
                    clip + " is not frozen on the grip either");
        }
    }

    /** Normal play is untouched: the gameplay clips keep composing over the same grip base. */
    @Test
    void normalPlayIsUnchanged(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        // Idle holds the grip.
        fixture.assertPalmOnPosedLocator(fixture.compose(IDLE, 0.0), "the gameplay idle holds the grip");
        // A reload still carries the hand to the magazine on its authored frames.
        WeaponPose reloadAuthored = fixture.sample(RELOAD, 1.1);
        WeaponPose reload = fixture.compose(reloadAuthored, fixture.influence(RELOAD, 1.1),
                fixture.base(reloadAuthored), null, 0.0F, 1.0F);
        assertNear(reloadAuthored.bone(LEFT).position(), reload.bone(LEFT).position(), 1.0E-4,
                "the gameplay reload still draws its authored hand frame");
        // And the reload finishes back on the grip.
        WeaponPose reloadEnd = fixture.compose(RELOAD, fixture.animations.animations().get(RELOAD)
                .lengthSeconds() - 0.02);
        fixture.assertPalmOnPosedLocator(reloadEnd, "and the reload still finishes on the grip locator");
    }
}
