package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.ApertureSilhouette;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The creator-defined optical opening.
 *
 * <p>Every case here is geometry a creator can author in Blockbench: one cube, several cubes, one mesh, several meshes, a
 * mixture of both, a hollow outline, a concave shape, overlapping components. What is asserted is the <em>silhouette the
 * punch actually covers</em> - the union of the merged quads - so a shape that is present in the model but not in the punch,
 * or the other way round, fails here rather than in game.</p>
 */
class ApertureSilhouetteTest {

    private static final String APERTURE = "scope_aperture";

    @Test
    void aSingleCubePunchesItsWholeRectangle() {
        ApertureSilhouette.Shape shape = buildUnder(APERTURE, box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F));

        assertNotNull(shape);
        assertTrue(shape.quads() > 0);
        assertFalse(shape.fallback(), "a cube closes exactly, so no degraded path is used");
        assertEquals(4.0D, area(shape), 1.0E-5D, "a 2x2 opening covers exactly two by two model units");
        assertTrue(covers(shape, 0.0F, 0.0F), "the centre is open");
        assertTrue(covers(shape, 0.9F, 0.9F), "the corner is open");
        assertFalse(covers(shape, 1.4F, 0.0F), "outside the cube nothing is punched");
    }

    @Test
    void severalCubesCombineIntoOneOpeningWithoutDoublingUp() {
        // Two overlapping squares: the union is 3 wide and 2 tall, not the 4 their areas add up to.
        ApertureSilhouette.Shape shape = buildUnder(APERTURE,
                box(-1.5F, -1.0F, 0.5F, 1.0F, 4.0F, 4.2F),
                box(-0.5F, -1.0F, 1.5F, 1.0F, 4.0F, 4.2F));

        assertNotNull(shape);
        assertEquals(6.0D, area(shape), 1.0E-5D,
                "the union of two 2x2 squares overlapping by 1x2 is exactly 6, shared middle counted once");
        assertTrue(covers(shape, 0.0F, 0.0F), "the overlap is open");
        assertTrue(covers(shape, -1.2F, 0.5F));
        assertTrue(covers(shape, 1.2F, 0.5F));
        assertFalse(covers(shape, 1.2F, 1.4F));
    }

    @Test
    void aSingleMeshPunchesTheShapeItsTrianglesDescribe() {
        ApertureSilhouette.Shape shape = buildUnder(APERTURE, regularPolygon(6, 1.0F, 4.1F));

        assertNotNull(shape);
        assertFalse(shape.fallback());
        assertTrue(covers(shape, 0.0F, 0.0F), "a hexagon is open in the middle");
        assertFalse(covers(shape, 0.95F, 0.0F), "a hexagon does not fill its bounding box");
        // The hexagon's exact area, not an approximation of it: the boundary is the authored mesh, not a grid.
        assertEquals(3.0D * Math.sqrt(3.0D) / 2.0D, area(shape), 1.0E-5D,
                "the analytic area of a regular hexagon with circumradius 1");
    }

    @Test
    void severalMeshesCombineIntoOneOpening() {
        ApertureSilhouette.Shape shape = buildUnder(APERTURE,
                regularPolygon(4, 0.8F, 4.1F),
                shifted(regularPolygon(4, 0.8F, 4.1F), 1.2F, 0.0F));

        assertNotNull(shape);
        assertTrue(covers(shape, -0.3F, 0.0F));
        assertTrue(covers(shape, 1.5F, 0.0F), "the second mesh is part of the same opening");
        assertFalse(covers(shape, 0.6F, 0.75F), "and the gap between them stays closed");
    }

    @Test
    void cubesAndMeshesCombineIntoOneOpening() {
        ApertureSilhouette.Shape shape = buildUnder(APERTURE,
                box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F),
                shifted(regularPolygon(4, 1.0F, 4.1F), 2.0F, 0.0F));

        assertNotNull(shape);
        assertTrue(covers(shape, 0.0F, 0.0F), "the cube half");
        assertTrue(covers(shape, 2.0F, 0.0F), "the mesh half");
        assertTrue(covers(shape, 1.0F, 0.0F), "the diamond's left corner reaches the cube's edge");
    }

    @Test
    void aConcaveOutlineKeepsItsNotch() {
        // An L: a bar across the top plus a foot under its left half. The notch at the lower right must stay closed.
        ApertureSilhouette.Shape shape = buildUnder(APERTURE,
                box(-2.0F, 0.0F, 2.0F, 1.0F, 4.0F, 4.2F),
                box(-2.0F, -1.0F, 0.0F, 0.0F, 4.0F, 4.2F));

        assertNotNull(shape);
        assertTrue(covers(shape, -1.5F, -0.5F), "the foot of the L is open");
        assertTrue(covers(shape, 1.5F, 0.5F), "the arm of the L is open");
        assertFalse(covers(shape, 1.5F, -0.5F), "the notch is not part of the opening");
    }

    @Test
    void aHollowOutlinePunchesTheOpeningItEncloses() {
        // A square tube: four thin walls and nothing in the middle. The opening it describes is the whole square, so the
        // interior is filled rather than punched as a rim.
        ApertureSilhouette.Shape shape = buildUnder(APERTURE,
                box(-1.0F, 0.85F, 1.0F, 1.0F, 4.0F, 4.2F),
                box(-1.0F, -1.0F, 1.0F, -0.85F, 4.0F, 4.2F),
                box(-1.0F, -0.85F, -0.85F, 0.85F, 4.0F, 4.2F),
                box(0.85F, -0.85F, 1.0F, 0.85F, 4.0F, 4.2F));

        assertNotNull(shape);
        assertTrue(covers(shape, 0.0F, 0.0F), "the enclosed middle is open, not just the rim");
        assertEquals(4.0D, area(shape), 1.0E-5D, "the whole 2x2 square: the enclosed hole is part of the opening");
    }

    @Test
    void aGroupWithNoGeometryIsRejectedInsteadOfGuessedAt() {
        assertNull(ApertureSilhouette.build(model(new ModelBone(APERTURE, "root", Vec3.ZERO, Vec3.ZERO,
                List.of(), List.of())), APERTURE), "an anchor bone opens nothing");
        assertNull(ApertureSilhouette.build(modelUnder(box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F)), "not_there"),
                "a missing bone opens nothing");
        assertNull(ApertureSilhouette.build(null, APERTURE));
        assertNull(ApertureSilhouette.build(modelUnder(box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F)), null));
    }

    @Test
    void aGroupWithNoExtentIsRejected() {
        // A single degenerate triangle: it covers no cell, so there is no area to open and nothing is guessed at.
        BoneMesh dot = new BoneMesh(new float[] {0, 0, 4, 0, 0, 4, 0, 0, 4}, new float[9], new float[6],
                new int[] {0, 1, 2}, 1, BoneMesh.Source.POLY_MESH);

        assertNull(ApertureSilhouette.build(model(new ModelBone(APERTURE, "root", Vec3.ZERO, Vec3.ZERO,
                List.of(dot), List.of())), APERTURE));
    }

    @Test
    void childBonesArePartOfTheOpeningAndSiblingsAreNot() {
        ModelBone child = new ModelBone("cylinder", APERTURE, Vec3.ZERO, Vec3.ZERO,
                List.of(shifted(box(-0.5F, -0.5F, 0.5F, 0.5F, 4.0F, 4.2F), 1.5F, 0.0F)), List.of());
        ModelBone aperture = new ModelBone(APERTURE, "root", Vec3.ZERO, Vec3.ZERO,
                List.of(box(-0.5F, -0.5F, 0.5F, 0.5F, 4.0F, 4.2F)), List.of(child));
        ModelBone ring = new ModelBone("scope_aperture_ring", "root", Vec3.ZERO, Vec3.ZERO,
                List.of(box(-3.0F, -3.0F, -2.0F, 3.0F, 4.0F, 4.2F)), List.of());
        ApertureSilhouette.Shape shape = ApertureSilhouette.build(model(aperture, child, ring), APERTURE);

        assertNotNull(shape);
        assertTrue(covers(shape, 0.0F, 0.0F));
        assertTrue(covers(shape, 1.5F, 0.0F), "the child group's geometry is part of the opening");
        assertFalse(covers(shape, -2.5F, 0.0F), "the ring beside the aperture is not part of the opening");
    }

    @Test
    void theShapeIsExpressedInTheApertureBonesOwnSpace() {
        // The aperture bone sits at a pivot far from the origin and its parent is rotated; the silhouette must still be the
        // authored local rectangle, because the renderer applies the bone chain to the punch exactly as it does to the model.
        ModelBone aperture = new ModelBone(APERTURE, "root", new Vec3(12.0F, -4.0F, 7.0F), Vec3.ZERO,
                List.of(box(-1.0F, -1.0F, 1.0F, 1.0F, 0.0F, 0.2F)), List.of());
        ModelBone root = new ModelBone("root", null, Vec3.ZERO, new Vec3(0.0F, 90.0F, 0.0F),
                List.of(), List.of(aperture));
        ApertureSilhouette.Shape shape = ApertureSilhouette.build(model(root, aperture), APERTURE);

        assertNotNull(shape);
        assertEquals(-1.0F, shape.minX(), 0.05F, "the punch is the bone's local rectangle, not a world-space projection");
        assertEquals(1.0F, shape.maxX(), 0.05F);
        assertEquals(-1.0F, shape.minY(), 0.05F);
        assertEquals(1.0F, shape.maxY(), 0.05F);
    }

    @Test
    void thePlaneSitsInFrontOfEverythingTheOpticPutsBehindTheOpening() {
        // The ocular end reaches much further towards the eye than the aperture plate; the punch has to sit in front of that,
        // or the tube's own interior would cover the world it is meant to reveal.
        ModelBone aperture = new ModelBone(APERTURE, "root", Vec3.ZERO, Vec3.ZERO,
                List.of(box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F)), List.of());
        ModelBone ocular = new ModelBone("ocular", "root", Vec3.ZERO, Vec3.ZERO,
                List.of(box(-0.4F, -0.4F, 0.4F, 0.4F, 9.0F, 9.5F)), List.of());
        ApertureSilhouette.Shape shape = ApertureSilhouette.build(model(aperture, ocular), APERTURE);

        assertNotNull(shape);
        assertTrue(shape.planeZ() > 9.5F, "in front of the ocular end, not merely at the aperture plate");
        assertEquals(9.5F + ApertureSilhouette.MARGIN, shape.planeZ(), 1.0E-3F);
    }

    @Test
    void theSameModelProducesTheSameShapeEveryTime() {
        WeaponModel model = modelUnder(box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F),
                shifted(regularPolygon(6, 1.0F, 4.1F), 0.4F, 0.0F));

        ApertureSilhouette.Shape first = ApertureSilhouette.build(model, APERTURE);
        ApertureSilhouette.Shape second = ApertureSilhouette.build(model, APERTURE);

        assertNotNull(first);
        assertNotNull(second);
        assertEquals(first.quads(), second.quads());
        assertEquals(first.planeZ(), second.planeZ(), 0.0F);
        for (int index = 0; index < first.vertices().length; index++) {
            assertEquals(first.vertices()[index], second.vertices()[index], 0.0F,
                    "the shape is a pure function of the model, so a cache can only ever replay it");
        }
    }

    @Test
    void aCurvedApertureKeepsTheAuthoredSegmentCountAndRadius() {
        // The whole point of the exact pipeline: a 64-segment circle must come out as 64 exact vertices on the radius, not
        // as 128 raster steps. A grid can only place a boundary on a cell edge; a union of the authored triangles cannot.
        ApertureSilhouette.Shape shape = buildUnder(APERTURE, regularPolygon(64, 1.0F, 4.1F));

        assertNotNull(shape);
        assertFalse(shape.fallback());
        java.util.List<double[]> corners = corners(shape);
        assertEquals(64, corners.size(), "one boundary vertex per authored segment, no invented ones");
        for (double[] corner : corners) {
            double radius = Math.hypot(corner[0], corner[1]);
            assertEquals(1.0D, radius, 1.0E-6D, "every boundary vertex sits exactly on the authored circle");
        }
        // 64-gon area: (n/2) r^2 sin(2*pi/n). The analytic value, to a tenth of a thousandth.
        double analytic = 32.0D * Math.sin(2.0D * Math.PI / 64.0D);
        assertEquals(analytic, area(shape), 1.0E-5D, "the opening is the authored polygon, not its grid image");
        assertTrue(Math.abs(area(shape) - Math.PI) < 1.0E-2D, "and it is within a hundredth of the true circle");
    }

    @Test
    void anOctagonHasEightExactCorners() {
        ApertureSilhouette.Shape shape = buildUnder(APERTURE, regularPolygon(8, 1.0F, 4.1F));

        assertNotNull(shape);
        assertEquals(8, corners(shape).size());
        assertEquals(4.0D * Math.sin(Math.PI / 4.0D), area(shape), 1.0E-5D,
                "the analytic area of a regular octagon with circumradius 1");
    }

    @Test
    void aRotatedApertureFollowsItsOwnRotation() {
        // A square rotated by 45 degrees about the aperture bone's axis becomes a diamond: same area, different corners.
        ApertureSilhouette.Shape shape = buildUnder(APERTURE, rotated(box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F), 45.0F));

        assertNotNull(shape);
        assertEquals(4.0D, area(shape), 1.0E-4D, "a rotation cannot change the area");
        assertEquals(2.0D * Math.sqrt(2.0D), shape.maxX() - shape.minX(), 1.0E-4D,
                "the rotated square's bounding box is its diagonal");
        assertTrue(covers(shape, 0.0F, 1.3F), "the top corner of the diamond is open");
        assertFalse(covers(shape, 0.95F, 0.95F), "the square's own corner is not part of the diamond");
    }

    @Test
    void aScaledApertureScalesItsAreaAndATranslatedOneKeepsIt() {
        ApertureSilhouette.Shape scaled = buildUnder(APERTURE, scaledMesh(box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F), 2.0F));
        ApertureSilhouette.Shape moved = buildUnder(APERTURE, shifted(box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F), 3.0F, -2.0F));

        assertNotNull(scaled);
        assertNotNull(moved);
        assertEquals(16.0D, area(scaled), 1.0E-6D, "scaling by two quadruples the area");
        assertEquals(4.0D, area(moved), 1.0E-6D, "moving cannot change it");
        assertEquals(2.0D, moved.minX(), 1.0E-6D, "the translated opening is where it was authored");
        assertEquals(4.0D, moved.maxX(), 1.0E-6D);
    }

    @Test
    void aRotatedBoneKeepsItsLocalOpeningBecauseTheRendererAppliesTheRotation() {
        // The silhouette is expressed in the aperture bone's *own* space and submitted through that same bone chain, so a
        // rotated bone rotates the punch exactly as it rotates the model. Expressing the rotation here as well would apply it
        // twice - the defect the first version of this pass had with camera space.
        ModelBone aperture = new ModelBone(APERTURE, "root", Vec3.ZERO, new Vec3(0.0F, 0.0F, 45.0F),
                List.of(box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F)), List.of());
        ModelBone root = new ModelBone("root", null, Vec3.ZERO, Vec3.ZERO, List.of(), List.of(aperture));
        ApertureSilhouette.Shape shape = ApertureSilhouette.build(model(root, aperture), APERTURE);

        assertNotNull(shape);
        assertEquals(4.0D, area(shape), 1.0E-5D, "the authored local rectangle, unchanged by its own bone rotation");
        assertEquals(2.0D, shape.maxX() - shape.minX(), 1.0E-5D);
        assertEquals(2.0D, shape.maxY() - shape.minY(), 1.0E-5D);
    }

    @Test
    void aRotatedChildMeshStillRotatesTheOpening() {
        // A child part rotated inside the group *is* part of the local geometry, so it does change the silhouette.
        ModelBone child = new ModelBone("cylinder", APERTURE, Vec3.ZERO, new Vec3(0.0F, 0.0F, 45.0F),
                List.of(box(-1.0F, -1.0F, 1.0F, 1.0F, 4.0F, 4.2F)), List.of());
        ModelBone aperture = new ModelBone(APERTURE, "root", Vec3.ZERO, Vec3.ZERO, List.of(), List.of(child));

        ApertureSilhouette.Shape shape = ApertureSilhouette.build(model(aperture, child), APERTURE);

        assertNotNull(shape);
        assertEquals(4.0D, area(shape), 1.0E-4D);
        assertEquals(2.0D * Math.sqrt(2.0D), shape.maxX() - shape.minX(), 1.0E-4D,
                "the child's authored rotation is part of the opening's local shape");
    }

    // --- fixtures ---------------------------------------------------------------------------------------------------

    /** @return the punch's covered area, from its own triangles. */
    private static double area(ApertureSilhouette.Shape shape) {
        double total = 0.0D;
        float[] vertices = shape.vertices();
        for (int quad = 0; quad < shape.quads(); quad++) {
            int index = quad * 12;
            double ax = vertices[index];
            double ay = vertices[index + 1];
            double bx = vertices[index + 3];
            double by = vertices[index + 4];
            double cx = vertices[index + 6];
            double cy = vertices[index + 7];
            total += Math.abs((bx - ax) * (cy - ay) - (by - ay) * (cx - ax)) * 0.5D;
        }
        return total;
    }

    /** @return whether the punch covers a point of the aperture bone's space. */
    private static boolean covers(ApertureSilhouette.Shape shape, float x, float y) {
        if (shape == null) {
            return false;
        }
        float[] vertices = shape.vertices();
        for (int quad = 0; quad < shape.quads(); quad++) {
            int index = quad * 12;
            double ax = vertices[index];
            double ay = vertices[index + 1];
            double bx = vertices[index + 3];
            double by = vertices[index + 4];
            double cx = vertices[index + 6];
            double cy = vertices[index + 7];
            double d1 = (bx - ax) * (y - ay) - (by - ay) * (x - ax);
            double d2 = (cx - bx) * (y - by) - (cy - by) * (x - bx);
            double d3 = (ax - cx) * (y - cy) - (ay - cy) * (x - cx);
            boolean positive = d1 >= 0.0D && d2 >= 0.0D && d3 >= 0.0D;
            boolean negative = d1 <= 0.0D && d2 <= 0.0D && d3 <= 0.0D;
            if (positive || negative) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param shape the punch
     * @return every distinct corner the punch emits
     */
    private static java.util.List<double[]> corners(ApertureSilhouette.Shape shape) {
        java.util.List<double[]> corners = new java.util.ArrayList<>();
        for (int quad = 0; quad < shape.quads(); quad++) {
            int index = quad * 12;
            for (int corner = 0; corner < 3; corner++) {
                double x = shape.vertices()[index + corner * 3];
                double y = shape.vertices()[index + corner * 3 + 1];
                boolean seen = false;
                for (double[] existing : corners) {
                    if (Math.abs(existing[0] - x) < 1.0E-6D && Math.abs(existing[1] - y) < 1.0E-6D) {
                        seen = true;
                        break;
                    }
                }
                if (!seen) {
                    corners.add(new double[] {x, y});
                }
            }
        }
        return corners;
    }

    private static ApertureSilhouette.Shape buildUnder(String boneName, BoneMesh... meshes) {
        return ApertureSilhouette.build(modelUnder(meshes), boneName);
    }

    /** @return a model whose single bone is the aperture, carrying the given geometry. */
    private static WeaponModel modelUnder(BoneMesh... meshes) {
        return model(new ModelBone(APERTURE, "root", Vec3.ZERO, Vec3.ZERO, List.of(meshes), List.of()));
    }

    private static WeaponModel model(ModelBone... bones) {
        List<ModelBone> ordered = new ArrayList<>(List.of(bones));
        List<ModelBone> roots = new ArrayList<>();
        for (ModelBone bone : bones) {
            if (bone.parent() == null) {
                roots.add(bone);
            }
        }
        return new WeaponModel(new ResourceId("arg_pack", "aperture_test"), "geometry.aperture_test", "1.16.0",
                64, 64, ordered, roots, 0, 0);
    }

    /** @return a closed axis-aligned box, whose silhouette is exactly its rectangle. */
    private static BoneMesh box(float minX, float minY, float maxX, float maxY, float minZ, float maxZ) {
        float[] positions = new float[] {
                minX, minY, minZ, maxX, minY, minZ, maxX, maxY, minZ, minX, maxY, minZ,
                minX, minY, maxZ, maxX, minY, maxZ, maxX, maxY, maxZ, minX, maxY, maxZ};
        int[] indices = new int[] {
                0, 1, 2, 0, 2, 3,
                4, 5, 6, 4, 6, 7,
                0, 1, 5, 0, 5, 4,
                3, 2, 6, 3, 6, 7,
                1, 2, 6, 1, 6, 5,
                0, 3, 7, 0, 7, 4};
        return new BoneMesh(positions, new float[positions.length], new float[positions.length / 3 * 2], indices,
                6, BoneMesh.Source.CUBE);
    }

    /** @return a flat regular polygon as a triangle fan, which is how a creator's custom mesh usually arrives. */
    private static BoneMesh regularPolygon(int sides, float radius, float z) {
        float[] positions = new float[(sides + 1) * 3];
        positions[2] = z;
        for (int side = 0; side < sides; side++) {
            double angle = Math.PI * 2.0D * side / sides + Math.PI / 2.0D;
            positions[(side + 1) * 3] = (float) Math.cos(angle) * radius;
            positions[(side + 1) * 3 + 1] = (float) Math.sin(angle) * radius;
            positions[(side + 1) * 3 + 2] = z;
        }
        int[] indices = new int[sides * 3];
        for (int side = 0; side < sides; side++) {
            indices[side * 3] = 0;
            indices[side * 3 + 1] = side + 1;
            indices[side * 3 + 2] = (side + 1) % sides + 1;
        }
        return new BoneMesh(positions, new float[positions.length], new float[positions.length / 3 * 2], indices,
                sides, BoneMesh.Source.POLY_MESH);
    }

    /** @return the same mesh moved sideways, as a second component of the same group would be. */
    private static BoneMesh shifted(BoneMesh mesh, float dx, float dy) {
        float[] positions = mesh.positionsUnsafe().clone();
        for (int index = 0; index < positions.length; index += 3) {
            positions[index] += dx;
            positions[index + 1] += dy;
        }
        return new BoneMesh(positions, mesh.normalsUnsafe(), mesh.uvsUnsafe(), mesh.indicesUnsafe(),
                mesh.polygonCount(), mesh.source());
    }

    /** @return the same mesh rotated about the opening's axis, as a rotated bone or a rotated part would be. */
    private static BoneMesh rotated(BoneMesh mesh, double degrees) {
        double radians = Math.toRadians(degrees);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        float[] positions = mesh.positionsUnsafe().clone();
        for (int index = 0; index < positions.length; index += 3) {
            double x = positions[index];
            double y = positions[index + 1];
            positions[index] = (float) (x * cos - y * sin);
            positions[index + 1] = (float) (x * sin + y * cos);
        }
        return new BoneMesh(positions, mesh.normalsUnsafe(), mesh.uvsUnsafe(), mesh.indicesUnsafe(),
                mesh.polygonCount(), mesh.source());
    }

    /** @return the same mesh scaled in the opening's plane. */
    private static BoneMesh scaledMesh(BoneMesh mesh, float factor) {
        float[] positions = mesh.positionsUnsafe().clone();
        for (int index = 0; index < positions.length; index += 3) {
            positions[index] *= factor;
            positions[index + 1] *= factor;
        }
        return new BoneMesh(positions, mesh.normalsUnsafe(), mesh.uvsUnsafe(), mesh.indicesUnsafe(),
                mesh.polygonCount(), mesh.source());
    }
}

