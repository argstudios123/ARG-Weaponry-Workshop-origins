package com.arg_studios.arg_weaponry.attachment.client.gui;

/**
 * Turns a pointer position into a row index for one of the attachment screen's lists.
 *
 * <p>The screen draws its rows inside a sub-rectangle that starts below a small header, and it scrolls them, so the index a
 * click resolves to is {@code (y - rowsTop) / rowHeight + scroll}. Getting that arithmetic wrong - or testing the panel instead
 * of the row area - makes rows unclickable or selects the wrong one, which is exactly the kind of defect a screenshot cannot
 * distinguish from "the click was swallowed". It is therefore pure and asserted directly.</p>
 *
 * <p>Coordinates are GUI-scaled pixels, the same space {@code MouseButtonEvent#x()}/{@code y()} and the panel layout use, so no
 * scaling conversion happens here or anywhere else on the path.</p>
 */
public final class AttachmentRowHitTest {

    /** No row is under the pointer. */
    public static final int NONE = -1;

    private AttachmentRowHitTest() {
    }

    /**
     * @param rowsX     the row area's left edge
     * @param rowsY     the row area's top edge
     * @param rowsWidth the row area's width
     * @param rowsHeight the row area's height
     * @param rowHeight the height of one row
     * @param scroll    how many rows are scrolled out of view
     * @param mouseX    the pointer x, in GUI pixels
     * @param mouseY    the pointer y, in GUI pixels
     * @return the absolute row index, or {@link #NONE}
     */
    public static int indexAt(int rowsX, int rowsY, int rowsWidth, int rowsHeight, int rowHeight, int scroll,
                              double mouseX, double mouseY) {
        if (rowHeight <= 0 || rowsWidth <= 0 || rowsHeight <= 0) {
            return NONE;
        }
        if (mouseX < rowsX || mouseX >= rowsX + rowsWidth || mouseY < rowsY || mouseY >= rowsY + rowsHeight) {
            return NONE;
        }
        int row = (int) Math.floor((mouseY - rowsY) / rowHeight);
        return row < 0 ? NONE : row + Math.max(0, scroll);
    }

    /**
     * @param rowHeight the height of one row
     * @param rowsHeight the visible height of the row area
     * @return how many whole rows fit
     */
    public static int capacity(int rowHeight, int rowsHeight) {
        return rowHeight <= 0 || rowsHeight <= 0 ? 0 : rowsHeight / rowHeight;
    }
}
