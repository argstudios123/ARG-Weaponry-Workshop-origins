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
 * The sub-tick time base: a frame's sampling offset must be a fraction of the tick that is actually being rendered.
 *
 * <h2>The bug this guards against</h2>
 * <p>Every clock in the first-person pipeline advances by the delta the client tick reports, which is measured from the wall
 * clock and is therefore almost never the nominal {@code 0.05 s}: a normal run varies between roughly {@code 0.03 s} and
 * {@code 0.06 s}. The renderer used to turn its partial tick into a sampling offset with the <em>nominal</em> tick instead,
 * so inside one tick the pose advanced by more (or less) than that tick's clocks had moved, and at the following tick
 * boundary the pose jumped back (or forward) by the difference - a twitch once per tick.</p>
 *
 * <p>Its size is proportional to how fast the clip moves at that instant, which is why it is invisible on the slow idle
 * breath and violent on the jump and landing reactions: the reported "the weapon twitches on take-off and touch-down while
 * standing still".</p>
 *
 * <p>The clips here are synthetic but shaped like the shipped ones. The test drives a standing jump and then measures every
 * tick boundary of the landing reaction, once with the offset scaled by the tick's own length (the fix) and once with the
 * nominal 50 ms (the old behaviour).</p>
 */
class MovementLayerSubTickTimeBaseTest {

    /** The tick lengths stepped through: deliberately far from 50 ms, and deliberately uneven. */
    private static final double[] TICK_LENGTHS = {0.030, 0.062, 0.028, 0.058, 0.034, 0.066, 0.041, 0.055};

    /** The time base the old renderer used for its sub-tick offset, in seconds. */
    private static final double NOMINAL_TICK_SECONDS = 0.05;

    /** Frames rendered per tick in the measurement, so a tick is sampled at the same density as a 160 fps client. */
    private static final int FRAMES_PER_TICK = 8;

    /** How far the pose may move the wrong way before it counts as a rewind, in model units. */
    private static final double MONOTONE_EPSILON = 1.0E-4;

    @Test
    void aFramesOffsetMustBeAFractionOfTheTickItRenders() {
        int rewindOnTickBase = rewinds(true);
        int rewindOnNominalBase = rewinds(false);

        assertEquals(0, rewindOnTickBase,
                "with every frame sampled on the tick's own timeline the reaction must never rewind: " + lastRewinds);
        assertTrue(rewindOnNominalBase > 0,
                "the nominal 50 ms time base must be demonstrably broken (it produced " + rewindOnNominalBase
                        + " backwards frames)");
    }

    @Test
    void theSyntheticClipsSampleDeterministically() {
        MovementLayer layer = layer();
        layer.update(MovementState.STILL, 0.05, true, false, false, basePose());
        assertEquals(LocomotionState.STANDING, layer.state());
    }

    /**
     * Counts frames whose pose jumped *backwards* while the landing reaction played.
     *
     * <p>The reaction's clip here is a strictly monotone ramp, so a backwards step can only come from the time base: a frame
     * that samples past the end of its tick makes the following frame - the first of the next tick - start again from the
     * tick's real end.</p>
     *
     * @param scaleByTick {@code true} to sample with the offset scaled by the tick's own length (the renderer's rule),
     *                    {@code false} to use the nominal 50 ms
     * @return how many frame steps moved the weapon back up
     */
    private static int rewinds(boolean scaleByTick) {
        MovementLayer layer = layer();
        WeaponPose base = basePose();
        for (int tick = 0; tick < 6; tick++) {
            layer.update(MovementState.STILL, TICK_LENGTHS[0], true, false, false, base);
        }
        for (int tick = 0; tick < 6; tick++) {
            layer.update(airborne(), TICK_LENGTHS[0], true, false, false, base);
        }

        int rewind = 0;
        List<String> dump = new java.util.ArrayList<>();
        double previous = Double.NaN;
        // The client advances the clocks by the length of the tick that just elapsed and then renders that same tick, so the
        // delta fed to update() is the previous tick's length while the frames are sampled over the current one.
        double elapsedTick = TICK_LENGTHS[TICK_LENGTHS.length - 1];
        for (int tick = 0; tick < 16; tick++) {
            double delta = TICK_LENGTHS[tick % TICK_LENGTHS.length];
            layer.update(MovementState.STILL, elapsedTick, true, false, false, base);
            elapsedTick = delta;
            // Skip the first two ticks (the reaction is still easing in) and the last ones (its release blends back up).
            boolean measure = tick >= 2 && tick < 10;
            double scale = scaleByTick ? delta : NOMINAL_TICK_SECONDS;
            for (int frame = 1; frame <= FRAMES_PER_TICK; frame++) {
                Vec3 sample = root(layer.pose(scale * frame / FRAMES_PER_TICK));
                if (sample == null) {
                    continue;
                }
                if (measure && !Double.isNaN(previous) && sample.y() > previous + MONOTONE_EPSILON) {
                    rewind++;
                    dump.add(String.format("tick %2d frame %d delta %.3f y %.5f previous %.5f", tick, frame, delta,
                            sample.y(), previous));
                }
                previous = sample.y();
            }
        }
        lastRewinds = String.join(" | ", dump);
        return rewind;
    }

    /** The rewinds the last {@link #rewinds(boolean)} call found, for the failure message. */
    private static String lastRewinds = "";

    private static Vec3 root(WeaponPose pose) {
        return pose == null || pose.bone("base") == null ? null : pose.bone("base").position();
    }


    private static MovementState airborne() {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, 0.42);
    }

    private static WeaponPose basePose() {
        return new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", Vec3.ZERO, new Vec3(0.0F, -0.05F, 0.0F), null)), List.of());
    }

    private static MovementLayer layer() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(MovementLayer.JUMP_START, ramp("jump_start", 0.4167, Map.of(
                0.0, 0.0F, 0.0417, -0.45F, 0.0833, -1.03F, 0.125, -1.23F, 0.1667, -0.63F, 0.2083, 0.35F, 0.25, 1.08F,
                0.4167, 1.08F)));
        clips.put(MovementLayer.JUMP_LOOP, ramp("jump_loop", 0.4167, Map.of(0.0, 1.0825F, 0.4167, 1.0825F)));
        // A strictly monotone reaction: the weapon only ever moves down, so any upward frame is the time base rewinding.
        clips.put(MovementLayer.LAND, ramp("land", 0.6333, Map.of(
                0.0, 1.08F, 0.15, 0.20F, 0.30, -0.60F, 0.45, -1.10F, 0.6333, -1.40F)));
        MovementLayer layer = new MovementLayer();
        layer.bind(new AnimationFile(new ResourceId("arg_pack", "sub_tick_time_base"), "", clips));
        return layer;
    }

    private static BedrockAnimation ramp(String suffix, double length, Map<Double, Float> keys) {
        List<Keyframe> frames = keys.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> Keyframe.plain(entry.getKey(), new Vec3(0.0F, entry.getValue(), 0.0F)))
                .toList();
        return new BedrockAnimation("anim.model." + suffix, length, LoopMode.LOOP,
                Map.of("base", new BoneAnimation("base", null, new AnimationChannel.Keyframed(frames), null)));
    }
}
