package com.arg_studios.arg_weaponry.client.hud;

/**
 * The HUD's smoothed origin: the one piece of state the renderer keeps between frames.
 *
 * <h2>What it does</h2>
 * <p>{@code inertia} lets the HUD <em>settle</em> into a position instead of jumping to it. That is only ever wanted while the
 * HUD is moving for a reason the player can follow - a HUD swap, and later the editor dragging an element.</p>
 *
 * <p>{@code inertia} has a second, larger job: the camera-driven displacement of the whole HUD, which lives in
 * {@link WeaponHudInertia}. This class only handles the case where the <em>anchor itself</em> moves, which is rare (a HUD swap,
 * and later the editor dragging an element).</p>
 *
 * <p>A change of the GUI area is different: a new window size, another Minecraft GUI scale, or entering/leaving fullscreen all
 * change {@code guiWidth()}/{@code guiHeight()}, and the layout computed from them is the HUD's <em>new home</em>. Easing that
 * transition would slide the HUD across the screen - and at a high inertia it would lag a corner it should already be in. So a
 * change of the GUI area (or of the HUD document) snaps on the first frame of the new size, and only same-area movement is
 * smoothed.</p>
 *
 * <p>Pure and package-private: no Minecraft types, no clock. {@link WeaponHudRenderer} feeds it the frame delta and the layout
 * the current GUI area asks for.</p>
 */
final class WeaponHudOrigin {

    private double x = Double.NaN;
    private double y = Double.NaN;
    private int screenWidth = -1;
    private int screenHeight = -1;
    private WeaponHudConfig config;

    /**
     * @param config  the document being drawn
     * @param layout  the layout the current GUI area asks for
     * @param elapsed the frame time in seconds; ignored when the layout has to snap
     * @return the layout to draw, carrying the smoothed origin
     */
    WeaponHudLayout place(WeaponHudConfig config, WeaponHudLayout layout, double elapsed) {
        boolean newDocument = this.config != config;
        boolean newGuiArea = layout.screenWidth() != screenWidth || layout.screenHeight() != screenHeight;
        if (newDocument || newGuiArea || !Double.isFinite(x) || !Double.isFinite(y)) {
            this.config = config;
            this.screenWidth = layout.screenWidth();
            this.screenHeight = layout.screenHeight();
            this.x = layout.x();
            this.y = layout.y();
            return layout;
        }
        double inertia = config == null ? 0.0 : config.inertia();
        x = WeaponHudLayout.approach(x, layout.x(), inertia, elapsed);
        y = WeaponHudLayout.approach(y, layout.y(), inertia, elapsed);
        return new WeaponHudLayout(layout.screenWidth(), layout.screenHeight(), (int) Math.round(x),
                (int) Math.round(y), layout.width(), layout.height());
    }

    /** Forgets everything, so the next {@link #place} starts at the layout it is given. */
    void reset() {
        x = Double.NaN;
        y = Double.NaN;
        screenWidth = -1;
        screenHeight = -1;
        config = null;
    }

    /** @return the smoothed x, or {@code NaN} before the first placement; for diagnostics and tests. */
    double x() {
        return x;
    }

    /** @return the smoothed y, or {@code NaN} before the first placement; for diagnostics and tests. */
    double y() {
        return y;
    }
}
