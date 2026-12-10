package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * End-to-end regression for BUG C: the whole chain {@link LocomotionStabilizer} -> {@link MovementLayer} for a flying player
 * who is reloading/inspecting (which the client signals as {@code actionOwned}, i.e. {@code secondsSinceReset = 0}).
 *
 * <p>Root clip choices make the outcome unambiguous: the walking clips hold the root at {@code y = 5}, the flying pose at
 * {@code y = 50}, and the sprinting-flying pose at {@code y = 60}. If the movement layer composited a walking pose while
 * flying, the root would sit at {@code 5}.</p>
 */
class FlyingLocomotionRegressionTest {

    private static final double TICK = 0.05;

    /** The flying player's horizontal speed (creative flight moves fast), which makes {@code speedScale} high. */
    private static final double FLYING_SPEED = 0.42;

    @Test
    void flyingWhileActioningComposesTheAirbornePoseNotAWalk() {
        LocomotionStabilizer stabilizer = new LocomotionStabilizer();
        MovementLayer layer = layer();

        LocomotionSample hoverAction = new LocomotionSample(1.0, 0.0, true, false, false, false, false, false,
                false, 0.0, false, FLYING_SPEED, 0.13, 0.0, true);
        for (int tick = 0; tick < 25; tick++) {
            layer.update(stabilizer.update(hoverAction, TICK), TICK);
        }

        assertTrue(layer.state().isOffGround(),
                "a flying player reloading/inspecting must be in an airborne state, not a grounded walk (" + layer.state() + ")");
        assertFalse(layer.state().isWalking(), "and specifically not a walking state");
        assertEquals(50.0, baseY(layer), 3.0,
                "the composed root is the flying pose, not the walking clip (" + baseY(layer) + ")");
    }

    @Test
    void flyingHoverNeverAdvancesTheWalkingClock() {
        LocomotionStabilizer stabilizer = new LocomotionStabilizer();
        MovementLayer layer = layer();

        LocomotionSample hoverAction = new LocomotionSample(1.0, 0.0, true, false, false, false, false, false,
                false, 0.0, false, FLYING_SPEED, 0.13, 0.0, true);
        for (int tick = 0; tick < 30; tick++) {
            layer.update(stabilizer.update(hoverAction, TICK), TICK);
        }

        // The "accelerated walking" symptom came from the walk clock advancing at the flying speedScale. It must stay frozen.
        assertEquals(0.0, layer.walkPhase(), 1.0E-9,
                "the walking phase must never advance while flying, so no walking clip can play or accelerate");
    }

    @Test
    void aFlyingPlayerStaysAirborneEveryTickOfALongAction() {
        LocomotionStabilizer stabilizer = new LocomotionStabilizer();
        MovementLayer layer = layer();

        LocomotionSample hoverAction = new LocomotionSample(1.0, 0.0, true, false, false, false, false, false,
                false, 0.0, false, FLYING_SPEED, 0.13, 0.0, true);
        for (int tick = 0; tick < 40; tick++) {
            MovementState state = stabilizer.update(hoverAction, TICK);
            layer.update(state, TICK);
            assertTrue(state.airborne(), "tick " + tick + ": the flier is airborne on every tick of the action");
            if (tick >= 1) {
                // Tick 0 is the machine's bootstrap (NONE -> STANDING); from the next tick it is airborne.
                assertTrue(layer.state().isOffGround(), "tick " + tick + ": and the layer never falls back to a ground state");
            }
        }
    }

    @Test
    void flyingIdleStillSamplesTheFlyingPose() {
        LocomotionStabilizer stabilizer = new LocomotionStabilizer();
        MovementLayer layer = layer();

        // Not moving, not actioning: a settled hovering flier.
        LocomotionSample hoverStill = new LocomotionSample(0.0, 0.0, false, false, false, false, false, false,
                false, 0.0, false, 0.0, 0.13, 99.0, true);
        for (int tick = 0; tick < 20; tick++) {
            layer.update(stabilizer.update(hoverStill, TICK), TICK);
        }

        assertTrue(layer.state().isOffGround(), "a settled flier is airborne, not standing (" + layer.state() + ")");
        assertEquals(50.0, baseY(layer), 3.0, "and samples the flying pose");
    }

    // ---------------------------------------------------------------- fixture

    private static double baseY(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        assertNotNull(pose);
        assertTrue(pose.bone("base") != null && pose.bone("base").position() != null);
        return pose.bone("base").position().y();
    }

    private static MovementLayer layer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, clip("walk_forward", 5.0F));
        clips.put(MovementLayer.WALK_LEFT, clip("walk_left", 5.0F));
        clips.put(MovementLayer.WALK_RIGHT, clip("walk_right", 5.0F));
        clips.put(MovementLayer.RUN_START, clip("run_start", 5.0F));
        clips.put(MovementLayer.RUN, clip("run", 5.0F));
        clips.put(MovementLayer.RUN_END, clip("run_end", 5.0F));
        clips.put(MovementLayer.OFF_GROUND, clip("off_ground", 50.0F));
        clips.put(MovementLayer.OFF_GROUND_SPRINTING, clip("off_ground_sprinting", 60.0F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "movement"), "", clips));
        return layer;
    }

    private static BedrockAnimation clip(String suffix, float y) {
        return new BedrockAnimation("anim.model." + suffix, 1.0, LoopMode.LOOP, Map.of("base",
                new BoneAnimation("base", null, AnimationChannel.Constant.ofVector(new Vec3(0.0F, y, 0.0F)), null)));
    }
}
