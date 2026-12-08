package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Issue 2: the two exit rules of a pose-owning action, which must differ.
 *
 * <ul>
 *     <li><strong>Inspection</strong> - a sprint held through it re-primes through {@code RUNNING_START} and continues, and a
 *     sprint released during it hands the pose straight back to the walk. The run was never displayed under the action
 *     ({@code INSPECT_WITH_SPRINTING = false}), so the action's end must not linger on its final frame, pass through idle, or
 *     play the sprint's {@code run_end} recovery.</li>
 *     <li><strong>Reload</strong> - stricter. Every clip of the running sequence stays off the reload pose for its whole
 *     duration, however often the sprint key is pressed, and the end of the reload reflects the <em>live</em> input: a held
 *     sprint enters freshly through {@code RUNNING_START}, a released one goes to the walk, and a previously latched run is
 *     never resumed automatically.</li>
 * </ul>
 *
 * <p>Each clip holds a distinct root {@code y}, so the composed value names the animation that is being drawn: the walk is a
 * {@code 0..6} ramp, {@code run_start} is {@code 2}, the run is a {@code 2..8} ramp and {@code run_end} is {@code 3}.</p>
 */
class MovementLayerInspectReloadExitTest {

    private static final double TICK = 0.05;

    @Test
    void anInspectionEndingWhileSprintingReprimesTheRunThroughRunningStart() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        layer.setInspectGroundedWalk(true);
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprinting(), TICK, true, 1.0, false, false, null, false, true);
            assertEquals(LocomotionState.RUNNING, layer.state(), "the inspection holds the sprint branch");
        }
        assertNotNull(layer.pose(0.0), "the walk is drawn under the inspection");

        // The controller clears the walk override at the start of the next tick (it drives it from `inspectPlaying`), so that
        // tick is the one the state machine sees the hold edge on.
        layer.setInspectGroundedWalk(false);
        layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);

        // The release is Inspect -> Run Start -> Running: the running start raises the weapon into the sprint instead of the
        // walk cross-fading straight into the lowered run loop. It is entered once; the loop only follows it.
        assertEquals(LocomotionState.PREPARE_RUNNING, layer.state(),
                "the inspection end re-primes the sprint through RUNNING_START");
        layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
        assertEquals("anim.model.run_start", layer.pose(0.0).animationName(), "and run_start is what is drawn");
        for (int tick = 0; tick < 12; tick++) {
            layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "run_start hands over to the run loop exactly once");
        assertEquals("anim.model.run", layer.pose(0.0).animationName(), "and the loop is drawn");
    }

    @Test
    void anInspectionEndingAfterTheSprintWasReleasedReturnsToTheWalk() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        layer.setInspectGroundedWalk(true);
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprintReleased(), TICK, true, 1.0, false, false, null, false, true);
            assertEquals(LocomotionState.RUNNING, layer.state(), "the run is held while the action owns the pose");
        }

        layer.update(sprintReleased(), TICK, false, 1.0, false, false, null, false, false);
        assertTrue(layer.state().isWalking(),
                "a released sprint returns to the walking state the player is inputting (" + layer.state() + ")");
        assertEquals("anim.model.walk_forward", layer.pose(0.0).animationName(),
                "and no sprint clip - not even run_end - is drawn on the way out");
    }

    @Test
    void anInspectionEndingAfterThePlayerStoppedReturnsToIdle() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        layer.setInspectGroundedWalk(true);
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprintReleased(), TICK, true, 1.0, false, false, null, false, true);
        }

        layer.update(MovementState.STILL, TICK, false, 1.0, false, false, null, false, false);
        assertEquals(LocomotionState.STANDING, layer.state(),
                "a player who stopped during the action returns to the idle state, not to a sprint");
        assertFalse(layer.state().isRunningSequence(), "no running recovery is played for a player who stopped");
    }

    @Test
    void aReloadWhileRunningNeverDisplaysARunningClip() {
        MovementLayer layer = runLayer();
        runToRunning(layer);

        for (int tick = 0; tick < 20; tick++) {
            // RELOADING_WITH_SPRINTING = false, so the controller asks for weight 0 for every running state.
            layer.update(sprinting(), TICK, true, 0.0, false, false, null, false, true);
            assertEquals(LocomotionState.RUNNING, layer.state(),
                    "the run is held - not released and re-primed - for the whole reload (tick " + tick + ")");
            if (tick >= 3) {
                for (float frame : new float[]{0.0F, 0.25F, 0.5F, 0.75F, 1.0F}) {
                    assertEquals(0.0F, layer.weightAt(frame * TICK), 1.0E-6,
                            "no part of the running pose may be composed while the reload plays (tick " + tick
                                    + ", frame " + frame + ")");
                }
                assertEquals(null, layer.pose(0.0), "and the layer contributes no pose at all");
            }
        }
    }

    @Test
    void repeatedSprintPressesDuringAReloadNeverRestartTheRun() {
        MovementLayer layer = runLayer();
        runToRunning(layer);

        float previousWeight = 1.0F;
        for (int tick = 0; tick < 24; tick++) {
            MovementState fed = tick % 2 == 0 ? sprintReleased() : sprinting();
            layer.update(fed, TICK, true, 0.0, false, false, null, false, true);
            assertEquals(LocomotionState.RUNNING, layer.state(),
                    "tapping sprint during a reload must not start, restart or wind down the run (tick " + tick + ": "
                            + layer.state() + ")");
            float weight = layer.weight();
            assertTrue(weight <= previousWeight + 1.0E-6,
                    "the running pose only ever fades out under the reload, never back in (tick " + tick + ": "
                            + previousWeight + " -> " + weight + ")");
            if (tick >= 3) {
                assertEquals(0.0F, weight, 1.0E-6, "and no running animation is displayed (tick " + tick + ")");
            }
            previousWeight = weight;
        }
    }

    @Test
    void aReloadEndingWithTheSprintReleasedReturnsToTheWalkWithoutARunEnd() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        for (int tick = 0; tick < 10; tick++) {
            layer.update(sprintReleased(), TICK, true, 0.0, false, false, null, false, true);
        }

        layer.update(sprintReleased(), TICK, false, 1.0, false, false, null, false, false);
        assertTrue(layer.state().isWalking(), "the reload end hands the pose to the walk (" + layer.state() + ")");
        assertEquals("anim.model.walk_forward", layer.pose(0.0).animationName(),
                "the wind-down recovery was never on screen under the reload, so it must not appear after it");
    }

    @Test
    void aFreshSprintRequestAfterAReloadEntersThroughRunningStart() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        for (int tick = 0; tick < 10; tick++) {
            layer.update(sprintReleased(), TICK, true, 0.0, false, false, null, false, true);
        }
        layer.update(sprintReleased(), TICK, false, 1.0, false, false, null, false, false);
        assertTrue(layer.state().isWalking(), "the reload ended on the walk");

        // The player asks for a sprint again: a fresh entry through run_start, not a resumed run loop. The post-action
        // grace delays the entry by POST_ACTION_GRACE_SECONDS (the reference's "do not bob before the weapon is in the
        // hands"), so the request is fed until the machine is allowed to act on it.
        LocomotionState entered = null;
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
            if (layer.state() == LocomotionState.PREPARE_RUNNING) {
                entered = layer.state();
                break;
            }
            assertEquals(LocomotionState.WALKING, layer.state(),
                    "the only state between the walk and the running start is the walk itself (tick " + tick + ")");
        }
        assertEquals(LocomotionState.PREPARE_RUNNING, entered,
                "a new sprint request enters through RUNNING_START");
        for (int tick = 0; tick < 2; tick++) {
            layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
        }
        assertEquals("anim.model.run_start", layer.pose(0.0).animationName(), "and plays it");
    }

    @Test
    void aReloadEndingWithTheSprintStillHeldEntersThroughRunningStart() {
        MovementLayer layer = runLayer();
        runToRunning(layer);
        for (int tick = 0; tick < 10; tick++) {
            layer.update(sprinting(), TICK, true, 0.0, false, false, null, false, true);
        }

        layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
        assertEquals(LocomotionState.PREPARE_RUNNING, layer.state(),
                "a held sprint re-enters freshly through RUNNING_START instead of resuming the suppressed loop");
        assertEquals("anim.model.run_start", layer.pose(0.0).animationName(), "and run_start is what is drawn");
    }

    // ---------------------------------------------------------------- helpers

    private static void runToRunning(MovementLayer layer) {
        for (int tick = 0; tick < 40; tick++) {
            layer.update(sprinting(), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player is sprinting");
    }

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0));
    }

    /** Sprint released, still moving forward, so the walk is the live input. */
    private static MovementState sprintReleased() {
        return MovementState.of(1.0, 0.0, false, false,
                new LocomotionIntent(true, false, true, false, false, false, false, true, 1.0));
    }

    private static MovementLayer runLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, loop(MovementLayer.WALK_FORWARD, 1.0, 0.0F, 6.0F));
        clips.put(MovementLayer.RUN_START, constant(MovementLayer.RUN_START, 0.2, LoopMode.ONCE, 2.0F));
        clips.put(MovementLayer.RUN, loop(MovementLayer.RUN, 1.0, 2.0F, 8.0F));
        clips.put(MovementLayer.RUN_END, constant(MovementLayer.RUN_END, 0.56, LoopMode.ONCE, 3.0F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "inspect_reload_exit"), "", clips));
        return layer;
    }

    private static BedrockAnimation constant(String suffix, double length, LoopMode loop, float y) {
        return new BedrockAnimation("anim.model." + suffix, length, loop,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, y, 0.0F)), null)));
    }

    private static BedrockAnimation loop(String suffix, double length, float startY, float endY) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, startY, 0.0F)),
                        Keyframe.plain(length, new Vec3(0.0F, endY, 0.0F)))), null)));
    }
}

