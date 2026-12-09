package com.arg_studios.arg_weaponry.client.recoil.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreviewSettingsPanel.Bounds;
import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreviewSettingsPanel.Layer;
import org.junit.jupiter.api.Test;

/**
 * The settings dropdown owns the mouse while it is open.
 *
 * <p>Minecraft is deliberately absent from the test classpath, so the screen's dispatch rule is kept in
 * {@link RecoilPreviewSettingsPanel}: the two assertions that matter are that a press inside the open panel is
 * consumed before {@code super.mouseClicked} can hand it to the weapon list, the toggles or a recoil slider, and that
 * a slider drag writes its value into the stored {@link RecoilPreviewSettings.Values} snapshot.</p>
 */
class RecoilPreviewSettingsPanelTest {

    /** A 640 x 360 GUI with the hamburger at the panel's inner right edge. */
    private static final Bounds PANEL = RecoilPreviewSettingsPanel.layout(600, 40, 24, 640, 360, false);

    @Test
    void theDropdownHangsBelowTheButtonRightAlignedAndStaysOnScreen() {
        assertEquals(600 - RecoilPreviewSettingsPanel.WIDTH, PANEL.x(), "the right edge matches the button");
        assertEquals(600, PANEL.right());
        assertEquals(42, PANEL.y(), "the panel starts just below the button");

        Bounds flushRight = RecoilPreviewSettingsPanel.layout(636, 40, 24, 640, 360, false);
        assertEquals(636, flushRight.right(), "a button on the screen edge keeps the dropdown inside it");
        assertTrue(flushRight.right() <= 640);

        Bounds narrowScreen = RecoilPreviewSettingsPanel.layout(40, 40, 24, 200, 360, false);
        assertEquals(0, narrowScreen.x(), "a dropdown wider than the screen is pinned to its left edge");
    }

    @Test
    void theDropdownFlipsAboveTheButtonWhenThereIsNoRoomBelow() {
        Bounds flipped = RecoilPreviewSettingsPanel.layout(600, 350, 334, 640, 360, true);

        assertTrue(flipped.y() < 334, "the panel is drawn above the button instead of off the bottom edge");
        assertTrue(flipped.bottom() <= 360);
    }

    @Test
    void aClickInsideTheOpenDropdownNeverReachesTheWidgetUnderneathIt() {
        Bounds rail = RecoilPreviewSettingsPanel.slider(Layer.ELEMENT.ordinal(), PANEL);
        double mouseX = rail.x() + 9;
        double mouseY = rail.y() + 8;
        // A weapon list / recoil slider row that also covers the point the press lands on.
        Bounds widgetUnderneath = new Bounds(330, 50, 260, 200);

        assertTrue(widgetUnderneath.contains(mouseX, mouseY), "the fixture press really is over the widget");
        assertTrue(PANEL.contains(mouseX, mouseY), "and over the open dropdown");
        assertTrue(RecoilPreviewSettingsPanel.ownsPress(PANEL, true, mouseX, mouseY),
                "the screen returns before super.mouseClicked, so the widget never receives the press");
        assertFalse(RecoilPreviewSettingsPanel.ownsPress(PANEL, false, mouseX, mouseY),
                "a closed dropdown claims nothing");
        assertFalse(RecoilPreviewSettingsPanel.closesOn(PANEL, true, mouseX, mouseY));
        assertEquals(Layer.ELEMENT, RecoilPreviewSettingsPanel.sliderAt(PANEL, mouseX, mouseY));
    }

    @Test
    void aClickOutsideTheOpenDropdownClosesIt() {
        assertTrue(RecoilPreviewSettingsPanel.closesOn(PANEL, true, 10, 10));
        assertTrue(RecoilPreviewSettingsPanel.closesOn(PANEL, true, PANEL.x() - 2, PANEL.y() - 2),
                "the settings button above the panel counts as outside, so it closes instead of reopening");
        assertFalse(RecoilPreviewSettingsPanel.closesOn(PANEL, false, 10, 10));
    }

    @Test
    void draggingTheSliderWritesTheValueIntoTheStoredSnapshot() {
        Bounds rail = RecoilPreviewSettingsPanel.slider(Layer.BACKGROUND.ordinal(), PANEL);
        RecoilPreviewSettings.Values start = RecoilPreviewSettings.Values.fallback();
        int middle = RecoilPreviewSettingsPanel.percentAt(PANEL, rail.x() + rail.width() / 2);

        RecoilPreviewSettings.Values dragged = Layer.BACKGROUND.withPercent(start, middle);

        assertNotEquals(start, dragged, "the drag has to change the stored value, not only the thumb");
        assertEquals(middle, dragged.backgroundOpacity());
        assertEquals(start.globalOpacity(), dragged.globalOpacity(), "only the dragged layer moves");
        assertEquals(start.elementOpacity(), dragged.elementOpacity());
        assertEquals(start.textOpacity(), dragged.textOpacity());
        assertEquals(middle, Layer.BACKGROUND.percent(dragged), "the number box reads the same snapshot");
    }

    @Test
    void everyDraggedValueIsClampedToOneHundred() {
        Bounds rail = RecoilPreviewSettingsPanel.slider(Layer.GLOBAL.ordinal(), PANEL);

        assertEquals(RecoilPreviewSettings.MAX_PERCENT,
                RecoilPreviewSettingsPanel.percentAt(PANEL, rail.right() + 200));
        assertEquals(RecoilPreviewSettings.MIN_PERCENT,
                RecoilPreviewSettingsPanel.percentAt(PANEL, rail.x() - 200));
        assertEquals(RecoilPreviewSettings.MAX_PERCENT,
                Layer.TEXT.withPercent(RecoilPreviewSettings.Values.fallback(), 9000).textOpacity());
        assertEquals(RecoilPreviewSettings.MIN_PERCENT,
                Layer.TEXT.withPercent(RecoilPreviewSettings.Values.fallback(), 0).textOpacity());
    }

    @Test
    void everyControlOfTheDropdownSitsInsideThePanel() {
        Bounds panel = RecoilPreviewSettingsPanel.layout(600, 40, 24, 640, 360, true);
        for (Layer layer : Layer.values()) {
            assertInside(panel, RecoilPreviewSettingsPanel.label(layer.ordinal(), panel));
            assertInside(panel, RecoilPreviewSettingsPanel.slider(layer.ordinal(), panel));
            assertInside(panel, RecoilPreviewSettingsPanel.box(layer.ordinal(), panel));
        }
        for (int slot = 0; slot <= 2; slot++) {
            assertInside(panel, RecoilPreviewSettingsPanel.action(slot, panel));
        }
        assertNull(RecoilPreviewSettingsPanel.sliderAt(panel, panel.x() + 2, panel.y() + 2),
                "the padding around the controls is not a slider");
    }

    private static void assertInside(Bounds panel, Bounds control) {
        assertTrue(control.x() >= panel.x() && control.right() <= panel.right(),
                "control " + control + " escapes the panel horizontally");
        assertTrue(control.y() >= panel.y() && control.bottom() <= panel.bottom(),
                "control " + control + " escapes the panel vertically");
    }
}
