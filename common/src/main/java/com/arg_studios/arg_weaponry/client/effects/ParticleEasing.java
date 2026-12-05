package com.arg_studios.arg_weaponry.client.effects;

/**
 * The easing shared by the splash renderers.
 *
 * <p>Both the foam disk and the sprite particle ramp their size and opacity with the same curve, so the helper lives in
 * one place instead of being copied into each renderer. It is plain arithmetic and allocates nothing.</p>
 */
final class ParticleEasing {

    private ParticleEasing() {
    }

    /**
     * @param edge0 the value at which the ramp starts
     * @param edge1 the value at which the ramp reaches {@code 1}
     * @param value the value to map
     * @return a smooth {@code 0..1} interpolation with zero slope at both ends
     */
    static float smoothstep(float edge0, float edge1, float value) {
        if (edge1 <= edge0) {
            return value >= edge1 ? 1.0F : 0.0F;
        }
        float t = Math.max(0.0F, Math.min(1.0F, (value - edge0) / (edge1 - edge0)));
        return t * t * (3.0F - 2.0F * t);
    }
}
