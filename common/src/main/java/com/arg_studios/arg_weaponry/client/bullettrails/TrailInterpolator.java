package com.arg_studios.arg_weaponry.client.bullettrails;

import net.minecraft.util.Mth;

/**
 * A scalar curve sampled by a particle's progress: the ARG counterpart of Point Blank's
 * {@code Interpolators.FloatInterpolator}.
 *
 * <p>Point Blank builds a trail effect with a width provider and an alpha provider, and every particle samples both with
 * its own {@code progress} value ({@code 0} at birth, {@code 1} at removal). The two implementations ARG needs are the two
 * the reference uses for trails: a constant value and a two-point linear ramp.</p>
 */
@FunctionalInterface
interface TrailInterpolator {

    /**
     * @param progress the particle's progress, {@code 0..1} over its life
     * @return the value of the curve at that progress
     */
    float getValue(float progress);

    /**
     * @param value the value at every progress
     * @return a constant curve, Point Blank's {@code ConstantFloatProvider}
     */
    static TrailInterpolator constant(float value) {
        return progress -> value;
    }

    /**
     * @param start the value at progress {@code 0}
     * @param end   the value at progress {@code 1}
     * @return a linear ramp, Point Blank's {@code LinearInterpolatorFloatProvider}
     */
    static TrailInterpolator linear(float start, float end) {
        return progress -> Mth.lerp(Mth.clamp(progress, 0.0F, 1.0F), start, end);
    }
}
