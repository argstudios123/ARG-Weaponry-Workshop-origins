package com.arg_studios.arg_weaponry.attachment.client.render;

import java.util.ArrayList;
import java.util.List;

/**
 * Stage 5 and 6 of the aperture pipeline: turn an exact boundary loop into triangles.
 *
 * <p>The loops {@link PolygonUnion} produces are simple polygons built from the model's own vertices, so a plain ear-clipping
 * triangulation is exact: every emitted triangle corner is a vertex the creator authored (or a computed crossing point),
 * nothing is snapped to a grid, and concavity is handled by construction - clipping ears is what distinguishes a
 * triangulation from a fan. Holes never reach this stage: the opening is filled from its outer boundary.</p>
 *
 * <p>Pure and deterministic, so every case is asserted headlessly.</p>
 */
public final class PolygonTriangulator {

    private PolygonTriangulator() {
    }

    /**
     * Triangulates one closed loop.
     *
     * @param loop flat {@code x, y} pairs, counter-clockwise; a clockwise loop is reversed rather than rejected
     * @return triangles as flat {@code x0, y0, x1, y1, x2, y2} arrays, counter-clockwise
     */
    public static List<double[]> triangulate(double[] loop) {
        double[] cleaned = clean(loop);
        if (cleaned.length < 6) {
            return List.of();
        }
        double area = PolygonUnion.signedArea(cleaned);
        if (!(Math.abs(area) > 0.0D)) {
            return List.of();
        }
        if (area < 0.0D) {
            cleaned = reversed(cleaned);
        }
        int count = cleaned.length / 2;
        int[] remaining = new int[count];
        for (int index = 0; index < count; index++) {
            remaining[index] = index;
        }
        List<double[]> triangles = new ArrayList<>(Math.max(1, count - 2));
        int size = count;
        int guard = 0;
        while (size > 3 && guard < count * count) {
            boolean clipped = false;
            for (int index = 0; index < size; index++) {
                int previous = remaining[(index + size - 1) % size];
                int current = remaining[index];
                int next = remaining[(index + 1) % size];
                if (!isEar(cleaned, remaining, size, previous, current, next)) {
                    continue;
                }
                triangles.add(triangle(cleaned, previous, current, next));
                System.arraycopy(remaining, index + 1, remaining, index, size - index - 1);
                size--;
                clipped = true;
                break;
            }
            guard++;
            if (!clipped) {
                // Not a simple polygon (a boundary that touches itself): drop a vertex rather than loop forever. The result
                // stays inside the loop, which is the safe direction for a mask.
                triangles.add(triangle(cleaned, remaining[0], remaining[1], remaining[2]));
                System.arraycopy(remaining, 1, remaining, 0, size - 1);
                size--;
            }
        }
        if (size == 3) {
            triangles.add(triangle(cleaned, remaining[0], remaining[1], remaining[2]));
        }
        return triangles;
    }

    /**
     * @param triangles flat triangles
     * @return their total absolute area, for diagnostics and tests
     */
    public static double area(List<double[]> triangles) {
        double total = 0.0D;
        for (double[] triangle : triangles) {
            double doubleArea = (triangle[2] - triangle[0]) * (triangle[5] - triangle[1])
                    - (triangle[3] - triangle[1]) * (triangle[4] - triangle[0]);
            total += Math.abs(doubleArea) * 0.5D;
        }
        return total;
    }

    private static double[] triangle(double[] loop, int a, int b, int c) {
        return new double[] {
                loop[a * 2], loop[a * 2 + 1],
                loop[b * 2], loop[b * 2 + 1],
                loop[c * 2], loop[c * 2 + 1]};
    }

    private static boolean isEar(double[] loop, int[] remaining, int size, int previous, int current, int next) {
        double ax = loop[previous * 2];
        double ay = loop[previous * 2 + 1];
        double bx = loop[current * 2];
        double by = loop[current * 2 + 1];
        double cx = loop[next * 2];
        double cy = loop[next * 2 + 1];
        if (!((bx - ax) * (cy - ay) - (by - ay) * (cx - ax) > 0.0D)) {
            return false;
        }
        for (int index = 0; index < size; index++) {
            int candidate = remaining[index];
            if (candidate == previous || candidate == current || candidate == next) {
                continue;
            }
            if (inside(ax, ay, bx, by, cx, cy, loop[candidate * 2], loop[candidate * 2 + 1])) {
                return false;
            }
        }
        return true;
    }

    private static boolean inside(double ax, double ay, double bx, double by, double cx, double cy, double px,
                                  double py) {
        double d1 = (bx - ax) * (py - ay) - (by - ay) * (px - ax);
        double d2 = (cx - bx) * (py - by) - (cy - by) * (px - bx);
        double d3 = (ax - cx) * (py - cy) - (ay - cy) * (px - cx);
        return d1 >= 0.0D && d2 >= 0.0D && d3 >= 0.0D;
    }

    /** Removes repeated and collinear vertices, which a shared boundary inside the union can leave behind. */
    private static double[] clean(double[] loop) {
        if (loop == null || loop.length < 6) {
            return new double[0];
        }
        List<double[]> points = new ArrayList<>(loop.length / 2);
        for (int index = 0; index + 1 < loop.length; index += 2) {
            double x = loop[index];
            double y = loop[index + 1];
            if (!points.isEmpty()) {
                double[] last = points.get(points.size() - 1);
                if (Math.abs(last[0] - x) <= 1.0E-12D && Math.abs(last[1] - y) <= 1.0E-12D) {
                    continue;
                }
            }
            points.add(new double[] {x, y});
        }
        while (points.size() > 1) {
            double[] first = points.get(0);
            double[] last = points.get(points.size() - 1);
            if (Math.abs(first[0] - last[0]) <= 1.0E-12D && Math.abs(first[1] - last[1]) <= 1.0E-12D) {
                points.remove(points.size() - 1);
            } else {
                break;
            }
        }
        boolean removed = true;
        while (removed && points.size() > 3) {
            removed = false;
            for (int index = 0; index < points.size(); index++) {
                double[] previous = points.get((index + points.size() - 1) % points.size());
                double[] current = points.get(index);
                double[] next = points.get((index + 1) % points.size());
                double cross = (current[0] - previous[0]) * (next[1] - previous[1])
                        - (current[1] - previous[1]) * (next[0] - previous[0]);
                if (Math.abs(cross) <= 1.0E-14D) {
                    points.remove(index);
                    removed = true;
                    break;
                }
            }
        }
        double[] out = new double[points.size() * 2];
        for (int index = 0; index < points.size(); index++) {
            out[index * 2] = points.get(index)[0];
            out[index * 2 + 1] = points.get(index)[1];
        }
        return out;
    }

    private static double[] reversed(double[] loop) {
        int count = loop.length / 2;
        double[] out = new double[loop.length];
        for (int index = 0; index < count; index++) {
            out[index * 2] = loop[(count - 1 - index) * 2];
            out[index * 2 + 1] = loop[(count - 1 - index) * 2 + 1];
        }
        return out;
    }
}
