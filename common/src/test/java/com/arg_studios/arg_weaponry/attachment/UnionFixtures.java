package com.arg_studios.arg_weaponry.attachment;

import com.arg_studios.arg_weaponry.attachment.client.render.ApertureProjection;

import java.util.ArrayList;
import java.util.List;

/** Triangles for the aperture stage tests, without a model or a GPU. */
final class UnionFixtures {

    private UnionFixtures() {
    }

    /** @return the two counter-clockwise triangles of an axis-aligned rectangle. */
    static List<ApertureProjection.Triangle> quad(double minX, double minY, double maxX, double maxY) {
        return List.of(
                triangle(minX, minY, maxX, minY, maxX, maxY),
                triangle(minX, minY, maxX, maxY, minX, maxY));
    }

    /**
     * @param parts several triangle sets
     * @return them concatenated, as one group of overlapping components would be
     */
    @SafeVarargs
    static List<ApertureProjection.Triangle> union(List<ApertureProjection.Triangle>... parts) {
        List<ApertureProjection.Triangle> all = new ArrayList<>();
        for (List<ApertureProjection.Triangle> part : parts) {
            all.addAll(part);
        }
        return all;
    }

    /** @return a regular polygon as a triangle fan, the way a Blockbench mesh usually arrives. */
    static List<ApertureProjection.Triangle> polygon(int sides, double radius) {
        List<ApertureProjection.Triangle> triangles = new ArrayList<>(sides);
        for (int side = 0; side < sides; side++) {
            double a0 = Math.PI * 2.0D * side / sides + Math.PI / 2.0D;
            double a1 = Math.PI * 2.0D * (side + 1) / sides + Math.PI / 2.0D;
            triangles.add(triangle(0.0D, 0.0D, Math.cos(a0) * radius, Math.sin(a0) * radius,
                    Math.cos(a1) * radius, Math.sin(a1) * radius));
        }
        return triangles;
    }

    /**
     * @param ax corner {@code a}, {@code x}
     * @param ay corner {@code a}, {@code y}
     * @param bx corner {@code b}, {@code x}
     * @param by corner {@code b}, {@code y}
     * @param cx corner {@code c}, {@code x}
     * @param cy corner {@code c}, {@code y}
     * @return the triangle, wound counter-clockwise
     */
    static ApertureProjection.Triangle triangle(double ax, double ay, double bx, double by, double cx, double cy) {
        double doubleArea = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        if (doubleArea >= 0.0D) {
            return new ApertureProjection.Triangle(ax, ay, bx, by, cx, cy);
        }
        return new ApertureProjection.Triangle(ax, ay, cx, cy, bx, by);
    }
}
