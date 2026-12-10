package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Running Start timing and the reload/inspection run re-prime (Issues 2 and 3).
 *
 * <h2>What these pin</h2>
 * <ul>
 *   <li><b>Run start plays at its authored rate.</b> It used to advance at the {@linkplain MovementLayer#speedScale speed
 *   multiplier}, which is highest exactly on an airborne sprint - so {@code run_start} raced through its length and
 *   {@code prepareFinished} flipped before it had visibly played. It now advances at
 *   {@link MovementLayer#RUN_START_PLAYBACK_RATE}, independent of the sprint speed.</li>
 *   <li><b>A reload/inspection re-primes the run on exit.</b> While the action owns the pose the run stays suppressed but in
 *   the {@code RUNNING} state; the tick the action ends the machine re-primes through {@code PREPARE_RUNNING}
 *   ({@code run_start}) instead of snapping back into the run loop.</li>
 * </ul>
 */
class MovementLayerRunStartTimingTest {

    private static final double TICK = 0.05;

    @Test
    void theRunStartPlaysAtItsAuthoredRateWhateverTheSprintSpeedIs() {
        MovementLayer fast = runLayer();
        MovementLayer slow = runLayer();
        // Two players sprinting at very different speeds: the multiplier differs 3x, the run_start rate must not.
        for (int tick = 0; tick < 4; tick++) {
            fast.update(walking(), TICK);
            slow.update(walking(), TICK);
        }
        fast.update(sprintingAt(3.0), TICK);
        fast.update(sprintingAt(3.0), TICK);
        slow.update(sprintingAt(1.0), TICK);
        slow.update(sprintingAt(1.0), TICK);
        assertEquals(LocomotionState.PREPARE_RUNNING, fast.state());
        assertEquals(LocomotionState.PREPARE_RUNNING, slow.state());

        double fastReached = fast.prepareTime();
        double slowReached = slow.prepareTime();
        assertEquals(slowReached, fastReached, 1.0E-9,
                "run_start advances at its authored rate, so a 3x sprint speed does not make it play 3x fast ("
                        + fastReached + " vs " + slowReached + ")");

        for (int tick = 0; tick < 3; tick++) {
            fast.update(sprintingAt(3.0), TICK);
            slow.update(sprintingAt(1.0), TICK);
        }
        assertEquals(slow.prepareTime(), fast.prepareTime(), 1.0E-9,
                "and it keeps that authored rate for the whole take-off clip");
    }

    @Test
    void aReloadHoldsTheRunThenReprimesThroughRunningStartOnExit() {
        MovementLayer layer = runLayer();
        for (int tick = 0; tick < 20; tick++) {
            layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player is sprinting");

        // The reload owns the pose: suppressed (weight 0) but sprinting - the run must NOT collapse to idle.
        for (int tick = 0; tick < 8; tick++) {
            layer.update(sprinting(), TICK, true, 0.0, false, false, null, false, true);
            assertEquals(LocomotionState.RUNNING, layer.state(),
                    "a reload holds the run in its running state, never forcing it to idle (tick " + tick + ")");
        }

        // The reload ends (hold edge) with the sprint still held: re-prime through run_start, then the run loop.
        layer.update(sprinting(), TICK, false, 1.0, false, false, null, false, false);
        assertEquals(LocomotionState.PREPARE_RUNNING, layer.state(),
                "the tick the reload ends the run re-primes through running start");
    }

    // ---------------------------------------------------------------- helpers

    private static MovementState walking() {
        return MovementState.of(1.0, 0.0, false, false,
                new LocomotionIntent(true, false, true, false, false, false, false, true, 1.0));
    }

    private static MovementState sprinting() {
        return sprintingAt(1.0);
    }

    private static MovementState sprintingAt(double speedScale) {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, speedScale));
    }

    private static MovementLayer runLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, ramp(MovementLayer.WALK_FORWARD, 60.0, 0.0F, 600.0F));
        clips.put(MovementLayer.RUN_START, new BedrockAnimation(MovementLayer.RUN_START, 0.3, LoopMode.ONCE,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, 2.0F, 0.0F)), null))));
        clips.put(MovementLayer.RUN, ramp(MovementLayer.RUN, 60.0, 2.0F, 602.0F));
        clips.put(MovementLayer.RUN_END, ramp(MovementLayer.RUN_END, 0.42, 0.0F, 8.4F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "run_start_timing"), "", clips));
        return layer;
    }

    private static BedrockAnimation ramp(String suffix, double length, float startY, float endY) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, startY, 0.0F)),
                        Keyframe.plain(length, new Vec3(0.0F, endY, 0.0F)))), null)));
    }
}
