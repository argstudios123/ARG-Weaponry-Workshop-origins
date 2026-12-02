package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudDebug;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the weapon HUD at the end of vanilla's HUD extraction.
 *
 * <p>{@code Hud#extractRenderState} is the one place vanilla submits the whole overlay - crosshair, hotbar, effects,
 * scoreboard, title - so appending here puts the weapon HUD over every one of them without touching any of the mixins that
 * already exist for the crosshair or the hand. It is a {@code TAIL} injection, so the HUD is drawn last and can never be
 * covered by an overlay drawn after it.</p>
 *
 * <p>The HUD hides with the rest of the overlay when the player presses F1 ({@code Hud#isHidden}) and is not drawn in the
 * debug screen, where it would only add noise to the F3 readouts. Both decisions are taken here and in the renderer; the
 * renderer itself never looks at a weapon animation, which is what keeps the HUD independent of that system.</p>
 */
@Mixin(Hud.class)
public abstract class HudWeaponHudMixin {

    /**
     * Extracts the weapon HUD after everything vanilla drew this frame.
     *
     * @param graphics the GUI extractor
     * @param delta    the frame delta
     * @param callback the injection callback
     */
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void argWeaponry$extractWeaponHud(GuiGraphicsExtractor graphics, DeltaTracker delta,
                                              CallbackInfo callback) {
        Hud hud = (Hud) (Object) this;
        if (hud.isHidden()) {
            return;
        }
        if (WeaponHudDebug.hiddenByDebugScreen()) {
            return;
        }
        WeaponHudRenderer.render(graphics, delta);
    }
}
