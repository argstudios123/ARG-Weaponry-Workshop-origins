package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.crosshair.DynamicCrosshairRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the held weapon's configured crosshair in place of the vanilla one.
 *
 * <p>{@code Hud#extractCrosshair} is the single place vanilla submits the crosshair sprite, so replacing it there touches
 * nothing else - the hotbar, the effects, the weapon HUD and every other overlay keep their behaviour. The decision belongs
 * to {@link DynamicCrosshairRenderer}: it draws only when an ARG weapon is held and its {@code dynamic_crosshair} entry is
 * enabled with a texture that exists, and it declines while the project's existing crosshair rule hides the crosshair.</p>
 *
 * <p>It coexists with {@code HudCrosshairMixin}, which cancels the same method while the weapon is being inspected or aimed:
 * that rule is consulted here as well, so both injections agree on when a crosshair is shown at all.</p>
 */
@Mixin(Hud.class)
public abstract class HudDynamicCrosshairMixin {

    /**
     * Draws the configured crosshair before vanilla would draw its own.
     *
     * @param graphics the GUI extractor
     * @param delta    the frame delta
     * @param callback the injection callback
     */
    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
    private void argWeaponry$extractDynamicCrosshair(GuiGraphicsExtractor graphics, DeltaTracker delta,
                                                     CallbackInfo callback) {
        if (DynamicCrosshairRenderer.render(graphics, delta)) {
            callback.cancel();
        }
    }
}
