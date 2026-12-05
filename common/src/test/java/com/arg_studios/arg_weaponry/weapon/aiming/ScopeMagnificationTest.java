package com.arg_studios.arg_weaponry.weapon.aiming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The magnification a scope adds to the camera.
 *
 * <p>The numbers are the acceptance criteria of an optic: {@code 1x} must leave the game's field of view untouched,
 * {@code 4x} and {@code 8x} must magnify exactly by their factor in the tangent of the half angle, the aim transition must
 * pass through every step between them without overshooting, and a broken configuration must never produce a broken
 * projection.</p>
 */
class ScopeMagnificationTest {

    /** A realistic vanilla field of view in degrees. */
    private static final double BASE_FOV = 70.0D;

    @Test
    void oneTimesMagnificationLeavesTheFieldOfViewAlone() {
        assertEquals(BASE_FOV, AimZoom.magnifiedFov(BASE_FOV, 1.0D), 1.0E-9);
        assertEquals(BASE_FOV, AimZoom.magnifiedFov(BASE_FOV, 0.5D), 1.0E-9,
                "a factor below 1 would widen the view, so it is clamped to no magnification");
        assertEquals(BASE_FOV, AimZoom.magnifiedFov(BASE_FOV, Double.NaN), 1.0E-9);
    }

    @Test
    void fourTimesMagnificationFollowsTheTangentRelation() {
        double expected = Math.toDegrees(2.0D * Math.atan(Math.tan(Math.toRadians(BASE_FOV) * 0.5D) / 4.0D));

        assertEquals(expected, AimZoom.magnifiedFov(BASE_FOV, 4.0D), 1.0E-9);
        assertTrue(expected < 20.0D, "four times magnification of a 70 degree view is a narrow view");
        assertEquals(4.0D, AimZoom.magnificationFor(BASE_FOV, expected), 1.0E-9, "the inverse relation agrees");
    }

    @Test
    void eightTimesMagnificationFollowsTheTangentRelation() {
        double expected = Math.toDegrees(2.0D * Math.atan(Math.tan(Math.toRadians(BASE_FOV) * 0.5D) / 8.0D));

        assertEquals(expected, AimZoom.magnifiedFov(BASE_FOV, 8.0D), 1.0E-9);
        assertEquals(8.0D, AimZoom.magnificationFor(BASE_FOV, expected), 1.0E-9);
        assertTrue(AimZoom.magnifiedFov(BASE_FOV, 8.0D) < AimZoom.magnifiedFov(BASE_FOV, 4.0D),
                "a stronger factor narrows the view further");
    }

    @Test
    void theTangentRelationIsNotTheRatioTheCameraUsedToApply() {
        double correct = AimZoom.magnifiedFov(BASE_FOV, 8.0D);

        assertTrue(correct > BASE_FOV / 8.0D,
                "dividing the angle over-magnifies at high factors; the exact relation keeps a wider, correct view");
    }

    @Test
    void theAimTransitionInterpolatesGeometricallyBetweenNoAimAndFullAim() {
        assertEquals(1.0D, AimZoom.interpolateMagnification(8.0D, 0.0F), 1.0E-9, "hip fire adds no magnification");
        assertEquals(8.0D, AimZoom.interpolateMagnification(8.0D, 1.0F), 1.0E-9, "full aim reaches the authored level");
        assertEquals(Math.sqrt(8.0D), AimZoom.interpolateMagnification(8.0D, 0.5F), 1.0E-9,
                "half way is the geometric mean, which is what makes the steps look equal");
        assertEquals(1.0D, AimZoom.interpolateMagnification(8.0D, -1.0F), 1.0E-9);
        assertEquals(8.0D, AimZoom.interpolateMagnification(8.0D, 2.0F), 1.0E-9);
        assertEquals(1.0D, AimZoom.interpolateMagnification(8.0D, Float.NaN), 1.0E-9);
        assertEquals(1.0D, AimZoom.interpolateMagnification(1.0D, 0.5F), 1.0E-9, "a 1x optic never zooms");
    }

    @Test
    void everyStepOfTheTransitionNarrowsTheViewMonotonically() {
        double previous = BASE_FOV;
        for (int step = 0; step <= 20; step++) {
            float progress = step / 20.0F;
            double fov = AimZoom.magnifiedFov(BASE_FOV, AimZoom.interpolateMagnification(8.0D, progress));
            assertTrue(fov <= previous + 1.0E-9, "the transition never widens the view on its way in");
            assertTrue(fov >= AimZoom.magnifiedFov(BASE_FOV, 8.0D) - 1.0E-9, "and never exceeds the target");
            previous = fov;
        }
        assertEquals(AimZoom.magnifiedFov(BASE_FOV, 8.0D), previous, 1.0E-9);
    }

    @Test
    void aBrokenBaseFieldOfViewIsPassedThroughUntouched() {
        assertEquals(0.0, AimZoom.magnifiedFov(0.0D, 4.0D), 0.0);
        assertEquals(-5.0, AimZoom.magnifiedFov(-5.0D, 4.0D), 0.0);
        assertEquals(200.0, AimZoom.magnifiedFov(200.0D, 4.0D), 0.0);
        assertTrue(Double.isNaN(AimZoom.magnifiedFov(Double.NaN, 4.0D)));
        assertEquals(1.0, AimZoom.magnificationFor(BASE_FOV, BASE_FOV + 10.0D), 0.0,
                "a widened view is not a magnification");
    }

    @Test
    void theFactorIsClampedBeforeItIsUsed() {
        double strongest = AimZoom.magnifiedFov(BASE_FOV, 1.0E6D);

        assertEquals(AimZoom.magnifiedFov(BASE_FOV, AimZoom.MAX_ZOOM), strongest, 1.0E-9,
                "the projection can never become narrower than the documented maximum magnification");
    }
}
