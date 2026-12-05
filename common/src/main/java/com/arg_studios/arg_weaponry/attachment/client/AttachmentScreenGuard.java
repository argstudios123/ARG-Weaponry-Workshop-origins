package com.arg_studios.arg_weaponry.attachment.client;

import com.arg_studios.arg_weaponry.attachment.client.gui.screen.AttachmentScreen;
import net.minecraft.client.Minecraft;

/**
 * The one question the HUD asks about the attachment screen: is it open right now?
 *
 * <p>Vanilla's overlay is submitted from {@code Hud#extractRenderState}, which is also where this mod appends its own weapon
 * HUD, so cancelling that single call hides both at once - the health, armour, hunger, experience, hotbar, crosshair and the
 * weapon readout. Nothing is reconfigured and no setting is touched: the moment the screen is gone, the next frame draws the
 * overlay exactly as before, which is why Escape, death, a disconnect, a world unload or another screen replacing this one all
 * restore it with no extra bookkeeping.</p>
 *
 * <p>The screen type is checked by class, not by a flag, so a screen that is closed but not yet collected cannot leave the HUD
 * hidden.</p>
 */
public final class AttachmentScreenGuard {

    private AttachmentScreenGuard() {
    }

    /**
     * @param minecraft the client, may be {@code null}
     * @return whether the attachment screen is the current screen
     */
    public static boolean isScreenOpen(Minecraft minecraft) {
        return minecraft != null && minecraft.gui != null && minecraft.gui.screen() instanceof AttachmentScreen;
    }

    /**
     * @param minecraft the client, may be {@code null}
     * @return whether the gameplay overlay must be suppressed this frame
     */
    public static boolean hidesOverlay(Minecraft minecraft) {
        return AttachmentHudRule.shouldHide(isScreenOpen(minecraft), minecraft != null && minecraft.level != null);
    }

    /**
     * The HUD decision, as a pure predicate so it can be asserted headlessly.
     *
     * @param attachmentScreenOpen whether the attachment screen is the current screen
     * @return whether the gameplay overlay must be suppressed this frame
     */
    public static boolean hidesHud(boolean attachmentScreenOpen) {
        return AttachmentHudRule.shouldHide(attachmentScreenOpen, true);
    }
}
