package com.arg_studios.arg_weaponry.client.display.editor.preview;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * The view and item matrices the display-editor preview uses, so the gizmo can project the same origin
 * the model is drawn at.
 */
public final class DisplayPreviewProjection {

    /** Orbit scale applied after pan, matching {@link DisplayPreviewRenderer}. */
    public static final float ORBIT_SCALE = 1.35F;

    /** Samples on a rotate ring. */
    public static final int RING_SAMPLES = 32;

    private DisplayPreviewProjection() {
    }

    /**
     * Camera fields needed to rebuild the preview view matrix.
     */
    public record Camera(float panX, float panY, float zoom, float yaw, float pitch,
                         float atX, float atY, float atZ, boolean firstPerson, int previewW, int previewH) {
    }

    /**
     * One projected gizmo: origin in GUI pixels and constant-size axis/ring directions.
     *
     * @param x     origin X
     * @param y     origin Y
     * @param axes  screen vectors of length {@link DisplayPreviewGizmo#ARM} for X,Y,Z
     * @param rings ring polylines, 32 points each, for X,Y,Z
     */
    public record Projected(float x, float y, float[][] axes, float[][][] rings) {
    }

    /**
     * The view matrix applied after the PIP {@code scale(1,-1,-1)} flip.
     *
     * @param camera the camera
     * @return the matrix
     */
    public static Matrix4f viewMatrix(Camera camera) {
        Matrix4f view = new Matrix4f();
        if (camera.firstPerson()) {
            int height = Math.max(1, camera.previewH());
            float halfFov = (float) Math.tan(Math.toRadians(35.0));
            float scale = ((height / 2.0F) / Math.max(0.1F, halfFov)) * Math.max(0.15F, camera.zoom());
            view.scale(scale);
            return view;
        }
        view.translate(camera.panX(), -camera.panY(), 0.0F);
        float scale = Math.max(0.15F, camera.zoom()) * ORBIT_SCALE;
        view.scale(scale);
        view.rotateX((float) Math.toRadians(camera.pitch()));
        view.rotateY((float) Math.toRadians(-camera.yaw()));
        view.translate(-camera.atX(), -camera.atY(), -camera.atZ());
        return view;
    }

    /**
     * The extra matrix applied before {@code display_views}, matching each preview context's submit path.
     *
     * @param context the serialized context
     * @return the anchor
     */
    public static Matrix4f itemAnchor(String context) {
        Matrix4f m = new Matrix4f();
        if (context == null) {
            return m;
        }
        return switch (context) {
            case "ground" -> m.translate(0.0F, 0.51F, 0.0F);
            case "gui" -> m.translate(0.0F, 0.0F, 0.06F).scale(0.72F);
            case "head" -> m.translate(0.0F, 0.35F, 0.0F).scale(0.55F);
            case "fixed" -> m.translate(0.0F, 0.0F, 0.08F).scale(0.5F);
            case "on_shelf" -> m.translate(0.0F, 0.05F, 0.8F).scale(0.75F);
            case "firstperson_righthand" -> m.translate(DisplayPreviewArms.HAND_X, DisplayPreviewArms.HAND_Y,
                    DisplayPreviewArms.HAND_Z);
            case "firstperson_lefthand" -> m.translate(-DisplayPreviewArms.HAND_X, DisplayPreviewArms.HAND_Y,
                    DisplayPreviewArms.HAND_Z);
            case "thirdperson_righthand" -> thirdPersonAnchor(false);
            case "thirdperson_lefthand" -> thirdPersonAnchor(true);
            default -> m;
        };
    }

    /**
     * Mannequin placement times vanilla {@code ItemInHandLayer} hand offset, matching the preview's
     * third-person item submit.
     */
    public static Matrix4f thirdPersonAnchor(boolean leftHand) {
        float side = leftHand ? 1.0F : -1.0F;
        Matrix4f m = new Matrix4f()
                .translate(0.0F, -0.95F, 0.0F)
                .rotateY((float) Math.PI)
                .scale(1.6F)
                .translate(side * 0.35F, 0.55F, -0.25F);
        m.mul(DisplayPreviewHand.itemPlacement(leftHand));
        return m;
    }

    /**
     * @param context   the serialized context
     * @param transform the live display_views transform
     * @return world matrix of the item origin
     */
    public static Matrix4f itemMatrix(String context, DisplayTransform transform) {
        boolean left = context != null && context.endsWith("_lefthand");
        Matrix4f item = itemAnchor(context);
        item.mul(StaticWeaponPlacement.localTransform(transform, left));
        return item;
    }

    /**
     * Projects the item origin and its local axes into the preview rectangle.
     *
     * @param camera    the camera
     * @param item      the item world matrix
     * @param previewX  left of the PIP rectangle
     * @param previewY  top of the PIP rectangle
     * @return the projected gizmo
     */
    public static Projected project(Camera camera, Matrix4f item, int previewX, int previewY) {
        Matrix4f view = viewMatrix(camera);
        Matrix4f flip = new Matrix4f().scale(1.0F, -1.0F, -1.0F);
        Matrix4f pip = new Matrix4f(flip).mul(view).mul(item);
        float[] origin = projectPoint(pip, 0.0F, 0.0F, 0.0F, camera, previewX, previewY);
        float[][] axes = new float[3][2];
        float[][][] rings = new float[3][RING_SAMPLES][2];
        float[][] dirs = {
                {1.0F, 0.0F, 0.0F},
                {0.0F, 1.0F, 0.0F},
                {0.0F, 0.0F, 1.0F}
        };
        for (int axis = 0; axis < 3; axis++) {
            float[] tip = projectPoint(pip, dirs[axis][0], dirs[axis][1], dirs[axis][2], camera, previewX, previewY);
            float dx = tip[0] - origin[0];
            float dy = tip[1] - origin[1];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1.0E-3F) {
                axes[axis][0] = 0.0F;
                axes[axis][1] = 0.0F;
            } else {
                float scale = DisplayPreviewGizmo.ARM / len;
                axes[axis][0] = dx * scale;
                axes[axis][1] = dy * scale;
            }
            float[] u = orthogonal(dirs[axis]);
            float[] v = cross(dirs[axis], u);
            for (int i = 0; i < RING_SAMPLES; i++) {
                float a = (float) (i * Math.PI * 2.0 / RING_SAMPLES);
                float c = (float) Math.cos(a);
                float s = (float) Math.sin(a);
                float wx = c * u[0] + s * v[0];
                float wy = c * u[1] + s * v[1];
                float wz = c * u[2] + s * v[2];
                float[] p = projectPoint(pip, wx, wy, wz, camera, previewX, previewY);
                float rx = p[0] - origin[0];
                float ry = p[1] - origin[1];
                float rlen = (float) Math.sqrt(rx * rx + ry * ry);
                if (rlen < 1.0E-3F) {
                    rings[axis][i][0] = origin[0];
                    rings[axis][i][1] = origin[1];
                } else {
                    float scale = DisplayPreviewGizmo.ARM / rlen;
                    rings[axis][i][0] = origin[0] + rx * scale;
                    rings[axis][i][1] = origin[1] + ry * scale;
                }
            }
        }
        return new Projected(origin[0], origin[1], axes, rings);
    }

    private static float[] projectPoint(Matrix4f pip, float x, float y, float z, Camera camera, int previewX,
                                        int previewY) {
        Vector4f p = pip.transform(new Vector4f(x, y, z, 1.0F));
        float unit = camera.firstPerson() ? 1.0F : Math.max(1, camera.previewH()) / 4.0F;
        float sx = previewX + camera.previewW() / 2.0F + p.x * unit;
        float sy = previewY + camera.previewH() / 2.0F + p.y * unit;
        return new float[] {sx, sy};
    }

    private static float[] orthogonal(float[] axis) {
        if (Math.abs(axis[1]) < 0.9F) {
            return cross(axis, new float[] {0.0F, 1.0F, 0.0F});
        }
        return cross(axis, new float[] {1.0F, 0.0F, 0.0F});
    }

    private static float[] cross(float[] a, float[] b) {
        float[] c = {
                a[1] * b[2] - a[2] * b[1],
                a[2] * b[0] - a[0] * b[2],
                a[0] * b[1] - a[1] * b[0]
        };
        float len = (float) Math.sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2]);
        if (len < 1.0E-4F) {
            return new float[] {1.0F, 0.0F, 0.0F};
        }
        c[0] /= len;
        c[1] /= len;
        c[2] /= len;
        return c;
    }
}
