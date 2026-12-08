package com.arg_studios.arg_weaponry.client.display.editor;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The display editor hides the gameplay overlay only while it is the current screen in a loaded world,
 * and never writes the player's F1 setting.
 */
class DisplayEditorHudRuleTest {

    @Test
    void theOverlayHidesOnlyWhileTheEditorIsOpenInAWorld() {
        assertTrue(DisplayEditorHudRule.shouldHide(true, true));
        assertFalse(DisplayEditorHudRule.shouldHide(false, true), "the overlay returns as soon as the screen is gone");
        assertFalse(DisplayEditorHudRule.shouldHide(true, false), "nothing is hidden without a world");
        assertFalse(DisplayEditorHudRule.shouldHide(false, false));
    }
}
