package com.arg_studios.arg_weaponry.weapon.effects;

import java.util.ArrayList;
import java.util.List;

/**
 * Gap-free sampling of a movement segment.
 *
 * <p>A projectile that moves two blocks in one tick leaves a visible hole if a bubble is spawned only at its current
 * position. The sampler therefore walks the whole segment at a fixed <strong>distance</strong> interval, which produces
 * the same visual density no matter how fast the projectile travels.</p>
 *
 * <p>The class is pure geometry: it knows nothing about fluids or Minecraft. The caller identifies the underwater
 * sub-segments and asks the sampler for the points inside each one, which is what makes entering, leaving and
 * re-entering a fluid produce three separate, correctly bounded trails.</p>
 */
public final class TrailSampler {

    private TrailSampler() {
    }

    /**
     * A point on a trajectory.
     *
     * @param x the X coordinate
     * @param y the Y coordinate
     * @param z the Z coordinate
     */
    public record Point(double x, double y, double z) {

        /**
         * @param other the other point
         * @return the Euclidean distance between the two points
         */
        public double distanceTo(Point other) {
            double dx = other.x - x;
            double dy = other.y - y;
            double dz = other.z - z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    /**
     * @param length    the segment length
     * @param interval  the distance between two points
     * @param maxPoints the hard limit
     * @return how many points the segment yields, never negative
     */
    public static int pointCount(double length, double interval, int maxPoints) {
        if (!(length > 0.0D) || !(interval > 0.0D) || maxPoints <= 0) {
            return 0;
        }
        double raw = Math.floor(length / interval);
        if (raw <= 0.0D) {
            return 0;
        }
        return (int) Math.min(maxPoints, raw);
    }

    /**
     * Samples a segment, excluding its start.
     *
     * <p>Skipping {@code from} matters for a trail: the previous sample of the same projectile already covered that
     * position, and spawning there again would double the density at every tick boundary. Points are produced at
     * {@code interval}, {@code 2 * interval}, ... until the segment ends or the point limit is reached, so no gap can
     * appear regardless of speed.</p>
     *
     * @param from      the segment start
     * @param to        the segment end
     * @param interval  the distance between two points, in blocks
     * @param maxPoints the hard limit
     * @return the sampled points, in travel order; never {@code null}
     */
    public static List<Point> sample(Point from, Point to, double interval, int maxPoints) {
        if (from == null || to == null) {
            return List.of();
        }
        double length = from.distanceTo(to);
        int count = pointCount(length, interval, maxPoints);
        if (count <= 0) {
            return List.of();
        }
        List<Point> points = new ArrayList<>(count);
        for (int index = 1; index <= count; index++) {
            points.add(lerp(from, to, (index * interval) / length));
        }
        return points;
    }

    /**
     * @param from the segment start
     * @param to   the segment end
     * @param t    the interpolation factor, clamped to {@code [0, 1]}
     * @return the interpolated point
     */
    public static Point lerp(Point from, Point to, double t) {
        double clamped = Math.max(0.0D, Math.min(1.0D, t));
        return new Point(from.x + (to.x - from.x) * clamped,
                from.y + (to.y - from.y) * clamped,
                from.z + (to.z - from.z) * clamped);
    }
}
