package com.arg_studios.arg_weaponry.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.DebugScreenOverlay;

/**
 * The two overlay-level questions the weapon HUD asks before it draws anything.
 *
 * <p>They live in their own class because the mixin that calls them is a mixin: keeping the game lookups here means the
 * injection body stays three lines and nothing in it can throw a class-loading error on a client that never opened the
 * debug screen.</p>
 */
public final class WeaponHudDebug {

    private WeaponHudDebug() {
    }

    /**
     * @return whether the F3 debug screen is open, in which case the HUD stays out of the way
     */
    public static boolean hiddenByDebugScreen() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return false;
        }
        DebugScreenOverlay overlay = minecraft.getDebugOverlay();
        return overlay != null && overlay.showDebugScreen();
    }
}
