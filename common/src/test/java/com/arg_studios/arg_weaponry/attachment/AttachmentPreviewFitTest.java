package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentPreviewFit;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import org.junit.jupiter.api.Test;

/**
 * Slot icons upscale by whole pixel multiples so a 64×64 PNG stays crisp in the preview square.
 */
class AttachmentPreviewFitTest {

    @Test
    void aSlotIconKeepsIntegerScaleInsideASlightlyLargerFrame() {
        Rect frame = new Rect(10, 20, 80, 80);
        Rect icon = AttachmentPreviewFit.iconInside(frame, 8, 64, 64);

        assertEquals(64, icon.width());
        assertEquals(64, icon.height());
        assertEquals(frame.x() + (frame.width() - 64) / 2, icon.x());
        assertEquals(frame.y() + (frame.height() - 64) / 2, icon.y());
    }

    @Test
    void aSlotIconDoublesWhenTheInnerSquareIsAtLeastTwiceTheSource() {
        Rect frame = new Rect(0, 0, 160, 160);
        Rect icon = AttachmentPreviewFit.iconInside(frame, 16, 64, 64);

        assertEquals(128, icon.width());
        assertEquals(0 + (160 - 128) / 2, icon.x());
    }

    @Test
    void aLargerTextureDownscalesToTheInnerSquare() {
        Rect frame = new Rect(0, 0, 40, 40);
        Rect icon = AttachmentPreviewFit.iconInside(frame, 4, 64, 64);

        assertEquals(32, icon.width());
        assertTrue(icon.x() >= frame.x());
        assertTrue(icon.right() <= frame.right());
    }

    @Test
    void anUnknownSourceFillsThePaddedSquare() {
        Rect frame = new Rect(5, 5, 50, 50);
        Rect icon = AttachmentPreviewFit.iconInside(frame, 5, 0, 0);

        assertEquals(40, icon.width());
        assertEquals(10, icon.x());
        assertEquals(10, icon.y());
    }
}
