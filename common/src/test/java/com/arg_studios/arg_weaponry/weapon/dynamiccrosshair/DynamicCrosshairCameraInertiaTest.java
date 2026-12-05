package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The camera-relative inertia: the crosshair is displaced opposite to the camera's own rotation and eases back afterwards.
 *
 * <p>The expectations are derived from {@link DynamicCrosshairDefaults} and {@link DynamicCrosshairConfig}, so retuning a
 * constant updates the tests instead of leaving them asserting numbers nobody uses.</p>
 */
class DynamicCrosshairCameraInertiaTest {

    /** A typical 60 frames per second frame time. */
    private static final double FRAME = 1.0D / 60.0D;

    /** The level every effect test uses unless it says otherwise. */
    private static final float STRONG = DynamicCrosshairConfig.MAX_INERTIA;

    @Test
    void turningTheCameraRightDisplacesTheCrosshairLeft() {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        camera.update(FRAME, 0.0D, 0.0D, STRONG);

        for (int frame = 0; frame < 15; frame++) {
            camera.update(FRAME, 10.0D * (frame + 1), 0.0D, STRONG);
        }

        assertTrue(camera.offsetX() < 0.0D, "a right turn must push the crosshair left, but it moved by "
                + camera.offsetX());
        assertEquals(0.0D, camera.offsetY(), 1.0E-9D, "a pure yaw turn must not move the crosshair vertically");
        assertTrue(camera.isDisplaced());
    }

    @Test
    void turningTheCameraLeftDisplacesTheCrosshairRight() {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        camera.update(FRAME, 0.0D, 0.0D, STRONG);

        for (int frame = 0; frame < 15; frame++) {
            camera.update(FRAME, -10.0D * (frame + 1), 0.0D, STRONG);
        }

        assertTrue(camera.offsetX() > 0.0D, "a left turn must push the crosshair right, but it moved by "
                + camera.offsetX());
    }

    @Test
    void lookingUpDisplacesTheCrosshairDown() {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        camera.update(FRAME, 0.0D, 0.0D, STRONG);

        for (int frame = 0; frame < 8; frame++) {
            camera.update(FRAME, 0.0D, -5.0D * (frame + 1), STRONG);
        }

        assertTrue(camera.offsetY() > 0.0D, "looking up must push the crosshair down, but it moved by "
                + camera.offsetY());
        assertEquals(0.0D, camera.offsetX(), 1.0E-9D);
    }

    @Test
    void lookingDownDisplacesTheCrosshairUp() {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        camera.update(FRAME, 0.0D, 0.0D, STRONG);

        for (int frame = 0; frame < 8; frame++) {
            camera.update(FRAME, 0.0D, 5.0D * (frame + 1), STRONG);
        }

        assertTrue(camera.offsetY() < 0.0D, "looking down must push the crosshair up, but it moved by "
                + camera.offsetY());
    }

    @Test
    void theCrosshairReturnsToTheCentreWhenTheCameraStops() {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        camera.update(FRAME, 0.0D, 0.0D, STRONG);
        for (int frame = 0; frame < 15; frame++) {
            camera.update(FRAME, 10.0D * (frame + 1), 0.0D, STRONG);
        }
        double displaced = camera.offsetX();
        assertTrue(Math.abs(displaced) > 0.5D, "the turn must actually displace the crosshair first");

        double previous = displaced;
        for (int frame = 0; frame < 60; frame++) {
            camera.update(FRAME, 150.0D, 0.0D, STRONG);
            assertTrue(Math.abs(camera.offsetX()) <= Math.abs(previous) + 1.0E-12D,
                    "the return must be monotone, without overshooting the centre");
            previous = camera.offsetX();
        }

        assertTrue(Math.abs(previous) < 0.05D, "one second after the turn the crosshair must be back, but it was at "
                + previous);
    }

    @Test
    void crossingTheAngleSeamIsAnOrdinaryTurn() {
        DynamicCrosshairCameraInertia seam = new DynamicCrosshairCameraInertia();
        seam.update(FRAME, 179.0D, 0.0D, STRONG);
        seam.update(FRAME, -179.0D, 0.0D, STRONG);

        DynamicCrosshairCameraInertia small = new DynamicCrosshairCameraInertia();
        small.update(FRAME, 1.0D, 0.0D, STRONG);
        small.update(FRAME, 3.0D, 0.0D, STRONG);

        assertEquals(small.offsetX(), seam.offsetX(), 1.0E-9D,
                "179 to -179 is a two degree right turn, not a 358 degree one");
        assertTrue(seam.offsetX() < 0.0D);

        DynamicCrosshairCameraInertia backwards = new DynamicCrosshairCameraInertia();
        backwards.update(FRAME, -179.0D, 0.0D, STRONG);
        backwards.update(FRAME, 179.0D, 0.0D, STRONG);
        assertEquals(-small.offsetX(), backwards.offsetX(), 1.0E-9D, "the other way across the seam turns left");
    }

    @Test
    void theDisplacementIsClampedToTheLevelAllowance() {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        camera.update(FRAME, 0.0D, 0.0D, STRONG);

        for (int frame = 0; frame < 120; frame++) {
            // 44 degrees per frame is the fastest rotation that still counts as turning, so it saturates the rate.
            camera.update(FRAME, 44.0D * (frame + 1), 44.0D * (frame + 1), STRONG);
            assertTrue(Math.abs(camera.offsetX()) <= DynamicCrosshairDefaults.CAMERA_INERTIA_DISPLACEMENT + 1.0E-9D);
            assertTrue(Math.abs(camera.offsetY()) <= DynamicCrosshairDefaults.CAMERA_INERTIA_DISPLACEMENT + 1.0E-9D);
        }
        assertEquals(-DynamicCrosshairDefaults.CAMERA_INERTIA_DISPLACEMENT, camera.offsetX(), 0.01D,
                "a fast turn uses the whole allowance and no more");
        assertEquals(-DynamicCrosshairDefaults.CAMERA_INERTIA_DISPLACEMENT, camera.offsetY(), 0.01D);
    }

    @Test
    void aDiscontinuityIsNotATurn() {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        camera.update(FRAME, 0.0D, 0.0D, STRONG);
        double before = camera.offsetX();

        // A teleport, a respawn or the first frame of a world jumps far further than any mouse movement could.
        camera.update(FRAME, 170.0D, 40.0D, STRONG);

        assertEquals(before, camera.offsetX(), 1.0E-12D, "a discontinuity must not displace the crosshair");
        assertEquals(0.0D, camera.offsetY(), 1.0E-12D);

        // The new angle is adopted, so the next ordinary turn is measured against it.
        camera.update(FRAME, 174.0D, 40.0D, STRONG);
        assertTrue(camera.offsetX() < 0.0D, "turning after a teleport still works");
    }

    @Test
    void zeroInertiaDisablesTheEffectEntirely() {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        for (int frame = 0; frame < 60; frame++) {
            camera.update(FRAME, 40.0D * frame, 40.0D * frame, DynamicCrosshairDefaults.CAMERA_INERTIA);
        }

        assertEquals(0.0D, camera.offsetX(), 1.0E-12D, "the shipped default must leave the crosshair exactly centred");
        assertEquals(0.0D, camera.offsetY(), 1.0E-12D);
        assertFalse(camera.isDisplaced());
    }

    @Test
    void aHigherLevelDisplacesFurther() {
        double previous = 0.0D;
        for (int level = 1; level <= (int) DynamicCrosshairConfig.MAX_INERTIA; level++) {
            double peak = peakDisplacement(level);
            assertTrue(peak > previous, "level " + level + " must be stronger than level " + (level - 1));
            previous = peak;
        }
        assertEquals(DynamicCrosshairDefaults.CAMERA_INERTIA_DISPLACEMENT, previous, 0.05D,
                "the strongest level uses the documented allowance");
    }

    @Test
    void theEffectIsFrameRateIndependent() {
        double reference = peakDisplacementAt(60, STRONG);
        assertEquals(reference, peakDisplacementAt(20, STRONG), 0.02D);
        assertEquals(reference, peakDisplacementAt(144, STRONG), 0.02D);
        assertEquals(reference, peakDisplacementAt(120, STRONG), 0.02D);
        assertTrue(reference < 0.0D && reference > -DynamicCrosshairDefaults.CAMERA_INERTIA_DISPLACEMENT);
    }

    @Test
    void theFirstFrameOnlySeedsTheAngle() {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();

        camera.update(FRAME, 120.0D, 30.0D, STRONG);

        assertEquals(0.0D, camera.offsetX(), 1.0E-12D, "appearing must not displace the crosshair");
        assertEquals(0.0D, camera.offsetY(), 1.0E-12D);
        assertFalse(camera.isDisplaced());
    }

    @Test
    void resettingCentresTheCrosshairAndForgetsTheAngle() {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        camera.update(FRAME, 0.0D, 0.0D, STRONG);
        for (int frame = 0; frame < 15; frame++) {
            camera.update(FRAME, 10.0D * (frame + 1), 0.0D, STRONG);
        }
        assertTrue(camera.isDisplaced());

        camera.reset();

        assertEquals(0.0D, camera.offsetX(), 1.0E-12D);
        assertEquals(0.0D, camera.offsetY(), 1.0E-12D);
        assertFalse(camera.isDisplaced());

        camera.update(FRAME, 150.0D, 0.0D, STRONG);
        assertEquals(0.0D, camera.offsetX(), 1.0E-12D,
                "the frame after a reset only seeds the angle, so a world change cannot spike the crosshair");
    }

    @Test
    void aStalledOrNonFiniteFrameNeverSpikes() {
        DynamicCrosshairCameraInertia stalled = new DynamicCrosshairCameraInertia();
        stalled.update(FRAME, 0.0D, 0.0D, STRONG);
        stalled.update(5.0D, 20.0D, 0.0D, STRONG);
        assertTrue(Math.abs(stalled.offsetX()) < DynamicCrosshairDefaults.CAMERA_INERTIA_DISPLACEMENT,
                "a clamped frame must not use the whole allowance");

        DynamicCrosshairCameraInertia broken = new DynamicCrosshairCameraInertia();
        broken.update(FRAME, 0.0D, 0.0D, STRONG);
        broken.update(Double.NaN, 20.0D, 0.0D, STRONG);
        broken.update(FRAME, Double.NaN, 0.0D, STRONG);
        broken.update(FRAME, 20.0D, Double.POSITIVE_INFINITY, STRONG);
        assertEquals(0.0D, broken.offsetX(), 1.0E-12D);
        assertEquals(0.0D, broken.offsetY(), 1.0E-12D);
    }

    /** @return the largest displacement a level reaches during a fast right turn */
    private static double peakDisplacement(int level) {
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        camera.update(FRAME, 0.0D, 0.0D, level);
        double peak = 0.0D;
        for (int frame = 0; frame < 30; frame++) {
            camera.update(FRAME, 44.0D * (frame + 1), 0.0D, level);
            peak = Math.max(peak, Math.abs(camera.offsetX()));
        }
        return peak;
    }

    /** @return the largest displacement during the same 90 degree turn at a given frame rate */
    private static double peakDisplacementAt(int framesPerSecond, float inertia) {
        double frame = 1.0D / framesPerSecond;
        DynamicCrosshairCameraInertia camera = new DynamicCrosshairCameraInertia();
        camera.update(frame, 0.0D, 0.0D, inertia);
        int frames = (int) Math.round(0.25D * framesPerSecond);
        double peak = 0.0D;
        for (int index = 0; index < frames; index++) {
            camera.update(frame, 90.0D * (index + 1) / frames, 0.0D, inertia);
            peak = Math.min(peak, camera.offsetX());
        }
        return peak;
    }
}
