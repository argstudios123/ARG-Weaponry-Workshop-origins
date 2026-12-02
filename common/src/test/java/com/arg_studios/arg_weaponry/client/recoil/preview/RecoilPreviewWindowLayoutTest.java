package com.arg_studios.arg_weaponry.client.recoil.preview;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Window dragging, resizing, boundary clamping and hit-testing. */
class RecoilPreviewWindowLayoutTest {

    @Test
    void defaultLayoutFitsInsideTheScreen() {
        RecoilPreviewWindowLayout.Bounds bounds = RecoilPreviewWindowLayout.defaultBounds(854, 480);

        assertTrue(bounds.width() >= RecoilPreviewWindowLayout.MIN_WIDTH);
        assertTrue(bounds.height() >= RecoilPreviewWindowLayout.MIN_HEIGHT);
        assertTrue(bounds.x() >= 0 && bounds.y() >= 0);
        assertTrue(bounds.right() <= 854 && bounds.bottom() <= 480);
    }

    @Test
    void anOffscreenRectangleIsPulledBackIntoView() {
        RecoilPreviewWindowLayout.Bounds clamped = RecoilPreviewWindowLayout.clamp(
                new RecoilPreviewWindowLayout.Bounds(-400, 900, 700, 500), 640, 360);

        assertEquals(0, clamped.x());
        assertEquals(360 - clamped.height(), clamped.y());
        assertTrue(clamped.right() <= 640);
        assertTrue(clamped.bottom() <= 360);
        assertTrue(clamped.width() >= RecoilPreviewWindowLayout.MIN_WIDTH);
        assertTrue(clamped.height() >= RecoilPreviewWindowLayout.MIN_HEIGHT);
    }

    @Test
    void aScreenSmallerThanTheMinimumStillProducesAUsableWindow() {
        RecoilPreviewWindowLayout.Bounds clamped = RecoilPreviewWindowLayout.clamp(
                new RecoilPreviewWindowLayout.Bounds(100, 100, 440, 360), 200, 180);

        assertEquals(0, clamped.x());
        assertEquals(0, clamped.y());
        assertTrue(clamped.width() <= 200);
        assertTrue(clamped.height() <= 180);
    }

    @Test
    void draggingStopsAtEveryScreenEdge() {
        RecoilPreviewWindowLayout.Bounds start = new RecoilPreviewWindowLayout.Bounds(100, 100, 400, 360);

        RecoilPreviewWindowLayout.Bounds left = RecoilPreviewWindowLayout.move(start, -1000, 0, 854, 480);
        RecoilPreviewWindowLayout.Bounds right = RecoilPreviewWindowLayout.move(start, 1000, 0, 854, 480);
        RecoilPreviewWindowLayout.Bounds top = RecoilPreviewWindowLayout.move(start, 0, -1000, 854, 480);
        RecoilPreviewWindowLayout.Bounds bottom = RecoilPreviewWindowLayout.move(start, 0, 1000, 854, 480);

        assertEquals(0, left.x());
        assertEquals(854 - start.width(), right.x());
        assertEquals(0, top.y());
        assertEquals(480 - start.height(), bottom.y());
    }

    @Test
    void resizingHonoursMinimumAndMaximumDimensions() {
        RecoilPreviewWindowLayout.Bounds start = new RecoilPreviewWindowLayout.Bounds(20, 20, 400, 300);

        RecoilPreviewWindowLayout.Bounds tooSmall = RecoilPreviewWindowLayout.resize(start, -1000, -1000, 854, 480);
        RecoilPreviewWindowLayout.Bounds tooLarge = RecoilPreviewWindowLayout.resize(start, 1000, 1000, 854, 480);

        assertEquals(RecoilPreviewWindowLayout.MIN_WIDTH, tooSmall.width());
        assertEquals(RecoilPreviewWindowLayout.MIN_HEIGHT, tooSmall.height());
        assertEquals(854 - start.x(), tooLarge.width());
        assertEquals(480 - start.y(), tooLarge.height());
    }

    @Test
    void theWholeEmptyTitleBarIsADragSurface() {
        RecoilPreviewWindowLayout.Bounds bounds = new RecoilPreviewWindowLayout.Bounds(10, 20, 400, 300);

        assertTrue(RecoilPreviewWindowLayout.isInTitleBar(bounds, 11, 21), "the top-left corner of the bar");
        assertTrue(RecoilPreviewWindowLayout.isInTitleBar(bounds, 200, 30), "the title text area");
        assertTrue(RecoilPreviewWindowLayout.isInTitleBar(bounds, 409, 44), "the far end of the bar");
        assertFalse(RecoilPreviewWindowLayout.isInTitleBar(bounds, 10, 46), "the content below the bar is not a drag surface");
    }

    @Test
    void everyEdgeResizeKeepsItsOppositeEdgeFixed() {
        RecoilPreviewWindowLayout.Bounds start = new RecoilPreviewWindowLayout.Bounds(100, 100, 400, 300);

        RecoilPreviewWindowLayout.Bounds left = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.LEFT, -50, 0, 854, 480);
        RecoilPreviewWindowLayout.Bounds right = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.RIGHT, 50, 0, 854, 480);
        RecoilPreviewWindowLayout.Bounds top = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.TOP, 0, -50, 854, 480);
        RecoilPreviewWindowLayout.Bounds bottom = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.BOTTOM, 0, 50, 854, 480);

        assertEquals(start.right(), left.right(), "the left edge grows away from the fixed right edge");
        assertEquals(450, left.width());
        assertEquals(50, left.x());

        assertEquals(start.x(), right.x(), "the right edge grows away from the fixed left edge");
        assertEquals(450, right.width());

        assertEquals(start.bottom(), top.bottom(), "the top edge grows away from the fixed bottom edge");
        assertEquals(350, top.height());
        assertEquals(50, top.y());

        assertEquals(start.y(), bottom.y(), "the bottom edge grows away from the fixed top edge");
        assertEquals(350, bottom.height());
    }

    @Test
    void everyCornerResizesBothDimensionsAroundTheOppositeCorner() {
        RecoilPreviewWindowLayout.Bounds start = new RecoilPreviewWindowLayout.Bounds(100, 100, 400, 300);

        RecoilPreviewWindowLayout.Bounds topLeft = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.TOP_LEFT, -30, -40, 854, 480);
        RecoilPreviewWindowLayout.Bounds topRight = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.TOP_RIGHT, 30, -40, 854, 480);
        RecoilPreviewWindowLayout.Bounds bottomLeft = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.BOTTOM_LEFT, -30, 40, 854, 480);
        RecoilPreviewWindowLayout.Bounds bottomRight = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.BOTTOM_RIGHT, 30, 40, 854, 480);

        assertEquals(new RecoilPreviewWindowLayout.Bounds(70, 60, 430, 340), topLeft);
        assertEquals(new RecoilPreviewWindowLayout.Bounds(100, 60, 430, 340), topRight);
        assertEquals(new RecoilPreviewWindowLayout.Bounds(70, 100, 430, 340), bottomLeft);
        assertEquals(new RecoilPreviewWindowLayout.Bounds(100, 100, 430, 340), bottomRight);
    }

    @Test
    void edgeResizingStillHonoursTheMinimumAndTheScreen() {
        RecoilPreviewWindowLayout.Bounds start = new RecoilPreviewWindowLayout.Bounds(100, 100, 400, 300);

        RecoilPreviewWindowLayout.Bounds leftTooFar = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.LEFT, 1000, 0, 854, 480);
        RecoilPreviewWindowLayout.Bounds topTooFar = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.TOP, 0, 1000, 854, 480);
        RecoilPreviewWindowLayout.Bounds rightTooFar = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.RIGHT, 1000, 0, 854, 480);
        RecoilPreviewWindowLayout.Bounds bottomTooFar = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.BOTTOM, 0, 1000, 854, 480);

        assertEquals(RecoilPreviewWindowLayout.MIN_WIDTH, leftTooFar.width());
        assertEquals(start.right(), leftTooFar.right());
        assertEquals(RecoilPreviewWindowLayout.MIN_HEIGHT, topTooFar.height());
        assertEquals(start.bottom(), topTooFar.bottom());
        assertEquals(854 - start.x(), rightTooFar.width());
        assertEquals(480 - start.y(), bottomTooFar.height());
    }

    @Test
    void draggingPastTheLeftOrTopScreenEdgeIsClampedWithoutMovingTheAnchor() {
        RecoilPreviewWindowLayout.Bounds start = new RecoilPreviewWindowLayout.Bounds(20, 30, 400, 300);

        RecoilPreviewWindowLayout.Bounds left = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.LEFT, -1000, 0, 854, 480);
        RecoilPreviewWindowLayout.Bounds top = RecoilPreviewWindowLayout.resize(
                start, RecoilPreviewWindowLayout.ResizeEdge.TOP, 0, -1000, 854, 480);

        assertEquals(0, left.x());
        assertEquals(start.right(), left.right());
        assertEquals(0, top.y());
        assertEquals(start.bottom(), top.bottom());
    }

    @Test
    void resizeHitTestingCoversEveryEdgeAndCorner() {
        RecoilPreviewWindowLayout.Bounds bounds = new RecoilPreviewWindowLayout.Bounds(10, 20, 400, 300);

        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.LEFT,
                RecoilPreviewWindowLayout.resizeEdgeAt(bounds, 11, 150));
        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.RIGHT,
                RecoilPreviewWindowLayout.resizeEdgeAt(bounds, 408, 150));
        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.TOP,
                RecoilPreviewWindowLayout.resizeEdgeAt(bounds, 200, 21));
        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.BOTTOM,
                RecoilPreviewWindowLayout.resizeEdgeAt(bounds, 200, 318));
        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.TOP_LEFT,
                RecoilPreviewWindowLayout.resizeEdgeAt(bounds, 11, 21));
        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.TOP_RIGHT,
                RecoilPreviewWindowLayout.resizeEdgeAt(bounds, 408, 21));
        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.BOTTOM_LEFT,
                RecoilPreviewWindowLayout.resizeEdgeAt(bounds, 11, 318));
        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.BOTTOM_RIGHT,
                RecoilPreviewWindowLayout.resizeEdgeAt(bounds, 408, 318));
        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.NONE,
                RecoilPreviewWindowLayout.resizeEdgeAt(bounds, 200, 150));
        assertEquals(RecoilPreviewWindowLayout.ResizeEdge.NONE,
                RecoilPreviewWindowLayout.resizeEdgeAt(bounds, 5, 150), "outside the window is not a resize zone");
    }

    @Test
    void titleBarAndResizeHandleAreNotConfusedWithContent() {
        RecoilPreviewWindowLayout.Bounds bounds = new RecoilPreviewWindowLayout.Bounds(10, 20, 400, 300);

        assertTrue(RecoilPreviewWindowLayout.isInTitleBar(bounds, 20, 30));
        assertFalse(RecoilPreviewWindowLayout.isInTitleBar(bounds, 20, 100));
        assertTrue(RecoilPreviewWindowLayout.isInResizeHandle(bounds, 405, 315));
        assertFalse(RecoilPreviewWindowLayout.isInResizeHandle(bounds, 300, 200));
    }

    @Test
    void minimizedWindowIsOnlyTheTitleBarAndCannotBeResizedByTheGrip() {
        RecoilPreviewWindowLayout.Bounds bounds = new RecoilPreviewWindowLayout.Bounds(10, 20, 400, 300);
        RecoilPreviewWindowLayout.Bounds minimized = RecoilPreviewWindowLayout.minimized(bounds);

        assertEquals(RecoilPreviewWindowLayout.TITLE_HEIGHT, minimized.height());
        assertTrue(RecoilPreviewWindowLayout.isMinimized(minimized));
        assertFalse(RecoilPreviewWindowLayout.isInResizeHandle(minimized, 405, 43));
    }
}
