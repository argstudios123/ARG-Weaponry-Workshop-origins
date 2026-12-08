package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiSlider;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import org.junit.jupiter.api.Test;

/**
 * The settings control's slider: the mapping from a pointer position to a value, its clamping, its snapping and the knob
 * the screen draws.
 */
class AttachmentGuiSliderTest {

    private static AttachmentGuiSlider slider(float value) {
        return AttachmentGuiSlider.of(new Rect(20, 10, 100, 5), 0.75F, 1.50F, 0.05F, value);
    }

    @Test
    void theValueIsMappedAcrossTheUsablePartOfTheTrack() {
        AttachmentGuiSlider slider = slider(1.0F);

        assertEquals(0.75F, slider.valueAt(20.0D), 0.001F, "the left end is the minimum");
        assertEquals(1.50F, slider.valueAt(120.0D), 0.001F, "the right end is the maximum");
        float middle = slider.valueAt(70.0D);
        // The middle of the strip lands on the middle of the range, up to one snap step (the scale snaps to 0.05).
        assertEquals(1.125F, middle, 0.051F, "the middle of the track is the middle of the range");
    }

    @Test
    void aPointerOutsideTheTrackClampsInsteadOfEscapingTheRange() {
        AttachmentGuiSlider slider = slider(1.0F);

        assertEquals(0.75F, slider.valueAt(-500.0D), 0.001F);
        assertEquals(1.50F, slider.valueAt(9000.0D), 0.001F);
    }

    @Test
    void theValueSnapsToItsStepSoAPersistedSettingIsReadable() {
        AttachmentGuiSlider slider = slider(1.0F);

        float value = slider.valueAt(64.0D);
        float steps = (value - 0.75F) / 0.05F;
        assertEquals(Math.round(steps), steps, 0.0001F, "the value is always a whole number of steps above the minimum");
    }

    @Test
    void theKnobStaysInsideTheTrackAndFollowsTheValue() {
        AttachmentGuiSlider low = slider(0.75F);
        AttachmentGuiSlider high = slider(1.50F);

        assertTrue(low.knobX() >= low.track().x());
        assertTrue(high.knobX() <= high.track().right());
        assertTrue(low.knobX() < high.knobX(), "a larger value draws the knob further right");
    }

    @Test
    void onlyTheTrackAreaIsClickableAndTheValueIsClampedOnConstruction() {
        AttachmentGuiSlider slider = slider(9.0F);

        assertTrue(slider.contains(30.0D, 12.0D));
        assertFalse(slider.contains(30.0D, 40.0D));
        assertEquals(1.50F, slider.value(), 0.001F, "a value above the maximum is clamped");
        assertFalse(slider.withValue(-4.0F).value() < 0.75F);
    }

    @Test
    void theLabelsAreTheOnesTheControlShows() {
        assertEquals("1.00x", slider(1.0F).label(false));
        assertEquals("100%", slider(1.0F).label(true));
        assertEquals("0.75x", slider(0.75F).label(false));
    }
}
