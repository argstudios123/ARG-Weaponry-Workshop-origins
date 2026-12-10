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
 * The geometry of the reference composition and the animation clip names the screen relies on.
 */
class AttachmentScreenLayoutTest {

    @Test
    void theThreeRegionsSitWhereTheReferencePutsThem() {
        AttachmentPanelLayout layout = AttachmentPanelLayout.of(854, 480);

        Rect panel = layout.panel();
        assertTrue(panel.x() >= 0 && panel.y() >= 0);
        assertTrue(panel.bottom() <= 480, "the interface never leaves the screen");
        assertTrue(panel.right() <= 854 * 0.67, "the right of the screen stays free for the weapon");
        assertTrue(layout.slots().right() <= layout.nav().x(), "the two columns are separated");
        assertEquals(layout.nav().x(), layout.options().x(), "the configuration column is one column");
        assertEquals(layout.nav().x(), layout.details().x());
        assertTrue(layout.nav().bottom() <= layout.options().y(), "the navigation line sits above the options");
        assertTrue(layout.options().bottom() <= layout.details().y(), "the details box is last in the column");
        assertTrue(layout.details().bottom() <= layout.controls().y(), "the control bar is under both columns");
        assertTrue(layout.header().bottom() <= layout.slots().y(), "the branding bar is above the columns");
        assertTrue(layout.controls().bottom() <= 480);
        assertEquals(layout.header().x(), layout.controls().x(), "the bars share the block's left edge");
        assertEquals(layout.header().width(), layout.controls().width(), "the bars share the block's width");
    }

    @Test
    void theWeaponSelectorFloatsInTheTopRightCorner() {
        AttachmentPanelLayout layout = AttachmentPanelLayout.of(854, 480);
        Rect selector = layout.weaponSelector();

        assertTrue(selector.width() > 0 && selector.height() > 0);
        assertTrue(selector.x() >= layout.panel().right(), "it sits outside the interface block");
        assertTrue(selector.right() <= 854, "and inside the window");
        assertTrue(selector.y() >= 0 && selector.bottom() <= layout.slots().y());
        assertTrue(selector.height() <= layout.header().height(), "it aligns with the branding bar");
    }

    @Test
    void theRowsNeverLeaveTheirRegion() {
        AttachmentPanelLayout layout = AttachmentPanelLayout.of(854, 480);
        Rect slotRows = layout.slotRows();
        Rect optionRows = layout.optionRows();

        assertTrue(slotRows.y() >= layout.slots().y() + layout.titleHeight());
        assertTrue(slotRows.bottom() <= layout.slots().bottom());
        assertTrue(slotRows.right() <= layout.slots().right());
        assertTrue(optionRows.y() >= layout.options().y() + layout.titleHeight());
        assertTrue(optionRows.bottom() <= layout.details().y(), "the option cards stop at the details box");
        assertTrue(optionRows.right() <= layout.options().right());
        assertTrue(layout.slotRowHeight() >= 20, "a slot card is tall enough for icon, name and subtitle");
        assertTrue(layout.optionRowHeight() >= 20, "an option card is tall enough for icon, name and kind");
        assertTrue(slotRows.rowCapacity(layout.slotRowHeight()) >= 2);
        assertTrue(optionRows.rowCapacity(layout.optionRowHeight()) >= 1);
    }

    @Test
    void scalingNeverPushesTheInterfaceOutsideTheScreen() {
        // The screen lays itself out once on the design canvas and draws that canvas with one factor, clamped to the
        // window. This is exactly that geometry: nothing may leave the window at any scale or resolution.
        float[] scales = {0.5F, 0.75F, 0.9F, 1.0F, 1.25F, 1.5F, 2.5F};
        int[][] sizes = {{320, 240}, {640, 360}, {854, 480}, {1280, 720}, {1920, 1080}, {2560, 1440}, {3840, 2160}};
        for (float scale : scales) {
            for (int[] size : sizes) {
                com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiCanvas canvas =
                        com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiCanvas.of(size[0], size[1]);
                AttachmentPanelLayout layout = AttachmentPanelLayout.of(canvas.designWidth(), canvas.designHeight());
                float render = canvas.renderScale(size[0], size[1], scale);

                float right = layout.panel().right() * render;
                float bottom = layout.controls().bottom() * render;
                assertTrue(layout.header().x() * render >= 0.0F);
                assertTrue(right <= size[0] + 0.5F, "fits the width at scale " + scale + " on " + size[0]);
                assertTrue(bottom <= size[1] + 0.5F, "fits the height at scale " + scale + " on " + size[1]);
                assertTrue(right <= size[0] * 0.68F,
                        "the weapon stays visible at scale " + scale + " on " + size[0]);
            }
        }
    }

    @Test
    void aTinyScreenStillProducesUsableRectangles() {
        for (int[] size : new int[][] {{120, 80}, {320, 200}, {640, 360}}) {
            AttachmentPanelLayout layout = AttachmentPanelLayout.of(size[0], size[1]);
            assertTrue(layout.panel().width() >= 0 && layout.panel().height() >= 0);
            assertTrue(layout.controls().bottom() <= size[1]);
            assertTrue(layout.details().width() >= 0 && layout.details().height() >= 0);
            assertFalse(layout.panel().contains(-1, -1));
            assertTrue(layout.panel().right() <= size[0]);
        }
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
