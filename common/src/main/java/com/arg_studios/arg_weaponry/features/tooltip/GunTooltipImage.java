package com.arg_studios.arg_weaponry.features.tooltip;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

/**
 * The data half of the gun tooltip: the planned rows, handed to the client through {@code Item#getTooltipImage}.
 *
 * <p>Carrying a plan instead of drawn text is what lets the client align the columns, size the bars and draw the dividers
 * as one picture, while every value still comes from the content pack.</p>
 *
 * @param plan the planned tooltip, never {@code null}
 */
public record GunTooltipImage(GunTooltipBuilder.Plan plan) implements TooltipComponent {

    public GunTooltipImage {
        if (plan == null) {
            throw new IllegalArgumentException("A gun tooltip image needs a plan");
        }
    }
}
