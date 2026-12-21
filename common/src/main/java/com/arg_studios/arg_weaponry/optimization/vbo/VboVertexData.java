package com.arg_studios.arg_weaponry.optimization.vbo;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Packs a mesh once into the vertex layout kept on the GPU.
 *
 * <h2>Layout (24 bytes per vertex, little-endian)</h2>
 * <pre>
 *  0  Position  3 x float32   bone-local, as parsed
 * 12  UV0       2 x float32
 * 20  Normal    4 x snorm8    x, y, z, 0 - bone-local, packed like BufferBuilder#setNormal
 * </pre>
 * <p>Colour, overlay and light are left out: they are the same for every vertex of one draw, so the shader takes them from
 * the per-draw transform block instead (see {@code weapon_vbo.vsh}).</p>
 *
 * <h2>Order</h2>
 * <p>A plain triangle list, three vertices per triangle, in the winding the vanilla path produces. That path writes each
 * triangle as the four corners {@code cornerOrder} picks from the mesh's quad-corner table, and the quad index pattern
 * ({@code 0 1 2, 2 3 0}) turns those four into one real triangle made of the first three - so the first three corners of each
 * group are exactly the triangle, in the same winding, that face culling and per-face lighting see on the vanilla path.</p>
 *
 * <p>No Minecraft type is used, so the packing is testable on its own.</p>
 */
public final class VboVertexData {

    /** Bytes per vertex. */
    public static final int STRIDE = 24;

    static final int OFFSET_POSITION = 0;
    static final int OFFSET_UV = 12;
    static final int OFFSET_NORMAL = 20;

    private VboVertexData() {
    }

    /**
     * @param mesh the mesh
     * @return the number of vertices {@link #pack} writes for it
     */
    public static int vertexCount(BoneMesh mesh) {
        return mesh.triangleCount() * 3;
    }

    /**
     * Packs a mesh.
     *
     * @param mesh        the mesh
     * @param cornerOrder the renderer's corner order within each primitive of four, e.g. {@code {0, 2, 1, 1}}
     * @return a heap buffer of {@code vertexCount(mesh) * STRIDE} bytes, position 0, little-endian
     */
    public static ByteBuffer pack(BoneMesh mesh, int[] cornerOrder) {
        int[] corners = mesh.quadCornerIndicesUnsafe();
        float[] positions = mesh.positionsUnsafe();
        float[] normals = mesh.normalsUnsafe();
        float[] uvs = mesh.uvsUnsafe();
        int triangles = corners.length / 4;
        ByteBuffer data = ByteBuffer.allocate(triangles * 3 * STRIDE).order(ByteOrder.LITTLE_ENDIAN);
        for (int triangle = 0; triangle < triangles; triangle++) {
            int base = triangle * 4;
            for (int k = 0; k < 3; k++) {
                int corner = corners[base + cornerOrder[k]];
                int p = corner * 3;
                int uv = corner * 2;
                data.putFloat(positions[p]).putFloat(positions[p + 1]).putFloat(positions[p + 2]);
                data.putFloat(uvs[uv]).putFloat(uvs[uv + 1]);
                data.put(normalByte(normals[p])).put(normalByte(normals[p + 1])).put(normalByte(normals[p + 2]))
                        .put((byte) 0);
            }
        }
        data.flip();
        return data;
    }

    /**
     * Packs a mesh with a transform applied, appending to {@code out}: used to bake several meshes of one weapon into a
     * single buffer in the weapon's own space.
     *
     * <p>Positions get {@code position}; normals get {@code normal} (the inverse transpose of the position matrix's linear
     * part, so non-uniform scale and mirroring are handled as {@code PoseStack} handles them) and are normalised again
     * before packing. The order and winding are those of {@link #pack}.</p>
     *
     * @param mesh        the mesh
     * @param cornerOrder the renderer's corner order
     * @param position    the transform for positions
     * @param normal      the transform for normals
     * @param out         a little-endian buffer with at least {@code vertexCount(mesh) * STRIDE} bytes remaining
     */
    public static void packTransformed(BoneMesh mesh, int[] cornerOrder, org.joml.Matrix4fc position,
                                       org.joml.Matrix3fc normal, ByteBuffer out) {
        int[] corners = mesh.quadCornerIndicesUnsafe();
        float[] positions = mesh.positionsUnsafe();
        float[] normals = mesh.normalsUnsafe();
        float[] uvs = mesh.uvsUnsafe();
        int triangles = corners.length / 4;
        for (int triangle = 0; triangle < triangles; triangle++) {
            int base = triangle * 4;
            for (int k = 0; k < 3; k++) {
                int corner = corners[base + cornerOrder[k]];
                int p = corner * 3;
                int uv = corner * 2;
                float x = positions[p];
                float y = positions[p + 1];
                float z = positions[p + 2];
                out.putFloat(position.m00() * x + position.m10() * y + position.m20() * z + position.m30());
                out.putFloat(position.m01() * x + position.m11() * y + position.m21() * z + position.m31());
                out.putFloat(position.m02() * x + position.m12() * y + position.m22() * z + position.m32());
                out.putFloat(uvs[uv]).putFloat(uvs[uv + 1]);
                float nx = normals[p];
                float ny = normals[p + 1];
                float nz = normals[p + 2];
                float tx = normal.m00() * nx + normal.m10() * ny + normal.m20() * nz;
                float ty = normal.m01() * nx + normal.m11() * ny + normal.m21() * nz;
                float tz = normal.m02() * nx + normal.m12() * ny + normal.m22() * nz;
                float length = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                if (length > 0.0F) {
                    tx /= length;
                    ty /= length;
                    tz /= length;
                }
                out.put(normalByte(tx)).put(normalByte(ty)).put(normalByte(tz)).put((byte) 0);
            }
        }
    }

    /** The clamp-and-scale rule of {@code BufferBuilder#setNormal}. */
    static byte normalByte(float component) {
        float clamped = component < -1.0F ? -1.0F : Math.min(component, 1.0F);
        return (byte) (int) (clamped * 127.0F);
    }
}
