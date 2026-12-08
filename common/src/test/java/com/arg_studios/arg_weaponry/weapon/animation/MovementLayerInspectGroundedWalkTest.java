package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Issue 1: an inspection on a running player renders the directional walk on the ground and never a grounded sprint/walk pose
 * in the air.
 */
class MovementLayerInspectGroundedWalkTest {

    private static final double TICK = 0.05;

    @Test
    void aGroundedInspectionOnASprintRendersTheDirectionalWalkNotTheRun() {
        MovementLayer layer = runLayer();
        for (int tick = 0; tick < 20; tick++) {
            layer.update(sprinting(), TICK);
        }
        assertEquals(LocomotionState.RUNNING, layer.state());
        assertEquals("anim.model.run", layer.pose(0.0).animationName(), "the sprint loop is showing");

        layer.setInspectGroundedWalk(true);
        double runTimeBefore = layer.runTime();
        double walkPhaseBefore = layer.walkPhase();
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprinting(), TICK, true, 1.0, false, false, null);
        }

        assertEquals(LocomotionState.RUNNING, layer.state(),
                "the state machine stays on RUNNING - a jump still goes straight to OFF_GROUND_SPRINTING and the sprint "
                        + "re-primes on exit");
        assertTrue(layer.isInspectGroundedWalkActive(), "the walk override is active while inspecting on the ground");
        assertEquals("anim.model.walk_forward", layer.pose(0.0).animationName(),
                "the directional walk is rendered instead of the run");
        assertEquals(1.0F, layer.weight(), 1.0E-3, "the walk is composed at full weight, not suppressed");
        assertTrue(layer.walkPhase() > walkPhaseBefore,
                "the walk advances on the running clock (the slightly increased walk rate)");
        assertEquals(runTimeBefore, layer.runTime(), 1.0E-9, "the run clock is frozen while the walk is shown");
    }

    @Test
    void anInspectionInTheAirNeverEntersAGroundedSprintOrWalkState() {
        MovementLayer layer = runLayer();
        for (int tick = 0; tick < 20; tick++) {
            layer.update(sprinting(), TICK);
        }
        layer.setInspectGroundedWalk(true);
        // The player jumps: a grounded run must go straight to the airborne sprint state, not a grounded one, and the walk
        // override must not apply in the air.
        layer.update(sprintingAirborne(), TICK, true, 1.0, false, false, null);
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, layer.state(),
                "inspect + sprint + airborne stays on the airborne sprint branch");
        assertFalse(layer.isInspectGroundedWalkActive(), "the walk override never applies while airborne");
        for (int tick = 0; tick < 6; tick++) {
            layer.update(sprintingAirborne(), TICK, true, 1.0, false, false, null);
            assertEquals(LocomotionState.OFF_GROUND_SPRINTING, layer.state(),
                    "the airborne sprint state survives the airborne inspection (tick " + tick + ")");
        }
    }

    // ---------------------------------------------------------------- helpers

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0));
    }

    private static MovementState sprintingAirborne() {
        return MovementState.of(0.0, 0.0, true, true,
                new LocomotionIntent(true, true, true, false, false, false, false, true, 1.0), 0.42);
    }

    private static MovementLayer runLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, ramp(MovementLayer.WALK_FORWARD, 60.0, 0.0F, 6.0F));
        clips.put(MovementLayer.RUN_START, new BedrockAnimation(MovementLayer.RUN_START, 0.2, LoopMode.ONCE,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, 2.0F, 0.0F)), null))));
        clips.put(MovementLayer.RUN, ramp(MovementLayer.RUN, 60.0, 2.0F, 6.02F));
        clips.put(MovementLayer.SPRINT_JUMP_START, new BedrockAnimation(MovementLayer.SPRINT_JUMP_START, 0.3,
                LoopMode.ONCE, Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, 3.0F, 0.0F)), null))));
        clips.put(MovementLayer.SPRINT_JUMP_LOOP, new BedrockAnimation(MovementLayer.SPRINT_JUMP_LOOP, 0.4,
                LoopMode.LOOP, Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, 3.0F, 0.0F)), null))));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "inspect_walk"), "", clips));
        return layer;
    }

    private static BedrockAnimation ramp(String suffix, double length, float startY, float endY) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(List.of(
                        Keyframe.plain(0.0, new Vec3(0.0F, startY, 0.0F)),
                        Keyframe.plain(length, new Vec3(0.0F, endY, 0.0F)))), null)));
    }
}
