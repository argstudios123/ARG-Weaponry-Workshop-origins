package com.arg_studios.arg_weaponry.client.display.editor.preview;

/**
 * Interactive camera state for the display editor preview.
 *
 * <p>Orbit, framing and first-person lock follow Blockbench's display mode
 * ({@code js/display_mode/display_mode.js} {@code loadThirdRight}/{@code loadFirstRight}/… and
 * {@code OrbitControls.rotateLeft}). Positions there are in 16-unit model space; this class stores
 * them as blocks (divide by 16).</p>
 */
public final class DisplayPreviewCamera {

    /** Blockbench {@code loadThirdRight}: position [-44, 40, -44], target [0, 14, 0]. */
    public static final Look THIRDPERSON = look(-44, 40, -44, 0, 14, 0);

    /** Blockbench {@code loadHead}: position [-30, 40, -30], target [0, 22, 0]. */
    public static final Look HEAD = look(-30, 40, -30, 0, 22, 0);

    /** Blockbench {@code loadGround}: position [-40, 37, -40], target [0, 3, 0]. */
    public static final Look GROUND = look(-40, 37, -40, 0, 3, 0);

    /** Blockbench {@code loadFixed}: position [-24, 18, -50], target [0, 1, -5]. */
    public static final Look FIXED = look(-24, 18, -50, 0, 1, -5);

    /** Blockbench {@code loadShelf}: position [-30, 25, -30], target [0, 8, 0]. */
    public static final Look SHELF = look(-30, 25, -30, 0, 8, 0);

    /** Blockbench {@code loadGUI}: orthographic position [0, 0, 32], target [0, 0, 0]. */
    public static final Look GUI = look(0, 0, 32, 0, 0, 0);

    /**
     * Blockbench {@code loadFirstRight}/{@code loadFirstLeft}: position [0, 24, 32.4], target [0, 24, 0],
     * orbit disabled.
     */
    public static final Look FIRST_PERSON = look(0, 24, 32.4F, 0, 24, 0);

    /** Orbit sensitivity, in degrees per GUI pixel of mouse drag. */
    public static final float ORBIT_DEGREES_PER_PIXEL = 0.45F;

    /** Vertical orbit limit, so the scene cannot roll past a useful top/bottom view. */
    public static final float MAX_PITCH_DEGREES = 80.0F;

    /** Scene units per GUI pixel at GUI scale 1. The screen divides by the current GUI scale. */
    public static final float PAN_SCENE_UNITS_PER_PIXEL = 1.0F / 20.0F;

    /** How far the wheel can zoom out (25%). */
    public static final float MIN_ZOOM = 0.25F;

    /** How far the wheel can zoom in (800%). */
    public static final float MAX_ZOOM = 8.0F;

    /**
     * One Blockbench display-slot camera, in blocks.
     *
     * @param fromX camera X
     * @param fromY camera Y
     * @param fromZ camera Z
     * @param atX   look-at X
     * @param atY   look-at Y
     * @param atZ   look-at Z
     * @param yaw   azimuth around world up, degrees
     * @param pitch elevation, degrees
     * @param distance camera-to-target distance
     * @param firstPerson whether orbit and pan are locked
     */
    public record Look(float fromX, float fromY, float fromZ, float atX, float atY, float atZ,
                       float yaw, float pitch, float distance, boolean firstPerson) {
    }

    /**
     * @param fromX16 Blockbench camera X (16-unit space)
     * @param fromY16 Blockbench camera Y
     * @param fromZ16 Blockbench camera Z
     * @param atX16   Blockbench target X
     * @param atY16   Blockbench target Y
     * @param atZ16   Blockbench target Z
     * @return the look in blocks, with yaw/pitch derived from the offset
     */
    public static Look look(float fromX16, float fromY16, float fromZ16, float atX16, float atY16, float atZ16) {
        float fromX = fromX16 / 16.0F;
        float fromY = fromY16 / 16.0F;
        float fromZ = fromZ16 / 16.0F;
        float atX = atX16 / 16.0F;
        float atY = atY16 / 16.0F;
        float atZ = atZ16 / 16.0F;
        float dx = fromX - atX;
        float dy = fromY - atY;
        float dz = fromZ - atZ;
        float horizontal = (float) Math.sqrt(dx * dx + dz * dz);
        float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(dy, Math.max(1.0E-4F, horizontal)));
        boolean firstPerson = fromY16 == 24.0F && atY16 == 24.0F && fromZ16 > 30.0F;
        return new Look(fromX, fromY, fromZ, atX, atY, atZ, yaw, pitch, Math.max(0.25F, distance), firstPerson);
    }

    /**
     * @param context a serialized display context
     * @return Blockbench's camera for that slot
     */
    public static Look preset(String context) {
        if (context == null) {
            return THIRDPERSON;
        }
        return switch (context) {
            case "firstperson_righthand", "firstperson_lefthand" -> FIRST_PERSON;
            case "head" -> HEAD;
            case "ground" -> GROUND;
            case "fixed" -> FIXED;
            case "on_shelf" -> SHELF;
            case "gui" -> GUI;
            default -> THIRDPERSON;
        };
    }

    private float yaw;
    private float pitch;
    private float zoom = 1.0F;
    private float panX;
    private float panY;
    private float atX;
    private float atY;
    private float atZ;
    private float distance = 4.0F;
    private boolean firstPerson;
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

    /** @return look-at X in blocks. */
    public float atX() {
        return atX;
    }

    /** @return look-at Y in blocks. */
    public float atY() {
        return atY;
    }

    /** @return look-at Z in blocks. */
    public float atZ() {
        return atZ;
    }

    /** @return camera-to-target distance in blocks. */
    public float distance() {
        return distance / Math.max(0.25F, zoom);
    }

    /** @return whether this context locks orbit and pan. */
    public boolean firstPerson() {
        return firstPerson;
    }

    /**
     * Orbits like Blockbench {@code OrbitControls}: mouse right decreases azimuth so the model's
     * front follows the cursor to the right. Pitch is clamped; there is no roll.
     *
     * @param dx GUI-pixel movement to the right
     * @param dy GUI-pixel movement down
     */
    public void orbit(double dx, double dy) {
        if (firstPerson) {
            return;
        }
        yaw = wrapDegrees(yaw - (float) dx * ORBIT_DEGREES_PER_PIXEL);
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
        if (firstPerson) {
            return;
        }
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
        if (firstPerson || !Double.isFinite(scrollY) || scrollY == 0.0) {
            return;
        }
        zoom = clamp(zoom * (float) Math.exp(scrollY * 0.18), MIN_ZOOM, MAX_ZOOM);
    }

    /** @return zoom as a percentage, 100 at the Blockbench default distance. */
    public int zoomPercent() {
        return Math.round(zoom * 100.0F);
    }

    /** Restores the Blockbench default view for the current context. */
    public void reset() {
        applyLook(preset(context));
    }

    /**
     * Loads the Blockbench camera when the context changed.
     *
     * @param next the serialized context name
     */
    public void syncContext(String next) {
        String name = next == null ? "" : next;
        if (name.equals(context)) {
            return;
        }
        context = name;
        applyLook(preset(name));
    }

    private void applyLook(Look look) {
        yaw = look.yaw();
        pitch = clamp(look.pitch(), -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES);
        zoom = 1.0F;
        panX = 0.0F;
        panY = 0.0F;
        atX = look.atX();
        atY = look.atY();
        atZ = look.atZ();
        distance = look.distance();
        firstPerson = look.firstPerson();
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static float wrapDegrees(float value) {
        float wrapped = value % 360.0F;
        return wrapped < -180.0F ? wrapped + 360.0F : wrapped > 180.0F ? wrapped - 360.0F : wrapped;
    }
}
