package com.arg_studios.arg_weaponry.client.display.editor.preview;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import com.arg_studios.arg_weaponry.client.render.FirstPersonProjection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * First-person preview using vanilla's hand projection and {@code applyItemArmTransform}.
 *
 * <p>{@code GameRenderer#render3dHud} sets up the hand pass with
 * {@code Projection.setupPerspective(0.05, depthFar, hudFov, windowW, windowH)} at
 * {@link #FOV_DEGREES} (vanilla {@code Camera.BASE_HUD_FOV}), then
 * {@code FirstPersonHandsAndItemsRenderer} places the item with
 * {@code applyItemArmTransform} at {@code (±0.56, -0.52, -0.72)} when fully equipped.
 * ARG tightens the near plane to {@link FirstPersonProjection#NEAR_PLANE}. This class is
 * that pipeline as matrices, so the editor can project the gizmo through the same
 * {@code P * M} the GPU uses.</p>
 */
public final class DisplayPreviewFirstPerson {

    /** Vanilla {@code Camera.BASE_HUD_FOV}, the hand pass FOV. */
    public static final float FOV_DEGREES = 70.0F;

    /** ARG hand-pass near plane, matching the in-game first-person mixin. */
    public static final float NEAR = FirstPersonProjection.NEAR_PLANE;

    /**
     * Hand-pass far plane in blocks. Item XY/W does not depend on this; it only has to
     * clear the held item. Vanilla uses {@code camera.depthFar} (render-distance sized).
     */
    public static final float FAR = 16.0F;

    /**
     * Blit V at the top of the GUI rectangle. Vanilla PIP uses {@code v0=1, v1=0}:
     * GL/Vulkan textures store Y=0 at the bottom, GUI Y=0 is the top, so dest-top
     * must sample V=1 or the hand pass is shown upside down.
     */
    public static final float BLIT_V0 = 1.0F;

    /** Blit V at the bottom of the GUI rectangle. */
    public static final float BLIT_V1 = 0.0F;

    private DisplayPreviewFirstPerson() {
    }

    /**
     * Frozen {@code applyItemArmTransform}: fully equipped, no swing.
     *
     * @param leftHand whether this is the left hand
     * @return the matrix
     */
    public static Matrix4f armTransform(boolean leftHand) {
        return DisplayPreviewVanilla.firstPersonItem(leftHand);
    }

    /**
     * Vanilla first-person item matrix for the editor's live {@code display_views}:
     * {@code applyItemArmTransform * localTransform}. ItemTransform centring cancels, so
     * this equals {@code ItemStackRenderState.submit} after the hand offset.
     *
     * @param leftHand  whether this is the left hand
     * @param transform the live display_views transform
     * @return the camera-space item matrix
     */
    public static Matrix4f itemMatrix(boolean leftHand, DisplayTransform transform) {
        return armTransform(leftHand).mul(StaticWeaponPlacement.localTransform(transform, leftHand));
    }

    /**
     * Vanilla {@code Projection.getMatrix} for a perspective hand pass: FOV, aspect of
     * the render target, reversed-Z near/far swap, {@code zZeroToOne}.
     *
     * @param width  render-target width in pixels
     * @param height render-target height in pixels
     * @return the projection matrix
     */
    public static Matrix4f handProjection(float width, float height) {
        float aspect = Math.max(0.2F, width / Math.max(1.0F, height));
        float fov = FOV_DEGREES * (float) (Math.PI / 180.0);
        return new Matrix4f().setPerspective(fov, aspect, FAR, NEAR, true);
    }

    /**
     * @param camera the letterboxed first-person frame
     * @return the hand projection for that frame's aspect
     */
    public static Matrix4f handProjection(DisplayPreviewProjection.Camera camera) {
        return handProjection(camera.width(), camera.height());
    }

    /**
     * GUI-pixel projection of a point through the captured (or reconstructed) hand
     * {@code P * pose}. NDC is Y-up; GUI is Y-down, matching {@link #BLIT_V0}/{@link #BLIT_V1}.
     *
     * @param projection vanilla hand projection
     * @param pose       camera-space pose
     * @param x          local X
     * @param y          local Y
     * @param z          local Z
     * @param frame      letterboxed GUI rectangle
     * @return {x, y} in GUI pixels
     */
    public static float[] toScreen(Matrix4f projection, Matrix4f pose, float x, float y, float z,
                                   DisplayPreviewProjection.Camera frame) {
        Vector4f clip = pose.transform(new Vector4f(x, y, z, 1.0F), new Vector4f());
        projection.transform(clip);
        float w = clip.w;
        if (Math.abs(w) < 1.0E-5F) {
            w = 1.0E-5F;
        }
        float ndcX = clip.x / w;
        float ndcY = clip.y / w;
        float sx = frame.x0() + (ndcX * 0.5F + 0.5F) * frame.width();
        float sy = frame.y0() + (1.0F - (ndcY * 0.5F + 0.5F)) * frame.height();
        return new float[] {sx, sy};
    }

    /**
     * World-space size of a unit gizmo axis so it projects to
     * {@link DisplayPreviewGizmo#ARM} GUI pixels at that camera-space origin.
     *
     * @param camera the letterboxed frame
     * @param origin camera-space gizmo origin
     * @return world units per gizmo-local unit
     */
    public static float gizmoWorldScale(DisplayPreviewProjection.Camera camera, Vector3f origin) {
        float z = Math.max(NEAR, Math.abs(origin.z));
        float f = 1.0F / (float) Math.tan(Math.toRadians(FOV_DEGREES * 0.5));
        float pixelsPerUnit = (camera.height() / 2.0F) * f / z;
        return DisplayPreviewGizmo.ARM / Math.max(1.0E-4F, pixelsPerUnit);
    }
}
