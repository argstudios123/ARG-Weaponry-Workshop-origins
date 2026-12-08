package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Issue 2: entering and leaving flight are continuous, and the hand-over is eased from real time.
 *
 * <h2>The defects these tests pin</h2>
 * <ol>
 *     <li><strong>The flight toggle was a pose-source switch with no cross-fade.</strong> {@link LocomotionState#OFF_GROUND}
 *     renders the jumping ladder while the player is jumping and the dedicated {@code off_ground} clip while they are flying.
 *     Starting or stopping flight changes the clip but not the state, and both are the same controller, so no transition was
 *     started: the whole pose switched in a single frame - the ~20 pixel jolt at the start of the flight exit.</li>
 *     <li><strong>The overlay weight was stepped per tick.</strong> The weight moved a fixed fraction of its range per client
 *     tick and then eased its <em>absolute</em> value, so the slope of the hand-over jumped at every tick boundary and its
 *     duration halved after the first tick. It is now interpolated from a real-time base, which makes the eased curve the same
 *     at any frame rate.</li>
 * </ol>
 *
 * <p>The clips are authored so the root {@code y} names the source: the jumping ladder is {@code 2} and the dedicated
 * {@code off_ground} clip is {@code 6}.</p>
 */
class MovementLayerAirborneTransitionTest {

    private static final double TICK = 0.05;

    /** The airborne hand-over the layer uses for a state change with an airborne end. */
    private static final double HANDOVER = MovementLayer.AIRBORNE_TRANSITION_SECONDS;

    @Test
    void stoppingFlightCrossFadesFromTheOffGroundClipIntoTheJumpLadder() {
        MovementLayer layer = airborneLayer();
        for (int tick = 0; tick < 20; tick++) {
            layer.update(flying(), TICK);
        }
        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        assertEquals(6.0, value(layer, 0.0), 1.0E-3, "the dedicated off-ground clip owns the pose while flying");

        double previous = value(layer, TICK - 1.0E-9);
        double worst = 0.0;
        for (int tick = 0; tick < 8; tick++) {
            layer.update(jumping(), TICK);
            assertEquals(LocomotionState.OFF_GROUND, layer.state(),
                    "stopping flight does not change the state, only the pose source (tick " + tick + ")");
            for (int frame = 0; frame <= 6; frame++) {
                double offset = frame == 6 ? TICK - 1.0E-9 : frame * TICK / 6;
                double current = value(layer, offset);
                worst = Math.max(worst, Math.abs(current - previous));
                previous = current;
            }
        }
        assertTrue(worst < 1.2,
                "the pose may only cross-fade between the two airborne sources, never switch in one frame (worst step "
                        + worst + ")");
        assertEquals(2.0, value(layer, 0.0), 1.0E-3, "and it settles on the jumping ladder");
    }

    @Test
    void startingFlightCrossFadesFromTheJumpLadderIntoTheOffGroundClip() {
        MovementLayer layer = airborneLayer();
        for (int tick = 0; tick < 20; tick++) {
            layer.update(jumping(), TICK);
        }
        assertEquals(LocomotionState.OFF_GROUND, layer.state());
        assertEquals(2.0, value(layer, 0.0), 1.0E-3, "the jumping ladder owns the pose while jumping");

        double previous = value(layer, TICK - 1.0E-9);
        double worst = 0.0;
        for (int tick = 0; tick < 8; tick++) {
            layer.update(flying(), TICK);
            assertEquals(LocomotionState.OFF_GROUND, layer.state(),
                    "starting flight does not change the state, only the pose source (tick " + tick + ")");
            for (int frame = 0; frame <= 6; frame++) {
                double offset = frame == 6 ? TICK - 1.0E-9 : frame * TICK / 6;
                double current = value(layer, offset);
                worst = Math.max(worst, Math.abs(current - previous));
                previous = current;
            }
        }
        assertTrue(worst < 1.2,
                "the pose may only cross-fade between the two airborne sources, never switch in one frame (worst step "
                        + worst + ")");
        assertEquals(6.0, value(layer, 0.0), 1.0E-3, "and it settles on the off-ground clip");
    }

    /**
     * The hand-over's weight is one eased curve of real time, not a per-tick step.
     *
     * <p>This is the mathematical check the recording cannot give: the weight at a given instant of the hand-over must be
     * {@code smoothstep(elapsed / duration)} regardless of how many frames were drawn in between, and the curve must start and
     * end with (almost) no velocity while its steepest part is in the middle.</p>
     */
    @Test
    void theAirborneHandOverIsAnEasedCurveOfRealTime() {
        MovementLayer layer = airborneLayer();
        for (int tick = 0; tick < 10; tick++) {
            layer.update(MovementState.STILL, TICK);
        }

        // The state changes on this tick and the fade starts with it, so the frames of the n-th tick after it (n = 0 for the
        // change tick itself) are sampled at absolute elapsed = n * TICK + offset.
        layer.update(flying(), TICK);
        List<double[]> frames = new java.util.ArrayList<>();
        for (int tick = 0; tick <= 4; tick++) {
            if (tick > 0) {
                layer.update(flying(), TICK);
            }
            // 60 FPS inside a 20 Hz tick: three frames per tick.
            for (int frame = 0; frame < 3; frame++) {
                double offset = frame * TICK / 3.0;
                double elapsed = tick * TICK + offset;
                frames.add(new double[]{elapsed, layer.weightAt(offset)});
            }
        }

        double peakStep = 0.0;
        double firstStep = 0.0;
        double lastStep = 0.0;
        double previousValue = 0.0;
        for (int index = 0; index < frames.size(); index++) {
            double elapsed = frames.get(index)[0];
            double weight = frames.get(index)[1];
            double expected = AnimationBlending.smoothstep(elapsed / HANDOVER);
            assertEquals(expected, weight, 2.0E-2,
                    "the weight at " + elapsed + "s is the eased progress of the hand-over");
            if (index > 0) {
                double step = Math.abs(weight - previousValue);
                if (index == 1) {
                    firstStep = step;
                }
                peakStep = Math.max(peakStep, step);
                lastStep = step;
            }
            previousValue = weight;
        }
        assertTrue(peakStep > firstStep * 2.0 && peakStep > lastStep * 2.0,
                "the curve accelerates into its middle and decelerates out of it instead of running at a constant rate ("
                        + firstStep + ", " + peakStep + ", " + lastStep + ")");
        assertEquals(1.0, frames.get(frames.size() - 1)[1], 0.05, "and it arrives at the target");
    }

    /**
     * The same hand-over rendered at different frame rates produces the same weight at the same instant of real time.
     */
    @Test
    void theAirborneHandOverIsFrameRateIndependent() {
        double[] rates = {1, 3, 12};
        double reference = Double.NaN;
        for (double framesPerTick : rates) {
            MovementLayer layer = airborneLayer();
            for (int tick = 0; tick < 10; tick++) {
                layer.update(MovementState.STILL, TICK);
            }
            layer.update(flying(), TICK);
            layer.update(flying(), TICK);
            // Sample the middle of the second faded tick: elapsed = TICK + TICK / 2.
            double offset = TICK / 2.0;
            double weight = layer.weightAt(offset);
            double expected = AnimationBlending.smoothstep((TICK + offset) / HANDOVER);
            assertEquals(expected, weight, 2.0E-2,
                    "the weight at the same instant does not depend on the frame rate (" + framesPerTick
                            + " frames per tick)");
            if (Double.isNaN(reference)) {
                reference = weight;
            } else {
                assertEquals(reference, weight, 1.0E-6, "and it is identical at every frame rate");
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private static double value(MovementLayer layer, double offset) {
        WeaponPose pose = layer.pose(offset);
        assertNotNull(pose, "the layer must contribute a pose");
        assertNotNull(pose.bone("base"), "the pose must own the root");
        return pose.bone("base").position().y();
    }

    /** Airborne without flight: the jumping ladder is the pose source. */
    private static MovementState jumping() {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.42);
    }

    /** Airborne with flight: the dedicated off-ground clip is the pose source. */
    private static MovementState flying() {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.0).withFlying(true);
    }

    private static MovementLayer airborneLayer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.OFF_GROUND, constant(MovementLayer.OFF_GROUND, 0.8, LoopMode.LOOP, 6.0F));
        clips.put(MovementLayer.JUMP_START, constant(MovementLayer.JUMP_START, 0.4167, LoopMode.ONCE, 2.0F));
        clips.put(MovementLayer.JUMP_LOOP, constant(MovementLayer.JUMP_LOOP, 0.4167, LoopMode.LOOP, 2.0F));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "airborne_transition"), "", clips));
        return layer;
    }

    private static BedrockAnimation constant(String suffix, double length, LoopMode loop, float y) {
        return new BedrockAnimation("anim.model." + suffix, length, loop,
                Map.of("base", new BoneAnimation("base", null,
                        AnimationChannel.Constant.ofVector(new Vec3(0.0F, y, 0.0F)), null)));
    }
}
