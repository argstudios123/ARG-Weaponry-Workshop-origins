package com.arg_studios.arg_weaponry.optimization.vbo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

/**
 * The GPU copy of a mesh: its layout, its triangle order and winding, and its normal packing.
 */
class VboVertexDataTest {

    /** The renderer's own table ({@code MeshVertexWriter.MIRRORED_QUAD_ORDER}). */
    private static final int[] MIRRORED = {0, 2, 1, 1};

    /** Two triangles on a unit square: (0, 1, 2) and (2, 1, 3), with distinct normals and UVs per corner. */
    private static BoneMesh square() {
        float[] positions = {0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0};
        float[] normals = {0, 0, 1, 0, 0, -1, 1, 0, 0, 0, 1, 0};
        float[] uvs = {0, 0, 1, 0, 0, 1, 1, 1};
        return new BoneMesh(positions, normals, uvs, new int[]{0, 1, 2, 2, 1, 3}, 2, BoneMesh.Source.POLY_MESH);
    }

    @Test
    void threeVerticesPerTriangleOf24Bytes() {
        BoneMesh mesh = square();
        ByteBuffer data = VboVertexData.pack(mesh, MIRRORED);

        assertEquals(6, VboVertexData.vertexCount(mesh));
        assertEquals(6 * 24, data.remaining());
        assertEquals(24, VboVertexData.STRIDE);
        assertEquals(ByteOrder.LITTLE_ENDIAN, data.order());
    }

    @Test
    void eachTriangleKeepsTheWindingTheVanillaPathDraws() {
        // The vanilla path emits a, c, b, b per triangle and the quad index pattern draws (a, c, b) of it.
        ByteBuffer data = VboVertexData.pack(square(), MIRRORED);

        assertEquals(java.util.List.of(0, 2, 1, 2, 3, 1), cornersOf(data));
    }

    @Test
    void positionsUvsAndNormalsAreStoredAsParsed() {
        ByteBuffer data = VboVertexData.pack(square(), MIRRORED);
        // Second vertex of the first triangle is corner 2: position (0, 1, 0), UV (0, 1), normal (1, 0, 0).
        int base = VboVertexData.STRIDE;
        assertEquals(0.0F, data.getFloat(base + VboVertexData.OFFSET_POSITION));
        assertEquals(1.0F, data.getFloat(base + VboVertexData.OFFSET_POSITION + 4));
        assertEquals(0.0F, data.getFloat(base + VboVertexData.OFFSET_POSITION + 8));
        assertEquals(0.0F, data.getFloat(base + VboVertexData.OFFSET_UV));
        assertEquals(1.0F, data.getFloat(base + VboVertexData.OFFSET_UV + 4));
        assertEquals(127, data.get(base + VboVertexData.OFFSET_NORMAL));
        assertEquals(0, data.get(base + VboVertexData.OFFSET_NORMAL + 1));
        assertEquals(0, data.get(base + VboVertexData.OFFSET_NORMAL + 2));
        assertEquals(0, data.get(base + VboVertexData.OFFSET_NORMAL + 3));
    }

    @Test
    void normalsArePackedLikeBufferBuilder() {
        assertEquals(127, VboVertexData.normalByte(1.0F));
        assertEquals(-127, VboVertexData.normalByte(-1.0F));
        assertEquals(127, VboVertexData.normalByte(5.0F));
        assertEquals(-127, VboVertexData.normalByte(-5.0F));
        assertEquals(63, VboVertexData.normalByte(0.5F));
        assertEquals(0, VboVertexData.normalByte(Float.NaN));
    }

    @Test
    void anEmptyMeshPacksToNothing() {
        BoneMesh empty = new BoneMesh(new float[0], new float[0], new float[0], new int[0], 0, BoneMesh.Source.CUBE);
        assertEquals(0, VboVertexData.pack(empty, MIRRORED).remaining());
        assertEquals(0, VboVertexData.vertexCount(empty));
    }

    @Test
    void anIdentityTransformBakesExactlyThePlainLayout() {
        BoneMesh mesh = square();
        ByteBuffer baked = ByteBuffer.allocate(VboVertexData.vertexCount(mesh) * VboVertexData.STRIDE)
                .order(ByteOrder.LITTLE_ENDIAN);
        VboVertexData.packTransformed(mesh, MIRRORED, new org.joml.Matrix4f(), new org.joml.Matrix3f(), baked);
        baked.flip();

        assertEquals(VboVertexData.pack(mesh, MIRRORED), baked);
    }

    @Test
    void bakingAppliesThePartsTransformAndAppends() {
        BoneMesh mesh = square();
        int bytes = VboVertexData.vertexCount(mesh) * VboVertexData.STRIDE;
        ByteBuffer baked = ByteBuffer.allocate(bytes * 2).order(ByteOrder.LITTLE_ENDIAN);
        // Two parts in one buffer: the second moved by (10, 0, 0) and turned 90 degrees about Z.
        VboVertexData.packTransformed(mesh, MIRRORED, new org.joml.Matrix4f(), new org.joml.Matrix3f(), baked);
        org.joml.Matrix4f moved = new org.joml.Matrix4f().translation(10, 0, 0).rotateZ((float) (Math.PI / 2));
        org.joml.Matrix3f movedNormal = new org.joml.Matrix3f().set(moved).invert().transpose();
        VboVertexData.packTransformed(mesh, MIRRORED, moved, movedNormal, baked);
        baked.flip();

        assertEquals(bytes * 2, baked.remaining());
        // Second part, second vertex is corner 2 at (0, 1, 0): turned to (-1, 0, 0), moved to (9, 0, 0).
        int vertex = bytes + VboVertexData.STRIDE;
        assertEquals(9.0F, baked.getFloat(vertex), 1.0E-5F);
        assertEquals(0.0F, baked.getFloat(vertex + 4), 1.0E-5F);
        // Its normal (1, 0, 0) turns to (0, 1, 0).
        assertEquals(0, baked.get(vertex + VboVertexData.OFFSET_NORMAL));
        assertEquals(127, baked.get(vertex + VboVertexData.OFFSET_NORMAL + 1));
    }

    @Test
    void normalsStayPerpendicularUnderNonUniformScale() {
        // A slanted face: normal (1, 1, 0)/sqrt2. Squashed to half height, the true normal leans to (1, 2, 0)/sqrt5.
        float n = (float) (1.0 / Math.sqrt(2.0));
        BoneMesh slanted = new BoneMesh(new float[]{0, 0, 0, 1, 0, 0, 0, 1, 0}, new float[]{n, n, 0, n, n, 0, n, n, 0},
                new float[]{0, 0, 1, 0, 0, 1}, new int[]{0, 1, 2}, 1, BoneMesh.Source.POLY_MESH);
        org.joml.Matrix4f squash = new org.joml.Matrix4f().scaling(1, 0.5F, 1);
        ByteBuffer baked = ByteBuffer.allocate(3 * VboVertexData.STRIDE).order(ByteOrder.LITTLE_ENDIAN);
        VboVertexData.packTransformed(slanted, MIRRORED, squash, new org.joml.Matrix3f().set(squash).invert().transpose(),
                baked);

        assertEquals(VboVertexData.normalByte((float) (1 / Math.sqrt(5))), baked.get(VboVertexData.OFFSET_NORMAL));
        assertEquals(VboVertexData.normalByte((float) (2 / Math.sqrt(5))), baked.get(VboVertexData.OFFSET_NORMAL + 1));
    }

    /** Recovers which corner each packed vertex came from, by its position on the unit square. */
    private static java.util.List<Integer> cornersOf(ByteBuffer data) {
        java.util.List<Integer> corners = new java.util.ArrayList<>();
        for (int offset = 0; offset < data.remaining(); offset += VboVertexData.STRIDE) {
            int x = Math.round(data.getFloat(offset));
            int y = Math.round(data.getFloat(offset + 4));
            corners.add(x + 2 * y);
        }
        return corners;
    }
}
