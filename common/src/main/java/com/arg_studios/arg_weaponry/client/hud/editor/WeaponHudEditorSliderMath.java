package com.arg_studios.arg_weaponry.client.hud.editor;

/**
 * The slider's value mapping, kept free of game types so it can be asserted directly.
 *
 * <p>Every part of a drag - the grab offset, the clamp, the step quantisation - is decided here; the widget only supplies
 * the stable track rectangle and the cursor position.</p>
 */
final class WeaponHudEditorSliderMath {

    private WeaponHudEditorSliderMath() {
    }

    /**
     * @param mouseX      the cursor x in screen pixels
     * @param grabOffset  the cursor-to-handle offset taken when the press started
     * @param trackLeft   the track's left edge
     * @param trackLength the track's length in pixels
     * @param minimum     the smallest value
     * @param maximum     the largest value
     * @param step        the value increment
     * @return the quantised, clamped value under the handle
     */
    static double valueAt(double mouseX, double grabOffset, int trackLeft, int trackLength, double minimum,
                          double maximum, double step) {
        double span = Math.max(1.0E-9, maximum - minimum);
        double increment = Math.max(1.0E-6, step);
        int travel = Math.max(1, trackLength - 1);
        double ratio = (mouseX - grabOffset - trackLeft) / travel;
        ratio = Math.min(1.0, Math.max(0.0, ratio));
        long steps = Math.round(ratio * span / increment);
        double value = minimum + steps * increment;
        // Strip binary dust (0.30000000000000004) so the config and the label never disagree.
        value = Math.round(value * 1000.0) / 1000.0;
        return Math.min(maximum, Math.max(minimum, value));
    }

    /**
     * Steps one wheel notch, quantised and clamped, for a numeric field or a slider.
     *
     * <p>The wheel path and the slider path share this arithmetic so a notch and a drag never disagree by binary dust,
     * and a step past an end stops at the end instead of overshooting and being rejected by a property's own clamp.</p>
     *
     * @param value     the current value
     * @param increment the step per notch
     * @param increase  {@code true} for a notch up, {@code false} for a notch down
     * @param minimum   the smallest allowed value
     * @param maximum   the largest allowed value
     * @return the next value, rounded to three decimals and clamped
     */
    static double step(double value, double increment, boolean increase, double minimum, double maximum) {
        double delta = Math.max(1.0E-6, Math.abs(increment));
        double next = value + (increase ? delta : -delta);
        next = Math.round(next * 1000.0) / 1000.0;
        return Math.min(maximum, Math.max(minimum, next));
    }

    /**
     * @param value       the value to place
     * @param trackLeft   the track's left edge
     * @param trackLength the track's length in pixels
     * @param minimum     the smallest value
     * @param maximum     the largest value
     * @return the handle's x for that value
     */
    static int handleX(double value, int trackLeft, int trackLength, double minimum, double maximum) {
        double span = maximum - minimum;
        double ratio = span <= 0.0 ? 0.0 : (value - minimum) / span;
        ratio = Math.min(1.0, Math.max(0.0, ratio));
        return trackLeft + (int) Math.round(ratio * Math.max(0, trackLength - 1));
    }
}
