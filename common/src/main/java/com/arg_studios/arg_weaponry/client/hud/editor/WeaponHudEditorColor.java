package com.arg_studios.arg_weaponry.client.hud.editor;

/**
 * Colour arithmetic for the editor's picker, kept apart from the screen so it can be asserted without a game.
 *
 * <p>The picker works in HSV because that is what a saturation/value square and a hue strip represent; documents keep
 * storing plain {@code #AARRGGBB} integers, so nothing about the HUD schema changes.</p>
 */
final class WeaponHudEditorColor {

    /** A colour in hue/saturation/value form, hue in degrees. */
    record Hsv(double hue, double saturation, double value) {
    }

    private WeaponHudEditorColor() {
    }

    /** @param value a value @return the value clamped to {@code 0.0..1.0}; a non-finite value becomes zero */
    static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }

    /** @param hue degrees @return the hue wrapped into {@code 0..360} */
    static double wrapHue(double hue) {
        if (!Double.isFinite(hue)) {
            return 0.0;
        }
        double wrapped = hue % 360.0;
        return wrapped < 0.0 ? wrapped + 360.0 : wrapped;
    }

    /** @param argb the packed colour @return its alpha, {@code 0..255} */
    static int alpha(int argb) {
        return (argb >>> 24) & 0xFF;
    }

    /** @param argb the packed colour @return its red, {@code 0..255} */
    static int red(int argb) {
        return (argb >>> 16) & 0xFF;
    }

    /** @param argb the packed colour @return its green, {@code 0..255} */
    static int green(int argb) {
        return (argb >>> 8) & 0xFF;
    }

    /** @param argb the packed colour @return its blue, {@code 0..255} */
    static int blue(int argb) {
        return argb & 0xFF;
    }

    /**
     * @param argb the packed colour
     * @return the same colour in HSV; a fully black or grey colour keeps hue zero, which is what the picker shows
     */
    static Hsv fromArgb(int argb) {
        double r = red(argb) / 255.0;
        double g = green(argb) / 255.0;
        double b = blue(argb) / 255.0;
        double max = Math.max(r, Math.max(g, b));
        double min = Math.min(r, Math.min(g, b));
        double delta = max - min;
        double hue;
        if (delta < 1.0E-9) {
            hue = 0.0;
        } else if (max == r) {
            hue = 60.0 * (((g - b) / delta) % 6.0);
        } else if (max == g) {
            hue = 60.0 * ((b - r) / delta + 2.0);
        } else {
            hue = 60.0 * ((r - g) / delta + 4.0);
        }
        return new Hsv(wrapHue(hue), max <= 0.0 ? 0.0 : delta / max, max);
    }

    /**
     * @param hsv   the colour
     * @param alpha the alpha, {@code 0..255}
     * @return the packed {@code #AARRGGBB} value the document stores
     */
    static int toArgb(Hsv hsv, int alpha) {
        double hue = wrapHue(hsv.hue());
        double saturation = clamp01(hsv.saturation());
        double value = clamp01(hsv.value());
        double chroma = value * saturation;
        double x = chroma * (1.0 - Math.abs((hue / 60.0) % 2.0 - 1.0));
        double m = value - chroma;
        double r;
        double g;
        double b;
        if (hue < 60.0) {
            r = chroma;
            g = x;
            b = 0.0;
        } else if (hue < 120.0) {
            r = x;
            g = chroma;
            b = 0.0;
        } else if (hue < 180.0) {
            r = 0.0;
            g = chroma;
            b = x;
        } else if (hue < 240.0) {
            r = 0.0;
            g = x;
            b = chroma;
        } else if (hue < 300.0) {
            r = x;
            g = 0.0;
            b = chroma;
        } else {
            r = chroma;
            g = 0.0;
            b = x;
        }
        int red = (int) Math.round((r + m) * 255.0);
        int green = (int) Math.round((g + m) * 255.0);
        int blue = (int) Math.round((b + m) * 255.0);
        int a = Math.max(0, Math.min(255, alpha));
        return a << 24 | red << 16 | green << 8 | blue;
    }

    /**
     * @param argb  the packed colour
     * @param alpha the new alpha, {@code 0..255}
     * @return the colour with that alpha
     */
    static int withAlpha(int argb, int alpha) {
        return Math.max(0, Math.min(255, alpha)) << 24 | (argb & 0x00FFFFFF);
    }
}
