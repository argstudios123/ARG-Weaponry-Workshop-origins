package com.arg_studios.arg_weaponry.item;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The Minecraft item that represents one attachment definition.
 *
 * <p>Shaped like {@link AmmunitionItem}: the item carries no per-stack state, only the pack and definition that produced it,
 * so two stacks of {@code arg_pack:dmr_scope} are interchangeable and the item id resolves straight back to the definition.</p>
 *
 * <h2>Stack size</h2>
 * <p>{@link #DEFAULT_STACK_SIZE} is 1: every attachment is a unique piece of equipment. Packs cannot override this.</p>
 *
 * <h2>Name</h2>
 * <p>{@code item.<namespace>.<path>}, translated by the content pack when it provides a line, otherwise the declared
 * attachment name, humanised - never a raw key, and never a crash when the translation is missing.</p>
 *
 * <h2>Installing</h2>
 * <p>The item is a real registry entry. Installing happens through a server-authoritative slot-and-id request: the
 * server consumes exactly one of this item in survival and creative, stores that stack - components included - on
 * the weapon, and returns that same stack when the attachment is removed.</p>
 */
public class AttachmentItem extends Item {

    /** Stack size used by every attachment item: never stackable. */
    public static final int DEFAULT_STACK_SIZE = 1;

    private final ContentPack pack;
    private final AttachmentDefinition definition;

    public AttachmentItem(ContentPack pack, AttachmentDefinition definition, Item.Properties properties) {
        super(properties);
        this.pack = pack;
        this.definition = definition;
    }

    /** @return the content pack that supplied this attachment. */
    public ContentPack pack() {
        return pack;
    }

    /** @return the identity of the content pack that supplied this attachment. */
    public String packId() {
        return pack.id();
    }

    /** @return the parsed attachment definition behind this item. */
    public AttachmentDefinition definition() {
        return definition;
    }

    /** @return the logical attachment id this item represents. */
    public String attachmentId() {
        return definition.idString();
    }

    @Override
    public Component getName(ItemStack itemStack) {
        return ItemNames.of(getDescriptionId(), definition.name());
    }

    /**
     * Hands the client the planned attachment tooltip, which draws it exactly like a gun tooltip.
     *
     * <p>An attachment without a {@code tooltip} block returns nothing here, so its tooltip stays the vanilla one. The plan is
     * made per call because the Shift state is part of it; the client also re-reads Shift while drawing.</p>
     *
     * @param stack the stack being hovered
     * @return the tooltip image, or empty when the attachment declares no tooltip block
     */
    @Override
    public java.util.Optional<net.minecraft.world.inventory.tooltip.TooltipComponent> getTooltipImage(ItemStack stack) {
        if (definition == null) {
            return java.util.Optional.empty();
        }
        com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Plan plan =
                com.arg_studios.arg_weaponry.features.tooltip.AttachmentTooltipBuilder.plan(definition, shiftDown(),
                        net.minecraft.locale.Language.getInstance()::has,
                        (key, fallback) -> ItemNames.of(key, fallback).getString(), supportedWeapons());
        return plan == null ? java.util.Optional.empty()
                : java.util.Optional.of(
                        new com.arg_studios.arg_weaponry.features.tooltip.AttachmentTooltipImage(plan));
    }

    /**
     * @return every registered weapon, so the supported-weapons grid can name the ones this attachment fits
     */
    private static java.util.List<com.arg_studios.arg_weaponry.features.tooltip.AttachmentTooltipBuilder.SupportedWeapon>
    supportedWeapons() {
        java.util.List<com.arg_studios.arg_weaponry.features.tooltip.AttachmentTooltipBuilder.SupportedWeapon> weapons =
                new java.util.ArrayList<>();
        for (WeaponRegistration.RegisteredWeapon weapon : WeaponRegistration.registeredWeapons()) {
            if (weapon.plan() != null && weapon.plan().definition() != null) {
                weapons.add(com.arg_studios.arg_weaponry.features.tooltip.AttachmentTooltipBuilder.SupportedWeapon
                        .of(String.valueOf(weapon.itemId()), weapon.plan().definition()));
            }
        }
        return weapons;
    }

    /**
     * @return whether the player is holding either Shift key
     */
    private static boolean shiftDown() {
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(
                com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(
                        com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT);
    }
}
