package com.arg_studios.arg_weaponry.attachment.client.gui.layout;

/**
 * Where the details box puts the preview square and the text block beside it.
 *
 * <p>Pure geometry, so the screen and the tests share one answer: the preview sits on the details box's inner
 * top-left padding, and the name's top sits on that same inner top. Vertically centering the square used to
 * drop it below the name, which is why the title appeared to float above the frame.</p>
 *
 * @param preview     the square that holds the framed slot icon
 * @param textX       the shared left edge of the name, tag, description and stats
 * @param textY       the top of the name, equal to the preview's inner top
 * @param textWidth   how wide the text column is
 * @param textBottom  the last y the text column may occupy: the details box's inner bottom, so the stat rows are not
 *                    limited by the square's height
 * @param iconPad     padding used to fit the slot icon inside the preview square
 * @param framePad    the inner padding the name shares with the preview frame
 */
public record AttachmentDetailsLayout(Rect preview, int textX, int textY, int textWidth, int textBottom, int iconPad,
                                      int framePad) {

    /**
     * @param details  the details box
     * @param inset    padding from the details box edge to the preview
     * @param extraGap extra space between the preview's right edge and the text column
     * @return the layout, with empty rectangles when the box cannot hold a preview
     */
    public static AttachmentDetailsLayout of(Rect details, int inset, int extraGap) {
        if (details == null || details.width() <= 0 || details.height() <= 0) {
            return new AttachmentDetailsLayout(new Rect(0, 0, 0, 0), 0, 0, 0, 0, 0, 0);
        }
        int pad = Math.max(0, inset);
        int height = Math.max(0, details.height() - 2 * pad);
        int edge = Math.max(0, Math.min(height, Math.max(24, Math.round(details.width() * 0.28F))));
        Rect preview = new Rect(details.x() + pad, details.y() + pad, edge, edge);
        int framePad = Math.max(2, Math.round(edge * 0.08F));
        int iconPad = Math.max(framePad + 2, Math.round(edge * 0.16F));
        int textX = preview.right() + pad + Math.max(0, extraGap);
        int textRight = details.right() - pad;
        int textWidth = Math.max(0, textRight - textX);
        int textY = preview.y() + framePad;
        // The text column and the preview share a top, not a bottom: the comments column holds the name, the description
        // and every stat row, and a preview square limited by the box's width would otherwise leave room for about one
        // stat row. The column therefore runs to the box's own inner bottom.
        int textBottom = details.bottom() - pad;
        return new AttachmentDetailsLayout(preview, textX, textY, textWidth, Math.max(textY, textBottom), iconPad,
                framePad);
    }
}
