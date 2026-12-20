package com.arg_studios.arg_weaponry.weapon.aiming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The seven easing curves a scope may name in {@code zoom_transition}.
 *
 * <p>The cases pin the exact formulas from the specification, the exact endpoints every curve must reach, the
 * documented back-out overshoot, and the name resolution the parser relies on. They deliberately do not test the
 * transition's travel-segment clamp: that clamp belongs to {@code ScopeZoomTransition}, not to the curve itself.</p>
 */
class ScopeZoomEasingTest {

    @Test
    void everyCurveIsExactAtBothEndsAndClampsItsInput() {
        for (ScopeZoomEasing easing : ScopeZoomEasing.values()) {
            assertEquals(0.0D, easing.evaluate(0.0D), 1.0E-12, easing + " starts at zero");
            assertEquals(1.0D, easing.evaluate(1.0D), 1.0E-12, easing + " ends at one");
            assertEquals(0.0D, easing.evaluate(-1.0D), 1.0E-12, easing + " clamps negative progress");
            assertEquals(1.0D, easing.evaluate(2.0D), 1.0E-12, easing + " clamps progress above one");
            assertEquals(0.0D, easing.evaluate(Double.NaN), 1.0E-12, easing + " treats NaN as no progress");
        }
    }

    @Test
    void linearIsTheIdentity() {
        assertEquals(0.25D, ScopeZoomEasing.LINEAR.evaluate(0.25D), 1.0E-12);
        assertEquals(0.5D, ScopeZoomEasing.LINEAR.evaluate(0.5D), 1.0E-12);
        assertEquals(0.75D, ScopeZoomEasing.LINEAR.evaluate(0.75D), 1.0E-12);
    }

    @Test
    void cubicInAndOutUseTheDocumentedFormulas() {
        assertEquals(0.125D, ScopeZoomEasing.CUBIC_IN.evaluate(0.5D), 1.0E-12);
        assertEquals(0.875D, ScopeZoomEasing.CUBIC_OUT.evaluate(0.5D), 1.0E-12);
        assertEquals(0.5D, ScopeZoomEasing.CUBIC_IN_OUT.evaluate(0.5D), 1.0E-12);
        assertEquals(0.032D, ScopeZoomEasing.CUBIC_IN_OUT.evaluate(0.2D), 1.0E-12);
        assertEquals(0.968D, ScopeZoomEasing.CUBIC_IN_OUT.evaluate(0.8D), 1.0E-12);
    }

    @Test
    void sineInOutAndExpoOutUseTheDocumentedFormulas() {
        assertEquals(0.5D, ScopeZoomEasing.SINE_IN_OUT.evaluate(0.5D), 1.0E-12);
        assertEquals((1.0D - Math.sqrt(0.5D)) / 2.0D, ScopeZoomEasing.SINE_IN_OUT.evaluate(0.25D), 1.0E-12);
        assertEquals(0.96875D, ScopeZoomEasing.EXPO_OUT.evaluate(0.5D), 1.0E-12);
        assertEquals(1.0D - Math.pow(2.0D, -8.0D), ScopeZoomEasing.EXPO_OUT.evaluate(0.8D), 1.0E-12);
    }

    @Test
    void backOutOvershootsSlightlyAndSettlesExactlyOnItsTarget() {
        double atHalf = ScopeZoomEasing.BACK_OUT.evaluate(0.5D);
        double nearEnd = ScopeZoomEasing.BACK_OUT.evaluate(0.8D);

        assertEquals(1.0876975D, atHalf, 1.0E-7, "the documented back-out shape");
        assertTrue(nearEnd > 1.0D, "back_out overshoots above its target before settling");
        assertTrue(nearEnd < 1.1D, "the overshoot stays small");
        assertEquals(1.0D, ScopeZoomEasing.BACK_OUT.evaluate(1.0D), 1.0E-12, "and it settles exactly on the target");
    }

    @Test
    void everyCurveRisesMonotonicallyWhenItHasNoOvershoot() {
        for (ScopeZoomEasing easing : ScopeZoomEasing.values()) {
            if (easing == ScopeZoomEasing.BACK_OUT) {
                continue;
            }
            double previous = -1.0D;
            for (int step = 0; step <= 100; step++) {
                double value = easing.evaluate(step / 100.0D);
                assertTrue(value >= previous - 1.0E-12, easing + " never moves backwards");
                previous = value;
            }
        }
    }

    @Test
    void everyDocumentedNameResolvesRegardlessOfCaseOrSeparators() {
        for (ScopeZoomEasing easing : ScopeZoomEasing.values()) {
            assertEquals(easing, ScopeZoomEasing.lookup(easing.canonicalName()));
            assertEquals(easing, ScopeZoomEasing.lookup(easing.canonicalName().toUpperCase(java.util.Locale.ROOT)));
            assertEquals(easing, ScopeZoomEasing.lookup(" " + easing.canonicalName().replace('_', '-') + " "));
        }
    }

    @Test
    void unknownOrAbsentNamesDoNotResolve() {
        assertNull(ScopeZoomEasing.lookup(null));
        assertNull(ScopeZoomEasing.lookup(""));
        assertNull(ScopeZoomEasing.lookup("   "));
        assertNull(ScopeZoomEasing.lookup("ease_in_cubic"), "the ZoomCurve spelling is a different surface");
        assertNull(ScopeZoomEasing.lookup("spring"));
    }

    @Test
    void parseFallsBackToTheCallersDefault() {
        assertEquals(ScopeZoomEasing.CUBIC_IN, ScopeZoomEasing.parse("cubic_in", ScopeZoomEasing.CUBIC_OUT));
        assertEquals(ScopeZoomEasing.CUBIC_IN, ScopeZoomEasing.parse("not_a_curve", ScopeZoomEasing.CUBIC_IN));
        assertEquals(ScopeZoomEasing.CUBIC_OUT, ScopeZoomEasing.parse(null, ScopeZoomEasing.CUBIC_OUT));
    }

    @Test
    void canonicalNamesAreListedInDeclarationOrder() {
        assertEquals(List.of("linear", "cubic_in", "cubic_out", "cubic_in_out", "sine_in_out", "expo_out", "back_out"),
                ScopeZoomEasing.canonicalNames());
    }
}
