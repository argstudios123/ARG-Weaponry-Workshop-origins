package com.arg_studios.arg_weaponry.attachment.inventory;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentItemStore;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.item.AttachmentItem;
import com.arg_studios.arg_weaponry.item.AttachmentItemRegistration;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Minecraft adapter for {@link AttachmentItemMath}: counting, taking and returning real attachment items.
 *
 * <p>It only ever looks at the player's main inventory and offhand - never armour, body or saddle - and it never
 * mutates the held weapon while searching. Taking uses {@link ItemStack#split(int)}, so every data component of the
 * consumed item is preserved on the copy that is stored on the weapon.</p>
 */
public final class AttachmentItemTransfer {

    private AttachmentItemTransfer() {
    }

    /**
     * @param player a player, may be {@code null}
     * @return whether installing must not consume an item
     */
    public static boolean isCreative(Player player) {
        return player != null && player.hasInfiniteMaterials();
    }

    /**
     * @param player a player, may be {@code null}
     * @return owned counts of every attachment item they are carrying
     */
    public static AttachmentInventoryCounts countsOf(Player player) {
        if (player == null) {
            return AttachmentInventoryCounts.EMPTY;
        }
        if (isCreative(player)) {
            return AttachmentInventoryCounts.UNRESTRICTED;
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (int slot : searchableSlots()) {
            add(counts, player.getInventory().getItem(slot));
        }
        if (player.containerMenu != null) {
            add(counts, player.containerMenu.getCarried());
        }
        return AttachmentInventoryCounts.of(counts);
    }

    /**
     * @param player       a player
     * @param attachmentId an attachment id
     * @return how many of that attachment they are carrying
     */
    public static int countOf(Player player, String attachmentId) {
        return countsOf(player).countOf(attachmentId);
    }

    /**
     * Takes exactly one matching attachment item out of the inventory.
     *
     * @param player       the player
     * @param attachmentId the attachment id
     * @return the taken stack of count 1, or {@link ItemStack#EMPTY} when none was found
     */
    public static ItemStack takeOne(Player player, String attachmentId) {
        if (player == null || attachmentId == null || attachmentId.isBlank()) {
            return ItemStack.EMPTY;
        }
        Inventory inventory = player.getInventory();
        for (int slot : searchableSlots()) {
            ItemStack stack = inventory.getItem(slot);
            if (!matches(stack, attachmentId)) {
                continue;
            }
            ItemStack taken = stack.split(1);
            if (stack.isEmpty()) {
                inventory.setItem(slot, ItemStack.EMPTY);
            }
            inventory.setChanged();
            return taken;
        }
        if (player.containerMenu != null) {
            ItemStack carried = player.containerMenu.getCarried();
            if (matches(carried, attachmentId)) {
                ItemStack taken = carried.split(1);
                if (carried.isEmpty()) {
                    player.containerMenu.setCarried(ItemStack.EMPTY);
                }
                return taken;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * A copy of one matching inventory item, or a default stack of that attachment, without consuming anything.
     *
     * @param player       the player
     * @param attachmentId the attachment id
     * @return a stack of count 1, or empty when the attachment has no registered item
     */
    public static ItemStack copyOneOrCreate(Player player, String attachmentId) {
        if (player != null && attachmentId != null) {
            Inventory inventory = player.getInventory();
            for (int slot : searchableSlots()) {
                ItemStack stack = inventory.getItem(slot);
                if (matches(stack, attachmentId)) {
                    ItemStack copy = stack.copy();
                    copy.setCount(1);
                    return copy;
                }
            }
        }
        return createDefault(attachmentId);
    }

    /**
     * Puts an item back into the inventory, or drops it at the player's feet when there is no room.
     *
     * @param player the player
     * @param stack  the item, may be empty
     */
    public static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) {
            return;
        }
        ItemStack remaining = stack.copy();
        if (!player.getInventory().add(remaining) && !remaining.isEmpty()) {
            player.drop(remaining, false, Prediction.SERVER_ONLY);
        }
        player.getInventory().setChanged();
        if (player.containerMenu != null) {
            player.containerMenu.broadcastChanges();
        }
    }

    /**
     * @param attachmentId an attachment id
     * @return a default stack of that attachment, or empty when no item is registered
     */
    public static ItemStack createDefault(String attachmentId) {
        Item item = itemOf(attachmentId);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    /**
     * The stored items of a subtree, synthesising a default stack for any install that was never given a real item
     * (weapon defaults).
     *
     * @param weapon the weapon stack
     * @param tree   the current tree
     * @param path   the slot path being removed
     * @return one item per installation in the subtree
     */
    public static List<ItemStack> itemsOfSubtree(ItemStack weapon, AttachmentTree tree, String path) {
        List<ItemStack> items = new ArrayList<>();
        if (tree == null || path == null || path.isEmpty()) {
            return items;
        }
        AttachmentItemStore store = AttachmentStorage.items(weapon);
        for (AttachmentInstall install : tree.subtree(path)) {
            ItemStack stored = store.at(install.path());
            if (stored.isEmpty()) {
                stored = createDefault(install.attachmentId().asString());
            }
            if (!stored.isEmpty()) {
                items.add(stored);
            }
        }
        return items;
    }

    /**
     * Stores one consumed item on the weapon at {@code path}.
     *
     * @param weapon the weapon stack
     * @param path   the slot path
     * @param stack  the consumed item
     */
    public static void store(ItemStack weapon, String path, ItemStack stack) {
        if (weapon == null || path == null || path.isEmpty() || stack == null || stack.isEmpty()) {
            return;
        }
        AttachmentStorage.setItems(weapon, AttachmentStorage.items(weapon).with(path, stack));
    }

    /**
     * Drops the stored items of a subtree from the weapon.
     *
     * @param weapon the weapon stack
     * @param path   the slot path
     */
    public static void clearSubtree(ItemStack weapon, String path) {
        if (weapon == null || path == null || path.isEmpty()) {
            return;
        }
        AttachmentStorage.setItems(weapon, AttachmentStorage.items(weapon).withoutSubtree(path));
    }

    /**
     * @param definition an attachment definition
     * @return a default stack of that attachment
     */
    public static ItemStack createDefault(AttachmentDefinition definition) {
        return definition == null ? ItemStack.EMPTY : createDefault(definition.idString());
    }

    private static void add(Map<String, Integer> counts, ItemStack stack) {
        String id = attachmentIdOf(stack);
        if (id != null) {
            counts.merge(id, Math.max(0, stack.getCount()), Integer::sum);
        }
    }

    private static boolean matches(ItemStack stack, String attachmentId) {
        String id = attachmentIdOf(stack);
        return id != null && id.equals(attachmentId);
    }

    private static String attachmentIdOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.getItem() instanceof AttachmentItem item) {
            return item.attachmentId();
        }
        return null;
    }

    private static Item itemOf(String attachmentId) {
        if (attachmentId == null || attachmentId.isBlank()) {
            return null;
        }
        ResourceId.Result parsed = ResourceId.tryParse(attachmentId);
        return parsed.isValid() ? AttachmentItemRegistration.itemFor(parsed.id()) : null;
    }

    /** Main inventory (0-35) and offhand (40). Armour, body and saddle are never searched. */
    private static int[] searchableSlots() {
        int[] slots = new int[Inventory.INVENTORY_SIZE + 1];
        for (int index = 0; index < Inventory.INVENTORY_SIZE; index++) {
            slots[index] = index;
        }
        slots[Inventory.INVENTORY_SIZE] = Inventory.SLOT_OFFHAND;
        return slots;
    }
}
