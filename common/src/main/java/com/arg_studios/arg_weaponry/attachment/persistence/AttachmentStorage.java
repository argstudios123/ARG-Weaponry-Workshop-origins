package com.arg_studios.arg_weaponry.attachment.persistence;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import net.minecraft.world.item.ItemStack;

/**
 * Reads and writes the attachment tree of an item stack.
 *
 * <p>The single accessor the rest of the subsystem uses, so no caller has to know the component id, the record layout or
 * the empty-state convention. Everything is a value: reading never mutates the stack, and writing replaces the component
 * with a new immutable state.</p>
 */
public final class AttachmentStorage {

    private AttachmentStorage() {
    }

    /**
     * @param stack a stack, may be {@code null}
     * @return the stored state, or {@link AttachmentState#empty()} when the stack carries none
     */
    public static AttachmentState state(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return AttachmentState.empty();
        }
        AttachmentState stored = stack.get(AttachmentComponents.ATTACHMENT_STATE);
        return stored == null ? AttachmentState.empty() : stored;
    }

    /**
     * @param stack a stack, may be {@code null}
     * @return the attachment tree of the stack; {@link AttachmentTree#EMPTY} when it carries none
     */
    public static AttachmentTree tree(ItemStack stack) {
        return state(stack).tree();
    }

    /**
     * Stores a state on a stack.
     *
     * @param stack a stack, may be {@code null} (then nothing happens)
     * @param state the state to store, may be {@code null} (then the component is removed)
     */
    public static void set(ItemStack stack, AttachmentState state) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (state == null || state.isEmpty()) {
            // An empty tree is the absence of the component: a weapon that never had an attachment costs no save data.
            stack.remove(AttachmentComponents.ATTACHMENT_STATE);
            return;
        }
        stack.set(AttachmentComponents.ATTACHMENT_STATE, state);
    }

    /**
     * Stores a tree on a stack.
     *
     * @param stack a stack, may be {@code null}
     * @param tree  the tree to store, may be {@code null}
     */
    public static void setTree(ItemStack stack, AttachmentTree tree) {
        set(stack, AttachmentState.of(tree));
    }

    /**
     * @param stack a stack, may be {@code null}
     * @return whether the server has already decided this stack's starting configuration
     */
    public static boolean isSeeded(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && Boolean.TRUE.equals(stack.get(AttachmentComponents.ATTACHMENT_SEEDED));
    }

    /**
     * Records that this stack's starting configuration has been decided.
     *
     * @param stack a stack, may be {@code null} (then nothing happens)
     */
    public static void markSeeded(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        stack.set(AttachmentComponents.ATTACHMENT_SEEDED, Boolean.TRUE);
    }

    /**
     * @param stack a stack, may be {@code null}
     * @return whether the stack carries at least one installed attachment
     */
    public static boolean hasAttachments(ItemStack stack) {
        return !state(stack).isEmpty();
    }

    /**
     * @param stack a stack, may be {@code null}
     * @return the stored attachment items, or an empty store
     */
    public static AttachmentItemStore items(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return AttachmentItemStore.empty();
        }
        AttachmentItemStore stored = stack.get(AttachmentComponents.ATTACHMENT_ITEMS);
        return stored == null ? AttachmentItemStore.empty() : stored;
    }

    /**
     * Stores the attachment items on a stack.
     *
     * @param stack a stack, may be {@code null}
     * @param items the items to store, may be {@code null} (then the component is removed)
     */
    public static void setItems(ItemStack stack, AttachmentItemStore items) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (items == null || items.isEmpty()) {
            stack.remove(AttachmentComponents.ATTACHMENT_ITEMS);
            return;
        }
        stack.set(AttachmentComponents.ATTACHMENT_ITEMS, items);
    }
}
