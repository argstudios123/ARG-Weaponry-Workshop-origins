package com.arg_studios.arg_weaponry.weapon.aiming;

/**
 * The zoom convention and its validation.
 *
 * <h2>Convention</h2>
 * <p>{@code aiming.aiming_zoom} is a <strong>magnification factor</strong> at full aim-down-sights, in the same direction
 * as the zoom levels of a first-person shooter:</p>
 * <ul>
 *   <li>{@code 1.0} - the weapon does not zoom at all,</li>
 *   <li>{@code 2.0} - full ADS makes the world appear twice as large (half the field of view),</li>
 *   <li>{@code 4.0} - four times the magnification, and so on; higher values zoom further in.</li>
 * </ul>
 * <p>Values below {@code 1.0} would widen the view, which is not a zoom, so they are clamped to {@link #DEFAULT_ZOOM}.
 * The configured factor is converted to the field-of-view multiplier the camera needs by {@link #fovMultiplier(double)};
 * that conversion is the only place the reciprocal is taken, and the multiplier is then interpolated from {@code 1.0} to
 * it with the weapon's own easing curve. A factor of {@code 2.0} at half progress is therefore {@code 0.75} of the base
 * field of view.</p>
 *
 * <h2>Validation</h2>
 * <p>The value must be finite and at least {@code 1.0}. {@link #sanitise(double)} clamps it into
 * {@code [MIN_ZOOM, MAX_ZOOM]} and reports the problem once, at parse time. {@link #MAX_ZOOM} is {@code 50.0}: beyond
 * that the view becomes unusably narrow, while the value still leaves room for the strongest rifle scope.</p>
 */
public final class AimZoom {

    /** The factor of a weapon that does not zoom. */
    public static final double DEFAULT_ZOOM = 1.0;

    /** The weakest accepted factor; below this the weapon would widen the view instead of zooming. */
    public static final double MIN_ZOOM = 1.0;

    /** The strongest accepted factor; above this the view becomes unusably narrow. */
    public static final double MAX_ZOOM = 50.0;

    private AimZoom() {
    }

    /**
     * @param zoom the configured magnification factor; may be any value, including non-finite ones
     * @return {@code true} when the value can be used as it is
     */
    public static boolean isValid(double zoom) {
        return Double.isFinite(zoom) && zoom >= MIN_ZOOM && zoom <= MAX_ZOOM;
    }

    /**
     * @param zoom the configured magnification factor
     * @return a factor that is always usable: finite and within {@code [MIN_ZOOM, MAX_ZOOM]}
     */
    public static double sanitise(double zoom) {
        if (!Double.isFinite(zoom) || zoom < MIN_ZOOM) {
            return MIN_ZOOM;
        }
        if (zoom > MAX_ZOOM) {
            return MAX_ZOOM;
        }
        return zoom;
    }

    /**
     * Converts a magnification factor into the field-of-view <em>ratio</em> {@code 1 / factor}.
     *
     * <p>This is the plain reciprocal of the convention, kept because the zoom plumbing and its tests speak in it. It is
     * <strong>not</strong> what the camera applies: dividing the field of view only approximates magnification, so the
     * camera uses {@link #magnifiedFov(double, double)}, which divides the tangent of the half angle instead.</p>
     *
     * @param zoom the configured magnification factor; may be any value
     * @return {@code 1 / sanitise(zoom)}, always in {@code [1 / MAX_ZOOM, 1]}
     */
    public static double fovMultiplier(double zoom) {
        return 1.0 / sanitise(zoom);
    }

    /**
     * Converts a magnification factor into the exact field of view the camera must use.
     *
     * <p>A magnification {@code m} narrows the <em>tangent</em> of the half angle, so
     * {@code tan(fov / 2) = tan(baseFov / 2) / m}. Dividing the field of view itself (the ratio form above) is only an
     * approximation: at 8x it produces a noticeably narrower view than an 8x optic really has, and it is the reason the
     * magnification used to feel stronger at high levels. This method is the relation the camera now uses.</p>
     *
     * @param baseFovDegrees the field of view the game would use without the optic, in degrees
     * @param magnification  the magnification factor; {@code 1} leaves the field of view untouched
     * @return the magnified field of view in degrees, in {@code (0, baseFovDegrees]}
     */
    public static double magnifiedFov(double baseFovDegrees, double magnification) {
        if (!Double.isFinite(baseFovDegrees) || baseFovDegrees <= 0.0D || baseFovDegrees >= 180.0D) {
            // A degenerate base field of view is never made worse: the caller keeps what it had.
            return baseFovDegrees;
        }
        double factor = sanitise(magnification);
        if (factor <= 1.0D) {
            return baseFovDegrees;
        }
        double halfAngle = Math.toRadians(baseFovDegrees) * 0.5D;
        return Math.toDegrees(2.0D * Math.atan(Math.tan(halfAngle) / factor));
    }

    /**
     * The inverse of {@link #magnifiedFov(double, double)}: how much a narrowed field of view magnifies.
     *
     * <p>Used by tests and diagnostics so the relation has one definition rather than two that can drift.</p>
     *
     * @param baseFovDegrees      the unmagnified field of view
     * @param magnifiedFovDegrees the field of view in use
     * @return the magnification factor; {@code 1} for equal fields of view
     */
    public static double magnificationFor(double baseFovDegrees, double magnifiedFovDegrees) {
        if (!Double.isFinite(baseFovDegrees) || !Double.isFinite(magnifiedFovDegrees)
                || baseFovDegrees <= 0.0D || magnifiedFovDegrees <= 0.0D || magnifiedFovDegrees >= baseFovDegrees) {
            return 1.0D;
        }
        double baseHalf = Math.tan(Math.toRadians(baseFovDegrees) * 0.5D);
        double zoomedHalf = Math.tan(Math.toRadians(magnifiedFovDegrees) * 0.5D);
        return zoomedHalf <= 0.0D ? MAX_ZOOM : Math.min(MAX_ZOOM, baseHalf / zoomedHalf);
    }

    /**
     * The magnification actually in effect part way through the aim transition.
     *
     * <p>Interpolating the <em>factor</em> geometrically ({@code m^progress}) makes the transition look uniform: every
     * equal step of progress multiplies the apparent size by the same amount, which a linear interpolation of the factor
     * does not. It is exact at both ends - {@code 1} at progress {@code 0} and the configured factor at progress {@code 1}
     * - so 1x still leaves the field of view untouched and a full aim still reaches the authored level.</p>
     *
     * @param magnification the configured factor
     * @param progress      the eased aim/zoom progress, {@code 0} for hip fire and {@code 1} for full aim
     * @return a factor between {@code 1} and {@code sanitise(magnification)}
     */
    public static double interpolateMagnification(double magnification, float progress) {
        double factor = sanitise(magnification);
        if (factor <= 1.0D) {
            return 1.0D;
        }
        float t = Float.isFinite(progress) ? Math.max(0.0F, Math.min(1.0F, progress)) : 0.0F;
        if (t <= 0.0F) {
            return 1.0D;
        }
        if (t >= 1.0F) {
            return factor;
        }
        return Math.pow(factor, t);
    }

    /**
     * Describes why a configured factor is not usable, for the validation report.
     *
     * @param zoom the configured magnification factor
     * @return a diagnostic, or {@code null} when the value is valid
     */
    public static String describeProblem(double zoom) {
        if (isValid(zoom)) {
            return null;
        }
        if (!Double.isFinite(zoom)) {
            return "The aim zoom '" + zoom + "' is not a finite number";
        }
        if (zoom < MIN_ZOOM) {
            return "The aim zoom '" + zoom + "' is a magnification factor and must be at least " + MIN_ZOOM
                    + "; a lower value would widen the view instead of zooming it, so it is clamped to " + MIN_ZOOM;
        }
        return "The aim zoom '" + zoom + "' is greater than " + MAX_ZOOM + ", which would make the view unusably "
                + "narrow; it is clamped to " + MAX_ZOOM;
    }
}
