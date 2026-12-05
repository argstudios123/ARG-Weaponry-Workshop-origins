package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

/**
 * The positional inertia of the {@code static_image} crosshair.
 *
 * <p>The static mode is one whole texture that is never expanded, so its inertia cannot be an animation of parts: it is a small
 * positional lag of the entire image behind the player's own movement, which is the only "weight" a single picture can show
 * without changing the picture. The image stays one blit; the drift is a sub-pixel offset of that blit.</p>
 *
 * <h2>Mapping</h2>
 * <ul>
 *   <li><strong>amplitude</strong> - {@code STATIC_DRIFT_PIXELS * inertia / MAX_INERTIA}, so inertia {@code 0} keeps the image
 *   exactly centred (the historical behaviour) and inertia {@code 5} drifts the full documented distance;</li>
 *   <li><strong>speed</strong> - the same {@link DynamicCrosshairSpread#inertiaFactor} mapping as the animated arms, so the
 *   heavier the setting, the more slowly the image returns.</li>
 * </ul>
 *
 * <p>The direction is always <em>opposite</em> the movement in screen space: strafing right pushes the image left and walking
 * forward pushes it down, which reads as the image lagging behind the player. The offsets are clamped to the documented
 * distance, approached exponentially (so they never overshoot or oscillate) and integrated from the frame time, so the motion is
 * independent of the frame rate.</p>
 *
 * <p>The class holds no Minecraft types, so the behaviour is testable headlessly.</p>
 */
public final class DynamicCrosshairDrift {

    private double offsetX;
    private double offsetY;

    /**
     * Advances the drift.
     *
     * @param seconds      the frame time in seconds; negative or non-finite values advance nothing
     * @param rightSpeed   the player's speed along their right axis, in blocks per tick
     * @param forwardSpeed the player's speed along their view axis, in blocks per tick
     * @param inertia      the configured {@code static_crosshair_inertia}, {@code 0..5}
     */
    public void update(double seconds, double rightSpeed, double forwardSpeed, float inertia) {
        double step = Double.isFinite(seconds)
                ? Math.max(0.0D, Math.min(seconds, DynamicCrosshairDefaults.MAX_FRAME_SECONDS))
                : 0.0D;
        double clampedInertia = Math.max(DynamicCrosshairConfig.MIN_INERTIA,
                Math.min(DynamicCrosshairConfig.MAX_INERTIA, Double.isFinite(inertia) ? inertia : 0.0D));
        double reach = DynamicCrosshairDefaults.STATIC_DRIFT_PIXELS
                * (clampedInertia / DynamicCrosshairConfig.MAX_INERTIA);
        double response = DynamicCrosshairDefaults.STATIC_DRIFT_RESPONSE
                * DynamicCrosshairSpread.inertiaFactor(clampedInertia);

        double targetX = -axis(rightSpeed) * reach;
        double targetY = axis(forwardSpeed) * reach;
        this.offsetX = DynamicCrosshairSpread.approach(this.offsetX, targetX, step, response);
        this.offsetY = DynamicCrosshairSpread.approach(this.offsetY, targetY, step, response);
    }

    /** @return the horizontal offset of the image, in GUI pixels; negative is towards the left edge of the screen */
    public double offsetX() {
        return this.offsetX;
    }

    /** @return the vertical offset of the image, in GUI pixels; positive is towards the bottom edge of the screen */
    public double offsetY() {
        return this.offsetY;
    }

    /** @return whether the image is far enough from the centre to be worth a sub-pixel blit */
    public boolean isMoving() {
        return Math.abs(this.offsetX) > 1.0E-4D || Math.abs(this.offsetY) > 1.0E-4D;
    }

    /** Returns the image to the exact centre, so a hidden or disabled crosshair reappears centred. */
    public void reset() {
        this.offsetX = 0.0D;
        this.offsetY = 0.0D;
    }

    /**
     * @param speed a speed in blocks per tick
     * @return the speed as a fraction of walking, clamped to {@code -1..1} so the drift cannot run away when sprinting
     */
    private static double axis(double speed) {
        if (!Double.isFinite(speed)) {
            return 0.0D;
        }
        return Math.max(-1.0D, Math.min(1.0D, speed / DynamicCrosshairDefaults.WALK_SPEED));
    }
}
