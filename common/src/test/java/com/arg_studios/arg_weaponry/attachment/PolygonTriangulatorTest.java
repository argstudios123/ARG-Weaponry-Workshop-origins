package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.PolygonTriangulator;
import com.arg_studios.arg_weaponry.attachment.client.render.PolygonUnion;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The triangulation stage: exact corners, preserved area, concavity, and no infinite loops on bad input.
 *
 * <p>A triangulation is only useful to the aperture if the triangles cover exactly the loop and no more, so every case checks
 * the summed area against the loop's own area - that is what catches a fan used where ears were needed.</p>
 */
class PolygonTriangulatorTest {

    @Test
    void aSquareBecomesTwoTrianglesCoveringItsArea() {
        List<double[]> triangles = PolygonTriangulator.triangulate(
                new double[] {-1.0D, -1.0D, 1.0D, -1.0D, 1.0D, 1.0D, -1.0D, 1.0D});

        assertEquals(2, triangles.size());
        assertEquals(4.0D, PolygonTriangulator.area(triangles), 1.0E-12D);
    }

    @Test
    void aConcaveLoopKeepsItsNotch() {
        // The L from the union tests: 6 corners. A fan from any vertex would spill outside, so area is the proof.
        double[] loop = {-2.0D, -1.0D, 0.0D, -1.0D, 0.0D, 0.0D, 2.0D, 0.0D, 2.0D, 1.0D, -2.0D, 1.0D};
        List<double[]> triangles = PolygonTriangulator.triangulate(loop);

        assertEquals(4, triangles.size(), "n - 2 triangles for a simple loop of 6 corners");
        assertEquals(6.0D, PolygonTriangulator.area(triangles), 1.0E-12D,
                "the L's area, so the notch is not covered");
    }

    @Test
    void aClockwiseLoopIsTriangulatedJustTheSame() {
        List<double[]> triangles = PolygonTriangulator.triangulate(
                new double[] {-1.0D, -1.0D, -1.0D, 1.0D, 1.0D, 1.0D, 1.0D, -1.0D});

        assertEquals(2, triangles.size());
        assertEquals(4.0D, PolygonTriangulator.area(triangles), 1.0E-12D);
    }

    @Test
    void repeatedAndCollinearVerticesAreDroppedInsteadOfProducingSlivers() {
        // A square whose bottom edge carries two collinear T-junction vertices, plus a repeated corner.
        List<double[]> triangles = PolygonTriangulator.triangulate(
                new double[] {-1.0D, -1.0D, -0.25D, -1.0D, 0.5D, -1.0D, 1.0D, -1.0D, 1.0D, 1.0D, -1.0D, 1.0D,
                        -1.0D, 1.0D});

        assertEquals(2, triangles.size(), "the collinear vertices and the repeat are gone");
        assertEquals(4.0D, PolygonTriangulator.area(triangles), 1.0E-12D);
    }

    @Test
    void aRegularPolygonTriangulatesIntoExactCorners() {
        for (int sides : new int[] {3, 4, 8, 64}) {
            double[] loop = new double[sides * 2];
            for (int index = 0; index < sides; index++) {
                double angle = Math.PI * 2.0D * index / sides + Math.PI / 2.0D;
                loop[index * 2] = Math.cos(angle);
                loop[index * 2 + 1] = Math.sin(angle);
            }
            List<double[]> triangles = PolygonTriangulator.triangulate(loop);

            assertEquals(sides - 2, triangles.size(), sides + "-gon triangle count");
            double analytic = sides / 2.0D * Math.sin(2.0D * Math.PI / sides);
            assertEquals(analytic, PolygonTriangulator.area(triangles), 1.0E-12D, sides + "-gon area");
            for (double[] triangle : triangles) {
                for (int corner = 0; corner < 3; corner++) {
                    double x = triangle[corner * 2];
                    double y = triangle[corner * 2 + 1];
                    assertEquals(1.0D, Math.hypot(x, y), 1.0E-12D,
                            sides + "-gon: every emitted corner is an authored vertex, not a new point");
                }
            }
        }
    }

    @Test
    void aSelfTouchingBoundaryStillTerminates() {
        // A figure-eight style boundary (two squares sharing a corner in one loop) is not simple; the triangulator must
        // still return promptly and inside the loop rather than spinning.
        double[] loop = {-1.0D, -1.0D, 0.0D, -1.0D, 0.0D, 0.0D, 1.0D, 0.0D, 1.0D, 1.0D, 0.0D, 1.0D, 0.0D, 0.0D,
                -1.0D, 0.0D};

        List<double[]> triangles = PolygonTriangulator.triangulate(loop);

        assertFalse(triangles.isEmpty(), "it terminates and produces geometry");
        assertTrue(PolygonTriangulator.area(triangles) >= 2.0D - 1.0E-12D,
                "a self-touching loop is not a simple polygon, so the worst case is over-coverage, never a hole in the mask");
    }

    @Test
    void degenerateInputProducesNothing() {
        assertTrue(PolygonTriangulator.triangulate(null).isEmpty());
        assertTrue(PolygonTriangulator.triangulate(new double[0]).isEmpty());
        assertTrue(PolygonTriangulator.triangulate(new double[] {0.0D, 0.0D, 1.0D, 0.0D}).isEmpty());
        assertTrue(PolygonTriangulator.triangulate(new double[] {0.0D, 0.0D, 1.0D, 0.0D, 2.0D, 0.0D}).isEmpty(),
                "a zero-area loop is not a polygon");
    }

    @Test
    void theUnionOfAPolygonRoundTripsThroughUnionAndTriangulation() {
        // The two stages together, which is what the aperture actually does.
        List<double[]> loops = PolygonUnion.loops(UnionFixtures.polygon(32, 1.5D));
        assertEquals(1, loops.size());

        double analytic = 16.0D * Math.pow(1.5D, 2.0D) * Math.sin(2.0D * Math.PI / 32.0D);
        assertEquals(analytic, PolygonTriangulator.area(PolygonTriangulator.triangulate(loops.get(0))), 1.0E-5D,
                "the union's own area survives triangulation exactly");
    }
}
