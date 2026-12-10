package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * The airborne sprint start and stop, and the jump-from-walking landing hand-back.
 *
 * <h2>What these pin</h2>
 * <p>Starting or stopping a sprint in the air moves the locomotion machine through its transitional ground-classified
 * states ({@code PREPARE_RUNNING}, {@code COMPLETE_RUNNING}) while the feet are still off the ground. Two bugs came from
 * treating those state transitions as a touch-down:</p>
 * <ul>
 *   <li>the movement layer started the landing reaction on the state edge, so pressing Shift in the air played the landing
 *   clip ("Landing then Off-Ground Sprint"); and</li>
 *   <li>releasing Shift in the air went straight to the plain airborne pose instead of playing the running-end recovery.</li>
 * </ul>
 * <p>The landing reaction is now decided by the true airborne fact, and releasing the sprint in the air plays {@code
 * run_end}. Every clip here holds a distinct constant root value, so the assertions can tell which clip is drawing without
 * depending on timing.</p>
 */
class MovementLayerAirborneSprintTransitionTest {

    private static final double TICK = 0.05;

    @Test
    void startingASprintInTheAirNeverPlaysALanding() {
        MovementLayer layer = newLayer();
        feed(layer, grounded(false), 20);
        assertEquals(LocomotionState.WALKING, layer.state(), "the player walks before jumping");

        // Jump, and stay in the air long enough that a landing reaction would be eligible (airTime > LANDING_MIN_AIR_SECONDS).
        feed(layer, airborne(false, 0.42), 8);
        assertEquals(LocomotionState.OFF_GROUND, layer.state(), "the jump is airborne and not sprinting");
        assertNull(layer.activeLandingClip(), "no landing is playing in the air");

        // Press Shift while still airborne: Off-Ground Idle -> Running Start -> Off-Ground Sprint, never a landing.
        for (int tick = 0; tick < 20; tick++) {
            layer.update(airborne(true, 0.0), TICK);
            assertNull(layer.activeLandingClip(),
                    "pressing Shift in the air must not play the landing clip (tick " + tick + ", state "
                            + layer.state() + ")");
        }
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, layer.state(),
                "an airborne sprint reaches the sprinting airborne state through the running start");
    }

    @Test
    void releasingASprintInTheAirPlaysTheRunningEndThenTheOffGroundIdle() {
        MovementLayer layer = newLayer();
        feed(layer, grounded(false), 20);
        feed(layer, airborne(false, 0.42), 8);
        feed(layer, airborne(true, 0.0), 20);
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, layer.state(), "the airborne sprint is running");

        // Release Shift while still airborne: the running-end recovery plays, and no landing clip is drawn.
        layer.update(airborne(false, 0.0), TICK);
        assertEquals(LocomotionState.COMPLETE_RUNNING, layer.state(),
                "releasing the sprint in the air plays the running-end recovery");
        assertNull(layer.activeLandingClip(), "no landing is played by the airborne recovery");

        // Hold airborne until the recovery finishes: it settles onto the off-ground idle, still never a landing.
        for (int tick = 0; tick < 16; tick++) {
            layer.update(airborne(false, 0.0), TICK);
            assertNull(layer.activeLandingClip(),
                    "the airborne running-end never plays a landing (tick " + tick + ", state " + layer.state() + ")");
        }
        assertEquals(LocomotionState.OFF_GROUND, layer.state(),
                "the airborne recovery ends on the off-ground idle");
    }

    @Test
    void aGenuineTouchDownStillPlaysTheLanding() {
        MovementLayer layer = newLayer();
        feed(layer, grounded(false), 20);
        feed(layer, airborne(false, 0.42), 8);
        assertEquals(LocomotionState.OFF_GROUND, layer.state());

        // Actually land: the true airborne fact is now grounded, so the touch-down edge fires the reaction.
        layer.update(grounded(false), TICK);
        assertFalse(layer.state().isOffGround(), "the feet are back on the ground");
        assertNotNull(layer.activeLandingClip(), "a real touch-down plays the landing reaction");
    }

    @Test
    void aJumpFromWalkingLandsBackIntoTheWalkEvenWithAZeroAnalogLandingTick() {
        MovementLayer layer = newLayer();
        feed(layer, grounded(false), 20);
        assertEquals(LocomotionState.WALKING, layer.state(), "the player walks before jumping");

        feed(layer, airborne(false, 0.42), 8);
        assertEquals(LocomotionState.OFF_GROUND, layer.state(), "the player is airborne");

        // The landing tick reports a zero analog vector but the movement intent is still live (the grace window of a key
        // that was just released, a dropped sample). The player must land back into the walk they left, not into idle.
        MovementState zeroInputLanding = MovementState.of(0.0, 0.0, false, false,
                new LocomotionIntent(true, false, false, false, false, false, false, true, 1.0), 0.0);
        layer.update(zeroInputLanding, TICK);
        assertEquals(LocomotionState.WALKING, layer.state(),
                "a jump from walking hands the walk back on landing instead of forcing idle");
    }

    // ---------------------------------------------------------------- helpers

    private static void feed(MovementLayer layer, MovementState state, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(state, TICK);
        }
    }

    private static MovementState grounded(boolean sprint) {
        return MovementState.of(1.0, 0.0, sprint, false, intent(sprint), 0.0);
    }

    private static MovementState airborne(boolean sprint, double verticalVelocity) {
        return MovementState.of(1.0, 0.0, sprint, true, intent(sprint), verticalVelocity);
    }

    private static LocomotionIntent intent(boolean sprint) {
        return new LocomotionIntent(true, sprint, true, false, false, false, false, true, 1.0);
    }

    private static MovementLayer newLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, constant(MovementLayer.WALK_FORWARD, 0.8, 10.0F));
        clips.put(MovementLayer.RUN_START, constant(MovementLayer.RUN_START, 0.3, 20.0F));
        clips.put(MovementLayer.RUN, constant(MovementLayer.RUN, 0.6, 30.0F));
        clips.put(MovementLayer.RUN_END, constant(MovementLayer.RUN_END, 0.5, 40.0F));
        clips.put(MovementLayer.JUMP_START, constant(MovementLayer.JUMP_START, 0.3, 50.0F));
        clips.put(MovementLayer.JUMP_LOOP, constant(MovementLayer.JUMP_LOOP, 0.6, 60.0F));
        clips.put(MovementLayer.SPRINT_JUMP_START, constant(MovementLayer.SPRINT_JUMP_START, 0.3, 70.0F));
        clips.put(MovementLayer.SPRINT_JUMP_LOOP, constant(MovementLayer.SPRINT_JUMP_LOOP, 0.6, 80.0F));
        clips.put(MovementLayer.LAND, constant(MovementLayer.LAND, 0.5, 90.0F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "airborne_sprint"), "", clips));
        return layer;
    }

    private static BedrockAnimation constant(String suffix, double length, float y) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, y, 0.0F)), null)));
    }
}
