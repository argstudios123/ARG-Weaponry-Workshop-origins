package com.arg_studios.arg_weaponry.attachment.client.gui;

/**
 * The attachment screen's open and close transition: a short fade with a small vertical settle.
 *
 * <p>Pure state and timing, so the curve, the durations and the edge cases - a close requested twice, a close requested
 * before the open finished, a screen that is removed while it is still fading - are asserted headlessly. The screen only
 * reads {@link #alpha()}, {@link #offsetY()} and {@link #acceptsInput()} from here; it owns no timing of its own.</p>
 *
 * <h2>Why the duration is what it is</h2>
 * <p>Both transitions are inside the 150-220 ms window the interface asks for: long enough to read as motion, short enough
 * that a player who pressed the key is already looking at the finished screen. The curve is an ease-out on the way in
 * (fastest at the start, settling at the end) and an ease-in on the way out (slow at the start, quick at the end), which
 * is what makes the interface feel like it snaps into place and leaves without dragging.</p>
 *
 * <h2>What moves</h2>
 * <p>Only the whole composition, and only by a few design units: the panels rise into position as they fade in and sink a
 * little as they fade out. Nothing inside the layout is animated, so the reference composition, the global scale and the
 * element scale are untouched at every frame of the transition.</p>
 */
public final class AttachmentScreenAnimation {

    /** How long the opening transition takes, in seconds. */
    public static final double OPEN_SECONDS = 0.18D;

    /** How long the closing transition takes, in seconds. */
    public static final double CLOSE_SECONDS = 0.16D;

    /**
     * How far the composition travels during a transition, in design units.
     *
     * <p>Small on purpose: the interface is a panel over a live world, so a big slide would read as a screen transition
     * rather than as the panel arriving.</p>
     */
    public static final float RISE = 7.0F;

    /** The phase of the transition. */
    public enum Phase {

        /** The screen is opening. */
        OPENING,

        /** The screen is fully open and interactive. */
        OPEN,

        /** The screen is closing; input is no longer accepted. */
        CLOSING,

        /** The closing transition finished; the screen must be dismissed now. */
        CLOSED
    }

    private Phase phase = Phase.OPENING;
    private double elapsed;

    /** @return a transition that starts opening immediately, which is what a freshly opened screen wants. */
    public static AttachmentScreenAnimation opening() {
        return new AttachmentScreenAnimation();
    }

    /** @return a transition that is already open, i.e. no opening motion (used by the layout tests and previews). */
    public static AttachmentScreenAnimation open() {
        AttachmentScreenAnimation animation = new AttachmentScreenAnimation();
        animation.phase = Phase.OPEN;
        animation.elapsed = OPEN_SECONDS;
        return animation;
    }

    /**
     * Advances the transition.
     *
     * @param deltaSeconds the frame's length in seconds; a non-finite or negative value advances nothing
     */
    public void advance(double deltaSeconds) {
        if (!Double.isFinite(deltaSeconds) || deltaSeconds <= 0.0D) {
            return;
        }
        if (phase == Phase.OPENING) {
            elapsed += deltaSeconds;
            if (elapsed >= OPEN_SECONDS) {
                elapsed = OPEN_SECONDS;
                phase = Phase.OPEN;
            }
        } else if (phase == Phase.CLOSING) {
            elapsed += deltaSeconds;
            if (elapsed >= CLOSE_SECONDS) {
                elapsed = CLOSE_SECONDS;
                phase = Phase.CLOSED;
            }
        }
    }

    /**
     * Starts the closing transition, once.
     *
     * <p>Idempotent by design: the screen calls it from the close key, from a close request and from a screen replacement,
     * and a second call must not restart the fade or replay its sound.</p>
     *
     * @return whether this call started the transition (i.e. the caller should play the closing cue)
     */
    public boolean close() {
        if (phase == Phase.CLOSING || phase == Phase.CLOSED) {
            return false;
        }
        phase = Phase.CLOSING;
        elapsed = 0.0D;
        return true;
    }

    /** @return whether the animation is fading the interface out. */
    public boolean closing() {
        return phase == Phase.CLOSING;
    }

    /** @return whether the fade-out has finished and the screen should be dismissed. */
    public boolean finished() {
        return phase == Phase.CLOSED;
    }

    /** @return whether the pointer, keys and clicks may reach the interface. */
    public boolean acceptsInput() {
        return phase == Phase.OPEN || (phase == Phase.OPENING && elapsed >= OPEN_SECONDS * 0.6D);
    }

    /**
     * @return the interface's opacity for this frame, from {@code 0} (invisible) to {@code 1} (fully drawn)
     */
    public float alpha() {
        return switch (phase) {
            case OPEN -> 1.0F;
            case OPENING -> easeOut((float) (elapsed / OPEN_SECONDS));
            case CLOSING -> 1.0F - easeIn((float) (elapsed / CLOSE_SECONDS));
            case CLOSED -> 0.0F;
        };
    }

    /**
     * @return how far the composition is displaced for this frame, in design units: positive while it is still below its
     *         final position
     */
    public float offsetY() {
        return RISE * (1.0F - alpha());
    }

    /** @return the phase, for diagnostics and tests. */
    public Phase phase() {
        return phase;
    }

    /**
     * @param t a share of the transition, clamped to {@code 0}-{@code 1}
     * @return the ease-out curve used while opening
     */
    public static float easeOut(float t) {
        float clamped = clamp01(t);
        float inverse = 1.0F - clamped;
        return 1.0F - inverse * inverse * inverse;
    }

    /**
     * @param t a share of the transition, clamped to {@code 0}-{@code 1}
     * @return the ease-in curve used while closing
     */
    public static float easeIn(float t) {
        float clamped = clamp01(t);
        return clamped * clamped * clamped;
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
