package com.arg_studios.arg_weaponry.weapon.aiming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The zoom convention: {@code aiming_zoom} is a magnification factor, so higher values zoom further in, and the camera's
 * field-of-view multiplier is its reciprocal.
 */
class AimZoomTest {

    @Test
    void oneIsTheNeutralFactor() {
        assertEquals(1.0, AimZoom.DEFAULT_ZOOM, 1.0E-9);
        assertEquals(1.0, AimZoom.MIN_ZOOM, 1.0E-9);
        assertEquals(1.0, AimZoom.fovMultiplier(AimZoom.DEFAULT_ZOOM), 1.0E-9,
                "a weapon without zoom leaves the field of view untouched");
    }

    @Test
    void aHigherFactorZoomsFurtherIn() {
        double twoTimes = AimZoom.fovMultiplier(2.0);
        double fourTimes = AimZoom.fovMultiplier(4.0);
        double tenTimes = AimZoom.fovMultiplier(10.0);

        assertEquals(0.5, twoTimes, 1.0E-9);
        assertEquals(0.25, fourTimes, 1.0E-9);
        assertEquals(0.1, tenTimes, 1.0E-9);
        assertTrue(twoTimes > fourTimes && fourTimes > tenTimes,
                "a stronger magnification must produce a narrower field of view");
    }

    @Test
    void theValidRangeStartsAtNoZoom() {
        assertTrue(AimZoom.isValid(1.0));
        assertTrue(AimZoom.isValid(1.25));
        assertTrue(AimZoom.isValid(AimZoom.MAX_ZOOM));
        assertFalse(AimZoom.isValid(0.8), "a factor below 1 would widen the view instead of zooming");
        assertFalse(AimZoom.isValid(0.0));
        assertFalse(AimZoom.isValid(-2.0));
        assertFalse(AimZoom.isValid(Double.NaN));
        assertFalse(AimZoom.isValid(Double.POSITIVE_INFINITY));
        assertFalse(AimZoom.isValid(AimZoom.MAX_ZOOM + 1.0));
    }

    @Test
    void sanitisingClampsIntoTheSupportedRange() {
        assertEquals(1.0, AimZoom.sanitise(0.5), 1.0E-9);
        assertEquals(1.0, AimZoom.sanitise(0.0), 1.0E-9);
        assertEquals(1.0, AimZoom.sanitise(Double.NaN), 1.0E-9);
        assertEquals(AimZoom.MAX_ZOOM, AimZoom.sanitise(500.0), 1.0E-9);
        assertEquals(2.0, AimZoom.sanitise(2.0), 1.0E-9);
        assertEquals(1.0, AimZoom.fovMultiplier(0.5), 1.0E-9,
                "an out-of-range factor is sanitised before it reaches the camera");
    }

    @Test
    void anInvalidFactorIsExplained() {
        assertNull(AimZoom.describeProblem(2.0));
        assertNotNull(AimZoom.describeProblem(0.5));
        assertNotNull(AimZoom.describeProblem(AimZoom.MAX_ZOOM + 1.0));
        assertNotNull(AimZoom.describeProblem(Double.NaN));
        assertTrue(AimZoom.describeProblem(0.5).contains("magnification"),
                "the diagnostic names the convention the value is read with");
    }
}
