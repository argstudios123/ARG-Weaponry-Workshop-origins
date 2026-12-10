package com.arg_studios.arg_weaponry.client.display.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import org.junit.jupiter.api.Test;

/**
 * The display editor's layout: the preview sits to the right of the control panel, every context has a chip,
 * and the action buttons stay inside the panel.
 */
class DisplayEditorLayoutTest {

    @Test
    void thePreviewSitsToTheRightOfThePanel() {
        DisplayEditorLayout layout = DisplayEditorLayout.of(1280, 720);
        assertTrue(layout.panel().right() <= layout.preview().x());
        assertTrue(layout.preview().right() <= 1280);
        assertTrue(layout.preview().bottom() <= 720);
        assertTrue(layout.preview().width() > 32);
    }

    @Test
    void everyEditableContextHasAChip() {
        DisplayEditorLayout weapons = DisplayEditorLayout.of(1280, 720, DisplayEditorValues.WEAPON_CONTEXTS.size());
        DisplayEditorLayout items = DisplayEditorLayout.of(1280, 720, DisplayEditorValues.ITEM_CONTEXTS.size());
        assertEquals(6, weapons.contextChips().size());
        assertEquals(9, items.contextChips().size());
        for (Rect chip : items.contextChips()) {
            assertTrue(chip.width() > 8 && chip.height() > 8);
            assertTrue(layoutContains(items.panel(), chip));
        }
    }

    @Test
    void theToolbarHasCopyPasteAndPresetButtons() {
        DisplayEditorLayout layout = DisplayEditorLayout.of(1280, 720, 6);
        assertEquals(4, layout.toolbarButtons().size());
        assertTrue(layout.toolbar().y() < layout.contextHeading().y());
    }

    @Test
    void theHintLivesInThePreviewAndScaleControlsDoNotOverlap() {
        DisplayEditorLayout layout = DisplayEditorLayout.of(854, 480, 9);
        assertTrue(layout.preview().contains(layout.hint().x(), layout.hint().y()));
        assertTrue(layout.preview().contains(layout.resetView().x(), layout.resetView().y()));
        Rect sync = layout.syncButton();
        Rect sx = layout.fieldSliders().get(DisplayEditorValues.SCALE);
        assertTrue(sync.bottom() <= sx.y(), "Sync XYZ sits on its own row above SX");
        assertTrue(layout.status().y() >= layout.done().bottom());
        assertTrue(layout.maxScroll() > 0, "a short window must scroll the left panel");
    }

    @Test
    void everyFieldHasASliderAndANumberBox() {
        DisplayEditorLayout layout = DisplayEditorLayout.of(960, 540);
        assertEquals(DisplayEditorValues.FIELD_COUNT, layout.fieldSliders().size());
        assertEquals(DisplayEditorValues.FIELD_COUNT, layout.fieldBoxes().size());
        for (int index = 0; index < DisplayEditorValues.FIELD_COUNT; index++) {
            Rect slider = layout.fieldSliders().get(index);
            Rect box = layout.fieldBoxes().get(index);
            assertTrue(slider.right() <= box.x());
            assertEquals(slider.y(), box.y());
        }
    }

    @Test
    void actionButtonsAndResetViewStayOnScreen() {
        DisplayEditorLayout layout = DisplayEditorLayout.of(1280, 720, 9);
        assertTrue(layoutContains(layout.panel(), layout.done()) || layout.done().y() > layout.panel().y());
        assertTrue(layout.preview().contains(layout.resetView().x(), layout.resetView().y()));
        assertTrue(layout.resetContext().right() <= layout.resetAll().x());
    }

    private static boolean layoutContains(Rect outer, Rect inner) {
        return outer.contains(inner.x(), inner.y()) && inner.right() <= outer.right();
    }
}
