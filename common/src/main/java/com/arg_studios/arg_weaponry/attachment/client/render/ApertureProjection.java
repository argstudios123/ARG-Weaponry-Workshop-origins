package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Stage 1 and 2 of the aperture pipeline: collect the creator's geometry, and project it onto the opening's own plane.
 *
 * <h2>Why the projection is local, and not a screen projection</h2>
 * <p>The reference implementation draws a <em>screen-space</em> mask: it allocates a render target the size of the window,
 * projects the optic's cubes through the hand-pass model-view and projection matrices into normalised device coordinates, and
 * builds a screen polygon it can rasterise. That is the right answer for a mask <em>texture</em>, and it is why that
 * implementation has to sort and de-duplicate screen points on every frame.</p>
 *
 * <p>ARG does not draw a mask texture. Its aperture is a plane of depth-only geometry in the aperture bone's own frame, and
 * the GPU projects it with the same matrices as the rest of the optic. So the silhouette ARG needs is the one in the
 * <strong>bone's local {@code X}/{@code Y}</strong>: view-independent, identical for every camera position, and therefore
 * computable once and cacheable. Projecting to the screen here would add per-frame work and make the result depend on the
 * camera, for no precision at all.</p>
 *
 * <h2>What comes out</h2>
 * <p>One {@link Triangle} per authored triangle, in the opening's plane, wound counter-clockwise so that "inside" is a single
 * consistent winding number and overlaps add up as a union. Degenerate projections (a surface seen exactly edge-on, a
 * repeated vertex) contribute no area and are dropped.</p>
 *
 * <p>Pure: JOML and the parsed model only, in {@code double} precision, so every case is testable headlessly.</p>
 */
public final class ApertureProjection {

    private ApertureProjection() {
    }

    /**
     * One projected triangle, counter-clockwise, in the opening's plane.
     *
     * @param ax corner {@code a}, {@code x}
     * @param ay corner {@code a}, {@code y}
     * @param bx corner {@code b}, {@code x}
     * @param by corner {@code b}, {@code y}
     * @param cx corner {@code c}, {@code x}
     * @param cy corner {@code c}, {@code y}
     */
    public record Triangle(double ax, double ay, double bx, double by, double cx, double cy) {

        /** @return twice the signed area; positive because the winding is normalised. */
        public double doubleArea() {
            return (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        }

        /** @return the triangle's area. */
        public double area() {
            return doubleArea() * 0.5D;
        }

        /**
         * @param x   a point of the plane
         * @param y   a point of the plane
         * @param eps a tolerance, so a point on a shared edge counts as inside
         * @return whether the point lies in the triangle
         */
        public boolean contains(double x, double y, double eps) {
            double d1 = (bx - ax) * (y - ay) - (by - ay) * (x - ax);
            double d2 = (cx - bx) * (y - by) - (cy - by) * (x - bx);
            double d3 = (ax - cx) * (y - cy) - (ay - cy) * (x - cx);
            return d1 >= -eps && d2 >= -eps && d3 >= -eps;
        }
    }

    /**
     * The projected opening.
     *
     * @param triangles the counter-clockwise triangles, in the opening's plane
     * @param minX      the bounding box of every projected corner
     * @param maxX      the bounding box of every projected corner
     * @param minY      the bounding box of every projected corner
     * @param maxY      the bounding box of every projected corner
     * @param maxZ      the largest {@code z} of the collected geometry, in the opening's space
     * @param collected how many authored triangles were read, before degenerate ones were dropped
     */
    public record Projection(List<Triangle> triangles, double minX, double maxX, double minY, double maxY,
                             float maxZ, int collected) {

        public Projection {
            triangles = List.copyOf(triangles);
        }

        /** @return whether nothing with area was projected. */
        public boolean isEmpty() {
            return triangles.isEmpty();
        }

        /** @return the bounding box's larger side. */
        public double extent() {
            return Math.max(maxX - minX, maxY - minY);
        }
    }

    /**
     * Collects the geometry of {@code boneName} and its descendants and projects it onto that bone's {@code X}/{@code Y} plane.
     *
     * <p>Every transform the model carries is applied: the bone's own pivot rotation, its ancestors' rotations and scales, and
     * - because the caller resolves the aperture bone of an attachment model whose pose the renderer already carries - the
     * mount and the nested attachment placement. Sibling bones are never read: only the aperture group's own subtree is part
     * of the opening.</p>
     *
     * @param model    the model
     * @param boneName the aperture bone
     * @return the projection, or {@code null} when the bone does not exist or holds no geometry
     */
    public static Projection collect(WeaponModel model, String boneName) {
        if (model == null || boneName == null) {
            return null;
        }
        ModelBone root = model.bone(boneName);
        if (root == null) {
            return null;
        }
        Matrix4f modelToBone = LensPunch.modelToBone(model, boneName);
        if (!Float.isFinite(modelToBone.m00())) {
            return null;
        }
        List<Vector3f> corners = new ArrayList<>();
        collect(model, root, modelToBone, corners);
        return corners.isEmpty() ? null : of(corners);
    }

    /**
     * Projects a flat list of corners onto the plane, three corners per triangle.
     *
     * @param corners corners in the opening's space
     * @return the projection, or {@code null} when the input is empty
     */
    public static Projection of(List<Vector3f> corners) {
        if (corners == null || corners.isEmpty()) {
            return null;
        }
        List<Triangle> triangles = new ArrayList<>(corners.size() / 3);
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (Vector3f corner : corners) {
            if (corner == null || !Float.isFinite(corner.x) || !Float.isFinite(corner.y)
                    || !Float.isFinite(corner.z)) {
                continue;
            }
            minX = Math.min(minX, corner.x);
            maxX = Math.max(maxX, corner.x);
            minY = Math.min(minY, corner.y);
            maxY = Math.max(maxY, corner.y);
            maxZ = Math.max(maxZ, corner.z);
        }
        for (int index = 0; index + 2 < corners.size(); index += 3) {
            Triangle triangle = of(corners.get(index), corners.get(index + 1), corners.get(index + 2));
            if (triangle != null) {
                triangles.add(triangle);
            }
        }
        return new Projection(triangles, minX, maxX, minY, maxY, maxZ, corners.size() / 3);
    }

    /** @return the counter-clockwise projection of one triangle, or {@code null} when it has no area. */
    private static Triangle of(Vector3f a, Vector3f b, Vector3f c) {
        if (a == null || b == null || c == null) {
            return null;
        }
        double doubleArea = (b.x - a.x) * (double) (c.y - a.y) - (b.y - a.y) * (double) (c.x - a.x);
        // Far below any authored feature (one model unit is 1/16 block); this only removes exact degeneracies.
        if (!(Math.abs(doubleArea) > 1.0E-12D)) {
            return null;
        }
        if (doubleArea > 0.0D) {
            return new Triangle(a.x, a.y, b.x, b.y, c.x, c.y);
        }
        return new Triangle(a.x, a.y, c.x, c.y, b.x, b.y);
    }

    /** Appends the three corners of every triangle of {@code bone} and its descendants, in the aperture bone's space. */
    private static void collect(WeaponModel model, ModelBone bone, Matrix4f modelToBone, List<Vector3f> out) {
        Matrix4f toBone = new Matrix4f(modelToBone).mul(LensPunch.boneToModel(model, bone.name()));
        for (BoneMesh mesh : bone.meshes()) {
            float[] positions = mesh.positionsUnsafe();
            int[] indices = mesh.indicesUnsafe();
            int corners = positions.length / 3;
            if (corners == 0 || indices.length < 3) {
                continue;
            }
            Vector3f[] transformed = new Vector3f[corners];
            for (int corner = 0; corner < corners; corner++) {
                int index = corner * 3;
                transformed[corner] = toBone.transformPosition(
                        new Vector3f(positions[index], positions[index + 1], positions[index + 2]), new Vector3f());
            }
            for (int index = 0; index + 2 < indices.length; index += 3) {
                int a = indices[index];
                int b = indices[index + 1];
                int c = indices[index + 2];
                if (a < 0 || b < 0 || c < 0 || a >= corners || b >= corners || c >= corners) {
                    continue;
                }
                out.add(transformed[a]);
                out.add(transformed[b]);
                out.add(transformed[c]);
            }
        }
        for (ModelBone child : bone.children()) {
            collect(model, child, modelToBone, out);
        }
    }
}
