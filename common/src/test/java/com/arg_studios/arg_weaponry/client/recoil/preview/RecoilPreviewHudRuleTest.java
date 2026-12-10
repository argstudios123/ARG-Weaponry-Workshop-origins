package com.arg_studios.arg_weaponry.client.recoil.preview;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The recoil previewer hides the gameplay overlay only while it is the current screen in a loaded world,
 * and never writes the player's F1 setting.
 */
class RecoilPreviewHudRuleTest {

    @Test
    void theOverlayHidesOnlyWhileThePreviewerIsOpenInAWorld() {
        assertTrue(RecoilPreviewHudRule.shouldHide(true, true));
        assertFalse(RecoilPreviewHudRule.shouldHide(false, true), "the overlay returns as soon as the screen is gone");
        assertFalse(RecoilPreviewHudRule.shouldHide(true, false), "nothing is hidden without a world");
        assertFalse(RecoilPreviewHudRule.shouldHide(false, false));
    }
}
