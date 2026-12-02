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
     * Converts a magnification factor into the field-of-view multiplier the camera applies at full aim.
     *
     * <p>This is the single definition of the relationship between the two conventions: a factor of {@code 2.0}
     * magnifies the image, which the camera expresses as {@code 0.5} of the base field of view. No caller multiplies or
     * divides a field of view on its own.</p>
     *
     * @param zoom the configured magnification factor; may be any value
     * @return {@code 1 / sanitise(zoom)}, always in {@code [1 / MAX_ZOOM, 1]}
     */
    public static double fovMultiplier(double zoom) {
        return 1.0 / sanitise(zoom);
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
