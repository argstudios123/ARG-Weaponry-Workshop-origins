package com.arg_studios.arg_weaponry.attachment.client.gui;

/**
 * A short confirmation (or refusal) that fades in and out over the attachment screen.
 *
 * <p>Pure timing: the screen supplies the message and the clock, this class answers the opacity. Success uses the
 * interface's purple; failure uses the red warning tint.</p>
 */
public final class AttachmentToast {

    /** Fade-in length, in nanoseconds. */
    public static final long FADE_IN_NANOS = 120_000_000L;

    /** How long the message sits at full opacity, in nanoseconds. */
    public static final long HOLD_NANOS = 1_400_000_000L;

    /** Fade-out length, in nanoseconds. */
    public static final long FADE_OUT_NANOS = 280_000_000L;

    /** Total lifetime. */
    public static final long LIFETIME_NANOS = FADE_IN_NANOS + HOLD_NANOS + FADE_OUT_NANOS;

    private final String message;
    private final boolean success;
    private final long startNanos;

    public AttachmentToast(String message, boolean success, long startNanos) {
        this.message = message == null ? "" : message;
        this.success = success;
        this.startNanos = startNanos;
    }

    /** @return the message to draw. */
    public String message() {
        return message;
    }

    /** @return whether this is a successful install/remove (purple) rather than a refusal (red). */
    public boolean success() {
        return success;
    }

    /**
     * @param nowNanos the current {@link System#nanoTime()}
     * @return opacity in {@code 0..1}
     */
    public float alpha(long nowNanos) {
        long elapsed = nowNanos - startNanos;
        if (elapsed < 0 || elapsed >= LIFETIME_NANOS || message.isEmpty()) {
            return 0.0F;
        }
        if (elapsed < FADE_IN_NANOS) {
            return elapsed / (float) FADE_IN_NANOS;
        }
        if (elapsed < FADE_IN_NANOS + HOLD_NANOS) {
            return 1.0F;
        }
        long fade = elapsed - FADE_IN_NANOS - HOLD_NANOS;
        return Math.max(0.0F, 1.0F - fade / (float) FADE_OUT_NANOS);
    }

    /**
     * @param nowNanos the current {@link System#nanoTime()}
     * @return whether the toast has finished
     */
    public boolean expired(long nowNanos) {
        return alpha(nowNanos) <= 0.0F;
    }
}
