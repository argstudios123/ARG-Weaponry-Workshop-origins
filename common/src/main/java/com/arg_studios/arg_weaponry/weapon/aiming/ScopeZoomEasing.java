package com.arg_studios.arg_weaponry.weapon.aiming;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The easing curves a scope may select for its level-to-level {@code zoom_transition}.
 *
 * <p>A curve maps linear progress in {@code [0, 1]} to eased progress. Unlike {@link ZoomCurve}, which is the
 * weapon-authored ADS transition vocabulary, this enum is the scope-authored {@code zoom_transition} vocabulary. The
 * two enums intentionally duplicate the same polynomial math: they are separate JSON surfaces, and unifying them would
 * touch code unrelated to scope zooming. Do not add a third copy for a new feature; extend one of these two instead.</p>
 *
 * <p>{@link #evaluate(double)} clamps its input, so an out-of-range progress value cannot produce an out-of-range value,
 * and every curve returns exactly {@code 0} at {@code 0} and {@code 1} at {@code 1}. {@link #BACK_OUT} deliberately
 * overshoots above {@code 1} just before the end; the scope transition clamps the resulting zoom to the travel segment so
 * that overshoot never visibly passes the adjacent magnification level.</p>
 */
public enum ScopeZoomEasing {

    /** No easing. */
    LINEAR("linear"),

    /** Cubic ease in: {@code t^3}. */
    CUBIC_IN("cubic_in"),

    /** Cubic ease out: {@code 1 - (1 - t)^3}. */
    CUBIC_OUT("cubic_out"),

    /** Cubic ease in and out. */
    CUBIC_IN_OUT("cubic_in_out"),

    /** Sine ease in and out: {@code -(cos(pi * t) - 1) / 2}. */
    SINE_IN_OUT("sine_in_out"),

    /** Exponential ease out: {@code 1 - 2^(-10t)}. */
    EXPO_OUT("expo_out"),

    /** Back ease out, with the documented slight overshoot. */
    BACK_OUT("back_out");

    /** The first back-out constant, as documented by the specification. */
    private static final double BACK_C1 = 1.70158D;

    /** The second back-out constant, {@code c1 + 1}. */
    private static final double BACK_C3 = BACK_C1 + 1.0D;

    private final String canonicalName;

    ScopeZoomEasing(String canonicalName) {
        this.canonicalName = canonicalName;
    }

    /** @return the name a scope writes for this curve. */
    public String canonicalName() {
        return canonicalName;
    }

    /**
     * @param progress linear progress, may be any double
     * @return the eased progress; exact at {@code 0} and {@code 1}, otherwise the curve's own value
     */
    public double evaluate(double progress) {
        double t = Double.isFinite(progress) ? Math.max(0.0, Math.min(1.0, progress)) : 0.0;
        // Pin the ends so a closed form that lands one ulp short cannot leave a scope a hair away from its target.
        if (t <= 0.0) {
            return 0.0;
        }
        if (t >= 1.0) {
            return 1.0;
        }
        return switch (this) {
            case LINEAR -> t;
            case CUBIC_IN -> t * t * t;
            case CUBIC_OUT -> 1.0 - Math.pow(1.0 - t, 3.0);
            case CUBIC_IN_OUT -> t < 0.5 ? 4.0 * t * t * t : 1.0 - Math.pow(-2.0 * t + 2.0, 3.0) / 2.0;
            case SINE_IN_OUT -> -(Math.cos(Math.PI * t) - 1.0) / 2.0;
            case EXPO_OUT -> t == 1.0 ? 1.0 : 1.0 - Math.pow(2.0, -10.0 * t);
            case BACK_OUT -> 1.0 + BACK_C3 * Math.pow(t - 1.0, 3.0) + BACK_C1 * Math.pow(t - 1.0, 2.0);
        };
    }

    /**
     * Resolves a configured curve name.
     *
     * @param raw the value from the scope definition, may be {@code null}
     * @return the matching curve, or {@code null} when the name is not one of the documented ones
     */
    public static ScopeZoomEasing lookup(String raw) {
        String normalised = normalise(raw);
        if (normalised.isEmpty()) {
            return null;
        }
        for (ScopeZoomEasing easing : values()) {
            if (normalise(easing.canonicalName).equals(normalised)) {
                return easing;
            }
        }
        return null;
    }

    /**
     * Resolves a configured curve name, falling back when it is absent or unknown.
     *
     * @param raw      the value from the scope definition, may be {@code null}
     * @param fallback the curve to use when {@code raw} does not name one
     * @return the matching curve, or {@code fallback}
     */
    public static ScopeZoomEasing parse(String raw, ScopeZoomEasing fallback) {
        ScopeZoomEasing known = lookup(raw);
        return known == null ? fallback : known;
    }

    /**
     * Normalises a curve name so whitespace, capitalisation and separator style cannot change its meaning.
     *
     * @param raw a configured name, may be {@code null}
     * @return the normalised name, never {@code null}, empty when there was nothing to normalise
     */
    public static String normalise(String raw) {
        if (raw == null) {
            return "";
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        StringBuilder normalised = new StringBuilder(lower.length());
        for (int index = 0; index < lower.length(); index++) {
            char character = lower.charAt(index);
            if (Character.isLetterOrDigit(character)) {
                normalised.append(character);
            }
        }
        return normalised.toString();
    }

    /** @return every canonical name, in declaration order, for diagnostics. */
    public static List<String> canonicalNames() {
        List<String> names = new ArrayList<>(values().length);
        for (ScopeZoomEasing easing : values()) {
            names.add(easing.canonicalName);
        }
        return List.copyOf(names);
    }
}
