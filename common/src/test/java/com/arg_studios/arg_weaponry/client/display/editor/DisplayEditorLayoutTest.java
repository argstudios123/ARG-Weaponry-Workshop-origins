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
        DisplayEditorLayout layout = DisplayEditorLayout.of(1280, 720);
        assertEquals(DisplayEditorValues.CONTEXTS.size(), layout.contextChips().size());
        for (Rect chip : layout.contextChips()) {
            assertTrue(chip.width() > 8 && chip.height() > 8);
            assertTrue(layout.panel().contains(chip.x(), chip.y()));
        }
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
        DisplayEditorLayout layout = DisplayEditorLayout.of(854, 480);
        assertTrue(layout.panel().contains(layout.done().x(), layout.done().y()));
        assertTrue(layout.preview().contains(layout.resetView().x(), layout.resetView().y()));
        assertTrue(layout.resetContext().right() <= layout.resetAll().x());
    }
}
