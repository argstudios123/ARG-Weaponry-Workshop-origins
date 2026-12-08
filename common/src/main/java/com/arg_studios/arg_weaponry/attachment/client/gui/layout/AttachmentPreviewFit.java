package com.arg_studios.arg_weaponry.attachment.client.gui.layout;

/**
 * Fits a slot icon inside the details preview square without fractional upscaling.
 *
 * <p>An integer scale keeps the authored pixels on pixel centres, which is what stops a 64×64 slot texture
 * looking blurry when the preview is a little larger than the PNG. Downscaling to the inner square is still
 * allowed, because a texture bigger than the frame has to fit.</p>
 */
public final class AttachmentPreviewFit {

    private AttachmentPreviewFit() {
    }

    /**
     * @param frame        the preview square, including the frame artwork
     * @param pad          inner padding around the icon
     * @param sourceWidth  the PNG's width, or {@code 0} when unknown
     * @param sourceHeight the PNG's height, or {@code 0} when unknown
     * @return the rectangle the icon should be drawn in, centered in the frame
     */
    public static Rect iconInside(Rect frame, int pad, int sourceWidth, int sourceHeight) {
        if (frame == null || frame.width() <= 0 || frame.height() <= 0) {
            return new Rect(0, 0, 0, 0);
        }
        int inner = Math.max(1, Math.min(frame.width(), frame.height()) - 2 * Math.max(0, pad));
        int source = Math.max(sourceWidth, sourceHeight);
        int size;
        if (source <= 0) {
            size = inner;
        } else if (source <= inner) {
            int factor = Math.max(1, inner / source);
            size = source * factor;
            if (size > inner) {
                size = source;
            }
        } else {
            size = inner;
        }
        int x = frame.x() + (frame.width() - size) / 2;
        int y = frame.y() + (frame.height() - size) / 2;
        return new Rect(x, y, size, size);
    }
}
