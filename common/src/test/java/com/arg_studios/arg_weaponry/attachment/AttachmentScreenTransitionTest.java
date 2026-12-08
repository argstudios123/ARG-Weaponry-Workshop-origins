package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenClips;
import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenTimeline;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.LoopMode;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationController;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseBlend;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The attachment screen's three reserved clips, end to end: Start once, Loop, End once, and the hand-off back to gameplay.
 *
 * <h2>The failure these tests reproduce</h2>
 * <p>The screen plays Start and End once even though the shipped data declares them {@code loop: true}, but the sampler
 * resolved a time with the clip's own property instead of the mode the controller was playing. The clock therefore clamped at
 * the clip's length while the sample wrapped it back to {@code 0.0}, so the last drawn frame of Start and of End was their
 * <em>first</em> frame - measured as a 26.19-unit step of the support hand, immediately before each hand-over.</p>
 */
class AttachmentScreenTransitionTest {

    private static final double TICK = 0.05;
    private static final float[] PARTIALS = {0.0F, 0.34F, 0.67F};
    /** One render frame at twenty ticks per second is 1/60 s; the clips themselves move up to ~6 units in that time. */
    private static final double MAX_FRAME_STEP_UNITS = 8.0;

    @Test
    void startHandsOverToLoopWithoutAStep(@TempDir Path root) throws Exception {
        Timeline timeline = new Timeline(new ArmCompositionFixture(root));
        List<Frame> frames = timeline.run(12, -1);
        assertTrue(frames.stream().anyMatch(f -> f.state == AttachmentScreenTimeline.State.LOOP),
                "Start finishes and the loop takes over");
        assertNoDiscontinuity(frames, "Start -> Loop");
    }

    @Test
    void loopHandsOverToEndWithoutAStep(@TempDir Path root) throws Exception {
        Timeline timeline = new Timeline(new ArmCompositionFixture(root));
        List<Frame> frames = timeline.run(30, 20);
        assertTrue(frames.stream().anyMatch(f -> f.state == AttachmentScreenTimeline.State.END),
                "closing during the loop plays the closing clip");
        assertNoDiscontinuity(frames, "Loop -> End");
    }

    @Test
    void endHandsTheArmBackToTheGameplayPose(@TempDir Path root) throws Exception {
        Timeline timeline = new Timeline(new ArmCompositionFixture(root));
        List<Frame> frames = timeline.run(50, 20);
        assertTrue(frames.stream().anyMatch(f -> f.state == AttachmentScreenTimeline.State.HANDOFF),
                "the closing clip hands the arm back");
        assertFalse(timeline.timeline.isActive(), "and then the screen stops owning the pose");

        Frame last = frames.get(frames.size() - 1);
        SampledBone arm = last.pose.bone(LEFT);
        assertNotNull(arm, "the last frame of the hand-off still draws the support arm");
        // The hand-off eases towards the pose the caller supplies on every frame, so its last frame is that pose exactly.
        assertNear(timeline.gameplay().bone(LEFT).position(), arm.position(), 1.0E-4,
                "the hand-off finishes on the current gameplay position");
        assertEquals(timeline.gameplay().bone(LEFT).scale(), arm.scale(),
                "the hand-off finishes on the current gameplay scale");
    }

    @Test
    void closingDuringStartIsSmoothed(@TempDir Path root) throws Exception {
        Timeline timeline = new Timeline(new ArmCompositionFixture(root));
        // Close two ticks in, while the opening clip is still playing.
        List<Frame> frames = timeline.run(30, 2);
        assertTrue(frames.stream().anyMatch(f -> f.state == AttachmentScreenTimeline.State.END),
                "closing during Start plays the closing clip");
        assertNoDiscontinuity(frames, "Start -> End");
    }

    @Test
    void positionRotationAndScaleStayContinuous(@TempDir Path root) throws Exception {
        Timeline timeline = new Timeline(new ArmCompositionFixture(root));
        List<Frame> frames = timeline.run(30, 20);
        for (int index = 1; index < frames.size(); index++) {
            Frame previous = frames.get(index - 1);
            Frame current = frames.get(index);
            double step = distance(previous.armPosition(), current.armPosition());
            assertTrue(step <= MAX_FRAME_STEP_UNITS,
                    "position at " + current.label() + " steps " + step + " units in one frame");
            double angle = WeaponPoseBlend.angleDegrees(previous.armRotation(), current.armRotation());
            assertTrue(angle <= 24.0,
                    "rotation at " + current.label() + " turns " + angle + " degrees in one frame");
            assertEquals(previous.armScale(), current.armScale(),
                    "scale at " + current.label() + " does not pop");
            assertEquals(new Vec3(1.0F, 1.5F, 1.0F), current.armScale(),
                    "the authored (1, 1.5, 1) stretch is preserved at " + current.label());
        }
    }


    @Test
    void ordinaryUpdatesNeverRestartTheSequence(@TempDir Path root) throws Exception {
        Timeline timeline = new Timeline(new ArmCompositionFixture(root));
        timeline.open();
        for (int tick = 0; tick < 12; tick++) {
            timeline.tickAndSample();
        }
        assertEquals(AttachmentScreenTimeline.State.LOOP, timeline.timeline.state(), "the loop owns the pose");

        // A GUI that re-sends its selection on an ordinary update must not restart anything: the slot clip plays, and
        // asking for the very same clip again is a no-op that keeps its phase.
        BedrockAnimation slot = ArmCompositionFixture.syntheticClip("anim.model.attachments_screen_slot_scope", """
                {"animation_length": 1.0,
                 "bones": {"left_hand": {"position": {"0.0": [0, 0, 0], "1.0": [3, 0, 0]}}}}
                """);
        assertTrue(timeline.timeline.playSlot(slot), "a selected slot with an authored clip plays it");
        timeline.tickAndSample();
        timeline.tickAndSample();
        double before = timeline.loopTime();
        assertTrue(before > 0.0, "the slot clip has advanced");
        assertTrue(timeline.timeline.playSlot(slot), "re-sending the same selection is accepted");
        assertEquals(before, timeline.loopTime(), 1.0E-9,
                "and it does not reset the clip (" + before + " -> " + timeline.loopTime() + ")");
        assertFalse(timeline.timeline.playSlot(null), "a slot with no authored clip changes nothing");
    }

    @Test
    void aMissingClipDegradesGracefully(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        AttachmentScreenTimeline noStart = new AttachmentScreenTimeline();
        // No Start clip: the sequence begins on the loop.
        assertTrue(noStart.open(null, fixture.animations.animations().get(AttachmentScreenClips.LOOP), null),
                "a weapon without Start still gets a screen pose");
        assertEquals(AttachmentScreenTimeline.State.LOOP, noStart.state(),
                "the loop is what a weapon without Start plays");
        assertNotNull(noStart.pose(fixture.sample("anim.model.idle", 0.0), 0.0), "and it draws a pose");

        // No clips at all: the timeline stays inactive and the gameplay pose is drawn.
        AttachmentScreenTimeline empty = new AttachmentScreenTimeline();
        assertFalse(empty.open(null, null, null), "a weapon without any screen clip does not activate");
        assertFalse(empty.isActive(), "and the screen never owns the pose");
        assertNull(empty.pose(fixture.sample("anim.model.idle", 0.0), 0.0), "so the gameplay pose is drawn");

        // No End clip: closing still hands the arm back instead of cutting.
        AttachmentScreenTimeline noEnd = new AttachmentScreenTimeline();
        assertTrue(noEnd.open(fixture.animations.animations().get(AttachmentScreenClips.START),
                fixture.animations.animations().get(AttachmentScreenClips.LOOP), null), "Start and Loop are enough");
        noEnd.close();
        assertEquals(AttachmentScreenTimeline.State.HANDOFF, noEnd.state(),
                "closing without an End clip hands the arm straight back");
    }

    /** The root-cause regression: a clip that declares {@code loop} but is played once has to hold its final frame. */
    @Test
    void aClipPlayedOnceHoldsItsFinalFrame(@TempDir Path root) throws Exception {
        new ArmCompositionFixture(root);
        BedrockAnimation looping = ArmCompositionFixture.syntheticClip("anim.test.once", """
                {"loop": true, "animation_length": 0.5,
                 "bones": {"left_hand": {"position": {"0.0": [0, 0, 0], "0.5": [20, 0, 0]}}}}
                """);
        WeaponAnimationController controller = new WeaponAnimationController();
        controller.play(looping, LoopMode.ONCE);
        for (int tick = 0; tick < 12; tick++) {
            controller.tick(TICK);
        }
        assertTrue(controller.isFinished(), "the clip has finished");
        Vec3 atEnd = controller.poseAt(0.0).bone("left_hand").position();
        Vec3 afterEnd = controller.poseAt(0.04).bone("left_hand").position();
        assertNear(new Vec3(20.0F, 0.0F, 0.0F), atEnd, 1.0E-4,
                "the clip's final frame is its authored end pose");
        assertNear(atEnd, afterEnd, 1.0E-4,
                "and it is still that pose a fraction of a tick later, instead of wrapping to the first frame");
    }

    private static void assertNoDiscontinuity(List<Frame> frames, String boundary) {
        assertTrue(frames.size() > 6, boundary + ": the run has to cover both clips");
        double worst = 0.0;
        for (int index = 1; index < frames.size(); index++) {
            worst = Math.max(worst, distance(frames.get(index - 1).armPosition(), frames.get(index).armPosition()));
        }
        assertTrue(worst <= MAX_FRAME_STEP_UNITS,
                boundary + ": the largest single-frame step is " + worst + " units, which is a snap, not a transition");
    }

    /** One rendered frame of the sequence. */
    private record Frame(AttachmentScreenTimeline.State state, WeaponPose pose) {

        Vec3 armPosition() {
            SampledBone arm = pose.bone(LEFT);
            return arm == null || arm.position() == null ? Vec3.ZERO : arm.position();
        }

        Vec3 armRotation() {
            SampledBone arm = pose.bone(LEFT);
            return arm == null || arm.rotation() == null ? Vec3.ZERO : arm.rotation();
        }

        Vec3 armScale() {
            SampledBone arm = pose.bone(LEFT);
            return arm == null ? null : arm.scale();
        }

        String label() {
            return state + " t=" + String.format(java.util.Locale.ROOT, "%.2f", pose.timeSeconds());
        }
    }

    /** Drives the real timeline the way the client tick and the renderer do: one tick, then three rendered frames. */
    private static final class Timeline {

        final AttachmentScreenTimeline timeline = new AttachmentScreenTimeline();
        final ArmCompositionFixture fixture;
        final WeaponPose gameplay;
        private final List<Frame> frames = new ArrayList<>();

        Timeline(ArmCompositionFixture fixture) {
            this.fixture = fixture;
            this.gameplay = fixture.sample("anim.model.idle", 0.0);
        }

        WeaponPose gameplay() {
            return gameplay;
        }

        BedrockAnimation loopClip() {
            return fixture.animations.animations().get(AttachmentScreenClips.LOOP);
        }

        void open() {
            timeline.open(fixture.animations.animations().get(AttachmentScreenClips.START),
                    fixture.animations.animations().get(AttachmentScreenClips.LOOP),
                    fixture.animations.animations().get(AttachmentScreenClips.END));
        }

        double loopTime() {
            return frames.isEmpty() ? 0.0 : frames.get(frames.size() - 1).pose.timeSeconds();
        }

        void tickAndSample() {
            timeline.tick(TICK);
            for (float partial : PARTIALS) {
                sample(partial);
            }
        }

        private void sample(float partial) {
            WeaponPose pose = timeline.pose(gameplay, partial * TICK);
            if (pose != null) {
                frames.add(new Frame(timeline.state(), pose));
            }
        }

        /**
         * Runs the sequence.
         *
         * @param ticks     how many ticks to run
         * @param closeTick the tick at which the screen closes, or {@code -1}
         * @return every rendered frame
         */
        List<Frame> run(int ticks, int closeTick) {
            open();
            for (int tick = 0; tick < ticks; tick++) {
                if (tick == closeTick) {
                    timeline.close();
                }
                if (timeline.isActive()) {
                    tickAndSample();
                }
            }
            return List.copyOf(frames);
        }
    }
}
