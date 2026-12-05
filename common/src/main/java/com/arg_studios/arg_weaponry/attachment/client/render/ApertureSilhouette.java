package com.arg_studios.arg_weaponry.attachment.client.render;

import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

import java.util.ArrayList;
import java.util.List;

/**
 * The creator-defined optical opening, as exact punch geometry.
 *
 * <h2>Input</h2>
 * <p>Any group of Blockbench geometry - one cube, several cubes, one mesh, several meshes, or a mixture - under the
 * {@code scope_aperture} bone (or whatever {@code aperture_bone} names). Every triangle of the group and of its descendants is
 * taken, transformed into the aperture bone's own space, and combined into <strong>one</strong> opening: overlapping
 * components, shared edges and duplicate surfaces merge, so an overlap can never leave a hole.</p>
 *
 * <h2>The pipeline, stage by stage</h2>
 * <ol>
 *   <li>{@link ApertureProjection} - collect the group's triangles and project them onto the opening's plane. The projection
 *   is <em>local</em>: the GPU already applies the model-view and projection matrices to the punch, so there is nothing to do
 *   per frame and the result does not depend on the camera.</li>
 *   <li>{@link PolygonUnion} - the exact union of those triangles as oriented boundary loops, by splitting every edge at each
 *   crossing, de-duplicating shared sub-edges, classifying each piece as inside/outside, and chaining the boundary. Concavity
 *   survives because nothing is hulled; holes appear as clockwise loops.</li>
 *   <li>{@link PolygonTriangulator} - ear-clipping each counter-clockwise loop into triangles whose corners are the model's own
 *   vertices.</li>
 *   <li>This class - place the triangles on the punch plane, apply the documented "an enclosed region is part of the opening"
 *   rule, and emit them as degenerate quads for the depth-only pipeline.</li>
 * </ol>
 *
 * <h2>Why this replaced a raster grid</h2>
 * <p>The first version sampled the group onto a 128-cell grid and merged each row's covered cells. That is a quantisation: a
 * curved opening's boundary could only ever land on a cell edge, so a round lens showed a 128-step staircase no matter how
 * smooth the authored mesh was. The silhouette is now taken from the geometry itself, so a 64-segment authored circle has 64
 * exact boundary vertices and the GPU rasterises it at the real output resolution.</p>
 *
 * <h2>What the shape may be</h2>
 * <p>The geometry must enclose the opening it describes: a solid cube, a cylinder with caps, a mesh whose outline closes.
 * Geometry that encloses nothing produces no usable area and is reported instead of being guessed at. A hollow outline - a
 * tube, a rim, a window modelled as a shell - opens the region it encloses: that is what the "enclosed hole is part of the
 * opening" rule means, and it is why {@code scope_aperture} can be modelled as a thin ring.</p>
 *
 * <p>Pure: JOML and the parsed model only, so every case can be asserted headlessly.</p>
 *
 * @see ApertureProjection
 * @see PolygonUnion
 * @see PolygonTriangulator
 */
public final class ApertureSilhouette {

    /** How far in front of the optic's eye-side extreme the punch plane sits, in model units. */
    public static final float MARGIN = 0.02F;

    private ApertureSilhouette() {
    }

    /**
     * The finished punch geometry, in the aperture bone's space.
     *
     * @param vertices  degenerate quads, four corners each, ready for the depth-only pipeline
     * @param quads     how many quads {@code vertices} holds; one per triangle, with the fourth corner repeated
     * @param planeZ    the plane the punch lies on
     * @param minX      the silhouette's bounding box
     * @param maxX      the silhouette's bounding box
     * @param minY      the silhouette's bounding box
     * @param maxY      the silhouette's bounding box
     * @param triangles how many triangles the opening was triangulated into
     * @param fallback  whether the union could not be closed and the raw projection was used instead
     */
    public record Shape(float[] vertices, int quads, float planeZ, float minX, float maxX, float minY, float maxY,
                        int triangles, boolean fallback) {

        /** @return whether this shape has anything to draw. */
        public boolean isEmpty() {
            return quads == 0 || vertices == null || vertices.length < 12;
        }
    }

    /**
     * Builds the punch geometry for one aperture bone.
     *
     * @param model    the model
     * @param boneName the aperture bone; its descendants are included
     * @return the shape, or {@code null} when the group has no usable geometry
     */
    public static Shape build(WeaponModel model, String boneName) {
        ApertureProjection.Projection projection = ApertureProjection.collect(model, boneName);
        if (projection == null || projection.isEmpty() || !(projection.extent() > 1.0E-5D)) {
            return null;
        }
        // The punch has to sit at the eye-side extreme of the whole optic, not merely at the aperture group's own front face:
        // the bore's inner walls, the eyepiece lens and the far end cap are behind it and all fall inside the opening. Taking
        // the larger of the two guarantees that even aperture geometry authored behind another surface still opens the bore.
        float eyeMost = LensPunch.eyeMostZ(model, boneName);
        float planeZ = (Float.isFinite(eyeMost) ? Math.max(eyeMost, projection.maxZ()) : projection.maxZ()) + MARGIN;

        List<double[]> triangles = silhouette(projection);
        boolean fallback = triangles.isEmpty();
        if (fallback) {
            triangles = raw(projection);
        }
        if (triangles.isEmpty()) {
            return null;
        }
        float[] vertices = new float[triangles.size() * 12];
        int cursor = 0;
        for (double[] triangle : triangles) {
            cursor = put(vertices, cursor, (float) triangle[0], (float) triangle[1], planeZ);
            cursor = put(vertices, cursor, (float) triangle[2], (float) triangle[3], planeZ);
            cursor = put(vertices, cursor, (float) triangle[4], (float) triangle[5], planeZ);
            // The fourth corner repeats the third, so the quad's second triangle is degenerate and rasterises nothing.
            cursor = put(vertices, cursor, (float) triangle[4], (float) triangle[5], planeZ);
        }
        return new Shape(vertices, triangles.size(), planeZ, (float) projection.minX(), (float) projection.maxX(),
                (float) projection.minY(), (float) projection.maxY(), triangles.size(), fallback);
    }

    /**
     * The exact triangles of the opening.
     *
     * @param projection the projected group
     * @return the triangles, or an empty list when the arrangement produced no closed outer loop
     */
    public static List<double[]> silhouette(ApertureProjection.Projection projection) {
        List<double[]> triangles = new ArrayList<>();
        for (double[] loop : PolygonUnion.loops(projection.triangles())) {
            // A clockwise loop is an enclosed hole. The documented rule is that the aperture is the region its outline
            // encloses, so a hollow group - a tube, a rim, a shell - opens its whole interior and the hole is not subtracted.
            if (!PolygonUnion.isOuter(loop)) {
                continue;
            }
            triangles.addAll(PolygonTriangulator.triangulate(loop));
        }
        return triangles;
    }

    /**
     * The last resort: the projected triangles themselves, which is exact for the outline of a solid and leaves an enclosed
     * interior unfilled.
     *
     * <p>Only reachable when the arrangement cannot close a loop - a boundary that touches itself, or a group beyond
     * {@link PolygonUnion#MAX_TRIANGLES}. The caller reports it, so an optic is never silently half-open.</p>
     *
     * @param projection the projected group
     * @return one triangle per projected triangle
     */
    private static List<double[]> raw(ApertureProjection.Projection projection) {
        List<double[]> triangles = new ArrayList<>(projection.triangles().size());
        for (ApertureProjection.Triangle triangle : projection.triangles()) {
            triangles.add(new double[] {triangle.ax(), triangle.ay(), triangle.bx(), triangle.by(),
                    triangle.cx(), triangle.cy()});
        }
        return triangles;
    }

    private static int put(float[] out, int cursor, float x, float y, float z) {
        out[cursor++] = x;
        out[cursor++] = y;
        out[cursor++] = z;
        return cursor;
    }
}
