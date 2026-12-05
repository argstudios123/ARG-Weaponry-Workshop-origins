package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The positional inertia of the {@code static_image} mode: one whole picture that lags behind the player's own motion.
 *
 * <p>Every expectation is derived from {@link DynamicCrosshairDefaults} and {@link DynamicCrosshairConfig}, so retuning a
 * constant updates the tests instead of leaving them asserting numbers nobody uses.</p>
 */
class DynamicCrosshairDriftTest {

    /** A typical 60 frames per second frame time. */
    private static final double FRAME = 1.0D / 60.0D;

    /** The walking speed the drift is measured against, in blocks per tick. */
    private static final double WALK = DynamicCrosshairDefaults.WALK_SPEED;

    @Test
    void aStationaryPlayerLeavesTheImageExactlyCentred() {
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();

        for (int frame = 0; frame < 120; frame++) {
            drift.update(FRAME, 0.0D, 0.0D, DynamicCrosshairConfig.MAX_INERTIA);
        }

        assertEquals(0.0D, drift.offsetX(), 1.0E-12D);
        assertEquals(0.0D, drift.offsetY(), 1.0E-12D);
        assertFalse(drift.isMoving());
    }

    @Test
    void strafingRightDriftsTheImageLeft() {
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();

        for (int frame = 0; frame < 180; frame++) {
            drift.update(FRAME, WALK, 0.0D, DynamicCrosshairConfig.MAX_INERTIA);
        }

        assertTrue(drift.offsetX() < 0.0D, "the image must lag opposite the motion, but it moved by " + drift.offsetX());
        assertEquals(0.0D, drift.offsetY(), 1.0E-9D, "a pure strafe must not move the image vertically");
    }

    @Test
    void walkingForwardDriftsTheImageDown() {
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();

        for (int frame = 0; frame < 180; frame++) {
            drift.update(FRAME, 0.0D, WALK, DynamicCrosshairConfig.MAX_INERTIA);
        }

        assertTrue(drift.offsetY() > 0.0D, "the image must lag behind the walk, but it moved by " + drift.offsetY());
        assertEquals(0.0D, drift.offsetX(), 1.0E-9D);
    }

    @Test
    void theDriftNeverExceedsTheDocumentedDistance() {
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();

        for (int frame = 0; frame < 600; frame++) {
            drift.update(FRAME, WALK * 20.0D, -WALK * 20.0D, DynamicCrosshairConfig.MAX_INERTIA);
            assertTrue(Math.abs(drift.offsetX()) <= DynamicCrosshairDefaults.STATIC_DRIFT_PIXELS + 1.0E-9D);
            assertTrue(Math.abs(drift.offsetY()) <= DynamicCrosshairDefaults.STATIC_DRIFT_PIXELS + 1.0E-9D);
        }
        assertEquals(DynamicCrosshairDefaults.STATIC_DRIFT_PIXELS, Math.abs(drift.offsetX()), 0.01D,
                "a sprinting player reaches the documented distance and no further");
    }

    @Test
    void zeroInertiaKeepsTheStaticImageCompletelyStill() {
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();

        for (int frame = 0; frame < 120; frame++) {
            drift.update(FRAME, WALK, WALK, DynamicCrosshairDefaults.STATIC_INERTIA);
        }

        assertEquals(0.0D, drift.offsetX(), 1.0E-12D, "the shipped default must not move an existing static crosshair");
        assertEquals(0.0D, drift.offsetY(), 1.0E-12D);
    }

    @Test
    void aHigherInertiaDriftsFurtherAndTakesLongerToGetThere() {
        assertEquals(DynamicCrosshairDefaults.STATIC_DRIFT_PIXELS * 2.0D / DynamicCrosshairConfig.MAX_INERTIA,
                reachAfter(2.0D, 180), 0.02D, "half the weight drifts a proportional distance");
        assertEquals(DynamicCrosshairDefaults.STATIC_DRIFT_PIXELS, reachAfter(5.0D, 240), 0.02D);

        assertTrue(framesToReach(5.0D, 0.9D) > framesToReach(2.0D, 0.9D),
                "a heavier image must approach its own offset more slowly");
    }

    @Test
    void theDriftIsFrameRateIndependent() {
        double reference = driftAfter(60, 0.5D);
        assertEquals(reference, driftAfter(20, 0.5D), 1.0E-9D);
        assertEquals(reference, driftAfter(144, 0.5D), 1.0E-9D);
        assertTrue(reference < 0.0D, "the drift must actually have happened for the comparison to mean anything");
    }

    @Test
    void aStalledFrameNeverJumpsTheImage() {
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();

        drift.update(5.0D, WALK, 0.0D, DynamicCrosshairConfig.MAX_INERTIA);
        double settled = reachAfter(DynamicCrosshairConfig.MAX_INERTIA, 600);

        assertTrue(Math.abs(drift.offsetX()) < settled,
                "a long frame must be clamped, not snapped to the target");
    }

    @Test
    void aNonFiniteFrameFreezesTheDrift() {
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();
        for (int frame = 0; frame < 60; frame++) {
            drift.update(FRAME, WALK, 0.0D, DynamicCrosshairConfig.MAX_INERTIA);
        }
        double before = drift.offsetX();

        drift.update(Double.NaN, 0.0D, 0.0D, 0.0F);
        drift.update(Double.POSITIVE_INFINITY, 0.0D, 0.0D, 0.0F);

        assertEquals(before, drift.offsetX(), 1.0E-12D);
    }

    @Test
    void resettingCentresTheImageAgain() {
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();
        for (int frame = 0; frame < 60; frame++) {
            drift.update(FRAME, WALK, WALK, DynamicCrosshairConfig.MAX_INERTIA);
        }
        assertTrue(drift.isMoving());

        drift.reset();

        assertEquals(0.0D, drift.offsetX(), 1.0E-12D);
        assertEquals(0.0D, drift.offsetY(), 1.0E-12D);
        assertFalse(drift.isMoving());
    }

    /** @return the horizontal offset after strafing for a while at a given inertia */
    private static double reachAfter(double inertia, int frames) {
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();
        for (int frame = 0; frame < frames; frame++) {
            drift.update(FRAME, WALK, 0.0D, (float) inertia);
        }
        return Math.abs(drift.offsetX());
    }

    /** @return how many frames a given inertia needs to cover a fraction of its own offset */
    private static int framesToReach(double inertia, double fraction) {
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();
        double goal = fraction * DynamicCrosshairDefaults.STATIC_DRIFT_PIXELS * inertia / DynamicCrosshairConfig.MAX_INERTIA;
        for (int frame = 0; frame < 600; frame++) {
            drift.update(FRAME, WALK, 0.0D, (float) inertia);
            if (Math.abs(drift.offsetX()) >= goal) {
                return frame + 1;
            }
        }
        return 600;
    }

    /** @return the horizontal offset after strafing for a given time at a given frame rate */
    private static double driftAfter(int framesPerSecond, double seconds) {
        double frame = 1.0D / framesPerSecond;
        DynamicCrosshairDrift drift = new DynamicCrosshairDrift();
        int frames = (int) Math.round(seconds / frame);
        for (int index = 0; index < frames; index++) {
            drift.update(frame, WALK, 0.0D, DynamicCrosshairConfig.MAX_INERTIA);
        }
        return drift.offsetX();
    }
}
