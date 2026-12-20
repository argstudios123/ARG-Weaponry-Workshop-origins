package com.arg_studios.arg_weaponry.attachment.client.aiming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.weapon.aiming.ScopeZoomEasing;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The level-to-level transition state machine and the sensitivity composition.
 *
 * <p>The continuity case is the guard against the whole feature feeling wrong: the multiplier must cross the ADS
 * completion, level-transition and release boundaries without a snap. The remaining cases pin the retarget/disable
 * semantics that are easy to get subtly wrong.</p>
 */
class ScopeZoomTransitionTest {

    private static final long MS = 1_000_000L;

    private static final long START = 1_000_000_000L;

    @Test
    void composeAimMultiplierIsTheFourBranchStateMachine() {
        assertEquals(1.0D, ScopeZoomTransition.composeAimMultiplier(0.0D, 0.2D), 1.0E-12D);
        assertEquals(0.2D, ScopeZoomTransition.composeAimMultiplier(1.0D, 0.2D), 1.0E-12D);
        assertEquals(0.6D, ScopeZoomTransition.composeAimMultiplier(0.5D, 0.2D), 1.0E-12D);
        assertEquals(1.0D, ScopeZoomTransition.composeAimMultiplier(0.5D, 1.0D), 1.0E-12D);
        assertEquals(1.0D, ScopeZoomTransition.composeAimMultiplier(0.0D, 0.8D), 1.0E-12D);
        assertEquals(0.2D, ScopeZoomTransition.composeAimMultiplier(1.0D, 0.2D), 1.0E-12D);
        assertEquals(1.0D, ScopeZoomTransition.composeAimMultiplier(-0.5D, 0.2D), 1.0E-12D);
        assertEquals(0.2D, ScopeZoomTransition.composeAimMultiplier(1.5D, 0.2D), 1.0E-12D);
    }

    @Test
    void adsRampComposesWithLevelTransition() {
        AimingFeature feature = cubic();
        ScopeZoomTransition transition = new ScopeZoomTransition();
        long start = START;
        transition.begin(feature, 0, 4.0D, start);

        double previous = Double.NaN;
        for (int step = 0; step <= 1000; step++) {
            double ads = step / 1000.0D;
            double composed = ScopeZoomTransition.composeAimMultiplier(ads, transition.currentMultiplier(start));
            if (step > 0) {
                assertTrue(Math.abs(composed - previous) < 1.0E-2D, "ADS ramp is smooth at step " + step);
            }
            previous = composed;
        }

        double beforeTransition = ScopeZoomTransition.composeAimMultiplier(1.0D,
                transition.currentMultiplier(start));
        transition.retarget(feature, 1, 6.0D, start);
        double afterTransition = ScopeZoomTransition.composeAimMultiplier(1.0D,
                transition.currentMultiplier(start));
        assertEquals(beforeTransition, afterTransition, 1.0E-9D,
                "the level transition starts exactly at the value the ADS ramp finished on");

        previous = afterTransition;
        for (int step = 0; step <= 1000; step++) {
            long now = start + Math.round(step * 220.0D * MS / 1000.0D);
            double composed = ScopeZoomTransition.composeAimMultiplier(1.0D,
                    transition.currentMultiplier(now));
            if (step > 0) {
                assertTrue(Math.abs(composed - previous) < 1.0E-2D, "level transition is smooth at step " + step);
            }
            previous = composed;
        }

        long end = start + 220L * MS;
        double beforeRelease = ScopeZoomTransition.composeAimMultiplier(1.0D,
                transition.currentMultiplier(end));
        transition.disable(end);
        double afterRelease = ScopeZoomTransition.composeAimMultiplier(1.0D,
                transition.currentMultiplier(end));
        assertEquals(beforeRelease, afterRelease, 1.0E-9D, "disable freezes at the current value");

        previous = afterRelease;
        for (int step = 1; step <= 1000; step++) {
            double ads = 1.0D - step / 1000.0D;
            double composed = ScopeZoomTransition.composeAimMultiplier(ads,
                    transition.currentMultiplier(end));
            assertTrue(Math.abs(composed - previous) < 1.0E-2D, "ADS release is smooth at step " + step);
            previous = composed;
        }
        assertEquals(1.0D, previous, 1.0E-9D);
    }

    @Test
    void retargetStartsFromTheCurrentValueNotThePreviousStartValue() {
        AimingFeature feature = cubic();
        ScopeZoomTransition transition = new ScopeZoomTransition();
        long start = START;
        transition.begin(feature, 0, 4.0D, start);
        transition.retarget(feature, 1, 6.0D, start);

        long mid = start + 100L * MS;
        double before = transition.currentMultiplier(mid);
        assertTrue(before > 0.2D && before < 0.5D, "the transition is mid-flight: " + before);

        transition.retarget(feature, 2, 8.0D, mid);
        assertEquals(before, transition.currentMultiplier(mid), 1.0E-9D,
                "retarget starts from the current interpolated value");

        long end = mid + 220L * MS;
        assertEquals(0.8D, transition.currentMultiplier(end), 1.0E-9D);
        assertEquals(8.0D, transition.currentZoom(end), 1.0E-9D);
    }

    private static AimingFeature cubic() {
        return feature(List.of(4.0D, 6.0D, 8.0D), List.of(0.5D, 0.2D, 0.8D), 220,
                ScopeZoomEasing.CUBIC_IN, ScopeZoomEasing.CUBIC_OUT, true);
    }

    private static AimingFeature feature(List<Double> zooms, List<Double> multipliers, int durationMs,
                                         ScopeZoomEasing in, ScopeZoomEasing out, boolean interpolate) {
        return new AimingFeature(zooms, multipliers, AimingFeature.InputMode.SCROLL, durationMs, in, out, interpolate,
                new JsonObject());
    }

    @Test
    void disableFreezesFromTheCurrentInterpolatedValue() {
        AimingFeature feature = cubic();
        ScopeZoomTransition transition = new ScopeZoomTransition();
        long start = START;
        transition.begin(feature, 0, 4.0D, start);
        transition.retarget(feature, 1, 6.0D, start);

        long mid = start + 100L * MS;
        double interpolated = transition.currentMultiplier(mid);
        assertNotEquals(0.5D, interpolated, 1.0E-6D, "it is not the start value");
        assertNotEquals(0.2D, interpolated, 1.0E-6D, "it is not the target value");

        transition.disable(mid);
        double frozen = transition.currentMultiplier(mid);
        assertEquals(interpolated, frozen, 1.0E-9D, "disable freezes what was on screen");
        assertNotEquals(0.5D, frozen, 1.0E-6D);
        assertNotEquals(0.2D, frozen, 1.0E-6D);

        assertEquals(frozen, transition.currentMultiplier(mid + 1_000L * MS), 1.0E-9D,
                "the frozen value does not drift toward the target");
    }

    @Test
    void disableIsIdempotent() {
        AimingFeature feature = cubic();
        ScopeZoomTransition transition = new ScopeZoomTransition();
        long start = START;
        transition.begin(feature, 0, 4.0D, start);
        transition.retarget(feature, 1, 6.0D, start);
        long mid = start + 100L * MS;

        transition.disable(mid);
        double first = transition.currentMultiplier(mid + 1_000L * MS);
        transition.disable(mid);
        double second = transition.currentMultiplier(mid + 1_000L * MS);
        assertEquals(first, second, 1.0E-9D);
    }

    @Test
    void retargetWithNoChangeDoesNotStartATransition() {
        AimingFeature feature = cubic();
        ScopeZoomTransition transition = new ScopeZoomTransition();
        long start = START;
        transition.begin(feature, 0, 4.0D, start);
        double zoom = transition.currentZoom(start);
        double multiplier = transition.currentMultiplier(start);

        transition.retarget(feature, 0, zoom, start);

        assertFalse(transition.isTransitioning());
        assertEquals(multiplier, transition.currentMultiplier(start + MS), 1.0E-9D);
        assertEquals(zoom, transition.currentZoom(start + MS), 1.0E-9D);
    }

    @Test
    void resumeFromAFrozenReleaseIsContinuousAndSettlesOnTheSelectedMultiplier() {
        AimingFeature feature = feature(List.of(4.0D, 6.0D), List.of(0.5D, 0.17D), 220,
                ScopeZoomEasing.LINEAR, ScopeZoomEasing.LINEAR, true);
        ScopeZoomTransition transition = new ScopeZoomTransition();
        long start = START;
        transition.begin(feature, 0, 4.0D, start);
        transition.retarget(feature, 1, 6.0D, start);

        long mid = start + 100L * MS;
        assertEquals(0.35D, transition.currentMultiplier(mid), 1.0E-9D);
        transition.disable(mid);
        assertEquals(0.35D, transition.currentMultiplier(mid), 1.0E-9D);

        transition.resume(feature, 0, 0.5D, 0.4F, mid);
        assertEquals(0.35D, transition.currentMultiplier(mid), 1.0E-9D,
                "resume is continuous at the instant it starts");

        double previous = transition.currentMultiplier(mid);
        for (int step = 1; step <= 1000; step++) {
            long now = mid + Math.round(step * 220.0D * MS / 1000.0D);
            double value = transition.currentMultiplier(now);
            assertTrue(Math.abs(value - previous) < 1.0E-2D, "resume eases smoothly at step " + step);
            previous = value;
        }
        assertEquals(0.5D, transition.currentMultiplier(mid + 220L * MS), 1.0E-9D);
    }


    @Test
    void backOutClampsZoomButNotSensitivity() {
        AimingFeature feature = feature(List.of(4.0D, 6.0D), List.of(0.2D, 0.5D), 220,
                ScopeZoomEasing.BACK_OUT, ScopeZoomEasing.BACK_OUT, true);
        ScopeZoomTransition transition = new ScopeZoomTransition();
        long start = START;
        transition.begin(feature, 0, 4.0D, start);
        transition.retarget(feature, 1, 6.0D, start);

        double maxZoom = 0.0D;
        double maxMultiplier = 0.0D;
        for (int step = 0; step <= 1000; step++) {
            long now = start + Math.round(step * 220.0D * MS / 1000.0D);
            double zoom = transition.currentZoom(now);
            double multiplier = transition.currentMultiplier(now);
            assertTrue(zoom <= 6.0D + 1.0E-9D, "zoom never overshoots the adjacent level");
            assertTrue(zoom >= 4.0D - 1.0E-9D);
            assertTrue(multiplier >= 0.05D && multiplier <= 2.0D);
            maxZoom = Math.max(maxZoom, zoom);
            maxMultiplier = Math.max(maxMultiplier, multiplier);
        }
        assertEquals(6.0D, maxZoom, 1.0E-9D, "the clamp makes the overshoot invisible in the zoom");
        assertTrue(maxMultiplier > 0.5D + 1.0E-6D, "the multiplier keeps the documented back_out overshoot");
    }

    @Test
    void currentZoomMarksTheTransitionInactiveAtCompletion() {
        AimingFeature feature = cubic();
        ScopeZoomTransition transition = new ScopeZoomTransition();
        long start = START;
        transition.begin(feature, 0, 4.0D, start);
        transition.retarget(feature, 1, 6.0D, start);
        long longAfter = start + 220L * MS + 1_000L * MS;

        assertEquals(6.0D, transition.currentZoom(longAfter), 1.0E-9D);
        assertFalse(transition.isTransitioning());
        assertEquals(6.0D, transition.currentZoom(longAfter), 1.0E-9D);
        assertEquals(0.2D, transition.currentMultiplier(longAfter), 1.0E-9D);
    }

    @Test
    void withoutSensitivityInterpolationTheLevelStepUsesTheTargetMultiplier() {
        AimingFeature feature = feature(List.of(4.0D, 6.0D), List.of(0.5D, 0.2D), 220,
                ScopeZoomEasing.LINEAR, ScopeZoomEasing.LINEAR, false);
        ScopeZoomTransition transition = new ScopeZoomTransition();
        long start = START;
        transition.begin(feature, 0, 4.0D, start);
        transition.retarget(feature, 1, 6.0D, start);

        long mid = start + 100L * MS;
        assertEquals(0.2D, transition.currentMultiplier(mid), 1.0E-9D,
                "the level step uses the target immediately when interpolation is off");
        assertTrue(transition.currentZoom(mid) > 4.0D && transition.currentZoom(mid) < 6.0D,
                "the zoom still eases");
    }

}
