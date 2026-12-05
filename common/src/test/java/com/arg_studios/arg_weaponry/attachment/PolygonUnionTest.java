package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.UnionFixtures.polygon;
import static com.arg_studios.arg_weaponry.attachment.UnionFixtures.quad;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.ApertureProjection;
import com.arg_studios.arg_weaponry.attachment.client.render.PolygonUnion;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The union stage: exact boundary loops, concavity, holes and overlaps.
 *
 * <p>This is where the aperture stops being an approximation. Nothing here rasterises anything: the loops are built from the
 * triangles' own edges, so the assertions can be exact - an area to the last digit of a double, a vertex count equal to the
 * authored segment count, a hole reported as a clockwise loop.</p>
 */
class PolygonUnionTest {

    @Test
    void aSquareHasOneOuterLoopWithItsExactArea() {
        List<double[]> loops = PolygonUnion.loops(quad(-1.0D, -1.0D, 1.0D, 1.0D));

        assertEquals(1, loops.size(), "one loop, no seams from the two triangles the square is made of");
        assertEquals(4, loops.get(0).length / 2, "the four authored corners, and nothing else");
        assertEquals(4.0D, PolygonUnion.signedArea(loops.get(0)), 1.0E-9D);
        assertTrue(PolygonUnion.isOuter(loops.get(0)));
        assertEquals(4.0D, PolygonUnion.area(loops), 1.0E-9D);
    }

    @Test
    void overlappingSquaresMergeIntoTheirUnion() {
        List<double[]> loops = PolygonUnion.loops(
                UnionFixtures.union(quad(-1.5D, -1.0D, 0.5D, 1.0D), quad(-0.5D, -1.0D, 1.5D, 1.0D)));

        assertEquals(1, loops.size(), "one opening, not two overlapping ones");
        assertEquals(6.0D, PolygonUnion.area(loops), 1.0E-5D, "2x2 + 2x2 - 1x2 of overlap");
        // The internal seam is gone as an *edge* - the loop is one simple polygon and the area proves the overlap is not
        // counted twice. Its endpoints remain as collinear T-junction vertices, which the triangulator drops.
        assertEquals(8, loops.get(0).length / 2, "six real corners plus two collinear T-junction vertices");
    }

    @Test
    void aConcaveOutlineKeepsItsNotch() {
        // An L: the notch is a real concavity, so the loop must have six corners and its area must exclude the notch.
        List<double[]> loops = PolygonUnion.loops(
                UnionFixtures.union(quad(-2.0D, 0.0D, 2.0D, 1.0D), quad(-2.0D, -1.0D, 0.0D, 0.0D)));

        assertEquals(1, loops.size());
        // Six corners, plus the T-junction where the foot meets the bar's bottom edge - a collinear vertex that the
        // triangulator drops. A convex hull would have four, and would fill the notch.
        assertEquals(7, loops.get(0).length / 2, "the L's corners; a convex hull would have four");
        assertEquals(6.0D, PolygonUnion.area(loops), 1.0E-5D, "4x1 arm plus 2x1 foot, notch excluded");
    }

    @Test
    void aHollowOutlineReportsItsOpeningAsAClockwiseLoop() {
        // Four walls of a square tube: the material is a ring, so the union's boundary is two loops.
        List<ApertureProjection.Triangle> tube = UnionFixtures.union(
                quad(-1.0D, 0.85D, 1.0D, 1.0D),
                quad(-1.0D, -1.0D, 1.0D, -0.85D),
                quad(-1.0D, -0.85D, -0.85D, 0.85D),
                quad(0.85D, -0.85D, 1.0D, 0.85D));
        List<double[]> loops = PolygonUnion.loops(tube);

        assertEquals(2, loops.size(), "the outer edge and the hole");
        long outer = loops.stream().filter(PolygonUnion::isOuter).count();
        assertEquals(1, outer, "exactly one loop encloses the material; the other one is the hole");
        assertEquals(4.0D, PolygonUnion.area(loops), 1.0E-5D,
                "area() reports the loops that enclose the material, i.e. the outer square");
        double holeArea = 0.0D;
        for (double[] loop : loops) {
            if (!PolygonUnion.isOuter(loop)) {
                holeArea = -PolygonUnion.signedArea(loop);
            }
        }
        assertEquals(2.89D, holeArea, 1.0E-5D, "the hole is a clockwise loop of the enclosed area");
        assertEquals(1.11D, PolygonUnion.area(loops) - holeArea, 1.0E-5D,
                "and the material between them is 4 - 2.89");
    }

    @Test
    void twoShapesThatOnlyTouchStayTwoLoopsInsteadOfOneBrokenChain() {
        // A shared corner: the loops meet at a point, which must not be mistaken for one region.
        List<double[]> loops = PolygonUnion.loops(
                UnionFixtures.union(quad(-1.0D, -1.0D, 0.0D, 0.0D), quad(0.0D, 0.0D, 1.0D, 1.0D)));

        assertEquals(2, loops.size(), "two openings that meet at a corner are still two");
        assertEquals(2.0D, PolygonUnion.area(loops), 1.0E-5D);
    }

    @Test
    void aRegularPolygonComesBackWithTheAuthoredCorners() {
        for (int sides : new int[] {3, 5, 8, 12, 64}) {
            List<double[]> loops = PolygonUnion.loops(UnionFixtures.polygon(sides, 1.0D));

            assertEquals(1, loops.size(), sides + "-gon: one loop");
            assertEquals(sides, loops.get(0).length / 2, sides + "-gon: exactly as many corners as segments");
            double analytic = sides / 2.0D * Math.sin(2.0D * Math.PI / sides);
            assertEquals(analytic, PolygonUnion.area(loops), 1.0E-5D,
                    sides + "-gon: the analytic area, not an approximation of it");
        }
    }

    @Test
    void degenerateInputProducesNoLoops() {
        assertTrue(PolygonUnion.loops(null).isEmpty());
        assertTrue(PolygonUnion.loops(List.of()).isEmpty());
        assertTrue(PolygonUnion.loops(List.of(new ApertureProjection.Triangle(0, 0, 1, 0, 2, 0))).isEmpty(),
                "a zero-area triangle encloses nothing");
    }
}
