package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.tooltip.AttachmentTooltipClientComponent;
import com.arg_studios.arg_weaponry.client.tooltip.GunTooltipClientComponent;
import com.arg_studios.arg_weaponry.features.tooltip.AttachmentTooltipImage;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipImage;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Maps the gun tooltip's data component onto the client component that draws it.
 *
 * <p>26.3 maps {@link TooltipComponent} to {@link ClientTooltipComponent} in one static factory, so this is the single place a
 * custom tooltip body has to be registered - no second renderer, no per-item drawing hook.</p>
 */
@Mixin(ClientTooltipComponent.class)
public interface ClientTooltipComponentMixin {

    /**
     * @param component the tooltip component the item supplied
     * @param result    receives our client component for a gun tooltip
     */
    @Inject(method = "create(Lnet/minecraft/world/inventory/tooltip/TooltipComponent;)"
            + "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipComponent;",
            at = @At("HEAD"), cancellable = true)
    private static void argWeaponry$gunTooltip(TooltipComponent component,
                                               CallbackInfoReturnable<ClientTooltipComponent> result) {
        if (component instanceof GunTooltipImage image) {
            result.setReturnValue(new GunTooltipClientComponent(image.plan()));
        }
        if (component instanceof AttachmentTooltipImage image) {
            result.setReturnValue(new AttachmentTooltipClientComponent(image.plan()));
        }
    }
}
