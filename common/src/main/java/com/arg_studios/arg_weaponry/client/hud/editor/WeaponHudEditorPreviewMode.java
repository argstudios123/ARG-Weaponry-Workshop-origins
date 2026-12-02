package com.arg_studios.arg_weaponry.client.hud.editor;

/**
 * How the editor preview renders while alpha-overlay editing is active.
 *
 * <p>Overlay editing dims everything except the overlay itself. That is a preview effect only: it must never reach the
 * document, so the scrim is a screen-local colour and the check is a pure function that can be asserted without a game.</p>
 */
final class WeaponHudEditorPreviewMode {

    /** The translucent wash drawn over the rest of the preview while the overlay is being edited. */
    static final int SCRIM = 0x9905030A;

    private WeaponHudEditorPreviewMode() {
    }

    /**
     * @param overlayEditing whether overlay editing is active
     * @param overlayPresent whether the document actually has an alpha overlay to show
     * @return the scrim colour, or {@code 0} when the preview must render normally
     */
    static int scrim(boolean overlayEditing, boolean overlayPresent) {
        return overlayEditing && overlayPresent ? SCRIM : 0;
    }
}
