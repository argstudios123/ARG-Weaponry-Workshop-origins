package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The editor's hitboxes: every visible tab is clickable because there is only one layout. */
class WeaponHudEditorLayoutTest {

    @Test
    void everyTabHasItsOwnClickableRectangleAtEverySupportedSize() {
        int[][] sizes = {{320, 240}, {427, 240}, {640, 360}, {854, 480}, {1920, 1080}};
        for (int[] size : sizes) {
            WeaponHudEditorLayout layout = new WeaponHudEditorLayout(size[0], size[1]);
            WeaponHudEditorLayout.Rect panel = layout.inspector();
            for (int index = 0; index < 2; index++) {
                WeaponHudEditorLayout.Rect tab = layout.tab(index);
                assertTrue(tab.width() > 0, "tab " + index + " has a width at " + size[0] + "x" + size[1]);
                assertTrue(tab.x() >= panel.x() && tab.right() <= panel.right(),
                        "tab " + index + " stays inside the inspector");
                assertEquals(index, layout.tabAt(tab.x() + tab.width() / 2.0, tab.y() + tab.height() / 2.0),
                        "the centre of tab " + index + " picks tab " + index);
                for (int other = index + 1; other < 2; other++) {
                    assertTrue(!tab.intersects(layout.tab(other)), "tabs never overlap");
                }
            }
        }
    }

    @Test
    void thePreviewTakesRoughlyTwoThirdsOfAWideWindow() {
        WeaponHudEditorLayout layout = new WeaponHudEditorLayout(854, 480);
        assertTrue(layout.previewPanel().width() >= layout.width() * 62 / 100,
                "the canvas remains the visually dominant column");
        assertTrue(layout.inspector().width() <= layout.width() * 38 / 100,
                "the properties column stays a narrow inspector");
    }

    @Test
    void theScrollingContentAndFixedFooterDoNotOverlap() {
        WeaponHudEditorLayout layout = new WeaponHudEditorLayout(427, 240);
        WeaponHudEditorLayout.Rect content = layout.content();
        WeaponHudEditorLayout.Rect footer = layout.footer();
        assertTrue(content.height() > 0);
        assertTrue(content.bottom() <= footer.y(), "the footer is fixed below the scrolling content");
        assertTrue(footer.bottom() <= layout.inspector().bottom());
        assertTrue(layout.previewViewport().width() > 0);
        assertTrue(layout.previewViewport().height() > 0);
    }

    @Test
    void thePreviewAndInspectorNeverOverlap() {
        for (int width = 320; width <= 1280; width += 160) {
            WeaponHudEditorLayout layout = new WeaponHudEditorLayout(width, 300);
            assertTrue(layout.previewPanel().right() <= layout.inspector().x(),
                    "panels do not overlap at width " + width);
            assertTrue(layout.inspector().width() >= 120);
        }
    }

    @Test
    void thePanelScaleWidensOnlyTheInspectorAndClampsItself() {
        WeaponHudEditorLayout plain = new WeaponHudEditorLayout(854, 480);
        WeaponHudEditorLayout scaled = new WeaponHudEditorLayout(854, 480, 1.25);
        assertTrue(scaled.inspector().width() > plain.inspector().width(),
                "a larger panel scale widens the inspector");
        assertEquals(plain.previewViewport().y(), scaled.previewViewport().y(),
                "the preview geometry is untouched by the panel scale");
        assertTrue(scaled.previewPanel().right() <= scaled.inspector().x(),
                "the widened inspector never overlaps the preview");
        assertTrue(scaled.content().height() < plain.content().height(),
                "the scaled panel's rows occupy proportionally more space");
        assertEquals(WeaponHudEditorLayout.MAX_PANEL_SCALE,
                new WeaponHudEditorLayout(854, 480, 99.0).panelScale(), 1.0E-9, "the scale is clamped");
        assertEquals(WeaponHudEditorLayout.MIN_PANEL_SCALE,
                new WeaponHudEditorLayout(854, 480, 0.01).panelScale(), 1.0E-9, "the scale is clamped");
        assertEquals(1.0, new WeaponHudEditorLayout(854, 480, Double.NaN).panelScale(), 1.0E-9,
                "a broken scale falls back to the default");
    }
}
