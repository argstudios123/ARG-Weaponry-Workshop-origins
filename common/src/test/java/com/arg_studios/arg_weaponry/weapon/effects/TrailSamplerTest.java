package com.arg_studios.arg_weaponry.weapon.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Gap-free distance sampling used by the underwater trail. */
class TrailSamplerTest {

    private static final TrailSampler.Point ORIGIN = new TrailSampler.Point(0.0D, 0.0D, 0.0D);

    @Test
    void aSegmentIsSampledAtTheConfiguredDistance() {
        List<TrailSampler.Point> points = TrailSampler.sample(ORIGIN, new TrailSampler.Point(10.0D, 0.0D, 0.0D),
                2.0D, 100);

        assertEquals(5, points.size());
        for (int index = 0; index < points.size(); index++) {
            assertEquals((index + 1) * 2.0D, points.get(index).x(), 1.0E-9D);
        }
    }

    @Test
    void theStartIsExcludedSoConsecutiveTicksDoNotDoubleTheDensity() {
        List<TrailSampler.Point> points = TrailSampler.sample(ORIGIN, new TrailSampler.Point(4.0D, 0.0D, 0.0D),
                2.0D, 100);

        assertTrue(points.stream().noneMatch(point -> point.x() == 0.0D));
    }

    @Test
    void thePointLimitIsEnforced() {
        List<TrailSampler.Point> points = TrailSampler.sample(ORIGIN, new TrailSampler.Point(10.0D, 0.0D, 0.0D),
                2.0D, 3);

        assertEquals(3, points.size());
    }

    @Test
    void aZeroLengthSegmentYieldsNoPoints() {
        assertTrue(TrailSampler.sample(ORIGIN, ORIGIN, 2.0D, 100).isEmpty());
    }

    @Test
    void aNonPositiveIntervalYieldsNoPoints() {
        assertTrue(TrailSampler.sample(ORIGIN, new TrailSampler.Point(10.0D, 0.0D, 0.0D), 0.0D, 100).isEmpty());
        assertTrue(TrailSampler.sample(ORIGIN, new TrailSampler.Point(10.0D, 0.0D, 0.0D), -1.0D, 100).isEmpty());
    }

    @Test
    void aSegmentShorterThanTheIntervalYieldsNoInteriorPoint() {
        assertTrue(TrailSampler.sample(ORIGIN, new TrailSampler.Point(1.0D, 0.0D, 0.0D), 2.0D, 100).isEmpty());
    }

    @Test
    void interpolationIsClampedToTheSegment() {
        TrailSampler.Point to = new TrailSampler.Point(10.0D, 0.0D, 0.0D);

        assertEquals(0.0D, TrailSampler.lerp(ORIGIN, to, -5.0D).x(), 1.0E-9D);
        assertEquals(10.0D, TrailSampler.lerp(ORIGIN, to, 5.0D).x(), 1.0E-9D);
        assertEquals(5.0D, TrailSampler.lerp(ORIGIN, to, 0.5D).x(), 1.0E-9D);
    }

    @Test
    void pointCountIsDerivedFromTheDistanceNotFromTicks() {
        assertEquals(16, TrailSampler.pointCount(32.0D, 2.0D, 1000));
        assertEquals(8, TrailSampler.pointCount(16.0D, 2.0D, 1000));
    }
}
