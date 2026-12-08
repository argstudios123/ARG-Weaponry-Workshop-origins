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
 * <p>{@link #DEFAULT_STACK_SIZE} is 16 rather than ammunition's 64: an optic, a grip or a suppressor is a piece of equipment a
 * player carries a handful of, not a consumable counted by the hundred. The definition schema has no stack-size field, and
 * adding one for no demonstrated need would only let packs disagree.</p>
 *
 * <h2>Name</h2>
 * <p>{@code item.<namespace>.<path>}, translated by the content pack when it provides a line, otherwise the declared
 * attachment name, humanised - never a raw key, and never a crash when the translation is missing.</p>
 *
 * <h2>Installing</h2>
 * <p>The item is a real registry entry. Installing happens through a server-authoritative slot-and-id request: the
 * server consumes exactly one of this item (unless the player is in creative), stores that stack - components
 * included - on the weapon, and returns it when the attachment is removed.</p>
 */
public class AttachmentItem extends Item {

    /** Stack size used by every attachment item. */
    public static final int DEFAULT_STACK_SIZE = 16;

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
}
