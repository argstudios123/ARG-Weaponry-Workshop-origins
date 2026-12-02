package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig;

/**
 * The preview's edge handles: where each one sits, which property it edits and how a drag maps to it.
 *
 * <p>The mapping is the part of the reference layout that is easiest to get wrong, so it is asserted without a screen.</p>
 */
class WeaponHudEditorHandlesTest {

    private static final WeaponHudEditorLayout.Rect RECT = new WeaponHudEditorLayout.Rect(10, 20, 100, 50);

    @Test
    void theMainHudUsesTheFourDocumentedEdgesInOrder() {
        assertEquals(List.of(WeaponHudEditorHandles.Handle.HUD_HEIGHT, WeaponHudEditorHandles.Handle.HUD_WIDTH,
                        WeaponHudEditorHandles.Handle.PADDING_X, WeaponHudEditorHandles.Handle.PADDING_Y),
                WeaponHudEditorHandles.hudHandles());

        assertCentre(60, 20, WeaponHudEditorHandles.Handle.HUD_HEIGHT, "top-middle");
        assertCentre(10, 45, WeaponHudEditorHandles.Handle.HUD_WIDTH, "left-middle");
        assertCentre(110, 45, WeaponHudEditorHandles.Handle.PADDING_X, "right-middle");
        assertCentre(60, 70, WeaponHudEditorHandles.Handle.PADDING_Y, "bottom-middle");
    }

    @Test
    void theRightEdgeEditsPaddingXAndTheBottomEdgeEditsPaddingY() {
        assertEquals(WeaponHudEditorHandles.Side.RIGHT, WeaponHudEditorHandles.side(
                WeaponHudEditorHandles.Handle.PADDING_X), "the right-middle handle owns padding.X_axis");
        assertEquals(WeaponHudEditorHandles.Side.BELOW, WeaponHudEditorHandles.side(
                WeaponHudEditorHandles.Handle.PADDING_Y), "the bottom-middle handle owns padding.y_axis");
        assertTrue(WeaponHudEditorHandles.vertical(WeaponHudEditorHandles.Handle.PADDING_Y));
        assertFalse(WeaponHudEditorHandles.vertical(WeaponHudEditorHandles.Handle.PADDING_X));
    }

    @Test
    void theMainHudEdgesMapToTheirOwnPropertyAndAxis() {
        assertTrue(WeaponHudEditorHandles.vertical(WeaponHudEditorHandles.Handle.HUD_HEIGHT));
        assertTrue(WeaponHudEditorHandles.padding(WeaponHudEditorHandles.Handle.PADDING_Y));
        assertTrue(WeaponHudEditorHandles.vertical(WeaponHudEditorHandles.Handle.PADDING_Y));
        assertFalse(WeaponHudEditorHandles.vertical(WeaponHudEditorHandles.Handle.HUD_WIDTH));
        assertTrue(WeaponHudEditorHandles.padding(WeaponHudEditorHandles.Handle.PADDING_X));
        assertFalse(WeaponHudEditorHandles.overlay(WeaponHudEditorHandles.Handle.PADDING_X));
    }

    @Test
    void theOverlayOffersItsFourEdgesAndFourCornersWithoutPadding() {
        assertEquals(8, WeaponHudEditorHandles.overlayHandles().size());
        assertTrue(WeaponHudEditorHandles.overlayHandles().containsAll(List.of(
                WeaponHudEditorHandles.Handle.OVERLAY_LEFT, WeaponHudEditorHandles.Handle.OVERLAY_RIGHT,
                WeaponHudEditorHandles.Handle.OVERLAY_TOP, WeaponHudEditorHandles.Handle.OVERLAY_BOTTOM,
                WeaponHudEditorHandles.Handle.OVERLAY_TOP_LEFT, WeaponHudEditorHandles.Handle.OVERLAY_TOP_RIGHT,
                WeaponHudEditorHandles.Handle.OVERLAY_BOTTOM_LEFT,
                WeaponHudEditorHandles.Handle.OVERLAY_BOTTOM_RIGHT)));
        for (WeaponHudEditorHandles.Handle handle : WeaponHudEditorHandles.overlayHandles()) {
            assertFalse(WeaponHudEditorHandles.padding(handle), "the overlay has no padding handles");
            assertTrue(WeaponHudEditorHandles.overlay(handle));
        }
        assertCentre(60, 20, WeaponHudEditorHandles.Handle.OVERLAY_TOP, "overlay top-middle");
        assertCentre(10, 45, WeaponHudEditorHandles.Handle.OVERLAY_LEFT, "overlay left-middle");
        assertCentre(110, 45, WeaponHudEditorHandles.Handle.OVERLAY_RIGHT, "overlay right-middle");
        assertCentre(60, 70, WeaponHudEditorHandles.Handle.OVERLAY_BOTTOM, "overlay bottom-middle");
        assertCentre(10, 20, WeaponHudEditorHandles.Handle.OVERLAY_TOP_LEFT, "overlay top-left corner");
        assertCentre(110, 70, WeaponHudEditorHandles.Handle.OVERLAY_BOTTOM_RIGHT, "overlay bottom-right corner");
    }

    @Test
    void theLeftEdgeMovesWhileTheRightEdgeStaysFixed() {
        int[] geometry = WeaponHudEditorHandles.resizeOverlay(WeaponHudEditorHandles.Handle.OVERLAY_LEFT,
                20, 30, 100, 50, -15, 0);

        assertEquals(5, geometry[0], "the left edge follows the cursor");
        assertEquals(30, geometry[1]);
        assertEquals(115, geometry[2], "the width grows by the same amount");
        assertEquals(50, geometry[3]);
        assertEquals(120, geometry[0] + geometry[2], "the right edge never moves");
    }

    @Test
    void theRightEdgeMovesWhileTheLeftEdgeStaysFixed() {
        int[] geometry = WeaponHudEditorHandles.resizeOverlay(WeaponHudEditorHandles.Handle.OVERLAY_RIGHT,
                20, 30, 100, 50, -15, 0);

        assertEquals(20, geometry[0], "the left edge never moves");
        assertEquals(85, geometry[2]);
        assertEquals(105, geometry[0] + geometry[2], "the right edge follows the cursor");
    }

    @Test
    void theTopEdgeMovesWhileTheBottomEdgeStaysFixed() {
        int[] geometry = WeaponHudEditorHandles.resizeOverlay(WeaponHudEditorHandles.Handle.OVERLAY_TOP,
                20, 30, 100, 50, 0, -10);

        assertEquals(20, geometry[1], "the top edge follows the cursor");
        assertEquals(60, geometry[3]);
        assertEquals(80, geometry[1] + geometry[3], "the bottom edge never moves");
    }

    @Test
    void theBottomEdgeMovesWhileTheTopEdgeStaysFixed() {
        int[] geometry = WeaponHudEditorHandles.resizeOverlay(WeaponHudEditorHandles.Handle.OVERLAY_BOTTOM,
                20, 30, 100, 50, 0, 10);

        assertEquals(30, geometry[1], "the top edge never moves");
        assertEquals(60, geometry[3]);
        assertEquals(90, geometry[1] + geometry[3], "the bottom edge follows the cursor");
    }

    @Test
    void aCornerChangesBothEdgesAndKeepsTheOppositeCornerFixed() {
        int[] geometry = WeaponHudEditorHandles.resizeOverlay(WeaponHudEditorHandles.Handle.OVERLAY_TOP_LEFT,
                20, 30, 100, 50, -10, -5);

        assertEquals(10, geometry[0]);
        assertEquals(25, geometry[1]);
        assertEquals(110, geometry[2]);
        assertEquals(55, geometry[3]);
        assertEquals(120, geometry[0] + geometry[2], "the bottom-right corner never moves");
        assertEquals(80, geometry[1] + geometry[3]);
    }

    @Test
    void resizingCannotProduceAZeroOrNegativeDimension() {
        int[] left = WeaponHudEditorHandles.resizeOverlay(WeaponHudEditorHandles.Handle.OVERLAY_LEFT,
                20, 30, 10, 50, 500, 0);
        int[] top = WeaponHudEditorHandles.resizeOverlay(WeaponHudEditorHandles.Handle.OVERLAY_TOP,
                20, 30, 100, 10, 0, 500);

        assertTrue(left[2] >= WeaponHudConfig.MIN_DIMENSION);
        assertEquals(30, left[0] + left[2], "the right edge is still the anchor");
        assertTrue(top[3] >= WeaponHudConfig.MIN_DIMENSION);
        assertEquals(40, top[1] + top[3], "the bottom edge is still the anchor");
    }

    @Test
    void theTopEdgeGrowsTheHeightAwayFromTheAnchoredEdge() {
        // Bottom-anchored: the top edge moving up means taller.
        assertEquals(60.0, WeaponHudEditorHandles.valueAt(WeaponHudEditorHandles.Handle.HUD_HEIGHT, 50.0, -10.0, 1.0,
                false, false), 1.0E-9);
        // Top-anchored: the top edge moving down means taller.
        assertEquals(60.0, WeaponHudEditorHandles.valueAt(WeaponHudEditorHandles.Handle.HUD_HEIGHT, 50.0, 10.0, 1.0,
                false, true), 1.0E-9);
    }

    @Test
    void eachPaddingHandleChangesOnlyItsOwnAxis() {
        double paddingX = WeaponHudEditorHandles.valueAt(WeaponHudEditorHandles.Handle.PADDING_X, 4.0, 8.0, 1.0,
                true, false);
        double paddingY = WeaponHudEditorHandles.valueAt(WeaponHudEditorHandles.Handle.PADDING_Y, 4.0, 0.0, 1.0,
                true, false);

        assertEquals(12.0, paddingX, 1.0E-9, "the bottom handle writes padding X");
        assertEquals(4.0, paddingY, 1.0E-9, "a horizontal drag never reaches padding Y");
        assertEquals(12.0, WeaponHudEditorHandles.valueAt(WeaponHudEditorHandles.Handle.PADDING_Y, 4.0, 8.0, 1.0,
                false, true), 1.0E-9, "and the right handle writes padding Y from a vertical drag");
    }

    @Test
    void theOverlayResizeDragTracksTheCursorAtAnyZoom() {
        WeaponHudEditorHandles.OverlayResizeDrag drag = new WeaponHudEditorHandles.OverlayResizeDrag(
                WeaponHudEditorHandles.Handle.OVERLAY_LEFT, 50, 40, 100, 60, 200.0, 100.0);

        int[] atOne = drag.geometry(180.0, 100.0, 1.0);
        assertEquals(30, atOne[0], "20 screen pixels left is 20 document pixels at 1x");
        assertEquals(120, atOne[2]);
        assertEquals(150, atOne[0] + atOne[2], "the right edge is still fixed");

        int[] atTwo = drag.geometry(180.0, 100.0, 2.0);
        assertEquals(40, atTwo[0], "20 screen pixels left is 10 document pixels at 2x");
        assertEquals(110, atTwo[2]);
        assertEquals(150, atTwo[0] + atTwo[2]);

        drag.end();
        int[] ended = drag.geometry(0.0, 0.0, 1.0);
        assertEquals(50, ended[0], "releasing ends the resize");
        assertEquals(150, ended[0] + ended[2]);
    }

    @Test
    void aDragRecomputesFromItsStartAndEndsOnRelease() {
        WeaponHudEditorHandles.Drag drag = new WeaponHudEditorHandles.Drag(
                WeaponHudEditorHandles.Handle.HUD_HEIGHT, 50.0, 20.0);
        assertTrue(drag.active());
        assertEquals(WeaponHudEditorHandles.Handle.HUD_HEIGHT, drag.handle());

        assertEquals(60.0, drag.value(30.0, 1.0, false, true), 1.0E-9,
                "top-anchored: 10 screen pixels down is 10 document pixels taller");
        assertEquals(60.0, drag.value(30.0, 1.0, false, true), 1.0E-9, "the same cursor gives the same value");

        drag.end();
        assertFalse(drag.active());
        assertEquals(50.0, drag.value(0.0, 1.0, false, true), 1.0E-9,
                "movement after release no longer changes anything");
    }

    @Test
    void theDragConvertsScreenPixelsWithThePreviewScale() {
        WeaponHudEditorHandles.Drag drag = new WeaponHudEditorHandles.Drag(
                WeaponHudEditorHandles.Handle.HUD_WIDTH, 100.0, 0.0);

        assertEquals(90.0, drag.value(20.0, 2.0, false, false), 1.0E-9,
                "20 screen pixels at 2x zoom is 10 document pixels");
    }

    @Test
    void everyHandleSitsCompletelyOutsideTheRectangleWithAGap() {
        WeaponHudEditorLayout.Rect rect = new WeaponHudEditorLayout.Rect(40, 30, 120, 60);
        for (int size : new int[]{12, 24}) {
            int gap = size == 12 ? 4 : 8;
            for (WeaponHudEditorHandles.Handle handle : WeaponHudEditorHandles.hudHandles()) {
                WeaponHudEditorLayout.Rect bounds = WeaponHudEditorHandles.bounds(rect, handle, size, gap);
                assertOutside(rect, bounds, gap, handle + " at size " + size);
            }
            for (WeaponHudEditorHandles.Handle handle : WeaponHudEditorHandles.overlayHandles()) {
                WeaponHudEditorLayout.Rect bounds = WeaponHudEditorHandles.bounds(rect, handle, size, gap);
                assertOutside(rect, bounds, gap, handle + " at size " + size);
            }
        }
    }

    @Test
    void theBottomHandleNeverTouchesTheOutline() {
        WeaponHudEditorLayout.Rect rect = new WeaponHudEditorLayout.Rect(10, 20, 100, 50);

        WeaponHudEditorLayout.Rect below = WeaponHudEditorHandles.bounds(rect,
                WeaponHudEditorHandles.Handle.PADDING_Y, 12, 4);

        assertTrue(below.y() >= rect.bottom() + 2, "the bottom handle clears the rectangle and its one-pixel outline");
        assertTrue(below.y() > rect.bottom(), "the handle is entirely below the bounding box");
    }

    @Test
    void theHandleGeometryScalesWithThePreviewZoom() {
        WeaponHudEditorLayout.Rect rect = new WeaponHudEditorLayout.Rect(50, 40, 100, 60);

        WeaponHudEditorLayout.Rect near = WeaponHudEditorHandles.bounds(rect,
                WeaponHudEditorHandles.Handle.PADDING_X, 12, 4);
        WeaponHudEditorLayout.Rect far = WeaponHudEditorHandles.bounds(rect,
                WeaponHudEditorHandles.Handle.PADDING_X, 24, 8);

        assertEquals(rect.right() + 4, near.x());
        assertEquals(rect.right() + 8, far.x(), "the gap doubles with the zoom");
        assertEquals(24, far.width(), "the handle doubles with the zoom");
        assertEquals(WeaponHudEditorHandles.Side.RIGHT, WeaponHudEditorHandles.side(
                WeaponHudEditorHandles.Handle.PADDING_X), "the side never changes with the zoom");
        assertOutside(rect, far, 8, "zoomed-in handle");
    }

    @Test
    void theHeightHandleSitsAboveAndTheWidthHandleLeftOfTheBox() {
        WeaponHudEditorLayout.Rect rect = new WeaponHudEditorLayout.Rect(30, 30, 80, 40);

        WeaponHudEditorLayout.Rect height = WeaponHudEditorHandles.bounds(rect,
                WeaponHudEditorHandles.Handle.HUD_HEIGHT, 12, 4);
        WeaponHudEditorLayout.Rect width = WeaponHudEditorHandles.bounds(rect,
                WeaponHudEditorHandles.Handle.HUD_WIDTH, 12, 4);

        assertTrue(height.bottom() <= rect.y() - 4, "the height handle floats above the top edge");
        assertTrue(width.right() <= rect.x() - 4, "the width handle floats left of the left edge");
    }

    private static void assertOutside(WeaponHudEditorLayout.Rect rect, WeaponHudEditorLayout.Rect bounds, int gap,
                                      String label) {
        boolean above = bounds.bottom() <= rect.y() - gap;
        boolean below = bounds.y() >= rect.bottom() + gap;
        boolean left = bounds.right() <= rect.x() - gap;
        boolean right = bounds.x() >= rect.right() + gap;
        assertTrue(above || below || left || right, label + " must be wholly outside the box with at least "
                + gap + " px of gap, but was " + bounds);
    }

    private static void assertCentre(int x, int y, WeaponHudEditorHandles.Handle handle, String edge) {
        int[] centre = WeaponHudEditorHandles.centre(RECT, handle);
        assertEquals(x, centre[0], edge + " x");
        assertEquals(y, centre[1], edge + " y");
    }
}
