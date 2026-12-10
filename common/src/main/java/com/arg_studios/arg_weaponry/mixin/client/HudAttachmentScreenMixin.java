package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.attachment.client.AttachmentScreenGuard;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides the gameplay HUD while the attachment screen, the display editor or the recoil previewer is open.
 *
 * <p>{@code Hud#extractRenderState} is the single place vanilla submits the whole overlay, and the weapon HUD is appended at
 * its tail by {@code HudWeaponHudMixin}. Cancelling the call here therefore removes both the vanilla elements and this mod's
 * weapon HUD in one decision, with no render state changed and no option edited. The first-person weapon and the world are
 * untouched because they are drawn by the level and hand renderers, not by the HUD.</p>
 */
@Mixin(Hud.class)
public abstract class HudAttachmentScreenMixin {

    /**
     * @param graphics the GUI extractor
     * @param delta    the frame delta
     * @param callback the injection callback
     */
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void argWeaponry$hideHudForAttachmentScreen(GuiGraphicsExtractor graphics, DeltaTracker delta,
                                                         CallbackInfo callback) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean inWorld = minecraft != null && minecraft.level != null;
        if (AttachmentScreenGuard.hidesOverlay(minecraft)
                || com.arg_studios.arg_weaponry.client.display.editor.DisplayEditorHudRule.shouldHide(
                        com.arg_studios.arg_weaponry.client.display.editor.DisplayEditor.instance().isActive(),
                        inWorld)
                || com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreviewHudRule.shouldHide(
                        minecraft != null && minecraft.gui != null
                                && minecraft.gui.screen() instanceof com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreviewScreen,
                        inWorld)) {
            callback.cancel();
        }
    }
}
