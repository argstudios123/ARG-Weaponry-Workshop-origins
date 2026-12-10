package com.arg_studios.arg_weaponry.client.display.editor;

/**
 * When the gameplay overlay and first-person held item must be suppressed for the display editor.
 *
 * <p>Pure so it can be asserted headlessly. Nothing is written to the player's F1 / hide-gui option: the overlay is
 * skipped only while the editor screen is current and a world is loaded, and the next frame after the screen is gone
 * draws it exactly as before.</p>
 */
public final class DisplayEditorHudRule {

    private DisplayEditorHudRule() {
    }

    /**
     * @param editorOpen whether the display editor is the current screen
     * @param inWorld    whether a client world is loaded
     * @return whether the overlay and first-person held item must be skipped this frame
     */
    public static boolean shouldHide(boolean editorOpen, boolean inWorld) {
        return editorOpen && inWorld;
    }
}
