package com.arg_studios.arg_weaponry.client.display.editor.preview;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;

/**
 * Interactive camera state for the display editor preview.
 *
 * <p>Orbit is a Blockbench-style turntable around the model origin: yaw around world up, pitch
 * clamped so the camera cannot roll. Pan moves the model in the same direction as the mouse.
 * Zoom scales about the look-at point.</p>
 */
public final class DisplayPreviewCamera {

    /** Default scene zoom. Increase to make the preview start closer; decrease to move it away. */
    public static final float DEFAULT_ZOOM = 1.35F;

    /** How far the wheel can zoom out. */
    public static final float MIN_ZOOM = 0.45F;

    /** How far the wheel can zoom in. */
    public static final float MAX_ZOOM = 3.2F;

    /** Orbit sensitivity, in degrees per GUI pixel of mouse drag. */
    public static final float ORBIT_DEGREES_PER_PIXEL = 0.45F;

    /** Vertical orbit limit, so the scene cannot roll past a useful top/bottom view. */
    public static final float MAX_PITCH_DEGREES = 80.0F;

    /** Scene units per GUI pixel at GUI scale 1. The screen divides by the current GUI scale. */
    public static final float PAN_SCENE_UNITS_PER_PIXEL = 1.0F / 20.0F;

    private float yaw;
    private float pitch;
    private float zoom = DEFAULT_ZOOM;
    private float panX;
    private float panY;
    private String context = "";

    /** @return the scene yaw in degrees. */
    public float yaw() {
        return yaw;
    }

    /** @return the scene pitch in degrees. */
    public float pitch() {
        return pitch;
    }

    /** @return the current zoom multiplier. */
    public float zoom() {
        return zoom;
    }

    /** @return horizontal pan in scene units. */
    public float panX() {
        return panX;
    }

    /** @return vertical pan in scene units. */
    public float panY() {
        return panY;
    }

    /**
     * Orbits the camera around the model centre. Horizontal drag yaws around world up; vertical drag
     * pitches, clamped, with no roll.
     *
     * @param dx GUI-pixel movement to the right
     * @param dy GUI-pixel movement down
     */
    public void orbit(double dx, double dy) {
        yaw = wrapDegrees(yaw + (float) dx * ORBIT_DEGREES_PER_PIXEL);
        pitch = clamp(pitch + (float) dy * ORBIT_DEGREES_PER_PIXEL, -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
    }

    /**
     * Pans the model with a mouse drag. Positive {@code dx} moves the model right; positive {@code dy}
     * moves it down, matching the cursor.
     *
     * @param dx       GUI-pixel movement to the right
     * @param dy       GUI-pixel movement down
     * @param guiScale the current Minecraft GUI scale
     */
    public void pan(double dx, double dy, double guiScale) {
        float scale = (float) (PAN_SCENE_UNITS_PER_PIXEL / Math.max(1.0, guiScale));
        panX += (float) dx * scale;
        panY += (float) dy * scale;
    }

    /**
     * Zooms toward the look-at point.
     *
     * @param scrollY positive when scrolling up/zooming in
     */
    public void zoom(double scrollY) {
        if (!Double.isFinite(scrollY) || scrollY == 0.0) {
            return;
        }
        zoom = clamp(zoom * (float) Math.exp(scrollY * 0.18), MIN_ZOOM, MAX_ZOOM);
    }

    /** Restores the default view for the current context. */
    public void reset() {
        applyDefaults(context);
    }

    /**
     * Loads the default angle for a display context when the context changed, or the first time.
     *
     * @param next the serialized context name
     */
    public void syncContext(String next) {
        String name = next == null ? "" : next;
        if (name.equals(context)) {
            return;
        }
        context = name;
        applyDefaults(name);
    }

    /**
     * Applies the turntable view to the isolated preview pose stack.
     *
     * @param poseStack the scene pose
     */
    public void apply(PoseStack poseStack) {
        if (poseStack == null) {
            return;
        }
        poseStack.translate(panX, -panY, 0.0F);
        poseStack.scale(zoom, zoom, zoom);
        poseStack.mulPose(new Matrix4f().rotateX((float) Math.toRadians(pitch)));
        poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(-yaw)));
    }

    private void applyDefaults(String name) {
        panX = 0.0F;
        panY = 0.0F;
        if (name != null && name.startsWith("firstperson")) {
            yaw = 0.0F;
            pitch = 0.0F;
            zoom = 1.0F;
            return;
        }
        yaw = 35.0F;
        pitch = -20.0F;
        zoom = DEFAULT_ZOOM;
        if ("gui".equals(name)) {
            yaw = 0.0F;
            pitch = 0.0F;
            zoom = 1.6F;
        } else if ("ground".equals(name)) {
            yaw = 40.0F;
            pitch = -35.0F;
        } else if ("head".equals(name)) {
            yaw = 25.0F;
            pitch = -10.0F;
        } else if ("fixed".equals(name) || "on_shelf".equals(name)) {
            yaw = 0.0F;
            pitch = 0.0F;
        }
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static float wrapDegrees(float value) {
        float wrapped = value % 360.0F;
        return wrapped < -180.0F ? wrapped + 360.0F : wrapped > 180.0F ? wrapped - 360.0F : wrapped;
    }
}
