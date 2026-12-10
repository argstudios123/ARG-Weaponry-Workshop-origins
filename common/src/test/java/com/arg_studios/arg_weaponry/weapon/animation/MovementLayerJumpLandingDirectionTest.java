package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Directional jump blending, the idle-jump arm leak, and the draw-sprint {@code run_start} (Issues 1-3).
 *
 * <h2>What these pin</h2>
 * <ul>
 *   <li><b>Direction survives the landing.</b> The landing reaction used to return its own clip whole, dropping the walk's
 *   directional root (x for a strafe, y-rotation for forward/back) for the length of the reaction and snapping it back on
 *   release. It is now a vertical-only overlay: the direction is kept and only the dip is taken from the landing clip.</li>
 *   <li><b>The idle base pose is never added twice.</b> A jump from idle borrows the idle base pose as its carry; only its
 *   root channel may be used, or the idle's hands would be added a second time under the base clip that already draws them
 *   (the arm twitch).</li>
 *   <li><b>A draw re-primes the run.</b> A running sequence must not survive a draw unseen; releasing it lets the machine
 *   play {@code run_start} again once the draw is over, instead of popping straight into the run loop.</li>
 * </ul>
 */
class MovementLayerJumpLandingDirectionTest {

    private static final double TICK = 0.05;

    @Test
    void aStrafeJumpLandsWhileKeepingItsLateralDirection() {
        MovementLayer layer = layer();
        feed(layer, grounded(0.0, -1.0), 6);
        feed(layer, airborne(0.0, -1.0), 10);
        assertEquals(LocomotionState.OFF_GROUND, layer.state());

        for (int tick = 0; tick < 12; tick++) {
            layer.update(grounded(0.0, -1.0), TICK);
        }
        double x = baseX(layer);
        assertTrue(x < -1.5, "the leftward root offset survives the whole landing reaction (got x=" + x + ")");
    }

    @Test
    void aForwardJumpLandsWhileKeepingItsLongitudinalTilt() {
        MovementLayer layer = layer();
        feed(layer, grounded(1.0, 0.0), 6);
        feed(layer, airborne(1.0, 0.0), 10);

        for (int tick = 0; tick < 12; tick++) {
            layer.update(grounded(1.0, 0.0), TICK);
        }
        double rotY = baseRotationY(layer);
        assertTrue(rotY > 5.0, "the forward root tilt survives the whole landing reaction (got rotY=" + rotY + ")");
    }

    @Test
    void aJumpFromIdleNeverAddsTheIdleHandChannelsASecondTime() {
        MovementLayer layer = layer();
        WeaponPose base = baseWithHand();
        // Two jumps: the first landing sets the frozen carry to the idle base pose, so the *second* take-off is the one that
        // would fuse the idle's hand channel into the additive layer if only the root is not taken.
        feedIdleJumpAndLand(layer, base);
        feedIdleJumpAndLand(layer, base);

        for (int tick = 0; tick < 12; tick++) {
            layer.update(MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, tick < 5 ? 0.42 : 0.0),
                    TICK, true, 1.0, false, false, base);
            WeaponPose pose = layer.pose(0.0);
            if (pose != null) {
                assertNull(pose.bone("left_hand"),
                        "the idle hand channel is never carried into the movement layer (tick " + tick + ")");
            }
        }
    }

    @Test
    void aDrawWhileSprintingRePrimesTheRunThroughRunningStart() {
        MovementLayer layer = layer();
        WeaponPose base = baseWithHand();
        for (int tick = 0; tick < 25; tick++) {
            layer.update(sprinting(), TICK, false, 1.0, false, false, base, false);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player is sprinting");

        // Draw: the draw owns the pose (weight 0, suppressed) and the draw flag is set.
        for (int tick = 0; tick < 8; tick++) {
            layer.update(sprinting(), TICK, true, 0.0, false, false, base, true);
            assertTrue(!layer.state().isRunningSequence(),
                    "the running sequence is released while the draw owns the pose (tick " + tick + ")");
        }

        // Draw ends, the sprint is still held: the run must re-prime through PREPARE_RUNNING (run_start) before RUNNING.
        int prepareAt = -1;
        int runningAt = -1;
        for (int tick = 0; tick < 25 && runningAt < 0; tick++) {
            layer.update(sprinting(), TICK, false, 1.0, false, false, base, false);
            if (prepareAt < 0 && layer.state() == LocomotionState.PREPARE_RUNNING) {
                prepareAt = tick;
            }
            if (layer.state() == LocomotionState.RUNNING) {
                runningAt = tick;
            }
        }
        assertTrue(prepareAt >= 0, "run_start plays after the draw (PREPARE_RUNNING was entered)");
        assertTrue(runningAt >= 0, "the run reaches its loop after run_start");
        assertTrue(prepareAt < runningAt, "run_start precedes the run loop (" + prepareAt + " < " + runningAt + ")");
    }

    // ---------------------------------------------------------------- helpers

    private static void feedIdleJumpAndLand(MovementLayer layer, WeaponPose base) {
        for (int tick = 0; tick < 8; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, base);
        }
        for (int tick = 0; tick < 10; tick++) {
            layer.update(MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.42),
                    TICK, true, 1.0, false, false, base);
        }
        for (int tick = 0; tick < 24; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, base);
        }
    }

    private static void feed(MovementLayer layer, MovementState state, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            layer.update(state, TICK);
        }
    }

    private static MovementState grounded(double forward, double right) {
        return MovementState.of(forward, right, false, false);
    }

    private static MovementState airborne(double forward, double right) {
        return MovementState.of(forward, right, false, true);
    }

    private static MovementState sprinting() {
        return MovementState.of(1.0, 0.0, true, false, new LocomotionIntent(true, true, true, false, false, false,
                false, true, 1.0), 0.0);
    }

    private static double baseX(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        return pose == null || pose.bone("base") == null || pose.bone("base").position() == null
                ? Double.NaN : pose.bone("base").position().x();
    }

    private static double baseRotationY(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        return pose == null || pose.bone("base") == null || pose.bone("base").rotation() == null
                ? 0.0 : pose.bone("base").rotation().y();
    }

    private static WeaponPose baseWithHand() {
        Map<String, SampledBone> bones = new LinkedHashMap<>();
        bones.put("base", new SampledBone("base", Vec3.ZERO, Vec3.ZERO, null));
        bones.put("left_hand", new SampledBone("left_hand", new Vec3(10, 20, 30), new Vec3(1, 2, 3), null));
        return new WeaponPose("anim.model.idle", 0.0, bones, List.of());
    }

    private static MovementLayer layer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, clip("walk_forward", new Vec3(0, 0, 0), new Vec3(0, 10, 0)));
        clips.put(MovementLayer.WALK_BACKWARD, clip("walk_backward", new Vec3(0, 0, 0), new Vec3(0, -10, 0)));
        clips.put(MovementLayer.WALK_LEFT, clip("walk_left", new Vec3(-2, 0, 0), new Vec3(0, 0, 0)));
        clips.put(MovementLayer.WALK_RIGHT, clip("walk_right", new Vec3(2, 0, 0), new Vec3(0, 0, 0)));
        clips.put(MovementLayer.JUMP_START, clip("jump_start", new Vec3(0, 0, 0), new Vec3(0, 0, 0)));
        clips.put(MovementLayer.JUMP_LOOP, clip("jump_loop", new Vec3(0, 40, 0), new Vec3(4, 0, 0)));
        clips.put(MovementLayer.LAND, clip("land", new Vec3(0, 0, 0), new Vec3(0, 0, 0)));
        clips.put(MovementLayer.RUN_START, clip("run_start", new Vec3(0, 0, 0), null, 0.2));
        clips.put(MovementLayer.RUN, clip("run", new Vec3(3, 0, 0), new Vec3(0, 20, 0)));
        clips.put(MovementLayer.RUN_END, clip("run_end", new Vec3(0, 0, 0), null));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "dir_test"), "", clips));
        return layer;
    }

    private static BedrockAnimation clip(String suffix, Vec3 position, Vec3 rotation) {
        return clip(suffix, position, rotation, 1.0);
    }

    private static BedrockAnimation clip(String suffix, Vec3 position, Vec3 rotation, double length) {
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP, Map.of("base",
                new BoneAnimation("base",
                        rotation == null ? null : AnimationChannel.Constant.ofVector(rotation),
                        AnimationChannel.Constant.ofVector(position), null)));
    }
}
