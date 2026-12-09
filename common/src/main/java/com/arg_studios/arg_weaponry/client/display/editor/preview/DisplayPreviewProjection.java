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
     * @param perspective whether the camera is perspective (otherwise orthographic)
     * @param distance    camera-to-target distance in blocks
     * @param x0          PIP left in GUI pixels
     * @param y0          PIP top in GUI pixels
     * @param x1          PIP right in GUI pixels
     * @param y1          PIP bottom in GUI pixels
     */
    public record Camera(float panX, float panY, float zoom, float yaw, float pitch,
                         float atX, float atY, float atZ, boolean firstPerson,
                         boolean perspective, float distance,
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
        return viewport(panX, panY, zoom, yaw, pitch, atX, atY, atZ, firstPerson, true, 4.0F,
                previewX, previewY, previewW, previewH);
    }

    /**
     * @param perspective whether to use a perspective camera
     * @param distance    camera-to-target distance in blocks
     * @return the camera viewport for that chrome
     */
    public static Camera viewport(float panX, float panY, float zoom, float yaw, float pitch,
                                  float atX, float atY, float atZ, boolean firstPerson,
                                  boolean perspective, float distance,
                                  int previewX, int previewY, int previewW, int previewH) {
        return new Camera(panX, panY, zoom, yaw, pitch, atX, atY, atZ, firstPerson, perspective,
                Math.max(0.25F, distance),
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
        return of(camera, true, previewX, previewY, previewW, previewH);
    }

    /**
     * @param perspective whether to use a perspective camera
     * @return the projection camera for that chrome
     */
    public static Camera of(DisplayPreviewCamera camera, boolean perspective,
                            int previewX, int previewY, int previewW, int previewH) {
        return viewport(camera.panX(), camera.panY(), camera.zoom(), camera.yaw(), camera.pitch(),
                camera.atX(), camera.atY(), camera.atZ(), camera.firstPerson(), perspective,
                camera.distance(), previewX, previewY, previewW, previewH);
    }

    /**
     * The view matrix applied after the PIP {@code scale(1,-1,-1)} flip.
     *
     * @param camera the camera
     * @return the matrix
     */
    public static Matrix4f viewMatrix(Camera camera) {
        if (camera.perspective()) {
            return perspectiveView(camera);
        }
        return orthographicView(camera);
    }

    /**
     * Blockbench-style perspective: lookAt the slot camera, then a vertical FOV matching
     * {@code display_mode.js} {@code getOptimalFocalLength}, mapped into PIP world units.
     */
    private static Matrix4f perspectiveView(Camera camera) {
        Vector3f eye = eye(camera);
        Matrix4f view = new Matrix4f().lookAt(eye.x, eye.y, eye.z, camera.atX(), camera.atY(), camera.atZ(),
                0.0F, 1.0F, 0.0F);
        view.translateLocal(camera.panX(), -camera.panY(), 0.0F);
        float fov = fovDegrees(camera);
        float aspect = Math.max(0.2F, camera.width() / (float) Math.max(1, camera.height()));
        Matrix4f projection = new Matrix4f().perspective((float) Math.toRadians(fov), aspect, 0.05F, 64.0F);
        float pip = (camera.height() / 2.0F) / PIP_SCALE;
        return new Matrix4f().scale(pip, pip, 1.0F).mul(projection).mul(view);
    }

    /**
     * Uniform-scale orbit / first-person view used when the camera is orthographic.
     */
    private static Matrix4f orthographicView(Camera camera) {
        Matrix4f view = new Matrix4f();
        if (camera.firstPerson()) {
            Vector3f eye = eye(camera);
            view.lookAt(eye.x, eye.y, eye.z, camera.atX(), camera.atY(), camera.atZ(), 0.0F, 1.0F, 0.0F);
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
     * World-space camera position for this view.
     *
     * @param camera the camera
     * @return the eye
     */
    public static Vector3f eye(Camera camera) {
        if (camera.firstPerson()) {
            DisplayPreviewCamera.Look look = DisplayPreviewCamera.FIRST_PERSON;
            return new Vector3f(look.fromX(), look.fromY(), look.fromZ());
        }
        float dist = Math.max(0.25F, camera.distance());
        float yaw = (float) Math.toRadians(camera.yaw());
        float pitch = (float) Math.toRadians(camera.pitch());
        float cosPitch = (float) Math.cos(pitch);
        return new Vector3f(
                camera.atX() + dist * (float) Math.sin(yaw) * cosPitch,
                camera.atY() + dist * (float) Math.sin(pitch),
                camera.atZ() + dist * (float) Math.cos(yaw) * cosPitch);
    }

    /**
     * Vertical FOV matching Blockbench {@code getOptimalFocalLength} on a 35 mm film gauge.
     *
     * @param camera the camera
     * @return FOV in degrees
     */
    public static float fovDegrees(Camera camera) {
        float aspect = Math.max(0.2F, camera.width() / (float) Math.max(1, camera.height()));
        float focal;
        if (aspect > 1.7F) {
            focal = 18.0F / aspect;
        } else if (aspect > 1.0F) {
            focal = 16.57F - 3.57F * aspect;
        } else {
            focal = 13.0F * aspect;
        }
        float filmHeight = 35.0F / Math.max(aspect, 1.0F);
        float slope = 0.5F * filmHeight / Math.max(0.1F, focal);
        return (float) Math.toDegrees(2.0 * Math.atan(slope));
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

    /** Vanilla default FOV, used when the client options are unavailable. */
    public static final float DEFAULT_FOV_DEGREES = 70.0F;

    /**
     * Game-FOV pixel scale, divided by {@link #PIP_SCALE} so vanilla's PIP scale does not apply it twice.
     * One world unit then covers {@code (height / 2) / tan(fov/2)} GUI pixels, which keeps the hand on screen.
     */
    private static float firstPersonViewScale(Camera camera) {
        int height = Math.max(1, camera.height());
        float halfFov = (float) Math.tan(Math.toRadians(DEFAULT_FOV_DEGREES * 0.5));
        float pixels = ((height / 2.0F) / Math.max(0.1F, halfFov)) * Math.max(0.15F, camera.zoom());
        return pixels / PIP_SCALE;
    }

    /**
     * Letterboxed rectangle inside the PIP that matches the game window's aspect ratio.
     *
     * @param camera     the PIP camera
     * @param gameAspect width/height of the game window
     * @return {x, y, w, h} in GUI pixels
     */
    public static int[] gameViewport(Camera camera, float gameAspect) {
        int x0 = camera.x0();
        int y0 = camera.y0();
        int width = camera.width();
        int height = camera.height();
        float aspect = Math.max(0.2F, gameAspect);
        float pipAspect = width / (float) Math.max(1, height);
        int frameW;
        int frameH;
        if (pipAspect > aspect) {
            frameH = height;
            frameW = Math.max(1, Math.round(height * aspect));
        } else {
            frameW = width;
            frameH = Math.max(1, Math.round(width / aspect));
        }
        return new int[] {x0 + (width - frameW) / 2, y0 + (height - frameH) / 2, frameW, frameH};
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
     * World-space size of a unit gizmo axis at a world origin, constant on-screen in perspective.
     *
     * @param camera the camera
     * @param origin world-space gizmo origin
     * @return world units per gizmo-local unit
     */
    public static float gizmoWorldScale(Camera camera, Vector3f origin) {
        if (!camera.perspective()) {
            return gizmoWorldScale(camera);
        }
        Vector3f eye = eye(camera);
        float z = origin.distance(eye);
        float halfFov = (float) Math.tan(Math.toRadians(fovDegrees(camera) * 0.5));
        float pixelsPerUnit = (camera.height() / 2.0F) / Math.max(0.1F, halfFov) / Math.max(0.05F, z);
        return DisplayPreviewGizmo.ARM / Math.max(1.0E-4F, pixelsPerUnit);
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
            case "fixed" -> DisplayPreviewVanilla.itemFrameItem();
            case "on_shelf" -> DisplayPreviewVanilla.shelfItem(0.0F, 0.0F);
            case "firstperson_righthand" -> DisplayPreviewVanilla.firstPersonItem(false);
            case "firstperson_lefthand" -> DisplayPreviewVanilla.firstPersonItem(true);
            case "thirdperson_righthand" -> thirdPersonAnchor(false);
            case "thirdperson_lefthand" -> thirdPersonAnchor(true);
            default -> m;
        };
    }

    /**
     * Mannequin placement times the vanilla entity-renderer chain, matching the preview's
     * third-person item submit and {@code ItemInHandLayer}.
     */
    public static Matrix4f thirdPersonAnchor(boolean leftHand) {
        return DisplayPreviewVanilla.thirdPersonItem(leftHand);
    }

    /**
     * @param context   the serialized context
     * @param transform the live display_views transform
     * @return world matrix of the item origin
     */
    public static Matrix4f itemMatrix(String context, DisplayTransform transform) {
        return itemMatrix(context, transform, 0.0F, 0.0F);
    }

    /**
     * @param context   the serialized context
     * @param transform the live display_views transform
     * @param minY      geometry min Y, used by the shelf align
     * @param maxY      geometry max Y, used by the shelf align
     * @return world matrix of the item origin
     */
    public static Matrix4f itemMatrix(String context, DisplayTransform transform, float minY, float maxY) {
        boolean left = context != null && context.endsWith("_lefthand");
        Matrix4f item = "on_shelf".equals(context)
                ? DisplayPreviewVanilla.shelfItem(minY, maxY)
                : itemAnchor(context);
        item.mul(StaticWeaponPlacement.localTransform(transform, left));
        return item;
    }

    /**
     * Pose of a constant-size gizmo sitting on the item's transformed pivot.
     *
     * <p>Translation matches the item origin after the full display transform. The basis follows
     * the parent (hand) axes along which TX/TY/TZ actually change, including vanilla left-hand X
     * negation, with scale stripped so a unit arrow stays {@link DisplayPreviewGizmo#ARM} pixels
     * long at any zoom.</p>
     *
     * @param item   the item world matrix
     * @param camera the camera
     * @return the gizmo world matrix
     */
    public static Matrix4f gizmoPose(Matrix4f item, Camera camera) {
        return gizmoPose(item, item, false, false, camera);
    }

    /**
     * @param item     the item world matrix (origin)
     * @param parent   the parent/hand matrix, before display_views rotation
     * @param leftHand whether vanilla negates translation X and rotation Y/Z
     * @param rotate   whether the axes are RX/RY/RZ rather than TX/TY/TZ
     * @param camera   the camera
     * @return the gizmo world matrix
     */
    public static Matrix4f gizmoPose(Matrix4f item, Matrix4f parent, boolean leftHand, boolean rotate,
                                     Camera camera) {
        return gizmoPose(item, parent, leftHand, rotate, camera, new Vector3f());
    }

    /**
     * @param item     the item world matrix
     * @param parent   the parent/hand matrix
     * @param leftHand whether vanilla treats the context as left-handed
     * @param rotate   whether the axes are RX/RY/RZ rather than TX/TY/TZ
     * @param camera   the camera
     * @param pivot    geometry centre in item space
     * @return the gizmo world matrix
     */
    public static Matrix4f gizmoPose(Matrix4f item, Matrix4f parent, boolean leftHand, boolean rotate,
                                     Camera camera, Vector3f pivot) {
        Vector3f origin = item.transformPosition(pivot.x, pivot.y, pivot.z, new Vector3f());
        Vector3f x = valueAxis(parent, 0, leftHand, rotate);
        Vector3f y = valueAxis(parent, 1, leftHand, rotate);
        Vector3f z = valueAxis(parent, 2, leftHand, rotate);
        float scale = gizmoWorldScale(camera, origin);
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
     * Projects the item origin and the constant-size value-space gizmo into the PIP rectangle.
     *
     * @param camera the camera, including the PIP viewport
     * @param item   the item world matrix
     * @return the projected gizmo
     */
    public static Projected project(Camera camera, Matrix4f item) {
        return project(camera, item, item, false, false);
    }

    /**
     * @param camera    the camera
     * @param context   the serialized context
     * @param transform the live display_views transform
     * @param rotate    whether the gizmo is in rotate mode
     * @return the projected gizmo at the transformed item origin
     */
    public static Projected project(Camera camera, String context, DisplayTransform transform, boolean rotate) {
        return project(camera, context, transform, rotate, new Vector3f(), 0.0F, 0.0F);
    }

    /**
     * @param camera   the camera
     * @param context  the serialized context
     * @param transform the live display_views transform
     * @param rotate   whether the gizmo is in rotate mode
     * @param pivot    geometry centre in item space
     * @param minY     geometry min Y
     * @param maxY     geometry max Y
     * @return the projected gizmo at the transformed geometry centre
     */
    public static Projected project(Camera camera, String context, DisplayTransform transform, boolean rotate,
                                    Vector3f pivot, float minY, float maxY) {
        boolean left = context != null && context.endsWith("_lefthand");
        Matrix4f parent = "on_shelf".equals(context)
                ? DisplayPreviewVanilla.shelfItem(minY, maxY)
                : itemAnchor(context);
        Matrix4f item = new Matrix4f(parent).mul(StaticWeaponPlacement.localTransform(transform, left));
        return project(camera, item, parent, left, rotate, pivot);
    }

    /**
     * @param camera   the camera
     * @param item     the item world matrix
     * @param parent   the parent/hand matrix
     * @param leftHand whether this is a left-hand context
     * @param rotate   whether the axes are rotation axes
     * @return the projected gizmo
     */
    public static Projected project(Camera camera, Matrix4f item, Matrix4f parent, boolean leftHand,
                                    boolean rotate) {
        return project(camera, item, parent, leftHand, rotate, new Vector3f());
    }

    /**
     * @param camera   the camera
     * @param item     the item world matrix
     * @param parent   the parent/hand matrix
     * @param leftHand whether this is a left-hand context
     * @param rotate   whether the axes are rotation axes
     * @param pivot    geometry centre in item space
     * @return the projected gizmo
     */
    public static Projected project(Camera camera, Matrix4f item, Matrix4f parent, boolean leftHand,
                                    boolean rotate, Vector3f pivot) {
        Matrix4f pip = pipView(camera).mul(gizmoPose(item, parent, leftHand, rotate, camera, pivot));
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
        float w = p.w;
        if (Math.abs(w) < 1.0E-5F) {
            w = 1.0E-5F;
        }
        float sx = camera.x0() + camera.width() / 2.0F + (p.x / w) * PIP_SCALE;
        float sy = camera.y0() + camera.height() / 2.0F + (p.y / w) * PIP_SCALE;
        return new float[] {sx, sy};
    }

    /**
     * World-space direction of a positive TX/TY/TZ or RX/RY/RZ change in the parent frame.
     *
     * <p>Vanilla's left-hand item transform negates translation X and rotation Y/Z, so a positive
     * editor value moves along {@code -parent.X} for TX and along {@code -parent.Y/-parent.Z} for
     * RY/RZ.</p>
     *
     * @param parent   the parent/hand matrix
     * @param axis     0=X, 1=Y, 2=Z
     * @param leftHand whether vanilla treats the context as left-handed
     * @param rotate   whether this is a rotation axis
     * @return a unit vector
     */
    public static Vector3f valueAxis(Matrix4f parent, int axis, boolean leftHand, boolean rotate) {
        float x = axis == 0 ? 1.0F : 0.0F;
        float y = axis == 1 ? 1.0F : 0.0F;
        float z = axis == 2 ? 1.0F : 0.0F;
        if (leftHand) {
            if (rotate) {
                if (axis == 1) {
                    y = -1.0F;
                } else if (axis == 2) {
                    z = -1.0F;
                }
            } else if (axis == 0) {
                x = -1.0F;
            }
        }
        Matrix4f frame = parent == null ? new Matrix4f() : parent;
        Vector3f dir = frame.transformDirection(x, y, z, new Vector3f());
        if (dir.lengthSquared() < 1.0E-8F) {
            dir.set(x, y, z);
        } else {
            dir.normalize();
        }
        return dir;
    }
}
