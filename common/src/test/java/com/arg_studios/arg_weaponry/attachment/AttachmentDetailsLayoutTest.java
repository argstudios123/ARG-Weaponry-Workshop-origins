package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentDetailsLayout;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import org.junit.jupiter.api.Test;

/**
 * The details box pins the preview to its inner top-left, and the name to that same inner top.
 */
class AttachmentDetailsLayoutTest {

    @Test
    void thePreviewSitsOnTheDetailsInnerTopLeft() {
        Rect details = new Rect(40, 80, 220, 90);
        AttachmentDetailsLayout box = AttachmentDetailsLayout.of(details, 6, 4);

        assertEquals(details.x() + 6, box.preview().x());
        assertEquals(details.y() + 6, box.preview().y());
        assertEquals(box.preview().y() + box.framePad(), box.textY());
        assertTrue(box.textX() >= box.preview().right());
        assertEquals(details.bottom() - 6, box.textBottom(), "the text column runs to the box's inner bottom");
        assertTrue(box.textBottom() > box.preview().bottom(),
                "the stat rows are not limited by the preview square's height");
        assertTrue(box.textY() + box.framePad() <= box.textBottom());
    }

    @Test
    void elementScaleDoesNotMoveTheNameAboveThePreview() {
        Rect details = new Rect(10, 10, 400, 160);
        for (int inset : new int[] {2, 4, 6, 8, 12, 16}) {
            AttachmentDetailsLayout box = AttachmentDetailsLayout.of(details, inset, 4);
            assertTrue(box.textY() >= box.preview().y(), "name starts on or below the preview top at inset " + inset);
            assertEquals(box.preview().y() + box.framePad(), box.textY());
            assertTrue(box.preview().y() >= details.y());
        }
    }

    @Test
    void anEmptyBoxProducesAnEmptyPreview() {
        AttachmentDetailsLayout box = AttachmentDetailsLayout.of(new Rect(0, 0, 0, 0), 4, 4);
        assertEquals(0, box.preview().width());
        assertEquals(0, box.textWidth());
    }
}
