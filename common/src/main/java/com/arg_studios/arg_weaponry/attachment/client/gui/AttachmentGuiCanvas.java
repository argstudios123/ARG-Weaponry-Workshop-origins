package com.arg_studios.arg_weaponry.attachment.client.gui;

/**
 * The attachment interface's single virtual canvas and the one transform between it and the window.
 *
 * <h2>Why this exists</h2>
 * <p>The screen used to compute its layout from {@code window / scale}. That is not a zoom: the design was re-laid-out
 * for a different canvas every time the slider moved, so the absolute values inside the layout (margins, bar heights,
 * card heights, the minimum panel width) landed at different relative positions and the composition drifted. Changing
 * the scale also barely changed the size of the block, because the block was always a fixed share of the window.</p>
 *
 * <p>This class fixes the cause instead: the interface is laid out once, in <strong>design units</strong>, for a canvas
 * that does not depend on the scale at all. The canvas is {@value #DESIGN_HEIGHT} design units tall and follows the
 * window's aspect ratio in width (so the composition is responsive to the screen's shape, never to the zoom). One shared
 * factor then maps that canvas onto the window, and the same factor inverted maps the pointer back into design units. The
 * result is a true zoom: the same design, magnified or reduced, at every scale, with hit boxes that cannot drift.</p>
 *
 * @param designWidth  the canvas width, in design units
 * @param designHeight the canvas height, in design units
 */
public record AttachmentGuiCanvas(int designWidth, int designHeight) {

    /** The canvas height, in design units: the size the reference was drawn at. */
    public static final int DESIGN_HEIGHT = 540;

    /** The narrowest canvas a very tall window is allowed to produce, so the composition never becomes a column. */
    public static final int MIN_DESIGN_WIDTH = 640;

    /** The widest canvas an ultra-wide window is allowed to produce. */
    public static final int MAX_DESIGN_WIDTH = 1400;

    /** Below this the interface is unreadable, so a window that cannot hold even this simply shows it clipped-free and small. */
    public static final float MIN_RENDER_SCALE = 0.25F;

    /**
     * @param windowWidth  the window width, in GUI pixels
     * @param windowHeight the window height, in GUI pixels
     * @return the canvas for that window
     */
    public static AttachmentGuiCanvas of(int windowWidth, int windowHeight) {
        int height = Math.max(1, windowHeight);
        int width = Math.max(1, windowWidth);
        float aspect = width / (float) height;
        int designWidth = Math.round(DESIGN_HEIGHT * aspect);
        designWidth = Math.max(MIN_DESIGN_WIDTH, Math.min(MAX_DESIGN_WIDTH, designWidth));
        return new AttachmentGuiCanvas(designWidth, DESIGN_HEIGHT);
    }

    /**
     * The factor the composition is drawn with.
     *
     * @param windowWidth     the window width, in GUI pixels
     * @param windowHeight    the window height, in GUI pixels
     * @param requestedScale  the scale the player asked for
     * @return {@code requestedScale}, clamped so the canvas never leaves the window
     */
    public float renderScale(int windowWidth, int windowHeight, float requestedScale) {
        float fit = fit(windowWidth, windowHeight);
        if (!Float.isFinite(requestedScale) || requestedScale <= 0.0F) {
            return fit;
        }
        return Math.max(MIN_RENDER_SCALE, Math.min(requestedScale, fit));
    }

    /**
     * @param windowWidth  the window width, in GUI pixels
     * @param windowHeight the window height, in GUI pixels
     * @return the largest factor at which the whole canvas still fits the window
     */
    public float fit(int windowWidth, int windowHeight) {
        float horizontal = Math.max(1, windowWidth) / (float) designWidth;
        float vertical = Math.max(1, windowHeight) / (float) designHeight;
        return Math.max(MIN_RENDER_SCALE, Math.min(horizontal, vertical));
    }

    /**
     * Maps a window coordinate into the canvas.
     *
     * @param screenCoordinate the pointer coordinate, in GUI pixels
     * @param renderScale      the factor the composition is drawn with
     * @return the matching design-unit coordinate
     */
    public int toDesign(double screenCoordinate, float renderScale) {
        return (int) Math.round(screenCoordinate / Math.max(0.01F, renderScale));
    }
}
