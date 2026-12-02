package com.arg_studios.arg_weaponry.client.hud.editor;

import java.util.List;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig;

/**
 * The draggable handles the preview draws outside a rectangle's edges, and the property each one edits.
 *
 * <h2>Main HUD mode</h2>
 * <p>Four handles: top-middle changes the HUD height, left-middle the HUD width, right-middle {@code padding.X_axis} and
 * bottom-middle {@code padding.y_axis}.</p>
 *
 * <h2>Alpha overlay mode</h2>
 * <p>The overlay is resized by its edges and corners. Every handle keeps the opposite edge/corner fixed, so the edge under
 * the cursor is the edge that moves: left/right change the width from that side, top/bottom change the height from that
 * side, and a corner changes both while the diagonally opposite corner stays put. The overlay has no padding handles.</p>
 */
final class WeaponHudEditorHandles {

    /** One draggable handle. */
    enum Handle {
        HUD_HEIGHT,
        HUD_WIDTH,
        /** Main HUD, right-middle: {@code padding.X_axis}. */
        PADDING_X,
        /** Main HUD, bottom-middle: {@code padding.y_axis}. */
        PADDING_Y,
        OVERLAY_LEFT,
        OVERLAY_RIGHT,
        OVERLAY_TOP,
        OVERLAY_BOTTOM,
        OVERLAY_TOP_LEFT,
        OVERLAY_TOP_RIGHT,
        OVERLAY_BOTTOM_LEFT,
        OVERLAY_BOTTOM_RIGHT
    }

    /** Which side of the rectangle a handle sits outside of. */
    enum Side {
        ABOVE, LEFT, RIGHT, BELOW, CORNER
    }

    /** Which cursor coordinate drives a HUD handle. */
    enum Axis {
        VERTICAL, HORIZONTAL
    }

    private WeaponHudEditorHandles() {
    }

    /** @return the four main-HUD handles, in visual order: top, left, right, bottom */
    static List<Handle> hudHandles() {
        return List.of(Handle.HUD_HEIGHT, Handle.HUD_WIDTH, Handle.PADDING_X, Handle.PADDING_Y);
    }

    /** @return the eight overlay handles: four edges and four corners, no padding */
    static List<Handle> overlayHandles() {
        return List.of(Handle.OVERLAY_TOP, Handle.OVERLAY_LEFT, Handle.OVERLAY_RIGHT, Handle.OVERLAY_BOTTOM,
                Handle.OVERLAY_TOP_LEFT, Handle.OVERLAY_TOP_RIGHT, Handle.OVERLAY_BOTTOM_LEFT,
                Handle.OVERLAY_BOTTOM_RIGHT);
    }

    /** @return whether the handle is driven by the cursor's y */
    static boolean vertical(Handle handle) {
        return axis(handle) == Axis.VERTICAL;
    }

    /** @return the cursor axis that drives the handle; corners are reported as vertical */
    static Axis axis(Handle handle) {
        return switch (handle) {
            case HUD_HEIGHT, PADDING_Y, OVERLAY_TOP, OVERLAY_BOTTOM, OVERLAY_TOP_LEFT, OVERLAY_TOP_RIGHT,
                    OVERLAY_BOTTOM_LEFT, OVERLAY_BOTTOM_RIGHT -> Axis.VERTICAL;
            case HUD_WIDTH, PADDING_X, OVERLAY_LEFT, OVERLAY_RIGHT -> Axis.HORIZONTAL;
        };
    }

    /** @return whether the handle edits the overlay's geometry */
    static boolean overlay(Handle handle) {
        return handle != Handle.HUD_HEIGHT && handle != Handle.HUD_WIDTH
                && handle != Handle.PADDING_X && handle != Handle.PADDING_Y;
    }

    /** @return whether the handle edits a padding axis */
    static boolean padding(Handle handle) {
        return handle == Handle.PADDING_X || handle == Handle.PADDING_Y;
    }

    /** @return the side of the rectangle the handle sits outside of */
    static Side side(Handle handle) {
        return switch (handle) {
            case HUD_HEIGHT -> Side.ABOVE;
            case HUD_WIDTH -> Side.LEFT;
            case PADDING_X -> Side.RIGHT;
            case PADDING_Y -> Side.BELOW;
            case OVERLAY_TOP -> Side.ABOVE;
            case OVERLAY_LEFT -> Side.LEFT;
            case OVERLAY_RIGHT -> Side.RIGHT;
            case OVERLAY_BOTTOM -> Side.BELOW;
            case OVERLAY_TOP_LEFT, OVERLAY_TOP_RIGHT, OVERLAY_BOTTOM_LEFT, OVERLAY_BOTTOM_RIGHT -> Side.CORNER;
        };
    }

    /**
     * @param rect   the rectangle the handles sit on
     * @param handle the handle
     * @return the edge or corner point the handle is anchored to: {@code {x, y}}
     */
    static int[] centre(WeaponHudEditorLayout.Rect rect, Handle handle) {
        return switch (handle) {
            case HUD_HEIGHT -> new int[]{rect.x() + rect.width() / 2, rect.y()};
            case HUD_WIDTH -> new int[]{rect.x(), rect.y() + rect.height() / 2};
            case PADDING_X -> new int[]{rect.right(), rect.y() + rect.height() / 2};
            case PADDING_Y -> new int[]{rect.x() + rect.width() / 2, rect.bottom()};
            case OVERLAY_TOP -> new int[]{rect.x() + rect.width() / 2, rect.y()};
            case OVERLAY_LEFT -> new int[]{rect.x(), rect.y() + rect.height() / 2};
            case OVERLAY_RIGHT -> new int[]{rect.right(), rect.y() + rect.height() / 2};
            case OVERLAY_BOTTOM -> new int[]{rect.x() + rect.width() / 2, rect.bottom()};
            case OVERLAY_TOP_LEFT -> new int[]{rect.x(), rect.y()};
            case OVERLAY_TOP_RIGHT -> new int[]{rect.right(), rect.y()};
            case OVERLAY_BOTTOM_LEFT -> new int[]{rect.x(), rect.bottom()};
            case OVERLAY_BOTTOM_RIGHT -> new int[]{rect.right(), rect.bottom()};
        };
    }

    /**
     * Places a handle completely outside the rectangle, separated by a visible gap and sized in screen pixels.
     *
     * @param rect   the rectangle being edited
     * @param handle the handle
     * @param size   the handle's side length in screen pixels
     * @param gap    the empty distance between the rectangle's edge and the handle, in screen pixels
     * @return the handle's screen rectangle, wholly outside {@code rect}
     */
    static WeaponHudEditorLayout.Rect bounds(WeaponHudEditorLayout.Rect rect, Handle handle, int size, int gap) {
        int side = Math.max(1, size);
        int space = Math.max(2, gap);
        int centreX = rect.x() + rect.width() / 2 - side / 2;
        int centreY = rect.y() + rect.height() / 2 - side / 2;
        return switch (handle) {
            case HUD_HEIGHT -> new WeaponHudEditorLayout.Rect(centreX, rect.y() - space - side, side, side);
            case HUD_WIDTH -> new WeaponHudEditorLayout.Rect(rect.x() - space - side, centreY, side, side);
            case PADDING_X -> new WeaponHudEditorLayout.Rect(rect.right() + space, centreY, side, side);
            case PADDING_Y -> new WeaponHudEditorLayout.Rect(centreX, rect.bottom() + space, side, side);
            case OVERLAY_TOP -> new WeaponHudEditorLayout.Rect(centreX, rect.y() - space - side, side, side);
            case OVERLAY_LEFT -> new WeaponHudEditorLayout.Rect(rect.x() - space - side, centreY, side, side);
            case OVERLAY_RIGHT -> new WeaponHudEditorLayout.Rect(rect.right() + space, centreY, side, side);
            case OVERLAY_BOTTOM -> new WeaponHudEditorLayout.Rect(centreX, rect.bottom() + space, side, side);
            case OVERLAY_TOP_LEFT -> new WeaponHudEditorLayout.Rect(rect.x() - space - side,
                    rect.y() - space - side, side, side);
            case OVERLAY_TOP_RIGHT -> new WeaponHudEditorLayout.Rect(rect.right() + space,
                    rect.y() - space - side, side, side);
            case OVERLAY_BOTTOM_LEFT -> new WeaponHudEditorLayout.Rect(rect.x() - space - side,
                    rect.bottom() + space, side, side);
            case OVERLAY_BOTTOM_RIGHT -> new WeaponHudEditorLayout.Rect(rect.right() + space,
                    rect.bottom() + space, side, side);
        };
    }

    /**
     * Converts a HUD drag into the property value the handle edits. Overlay handles are resized through
     * {@link #resizeOverlay} instead.
     */
    static double valueAt(Handle handle, double startValue, double mouseDelta, double scale,
                          boolean leftAnchored, boolean topAnchored) {
        double delta = mouseDelta / Math.max(0.01, scale);
        return switch (handle) {
            case HUD_HEIGHT -> topAnchored ? startValue + delta : startValue - delta;
            case HUD_WIDTH -> leftAnchored ? startValue + delta : startValue - delta;
            case PADDING_Y -> topAnchored ? startValue + delta : startValue - delta;
            case PADDING_X -> leftAnchored ? startValue + delta : startValue - delta;
            default -> startValue;
        };
    }

    /**
     * Resizes the overlay from one edge or corner, keeping the opposite edge/corner fixed.
     *
     * @param handle the dragged handle
     * @param x      the overlay's x at the press
     * @param y      the overlay's y at the press
     * @param width  the overlay's width at the press
     * @param height the overlay's height at the press
     * @param dx     the horizontal cursor movement, in HUD pixels
     * @param dy     the vertical cursor movement, in HUD pixels
     * @return {@code {x, y, width, height}}; the opposite edge never moves and the size is at least one pixel
     */
    static int[] resizeOverlay(Handle handle, int x, int y, int width, int height, int dx, int dy) {
        int left = x;
        int top = y;
        int right = x + Math.max(WeaponHudConfig.MIN_DIMENSION, width);
        int bottom = y + Math.max(WeaponHudConfig.MIN_DIMENSION, height);
        boolean moveLeft = handle == Handle.OVERLAY_LEFT || handle == Handle.OVERLAY_TOP_LEFT
                || handle == Handle.OVERLAY_BOTTOM_LEFT;
        boolean moveRight = handle == Handle.OVERLAY_RIGHT || handle == Handle.OVERLAY_TOP_RIGHT
                || handle == Handle.OVERLAY_BOTTOM_RIGHT;
        boolean moveTop = handle == Handle.OVERLAY_TOP || handle == Handle.OVERLAY_TOP_LEFT
                || handle == Handle.OVERLAY_TOP_RIGHT;
        boolean moveBottom = handle == Handle.OVERLAY_BOTTOM || handle == Handle.OVERLAY_BOTTOM_LEFT
                || handle == Handle.OVERLAY_BOTTOM_RIGHT;
        if (moveLeft) {
            left += dx;
        }
        if (moveRight) {
            right += dx;
        }
        if (moveTop) {
            top += dy;
        }
        if (moveBottom) {
            bottom += dy;
        }
        if (right - left < WeaponHudConfig.MIN_DIMENSION) {
            if (moveLeft) {
                left = right - WeaponHudConfig.MIN_DIMENSION;
            } else if (moveRight) {
                right = left + WeaponHudConfig.MIN_DIMENSION;
            }
        }
        if (bottom - top < WeaponHudConfig.MIN_DIMENSION) {
            if (moveTop) {
                top = bottom - WeaponHudConfig.MIN_DIMENSION;
            } else if (moveBottom) {
                bottom = top + WeaponHudConfig.MIN_DIMENSION;
            }
        }
        int newWidth = Math.min(WeaponHudConfig.MAX_DIMENSION, right - left);
        int newHeight = Math.min(WeaponHudConfig.MAX_DIMENSION, bottom - top);
        return new int[]{left, top, newWidth, newHeight};
    }

    /** One click-and-hold drag of a HUD handle. */
    static final class Drag {

        private final Handle handle;
        private final double startValue;
        private final double startMouse;
        private boolean active = true;

        Drag(Handle handle, double startValue, double startMouse) {
            this.handle = handle;
            this.startValue = startValue;
            this.startMouse = startMouse;
        }

        Handle handle() {
            return handle;
        }

        boolean active() {
            return active;
        }

        double value(double mouse, double scale, boolean leftAnchored, boolean topAnchored) {
            return active ? valueAt(handle, startValue, mouse - startMouse, scale, leftAnchored, topAnchored)
                    : startValue;
        }

        void end() {
            active = false;
        }
    }

    /**
     * One click-and-hold resize of the overlay. It keeps the geometry and the cursor position from the press, so every
     * movement is absolute: the dragged edge follows the cursor exactly and no offset can accumulate.
     */
    static final class OverlayResizeDrag {

        private final Handle handle;
        private final int startX;
        private final int startY;
        private final int startWidth;
        private final int startHeight;
        private final double startMouseX;
        private final double startMouseY;
        private boolean active = true;

        OverlayResizeDrag(Handle handle, int startX, int startY, int startWidth, int startHeight,
                          double startMouseX, double startMouseY) {
            this.handle = handle;
            this.startX = startX;
            this.startY = startY;
            this.startWidth = startWidth;
            this.startHeight = startHeight;
            this.startMouseX = startMouseX;
            this.startMouseY = startMouseY;
        }

        Handle handle() {
            return handle;
        }

        boolean active() {
            return active;
        }

        /** @return {@code {x, y, width, height}} for the current cursor position */
        int[] geometry(double mouseX, double mouseY, double scale) {
            if (!active) {
                return new int[]{startX, startY, startWidth, startHeight};
            }
            double factor = Math.max(0.01, scale);
            int dx = (int) Math.round((mouseX - startMouseX) / factor);
            int dy = (int) Math.round((mouseY - startMouseY) / factor);
            return resizeOverlay(handle, startX, startY, startWidth, startHeight, dx, dy);
        }

        void end() {
            active = false;
        }
    }
}
