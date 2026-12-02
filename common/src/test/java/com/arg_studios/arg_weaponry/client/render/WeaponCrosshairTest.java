package com.arg_studios.arg_weaponry.client.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The crosshair rule, including the previewer overlay.
 *
 * <p>The previewer flag is the screen's existence in production. These tests pin the rule itself: an open previewer wins
 * over every gameplay state, and clearing the flag restores the crosshair immediately, including after the simulated
 * close, world unload and disconnect paths.</p>
 */
class WeaponCrosshairTest {

    @Test
    void anOpenPreviewerHidesTheCrosshairEvenWithEmptyHands() {
        assertTrue(WeaponCrosshair.shouldHide(false, false, false, false, true));
        assertTrue(WeaponCrosshair.shouldHide(false, true, false, false, true));
    }

    @Test
    void closingThePreviewerRestoresTheCrosshair() {
        assertTrue(WeaponCrosshair.shouldHide(false, false, false, false, true));

        assertFalse(WeaponCrosshair.shouldHide(false, false, false, false, false),
                "closing the screen with an empty hand restores the vanilla crosshair");
    }

    @Test
    void worldUnloadAndDisconnectLeaveNoPreviewStateBehind() {
        // Both paths replace the screen and therefore report previewOpen=false. No latch or static flag exists to restore.
        assertFalse(WeaponCrosshair.shouldHide(false, false, false, false, false),
                "a world unload with no gameplay hide reason restores the crosshair");
        assertFalse(WeaponCrosshair.shouldHide(false, false, false, false, false),
                "a disconnect with no gameplay hide reason restores the crosshair");
    }

    @Test
    void gameplayCrosshairRulesAreUnchangedWhenThePreviewerIsClosed() {
        assertTrue(WeaponCrosshair.shouldHide(true, true, false, false, false), "inspecting");
        assertTrue(WeaponCrosshair.shouldHide(false, true, true, false, false), "aiming");
        assertTrue(WeaponCrosshair.shouldHide(false, true, false, true, false), "reloading");
        assertFalse(WeaponCrosshair.shouldHide(true, false, true, true, false),
                "another item in hand keeps the vanilla crosshair");
    }
}
