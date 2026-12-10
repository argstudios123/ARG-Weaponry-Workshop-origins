package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * The jumping animation must not erase the direction the player is still travelling in.
 *
 * <p>In the shipped data the walking and jumping clips both animate only the root bone ({@code base}, position and
 * rotation), so a plain jump would replace the whole root and make "strafe right" and "jump straight up" look identical in
 * the air. The airborne composition blends the directional walking/running carry's <em>rotation</em> and
 * <em>horizontal</em> translation onto the airborne root (the vertical take-off/apex/fall response is untouched). These
 * tests read the composed {@code base} channels directly.</p>
 *
 * <p>The clips make direction unambiguous: forward/back carry the root's {@code y}-rotation (+10 / -10), the strafes
 * carry its {@code x}-translation (-2 left / +2 right), the run carries both (+3 x, +20 y-rotation), and the jump loop
 * carries an airborne root height ({@code y}=50) with a neutral rotation and no lateral offset.</p>
 */
class MovementLayerAirborneDirectionalBlendTest {

    private static final double TICK = 0.05;

    @Test
    void strafingRightKeepsTheLateralCarryInTheAir() {
        MovementLayer layer = layer();
        walkDirection(layer, 0.0, 1.0);
        feed(layer, airborne(0.0, 1.0), 12);

        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        double x = baseX(layer);
        // Jump loop carries x=0, walk_right carries x=2, so a partial carry leaves a visible positive x.
        assertTrue(x > 0.2 && x < 2.0,
                "strafing right keeps a rightward root offset in the air (got x=" + x + ")");
    }

    @Test
    void strafingLeftKeepsTheLateralCarryInTheAir() {
        MovementLayer layer = layer();
        walkDirection(layer, 0.0, -1.0);
        feed(layer, airborne(0.0, -1.0), 12);

        double x = baseX(layer);
        assertTrue(x < -0.2 && x > -2.0,
                "strafing left keeps a leftward root offset in the air (got x=" + x + ")");
    }

    @Test
    void movingForwardKeepsTheLongitudinalCarryInTheAir() {
        MovementLayer layer = layer();
        walkDirection(layer, 1.0, 0.0);
        feed(layer, airborne(1.0, 0.0), 12);

        double rotY = baseRotationY(layer);
        // Jump loop has y-rotation 0, walk_forward has +10; a partial carry leaves a positive tilt.
        assertTrue(rotY > 1.0 && rotY < 10.0,
                "moving forward keeps a forward root tilt in the air (got rotY=" + rotY + ")");
    }

    @Test
    void movingBackwardKeepsTheLongitudinalCarryInTheAir() {
        MovementLayer layer = layer();
        walkDirection(layer, -1.0, 0.0);
        feed(layer, airborne(-1.0, 0.0), 12);

        double rotY = baseRotationY(layer);
        assertTrue(rotY < -1.0 && rotY > -10.0,
                "moving backward keeps a backward root tilt in the air (got rotY=" + rotY + ")");
    }

    @Test
    void aJumpFromAStandstillAppliesNoDirectionalCarry() {
        MovementLayer layer = layer();
        feed(layer, MovementState.STILL, 4);
        feed(layer, airborne(0.0, 0.0), 12);

        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        assertEquals(0.0, baseX(layer), 1.0E-4, "a standstill jump keeps the airborne root exactly (no directional carry)");
        assertEquals(0.0, baseRotationY(layer), 1.0E-4, "and its rotation is the airborne clip's own");
        assertEquals(50.0, baseY(layer), 2.0, "the airborne root height still comes from the jump clip");
    }

    @Test
    void sprintingJumpRetainsTheRunCarryInTheAir() {
        MovementLayer layer = layer();
        feed(layer, sprinting(), 8);
        feed(layer, sprintAirborne(), 12);

        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, layer.state(),
                "a sprint jump keeps the sprinting airborne branch (" + layer.state() + ")");
        double x = baseX(layer);
        double rotY = baseRotationY(layer);
        assertTrue(x > 0.3 && x < 3.0, "the sprint jump keeps part of the run's lateral carry (got x=" + x + ")");
        assertTrue(rotY > 2.0 && rotY < 20.0, "and part of its tilt (got rotY=" + rotY + ")");
    }

    @Test
    void fallingFromAMovingJumpKeepsTheDirection() {
        MovementLayer layer = layer();
        walkDirection(layer, 0.0, 1.0);
        feed(layer, airborne(0.0, 1.0), 6);
        feed(layer, MovementState.of(0.0, 1.0, false, true, LocomotionIntent.NONE, -0.6), 8);

        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        double x = baseX(layer);
        assertTrue(x > 0.2, "the direction survives into the fall (got x=" + x + ")");
    }

    @Test
    void rapidGroundedAirborneSwitchingStaysFiniteAndBounded() {
        MovementLayer layer = layer();
        walkDirection(layer, 1.0, 0.0);
        for (int i = 0; i < 20; i++) {
            feed(layer, airborne(1.0, 0.0), 1);
            feed(layer, grounded(1.0, 0.0), 1);
        }
        WeaponPose pose = layer.pose(0.0);
        assertNotNull(pose);
        assertTrue(pose.bone("base") != null, "a root pose is always produced");
        double x = baseX(layer);
        assertTrue(Double.isFinite(x) && Math.abs(x) < 5.0,
                "the lateral carry never blows up under rapid switching (got x=" + x + ")");
        assertTrue(Double.isFinite(baseY(layer)) && Double.isFinite(baseRotationY(layer)),
                "every composed root channel stays finite");
    }

    // ---------------------------------------------------------------- helpers

    private static void walkDirection(MovementLayer layer, double forward, double right) {
        feed(layer, grounded(forward, right), 6);
    }

    private static MovementState grounded(double forward, double right) {
        return MovementState.of(forward, right, false, false);
    }

    private static MovementState airborne(double forward, double right) {
        return MovementState.of(forward, right, false, true);
    }

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false);
    }

    private static MovementState sprintAirborne() {
        return MovementState.of(1.0, 0.0, true, true);
    }

    private static void feed(MovementLayer layer, MovementState state, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(state, TICK);
        }
    }

    private static double baseX(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        return pose == null || pose.bone("base") == null || pose.bone("base").position() == null
                ? Double.NaN : pose.bone("base").position().x();
    }

    private static double baseY(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        return pose == null || pose.bone("base") == null || pose.bone("base").position() == null
                ? Double.NaN : pose.bone("base").position().y();
    }

    private static double baseRotationY(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        return pose == null || pose.bone("base") == null || pose.bone("base").rotation() == null
                ? 0.0 : pose.bone("base").rotation().y();
    }

    private static MovementLayer layer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, clip("walk_forward", new Vec3(0, 0, 0), new Vec3(0, 10, 0)));
        clips.put(MovementLayer.WALK_BACKWARD, clip("walk_backward", new Vec3(0, 0, 0), new Vec3(0, -10, 0)));
        clips.put(MovementLayer.WALK_LEFT, clip("walk_left", new Vec3(-2, 0, 0), new Vec3(0, 0, 0)));
        clips.put(MovementLayer.WALK_RIGHT, clip("walk_right", new Vec3(2, 0, 0), new Vec3(0, 0, 0)));
        clips.put(MovementLayer.JUMP_LOOP, clip("jump_loop", new Vec3(0, 50, 0), new Vec3(5, 0, 0)));
        clips.put(MovementLayer.SPRINT_JUMP_LOOP, clip("sprint_jump_loop", new Vec3(0, 60, 0), new Vec3(7, 0, 0)));
        clips.put(MovementLayer.RUN_START, clip("run_start", new Vec3(0, 0, 0), null, 0.2));
        clips.put(MovementLayer.RUN, clip("run", new Vec3(3, 0, 0), new Vec3(0, 20, 0)));
        clips.put(MovementLayer.RUN_END, clip("run_end", new Vec3(0, 0, 0), null));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "movement"), "", clips));
        return layer;
    }

    private static BedrockAnimation clip(String suffix, Vec3 position, Vec3 rotation) {
        return clip(suffix, position, rotation, 1.0);
    }

    private static BedrockAnimation clip(String suffix, Vec3 position, Vec3 rotation, double length) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP, Map.of("base",
                new BoneAnimation("base",
                        rotation == null ? null : AnimationChannel.Constant.ofVector(rotation),
                        AnimationChannel.Constant.ofVector(position),
                        null)));
    }
}
