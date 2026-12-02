package com.arg_studios.arg_weaponry.client.hud.editor;

/**
 * What a slider shows: the value its supplier reports, unless the creator is dragging it.
 *
 * <h2>Why this exists</h2>
 * <p>A slider's supplier may be a snapshot taken when the inspector rows were built - the screen's Inertia and Opacity
 * rows used to read a cached {@code WeaponHudConfig} - so every frame re-read the value from before the drag. The
 * handle, the fill and the label then all described the old value while the document already held the new one.</p>
 *
 * <p>This holder gives a drag precedence over the supplier: the value the drag computes is shown immediately, and the
 * supplier is adopted again once the drag ends (so a property that clamps or refuses a value still snaps the handle to
 * the value that was actually stored).</p>
 */
final class WeaponHudEditorSliderValue {

    private double value;
    private boolean dragging;

    /** @param supplied the value the row currently reports */
    void observe(double supplied) {
        if (!dragging && Double.isFinite(supplied)) {
            value = supplied;
        }
    }

    /**
     * Starts a drag at the value under the cursor.
     *
     * @param requested the value the press resolved to
     * @return the value to show, which is the requested one from now on
     */
    double beginDrag(double requested) {
        dragging = true;
        value = requested;
        return value;
    }

    /**
     * @param requested the value the drag resolved to
     * @return the value to show
     */
    double dragTo(double requested) {
        value = requested;
        return value;
    }

    /** Ends the drag; the next {@link #observe(double)} adopts the stored value again. */
    void endDrag() {
        dragging = false;
    }

    /** @return whether a drag is in progress */
    boolean dragging() {
        return dragging;
    }

    /** @return the value the control must draw */
    double value() {
        return value;
    }
}
