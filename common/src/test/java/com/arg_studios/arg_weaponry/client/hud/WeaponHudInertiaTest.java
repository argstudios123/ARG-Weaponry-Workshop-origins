package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The {@code inertia} effect, driven by camera rotation the way the renderer drives it.
 *
 * <p>These are the assertions that would have caught the original problem: with the effect wired to the anchor instead of to the
 * camera, every one of them produces zero displacement no matter how the player turns. Here a turn must move the HUD, the
 * displacement must point away from the turn, it must ease back to the anchor when the camera stops, and the same turn must
 * produce the same result at 30 and at 240 fps.</p>
 */
class WeaponHudInertiaTest {

    private static final double SHIPPED_STRENGTH = 0.3;
    private static final double FRAME = 1.0 / 60.0;

    @Test
    void theFirstFrameNeverJumps() {
        WeaponHudInertia inertia = new WeaponHudInertia();

        WeaponHudInertia.Offset offset = inertia.update(137.0, -12.0, 1.0, FRAME);

        assertEquals(0, offset.x(), "there is no previous rotation to compare with, so nothing moves yet");
        assertEquals(0, offset.y());
    }

    @Test
    void zeroStrengthNeverMovesTheHud() {
        WeaponHudInertia inertia = new WeaponHudInertia();
        inertia.update(0.0, 0.0, 0.0, FRAME);

        for (int frame = 1; frame <= 120; frame++) {
            WeaponHudInertia.Offset offset = inertia.update(frame * 1.5, frame * 0.5, 0.0, FRAME);
            assertEquals(0, offset.x());
            assertEquals(0, offset.y());
        }
    }

    @Test
    void turningRightMovesTheHudLeftAndTurningLeftMovesItRight() {
        WeaponHudInertia right = new WeaponHudInertia();
        right.update(0.0, 0.0, SHIPPED_STRENGTH, FRAME);
        WeaponHudInertia.Offset whileTurningRight = turn(right, 1.5, 0.0, 6, SHIPPED_STRENGTH);
        assertTrue(whileTurningRight.x() < 0, "the HUD trails behind a right turn: " + whileTurningRight.x());

        WeaponHudInertia left = new WeaponHudInertia();
        left.update(0.0, 0.0, SHIPPED_STRENGTH, FRAME);
        WeaponHudInertia.Offset whileTurningLeft = turn(left, -1.5, 0.0, 6, SHIPPED_STRENGTH);
        assertTrue(whileTurningLeft.x() > 0, "and behind a left turn: " + whileTurningLeft.x());
    }

    @Test
    void lookingUpAndDownMovesTheHudTheOtherWay() {
        WeaponHudInertia lookingUp = new WeaponHudInertia();
        lookingUp.update(0.0, 0.0, SHIPPED_STRENGTH, FRAME);
        WeaponHudInertia.Offset up = turn(lookingUp, 0.0, -1.5, 6, SHIPPED_STRENGTH);
        assertTrue(up.y() > 0, "a negative pitch is looking up, so the HUD drops: " + up.y());

        WeaponHudInertia lookingDown = new WeaponHudInertia();
        lookingDown.update(0.0, 0.0, SHIPPED_STRENGTH, FRAME);
        WeaponHudInertia.Offset down = turn(lookingDown, 0.0, 1.5, 6, SHIPPED_STRENGTH);
        assertTrue(down.y() < 0, "and looking down lifts it: " + down.y());
    }

    @Test
    void aStrongerSettingMovesTheHudFurther() {
        int subtle = magnitude(SHIPPED_STRENGTH);
        int moderate = magnitude(0.5);
        int strong = magnitude(1.0);

        assertTrue(subtle > 0, "0.3 must be visible");
        assertTrue(moderate > subtle, "0.5 must be stronger than 0.3");
        assertTrue(strong > moderate, "1.0 must be strongest");
    }

    @Test
    void theDisplacementIsCapped() {
        WeaponHudInertia inertia = new WeaponHudInertia();
        inertia.update(0.0, 0.0, 1.0, FRAME);

        // A 180 degree flick in one frame is far beyond anything the gain is meant to express.
        WeaponHudInertia.Offset offset = inertia.update(180.0, 90.0, 1.0, FRAME);

        assertTrue(Math.abs(offset.x()) <= WeaponHudInertia.MAX_OFFSET, "x: " + offset.x());
        assertTrue(Math.abs(offset.y()) <= WeaponHudInertia.MAX_OFFSET, "y: " + offset.y());
    }

    @Test
    void theSameTurnLooksTheSameAtAnyFrameRate() {
        int at30 = displacementAfterOneSecondOfTurning(30);
        int at60 = displacementAfterOneSecondOfTurning(60);
        int at240 = displacementAfterOneSecondOfTurning(240);

        assertTrue(at30 > 0, "30 fps: " + at30);
        assertTrue(Math.abs(at30 - at60) <= 1, "30 fps " + at30 + " vs 60 fps " + at60);
        assertTrue(Math.abs(at60 - at240) <= 1, "60 fps " + at60 + " vs 240 fps " + at240);
    }

    @Test
    void theHudReturnsToItsAnchorWhenTheCameraStops() {
        WeaponHudInertia inertia = new WeaponHudInertia();
        inertia.update(0.0, 0.0, SHIPPED_STRENGTH, FRAME);
        WeaponHudInertia.Offset moving = turn(inertia, 2.0, -1.0, 10, SHIPPED_STRENGTH);
        assertTrue(moving.x() != 0 || moving.y() != 0, "it was displaced while the camera moved");

        WeaponHudInertia.Offset settled = hold(inertia, 20.0, -10.0, 120);

        assertEquals(0, settled.x(), "the HUD is back exactly where the document puts it");
        assertEquals(0, settled.y());
    }

    @Test
    void aYawWraparoundDoesNotThrowTheHudAcrossTheScreen() {
        WeaponHudInertia inertia = new WeaponHudInertia();
        inertia.update(359.5, 0.0, SHIPPED_STRENGTH, FRAME);

        WeaponHudInertia.Offset offset = inertia.update(0.5, 0.0, SHIPPED_STRENGTH, FRAME);

        assertTrue(Math.abs(offset.x()) <= 2, "a one degree step across the wrap: " + offset.x());
    }

    @Test
    void wrapDegreesStaysInRange() {
        assertEquals(10.0, WeaponHudInertia.wrapDegrees(370.0), 1.0E-9);
        assertEquals(-10.0, WeaponHudInertia.wrapDegrees(-370.0), 1.0E-9);
        assertEquals(-180.0, WeaponHudInertia.wrapDegrees(180.0), 1.0E-9, "half a turn is reported as -180");
        assertEquals(-179.9999, WeaponHudInertia.wrapDegrees(180.0001), 1.0E-4);
        assertEquals(0.0, WeaponHudInertia.wrapDegrees(720.0), 1.0E-9);
    }

    @Test
    void resetStopsTheEffectImmediately() {
        WeaponHudInertia inertia = new WeaponHudInertia();
        inertia.update(0.0, 0.0, 1.0, FRAME);
        turn(inertia, 3.0, 3.0, 8, 1.0);

        inertia.reset();

        WeaponHudInertia.Offset afterReset = inertia.update(30.0, 30.0, 1.0, FRAME);
        assertEquals(0, afterReset.x(), "the first frame after a reset re-primes instead of jumping");
        assertEquals(0, afterReset.y());
    }

    @Test
    void aPausedFrameHoldsTheCurrentDisplacement() {
        WeaponHudInertia inertia = new WeaponHudInertia();
        inertia.update(0.0, 0.0, 1.0, FRAME);
        WeaponHudInertia.Offset moving = turn(inertia, 3.0, 0.0, 5, 1.0);

        WeaponHudInertia.Offset paused = inertia.update(18.0, 0.0, 1.0, 0.0);

        assertEquals(moving.x(), paused.x(), "no frame time, no velocity, no change");
        assertEquals(moving.y(), paused.y());
    }

    /** @return the displacement after a steady turn, sampling absolute rotations like the player's yaw. */
    private static WeaponHudInertia.Offset turn(WeaponHudInertia inertia, double dYawPerFrame, double dPitchPerFrame,
                                                int frames, double strength) {
        WeaponHudInertia.Offset offset = WeaponHudInertia.Offset.NONE;
        for (int frame = 1; frame <= frames; frame++) {
            offset = inertia.update(dYawPerFrame * frame, dPitchPerFrame * frame, strength, FRAME);
        }
        return offset;
    }

    /** Holds the camera still at {@code yaw}/{@code pitch} for a number of frames. */
    private static WeaponHudInertia.Offset hold(WeaponHudInertia inertia, double yaw, double pitch, int frames) {
        WeaponHudInertia.Offset offset = WeaponHudInertia.Offset.NONE;
        for (int frame = 0; frame < frames; frame++) {
            offset = inertia.update(yaw, pitch, SHIPPED_STRENGTH, FRAME);
        }
        return offset;
    }

    /** @return the largest displacement a steady 150 degrees per second turn produces at {@code strength}. */
    private static int magnitude(double strength) {
        WeaponHudInertia inertia = new WeaponHudInertia();
        inertia.update(0.0, 0.0, strength, FRAME);
        int largest = 0;
        double yaw = 0.0;
        for (int frame = 0; frame < 30; frame++) {
            yaw += 150.0 * FRAME;
            largest = Math.max(largest, Math.abs(inertia.update(yaw, 0.0, strength, FRAME).x()));
        }
        return largest;
    }

    /** @return the largest displacement of a steady 90 degrees per second turn sampled at {@code fps}. */
    private static int displacementAfterOneSecondOfTurning(int fps) {
        double frame = 1.0 / fps;
        WeaponHudInertia inertia = new WeaponHudInertia();
        inertia.update(0.0, 0.0, SHIPPED_STRENGTH, frame);
        int largest = 0;
        double yaw = 0.0;
        for (int step = 0; step < fps; step++) {
            yaw += 90.0 * frame;
            largest = Math.max(largest, Math.abs(inertia.update(yaw, 0.0, SHIPPED_STRENGTH, frame).x()));
        }
        return largest;
    }
}

