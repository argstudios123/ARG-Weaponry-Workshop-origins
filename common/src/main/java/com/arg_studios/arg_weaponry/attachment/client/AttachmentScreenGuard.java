package com.arg_studios.arg_weaponry.attachment.client;

import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenVisuals;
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
     * Whether the attachment screen currently owns the held weapon's pose, so the support arm must not be attached to an
     * installed grip.
     *
     * <p>Two things make the screen own the pose: it <em>is</em> the current screen, and its own pose sequence is still
     * running after dismissal - the closing clip and the hand-off back to the gameplay pose. While either holds, the
     * first-person arm is drawn with its ordinary authored pose instead of the installed attachment's grip locator. Once
     * both are false the weapon's grip runtime blends the locator back in with its normal blend-in, exactly as when a
     * grip is installed.</p>
     *
     * <p>The answer is read from the live state on every call and never latched, so a screen that disappeared while the
     * player was in third person, switched items or disconnected cannot leave the arm stuck away from its grip: the next
     * frame that draws the hand simply reads the new state.</p>
     *
     * @param minecraft the client, may be {@code null}
     * @return whether the grip pose must not be applied to the held weapon this frame
     */
    public static boolean ownsHeldWeaponPose(Minecraft minecraft) {
        return ownsHeldWeaponPose(isScreenOpen(minecraft), AttachmentScreenVisuals.isActive());
    }

    /**
     * The pose-ownership decision, as a pure predicate so it can be asserted headlessly.
     *
     * @param screenOpen       whether the attachment screen is the current screen
     * @param screenPoseActive whether the screen's own pose sequence (opening, looping, slot, closing or hand-off) is
     *                         still driving the held weapon
     * @return whether the grip pose must not be applied to the held weapon this frame
     */
    public static boolean ownsHeldWeaponPose(boolean screenOpen, boolean screenPoseActive) {
        return screenOpen || screenPoseActive;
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
