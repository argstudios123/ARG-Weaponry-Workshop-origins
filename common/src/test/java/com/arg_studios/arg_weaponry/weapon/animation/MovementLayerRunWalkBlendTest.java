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
 * Task 2: the directional walking blend contributes to the sprint family.
 *
 * <h2>What is measured</h2>
 * <p>The layer's composed root ({@code base}) is sampled for each sprint state and each walking direction, with every one of
 * the three {@code WALKING_WITH_RUN_*} switches driven to both sides through the layer's package-private tick. Every clip in
 * the fixture is a constant offset, so a sample names exactly which clips were mixed and in which proportion:</p>
 * <ul>
 *   <li>{@code run_start} {@code y=2}, {@code run} {@code y=3}, {@code run_end} {@code y=6};</li>
 *   <li>{@code walk_forward} {@code y=5}, {@code walk_backward} {@code y=-5};</li>
 *   <li>{@code walk_left} / {@code walk_right} {@code y=5} and {@code x=-8} / {@code x=+8}.</li>
 * </ul>
 * <p>The walking blend selects a clip per direction and mixes the "along" and "across" families by their lateral share, so a
 * {@code true} switch must render {@code sprint + (walk - sprint) * RUN_STATE_WALK_SHARE} against the pose the direction
 * names, and a {@code false} switch must render the authored sprint pose alone.</p>
 *
 * <h2>Why the sprint states are reachable in every direction here</h2>
 * <p>The state machine only enters the sprint family while the forward key is held, so the intent in this fixture always
 * holds it: what is varied is the <em>direction weight pair the layer samples</em>, which is the input the blend actually
 * reads. That is the same input a sprinting inspection renders its directional walk from, and it is what lets the lateral
 * and diagonal cases be pinned without pretending the player can sprint backwards.</p>
 */
class MovementLayerRunWalkBlendTest {

    private static final double TICK = 0.05;
    private static final float SHARE = (float) MovementLayer.RUN_STATE_WALK_SHARE;

    private static final float RUN_START_Y = 2.0F;
    private static final float RUN_Y = 3.0F;
    private static final float RUN_END_Y = 6.0F;
    private static final float WALK_FORWARD_Y = 5.0F;
    private static final float WALK_BACKWARD_Y = -5.0F;
    private static final float WALK_SIDE_X = 8.0F;

    @Test
    void theWalkBlendsIntoRunStartForEveryForwardDirection() {
        for (Direction direction : Direction.forwardFamily()) {
            assertEquals(mix(RUN_START_Y, direction.walkY()), y(runStartPose(direction, true, true, true)), 1.0E-3,
                    "walking " + direction + " into run_start");
            assertEquals(RUN_START_Y, y(runStartPose(direction, false, true, true)), 1.0E-3,
                    "WALKING_WITH_RUN_START = false leaves run_start untouched (" + direction + ")");
        }
    }

    @Test
    void theWalkBlendsIntoRunEndForEveryDirection() {
        for (Direction direction : Direction.values()) {
            assertEquals(mix(RUN_END_Y, direction.walkY()), y(runEndPose(direction, true, true, true)), 1.0E-3,
                    "walking " + direction + " into run_end");
            assertEquals(RUN_END_Y, y(runEndPose(direction, true, false, true)), 1.0E-3,
                    "WALKING_WITH_RUN_END = false leaves run_end untouched (" + direction + ")");
        }
    }

    @Test
    void theWalkBlendsIntoTheRunningLoopForEveryForwardDirection() {
        for (Direction direction : Direction.forwardFamily()) {
            assertEquals(mix(RUN_Y, direction.walkY()), y(runningPose(direction, true, true, true)), 1.0E-3,
                    "the running loop with the " + direction + " walk mixed in");
            assertEquals(RUN_Y, y(runningPose(direction, true, true, false)), 1.0E-3,
                    "WALKING_WITH_SPRINTING = false leaves the running loop untouched (" + direction + ")");
        }
    }

    @Test
    void aLateralLeanSurvivesTheBlend() {
        // The blend must not flatten the direction: a sprint that carries a strafe leans, and a diagonal keeps both of its
        // components - with the supplied lateral weight, exactly as the walking states do.
        assertEquals(0.0F, x(runningPose(Direction.FORWARD, true, true, true)), 1.0E-2,
                "a straight sprint adds no lateral lean");
        assertEquals(WALK_SIDE_X * SHARE / 2.0F, x(runningPose(Direction.FORWARD_RIGHT, true, true, true)), 1.0E-2,
                "sprinting forward-right leans right by half of the walk's lean, as the walking blend does");
        assertEquals(-WALK_SIDE_X * SHARE / 2.0F, x(runningPose(Direction.FORWARD_LEFT, true, true, true)), 1.0E-2,
                "and forward-left leans left by the same amount");
        // A pure strafe is only reachable while the sprint is being left, and it leans by the full weight there.
        assertEquals(WALK_SIDE_X * SHARE, x(runEndPose(Direction.RIGHT, true, true, true)), 1.0E-2,
                "leaving the sprint while strafing right keeps the full lateral lean");
        assertEquals(-WALK_SIDE_X * SHARE, x(runEndPose(Direction.LEFT, true, true, true)), 1.0E-2,
                "and strafing left keeps the other one");
    }

    @Test
    void aBackwardOrLateralInputLeavesTheSprintFamily() {
        // Documented behaviour, and the reason the sprint family is only measured forward: the state machine needs a
        // forward analog input to hold a sprint, so a backward or pure lateral input leaves it for the matching walking
        // state - where the walk renders on its own and no run contribution can remain.
        for (Direction direction : new Direction[]{Direction.BACKWARD, Direction.LEFT, Direction.RIGHT}) {
            MovementLayer layer = settled(Direction.FORWARD);
            for (int tick = 0; tick < 40; tick++) {
                tick(layer, Direction.FORWARD, true, true, true, true);
            }
            assertEquals(LocomotionState.RUNNING, layer.state(), "the player was sprinting forward");
            for (int tick = 0; tick < 30; tick++) {
                tick(layer, direction, false, true, true, true);
            }
            assertTrue(layer.state().isWalking(), "a " + direction + " input leaves the sprint family (" + layer.state() + ")");
            assertEquals(direction.walkY(), y(sampled(layer)), 1.0E-3,
                    "and the pose is the plain " + direction + " walk - no run is left in it");
        }
    }

    @Test
    void theThreeSwitchesAreIndependent() {
        // run start off, the other two on: only run_start is left untouched.
        assertEquals(RUN_START_Y, y(runStartPose(Direction.FORWARD, false, true, true)), 1.0E-3, "run_start off");
        assertEquals(mix(RUN_END_Y, WALK_FORWARD_Y), y(runEndPose(Direction.FORWARD, false, true, true)), 1.0E-3,
                "run_end still blends");
        assertEquals(mix(RUN_Y, WALK_FORWARD_Y), y(runningPose(Direction.FORWARD, false, true, true)), 1.0E-3,
                "and so does the loop");

        // run end off, the other two on: only run_end is left untouched.
        assertEquals(mix(RUN_START_Y, WALK_FORWARD_Y), y(runStartPose(Direction.FORWARD, true, false, true)), 1.0E-3,
                "run_start still blends");
        assertEquals(RUN_END_Y, y(runEndPose(Direction.FORWARD, true, false, true)), 1.0E-3, "run_end off");

        // loop off, the other two on: only the loop is left untouched.
        assertEquals(RUN_Y, y(runningPose(Direction.FORWARD, true, true, false)), 1.0E-3, "the loop off");
        assertEquals(mix(RUN_START_Y, WALK_FORWARD_Y), y(runStartPose(Direction.FORWARD, true, true, false)), 1.0E-3,
                "run_start still blends");
        assertEquals(mix(RUN_END_Y, WALK_FORWARD_Y), y(runEndPose(Direction.FORWARD, true, true, false)), 1.0E-3,
                "and run_end still blends");
    }

    // ---------------------------------------------------------------- helpers

    /** The pose the running loop renders once the direction has settled. */
    private static WeaponPose runningPose(Direction direction, boolean runStart, boolean runEnd, boolean sprinting) {
        MovementLayer layer = settled(direction);
        for (int tick = 0; tick < 40; tick++) {
            tick(layer, direction, true, runStart, runEnd, sprinting);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player is sprinting (" + direction + ")");
        return sampled(layer);
    }

    /** The pose run_start renders while the sprint is being entered. */
    private static WeaponPose runStartPose(Direction direction, boolean runStart, boolean runEnd, boolean sprinting) {
        MovementLayer layer = settled(direction);
        // PREPARE_RUNNING lasts 0.2 s and TRANSITION_SECONDS is 0.1 s, so three ticks are past the walk -> run_start
        // cross-fade and still inside the prepare phase.
        for (int tick = 0; tick < 3; tick++) {
            tick(layer, direction, true, runStart, runEnd, sprinting);
        }
        assertEquals(LocomotionState.PREPARE_RUNNING, layer.state(), "the player is entering the sprint (" + direction + ")");
        return sampled(layer);
    }

    /** The pose run_end renders while the sprint is being left. */
    private static WeaponPose runEndPose(Direction direction, boolean runStart, boolean runEnd, boolean sprinting) {
        MovementLayer layer = settled(Direction.FORWARD);
        for (int tick = 0; tick < 40; tick++) {
            tick(layer, Direction.FORWARD, true, runStart, runEnd, sprinting);
        }
        assertEquals(LocomotionState.RUNNING, layer.state(), "the player was sprinting forward");
        // The sprint is left *into* the measured direction: the state machine only needs a forward analog input to hold a
        // sprint, so releasing it while moving any other way is the ordinary way into run_end. COMPLETE_TRANSITION_SECONDS is
        // 0.15 s, so four ticks put the run -> run_end cross-fade at its end, and the ten ticks that also settle the
        // direction weights are still well inside the recovery.
        for (int tick = 0; tick < 10; tick++) {
            tick(layer, direction, false, runStart, runEnd, sprinting);
        }
        assertEquals(LocomotionState.COMPLETE_RUNNING, layer.state(), "the player is leaving the sprint (" + direction + ")");
        return sampled(layer);
    }

    /**
     * A layer that has already walked in the given direction, so the direction weights are settled before the measurement
     * and a blend-in ramp cannot be mistaken for the walk contribution.
     */
    private static MovementLayer settled(Direction direction) {
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "run_walk_blend"), "", clips()));
        for (int tick = 0; tick < 10; tick++) {
            tick(layer, direction, false, true, true, true);
        }
        assertTrue(layer.state().isWalking(), "the player is walking before the measurement (" + layer.state() + ")");
        return layer;
    }

    private static void tick(MovementLayer layer, Direction direction, boolean sprint, boolean runStart,
                             boolean runEnd, boolean sprinting) {
        layer.update(movement(direction, sprint), TICK, false, 1.0, false, false, null, false, false,
                true, true, true, runStart, runEnd, sprinting);
    }

    private static WeaponPose sampled(MovementLayer layer) {
        WeaponPose pose = layer.pose(0.0);
        assertNotNull(pose, "the layer must render a pose");
        assertNotNull(pose.bone("base"), "the layer's pose must own the root");
        return pose;
    }

    private static float y(WeaponPose pose) {
        return pose.bone("base").position().y();
    }

    private static float x(WeaponPose pose) {
        return pose.bone("base").position().x();
    }

    private static float mix(float sprint, float walk) {
        return sprint + (walk - sprint) * SHARE;
    }

    private static MovementState movement(Direction direction, boolean sprint) {
        // The forward key stays held so the state machine can enter and hold the sprint family; the analog direction is what
        // the directional walk blend samples.
        LocomotionIntent intent = new LocomotionIntent(true, sprint, true, direction.forward < 0.0,
                direction.right < 0.0, direction.right > 0.0, false, true, 1.0);
        return MovementState.of(direction.forward, direction.right, sprint, false, intent);
    }

    private static Map<String, BedrockAnimation> clips() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.WALK_FORWARD, constant(MovementLayer.WALK_FORWARD, WALK_FORWARD_Y, 0.0F));
        clips.put(MovementLayer.WALK_BACKWARD, constant(MovementLayer.WALK_BACKWARD, WALK_BACKWARD_Y, 0.0F));
        clips.put(MovementLayer.WALK_LEFT, constant(MovementLayer.WALK_LEFT, WALK_FORWARD_Y, -WALK_SIDE_X));
        clips.put(MovementLayer.WALK_RIGHT, constant(MovementLayer.WALK_RIGHT, WALK_FORWARD_Y, WALK_SIDE_X));
        clips.put(MovementLayer.RUN_START, constant(MovementLayer.RUN_START, RUN_START_Y, 0.0F));
        clips.put(MovementLayer.RUN, constant(MovementLayer.RUN, RUN_Y, 0.0F));
        clips.put(MovementLayer.RUN_END, new BedrockAnimation("anim.model." + MovementLayer.RUN_END, 1.0, LoopMode.ONCE,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, RUN_END_Y, 0.0F)), null))));
        return clips;
    }

    private static BedrockAnimation constant(String suffix, float y, float x) {
        return new BedrockAnimation("anim.model." + suffix, 1.0, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(x, y, 0.0F)), null)));
    }

    /**
     * The walking direction a measurement is taken in.
     *
     * <p>{@code walkY} / {@code walkX} are the root of the walk <em>pose</em> the layer picks for that direction: the
     * walking blend selects a clip per family and mixes the longitudinal and lateral families by their lateral share, so a
     * diagonal is half of each. Every walk clip carries the same vertical bob, so {@code walkY} is the same in every
     * direction except backwards.</p>
     */
    private enum Direction {
        FORWARD(1.0F, 0.0F, WALK_FORWARD_Y, 0.0F),
        BACKWARD(-1.0F, 0.0F, WALK_BACKWARD_Y, 0.0F),
        LEFT(0.0F, -1.0F, WALK_FORWARD_Y, -WALK_SIDE_X),
        RIGHT(0.0F, 1.0F, WALK_FORWARD_Y, WALK_SIDE_X),
        FORWARD_LEFT(1.0F, -1.0F, WALK_FORWARD_Y, -WALK_SIDE_X / 2.0F),
        FORWARD_RIGHT(1.0F, 1.0F, WALK_FORWARD_Y, WALK_SIDE_X / 2.0F);

        /** The directions that can hold a sprint, i.e. the ones the sprint family is reachable in. */
        static Direction[] forwardFamily() {
            return new Direction[]{FORWARD, FORWARD_LEFT, FORWARD_RIGHT};
        }

        private final float forward;
        private final float right;
        private final float walkY;
        private final float walkX;

        Direction(float forward, float right, float walkY, float walkX) {
            this.forward = forward;
            this.right = right;
            this.walkY = walkY;
            this.walkX = walkX;
        }

        float walkY() {
            return walkY;
        }
    }
}
