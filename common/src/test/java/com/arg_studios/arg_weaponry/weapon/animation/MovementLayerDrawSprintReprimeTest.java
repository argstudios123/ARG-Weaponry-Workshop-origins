package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Issue 2: a weapon switch (a draw) that overlaps a sprint - including a sprint-jump - must come back through
 * {@code run_start}, and only once.
 *
 * <h2>The defect these tests pin</h2>
 * <p>Rule 1b of {@link LocomotionStateMachine} releases the running sequence when a draw owns the pose, so the sprint
 * re-primes through {@code PREPARE_RUNNING} ({@code run_start}) once the draw ends. That release was gated on
 * {@code onGround}, which is right for the destination ({@code STANDING} is a ground pose) but wrong for the intent: a
 * draw that overlapped a <em>sprint-jump</em> left {@code OFF_GROUND_SPRINTING} alive, so the touch-down took rule 10
 * ({@code OFF_GROUND_SPRINTING -> RUNNING}) and the player popped straight into the continuous running animation. Which
 * of the two happened depended only on whether the switch, the jump and the landing happened to overlap - the reported
 * "sometimes the run_start is skipped".</p>
 *
 * <p>The clips name themselves through the root's {@code y}: the walk is {@code 5}, {@code run_start} ramps {@code 0 -> 3},
 * the run is {@code 3}, {@code run_end} is {@code 3} and the sprint-jump hold is {@code 7}.</p>
 */
class MovementLayerDrawSprintReprimeTest {

    private static final double TICK = 0.05;

    @Test
    void aDrawOnTheGroundEndsWithRunningStartBeforeTheRunLoop() {
        MovementLayer layer = runLayer();
        runToRunning(layer);

        // The draw starts: rule 1b releases the running sequence to the idle stand while the draw owns the pose.
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprinting(false), TICK, true, 0.0, false, false, null, true, true);
            assertEquals(LocomotionState.STANDING, layer.state(),
                    "the draw releases the sprint sequence on its first tick (tick " + tick + ")");
        }

        // The draw ends. The post-draw grace delays the entry by POST_ACTION_GRACE_SECONDS, and the sprint is then
        // re-primed through run_start instead of snapping into the run loop.
        assertEquals(LocomotionState.PREPARE_RUNNING, reprimeAfterDraw(layer, false, 6),
                "a sprint held through the draw re-enters through RUNNING_START");
        assertEquals("anim.model.run_start", layer.pose(0.0).animationName(), "and run_start is what is drawn");
    }

    @Test
    void aDrawDuringASprintJumpKeepsTheAirbornePoseAndReprimesOnLanding() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        jump(layer, 4);

        // The switch happens in mid-air. The sprint-jump pose is the correct airborne pose, so the draw must not
        // release the state machine to a ground state here.
        for (int tick = 0; tick < 4; tick++) {
            layer.update(sprinting(true), TICK, true, 0.0, false, false, null, true, true);
            assertEquals(LocomotionState.OFF_GROUND_SPRINTING, layer.state(),
                    "the player is still in the air, so no ground state may be entered (tick " + tick + ")");
        }
        // The draw ends while the player is still airborne: still no ground state.
        for (int tick = 0; tick < 4; tick++) {
            layer.update(sprinting(true), TICK, false, 1.0, false, false, null, false, false);
            assertEquals(LocomotionState.OFF_GROUND_SPRINTING, layer.state(),
                    "the draw's end must not force a grounded running animation (tick " + tick + ")");
        }

        // The touch-down is the transition that has to re-prime the sprint: run_start first, the loop afterwards.
        assertEquals(LocomotionState.PREPARE_RUNNING, land(layer),
                "the touch-down after an interrupted sprint enters through RUNNING_START, not the run loop");
        // The first frame of that transition is the pose that was on screen (the sprint-jump hold); run_start is what
        // the hand-over is heading for, and it owns the pose from the next tick on.
        layer.update(sprinting(false), TICK, false, 1.0, false, false, null, false, false);
        assertEquals(LocomotionState.PREPARE_RUNNING, layer.state(), "run_start keeps playing");
        assertEquals("anim.model.run_start", layer.pose(0.0).animationName(), "and run_start is what is drawn");

        assertEquals(LocomotionState.RUNNING, playUntilRunning(layer, 24),
                "run_start hands over to the run loop once it has finished");
        // The hand-over is itself a cross-fade, so the loop owns the pose from the following tick on.
        layer.update(sprinting(false), TICK, false, 1.0, false, false, null, false, false);
        assertEquals("anim.model.run", layer.pose(0.0).animationName(), "and the loop is drawn");
    }

    @Test
    void theRunningStartIsPlayedExactlyOnceForOneDrawSprintJump() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        jump(layer, 4);

        List<LocomotionState> states = new ArrayList<>();
        for (int tick = 0; tick < 4; tick++) {
            states.add(tickOnce(layer, sprinting(true), true, true));
        }
        for (int tick = 0; tick < 4; tick++) {
            states.add(tickOnce(layer, sprinting(true), false, false));
        }
        states.add(land(layer));
        for (int tick = 0; tick < 24; tick++) {
            states.add(tickOnce(layer, sprinting(false), false, false));
        }

        int entries = 0;
        for (int tick = 1; tick < states.size(); tick++) {
            if (states.get(tick) == LocomotionState.PREPARE_RUNNING
                    && states.get(tick - 1) != LocomotionState.PREPARE_RUNNING) {
                entries++;
            }
        }
        assertEquals(1, entries, "run_start is entered once for one interrupted sprint (" + states + ")");
    }

    @Test
    void aDrawDuringASprintJumpWithTheSprintReleasedLandsOnTheWalk() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        jump(layer, 4);
        for (int tick = 0; tick < 4; tick++) {
            layer.update(sprinting(true), TICK, true, 0.0, false, false, null, true, true);
        }
        for (int tick = 0; tick < 4; tick++) {
            layer.update(sprintReleased(true), TICK, false, 1.0, false, false, null, false, false);
        }

        LocomotionState landed = land(layer, sprintReleased(false));
        assertNotEquals(LocomotionState.PREPARE_RUNNING, landed, "a released sprint must not be re-primed");

        // The sprint was released in the air, so the authored run_end recovery may still wind the sprint down (rule 10a,
        // unchanged behaviour); what must not happen is a forced run: no RUNNING loop and no re-primed run_start.
        LocomotionState settled = LocomotionState.NONE;
        for (int tick = 0; tick < 24; tick++) {
            layer.update(sprintReleased(false), TICK, false, 1.0, false, false, null, false, false);
            assertNotEquals(LocomotionState.PREPARE_RUNNING, layer.state(),
                    "a released sprint is never re-primed (tick " + tick + ")");
            assertNotEquals(LocomotionState.RUNNING, layer.state(),
                    "and the run loop is never forced (tick " + tick + ")");
            settled = layer.state();
        }
        assertTrue(settled.isWalking() || settled == LocomotionState.STANDING,
                "the pose settles on the movement the player actually inputs (" + settled + ")");
    }

    // ---------------------------------------------------------------- helpers

    /** Ticks the post-draw frames and returns the state run_start is entered in. */
    private static LocomotionState reprimeAfterDraw(MovementLayer layer, boolean airborne, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(sprinting(airborne), TICK, false, 1.0, false, false, null, false, false);
            if (layer.state() == LocomotionState.PREPARE_RUNNING) {
                return layer.state();
            }
        }
        return layer.state();
    }

    private static LocomotionState tickOnce(MovementLayer layer, MovementState movement, boolean drawing,
                                            boolean holdsPose) {
        layer.update(movement, TICK, drawing, drawing ? 0.0 : 1.0, false, false, null, drawing, holdsPose);
        return layer.state();
    }

    private static void jump(MovementLayer layer, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(sprinting(true), TICK);
        }
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, layer.state(), "the player is sprint-jumping");
    }

    private static LocomotionState land(MovementLayer layer) {
        return land(layer, sprinting(false));
    }

    private static LocomotionState land(MovementLayer layer, MovementState movement) {
        layer.update(movement, TICK, false, 1.0, false, false, null, false, false);
        return layer.state();
    }

    private static LocomotionState playUntilRunning(MovementLayer layer, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(sprinting(false), TICK, false, 1.0, false, false, null, false, false);
            if (layer.state() == LocomotionState.RUNNING) {
                break;
            }
        }
        return layer.state();
    }

    private static void runToRunning(MovementLayer layer) {
        for (int tick = 0; tick < 40; tick++) {
            layer.update(sprinting(false), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player is sprinting before the switch");
    }

    private static MovementState sprinting(boolean airborne) {
        return MovementState.of(1.0, 0.0, true, airborne, intent(true, true));
    }

    /** Sprint released, still moving forward: the walk is the live input. */
    private static MovementState sprintReleased(boolean airborne) {
        return MovementState.of(1.0, 0.0, false, airborne, intent(false, true));
    }

    private static LocomotionIntent intent(boolean sprint, boolean forward) {
        return new LocomotionIntent(true, sprint, forward, false, false, false, false, true, 1.0);
    }

    private static MovementLayer runLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, constant(MovementLayer.WALK_FORWARD, 1.0, LoopMode.LOOP, 5.0F));
        clips.put(MovementLayer.RUN_START, ramp(MovementLayer.RUN_START, 0.5, 0.0F, 3.0F));
        clips.put(MovementLayer.RUN, constant(MovementLayer.RUN, 0.62, LoopMode.LOOP, 3.0F));
        clips.put(MovementLayer.RUN_END, constant(MovementLayer.RUN_END, 0.42, LoopMode.ONCE, 3.0F));
        clips.put(MovementLayer.OFF_GROUND, constant(MovementLayer.OFF_GROUND, 0.8, LoopMode.LOOP, 6.0F));
        clips.put(MovementLayer.OFF_GROUND_SPRINTING,
                constant(MovementLayer.OFF_GROUND_SPRINTING, 0.8, LoopMode.LOOP, 7.0F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "draw_sprint_reprime"), "", clips));
        return layer;
    }

    private static BedrockAnimation constant(String suffix, double length, LoopMode loop, float y) {
        return new BedrockAnimation("anim.model." + suffix, length, loop,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, y, 0.0F)), null)));
    }

    private static BedrockAnimation ramp(String suffix, double length, float from, float to) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.ONCE,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, from, 0.0F)),
                        Keyframe.plain(length, new Vec3(0.0F, to, 0.0F)))), null)));
    }
}
