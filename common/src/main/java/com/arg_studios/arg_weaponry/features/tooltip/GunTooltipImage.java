package com.arg_studios.arg_weaponry.features.tooltip;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

public record GunTooltipImage(GunTooltipBuilder.Plan plan) implements TooltipComponent {

    public GunTooltipImage {
        if (plan == null) {
            throw new IllegalArgumentException("A gun tooltip image needs a plan");
        }
    }
}
