package com.arg_studios.arg_weaponry.features.tooltip;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

/**
 * The data half of an attachment tooltip: the planned rows, handed to the client through {@code Item#getTooltipImage}.
 *
 * <p>Same contract as the gun tooltip's image, and deliberately a separate type: the two are drawn by different components and
 * the mapping between a tooltip component and its client renderer is one-to-one.</p>
 *
 * @param plan the planned tooltip, never {@code null}
 */
public record AttachmentTooltipImage(GunTooltipBuilder.Plan plan) implements TooltipComponent {

    public AttachmentTooltipImage {
        if (plan == null) {
            throw new IllegalArgumentException("An attachment tooltip image needs a plan");
        }
    }
}
