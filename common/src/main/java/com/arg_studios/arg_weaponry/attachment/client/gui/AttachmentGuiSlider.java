package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;

/**
 * One slider of the attachment screen's compact settings control.
 *
 * <p>Pure geometry and value maths, so the mapping from a pointer position to a value, the clamping at both ends and the
 * knob position can be asserted without a framebuffer. The screen only draws what this returns and stores the value it
 * produces.</p>
 *
 * @param track the rectangle the slider is drawn in: the whole clickable strip, not just the rail
 * @param min   the smallest value
 * @param max   the largest value
 * @param step  the granularity the value snaps to; {@code 0} means continuous
 * @param value the current value, inside {@code min}-{@code max}
 */
public record AttachmentGuiSlider(Rect track, float min, float max, float step, float value) {

    public AttachmentGuiSlider {
        if (track == null) {
            throw new IllegalArgumentException("A slider needs a track");
        }
        if (!(max > min)) {
            throw new IllegalArgumentException("A slider needs max > min");
        }
        value = value(min, max, value);
    }

    /**
     * @param track the clickable strip
     * @param min   the smallest value
     * @param max   the largest value
     * @param step  the granularity, {@code 0} for continuous
     * @param value the current value
     * @return the slider, with the value clamped into range
     */
    public static AttachmentGuiSlider of(Rect track, float min, float max, float step, float value) {
        return new AttachmentGuiSlider(track, min, max, step, value);
    }

    /** @return where the value sits between {@code min} and {@code max}, from {@code 0} to {@code 1}. */
    public float normalised() {
        return (value - min) / (max - min);
    }

    /** @return the x of the knob's centre, in GUI pixels. */
    public int knobX() {
        int inset = knobRadius();
        int left = track.x() + inset;
        int span = Math.max(0, track.width() - 2 * inset);
        return left + Math.round(span * normalised());
    }

    /** @return the knob's radius: a quarter of the track's height, never larger than three pixels. */
    public int knobRadius() {
        return Math.max(2, Math.min(3, track.height() / 4));
    }

    /**
     * @param mouseX the pointer's x
     * @param mouseY the pointer's y
     * @return whether the pointer is on the slider's strip
     */
    public boolean contains(double mouseX, double mouseY) {
        return track.contains(mouseX, mouseY);
    }

    /**
     * Maps a pointer position to a value.
     *
     * @param mouseX the pointer's x
     * @return the value at that position, clamped and snapped to {@link #step}
     */
    public float valueAt(double mouseX) {
        int inset = knobRadius();
        int left = track.x() + inset;
        int span = Math.max(1, track.width() - 2 * inset);
        float ratio = (float) ((mouseX - left) / span);
        float raw = min + (max - min) * clamp(ratio);
        if (step > 0.0F) {
            raw = min + Math.round((raw - min) / step) * step;
        }
        return value(min, max, raw);
    }

    /**
     * @param newValue the new value
     * @return a copy with that value, clamped and snapped
     */
    public AttachmentGuiSlider withValue(float newValue) {
        float snapped = step > 0.0F ? min + Math.round((newValue - min) / step) * step : newValue;
        return new AttachmentGuiSlider(track, min, max, step, value(min, max, snapped));
    }

    /**
     * @param percent whether the value is a percentage of its range rather than an absolute number
     * @return the label shown beside the slider
     */
    public String label(boolean percent) {
        if (percent) {
            return Math.round(value * 100.0F) + "%";
        }
        return String.format(java.util.Locale.ROOT, "%.2fx", value);
    }

    private static float clamp(float ratio) {
        return Math.max(0.0F, Math.min(1.0F, ratio));
    }

    private static float value(float min, float max, float value) {
        return Math.max(min, Math.min(max, value));
    }
}
