package com.arg_studios.arg_weaponry.client.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.arg_studios.arg_weaponry.pack.PackMetadata;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponType;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionIntent;
import com.arg_studios.arg_weaponry.weapon.animation.LocomotionState;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;

/**
 * Task 3: an inspection or a reload that ends while the player is still sprint-jumping hands the sprint back through the
 * authored {@code run_end} recovery - the whole clip, at its own timing - and only then resumes the sprint-jump pose.
 *
 * <h2>What is measured</h2>
 * <p>The state the locomotion timeline reports, its recovery clock, and the composed pose's root and hand bone, so "the
 * recovery played in full and nothing else was inserted" is visible in the numbers and not just in a state name. The fixture
 * authors one distinct root per pose: idle {@code 0}, run {@code 3}, walk {@code 5}, run_end {@code 6}, sprint-jump
 * {@code 7}, inspect {@code 4}, reload {@code 1}; {@code run_end} is a genuine one-shot {@code 0.56 s} long.</p>
 */
class WeaponViewControllerAirborneActionExitTest {

    private static final String NS = "testpack";
    private static final WeaponViewController.Owner OWNER = new WeaponViewController.Owner(3, "testpack:test_weapon");
    private static final double TICK = 0.05;
    private static final int FRAMES = 4;

    private static final float INSPECT = 4.0F;
    private static final float RELOAD = 1.0F;
    private static final float RUN_END = 6.0F;
    private static final float SPRINT_JUMP = 7.0F;
    /** The plain (non-sprint) airborne hold, which a released sprint settles onto. */
    private static final float JUMP = 8.0F;

    /** {@code run_end} in this fixture is {@code 0.56 s} at rate {@code 1.0}, i.e. twelve client ticks. */
    private static final int RECOVERY_TICKS = 12;

    private static final double MAX_FRAME_STEP = 1.5;

    @TempDir
    Path root;

    private ContentPack pack;
    private WeaponDefinition definition;

    @BeforeEach
    void setUp() throws Exception {
        WeaponDisplayCache.instance().clear();
        WeaponAnimationCache.instance().clear();
        write("assets/" + NS + "/display/test/weapon.json", """
                { "animations": "testpack:test/anim", "model": "testpack:test/model", "texture": "testpack:test/texture" }
                """);
        write("assets/" + NS + "/animations/test/anim.animation.json", animations());
        pack = new ContentPack(NS, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NS, null, null), root, List.of(NS));
        definition = definition();
    }

    @Test
    void anInspectionEndingWhileAirborneSprintingPlaysTheWholeRunEndThenResumesTheSprintJump() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        assertEquals(INSPECT, root(controller), 1.0E-3, "the inspection owns the pose");

        controller.finishInspect(pack, definition);
        List<Double> roots = new ArrayList<>();
        double previousComplete = -1.0;
        int recovering = 0;
        for (int tick = 0; tick < 30 && recovering < 40; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
            for (int frame = 0; frame < FRAMES; frame++) {
                roots.add(root(controller, frame / (float) FRAMES));
            }
            if (controller.locomotionTimeline().state() == LocomotionState.COMPLETE_RUNNING) {
                recovering++;
                double completeTime = controller.locomotionTimeline().completeTime();
                assertTrue(completeTime > previousComplete,
                        "the authored run_end keeps advancing and is never restarted (tick " + tick + ": "
                                + previousComplete + " -> " + completeTime + ")");
                previousComplete = completeTime;
            } else if (recovering > 0) {
                break;
            }
        }

        // Let the hand-over back onto the sprint-jump pose finish before the settled value is read.
        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
            for (int frame = 0; frame < FRAMES; frame++) {
                roots.add(root(controller, frame / (float) FRAMES));
            }
        }
        assertEquals(RECOVERY_TICKS, recovering,
                "the whole authored run_end played - not a truncated or skipped recovery");
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, controller.locomotionTimeline().state(),
                "and the sprint-jump pose is what resumes afterwards, with no idle or walking state in between");
        assertNoFrameStepBiggerThan(roots, MAX_FRAME_STEP, "no frame of the hand-over jumps (" + roots + ")");
        assertEquals(SPRINT_JUMP, last(roots), 1.0E-3, "the pose settles back on the sprint-jump pose");
        // The recovery is a real part of the hand-over: the pose visits it instead of going straight back to the sprint.
        assertTrue(roots.stream().anyMatch(value -> Math.abs(value - RUN_END) < 0.6
                        || Math.abs(value - (RUN_END + 5.0) / 2.0) < 0.6),
                "the run_end recovery is on screen during the hand-over (" + roots + ")");
    }

    @Test
    void aReloadEndingWhileAirborneSprintingDoesTheSame() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        assertEquals(RELOAD, root(controller), 1.0E-3, "the reload owns the pose");

        controller.finishReload(pack, definition);
        List<Double> roots = new ArrayList<>();
        int recovering = 0;
        for (int tick = 0; tick < 30 && recovering < 40; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
            for (int frame = 0; frame < FRAMES; frame++) {
                roots.add(root(controller, frame / (float) FRAMES));
            }
            if (controller.locomotionTimeline().state() == LocomotionState.COMPLETE_RUNNING) {
                recovering++;
            } else if (recovering > 0) {
                break;
            }
        }

        for (int tick = 0; tick < 6; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
            for (int frame = 0; frame < FRAMES; frame++) {
                roots.add(root(controller, frame / (float) FRAMES));
            }
        }
        assertEquals(RECOVERY_TICKS, recovering, "the whole authored run_end played after the reload as well");
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, controller.locomotionTimeline().state(),
                "and the sprint-jump pose resumes");
        assertNoFrameStepBiggerThan(roots, MAX_FRAME_STEP, "no frame of the reload hand-over jumps (" + roots + ")");
        assertEquals(SPRINT_JUMP, last(roots), 1.0E-3, "the pose settles back on the sprint-jump pose");
    }

    @Test
    void anInspectionEndingWhileAirborneWithoutTheSprintKeepsThePlainAirborneExit() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        controller.finishInspect(pack, definition);
        // The sprint is released in the same gesture: the existing airborne exit applies - the recovery plays, then the
        // plain off-ground hold - and the sprint-jump pose is not forced back on.
        for (int tick = 0; tick < 30; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpState());
            LocomotionState state = controller.locomotionTimeline().state();
            assertTrue(state.isOffGround() || state == LocomotionState.COMPLETE_RUNNING,
                    "a released sprint never lands in a ground state while the player is airborne (" + state + ")");
        }
        assertEquals(LocomotionState.OFF_GROUND, controller.locomotionTimeline().state(),
                "and it settles on the plain airborne hold");
    }

    // ---------------------------------------------------------------- exactly one recovery

    @Test
    void anAirborneInspectionExitPlaysItsRecoveryExactlyOnce() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        controller.finishInspect(pack, definition);

        Playback playback = record(controller, tick -> jumpSprintState(), 40);
        assertEquals(1, playback.starts(), "the inspection exit requests run_end exactly once (" + playback + ")");
        assertEquals(1, playback.completions(), "and it completes exactly once (" + playback + ")");
        assertEquals(RECOVERY_TICKS, playback.recoveryTicks(),
                "the whole authored run_end played, at its own timing (" + playback + ")");
        assertEquals(1, playback.entriesTo(LocomotionState.OFF_GROUND_SPRINTING),
                "and the sprint-jump pose resumes exactly once (" + playback + ")");
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, controller.locomotionTimeline().state(),
                "which is where it stays while the sprint is held");
    }

    @Test
    void anAirborneReloadExitPlaysItsRecoveryExactlyOnce() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        controller.finishReload(pack, definition);

        Playback playback = record(controller, tick -> jumpSprintState(), 40);
        assertEquals(1, playback.starts(), "the reload exit requests run_end exactly once (" + playback + ")");
        assertEquals(1, playback.completions(), "and it completes exactly once (" + playback + ")");
        assertEquals(RECOVERY_TICKS, playback.recoveryTicks(),
                "the whole authored run_end played, at its own timing (" + playback + ")");
        assertEquals(1, playback.entriesTo(LocomotionState.OFF_GROUND_SPRINTING),
                "and the sprint-jump pose resumes exactly once (" + playback + ")");
    }

    @Test
    void aSprintReleasedRightAfterTheActionRecoveryDoesNotReplayIt() {
        // The regression: while the action's recovery plays the player lets go of the sprint. The recovery has already
        // answered that release, so the machine must settle onto the airborne hold instead of playing run_end again - the
        // state round trip COMPLETE_RUNNING -> OFF_GROUND_SPRINTING -> COMPLETE_RUNNING was the duplicate.
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        controller.finishInspect(pack, definition);

        // Sprint held through the recovery, released a couple of ticks after the sprint-jump pose is back on screen.
        Playback playback = record(controller, tick -> tick < RECOVERY_TICKS + 2 ? jumpSprintState() : jumpState(), 40);
        assertEquals(1, playback.starts(),
                "run_end is never requested a second time for the same airborne interlude (" + playback + ")");
        assertEquals(1, playback.completions(), "and it completes exactly once (" + playback + ")");
        assertEquals(RECOVERY_TICKS, playback.recoveryTicks(), "the recovery still plays in full (" + playback + ")");
        assertEquals(LocomotionState.OFF_GROUND, controller.locomotionTimeline().state(),
                "and the released sprint settles on the plain airborne hold, not on a second recovery");
    }

    @Test
    void aSprintReleasedRightAfterTheReloadRecoveryDoesNotReplayIt() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        controller.finishReload(pack, definition);

        Playback playback = record(controller, tick -> tick < RECOVERY_TICKS + 2 ? jumpSprintState() : jumpState(), 40);
        assertEquals(1, playback.starts(), "the same for the reload's exit (" + playback + ")");
        assertEquals(1, playback.completions(), "one completion (" + playback + ")");
        assertEquals(RECOVERY_TICKS, playback.recoveryTicks(), "the full recovery (" + playback + ")");
    }

    @Test
    void theManualAirborneSprintReleaseStillPlaysItsOwnSingleRecovery() {
        // The locked gesture: no action at all, just "stop sprinting" in mid-air. It still plays run_end once and settles
        // onto the plain airborne hold, exactly as before.
        WeaponViewController controller = activated();
        jumpSprint(controller);
        Playback playback = record(controller, tick -> jumpState(), 40);
        assertEquals(1, playback.starts(), "the manual release requests run_end exactly once (" + playback + ")");
        assertEquals(1, playback.completions(), "and completes it once (" + playback + ")");
        assertEquals(RECOVERY_TICKS, playback.recoveryTicks(), "for its whole authored duration (" + playback + ")");
        assertEquals(LocomotionState.OFF_GROUND, controller.locomotionTimeline().state(),
                "and settles on the plain airborne hold");
    }

    @Test
    void aSecondSprintInTheSameJumpGetsItsOwnRecoveryAgain() {
        // Re-entering the sprint in mid-air (which goes through run_start) opens a new interlude, so its release must play a
        // recovery of its own - the episode marker is not a permanent muzzle.
        WeaponViewController controller = activated();
        jumpSprint(controller);
        record(controller, tick -> jumpState(), 40);
        assertEquals(LocomotionState.OFF_GROUND, controller.locomotionTimeline().state(),
                "the first release settled on the airborne hold");

        record(controller, tick -> jumpSprintState(), 12);
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, controller.locomotionTimeline().state(),
                "the sprint was re-entered in mid-air");
        Playback second = record(controller, tick -> jumpState(), 40);
        assertEquals(1, second.starts(), "and its release plays its own recovery (" + second + ")");
        assertEquals(RECOVERY_TICKS, second.recoveryTicks(), "in full (" + second + ")");
    }

    @Test
    void aGroundedInspectionExitStillRePrimesThroughRunningStart() {
        // Grounded behaviour is untouched: no recovery at all, the sprint re-primes through run_start and then runs.
        WeaponViewController controller = activated();
        for (int tick = 0; tick < 20; tick++) {
            controller.tick(pack, definition, 10, TICK, groundedSprintState());
        }
        assertEquals(LocomotionState.RUNNING, controller.locomotionTimeline().state(),
                "the player is running on the ground");
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, groundedSprintState());
        }
        controller.finishInspect(pack, definition);

        Playback playback = record(controller, tick -> groundedSprintState(), 40);
        assertEquals(0, playback.starts(), "a grounded inspection exit never plays a recovery (" + playback + ")");
        assertEquals(1, playback.entriesTo(LocomotionState.PREPARE_RUNNING),
                "it re-primes the sprint through run_start exactly once (" + playback + ")");
        assertEquals(LocomotionState.RUNNING, controller.locomotionTimeline().state(),
                "and ends in the run loop, exactly as before");
    }

    // ---------------------------------------------------------------- no movement after the recovery

    @Test
    void theInspectionHandoverStartsOnTheSprintPoseInsteadOfMovingAfterTheRecovery() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        controller.finishInspect(pack, definition);

        List<Frame> frames = frames(controller, tick -> jumpSprintState(), 26);
        int handover = firstFrameIn(frames, LocomotionState.OFF_GROUND_SPRINTING);
        assertTrue(handover > 0, "the sprint-jump state is reached (" + frames.size() + " frames)");

        // The recovery's own tail already blended into the sprint pose, so the frame the state changes on is exactly that
        // pose: nothing moves afterwards.
        assertEquals(SPRINT_JUMP, frames.get(handover).root(), 1.0E-3,
                "the first resumed sprint-jump frame is already the sprint pose, not the recovery's final frame");
        for (Frame frame : frames.subList(handover, frames.size())) {
            assertEquals(SPRINT_JUMP, frame.root(), 1.0E-3,
                    "and no frame after the hand-over moves the weapon again (frame " + frame + ")");
        }
        // The hand-over is absorbed into the clip instead of following it: some frames *while* the recovery plays already sit
        // between the recovery's pose and the sprint pose.
        long blended = frames.stream()
                .filter(frame -> frame.state() == LocomotionState.COMPLETE_RUNNING)
                .filter(frame -> frame.root() > RUN_END + 0.05 && frame.root() < SPRINT_JUMP - 0.05)
                .count();
        assertTrue(blended >= 3,
                "the sprint pose is blended into the recovery's tail, not appended after it (" + blended + " frames)");
    }

    @Test
    void theReloadHandoverStartsOnTheSprintPoseInsteadOfMovingAfterTheRecovery() {
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playReload(pack, definition, "anim.test.reload", 2.0, 0.15));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        controller.finishReload(pack, definition);

        List<Frame> frames = frames(controller, tick -> jumpSprintState(), 26);
        int handover = firstFrameIn(frames, LocomotionState.OFF_GROUND_SPRINTING);
        assertTrue(handover > 0, "the sprint-jump state is reached");
        assertEquals(SPRINT_JUMP, frames.get(handover).root(), 1.0E-3,
                "the reload's hand-over also starts on the sprint pose");
        for (Frame frame : frames.subList(handover, frames.size())) {
            assertEquals(SPRINT_JUMP, frame.root(), 1.0E-3,
                    "and nothing moves after it (frame " + frame + ")");
        }
    }

    @Test
    void theManualSprintReleaseStillFollowsTheRecoveryClipIntoTheAirborneHold() {
        // The released-sprint hand-over is untouched: the recovery plays to its raw end and only then blends into the plain
        // airborne hold, so the frame the state changes on is still the recovery's own pose.
        WeaponViewController controller = activated();
        jumpSprint(controller);
        List<Frame> frames = frames(controller, tick -> jumpState(), 26);
        int handover = firstFrameIn(frames, LocomotionState.OFF_GROUND);
        assertTrue(handover > 0, "the plain airborne hold is reached");
        assertEquals(RUN_END, frames.get(handover).root(), 1.0E-3,
                "a released sprint still hands over from the recovery's last authored frame");
        assertEquals(JUMP, lastRoot(frames), 1.0E-3, "and it settles on the plain airborne hold");
    }

    @Test
    void theRecoveryKeepsPlayingWhileItsTailBlends() {
        // The pre-roll must not truncate the clip: the recovery is entered once, plays its whole authored length, and its
        // clock only advances while the tail is blending into the sprint pose.
        WeaponViewController controller = activated();
        jumpSprint(controller);
        assertTrue(controller.playInspect(pack, definition, "anim.test.inspect", 4.0));
        for (int tick = 0; tick < 4; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        controller.finishInspect(pack, definition);

        Playback playback = record(controller, tick -> jumpSprintState(), 26);
        assertEquals(1, playback.starts(), "one recovery (" + playback + ")");
        assertEquals(1, playback.completions(), "played once (" + playback + ")");
        assertEquals(RECOVERY_TICKS, playback.recoveryTicks(),
                "for its whole authored duration, with the tail blend inside it (" + playback + ")");
    }

    /** One rendered frame: the locomotion state, the composed root and the composed hand. */
    private record Frame(LocomotionState state, double root, double hand) {
    }

    private List<Frame> frames(WeaponViewController controller, java.util.function.IntFunction<MovementState> movement,
                               int ticks) {
        List<Frame> frames = new ArrayList<>();
        for (int tick = 0; tick < ticks; tick++) {
            controller.tick(pack, definition, 10, TICK, movement.apply(tick));
            for (int frame = 0; frame < 4; frame++) {
                float partial = frame / 4.0F;
                frames.add(new Frame(controller.locomotionTimeline().state(), root(controller, partial),
                        hand(controller, partial)));
            }
        }
        return frames;
    }

    private static int firstFrameIn(List<Frame> frames, LocomotionState state) {
        for (int index = 0; index < frames.size(); index++) {
            if (frames.get(index).state() == state) {
                return index;
            }
        }
        return -1;
    }

    private static double lastRoot(List<Frame> frames) {
        return frames.get(frames.size() - 1).root();
    }

    private record Playback(int starts, int completions, int recoveryTicks, List<String> transitions) {
        /** @return how many times the machine moved *into* the given state. */
        int entriesTo(LocomotionState target) {
            return (int) transitions.stream().filter(entry -> entry.endsWith("->" + target)).count();
        }

        @Override
        public String toString() {
            return "starts=" + starts + " completions=" + completions + " recoveryTicks=" + recoveryTicks
                    + " transitions=" + transitions;
        }
    }

    /**
     * Runs the controller and counts what the recovery actually did: every transition into {@code COMPLETE_RUNNING} is a
     * playback start, every transition out of it a completion, and the clock must only ever move forwards.
     */
    private Playback record(WeaponViewController controller, java.util.function.IntFunction<MovementState> movement,
                            int ticks) {
        int starts = 0;
        int completions = 0;
        int recoveryTicks = 0;
        double previousComplete = -1.0;
        List<String> transitions = new ArrayList<>();
        LocomotionState previous = controller.locomotionTimeline().state();
        for (int tick = 0; tick < ticks; tick++) {
            controller.tick(pack, definition, 10, TICK, movement.apply(tick));
            LocomotionState state = controller.locomotionTimeline().state();
            if (state != previous) {
                transitions.add(previous + "->" + state);
                if (state == LocomotionState.COMPLETE_RUNNING) {
                    starts++;
                    // A fresh start always opens at the clip's first frame plus this tick's step - the same value every time,
                    // so a request that resumed (or restarted halfway through) the clip would be visible right here.
                    assertEquals(TICK * MovementLayer.RUN_END_PLAYBACK_RATE,
                            controller.locomotionTimeline().completeTime(), 1.0E-9,
                            "every run_end start begins at its first frame, never mid-clip");
                    previousComplete = -1.0;
                } else if (previous == LocomotionState.COMPLETE_RUNNING) {
                    completions++;
                }
                previous = state;
            }
            if (state == LocomotionState.COMPLETE_RUNNING) {
                recoveryTicks++;
                double completeTime = controller.locomotionTimeline().completeTime();
                assertTrue(completeTime > previousComplete,
                        "the recovery clock only ever advances - it is never restarted (tick " + tick + ": "
                                + previousComplete + " -> " + completeTime + ")");
                previousComplete = completeTime;
            }
        }
        return new Playback(starts, completions, recoveryTicks, transitions);
    }

    // ---------------------------------------------------------------- helpers

    private WeaponViewController activated() {
        WeaponViewController controller = new WeaponViewController();
        controller.activate(OWNER, pack, definition, 10);
        return controller;
    }

    private void jumpSprint(WeaponViewController controller) {
        for (int tick = 0; tick < 24; tick++) {
            controller.tick(pack, definition, 10, TICK, jumpSprintState());
        }
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, controller.locomotionTimeline().state(),
                "the player is sprint-jumping");
    }

    private double root(WeaponViewController controller) {
        return root(controller, 0.0F);
    }

    private double root(WeaponViewController controller, float partialTick) {
        WeaponPose pose = controller.poseFor(pack, definition, 10, partialTick);
        assertNotNull(pose, "the controller must compose a pose");
        assertNotNull(pose.bone("base"), "the composed pose must own the root");
        return pose.bone("base").position().y();
    }

    private double hand(WeaponViewController controller, float partialTick) {
        WeaponPose pose = controller.poseFor(pack, definition, 10, partialTick);
        assertNotNull(pose, "the controller must compose a pose");
        assertNotNull(pose.bone("right_hand"), "the hand must be part of the composed pose");
        return pose.bone("right_hand").position().y();
    }

    private static void assertNoFrameStepBiggerThan(List<Double> values, double limit, String message) {
        for (int index = 1; index < values.size(); index++) {
            double step = Math.abs(values.get(index) - values.get(index - 1));
            assertTrue(step <= limit, message + " (frame " + index + ": " + values.get(index - 1) + " -> "
                    + values.get(index) + " is " + step + ", limit " + limit + ")");
        }
    }

    private static double last(List<Double> values) {
        return values.get(values.size() - 1);
    }

    private static MovementState jumpSprintState() {
        return MovementState.of(1.0, 0.0, true, true,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0), 0.42);
    }

    private static MovementState jumpState() {
        return MovementState.of(0.0, 0.0, false, true,
                new LocomotionIntent(true, false, false, false, false, false, false, true, 1.0), 0.42);
    }

    /** A sprint that is running on the ground, which is the grounded path this fix must not disturb. */
    private static MovementState groundedSprintState() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0));
    }
    private void write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
    private static String animations() {
        return """
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "anim.test.idle": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 0, 0] }, "right_hand": { "position": [0, 0, 0] } } },
                    "anim.test.inspect": { "loop": true, "animation_length": 4.0,
                      "bones": { "base": { "position": [0, 4, 0] }, "right_hand": { "position": [0, 20, 0] } } },
                    "anim.test.reload": { "loop": true, "animation_length": 2.0,
                      "bones": { "base": { "position": [0, 1, 0] }, "right_hand": { "position": [0, 50, 0] } } },
                    "anim.model.walk_forward": { "loop": true, "animation_length": 0.7917,
                      "bones": { "base": { "position": [0, 5, 0] } } },
                    "anim.model.run_start": { "loop": true, "animation_length": 0.5,
                      "bones": { "base": { "position": [0, 2, 0] } } },
                    "anim.model.run": { "loop": true, "animation_length": 0.62,
                      "bones": { "base": { "position": [0, 3, 0] } } },
                    "anim.model.run_end": { "loop": false, "animation_length": 0.56,
                      "bones": { "base": { "position": [0, 6, 0] } } },
                    "anim.model.jump_loop": { "loop": true, "animation_length": 0.4167,
                      "bones": { "base": { "position": [0, 8, 0] } } },
                    "anim.model.sprint_jump_loop": { "loop": true, "animation_length": 1.5,
                      "bones": { "base": { "position": [0, 7, 0] } } }
                  }
                }
                """;
    }

    private static WeaponDefinition definition() {
        return new WeaponDefinition(
                new ResourceId(NS, "test/weapon"), new ResourceId(NS, "test_weapon"), "testpack:test_weapon",
                "test_weapon", WeaponType.GUN,
                new ResourceId(NS, "test/weapon"), List.of(), 1.0, null, List.of(), 1, false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS, 600, null, null, null, null,
                new WeaponDefinition.Aiming(true, false, false, 1.5, "linear", "smooth", 1.0, 1.0, null, null),
                List.of(), List.of(), null, Map.of(), Map.of(), null, null,
                List.of(new WeaponDefinition.AnimationSelection("anim.test.idle", 2.0, null)),
                List.of(), List.of(),
                List.of(new WeaponDefinition.AnimationSelection("anim.test.inspect", 4.0, null)),
                List.of(), List.of(), null, null, null);
    }
}
