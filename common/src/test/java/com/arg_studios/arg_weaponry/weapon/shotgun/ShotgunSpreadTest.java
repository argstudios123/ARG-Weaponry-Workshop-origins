package com.arg_studios.arg_weaponry.weapon.shotgun;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure cone geometry used for independent pellet directions. */
class ShotgunSpreadTest {

    private static final ShotgunSpread.Direction AHEAD = new ShotgunSpread.Direction(0.0, 0.0, 1.0);

    @Test
    void zeroSpreadKeepsEveryPelletOnTheAimDirection() {
        List<ShotgunSpread.Direction> directions = ShotgunSpread.directions(AHEAD, 0.0, 5,
                new Random(1L)::nextDouble);

        assertEquals(5, directions.size());
        for (ShotgunSpread.Direction direction : directions) {
            assertEquals(0.0, ShotgunSpread.angleDegrees(AHEAD, direction), 1.0E-9);
        }
    }

    @Test
    void oneDirectionIsGeneratedPerPellet() {
        List<ShotgunSpread.Direction> directions = ShotgunSpread.directions(AHEAD, 5.0, 7,
                new Random(2L)::nextDouble);

        assertEquals(7, directions.size());
    }

    @Test
    void everyPelletStaysInsideTheConfiguredCone() {
        double spread = 5.0;
        List<ShotgunSpread.Direction> directions = ShotgunSpread.directions(AHEAD, spread, 32,
                new Random(3L)::nextDouble);

        for (ShotgunSpread.Direction direction : directions) {
            assertTrue(ShotgunSpread.angleDegrees(AHEAD, direction) <= spread + 1.0E-7,
                    "a pellet must not exceed the configured spread");
        }
    }

    @Test
    void directionsAreNormalizedAndIndependent() {
        List<ShotgunSpread.Direction> directions = ShotgunSpread.directions(AHEAD, 5.0, 16,
                new Random(4L)::nextDouble);
        Set<String> distinct = new HashSet<>();

        for (ShotgunSpread.Direction direction : directions) {
            double length = Math.sqrt(direction.x() * direction.x() + direction.y() * direction.y()
                    + direction.z() * direction.z());
            assertEquals(1.0, length, 1.0E-7);
            distinct.add(direction.x() + ":" + direction.y() + ":" + direction.z());
        }
        assertTrue(distinct.size() > 1, "pellets with spread must not all share one direction");
    }

    @Test
    void aZeroAimVectorFallsBackToPositiveZ() {
        List<ShotgunSpread.Direction> directions = ShotgunSpread.directions(
                new ShotgunSpread.Direction(0.0, 0.0, 0.0), 0.0, 1, new Random(5L)::nextDouble);

        assertEquals(0.0, ShotgunSpread.angleDegrees(AHEAD, directions.get(0)), 1.0E-9);
    }

    @Test
    void theAngleHelperReturnsKnownAngles() {
        assertEquals(90.0, ShotgunSpread.angleDegrees(AHEAD, new ShotgunSpread.Direction(1.0, 0.0, 0.0)),
                1.0E-9);
        assertEquals(180.0, ShotgunSpread.angleDegrees(AHEAD, new ShotgunSpread.Direction(0.0, 0.0, -1.0)),
                1.0E-9);
    }

    @Test
    void thePelletCountIsCappedForSafety() {
        List<ShotgunSpread.Direction> directions = ShotgunSpread.directions(AHEAD, 5.0,
                ShotgunDamage.MAX_PELLET_COUNT + 100, new Random(6L)::nextDouble);

        assertEquals(ShotgunDamage.MAX_PELLET_COUNT, directions.size());
    }
}
