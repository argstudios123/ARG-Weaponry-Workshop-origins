package com.arg_studios.arg_weaponry.client.hud;

/**
 * The {@code inertia} effect: how far the whole HUD is displaced while the player turns the camera.
 *
 * <h2>Why this class exists</h2>
 * <p>{@code inertia} used to be applied to the HUD's <em>anchor</em>: the origin eased towards the corner the layout computed.
 * That target only changes when the GUI area changes, so during normal play the value had nothing to move towards and the
 * effect could not be seen at all. The value was doing something - it was simply wired to the wrong thing.</p>
 *
 * <p>This class wires it to what a creator actually means by inertia: <strong>camera rotation</strong>. Looking left or right
 * (or up and down) displaces the HUD a few GUI pixels in the opposite direction, the displacement eases with the frame time,
 * and when the camera stops it eases back to zero. The anchor, the padding and the configured size are untouched - the offset
 * is added on top of them - so the HUD returns to exactly where the document puts it.</p>
 *
 * <h2>Strength, not delay</h2>
 * <p>The document value is a strength: {@code 0} disables the effect, {@code 0.3} is the subtle default, {@code 0.5} is
 * moderate and {@code 1.0} is strong. Rotation is converted to degrees per <em>second</em> before it is scaled, so the same
 * turn produces the same displacement at 30, 60 or 240 fps.</p>
 *
 * <p>Pure and package-private: no Minecraft types and no clock. {@link WeaponHudRenderer} reads the player's rotation and the
 * frame delta and calls {@link #update} once per frame; nothing here writes to the player, the weapon or its animation.</p>
 */
final class WeaponHudInertia {

    /**
     * GUI pixels of displacement per degree per second of rotation at {@code strength: 1.0}.
     *
     * <p>Chosen against the real numbers: a normal aiming pan of about {@code 150 deg/s} at the shipped {@code 0.3} gives
     * {@code 150 * 0.05 * 0.3 = 2.25} pixels - a shift one can notice and not one that moves the numbers off the art - while a
     * fast flick reaches the cap below.</p>
     */
    public static final double PIXELS_PER_DEGREE_PER_SECOND = 0.05;

    /** The largest displacement, in GUI pixels, so a 180 degree flick cannot throw the HUD across the screen. */
    public static final double MAX_OFFSET = 12.0;

    /** How fast the displacement follows the rotation, in seconds: attached, but not jittery. */
    public static final double RESPONSE_SECONDS = 0.09;

    /** Longest frame the effect integrates, so a stutter cannot turn into a jump. */
    public static final double MAX_FRAME_SECONDS = 0.1;

    private double offsetX;
    private double offsetY;
    private double lastYaw;
    private double lastPitch;
    private boolean primed;

    /**
     * One frame's displacement of the whole HUD, in GUI pixels.
     *
     * @param x the horizontal displacement; positive moves the HUD right
     * @param y the vertical displacement; positive moves the HUD down
     */
    record Offset(int x, int y) {

        /** No displacement, which is what a disabled or freshly primed effect returns. */
        static final Offset NONE = new Offset(0, 0);
    }

    /**
     * Advances the effect by one frame.
     *
     * @param yaw          the player's yaw in degrees, as {@code Entity#getYRot()} reports it
     * @param pitch        the player's pitch in degrees, as {@code Entity#getXRot()} reports it
     * @param strength     the document's {@code inertia}; {@code 0} or less disables the effect
     * @param frameSeconds the frame time in seconds
     * @return the displacement to apply to the HUD rectangle this frame, never {@code null}
     */
    Offset update(double yaw, double pitch, double strength, double frameSeconds) {
        if (!Double.isFinite(yaw) || !Double.isFinite(pitch)) {
            return Offset.NONE;
        }
        boolean first = !primed;
        if (first) {
            // The first frame after equipping has no previous rotation to compare with: priming here is what keeps the HUD
            // from jumping when a weapon is drawn.
            primed = true;
            lastYaw = yaw;
            lastPitch = pitch;
        }
        double dYaw = wrapDegrees(yaw - lastYaw);
        double dPitch = pitch - lastPitch;
        lastYaw = yaw;
        lastPitch = pitch;
        if (!(strength > 0.0) || !Double.isFinite(strength)) {
            offsetX = 0.0;
            offsetY = 0.0;
            return Offset.NONE;
        }
        double frame = Double.isFinite(frameSeconds)
                ? Math.min(MAX_FRAME_SECONDS, Math.max(0.0, frameSeconds)) : 0.0;
        if (frame <= 0.0 || first) {
            // A paused frame (or the frame that primed the effect) has no velocity to show: hold where we are.
            return current();
        }
        double targetX = clamp(-dYaw / frame * PIXELS_PER_DEGREE_PER_SECOND * strength);
        double targetY = clamp(-dPitch / frame * PIXELS_PER_DEGREE_PER_SECOND * strength);
        offsetX = WeaponHudLayout.approach(offsetX, targetX, RESPONSE_SECONDS * 20.0, frame);
        offsetY = WeaponHudLayout.approach(offsetY, targetY, RESPONSE_SECONDS * 20.0, frame);
        return current();
    }

    /** Forgets the sample history, so the next {@link #update} primes again instead of jumping. */
    void reset() {
        offsetX = 0.0;
        offsetY = 0.0;
        lastYaw = 0.0;
        lastPitch = 0.0;
        primed = false;
    }

    /** @return the current displacement, rounded to whole GUI pixels. */
    private Offset current() {
        return new Offset((int) Math.round(offsetX), (int) Math.round(offsetY));
    }

    private static double clamp(double value) {
        return Math.min(MAX_OFFSET, Math.max(-MAX_OFFSET, value));
    }

    /**
     * @param degrees a rotation in degrees, possibly beyond a full turn after a teleport
     * @return the same rotation in {@code -180..180}, so wrapping the yaw does not flip the displacement
     */
    static double wrapDegrees(double degrees) {
        double wrapped = degrees % 360.0;
        if (wrapped >= 180.0) {
            wrapped -= 360.0;
        }
        if (wrapped < -180.0) {
            wrapped += 360.0;
        }
        return wrapped;
    }
}
