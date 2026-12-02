package com.arg_studios.arg_weaponry.weapon.bulletholes;

import java.util.List;

/**
 * Pure geometry for placing a square decal on one block face.
 *
 * <p>No Minecraft types are used, so the placement is verified by headless tests and is shared by every loader. The
 * algorithm works on the block-local hit position and the local collision box of the face that was hit, exactly like the
 * reference implementation: the quad is centred on the hit, rotated by a stable per-impact angle, clamped so it stays on
 * the face, and lifted off the surface by a small offset to avoid z-fighting.</p>
 *
 * <p>{@link Face} mirrors the six {@code Direction} constants in declaration order, so the client maps a
 * {@code Direction} with {@code Face.values()[direction.ordinal()]} and needs no switch of its own.</p>
 */
public final class BulletHolePlacement {

    /**
     * The minimal distance every decal vertex is lifted along the impacted face's normal, in blocks.
     *
     * <p>This is the same 2.5 mm base used by the Point Blank Extra Features implementation and is independent of the
     * overlap depth layer. It is applied to the quad centre, which all four corners inherit, so the whole quad is coplanar
     * and lifted by exactly this amount on every one of the six faces. All six directions are handled by
     * {@link Face#normalStep()}: positive faces move outward by {@code +offset}, negative faces by {@code -offset}.</p>
     */
    public static final double SURFACE_OFFSET = 0.0025;

    private static final double HIT_TOLERANCE = 0.001;
    private static final double SQRT_TWO = Math.sqrt(2.0);
    private static final double MIN_HALF = 0.005;

    private BulletHolePlacement() {
    }

    /** The six block faces, in {@code Direction} declaration order. */
    public enum Face {
        DOWN(Axis.Y, -1, Axis.X, Axis.Z),
        UP(Axis.Y, 1, Axis.Z, Axis.X),
        NORTH(Axis.Z, -1, Axis.Y, Axis.X),
        SOUTH(Axis.Z, 1, Axis.X, Axis.Y),
        WEST(Axis.X, -1, Axis.Z, Axis.Y),
        EAST(Axis.X, 1, Axis.Y, Axis.Z);

        private final Axis normalAxis;
        private final int normalStep;
        private final Axis uAxis;
        private final Axis vAxis;

        Face(Axis normalAxis, int normalStep, Axis uAxis, Axis vAxis) {
            this.normalAxis = normalAxis;
            this.normalStep = normalStep;
            this.uAxis = uAxis;
            this.vAxis = vAxis;
        }

        public Axis normalAxis() {
            return normalAxis;
        }

        public int normalStep() {
            return normalStep;
        }

        public Axis uAxis() {
            return uAxis;
        }

        public Axis vAxis() {
            return vAxis;
        }
    }

    /** The three coordinate axes. */
    public enum Axis {
        X, Y, Z
    }

    /**
     * One placed quad.
     *
     * @param size    the resulting edge length
     * @param corners twelve values: four (x, y, z) corners in block-local space
     */
    public record Placement(float size, double[] corners) {

        public Placement {
            corners = corners == null ? new double[0] : corners.clone();
        }

        @Override
        public double[] corners() {
            return corners.clone();
        }
    }

    /**
     * Chooses the collision box of the hit face.
     *
     * @param boxes the block's local collision boxes, each as {minX, minY, minZ, maxX, maxY, maxZ}
     * @param face  the hit face
     * @param hitX  local hit x
     * @param hitY  local hit y
     * @param hitZ  local hit z
     * @return the matching box, or {@code null}
     */
    public static double[] selectFaceBox(List<double[]> boxes, Face face, double hitX, double hitY, double hitZ) {
        if (boxes == null || boxes.isEmpty() || face == null) {
            return null;
        }
        double[] hit = {hitX, hitY, hitZ};
        Axis uAxis = face.uAxis();
        Axis vAxis = face.vAxis();
        Axis nAxis = face.normalAxis();
        double u = axisValue(hit, uAxis);
        double v = axisValue(hit, vAxis);
        double n = axisValue(hit, nAxis);

        double[] best = null;
        double bestDistance = Double.MAX_VALUE;
        for (double[] box : boxes) {
            if (box == null || box.length < 6) {
                continue;
            }
            if (u < axisMin(box, uAxis) - HIT_TOLERANCE || u > axisMax(box, uAxis) + HIT_TOLERANCE
                    || v < axisMin(box, vAxis) - HIT_TOLERANCE || v > axisMax(box, vAxis) + HIT_TOLERANCE) {
                continue;
            }
            double plane = face.normalStep() > 0 ? axisMax(box, nAxis) : axisMin(box, nAxis);
            double distance = Math.abs(n - plane);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = box;
            }
        }
        return best == null ? null : best.clone();
    }

    /**
     * Places one decal quad on a face.
     *
     * @param faceBox       the local face box, {minX, minY, minZ, maxX, maxY, maxZ}
     * @param face          the hit face
     * @param hitX          local hit x
     * @param hitY          local hit y
     * @param hitZ          local hit z
     * @param requestedSize the configured decal size in blocks
     * @param angle         rotation around the face normal, in radians
     * @param surfaceOffset lift off the face, in blocks
     * @return the placement, or {@code null} when the hit cannot carry the decal
     */
    public static Placement place(double[] faceBox, Face face, double hitX, double hitY, double hitZ,
                                  float requestedSize, double angle, double surfaceOffset) {
        if (faceBox == null || faceBox.length < 6 || face == null || !Float.isFinite(requestedSize)
                || requestedSize < BulletHoleDefaults.MIN_SIZE || !Double.isFinite(angle)
                || !Double.isFinite(surfaceOffset)) {
            return null;
        }
        double[] hit = {hitX, hitY, hitZ};
        Axis uAxis = face.uAxis();
        Axis vAxis = face.vAxis();
        Axis nAxis = face.normalAxis();
        double uMin = axisMin(faceBox, uAxis);
        double uMax = axisMax(faceBox, uAxis);
        double vMin = axisMin(faceBox, vAxis);
        double vMax = axisMax(faceBox, vAxis);
        double faceWidth = uMax - uMin;
        double faceHeight = vMax - vMin;
        double hitU = axisValue(hit, uAxis);
        double hitV = axisValue(hit, vAxis);
        if (faceWidth <= 0.0 || faceHeight <= 0.0
                || hitU < uMin - HIT_TOLERANCE || hitU > uMax + HIT_TOLERANCE
                || hitV < vMin - HIT_TOLERANCE || hitV > vMax + HIT_TOLERANCE) {
            return null;
        }

        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double rotationExtent = Math.abs(cos) + Math.abs(sin);
        double maximumHalf = Math.min(faceWidth, faceHeight) / (2.0 * SQRT_TWO);
        double requestedHalf = Math.min(requestedSize * 0.5, maximumHalf);
        double minimumVisibleHalf = Math.max(MIN_HALF, requestedHalf * 0.5);
        double availableHalf = Math.min(
                Math.min(nonNegative(hitU - uMin), nonNegative(uMax - hitU)),
                Math.min(nonNegative(hitV - vMin), nonNegative(vMax - hitV))) / rotationExtent;

        double half;
        double uCenter;
        double vCenter;
        if (availableHalf + 1.0E-6 >= minimumVisibleHalf) {
            half = Math.min(requestedHalf, availableHalf);
            uCenter = clamp(hitU, uMin, uMax);
            vCenter = clamp(hitV, vMin, vMax);
        } else {
            half = minimumVisibleHalf;
            double inset = half * rotationExtent;
            Double fittedU = clampFitting(hitU, uMin, uMax, inset);
            Double fittedV = clampFitting(hitV, vMin, vMax, inset);
            if (fittedU == null || fittedV == null) {
                return null;
            }
            uCenter = fittedU;
            vCenter = fittedV;
        }

        double plane = face.normalStep() > 0 ? axisMax(faceBox, nAxis) : axisMin(faceBox, nAxis);
        double[] center = new double[3];
        center[uAxis.ordinal()] = uCenter;
        center[vAxis.ordinal()] = vCenter;
        center[nAxis.ordinal()] = plane + face.normalStep() * surfaceOffset;

        double[] uDir = axisUnit(uAxis);
        double[] vDir = axisUnit(vAxis);
        double[] rotatedU = {uDir[0] * cos + vDir[0] * sin, uDir[1] * cos + vDir[1] * sin,
                uDir[2] * cos + vDir[2] * sin};
        double[] rotatedV = {vDir[0] * cos - uDir[0] * sin, vDir[1] * cos - uDir[1] * sin,
                vDir[2] * cos - uDir[2] * sin};

        double[] c0 = corner(center, rotatedU, rotatedV, -half, -half);
        double[] c1 = corner(center, rotatedU, rotatedV, half, -half);
        double[] c2 = corner(center, rotatedU, rotatedV, half, half);
        double[] c3 = corner(center, rotatedU, rotatedV, -half, half);
        double[] corners = {c0[0], c0[1], c0[2], c1[0], c1[1], c1[2], c2[0], c2[1], c2[2], c3[0], c3[1], c3[2]};
        return new Placement((float) (half * 2.0), corners);
    }

    private static double[] corner(double[] center, double[] u, double[] v, double uScale, double vScale) {
        return new double[]{center[0] + u[0] * uScale + v[0] * vScale,
                center[1] + u[1] * uScale + v[1] * vScale,
                center[2] + u[2] * uScale + v[2] * vScale};
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double nonNegative(double value) {
        return Math.max(0.0, value);
    }

    private static Double clampFitting(double value, double min, double max, double inset) {
        double low = min + inset;
        double high = max - inset;
        return low > high + 1.0E-6 ? null : clamp(value, low, high);
    }

    private static double axisValue(double[] vector, Axis axis) {
        return vector[axis.ordinal()];
    }

    private static double axisMin(double[] box, Axis axis) {
        return box[axis.ordinal()];
    }

    private static double axisMax(double[] box, Axis axis) {
        return box[3 + axis.ordinal()];
    }

    private static double[] axisUnit(Axis axis) {
        return switch (axis) {
            case X -> new double[]{1.0, 0.0, 0.0};
            case Y -> new double[]{0.0, 1.0, 0.0};
            case Z -> new double[]{0.0, 0.0, 1.0};
        };
    }
}
