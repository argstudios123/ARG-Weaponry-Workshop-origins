package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * The sprint-jump transform composition: one frozen carry, and a take-off that keeps the pose that was already on screen.
 *
 * <h2>The bug these tests pin down</h2>
 * <p>The sprint-jump pose settles its vertical translation onto the run pose the player left the ground with. That carry was
 * sampled from the run clock with the frame's sub-tick offset added even though the run clock is frozen in the air, so the
 * carry marched forward inside every tick and snapped back at the tick boundary. On the fast run clips this is a visible
 * sawtooth - the reported sprint-jump seizure. The carry is now a snapshot taken at take-off and sampled without any offset,
 * so it is constant for the whole airborne period.</p>
 *
 * <p>A second discontinuity appeared when a jump started while a landing reaction was still playing: the fade source was the
 * live ground pose without the landing overlay, so the first frame of the jump lost the pose that was on screen. The landing
 * overlay is now applied to the outgoing ground side of the fade as well.</p>
 *
 * <p>The clips here are deliberately extreme: the run clip's root travels four units in a tenth of a second, which makes any
 * per-tick phase march or lost overlay obvious in a small number of assertions.</p>
 */
class MovementLayerSprintJumpTest {

    private static final double TICK = 0.05;

    @Test
    void theFrozenRunCarryDoesNotMarchInsideATick() {
        MovementLayer layer = sprintingLayer();
        settleIntoRunning(layer);

        // Opt into the vertical response with a real upward sample, then hold the apex.
        layer.update(airborne(0.42), TICK);
        for (int tick = 0; tick < 6; tick++) {
            layer.update(airborne(0.0), TICK);
        }
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, layer.state());

        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (int tick = 0; tick < 4; tick++) {
            layer.update(airborne(0.0), TICK);
            for (int frame = 0; frame < 16; frame++) {
                double y = rootY(layer, frame * TICK / 16.0);
                min = Math.min(min, y);
                max = Math.max(max, y);
            }
        }

        assertTrue(max - min < 0.02,
                "the held run carry must be constant across a tick and across ticks; a phase march inside the tick shows up "
                        + "as a sawtooth (range " + (max - min) + ")");
    }

    @Test
    void aJumpThatStartsDuringALandingReactionDoesNotLoseThePoseOnScreen() {
        MovementLayer layer = sprintingLayer();
        settleIntoRunning(layer);

        // One complete sprint jump: rise, apex, fall.
        layer.update(airborne(0.42), TICK);
        for (int tick = 0; tick < 11; tick++) {
            layer.update(airborne(0.0), TICK);
        }

        // Touch down and stay there for two ticks, so the landing reaction is still active when the next jump starts.
        for (int tick = 0; tick < 2; tick++) {
            layer.update(grounded(), TICK);
        }
        String landing = layer.activeLandingClip();
        assertTrue(landing != null, "the landing reaction is still playing before the rapid jump");

        double before = rootY(layer, TICK);
        layer.update(airborne(0.42), TICK);
        double after = rootY(layer, 0.0);

        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, layer.state());
        assertTrue(Math.abs(after - before) < 0.15,
                "the first frame of the take-off must continue the landing pose that was on screen, not step to the run pose "
                        + "(" + before + " -> " + after + ")");
    }

    @Test
    void theTakeOffFadeStartsAtZeroAndKeepsTheOutgoingPose() {
        MovementLayer layer = sprintingLayer();
        settleIntoRunning(layer);

        double before = rootY(layer, TICK);
        layer.update(airborne(0.42), TICK);
        double firstFrame = rootY(layer, 0.0);
        double endOfTick = rootY(layer, TICK);

        assertTrue(Math.abs(firstFrame - before) < 0.15,
                "a fade starts at elapsed zero, so its first frame is the outgoing pose (" + before + " -> " + firstFrame
                        + ")");
        assertTrue(Math.abs(endOfTick - firstFrame) > 0.01,
                "and it advances across the tick instead of starting already half finished");
    }

    private static double rootY(MovementLayer layer, double offsetSeconds) {
        WeaponPose pose = layer.pose(offsetSeconds);
        return pose == null ? Double.NaN : pose.bone("base").position().y();
    }

    private static void settleIntoRunning(MovementLayer layer) {
        for (int tick = 0; tick < 20; tick++) {
            layer.update(grounded(), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the synthetic sprint reaches RUNNING");
    }

    private static MovementState grounded() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0), 0.0);
    }

    private static MovementState airborne(double verticalVelocity) {
        return MovementState.of(1.0, 0.0, true, true,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0), verticalVelocity);
    }

    /**
     * A synthetic sprint pack: the run clip is a fast 4-unit ramp, so any phase march is huge; the sprint jump holds a
     * distinct value; the landing reaction is another visible ramp.
     */
    private static MovementLayer sprintingLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, ramp("walk_forward", 0.8, 0.0F, 0.0F));
        clips.put(MovementLayer.RUN_START, ramp("run_start", 0.2, 0.0F, 0.0F));
        clips.put(MovementLayer.RUN, runRamp());
        clips.put(MovementLayer.RUN_END, ramp("run_end", 0.2, 0.0F, 0.0F));
        clips.put(MovementLayer.SPRINT_JUMP_START, ramp("sprint_jump_start", 0.4, 1.0F, 1.0F));
        clips.put(MovementLayer.SPRINT_JUMP_LOOP, ramp("sprint_jump_loop", 0.4, 1.0F, 1.0F));
        clips.put(MovementLayer.SPRINT_LAND, ramp("sprint_land", 0.4, 0.0F, 2.0F));
        clips.put(MovementLayer.LAND, ramp("land", 0.4, 0.0F, 2.0F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "sprint_jump"), "", clips));
        return layer;
    }

    private static BedrockAnimation runRamp() {
        return new BedrockAnimation("anim.model.run", 0.2, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, 0.0F, 0.0F)),
                        Keyframe.plain(0.1, new Vec3(0.0F, 4.0F, 0.0F)),
                        Keyframe.plain(0.2, new Vec3(0.0F, 0.0F, 0.0F)))), null)));
    }

    private static BedrockAnimation ramp(String suffix, double length, float startY, float endY) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, startY, 0.0F)),
                        Keyframe.plain(length, new Vec3(0.0F, endY, 0.0F)))), null)));
    }
}
