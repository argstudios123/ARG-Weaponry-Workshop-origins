package com.arg_studios.arg_weaponry.weapon.bulletholes;

/**
 * Pure 2D overlap test for two decal quads on one block face.
 *
 * <p>Overlap is tested in the face's two tangent axes with the separating-axis theorem, so two rotated squares that only
 * share a bounding box are not treated as overlapping. Only genuinely overlapping quads receive a new depth layer; two
 * decals far apart on the same block face therefore stay at layer zero and keep exactly the same surface offset.</p>
 */
public final class BulletHoleOverlap {

    private static final double EPSILON = 1.0E-6;

    private BulletHoleOverlap() {
    }

    /**
     * @param first  twelve corner values of the first quad, any coordinate space
     * @param second twelve corner values of the second quad, the same coordinate space
     * @param face   the face both quads lie on
     * @return whether the quads genuinely overlap
     */
    public static boolean overlaps(double[] first, double[] second, BulletHolePlacement.Face face) {
        if (first == null || second == null || first.length < 12 || second.length < 12 || face == null) {
            return false;
        }
        double[] a = project(first, face);
        double[] b = project(second, face);
        return overlaps2D(a, b);
    }

    private static double[] project(double[] corners, BulletHolePlacement.Face face) {
        int u = face.uAxis().ordinal();
        int v = face.vAxis().ordinal();
        double[] projected = new double[8];
        for (int corner = 0; corner < 4; corner++) {
            projected[corner * 2] = corners[corner * 3 + u];
            projected[corner * 2 + 1] = corners[corner * 3 + v];
        }
        return projected;
    }

    private static boolean overlaps2D(double[] a, double[] b) {
        for (int polygon = 0; polygon < 2; polygon++) {
            double[] points = polygon == 0 ? a : b;
            for (int edge = 0; edge < 4; edge++) {
                int current = edge * 2;
                int next = ((edge + 1) % 4) * 2;
                double edgeX = points[next] - points[current];
                double edgeY = points[next + 1] - points[current + 1];
                if (Math.abs(edgeX) < EPSILON && Math.abs(edgeY) < EPSILON) {
                    continue;
                }
                if (isSeparated(a, b, -edgeY, edgeX)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isSeparated(double[] a, double[] b, double axisX, double axisY) {
        double[] first = projectOnAxis(a, axisX, axisY);
        double[] second = projectOnAxis(b, axisX, axisY);
        return first[1] <= second[0] + EPSILON || second[1] <= first[0] + EPSILON;
    }

    private static double[] projectOnAxis(double[] points, double axisX, double axisY) {
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (int index = 0; index < 8; index += 2) {
            double value = points[index] * axisX + points[index + 1] * axisY;
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        return new double[]{min, max};
    }
}
