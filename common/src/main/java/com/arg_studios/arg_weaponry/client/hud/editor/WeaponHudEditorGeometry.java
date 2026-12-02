package com.arg_studios.arg_weaponry.client.hud.editor;

/**
 * The coordinate arithmetic the HUD editor needs, kept apart from the screen so it can be asserted without a game.
 *
 * <h2>Three spaces</h2>
 * <ul>
 *   <li><strong>HUD space</strong> - the document's own units: offsets inside the {@code hud_size} rectangle for elements, and
 *   offsets from the screen anchor for notifications. This is what gets saved.</li>
 *   <li><strong>Preview space</strong> - the editor's virtual screen ({@link #PREVIEW_WIDTH} x {@link #PREVIEW_HEIGHT} GUI
 *   pixels), where the HUD is laid out exactly as it would be in game.</li>
 *   <li><strong>Screen space</strong> - the pixels of the actual editor window.</li>
 * </ul>
 *
 * <p>The preview is drawn by scaling preview space into the viewport, so a mouse delta in screen pixels becomes a document
 * delta by dividing by the same scale and by the zoom. Zooming therefore never changes a saved coordinate: it only changes
 * how many screen pixels one HUD pixel is worth.</p>
 */
public final class WeaponHudEditorGeometry {

    /** The virtual screen width the preview lays the HUD out on, in GUI pixels. */
    public static final int PREVIEW_WIDTH = 640;

    /** The virtual screen height the preview lays the HUD out on, in GUI pixels. */
    public static final int PREVIEW_HEIGHT = 360;

    /** Smallest zoom the editor accepts. */
    public static final double MIN_ZOOM = 0.5;

    /** Largest zoom the editor accepts. */
    public static final double MAX_ZOOM = 4.0;

    /** Zoom a newly opened editor uses. */
    public static final double DEFAULT_ZOOM = 1.0;

    private WeaponHudEditorGeometry() {
    }

    /**
     * @param zoom      the requested zoom
     * @return the zoom, clamped to {@link #MIN_ZOOM}..{@link #MAX_ZOOM}; a non-finite value becomes the default
     */
    public static double clampZoom(double zoom) {
        if (!Double.isFinite(zoom)) {
            return DEFAULT_ZOOM;
        }
        return Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, zoom));
    }

    /**
     * @param deltaScreenPixels a mouse movement in screen pixels
     * @param zoom              the preview zoom
     * @return the same movement in document units
     */
    public static double toDocumentDelta(double deltaScreenPixels, double zoom) {
        double scale = clampZoom(zoom);
        return deltaScreenPixels / scale;
    }

    /**
     * The scale that fits the whole virtual screen into a viewport, before zoom.
     *
     * @param viewportWidth  the viewport width in screen pixels
     * @param viewportHeight the viewport height in screen pixels
     * @return the largest scale that keeps the whole preview visible, never zero
     */
    public static double fitScale(int viewportWidth, int viewportHeight) {
        return fitScale(viewportWidth, viewportHeight, PREVIEW_WIDTH, PREVIEW_HEIGHT);
    }

    /**
     * The scale that fits a whole virtual GUI screen into a viewport, before zoom.
     *
     * <p>The editor's preview uses the game's actual GUI-scaled dimensions as the virtual screen, so the HUD lands at exactly
     * the positions it occupies in play at every GUI scale. The older {@link #fitScale(int, int)} keeps the documented
     * 640x360 virtual screen for callers that only need the arithmetic.</p>
     *
     * @param viewportWidth  the viewport width in screen pixels
     * @param viewportHeight the viewport height in screen pixels
     * @param screenWidth    the virtual screen width, normally {@code guiWidth()}
     * @param screenHeight   the virtual screen height, normally {@code guiHeight()}
     * @return the largest scale that keeps the whole virtual screen visible, never zero
     */
    public static double fitScale(int viewportWidth, int viewportHeight, int screenWidth, int screenHeight) {
        double scaleX = Math.max(1, viewportWidth) / (double) Math.max(1, screenWidth);
        double scaleY = Math.max(1, viewportHeight) / (double) Math.max(1, screenHeight);
        return Math.max(0.01, Math.min(scaleX, scaleY));
    }

    /**
     * @param viewportWidth  the viewport width in screen pixels
     * @param viewportHeight the viewport height in screen pixels
     * @param zoom           the preview zoom
     * @return the scale that turns one preview pixel into screen pixels
     */
    public static double previewScale(int viewportWidth, int viewportHeight, double zoom) {
        return previewScale(viewportWidth, viewportHeight, PREVIEW_WIDTH, PREVIEW_HEIGHT, zoom);
    }

    /**
     * @param viewportWidth  the viewport width in screen pixels
     * @param viewportHeight the viewport height in screen pixels
     * @param screenWidth    the virtual screen width
     * @param screenHeight   the virtual screen height
     * @param zoom           the preview zoom
     * @return the scale that turns one virtual GUI pixel into screen pixels
     */
    public static double previewScale(int viewportWidth, int viewportHeight, int screenWidth, int screenHeight,
                                      double zoom) {
        return fitScale(viewportWidth, viewportHeight, screenWidth, screenHeight) * clampZoom(zoom);
    }

    /**
     * Rounds a document offset the way the renderer will draw it.
     *
     * @param value the offset in document units
     * @return the offset rounded to whole GUI pixels, so a drag cannot save a value the renderer would round away
     */
    public static double snap(double value) {
        return Double.isFinite(value) ? Math.round(value) : 0.0;
    }

    /**
     * @param left   one edge in document units
     * @param right  the other edge in document units
     * @param amount the amount to move both by
     * @return the two edges, moved and rounded, in the same order
     */
    public static double[] movePair(double left, double right, double amount) {
        return new double[]{snap(left + amount), snap(right + amount)};
    }
}
