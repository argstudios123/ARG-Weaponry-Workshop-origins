package com.arg_studios.arg_weaponry.client.hud;

import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The arithmetic behind HUD rotation: model matrices, perspective projection and hit-testing geometry.
 *
 * <h2>Transformation order</h2>
 * <p>For a non-excluded element the order is fixed and documented here: <strong>individual rotation first, around the
 * element's centre, then global rotation around the HUD rectangle's centre</strong>. A local text scale (the element's
 * {@code size}) is innermost, around the text anchor, so it behaves exactly like the old 2D pose. The model matrices compose as
 * {@code global * individual * localScale}.</p>
 *
 * <p>Within one rotation block the angles are composed as {@code Rx * Ry * Rz}: roll (Z), then yaw (Y), then pitch (X)
 * applied to a column vector. This order is used everywhere, so the renderer, gizmo and hit-testing cannot disagree.</p>
 *
 * <h2>Modes</h2>
 * <ul>
 *   <li>{@code 2D} uses only {@code z_axis} and is a plain affine matrix. X and Y are ignored and never introduce
 *   perspective.</li>
 *   <li>{@code 2.5D} and {@code 3D} rotate all three axes and divide X/Y by a perspective factor. 2.5D uses a farther camera
 *   (gentler foreshortening); 3D uses a nearer one (stronger foreshortening). Both are genuine perspective transforms.</li>
 * </ul>
 *
 * <p>The class is free of Minecraft types, so the matrices and hit tests are asserted headlessly.</p>
 */
public final class HudRotationGeometry {

    /** Camera distance, in HUD pixels, as a multiple of the transformed content's largest dimension (2.5D). */
    public static final float DISTANCE_2_5D = 4.0F;

    /** Camera distance, in HUD pixels, as a multiple of the transformed content's largest dimension (3D). */
    public static final float DISTANCE_3D = 1.8F;

    /** Smallest extent used for the camera distance, so a tiny element does not get an unstable projection. */
    public static final float MIN_EXTENT = 1.0F;

    private HudRotationGeometry() {
    }

    /** One projected point, in HUD/preview coordinates. */
    public record Point(float x, float y, float z) {
    }

    /**
     * A projected quadrilateral, ordered top-left, top-right, bottom-right, bottom-left in the untransformed rectangle.
     * The order is kept even when the projected shape is no longer axis aligned.
     */
    public record Quad(Point topLeft, Point topRight, Point bottomRight, Point bottomLeft) {

        public float minX() {
            return Math.min(Math.min(topLeft.x(), topRight.x()), Math.min(bottomRight.x(), bottomLeft.x()));
        }

        public float minY() {
            return Math.min(Math.min(topLeft.y(), topRight.y()), Math.min(bottomRight.y(), bottomLeft.y()));
        }

        public float maxX() {
            return Math.max(Math.max(topLeft.x(), topRight.x()), Math.max(bottomRight.x(), bottomLeft.x()));
        }

        public float maxY() {
            return Math.max(Math.max(topLeft.y(), topRight.y()), Math.max(bottomRight.y(), bottomLeft.y()));
        }

        public float width() {
            return maxX() - minX();
        }

        public float height() {
            return maxY() - minY();
        }

        public Point[] points() {
            return new Point[]{topLeft, topRight, bottomRight, bottomLeft};
        }
    }

    /**
     * @param rotation the rotation block, may be {@code null}
     * @return whether the block is absent or cannot change geometry
     */
    public static boolean identity(WeaponHudConfig.Rotation rotation) {
        return rotation == null || rotation.isIdentity();
    }

    /** @return whether a global/individual pair can be represented by an affine 2D pose (no perspective). */
    public static boolean affine2d(WeaponHudConfig.Rotation global, WeaponHudConfig.Rotation individual) {
        return !perspective(global) && !perspective(individual);
    }

    private static boolean perspective(WeaponHudConfig.Rotation rotation) {
        return rotation != null && !rotation.isIdentity() && rotation.hasPerspective();
    }

    /**
     * The affine part of one rotation, around its pivot.
     *
     * @param rotation the rotation, may be {@code null}
     * @param pivotX   the pivot x in HUD/preview coordinates
     * @param pivotY   the pivot y in HUD/preview coordinates
     * @return {@code T(pivot) * Rx * Ry * Rz * T(-pivot)}; identity for a missing rotation
     */
    public static Matrix4f model(WeaponHudConfig.Rotation rotation, float pivotX, float pivotY) {
        Matrix4f matrix = new Matrix4f();
        if (identity(rotation)) {
            return matrix;
        }
        matrix.translate(pivotX, pivotY, 0.0F);
        applyRotation(matrix, rotation);
        matrix.translate(-pivotX, -pivotY, 0.0F);
        return matrix;
    }

    private static void applyRotation(Matrix4f matrix, WeaponHudConfig.Rotation rotation) {
        if (rotation.type() == WeaponHudConfig.RotationType.TWO_D) {
            matrix.rotateZ((float) Math.toRadians(rotation.zAxis()));
            return;
        }
        // Column-vector order: Rx * Ry * Rz. JOML post-multiplies, so calls are X, Y, Z in that order.
        matrix.rotateX((float) Math.toRadians(rotation.xAxis()));
        matrix.rotateY((float) Math.toRadians(rotation.yAxis()));
        matrix.rotateZ((float) Math.toRadians(rotation.zAxis()));
    }
    /**
     * One rotation with perspective for 2.5D/3D, or the affine matrix for 2D.
     *
     * @param rotation the rotation, may be {@code null}
     * @param pivotX   the pivot x
     * @param pivotY   the pivot y
     * @param extent   the largest dimension of the content, in HUD pixels
     * @return {@code T(pivot) * P * R * T(-pivot)}; identity for a missing rotation
     */
    public static Matrix4f projectedModel(WeaponHudConfig.Rotation rotation, float pivotX, float pivotY, float extent) {
        if (identity(rotation)) {
            return new Matrix4f();
        }
        if (!rotation.hasPerspective()) {
            return model(rotation, pivotX, pivotY);
        }
        Matrix4f matrix = new Matrix4f();
        matrix.translate(pivotX, pivotY, 0.0F);
        matrix.mul(perspectiveMatrix(rotation.type(), extent));
        applyRotation(matrix, rotation);
        matrix.translate(-pivotX, -pivotY, 0.0F);
        return matrix;
    }

    /**
     * @return the projection matrix whose homogeneous w is {@code 1 + z / distance}; X/Y are divided by it
     */
    public static Matrix4f perspectiveMatrix(WeaponHudConfig.RotationType type, float extent) {
        if (type == WeaponHudConfig.RotationType.TWO_D) {
            return new Matrix4f();
        }
        float distance = Math.max(MIN_EXTENT, Math.abs(extent))
                * (type == WeaponHudConfig.RotationType.THREE_D ? DISTANCE_3D : DISTANCE_2_5D);
        Matrix4f projection = new Matrix4f();
        projection.m23(1.0F / distance);
        projection.m33(1.0F);
        return projection;
    }

    /**
     * Composes the global and individual rotations into one matrix.
     *
     * <p>If the global block has perspective, its camera is the only projection and the individual rotation contributes
     * depth to it. If only the individual block has perspective (global 2D), the individual projection is followed by the
     * global 2D affine rotation. This is a single matrix per element, so a vertex is never transformed twice by accident.</p>
     *
     * @param global        the global rotation, may be {@code null}
     * @param globalPivotX  the HUD centre x
     * @param globalPivotY  the HUD centre y
     * @param globalExtent  the HUD's largest dimension
     * @param individual    the element rotation, may be {@code null}
     * @param elementPivotX the element centre x
     * @param elementPivotY the element centre y
     * @param elementExtent the element's largest dimension
     * @return the composed matrix
     */
    public static Matrix4f compose(WeaponHudConfig.Rotation global, float globalPivotX, float globalPivotY,
                                   float globalExtent, WeaponHudConfig.Rotation individual, float elementPivotX,
                                   float elementPivotY, float elementExtent) {
        boolean hasGlobal = !identity(global);
        boolean hasIndividual = !identity(individual);
        if (!hasGlobal && !hasIndividual) {
            return new Matrix4f();
        }
        if (hasGlobal && perspective(global)) {
            Matrix4f globalMatrix = projectedModel(global, globalPivotX, globalPivotY, globalExtent);
            return hasIndividual
                    ? globalMatrix.mul(model(individual, elementPivotX, elementPivotY))
                    : globalMatrix;
        }
        Matrix4f individualMatrix = hasIndividual
                ? projectedModel(individual, elementPivotX, elementPivotY, elementExtent)
                : new Matrix4f();
        return hasGlobal
                ? model(global, globalPivotX, globalPivotY).mul(individualMatrix)
                : individualMatrix;
    }

    /**
     * Applies an innermost scale around an anchor, matching the old {@code pushScale} order.
     *
     * @param matrix  the composed matrix, modified in place
     * @param anchorX the scale anchor x
     * @param anchorY the scale anchor y
     * @param scale   the scale multiplier
     * @return {@code matrix}
     */
    public static Matrix4f scaleAround(Matrix4f matrix, float anchorX, float anchorY, float scale) {
        if (matrix == null || !Float.isFinite(scale) || Math.abs(scale - 1.0F) < 1.0E-6F) {
            return matrix;
        }
        Matrix4f local = new Matrix4f();
        local.translate(anchorX, anchorY, 0.0F);
        local.scale(scale, scale, 1.0F);
        local.translate(-anchorX, -anchorY, 0.0F);
        return matrix.mul(local);
    }


    /**
     * @param model the projection/model matrix
     * @param x     the untransformed x
     * @param y     the untransformed y
     * @return the projected point; non-finite results are replaced by the input so one bad angle cannot poison a whole frame
     */
    public static Point project(Matrix4f model, float x, float y) {
        Vector3f out = model.transformPosition(x, y, 0.0F, new Vector3f());
        if (!out.isFinite()) {
            return new Point(x, y, 0.0F);
        }
        return new Point(out.x, out.y, out.z);
    }

    /** @return the four projected corners of an untransformed rectangle */
    public static Quad quad(Matrix4f model, float x, float y, float width, float height) {
        return new Quad(project(model, x, y), project(model, x + width, y),
                project(model, x + width, y + height), project(model, x, y + height));
    }

    /**
     * Point-in-polygon test for a projected rectangle.
     *
     * @param quad the projected corners
     * @param x    the point x
     * @param y    the point y
     * @return whether the point lies inside the projected quadrilateral
     */
    public static boolean contains(Quad quad, double x, double y) {
        if (quad == null) {
            return false;
        }
        Point[] points = quad.points();
        boolean inside = false;
        for (int index = 0, previous = points.length - 1; index < points.length; previous = index++) {
            Point currentPoint = points[index];
            Point previousPoint = points[previous];
            double xi = currentPoint.x();
            double yi = currentPoint.y();
            double xj = previousPoint.x();
            double yj = previousPoint.y();
            boolean crosses = (yi > y) != (yj > y);
            if (crosses && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
                inside = !inside;
            }
        }
        return inside;
    }

    /**
     * Maps a screen-space movement back into the untransformed HUD plane, using the local Jacobian at the pivot.
     *
     * <p>This is exact for 2D and a first-order inverse for a perspective transform. It is the one mapping the editor uses
     * for dragging and resizing, so a rotated HUD's cursor movement follows the geometry instead of the screen axes.</p>
     *
     * @param globalMatrix the global transform (not including an individual element rotation)
     * @param pivotX       the pivot used by the drag
     * @param pivotY       the pivot used by the drag
     * @param deltaX       the movement in HUD/preview pixels
     * @param deltaY       the movement in HUD/preview pixels
     * @return {@code {localDeltaX, localDeltaY}}
     */
    public static float[] screenDeltaToLocal(Matrix4f globalMatrix, float pivotX, float pivotY,
                                             double deltaX, double deltaY) {
        if (globalMatrix == null) {
            return new float[]{(float) deltaX, (float) deltaY};
        }
        Point origin = project(globalMatrix, pivotX, pivotY);
        Point right = project(globalMatrix, pivotX + 1.0F, pivotY);
        Point down = project(globalMatrix, pivotX, pivotY + 1.0F);
        double a = right.x() - origin.x();
        double b = down.x() - origin.x();
        double c = right.y() - origin.y();
        double d = down.y() - origin.y();
        double determinant = a * d - b * c;
        if (!Double.isFinite(determinant) || Math.abs(determinant) < 1.0E-6) {
            return new float[]{(float) deltaX, (float) deltaY};
        }
        double localX = (deltaX * d - deltaY * b) / determinant;
        double localY = (deltaY * a - deltaX * c) / determinant;
        return new float[]{(float) localX, (float) localY};
    }

    /**
     * @param pose the GUI's current 2D pose
     * @return the same pose as a 4x4 matrix, for custom projected render states
     */
    public static Matrix4f pose4(Matrix3x2fc pose) {
        float[] values = new float[16];
        pose.get4x4(values);
        return new Matrix4f(values);
    }

}
