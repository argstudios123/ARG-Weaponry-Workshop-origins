package com.arg_studios.arg_weaponry.client.display.editor.preview;

/**
 * Interactive camera state for the display editor preview.
 *
 * <p>This is deliberately a small value object: no renderer, screen or world camera is touched.
 * The screen feeds mouse deltas into it, and the picture-in-picture renderer applies its orbit,
 * zoom and pan to the isolated scene pose stack.</p>
 *
 * <p><strong>Default preview zoom:</strong> change {@link #DEFAULT_ZOOM} below to make the preview
 * start closer (larger) or farther (smaller). This is the single default; the renderer does not
 * hardcode a second camera distance. The user can always adjust the value with the mouse wheel.</p>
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
     * Orbits the scene by a mouse drag.
     *
     * @param dx GUI-pixel movement to the right
     * @param dy GUI-pixel movement down
     */
    public void orbit(double dx, double dy) {
        yaw = wrapDegrees(yaw + (float) dx * ORBIT_DEGREES_PER_PIXEL);
        pitch = clamp(pitch - (float) dy * ORBIT_DEGREES_PER_PIXEL, -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
    }

    /**
     * Pans the scene with a mouse drag.
     *
     * @param dx       GUI-pixel movement to the right
     * @param dy       GUI-pixel movement down
     * @param guiScale the current Minecraft GUI scale
     */
    public void pan(double dx, double dy, double guiScale) {
        float scale = (float) (PAN_SCENE_UNITS_PER_PIXEL / Math.max(1.0, guiScale));
        panX += (float) dx * scale;
        panY -= (float) dy * scale;
    }

    /**
     * Zooms with a mouse-wheel delta.
     *
     * @param scrollY positive when scrolling up/zooming in
     */
    public void zoom(double scrollY) {
        if (!Double.isFinite(scrollY) || scrollY == 0.0) {
            return;
        }
        zoom = clamp(zoom * (float) Math.exp(scrollY * 0.18), MIN_ZOOM, MAX_ZOOM);
    }

    /** Restores the documented default view. */
    public void reset() {
        yaw = 0.0F;
        pitch = 0.0F;
        zoom = DEFAULT_ZOOM;
        panX = 0.0F;
        panY = 0.0F;
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static float wrapDegrees(float value) {
        float wrapped = value % 360.0F;
        return wrapped < -180.0F ? wrapped + 360.0F : wrapped > 180.0F ? wrapped - 360.0F : wrapped;
    }
}
