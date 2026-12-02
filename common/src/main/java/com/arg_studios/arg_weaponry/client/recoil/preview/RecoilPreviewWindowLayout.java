package com.arg_studios.arg_weaponry.client.recoil.preview;

/**
 * Pure geometry for the draggable/resizable previewer window.
 *
 * <p>All values are Minecraft GUI-scaled screen coordinates, so the same layout works at every GUI scale and resolution.
 * The screen itself only applies these results; the clamping rules live here so they can be tested without a client.</p>
 */
public final class RecoilPreviewWindowLayout {

    /** Smallest window width that still fits the single-column layout. */
    public static final int MIN_WIDTH = 340;

    /** Smallest window height that still fits the six property rows and the footer. */
    public static final int MIN_HEIGHT = 240;

    /** Width a first-time window uses. */
    public static final int DEFAULT_WIDTH = 360;

    /** Height a first-time window uses. */
    public static final int DEFAULT_HEIGHT = 360;

    /** Gap kept between the window and a screen edge when a layout is created. */
    public static final int SCREEN_MARGIN = 8;

    /** Height of the title bar, including the one-pixel divider under it. */
    public static final int TITLE_HEIGHT = 26;

    /** Size of the bottom-right resize grip. */
    public static final int RESIZE_HANDLE = 11;

    /** Thickness of the inactive edge/corner resize border, in GUI-scaled pixels. */
    public static final int RESIZE_BORDER = 4;

    private RecoilPreviewWindowLayout() {
    }

    /**
     * The part of a window a resize gesture grabbed.
     *
     * <p>The four edges resize one dimension and the four corners resize both. The opposite edge or corner is always the
     * anchor, so a window grows away from the side the player grabbed instead of sliding around the screen.</p>
     */
    public enum ResizeEdge {
        NONE(false, false, false, false),
        LEFT(true, false, false, false),
        RIGHT(false, true, false, false),
        TOP(false, false, true, false),
        BOTTOM(false, false, false, true),
        TOP_LEFT(true, false, true, false),
        TOP_RIGHT(false, true, true, false),
        BOTTOM_LEFT(true, false, false, true),
        BOTTOM_RIGHT(false, true, false, true);

        private final boolean left;
        private final boolean right;
        private final boolean top;
        private final boolean bottom;

        ResizeEdge(boolean left, boolean right, boolean top, boolean bottom) {
            this.left = left;
            this.right = right;
            this.top = top;
            this.bottom = bottom;
        }

        /** @return whether this edge moves the left side. */
        public boolean left() {
            return left;
        }

        /** @return whether this edge moves the right side. */
        public boolean right() {
            return right;
        }

        /** @return whether this edge moves the top side. */
        public boolean top() {
            return top;
        }

        /** @return whether this edge moves the bottom side. */
        public boolean bottom() {
            return bottom;
        }

        /** @return whether a resize is being performed. */
        public boolean active() {
            return this != NONE;
        }
    }

    /**
     * A window rectangle in GUI-scaled coordinates.
     *
     * @param x      left edge
     * @param y      top edge
     * @param width  width
     * @param height height
     */
    public record Bounds(int x, int y, int width, int height) {

        public Bounds {
            width = Math.max(1, width);
            height = Math.max(1, height);
        }

        /** @return the right edge, exclusive. */
        public int right() {
            return x + width;
        }

        /** @return the bottom edge, exclusive. */
        public int bottom() {
            return y + height;
        }

        /** @param newX the new left edge @param newY the new top edge @return a copy at the new position */
        public Bounds withPosition(int newX, int newY) {
            return new Bounds(newX, newY, width, height);
        }

        /** @param newWidth the new width @param newHeight the new height @return a copy with the new size */
        public Bounds withSize(int newWidth, int newHeight) {
            return new Bounds(x, y, newWidth, newHeight);
        }
    }

    /** @return the first-time layout, fitted to the current screen and docked to the top-left with an edge margin. */
    public static Bounds defaultBounds(int screenWidth, int screenHeight) {
        int maxWidth = Math.max(1, screenWidth - 2 * SCREEN_MARGIN);
        int maxHeight = Math.max(1, screenHeight - 2 * SCREEN_MARGIN);
        int width = Math.min(DEFAULT_WIDTH, maxWidth);
        int height = Math.min(DEFAULT_HEIGHT, maxHeight);
        return clamp(new Bounds(SCREEN_MARGIN, SCREEN_MARGIN, width, height), screenWidth, screenHeight);
    }

    /**
     * Clamps a desired rectangle into the visible screen and to the configured minimum size.
     *
     * @param desired      the requested rectangle
     * @param screenWidth  current GUI width
     * @param screenHeight current GUI height
     * @return the usable rectangle, never larger than the screen
     */
    public static Bounds clamp(Bounds desired, int screenWidth, int screenHeight) {
        Bounds source = desired == null ? new Bounds(0, 0, DEFAULT_WIDTH, DEFAULT_HEIGHT) : desired;
        int safeWidth = Math.max(1, screenWidth);
        int safeHeight = Math.max(1, screenHeight);
        int maxWidth = Math.max(1, safeWidth);
        int maxHeight = Math.max(1, safeHeight);
        int minimumWidth = Math.min(MIN_WIDTH, maxWidth);
        int minimumHeight = Math.min(MIN_HEIGHT, maxHeight);
        int width = Math.max(minimumWidth, Math.min(maxWidth, source.width()));
        int height = Math.max(minimumHeight, Math.min(maxHeight, source.height()));
        int maxX = Math.max(0, safeWidth - width);
        int maxY = Math.max(0, safeHeight - height);
        int x = Math.max(0, Math.min(maxX, source.x()));
        int y = Math.max(0, Math.min(maxY, source.y()));
        return new Bounds(x, y, width, height);
    }

    /**
     * Applies a title-bar drag.
     *
     * @param start        the rectangle at the start of the gesture
     * @param deltaX       horizontal mouse movement
     * @param deltaY       vertical mouse movement
     * @param screenWidth  current GUI width
     * @param screenHeight current GUI height
     * @return the moved and clamped rectangle
     */
    public static Bounds move(Bounds start, int deltaX, int deltaY, int screenWidth, int screenHeight) {
        Bounds source = start == null ? defaultBounds(screenWidth, screenHeight) : start;
        return clamp(source.withPosition(source.x() + deltaX, source.y() + deltaY), screenWidth, screenHeight);
    }

    /**
     * Applies a bottom-right resize drag.
     *
     * <p>Kept as the compatible shorthand for the corner gesture. New callers pass the grabbed {@link ResizeEdge} so
     * every edge and corner keeps its opposite side anchored.</p>
     *
     * @param start        the rectangle at the start of the gesture
     * @param deltaWidth   horizontal mouse movement
     * @param deltaHeight  vertical mouse movement
     * @param screenWidth  current GUI width
     * @param screenHeight current GUI height
     * @return the resized and clamped rectangle
     */
    public static Bounds resize(Bounds start, int deltaWidth, int deltaHeight, int screenWidth, int screenHeight) {
        return resize(start, ResizeEdge.BOTTOM_RIGHT, deltaWidth, deltaHeight, screenWidth, screenHeight);
    }

    /**
     * Applies an edge or corner resize while keeping the opposite side fixed.
     *
     * <p>For example, dragging the left edge keeps {@code right()} exactly where it was and moves {@code x()} and the
     * width together. The result is then clamped to the screen and to the minimum size; if the screen is too small for
     * the minimum, the available screen dimension wins, exactly like {@link #clamp(Bounds, int, int)}.</p>
     *
     * @param start        the rectangle at the start of the gesture
     * @param edge         the edge/corner being dragged, never {@code null}
     * @param deltaX       horizontal mouse movement since the gesture started
     * @param deltaY       vertical mouse movement since the gesture started
     * @param screenWidth  current GUI width
     * @param screenHeight current GUI height
     * @return the resized and clamped rectangle
     */
    public static Bounds resize(Bounds start, ResizeEdge edge, int deltaX, int deltaY, int screenWidth,
                                int screenHeight) {
        Bounds source = start == null ? defaultBounds(screenWidth, screenHeight) : start;
        ResizeEdge grabbed = edge == null ? ResizeEdge.NONE : edge;
        if (!grabbed.active()) {
            return clamp(source, screenWidth, screenHeight);
        }

        int safeWidth = Math.max(1, screenWidth);
        int safeHeight = Math.max(1, screenHeight);
        int left = source.x();
        int top = source.y();
        int width = source.width();
        int height = source.height();

        if (grabbed.left()) {
            // The right edge is the anchor. The window may grow leftwards only to the screen's left edge.
            int anchorRight = Math.min(safeWidth, source.right());
            int minimum = Math.min(MIN_WIDTH, anchorRight);
            width = clampInt(width - deltaX, minimum, anchorRight);
            left = anchorRight - width;
        } else if (grabbed.right()) {
            // The left edge is the anchor, so the width can never leave the screen on the right.
            int maximum = Math.max(1, safeWidth - left);
            int minimum = Math.min(MIN_WIDTH, maximum);
            width = clampInt(width + deltaX, minimum, maximum);
        }

        if (grabbed.top()) {
            // The bottom edge is the anchor. The window may grow upwards only to the screen's top edge.
            int anchorBottom = Math.min(safeHeight, source.bottom());
            int minimum = Math.min(MIN_HEIGHT, anchorBottom);
            height = clampInt(height - deltaY, minimum, anchorBottom);
            top = anchorBottom - height;
        } else if (grabbed.bottom()) {
            // The top edge is the anchor, so the height can never leave the screen on the bottom.
            int maximum = Math.max(1, safeHeight - top);
            int minimum = Math.min(MIN_HEIGHT, maximum);
            height = clampInt(height + deltaY, minimum, maximum);
        }

        return clamp(new Bounds(left, top, width, height), screenWidth, screenHeight);
    }

    private static int clampInt(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    /** @return whether a point is inside the title bar. */
    public static boolean isInTitleBar(Bounds bounds, double mouseX, double mouseY) {
        return bounds != null && mouseX >= bounds.x() && mouseX < bounds.right()
                && mouseY >= bounds.y() && mouseY < bounds.y() + Math.min(TITLE_HEIGHT, bounds.height());
    }

    /**
     * Resolves the resize zone under the cursor.
     *
     * <p>The border is only active inside the window. The bottom-right grip is deliberately larger than the other
     * corners because it is the visible, discoverable handle. A minimized window exposes no resize zone at all.</p>
     *
     * @param bounds the window rectangle
     * @param mouseX the cursor x
     * @param mouseY the cursor y
     * @return the grabbed edge/corner, or {@link ResizeEdge#NONE}
     */
    public static ResizeEdge resizeEdgeAt(Bounds bounds, double mouseX, double mouseY) {
        if (bounds == null || bounds.height() <= TITLE_HEIGHT) {
            return ResizeEdge.NONE;
        }
        if (mouseX < bounds.x() || mouseX >= bounds.right() || mouseY < bounds.y() || mouseY >= bounds.bottom()) {
            return ResizeEdge.NONE;
        }

        int right = bounds.right();
        int bottom = bounds.bottom();
        if (mouseX >= right - RESIZE_HANDLE && mouseY >= bottom - RESIZE_HANDLE) {
            return ResizeEdge.BOTTOM_RIGHT;
        }

        boolean left = mouseX < bounds.x() + RESIZE_BORDER;
        boolean rightEdge = mouseX >= right - RESIZE_BORDER;
        boolean top = mouseY < bounds.y() + RESIZE_BORDER;
        boolean bottomEdge = mouseY >= bottom - RESIZE_BORDER;

        if (left && top) {
            return ResizeEdge.TOP_LEFT;
        }
        if (rightEdge && top) {
            return ResizeEdge.TOP_RIGHT;
        }
        if (left && bottomEdge) {
            return ResizeEdge.BOTTOM_LEFT;
        }
        if (rightEdge && bottomEdge) {
            return ResizeEdge.BOTTOM_RIGHT;
        }
        if (left) {
            return ResizeEdge.LEFT;
        }
        if (rightEdge) {
            return ResizeEdge.RIGHT;
        }
        if (top) {
            return ResizeEdge.TOP;
        }
        if (bottomEdge) {
            return ResizeEdge.BOTTOM;
        }
        return ResizeEdge.NONE;
    }

    /** @return whether a point is inside the bottom-right resize grip. */
    public static boolean isInResizeHandle(Bounds bounds, double mouseX, double mouseY) {
        return resizeEdgeAt(bounds, mouseX, mouseY) == ResizeEdge.BOTTOM_RIGHT;
    }

    /** @param bounds a normal rectangle @return the collapsed title-bar-only rectangle */
    public static Bounds minimized(Bounds bounds) {
        return bounds == null ? null : bounds.withSize(bounds.width(), TITLE_HEIGHT);
    }

    /** @param bounds a rectangle @return whether it is collapsed to a title bar */
    public static boolean isMinimized(Bounds bounds) {
        return bounds != null && bounds.height() <= TITLE_HEIGHT;
    }
}

