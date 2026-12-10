package com.arg_studios.arg_weaponry.attachment.persistence;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The real attachment items stored on a weapon stack, keyed by slot path.
 *
 * <p>{@link AttachmentState} only names which definition sits where. This store keeps the actual item - count 1, with
 * every data component it had when it was installed - so removing it returns the same item the player put on. A slot
 * that was seeded as a default (no item was ever consumed) simply has no entry; the server synthesises a default stack
 * when that attachment is later removed.</p>
 *
 * @param items the stored items, one per slot path
 */
public record AttachmentItemStore(List<StoredItem> items) {

    /**
     * One stored attachment item.
     *
     * @param slot  the slot path
     * @param stack the item, always a copy of count 1
     */
    public record StoredItem(String slot, ItemStack stack) {

        public StoredItem {
            slot = slot == null ? "" : slot;
            stack = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
            if (!stack.isEmpty() && stack.getCount() != 1) {
                stack.setCount(1);
            }
        }
    }

    public AttachmentItemStore {
        items = normalize(items);
    }

    /** @return an empty store. */
    public static AttachmentItemStore empty() {
        return new AttachmentItemStore(List.of());
    }

    /** @return whether nothing is stored. */
    public boolean isEmpty() {
        return items.isEmpty();
    }

    /**
     * @param slot a slot path
     * @return the stored item at that path, or {@link ItemStack#EMPTY}
     */
    public ItemStack at(String slot) {
        if (slot == null || slot.isEmpty()) {
            return ItemStack.EMPTY;
        }
        for (StoredItem item : items) {
            if (item.slot().equals(slot)) {
                return item.stack().isEmpty() ? ItemStack.EMPTY : item.stack().copy();
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * @param slot  a slot path
     * @param stack the item to store; empty or null removes the entry
     * @return this store with that slot rewritten
     */
    public AttachmentItemStore with(String slot, ItemStack stack) {
        if (slot == null || slot.isEmpty()) {
            return this;
        }
        Map<String, ItemStack> byPath = byPath();
        if (stack == null || stack.isEmpty()) {
            byPath.remove(slot);
        } else {
            ItemStack stored = stack.copy();
            stored.setCount(1);
            byPath.put(slot, stored);
        }
        return of(byPath);
    }

    /**
     * Drops every stored item whose slot is {@code path} or sits below it.
     *
     * @param path a slot path
     * @return this store without that subtree
     */
    public AttachmentItemStore withoutSubtree(String path) {
        if (path == null || path.isEmpty()) {
            return this;
        }
        Map<String, ItemStack> byPath = byPath();
        byPath.entrySet().removeIf(entry -> entry.getKey().equals(path) || entry.getKey().startsWith(path + "/"));
        return of(byPath);
    }

    /**
     * @param path a slot path
     * @return the stored items of that path and everything nested on it, in path order
     */
    public List<StoredItem> subtree(String path) {
        if (path == null || path.isEmpty()) {
            return List.of();
        }
        List<StoredItem> members = new ArrayList<>();
        for (StoredItem item : items) {
            if (item.slot().equals(path) || item.slot().startsWith(path + "/")) {
                members.add(item);
            }
        }
        return List.copyOf(members);
    }

    private Map<String, ItemStack> byPath() {
        Map<String, ItemStack> byPath = new LinkedHashMap<>();
        for (StoredItem item : items) {
            byPath.putIfAbsent(item.slot(), item.stack().copy());
        }
        return byPath;
    }

    private static AttachmentItemStore of(Map<String, ItemStack> byPath) {
        if (byPath == null || byPath.isEmpty()) {
            return empty();
        }
        List<StoredItem> items = new ArrayList<>(byPath.size());
        byPath.forEach((slot, stack) -> items.add(new StoredItem(slot, stack)));
        return new AttachmentItemStore(items);
    }

    private static List<StoredItem> normalize(List<StoredItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Map<String, StoredItem> byPath = new LinkedHashMap<>();
        for (StoredItem item : items) {
            if (item != null && !item.slot().isEmpty() && !item.stack().isEmpty()) {
                byPath.putIfAbsent(item.slot(), item);
            }
        }
        return List.copyOf(new ArrayList<>(byPath.values()));
    }
}
