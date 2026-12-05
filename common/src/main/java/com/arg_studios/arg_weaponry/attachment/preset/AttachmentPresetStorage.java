package com.arg_studios.arg_weaponry.attachment.preset;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentComponents;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Reads and writes the preset collection of one weapon stack.
 *
 * <p>The single accessor for presets, exactly like {@code AttachmentStorage} for the installation tree: no caller needs to
 * know the component id or the empty-collection convention. Everything is a value - reading never mutates the stack, and
 * writing replaces the component with a new immutable collection - so vanilla's own serialization and synchronization do
 * the persistence work.</p>
 */
public final class AttachmentPresetStorage {

    private AttachmentPresetStorage() {
    }

    /**
     * @param stack a stack, may be {@code null}
     * @return the stored collection, or {@link AttachmentPresets#EMPTY} when the stack carries none
     */
    public static AttachmentPresets presets(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return AttachmentPresets.EMPTY;
        }
        AttachmentPresets stored = stack.get(AttachmentComponents.ATTACHMENT_PRESETS);
        return stored == null ? AttachmentPresets.EMPTY : stored;
    }

    /**
     * Stores a collection on a stack.
     *
     * @param stack   a stack, may be {@code null} (then nothing happens)
     * @param presets the collection; an empty one removes the component entirely
     */
    public static void set(ItemStack stack, AttachmentPresets presets) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (presets == null || presets.isEmpty()) {
            stack.remove(AttachmentComponents.ATTACHMENT_PRESETS);
            return;
        }
        stack.set(AttachmentComponents.ATTACHMENT_PRESETS, presets);
    }

    /**
     * Saves the stack's current attachment configuration under a name.
     *
     * @param stack a stack
     * @param name  the preset name
     * @return {@code true} when the preset was stored; {@code false} for an unusable name or a full collection whose name
     *         is new
     */
    public static boolean save(ItemStack stack, String name) {
        if (stack == null || stack.isEmpty() || !AttachmentPreset.isUsableName(name)) {
            return false;
        }
        AttachmentPresets current = presets(stack);
        AttachmentPreset preset = new AttachmentPreset(name, AttachmentStorage.tree(stack).installs());
        AttachmentPresets updated = current.with(preset);
        if (updated == current && current.find(name) == null) {
            return false;
        }
        set(stack, updated);
        return true;
    }

    /**
     * @param stack a stack
     * @param name  a preset name
     * @return the stored preset, or {@code null}
     */
    public static AttachmentPreset find(ItemStack stack, String name) {
        return presets(stack).find(name);
    }

    /**
     * @param stack a stack
     * @param name  the preset to forget
     * @return {@code true} when a preset was removed
     */
    public static boolean delete(ItemStack stack, String name) {
        AttachmentPresets current = presets(stack);
        AttachmentPresets updated = current.without(name);
        if (updated == current) {
            return false;
        }
        set(stack, updated);
        return true;
    }

    /**
     * @param stack a stack
     * @return the preset names, in save order
     */
    public static List<String> names(ItemStack stack) {
        return presets(stack).names();
    }

    /**
     * @param stack a stack
     * @param name  a candidate name
     * @return whether a preset with that name is stored
     */
    public static boolean has(ItemStack stack, String name) {
        return presets(stack).find(name) != null;
    }

    /**
     * @param stack a stack
     * @return the complete installation list of the stack, in the order a preset stores it
     */
    public static List<AttachmentInstall> installs(ItemStack stack) {
        return AttachmentPreset.order(AttachmentStorage.tree(stack).installs());
    }
}
