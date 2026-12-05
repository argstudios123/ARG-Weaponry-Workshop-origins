package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenClips;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentPanelLayout;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import org.junit.jupiter.api.Test;

/**
 * The panel geometry and the animation clip names the screen relies on.
 */
class AttachmentScreenLayoutTest {

    @Test
    void thePanelsStayOnTheLeftAndTheFooterOnScreen() {
        AttachmentPanelLayout layout = AttachmentPanelLayout.of(854, 480);

        Rect panel = layout.panel();
        assertTrue(panel.x() >= 0 && panel.y() >= 0);
        assertTrue(panel.bottom() <= 480, "the interface never leaves the screen");
        assertTrue(panel.right() <= 854 * 0.6, "the right part of the screen stays free for the world");
        assertEquals(layout.list().x(), layout.slots().right(), "the two upper panels are connected");
        assertEquals(layout.slots().bottom(), layout.info().y());
        assertTrue(layout.footer().y() > layout.info().y());
        assertEquals(layout.slots().width() + layout.list().width(), layout.bodyWidth());
    }

    @Test
    void aTinyScreenStillProducesUsableRectangles() {
        AttachmentPanelLayout layout = AttachmentPanelLayout.of(120, 80);

        assertTrue(layout.panel().width() >= 0);
        assertTrue(layout.panel().height() >= 0);
        assertTrue(layout.panel().bottom() <= 80);
        assertFalse(layout.panel().contains(-1, -1));
    }

    @Test
    void aRowIsClippedToItsPanel() {
        Rect area = new Rect(10, 10, 100, 30);

        assertEquals(2, area.rowCapacity(12));
        assertTrue(area.contains(10, 10));
        assertFalse(area.contains(110, 10));
        assertEquals(6, area.row(12, 2).height(), "a partially visible last row is clipped, not drawn over");
    }

    @Test
    void theScreenClipNamesAreTheAuthoredOnes() {
        assertEquals("anim.model.attachments_screen_position_start", AttachmentScreenClips.START);
        assertEquals("anim.model.attachments_screen_position_loop", AttachmentScreenClips.LOOP);
        assertEquals("anim.model.attachments_screen_position_end", AttachmentScreenClips.END);
        assertTrue(AttachmentScreenClips.isScreenClip(AttachmentScreenClips.LOOP));
        assertFalse(AttachmentScreenClips.isScreenClip("anim.model.idle"));
    }

    @Test
    void aSlotNameBecomesAClipNameAndAnUnusableOneDoesNot() {
        assertEquals("anim.model.attachments_screen_slot_scope", AttachmentScreenClips.slot("scope"));
        assertEquals("anim.model.attachments_screen_slot_scope_accessory",
                AttachmentScreenClips.slot("scope-accessory"));
        assertNull(AttachmentScreenClips.slot(""));
        assertNull(AttachmentScreenClips.slot(null));
    }
}
