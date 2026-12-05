package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.ApertureProjection;
import com.arg_studios.arg_weaponry.attachment.client.render.PolygonUnion;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The collection and projection stage.
 *
 * <p>It has two jobs that the later stages depend on: every triangle must be wound the same way (so "inside" is one winding
 * number and overlaps add up), and triangles with no projected area must disappear (so a cube's side faces do not inject
 * zero-area edges into the arrangement).</p>
 */
class ApertureProjectionTest {

    @Test
    void everyProjectedTriangleIsCounterClockwise() {
        List<Vector3f> corners = new ArrayList<>();
        // Clockwise in the plane, and reversed in three dimensions: both must come out counter-clockwise.
        corners.add(new Vector3f(0, 0, 4));
        corners.add(new Vector3f(0, 1, 4));
        corners.add(new Vector3f(1, 0, 4));
        corners.add(new Vector3f(2, 0, 4));
        corners.add(new Vector3f(2, 2, 4));
        corners.add(new Vector3f(0, 2, 4));

        ApertureProjection.Projection projection = ApertureProjection.of(corners);

        assertNotNull(projection);
        assertEquals(2, projection.triangles().size());
        for (ApertureProjection.Triangle triangle : projection.triangles()) {
            assertTrue(triangle.doubleArea() > 0.0D, "winding is normalised, so no triangle can cancel another");
        }
        assertEquals(0.5D, projection.triangles().get(0).area(), 1.0E-12D, "the first triangle, in input order");
        assertEquals(2.0D, projection.triangles().get(1).area(), 1.0E-12D);
    }

    @Test
    void aTriangleWithNoProjectedAreaIsDropped() {
        List<Vector3f> corners = new ArrayList<>();
        // A surface seen exactly edge-on: all three corners share the same y.
        corners.add(new Vector3f(0, 1, 4));
        corners.add(new Vector3f(1, 1, 4));
        corners.add(new Vector3f(2, 1, 4));
        // A repeated vertex.
        corners.add(new Vector3f(0, 0, 4));
        corners.add(new Vector3f(0, 0, 4));
        corners.add(new Vector3f(1, 0, 4));

        ApertureProjection.Projection projection = ApertureProjection.of(corners);

        assertNotNull(projection);
        assertEquals(2, projection.collected(), "both were read");
        assertTrue(projection.isEmpty(), "and neither describes an area");
    }

    @Test
    void nonFiniteGeometryIsIgnoredRatherThanPoisoningTheBounds() {
        List<Vector3f> corners = new ArrayList<>();
        corners.add(new Vector3f(Float.NaN, 0, 4));
        corners.add(new Vector3f(0, 0, 4));
        corners.add(new Vector3f(1, 1, 4));

        ApertureProjection.Projection projection = ApertureProjection.of(corners);

        assertNotNull(projection);
        assertTrue(Double.isFinite(projection.minX()), "the bounding box stays usable");
        assertTrue(Double.isFinite(projection.maxY()));
    }

    @Test
    void theBoundingBoxAndExtentDescribeTheWholeGroup() {
        List<Vector3f> corners = new ArrayList<>();
        corners.add(new Vector3f(-2, -1, 4));
        corners.add(new Vector3f(2, -1, 4));
        corners.add(new Vector3f(0, 3, 4));

        ApertureProjection.Projection projection = ApertureProjection.of(corners);

        assertNotNull(projection);
        assertEquals(-2.0D, projection.minX(), 0.0D);
        assertEquals(2.0D, projection.maxX(), 0.0D);
        assertEquals(-1.0D, projection.minY(), 0.0D);
        assertEquals(3.0D, projection.maxY(), 0.0D);
        assertEquals(4.0D, projection.extent(), 0.0D, "the larger side");
        assertEquals(4.0F, projection.maxZ(), 0.0F);
    }

    @Test
    void anEmptyGroupProjectsToNothing() {
        assertNull(ApertureProjection.of(null));
        assertNull(ApertureProjection.of(List.of()));
    }

    @Test
    void theProjectionFeedsTheUnionWithExactlyTheAuthoredCorners() {
        // A fan of 24 triangles projects to a 24-gon; the union must see 24 corners and the analytic area.
        List<Vector3f> corners = new ArrayList<>();
        Vector3f centre = new Vector3f(0.0F, 0.0F, 5.0F);
        for (int side = 0; side < 24; side++) {
            double a0 = Math.PI * 2.0D * side / 24 + Math.PI / 2.0D;
            double a1 = Math.PI * 2.0D * (side + 1) / 24 + Math.PI / 2.0D;
            corners.add(centre);
            corners.add(new Vector3f((float) Math.cos(a0), (float) Math.sin(a0), 5.0F));
            corners.add(new Vector3f((float) Math.cos(a1), (float) Math.sin(a1), 5.0F));
        }
        ApertureProjection.Projection projection = ApertureProjection.of(corners);

        assertNotNull(projection);
        assertFalse(projection.isEmpty());
        assertEquals(24, projection.triangles().size());
        List<double[]> loops = PolygonUnion.loops(projection.triangles());
        assertEquals(1, loops.size());
        assertEquals(24, loops.get(0).length / 2, "every authored corner survives the round trip");
    }
}
