package com.arg_studios.arg_weaponry.attachment.preset;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * One saved attachment configuration: a name and the complete installation list it restores.
 *
 * <p>The list is the flat slot-path form the {@code AttachmentState} component already uses, which is what makes a preset
 * able to describe a nested configuration exactly: {@code scope} and {@code scope/accessory} are two entries, and restoring
 * them in path order rebuilds the whole hierarchy.</p>
 *
 * <p>Pure: no Minecraft type, so the name rules, the ordering and the size bound are unit tested. Persistence lives in
 * {@code AttachmentPresetCodecs}.</p>
 *
 * @param name     the preset name as the player typed it
 * @param installs the installations, ordered parents first
 */
public record AttachmentPreset(String name, List<AttachmentInstall> installs) {

    /** The longest name a preset may use. */
    public static final int MAX_NAME_LENGTH = 32;

    public AttachmentPreset {
        name = normaliseName(name);
        installs = order(installs);
    }

    /**
     * @param name a name the player typed
     * @return the name without control characters or surrounding whitespace, clipped to {@link #MAX_NAME_LENGTH}
     */
    public static String normaliseName(String name) {
        if (name == null) {
            return "";
        }
        StringBuilder cleaned = new StringBuilder(Math.min(name.length(), MAX_NAME_LENGTH));
        for (int index = 0; index < name.length() && cleaned.length() < MAX_NAME_LENGTH; index++) {
            char character = name.charAt(index);
            cleaned.append(Character.isISOControl(character) ? ' ' : character);
        }
        String trimmed = cleaned.toString().trim();
        return trimmed.length() > MAX_NAME_LENGTH ? trimmed.substring(0, MAX_NAME_LENGTH).trim() : trimmed;
    }

    /**
     * @param name a name
     * @return whether it can be used as a preset name
     */
    public static boolean isUsableName(String name) {
        String normalised = normaliseName(name);
        return !normalised.isEmpty() && normalised.length() <= MAX_NAME_LENGTH;
    }

    /**
     * Orders installations so a replay never meets a nested entry before its host.
     *
     * @param installs the installations, possibly in any order
     * @return the same entries with parents before children, depth then path
     */
    public static List<AttachmentInstall> order(List<AttachmentInstall> installs) {
        if (installs == null || installs.isEmpty()) {
            return List.of();
        }
        List<AttachmentInstall> ordered = new ArrayList<>();
        for (AttachmentInstall install : installs) {
            if (install != null) {
                ordered.add(install);
            }
        }
        ordered.sort(Comparator.comparingInt(AttachmentInstall::depth).thenComparing(AttachmentInstall::path));
        return List.copyOf(ordered);
    }

    /** @return how many installations the preset restores. */
    public int size() {
        return installs.size();
    }

    /** @return whether the preset restores nothing. */
    public boolean isEmpty() {
        return installs.isEmpty();
    }

    /**
     * @param other a name
     * @return whether the two names refer to the same preset; names are compared case-insensitively
     */
    public boolean named(String other) {
        String normalised = normaliseName(other);
        return !normalised.isEmpty() && normalised.equalsIgnoreCase(name);
    }
}
