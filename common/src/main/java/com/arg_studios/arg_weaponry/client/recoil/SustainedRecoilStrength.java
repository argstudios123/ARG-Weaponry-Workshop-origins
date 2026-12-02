package com.arg_studios.arg_weaponry.client.recoil;

/**
 * The single strength boundary for sustained recoil.
 *
 * <p>The controller deliberately accumulates the authored, full-strength channels. This class applies the weapon's
 * {@code sustained_recoil_global_strength} and {@code aiming_modifier} exactly once, when the render pass samples the
 * weapon pose. Keeping the scale here means:</p>
 * <ul>
 *   <li>the accumulation curve, directional caps and recovery timing stay identical to the authored configuration;</li>
 *   <li>the per-weapon strength is not baked into the content channel values and is not applied twice by the controller
 *   and the renderer;</li>
 *   <li>the ADS factor follows the existing eased aim progress, so entering or leaving ADS cannot snap a built-up pose
 *   to a new strength. At hip fire the progress is {@code 0}; at full ADS it is {@code 1}.</li>
 * </ul>
 *
 * <p>The resulting factor is:</p>
 * <pre>
 *   strength = sustainedRecoilGlobalStrength * (1 + (aimingModifier - 1) * aimingProgress)
 * </pre>
 * <p>With the supplied {@code 0.8} configuration, hip fire is 80 %, ADS with modifier {@code 1.0} is 80 %,
 * {@code 0.5} is 40 %, {@code 0.25} is 20 %, and {@code 0.0} is 0 %.</p>
 */
public final class SustainedRecoilStrength {

    private SustainedRecoilStrength() {
    }

    /**
     * @param aimingProgress   eased ADS progress, {@code 0} hip fire and {@code 1} full ADS; clamped
     * @param aimingModifier   the weapon's configured ADS multiplier, clamped to {@code [0, 1]}
     * @param globalStrength   the weapon's configured base strength, clamped to {@code [0, 1]}
     * @return the effective sustained-recoil multiplier for this frame
     */
    public static double factor(double aimingProgress, double aimingModifier, double globalStrength) {
        double progress = clamp(aimingProgress, 0.0, 1.0);
        double modifier = clamp(aimingModifier, 0.0, 1.0);
        double global = Double.isFinite(globalStrength)
                ? clamp(globalStrength, 0.0, 1.0)
                : RecoilProfile.Sustained.DEFAULT_GLOBAL_STRENGTH;
        return global * (1.0 + (modifier - 1.0) * progress);
    }

    /**
     * Scales all three sustained channels by the same factor.
     *
     * @param raw             the controller's full-strength sample
     * @param aimingProgress  eased ADS progress
     * @param aimingModifier  the weapon's configured ADS multiplier
     * @param globalStrength  the weapon's configured base strength
     * @return the pose offsets to apply, never {@code null}
     */
    public static SustainedRecoilController.Offsets scale(SustainedRecoilController.Offsets raw,
                                                           double aimingProgress, double aimingModifier,
                                                           double globalStrength) {
        if (raw == null || raw.isZero()) {
            return SustainedRecoilController.Offsets.NONE;
        }
        double factor = factor(aimingProgress, aimingModifier, globalStrength);
        if (factor <= 0.0) {
            return SustainedRecoilController.Offsets.NONE;
        }
        return new SustainedRecoilController.Offsets(
                (float) (raw.backwardBlocks() * factor),
                (float) (raw.verticalModelUnits() * factor),
                (float) (raw.pitchDegrees() * factor));
    }

    private static double clamp(double value, double minimum, double maximum) {
        if (!Double.isFinite(value)) {
            return minimum;
        }
        return Math.max(minimum, Math.min(maximum, value));
    }
}
