package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.attachment.client.input.ScopeScrollInput;
import com.arg_studios.arg_weaponry.weapon.equip.DrawHolsterInput;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * [DrawHolster hook] Intercepts the mouse wheel before vanilla applies the hotbar switch.
 *
 * <h2>Why this exact method</h2>
 * <p>In this Minecraft version {@code MouseHandler.onScroll(long, double, double)} performs the switch itself: it calls
 * {@code Inventory.setSelectedSlot(int)} inside its own body. Cancelling it at the head therefore prevents the slot change
 * completely - there is no second place the scroll is applied.</p>
 *
 * <p>The callback offers the wheel to the scope first and the draw/holster handler second. The short-circuit is
 * deliberate: while the player is aiming through a scroll-mode scope, the scope owns the wheel and the draw/holster
 * handler is not consulted. Outside that state the existing draw/holster rules run unchanged, and when neither
 * consumes the event vanilla still performs its ordinary hotbar switch.</p>
 */
@Mixin(MouseHandler.class)
public abstract class EquipScrollMixin {

    /**
     * @param window   the window handle, unused
     * @param xOffset  the horizontal scroll delta, unused
     * @param yOffset  the vertical scroll delta
     * @param callback the injection callback
     */
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void argWeaponry$interceptEquipScroll(long window, double xOffset, double yOffset, CallbackInfo callback) {
        if (ScopeScrollInput.onScroll(yOffset) || DrawHolsterInput.onScroll(yOffset)) {
            callback.cancel();
        }
    }
}
