package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

/**
 * The camera-relative inertia of the dynamic crosshair.
 *
 * <p>When the player turns the camera, the crosshair is displaced the other way for a moment, which reads as the reticle having
 * weight behind it: turn right and it drifts left, look up and it drifts down. When the turning stops it eases back to the
 * centre. This is a presentation-only effect and completely separate from {@code dynamic_crosshair_inertia}, which changes how
 * fast the arms expand and contract; neither value can influence the other.</p>
 *
 * <h2>Mapping</h2>
 * <ul>
 *   <li><strong>rate</strong> - the frame's own yaw and pitch delta divided by the frame's own time, in degrees per second,
 *   clamped to {@link DynamicCrosshairDefaults#CAMERA_INERTIA_REFERENCE_RATE}; dividing by the frame time is what makes the
 *   effect independent of the frame rate;</li>
 *   <li><strong>reach</strong> - {@link DynamicCrosshairDefaults#CAMERA_INERTIA_DISPLACEMENT} times {@code inertia / 5}, so
 *   level {@code 0} disables the effect entirely and level {@code 5} allows the documented maximum;</li>
 *   <li><strong>displacement</strong> - {@code -rate / reference * reach} on each axis, i.e. opposite the rotation;</li>
 *   <li><strong>smoothing</strong> - an exponential approach with {@link DynamicCrosshairDefaults#CAMERA_INERTIA_ATTACK} on the
 *   way out and the softer {@link DynamicCrosshairDefaults#CAMERA_INERTIA_RELEASE} on the way back, so the return is gradual
 *   and never oscillates.</li>
 * </ul>
 *
 * <h2>Discontinuities</h2>
 * <p>A frame that rotates further than {@link DynamicCrosshairDefaults#CAMERA_INERTIA_MAX_FRAME_ROTATION} is not a turn but a
 * teleport, a respawn or the first frame of a world: it only re-seeds the tracked angle, so the crosshair eases back instead of
 * being thrown. Yaw is wrapped into {@code -180..180} before it is measured, so crossing the seam at 180 degrees is an ordinary
 * two-degree turn and not a 358-degree one. The first frame after construction or {@link #reset()} also only re-seeds.</p>
 *
 * <p>The class holds no Minecraft types, so the whole behaviour is testable headlessly.</p>
 */
public final class DynamicCrosshairCameraInertia {

    /** Sentinel for "no angle tracked yet"; any real yaw or pitch differs from it. */
    private static final double UNTRACKED = Double.NaN;

    private double yaw = UNTRACKED;
    private double pitch = UNTRACKED;
    private double offsetX;
    private double offsetY;

    /**
     * Tracks one rendered frame.
     *
     * @param seconds the frame time in seconds; negative or non-finite values only re-seed the angles
     * @param yaw     the camera yaw in degrees, in Minecraft's wrapping convention
     * @param pitch   the camera pitch in degrees, positive downwards
     * @param inertia the configured {@code camera_inertia}, {@code 0..5}
     */
    public void update(double seconds, double yaw, double pitch, float inertia) {
        if (!Double.isFinite(yaw) || !Double.isFinite(pitch)) {
            return;
        }
        double step = Double.isFinite(seconds)
                ? Math.max(0.0D, Math.min(seconds, DynamicCrosshairDefaults.MAX_FRAME_SECONDS))
                : 0.0D;
        boolean first = Double.isNaN(this.yaw) || Double.isNaN(this.pitch);
        double previousYaw = this.yaw;
        double previousPitch = this.pitch;
        this.yaw = yaw;
        this.pitch = pitch;
        if (first || step <= 0.0D) {
            // Nothing can be measured yet: remember where the camera is and leave the crosshair where it is.
            return;
        }

        double deltaYaw = wrapDegrees(yaw - previousYaw);
        double deltaPitch = pitch - previousPitch;
        if (Math.abs(deltaYaw) > DynamicCrosshairDefaults.CAMERA_INERTIA_MAX_FRAME_ROTATION
                || Math.abs(deltaPitch) > DynamicCrosshairDefaults.CAMERA_INERTIA_MAX_FRAME_ROTATION) {
            // A discontinuity rather than a turn: forget the jump and let the displacement fade out.
            deltaYaw = 0.0D;
            deltaPitch = 0.0D;
        }

        double reach = reach(inertia);
        double targetX = -rate(deltaYaw, step) * reach;
        double targetY = -rate(deltaPitch, step) * reach;
        this.offsetX = approach(this.offsetX, targetX, step);
        this.offsetY = approach(this.offsetY, targetY, step);
    }

    /** @return the horizontal displacement, in GUI pixels; negative means towards the left edge of the screen */
    public double offsetX() {
        return this.offsetX;
    }

    /** @return the vertical displacement, in GUI pixels; negative means towards the top edge of the screen */
    public double offsetY() {
        return this.offsetY;
    }

    /** @return whether the displacement is large enough to be worth a sub-pixel translation */
    public boolean isDisplaced() {
        return Math.abs(this.offsetX) > 1.0E-4D || Math.abs(this.offsetY) > 1.0E-4D;
    }

    /**
     * Forgets the tracked angle and centres the crosshair again.
     *
     * <p>Called whenever the crosshair is hidden or no weapon is drawn, so reappearing never shows a stale displacement, and
     * the next frame only re-seeds the angles instead of measuring a turn that never happened.</p>
     */
    public void reset() {
        this.yaw = UNTRACKED;
        this.pitch = UNTRACKED;
        this.offsetX = 0.0D;
        this.offsetY = 0.0D;
    }

    /**
     * @param inertia the configured level, {@code 0..5}
     * @return the largest displacement that level may reach, in GUI pixels
     */
    static double reach(double inertia) {
        double clamped = Math.max(DynamicCrosshairConfig.MIN_INERTIA,
                Math.min(DynamicCrosshairConfig.MAX_INERTIA, Double.isFinite(inertia) ? inertia : 0.0D));
        return DynamicCrosshairDefaults.CAMERA_INERTIA_DISPLACEMENT * (clamped / DynamicCrosshairConfig.MAX_INERTIA);
    }

    /**
     * @param degrees a rotation, in degrees
     * @param seconds the frame time, in seconds
     * @return the rotation rate, in degrees per second, clamped to the reference rate
     */
    private static double rate(double degrees, double seconds) {
        double raw = degrees / seconds / DynamicCrosshairDefaults.CAMERA_INERTIA_REFERENCE_RATE;
        return Math.max(-1.0D, Math.min(1.0D, raw));
    }

    /**
     * @param current the current displacement
     * @param target  the wanted displacement
     * @param seconds the frame time, in seconds
     * @return the new displacement, using the attack when it grows and the softer release when it returns
     */
    private static double approach(double current, double target, double seconds) {
        boolean growing = Math.abs(target) > Math.abs(current);
        double tau = growing
                ? DynamicCrosshairDefaults.CAMERA_INERTIA_ATTACK
                : DynamicCrosshairDefaults.CAMERA_INERTIA_RELEASE;
        double factor = 1.0D - Math.exp(-seconds / tau);
        return current + (target - current) * factor;
    }

    /**
     * @param degrees any angle
     * @return the same angle in {@code -180..180}, so a turn across the seam stays a small turn
     */
    static double wrapDegrees(double degrees) {
        double wrapped = degrees % 360.0D;
        if (wrapped > 180.0D) {
            wrapped -= 360.0D;
        } else if (wrapped < -180.0D) {
            wrapped += 360.0D;
        }
        return wrapped;
    }
}
