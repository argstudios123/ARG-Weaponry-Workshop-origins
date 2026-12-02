package com.arg_studios.arg_weaponry.client.recoil.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Which press starts a drag, a resize or nothing. */
class RecoilPreviewWindowInteractionTest {

    private static final RecoilPreviewWindowLayout.Bounds WINDOW =
            new RecoilPreviewWindowLayout.Bounds(100, 50, 420, 320);

    @Test
    void everyEmptyPartOfTheTitleBarStartsADrag() {
        assertDrag(110, 60);
        assertDrag(300, 62);
        assertDrag(510, 74);
        assertDrag(300, 55);
    }

    @Test
    void clickingAnInteractiveControlNeverStartsADrag() {
        RecoilPreviewWindowInteraction.Start start = RecoilPreviewWindowInteraction.start(
                WINDOW, 300, 60, true, false, true);

        assertEquals(RecoilPreviewWindowInteraction.Gesture.NONE, start.gesture(),
                "the widget dispatch already handled DEF, minimize, sliders, fields and weapon rows");
        assertFalse(start.active());
    }

    @Test
    void everyEdgeAndCornerStartsAResize() {
        assertResize(101, 200, RecoilPreviewWindowLayout.ResizeEdge.LEFT);
        assertResize(519, 200, RecoilPreviewWindowLayout.ResizeEdge.RIGHT);
        assertResize(300, 51, RecoilPreviewWindowLayout.ResizeEdge.TOP);
        assertResize(300, 369, RecoilPreviewWindowLayout.ResizeEdge.BOTTOM);
        assertResize(101, 51, RecoilPreviewWindowLayout.ResizeEdge.TOP_LEFT);
        assertResize(519, 51, RecoilPreviewWindowLayout.ResizeEdge.TOP_RIGHT);
        assertResize(101, 369, RecoilPreviewWindowLayout.ResizeEdge.BOTTOM_LEFT);
        assertResize(519, 369, RecoilPreviewWindowLayout.ResizeEdge.BOTTOM_RIGHT);
    }

    @Test
    void aControlInsideAResizeBorderStillWins() {
        RecoilPreviewWindowInteraction.Start start = RecoilPreviewWindowInteraction.start(
                WINDOW, 101, 200, true, false, true);

        assertEquals(RecoilPreviewWindowInteraction.Gesture.NONE, start.gesture(),
                "a slider or button that touches the border must not be turned into a resize");
    }

    @Test
    void theContentAreaAndOutsideTheWindowStartNothing() {
        assertEquals(RecoilPreviewWindowInteraction.Gesture.NONE,
                RecoilPreviewWindowInteraction.start(WINDOW, 300, 200, false, false, true).gesture());
        assertEquals(RecoilPreviewWindowInteraction.Gesture.NONE,
                RecoilPreviewWindowInteraction.start(WINDOW, 90, 60, false, false, true).gesture());
    }

    @Test
    void aMinimizedWindowCanBeDraggedButNotResized() {
        RecoilPreviewWindowLayout.Bounds minimized = RecoilPreviewWindowLayout.minimized(WINDOW);

        assertEquals(RecoilPreviewWindowInteraction.Gesture.DRAG,
                RecoilPreviewWindowInteraction.start(minimized, 300, 60, false, true, true).gesture());
        assertEquals(RecoilPreviewWindowInteraction.Gesture.DRAG,
                RecoilPreviewWindowInteraction.start(minimized, 519, 74, false, true, true).gesture(),
                "a minimized window is all title bar, so its far corner is still a drag surface, never a resize");
        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.NONE,
                RecoilPreviewWindowInteraction.start(minimized, 519, 74, false, true, true).edge());
    }

    @Test
    void aHiddenPanelStartsNoGesture() {
        assertFalse(RecoilPreviewWindowInteraction.start(WINDOW, 300, 60, false, false, false).active());
    }

    private static void assertDrag(double x, double y) {
        RecoilPreviewWindowInteraction.Start start =
                RecoilPreviewWindowInteraction.start(WINDOW, x, y, false, false, true);
        assertEquals(RecoilPreviewWindowInteraction.Gesture.DRAG, start.gesture(),
                "title bar at " + x + "," + y + " must drag");
        assertTrue(start.edge() == RecoilPreviewWindowLayout.ResizeEdge.NONE);
    }

    private static void assertResize(double x, double y, RecoilPreviewWindowLayout.ResizeEdge expected) {
        RecoilPreviewWindowInteraction.Start start =
                RecoilPreviewWindowInteraction.start(WINDOW, x, y, false, false, true);
        assertEquals(RecoilPreviewWindowInteraction.Gesture.RESIZE, start.gesture(),
                "resize zone at " + x + "," + y);
        assertEquals(expected, start.edge());
    }
}
