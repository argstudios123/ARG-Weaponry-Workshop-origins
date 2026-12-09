package com.arg_studios.arg_weaponry.client.display.editor.preview;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * The exact view, item and picture-in-picture matrices the display-editor preview uses.
 *
 * <p>The PIP renderer translates to the texture centre, scales by {@code guiScale * }{@link #PIP_SCALE}
 * (Z flipped), then {@link DisplayPreviewRenderer} applies {@link #FLIP} and {@link #viewMatrix}.
 * A GUI-pixel projection of the item origin therefore has to use that same chain and the PIP rectangle
 * ({@code preview} inset by {@link #SCENE_INSET} / {@link #SCENE_HINT}), not the chrome around it.</p>
 */
public final class DisplayPreviewProjection {

    /**
     * {@link DisplayPreviewState#scale()} handed to vanilla's PIP renderer. One world unit after the
     * view matrix becomes this many GUI pixels.
     */
    public static final float PIP_SCALE = 20.0F;

    /** Orbit scale applied after pan, matching {@link DisplayPreviewRenderer}. */
    public static final float ORBIT_SCALE = 1.35F;

    /** Inset from the preview chrome to the PIP rectangle, matching {@link DisplayEditorScreen}. */
    public static final int SCENE_INSET = 1;

    /** Bottom pad reserved for the zoom/hint row, matching {@link DisplayEditorScreen}. */
    public static final int SCENE_HINT = 18;

    /** Samples on a rotate ring. */
    public static final int RING_SAMPLES = 32;

    /** PIP Y-up conversion applied after vanilla's {@code scale(s, s, -s)}. */
    public static final Matrix4f FLIP = new Matrix4f().scale(1.0F, -1.0F, -1.0F);

    private DisplayPreviewProjection() {
    }

    /**
     * Camera fields needed to rebuild the preview view matrix and the PIP viewport.
     *
     * @param panX        view-plane pan X
     * @param panY        view-plane pan Y
     * @param zoom        zoom multiplier
     * @param yaw         orbit yaw in degrees
     * @param pitch       orbit pitch in degrees
     * @param atX         look-at X in blocks
     * @param atY         look-at Y in blocks
     * @param atZ         look-at Z in blocks
     * @param firstPerson whether the view is locked first-person
     * @param x0          PIP left in GUI pixels
     * @param y0          PIP top in GUI pixels
     * @param x1          PIP right in GUI pixels
     * @param y1          PIP bottom in GUI pixels
     */
    public record Camera(float panX, float panY, float zoom, float yaw, float pitch,
                         float atX, float atY, float atZ, boolean firstPerson,
                         int x0, int y0, int x1, int y1) {

        /** @return PIP width in GUI pixels */
        public int width() {
            return Math.max(1, x1 - x0);
        }

        /** @return PIP height in GUI pixels */
        public int height() {
            return Math.max(1, y1 - y0);
        }

        /** @return whether {@code (x, y)} lies inside the PIP rectangle */
        public boolean contains(float x, float y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    /**
     * One projected gizmo: origin in GUI pixels and constant-size axis/ring directions.
     *
     * @param x     origin X
     * @param y     origin Y
     * @param axes  screen vectors of length {@link DisplayPreviewGizmo#ARM} for X,Y,Z
     * @param rings ring polylines, {@link #RING_SAMPLES} points each, for X,Y,Z
     */
    public record Projected(float x, float y, float[][] axes, float[][][] rings) {
    }

    /**
     * The PIP rectangle inside the preview chrome.
     *
     * @param previewX preview left
     * @param previewY preview top
     * @param previewW preview width
     * @param previewH preview height
     * @return the camera viewport for that chrome
     */
    public static Camera viewport(float panX, float panY, float zoom, float yaw, float pitch,
                                  float atX, float atY, float atZ, boolean firstPerson,
                                  int previewX, int previewY, int previewW, int previewH) {
        return new Camera(panX, panY, zoom, yaw, pitch, atX, atY, atZ, firstPerson,
                previewX + SCENE_INSET, previewY + SCENE_INSET,
                previewX + previewW - SCENE_INSET, previewY + previewH - SCENE_HINT);
    }

    /**
     * @param camera the live preview camera
     * @param previewX preview left
     * @param previewY preview top
     * @param previewW preview width
     * @param previewH preview height
     * @return the projection camera for that chrome
     */
    public static Camera of(DisplayPreviewCamera camera, int previewX, int previewY, int previewW, int previewH) {
        return viewport(camera.panX(), camera.panY(), camera.zoom(), camera.yaw(), camera.pitch(),
                camera.atX(), camera.atY(), camera.atZ(), camera.firstPerson(),
                previewX, previewY, previewW, previewH);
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
            view.scale(firstPersonViewScale(camera));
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
     * Uniform scale the view matrix applies to world units, used to keep the gizmo a constant
     * on-screen size.
     *
     * @param camera the camera
     * @return world units to view units
     */
    public static float viewScale(Camera camera) {
        if (camera.firstPerson()) {
            return firstPersonViewScale(camera);
        }
        return Math.max(0.15F, camera.zoom()) * ORBIT_SCALE;
    }

    /**
     * 70° FOV pixel scale, divided by {@link #PIP_SCALE} so vanilla's PIP scale does not apply it twice.
     * One world unit then covers {@code (height / 2) / tan(35°)} GUI pixels, which keeps the hand on screen.
     */
    private static float firstPersonViewScale(Camera camera) {
        int height = Math.max(1, camera.height());
        float halfFov = (float) Math.tan(Math.toRadians(35.0));
        float pixels = ((height / 2.0F) / Math.max(0.1F, halfFov)) * Math.max(0.15F, camera.zoom());
        return pixels / PIP_SCALE;
    }

    /**
     * World-space size of a unit gizmo axis so that it projects to {@link DisplayPreviewGizmo#ARM}
     * GUI pixels.
     *
     * @param camera the camera
     * @return world units per gizmo-local unit
     */
    public static float gizmoWorldScale(Camera camera) {
        return DisplayPreviewGizmo.ARM / (PIP_SCALE * Math.max(1.0E-4F, viewScale(camera)));
    }

    /**
     * {@code FLIP * view}, the pose {@link DisplayPreviewRenderer} has when it submits the scene.
     *
     * @param camera the camera
     * @return the matrix
     */
    public static Matrix4f pipView(Camera camera) {
        return new Matrix4f(FLIP).mul(viewMatrix(camera));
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
     * Pose of a constant-size local-axis gizmo sitting on the item's transformed pivot.
     *
     * <p>Translation matches the item origin. The basis follows the item's local axes with scale
     * stripped so a unit arrow stays {@link DisplayPreviewGizmo#ARM} pixels long at any zoom.</p>
     *
     * @param item   the item world matrix
     * @param camera the camera
     * @return the gizmo world matrix
     */
    public static Matrix4f gizmoPose(Matrix4f item, Camera camera) {
        Vector3f origin = item.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f x = axis(item, 1.0F, 0.0F, 0.0F);
        Vector3f y = axis(item, 0.0F, 1.0F, 0.0F);
        Vector3f z = axis(item, 0.0F, 0.0F, 1.0F);
        float scale = gizmoWorldScale(camera);
        Matrix4f pose = new Matrix4f();
        pose.m00(x.x * scale);
        pose.m01(x.y * scale);
        pose.m02(x.z * scale);
        pose.m10(y.x * scale);
        pose.m11(y.y * scale);
        pose.m12(y.z * scale);
        pose.m20(z.x * scale);
        pose.m21(z.y * scale);
        pose.m22(z.z * scale);
        pose.m30(origin.x);
        pose.m31(origin.y);
        pose.m32(origin.z);
        pose.m33(1.0F);
        return pose;
    }

    /**
     * Projects the item origin and the constant-size local gizmo into the PIP rectangle.
     *
     * @param camera the camera, including the PIP viewport
     * @param item   the item world matrix
     * @return the projected gizmo
     */
    public static Projected project(Camera camera, Matrix4f item) {
        Matrix4f pip = pipView(camera).mul(gizmoPose(item, camera));
        float[] origin = projectPoint(pip, 0.0F, 0.0F, 0.0F, camera);
        float[][] axes = new float[3][2];
        float[][][] rings = new float[3][RING_SAMPLES][2];
        float[][] dirs = {
                {1.0F, 0.0F, 0.0F},
                {0.0F, 1.0F, 0.0F},
                {0.0F, 0.0F, 1.0F}
        };
        for (int axis = 0; axis < 3; axis++) {
            float[] tip = projectPoint(pip, dirs[axis][0], dirs[axis][1], dirs[axis][2], camera);
            axes[axis][0] = tip[0] - origin[0];
            axes[axis][1] = tip[1] - origin[1];
            float[][] local = DisplayPreviewGizmo.ring(axis, RING_SAMPLES);
            for (int i = 0; i < RING_SAMPLES; i++) {
                rings[axis][i] = projectPoint(pip, local[i][0], local[i][1], local[i][2], camera);
            }
        }
        return new Projected(origin[0], origin[1], axes, rings);
    }

    /**
     * GUI-pixel projection of the item origin through the same matrices the preview draws with.
     *
     * @param camera the camera
     * @param item   the item world matrix
     * @return {x, y} in GUI pixels
     */
    public static float[] projectItemOrigin(Camera camera, Matrix4f item) {
        Matrix4f pip = pipView(camera).mul(item);
        return projectPoint(pip, 0.0F, 0.0F, 0.0F, camera);
    }

    private static float[] projectPoint(Matrix4f pip, float x, float y, float z, Camera camera) {
        Vector4f p = pip.transform(new Vector4f(x, y, z, 1.0F));
        float sx = camera.x0() + camera.width() / 2.0F + p.x * PIP_SCALE;
        float sy = camera.y0() + camera.height() / 2.0F + p.y * PIP_SCALE;
        return new float[] {sx, sy};
    }

    private static Vector3f axis(Matrix4f item, float x, float y, float z) {
        Vector3f dir = item.transformDirection(x, y, z, new Vector3f());
        if (dir.lengthSquared() < 1.0E-8F) {
            dir.set(x, y, z);
        } else {
            dir.normalize();
        }
        return dir;
    }
}
