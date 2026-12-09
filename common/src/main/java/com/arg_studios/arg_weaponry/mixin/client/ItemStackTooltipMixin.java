package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.item.WeaponItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Removes the vanilla name line of a gun that draws its own tooltip panel, so the panel's header is the only title.
 *
 * <p>Only the hover tooltip is touched: the item's name is still the one every other UI reads.</p>
 */
@Mixin(ItemStack.class)
public class ItemStackTooltipMixin {

    /**
     * @param context the tooltip context
     * @param player  the player the tooltip is for
     * @param flag    the tooltip flags
     * @param result  the collected lines
     */
    @Inject(method = "getTooltipLines", at = @At("RETURN"), cancellable = true)
    private void argWeaponry$dropNameForGunPanel(TooltipContext context, Player player, TooltipFlag flag,
                                                 CallbackInfoReturnable<List<Component>> result) {
        ItemStack stack = (ItemStack) (Object) this;
        if (stack.getItem() instanceof WeaponItem weapon && weapon.getTooltipImage(stack).isPresent()) {
            List<Component> lines = result.getReturnValue();
            if (lines != null && !lines.isEmpty()) {
                result.setReturnValue(lines.subList(1, lines.size()));
            }
        }
    }
}
