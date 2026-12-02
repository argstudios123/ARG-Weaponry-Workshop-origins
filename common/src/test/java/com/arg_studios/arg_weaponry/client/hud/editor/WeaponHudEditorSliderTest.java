package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The slider's value mapping: a stable track, a preserved grab offset, whole-step quantisation and clean clamping.
 *
 * <p>The mapping is static on purpose, so the behaviour that made the stroke-thickness slider jump can be asserted
 * without a game.</p>
 */
class WeaponHudEditorSliderTest {

    /** A 121 pixel track has 120 pixels of travel, which makes one pixel exactly 1/120 of the span. */
    private static final int LEFT = 100;
    private static final int LENGTH = 121;
    private static final double MIN = 0.25;
    private static final double MAX = 8.0;
    private static final double STEP = 0.25;

    @Test
    void grabbingTheHandleKeepsItsOffsetInsteadOfJumpingToTheCursor() {
        int handle = WeaponHudEditorSliderMath.handleX(2.0, LEFT, LENGTH, MIN, MAX);
        double grabOffset = 4.0;
        assertEquals(WeaponHudEditorSliderMath.valueAt(handle, 0.0, LEFT, LENGTH, MIN, MAX, STEP),
                WeaponHudEditorSliderMath.valueAt(handle + grabOffset, grabOffset, LEFT, LENGTH, MIN, MAX, STEP),
                1.0E-9, "the same grab point must produce the same value, not snap the handle to the cursor");
    }

    @Test
    void theHandleSitsUnderItsValueAndRoundTrips() {
        for (double value = MIN; value <= MAX + 1.0E-9; value += STEP) {
            int handle = WeaponHudEditorSliderMath.handleX(value, LEFT, LENGTH, MIN, MAX);
            double mapped = WeaponHudEditorSliderMath.valueAt(handle, 0.0, LEFT, LENGTH, MIN, MAX, STEP);
            assertEquals(value, mapped, STEP + 1.0E-9, "value " + value + " must survive the round trip");
        }
    }

    @Test
    void draggingIsMonotonicAndNeverJumpsMoreThanOneStep() {
        double previous = WeaponHudEditorSliderMath.valueAt(LEFT, 0.0, LEFT, LENGTH, MIN, MAX, STEP);
        for (int x = LEFT; x <= LEFT + LENGTH; x++) {
            double current = WeaponHudEditorSliderMath.valueAt(x, 0.0, LEFT, LENGTH, MIN, MAX, STEP);
            assertTrue(current >= previous - 1.0E-9, "dragging right never lowers the value at x=" + x);
            assertTrue(current - previous <= STEP + 1.0E-9, "a one pixel drag moves at most one step at x=" + x);
            previous = current;
        }
        assertEquals(MAX, previous, 1.0E-9, "the right end reaches the maximum");
    }

    @Test
    void valuesAreClampedAndQuantised() {
        assertEquals(MIN, WeaponHudEditorSliderMath.valueAt(LEFT - 500, 0.0, LEFT, LENGTH, MIN, MAX, STEP), 1.0E-9);
        assertEquals(MAX, WeaponHudEditorSliderMath.valueAt(LEFT + LENGTH + 500, 0.0, LEFT, LENGTH, MIN, MAX, STEP),
                1.0E-9);
        for (double offset = 0; offset <= LENGTH; offset += 0.5) {
            double value = WeaponHudEditorSliderMath.valueAt(LEFT + offset, 0.0, LEFT, LENGTH, MIN, MAX, STEP);
            double steps = (value - MIN) / STEP;
            assertEquals(Math.rint(steps), steps, 1.0E-6, "every value is a whole step above the minimum");
            assertEquals(Math.round(value * 1000.0) / 1000.0, value, 1.0E-12, "no binary dust is stored");
        }
    }

    @Test
    void anIntegerSliderReachesBothEndsExactly() {
        double low = WeaponHudEditorSliderMath.valueAt(LEFT, 0.0, LEFT, LENGTH, 0.0, 100.0, 1.0);
        double high = WeaponHudEditorSliderMath.valueAt(LEFT + LENGTH, 0.0, LEFT, LENGTH, 0.0, 100.0, 1.0);
        assertEquals(0.0, low, 1.0E-9);
        assertEquals(100.0, high, 1.0E-9);
        double middle = WeaponHudEditorSliderMath.valueAt(LEFT + LENGTH / 2, 0.0, LEFT, LENGTH, 0.0, 100.0, 1.0);
        assertEquals(50.0, middle, 1.0E-9);
    }

    @Test
    void aDegenerateTrackStillProducesAUsableValue() {
        assertEquals(MIN, WeaponHudEditorSliderMath.valueAt(LEFT, 0.0, LEFT, 1, MIN, MAX, STEP), 1.0E-9);
        assertEquals(LEFT, WeaponHudEditorSliderMath.handleX(MIN, LEFT, 1, MIN, MAX));
    }

    @Test
    void wheelSteppingMovesByOneNotchAndStopsAtTheBounds() {
        assertEquals(10.0, WeaponHudEditorSliderMath.step(9.95, 0.05, true, 0.0, 10.0), 1.0E-9,
                "a step past the maximum stops at the maximum");
        assertEquals(0.0, WeaponHudEditorSliderMath.step(0.03, 0.05, false, 0.0, 10.0), 1.0E-9,
                "a step below the minimum stops at the minimum");
        assertEquals(0.15, WeaponHudEditorSliderMath.step(0.1, 0.05, true, 0.0, 100.0), 1.0E-9,
                "the step is rounded, so 0.1 + 0.05 is 0.15 and not 0.15000000000000002");
        assertEquals(99.0, WeaponHudEditorSliderMath.step(100.0, 1.0, false, 0.0, 100.0), 1.0E-9);
    }

    @Test
    void theInertiaSliderQuantisesToFiveHundredths() {
        for (double value = 0.0; value <= 10.0 + 1.0E-9; value += 0.05) {
            int handle = WeaponHudEditorSliderMath.handleX(value, LEFT, LENGTH, 0.0, 10.0);
            double mapped = WeaponHudEditorSliderMath.valueAt(handle, 0.0, LEFT, LENGTH, 0.0, 10.0, 0.05);
            assertEquals(Math.round(value * 1000.0) / 1000.0, mapped, 0.05 + 1.0E-9,
                    "value " + value + " must survive the round trip");
            assertTrue(mapped >= 0.0 && mapped <= 10.0, "the mapped value stays inside the slider's range");
        }
    }

    @Test
    void aPaddingStepperStopsAtItsBounds() {
        // The padding steppers are 0..4096 in whole pixels; both arrows share this arithmetic.
        assertEquals(0.0, WeaponHudEditorSliderMath.step(0.0, 1.0, false, 0.0, 4096.0), 1.0E-9,
                "the decrease arrow cannot go below zero");
        assertEquals(1.0, WeaponHudEditorSliderMath.step(0.0, 1.0, true, 0.0, 4096.0), 1.0E-9);
        assertEquals(4096.0, WeaponHudEditorSliderMath.step(4096.0, 1.0, true, 0.0, 4096.0), 1.0E-9,
                "the increase arrow cannot go past the documented maximum");
        assertEquals(4095.0, WeaponHudEditorSliderMath.step(4096.0, 1.0, false, 0.0, 4096.0), 1.0E-9);
    }
}
