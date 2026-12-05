package com.arg_studios.arg_weaponry.attachment.preset;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;

import java.util.ArrayList;
import java.util.List;

/**
 * The preset collection of one weapon stack.
 *
 * <p>It is immutable like the attachment state next to it: every change returns a new collection, so the caller writes one
 * component value and vanilla synchronizes it. The collection is bounded ({@link #MAX_PRESETS}) and names are unique
 * case-insensitively, which keeps the GUI list and the load path unambiguous.</p>
 *
 * <p>Pure: no Minecraft type. The stack accessor and the codecs are separate, exactly like {@code AttachmentState} versus
 * {@code AttachmentStorage}.</p>
 *
 * @param presets the presets, in the order they were saved
 */
public record AttachmentPresets(List<AttachmentPreset> presets) {

    /** How many presets one weapon may keep. */
    public static final int MAX_PRESETS = 8;

    /** The schema version written by this build. */
    public static final int CURRENT_SCHEMA = 1;

    /** The oldest schema version this build can read. */
    public static final int MINIMUM_SCHEMA = 1;

    /** The number of characters a written slot path may use. */
    public static final int MAX_PATH_LENGTH = 512;

    /** The number of characters a written attachment id may use. */
    public static final int MAX_ID_LENGTH = 255;

    /** The largest number of installations one preset may carry; it matches the hierarchy's own total limit ceiling. */
    public static final int MAX_PRESET_INSTALLS = 64;

    /** The collection of a weapon that has never saved a preset. */
    public static final AttachmentPresets EMPTY = new AttachmentPresets(List.of());

    public AttachmentPresets {
        presets = presets == null ? List.of() : List.copyOf(presets);
    }

    /**
     * @param name the name a player typed
     * @return the preset with that name, or {@code null}
     */
    public AttachmentPreset find(String name) {
        for (AttachmentPreset preset : presets) {
            if (preset.named(name)) {
                return preset;
            }
        }
        return null;
    }

    /** @return whether the collection holds no preset. */
    public boolean isEmpty() {
        return presets.isEmpty();
    }

    /** @return how many presets the collection holds. */
    public int size() {
        return presets.size();
    }

    /** @return whether another preset can be added. */
    public boolean hasRoom() {
        return presets.size() < MAX_PRESETS;
    }

    /**
     * Saves a preset, replacing the one with the same name.
     *
     * @param preset the preset to keep
     * @return the new collection, or {@code this} when the preset has no usable name or the collection is full and the
     *         name is new
     */
    public AttachmentPresets with(AttachmentPreset preset) {
        if (preset == null || !AttachmentPreset.isUsableName(preset.name())) {
            return this;
        }
        List<AttachmentPreset> updated = new ArrayList<>(presets.size() + 1);
        boolean replaced = false;
        for (AttachmentPreset existing : presets) {
            if (existing.named(preset.name())) {
                updated.add(replaced ? existing : preset);
                replaced = true;
                continue;
            }
            updated.add(existing);
        }
        if (!replaced) {
            if (!hasRoom()) {
                return this;
            }
            updated.add(preset);
        }
        return new AttachmentPresets(updated);
    }

    /**
     * @param name the name to forget
     * @return the new collection, or {@code this} when no preset has that name
     */
    public AttachmentPresets without(String name) {
        AttachmentPreset existing = find(name);
        if (existing == null) {
            return this;
        }
        List<AttachmentPreset> updated = new ArrayList<>(presets.size());
        for (AttachmentPreset preset : presets) {
            if (!preset.named(name)) {
                updated.add(preset);
            }
        }
        return new AttachmentPresets(updated);
    }

    /**
     * @param installs a configuration
     * @return the preset that restores exactly that configuration, or {@code null} when none does
     */
    public AttachmentPreset matching(List<AttachmentInstall> installs) {
        List<AttachmentInstall> wanted = AttachmentPreset.order(installs);
        for (AttachmentPreset preset : presets) {
            if (preset.installs().equals(wanted)) {
                return preset;
            }
        }
        return null;
    }

    /** @return the preset names, in save order, for the GUI list. */
    public List<String> names() {
        List<String> names = new ArrayList<>(presets.size());
        for (AttachmentPreset preset : presets) {
            names.add(preset.name());
        }
        return List.copyOf(names);
    }
}
