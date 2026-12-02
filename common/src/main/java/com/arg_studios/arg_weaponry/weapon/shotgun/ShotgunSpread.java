package com.arg_studios.arg_weaponry.weapon.shotgun;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * Pure geometry for shotgun pellet directions.
 *
 * <p>Directions are sampled uniformly inside a cone around the aim direction. {@code spreadDegrees} is the maximum
 * angle from the aim direction, not the full cone angle. No Minecraft types are needed, so the geometry is covered by
 * fast headless tests.</p>
 */
public final class ShotgunSpread {

    private static final double MIN_REFERENCE_LENGTH = 1.0E-9;

    private ShotgunSpread() {
    }

    /** A normalized three-dimensional direction. */
    public record Direction(double x, double y, double z) {
    }

    /**
     * Creates one direction per pellet.
     *
     * @param aim          the normalized aim direction; a zero vector falls back to {@code +Z}
     * @param spreadDegrees maximum deviation from {@code aim}, in degrees
     * @param pelletCount  requested pellet count
     * @param random       source of uniform values in {@code [0,1)}
     * @return the directions, in pellet order
     */
    public static List<Direction> directions(Direction aim, double spreadDegrees, int pelletCount,
                                             DoubleSupplier random) {
        Direction axis = normalize(aim);
        int count = Math.max(0, Math.min(pelletCount, ShotgunDamage.MAX_PELLET_COUNT));
        if (count == 0) {
            return List.of();
        }
        List<Direction> result = new ArrayList<>(count);
        double spread = Double.isFinite(spreadDegrees)
                ? Math.max(0.0, Math.min(spreadDegrees, ShotgunDamage.MAX_SPREAD_DEGREES)) : 0.0;
        if (spread == 0.0) {
            for (int index = 0; index < count; index++) {
                result.add(axis);
            }
            return result;
        }

        Direction reference = Math.abs(axis.y()) < 0.999 ? new Direction(0.0, 1.0, 0.0)
                : new Direction(1.0, 0.0, 0.0);
        Direction right = normalize(cross(axis, reference));
        Direction up = normalize(cross(right, axis));
        double cosMax = Math.cos(Math.toRadians(spread));
        for (int index = 0; index < count; index++) {
            double cosine = 1.0 - clamp01(random.getAsDouble()) * (1.0 - cosMax);
            double sine = Math.sqrt(Math.max(0.0, 1.0 - cosine * cosine));
            double phi = Math.PI * 2.0 * clamp01(random.getAsDouble());
            double cosinePhi = Math.cos(phi);
            double sinePhi = Math.sin(phi);
            result.add(normalize(new Direction(
                    axis.x() * cosine + right.x() * sine * cosinePhi + up.x() * sine * sinePhi,
                    axis.y() * cosine + right.y() * sine * cosinePhi + up.y() * sine * sinePhi,
                    axis.z() * cosine + right.z() * sine * cosinePhi + up.z() * sine * sinePhi)));
        }
        return result;
    }

    /**
     * @return the angle between two directions, in degrees
     */
    public static double angleDegrees(Direction first, Direction second) {
        Direction a = normalize(first);
        Direction b = normalize(second);
        double dot = Math.max(-1.0, Math.min(1.0, a.x() * b.x() + a.y() * b.y() + a.z() * b.z()));
        return Math.toDegrees(Math.acos(dot));
    }

    private static Direction normalize(Direction direction) {
        if (direction == null) {
            return new Direction(0.0, 0.0, 1.0);
        }
        double length = Math.sqrt(direction.x() * direction.x() + direction.y() * direction.y()
                + direction.z() * direction.z());
        if (length < MIN_REFERENCE_LENGTH) {
            return new Direction(0.0, 0.0, 1.0);
        }
        return new Direction(direction.x() / length, direction.y() / length, direction.z() / length);
    }

    private static Direction cross(Direction first, Direction second) {
        return new Direction(
                first.y() * second.z() - first.z() * second.y(),
                first.z() * second.x() - first.x() * second.z(),
                first.x() * second.y() - first.y() * second.x());
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
