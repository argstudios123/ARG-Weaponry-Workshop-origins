package com.arg_studios.arg_weaponry.attachment.client.gui.layout;

/**
 * One rectangle of the attachment screen, in GUI coordinates.
 *
 * <p>Pure geometry, so the layout can be asserted without a game. The screen only fills what this returns.</p>
 *
 * @param x      the left edge
 * @param y      the top edge
 * @param width  the width
 * @param height the height
 */
public record Rect(int x, int y, int width, int height) {

    public Rect {
        if (width < 0 || height < 0) {
            throw new IllegalArgumentException("A rectangle cannot have a negative size");
        }
    }

    /** @return the right edge, exclusive. */
    public int right() {
        return x + width;
    }

    /** @return the bottom edge, exclusive. */
    public int bottom() {
        return y + height;
    }

    /** @return the horizontal centre. */
    public int centreX() {
        return x + width / 2;
    }

    /**
     * @param pointX a GUI x
     * @param pointY a GUI y
     * @return whether the point is inside this rectangle
     */
    public boolean contains(double pointX, double pointY) {
        return pointX >= x && pointX < right() && pointY >= y && pointY < bottom();
    }

    /**
     * @param rowHeight the row height
     * @return how many whole rows fit inside this rectangle
     */
    public int rowCapacity(int rowHeight) {
        return rowHeight <= 0 ? 0 : Math.max(0, height / rowHeight);
    }

    /**
     * @param rowHeight the row height
     * @param offset    the scroll offset in rows
     * @return the rectangle of one row, clipped to this rectangle
     */
    public Rect row(int rowHeight, int offset) {
        int top = y + offset * rowHeight;
        int clippedHeight = Math.min(rowHeight, bottom() - top);
        return new Rect(x, top, width, Math.max(0, clippedHeight));
    }
}
