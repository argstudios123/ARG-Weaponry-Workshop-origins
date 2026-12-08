package com.arg_studios.arg_weaponry.attachment.persistence;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Persistent and network codecs of {@link AttachmentItemStore}.
 *
 * <p>Each entry is a slot path plus a full {@link ItemStack}, so every data component the attachment item carried is
 * written with vanilla's own item codec and comes back unchanged.</p>
 */
public final class AttachmentItemStoreCodecs {

    private static final Codec<AttachmentItemStore.StoredItem> ENTRY_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.STRING.fieldOf("slot").forGetter(AttachmentItemStore.StoredItem::slot),
                    ItemStack.CODEC.fieldOf("item").forGetter(AttachmentItemStore.StoredItem::stack)
            ).apply(instance, AttachmentItemStore.StoredItem::new));

    /** The persistent codec used by the data component. */
    public static final Codec<AttachmentItemStore> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ENTRY_CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(AttachmentItemStore::items)
    ).apply(instance, AttachmentItemStore::new));

    /** The network codec used by the component's synchronization. */
    public static final StreamCodec<RegistryFriendlyByteBuf, AttachmentItemStore> STREAM_CODEC = StreamCodec.of(
            (buffer, store) -> {
                List<AttachmentItemStore.StoredItem> items = store.items();
                ByteBufCodecs.VAR_INT.encode(buffer, items.size());
                for (AttachmentItemStore.StoredItem item : items) {
                    buffer.writeUtf(item.slot(), AttachmentState.MAX_PATH_LENGTH);
                    ItemStack.STREAM_CODEC.encode(buffer, item.stack());
                }
            },
            buffer -> {
                int count = ByteBufCodecs.VAR_INT.decode(buffer);
                int limit = Math.max(0, Math.min(count, 1024));
                List<AttachmentItemStore.StoredItem> items = new ArrayList<>(limit);
                for (int index = 0; index < limit; index++) {
                    String slot = buffer.readUtf(AttachmentState.MAX_PATH_LENGTH);
                    ItemStack stack = ItemStack.STREAM_CODEC.decode(buffer);
                    items.add(new AttachmentItemStore.StoredItem(slot, stack));
                }
                return new AttachmentItemStore(items);
            });

    private AttachmentItemStoreCodecs() {
    }
}
