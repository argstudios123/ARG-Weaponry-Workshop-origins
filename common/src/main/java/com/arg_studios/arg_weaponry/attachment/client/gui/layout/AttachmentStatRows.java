package com.arg_studios.arg_weaponry.attachment.client.gui.layout;

/**
 * The layout plan of the details panel's stat rows: which rows are rendered, where the first one sits, and whether the
 * area has to scroll.
 *
 * <h2>Every row is reachable</h2>
 * <p>The plan has no row cap. The number of rows that exist is whatever the attachment's tooltip opted into; the number
 * that fits is the viewport height divided by the row pitch, and the rest is reached by scrolling. Rows are only ever
 * drawn whole, so the panel never clips one in half: a row is either inside the viewport or it is one wheel step away.</p>
 *
 * <p>Pure geometry, so the screen and the tests share one answer.</p>
 *
 * @param viewport    the area the rows may occupy, in GUI pixels
 * @param rowHeight   the pitch of one row, in GUI pixels
 * @param rowCount    how many rows the attachment declared
 * @param firstRow    the index of the topmost rendered row
 * @param visibleRows how many whole rows fit in the viewport
 */
public record AttachmentStatRows(Rect viewport, int rowHeight, int rowCount, int firstRow, int visibleRows) {

    public AttachmentStatRows {
        viewport = viewport == null ? new Rect(0, 0, 0, 0) : viewport;
        rowHeight = Math.max(1, rowHeight);
        rowCount = Math.max(0, rowCount);
        visibleRows = Math.max(0, Math.min(visibleRows, rowCount));
        firstRow = Math.max(0, Math.min(firstRow, Math.max(0, rowCount - visibleRows)));
    }

    /**
     * @param viewport the area the rows may occupy, may be {@code null}
     * @param rowHeight the pitch of one row, in GUI pixels
     * @param rowCount  how many rows the attachment declared
     * @param scroll    the requested scroll offset, in rows
     * @return the plan, with a scroll clamped so the last row can never be scrolled past
     */
    public static AttachmentStatRows of(Rect viewport, int rowHeight, int rowCount, int scroll) {
        int pitch = Math.max(1, rowHeight);
        int rows = Math.max(0, rowCount);
        int height = viewport == null ? 0 : viewport.height();
        int visible = Math.min(rows, height / pitch);
        int first = Math.max(0, Math.min(scroll, Math.max(0, rows - visible)));
        return new AttachmentStatRows(viewport, pitch, rows, first, visible);
    }

    /** @return the index just past the last rendered row. */
    public int lastRow() {
        return firstRow + visibleRows;
    }

    /** @return how many rows the panel renders, never more than the content. */
    public int renderedRows() {
        return visibleRows;
    }

    /** @return the height every row needs, which is what the viewport scrolls through. */
    public int contentHeight() {
        return rowCount * rowHeight;
    }

    /** @return the largest offset {@link #firstRow} may take. */
    public int maxScroll() {
        return Math.max(0, rowCount - visibleRows);
    }

    /** @return whether some rows are out of sight and the wheel can reach them. */
    public boolean scrollable() {
        return rowCount > visibleRows;
    }

    /** @return the part of the viewport that whole rows actually occupy. */
    public Rect rowArea() {
        return new Rect(viewport.x(), viewport.y(), viewport.width(), visibleRows * rowHeight);
    }

    /**
     * @param index a row index
     * @return its top edge, for a row that is currently rendered
     */
    public int yOf(int index) {
        return viewport.y() + (index - firstRow) * rowHeight;
    }
}
