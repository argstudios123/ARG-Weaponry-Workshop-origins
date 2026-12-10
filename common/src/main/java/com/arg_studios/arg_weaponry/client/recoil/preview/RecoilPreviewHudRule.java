package com.arg_studios.arg_weaponry.client.recoil.preview;

/**
 * When the gameplay overlay must be suppressed for the sustained-recoil previewer.
 *
 * <p>Pure so it can be asserted headlessly. Nothing is written to the player's F1 / hide-gui option: the overlay is
 * skipped only while the previewer screen is current and a world is loaded, and the next frame after the screen is gone
 * draws it exactly as before. The first-person weapon is not part of this rule; it stays visible for the live recoil
 * preview.</p>
 */
public final class RecoilPreviewHudRule {

    private RecoilPreviewHudRule() {
    }

    /**
     * @param previewOpen whether the recoil previewer is the current screen
     * @param inWorld     whether a client world is loaded
     * @return whether the overlay must be skipped this frame
     */
    public static boolean shouldHide(boolean previewOpen, boolean inWorld) {
        return previewOpen && inWorld;
    }
}
