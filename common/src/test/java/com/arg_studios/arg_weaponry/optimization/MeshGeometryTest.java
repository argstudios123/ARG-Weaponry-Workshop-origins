package com.arg_studios.arg_weaponry.optimization;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The two pieces of mesh geometry the optimization relies on: the corner stream a bulk writer emits, and a mesh's size.
 */
class MeshGeometryTest {

    /** The renderer's own table ({@code MeshVertexWriter.MIRRORED_QUAD_ORDER}). */
    private static final int[] MIRRORED = {0, 2, 1, 1};

    /** Two triangles: (0, 1, 2) and (2, 1, 3) on a unit square. */
    private static BoneMesh square() {
        float[] positions = {0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0};
        float[] normals = {0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1};
        float[] uvs = {0, 0, 1, 0, 0, 1, 1, 1};
        return new BoneMesh(positions, normals, uvs, new int[]{0, 1, 2, 2, 1, 3}, 2, BoneMesh.Source.POLY_MESH);
    }

    @Test
    void theBulkStreamEmitsTheSameCornersAsTheVanillaLoop() {
        BoneMesh mesh = square();
        int[] corners = mesh.quadCornerIndicesUnsafe();

        // The loop of MeshVertexWriter#writeQuads, reduced to the corner it emits.
        List<Integer> vanilla = new ArrayList<>();
        for (int base = 0; base < corners.length; base += 4) {
            for (int offset : MIRRORED) {
                vanilla.add(corners[base + offset]);
            }
        }
        List<Integer> bulk = new ArrayList<>();
        for (int slot = 0; slot < corners.length; slot++) {
            bulk.add(MeshCornerOrder.cornerAt(corners, MIRRORED, slot));
        }

        assertEquals(vanilla, bulk);
        // Spelled out: a, c, b, b for each triangle.
        assertEquals(List.of(0, 2, 1, 1, 2, 3, 1, 1), bulk);
    }

    @Test
    void theDefaultOrderIsAlsoReproduced() {
        int[] corners = square().quadCornerIndicesUnsafe();
        int[] defaultOrder = {0, 1, 2, 2};
        int[] emitted = new int[corners.length];
        for (int slot = 0; slot < corners.length; slot++) {
            emitted[slot] = MeshCornerOrder.cornerAt(corners, defaultOrder, slot);
        }
        assertArrayEquals(new int[]{0, 1, 2, 2, 2, 1, 3, 3}, emitted);
    }

    @Test
    void theSizeIsTheBoundingBoxDiagonal() {
        assertEquals((float) Math.sqrt(2.0), MeshExtent.diagonal(square().positionsUnsafe()), 1.0E-6F);
        assertEquals((float) Math.sqrt(4 + 9 + 36), MeshExtent.diagonal(new float[]{1, 1, 1, 3, -2, 7}), 1.0E-5F);
    }

    @Test
    void anEmptyOrBrokenMeshHasNoSize() {
        assertEquals(0.0F, MeshExtent.diagonal(null));
        assertEquals(0.0F, MeshExtent.diagonal(new float[0]));
        assertEquals(0.0F, MeshExtent.diagonal(new float[]{1, 2}));
        assertEquals(0.0F, MeshExtent.diagonal(new float[]{0, 0, 0, Float.NaN, 0, 0}));
        assertEquals(0.0F, MeshExtent.diagonalOf(null));
    }

    @Test
    void theSizeIsRememberedPerMesh() {
        BoneMesh mesh = square();
        float first = MeshExtent.diagonalOf(mesh);
        float second = MeshExtent.diagonalOf(mesh);

        assertEquals(first, second);
        assertEquals((float) Math.sqrt(2.0), first, 1.0E-6F);
    }
}
