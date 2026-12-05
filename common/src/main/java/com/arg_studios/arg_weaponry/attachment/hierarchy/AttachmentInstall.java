package com.arg_studios.arg_weaponry.attachment.hierarchy;

import com.arg_studios.arg_weaponry.weapon.ResourceId;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * One installed attachment: <em>which</em> attachment sits <em>where</em>.
 *
 * <h2>Why a slot path instead of a parent id</h2>
 * <p>The same attachment id can legally be installed twice in one tree - two red dots of the same definition on two
 * different accessory connectors, for example - so the parent cannot be identified by an attachment id. The position is
 * therefore the <strong>slot path</strong>: the connector slot names from the weapon root down to the installation, for
 * example {@code scope} (directly on the weapon) or {@code scope/accessory} (on the red dot connector of that scope).</p>
 *
 * <p>The path also makes cycles structurally impossible: a path is a finite chain of distinct slots, and an install's
 * ancestors are exactly its path prefixes. The remaining rule - an attachment must not appear twice in its own ancestor
 * chain - is enforced by the authority, not here.</p>
 *
 * @param attachmentId the installed attachment
 * @param slotPath     the connector slots from the weapon root, at least one segment
 */
public record AttachmentInstall(ResourceId attachmentId, List<String> slotPath)
        implements Comparable<AttachmentInstall> {

    /** The separator used by the written form of a slot path. */
    public static final String SEPARATOR = "/";

    /** Slot shape, identical to {@code AttachmentConnector}: lower case, digits, {@code _ . -}. */
    private static final Pattern SLOT_PATTERN = Pattern.compile("[a-z0-9_.-]{1,64}");

    public AttachmentInstall {
        if (attachmentId == null) {
            throw new IllegalArgumentException("An installed attachment must name its definition");
        }
        if (slotPath == null || slotPath.isEmpty()) {
            throw new IllegalArgumentException("An installed attachment must name at least one slot");
        }
        List<String> normalised = new ArrayList<>(slotPath.size());
        for (String slot : slotPath) {
            if (slot == null || !SLOT_PATTERN.matcher(slot).matches()) {
                throw new IllegalArgumentException("Invalid slot name '" + slot + "' in the slot path " + slotPath);
            }
            normalised.add(slot);
        }
        slotPath = List.copyOf(normalised);
    }

    /**
     * Builds an install from the written form of a slot path.
     *
     * @param attachmentId the attachment id
     * @param path         a slot path such as {@code scope} or {@code scope/accessory}
     * @return the install
     */
    public static AttachmentInstall of(ResourceId attachmentId, String path) {
        return new AttachmentInstall(attachmentId, parsePath(path));
    }

    /**
     * @param path a written slot path, may be {@code null}
     * @return the segments; empty when the value is empty
     * @throws IllegalArgumentException when a segment is not a usable slot name
     */
    public static List<String> parsePath(String path) {
        if (path == null || path.isBlank()) {
            return List.of();
        }
        String trimmed = path.trim();
        while (trimmed.startsWith(SEPARATOR)) {
            trimmed = trimmed.substring(1);
        }
        while (trimmed.endsWith(SEPARATOR)) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return List.of(trimmed.split(SEPARATOR));
    }

    /** @return the slot path as written on the wire, for example {@code scope/accessory}. */
    public String path() {
        return String.join(SEPARATOR, slotPath);
    }

    /** @return the path of the host this attachment is installed on; the empty string for a weapon-level install. */
    public String parentPath() {
        return slotPath.size() <= 1 ? "" : String.join(SEPARATOR, slotPath.subList(0, slotPath.size() - 1));
    }

    /** @return the slot of the host connector this attachment occupies. */
    public String slot() {
        return slotPath.get(slotPath.size() - 1);
    }

    /** @return how many connectors deep the installation is; a weapon-level install is {@code 1}. */
    public int depth() {
        return slotPath.size();
    }

    /** @return whether the attachment sits directly on the weapon. */
    public boolean isDirect() {
        return slotPath.size() == 1;
    }

    /** @return whether this install is the given host, or sits anywhere below it. */
    public boolean isWithin(String hostPath) {
        return isBelow(hostPath) || path().equals(hostPath == null ? "" : hostPath);
    }

    /** @return whether this install sits strictly below the given host path. */
    public boolean isBelow(String hostPath) {
        String host = hostPath == null ? "" : hostPath;
        if (host.isEmpty()) {
            return true;
        }
        return path().startsWith(host + SEPARATOR);
    }

    /**
     * @param childId   the attachment to install on this one
     * @param childSlot the connector slot of this attachment
     * @return the child install
     */
    public AttachmentInstall child(ResourceId childId, String childSlot) {
        List<String> childPath = new ArrayList<>(slotPath);
        childPath.add(childSlot);
        return new AttachmentInstall(childId, childPath);
    }

    @Override
    public String toString() {
        return attachmentId + "@" + path();
    }

    @Override
    public int compareTo(AttachmentInstall other) {
        int byDepth = Integer.compare(depth(), other.depth());
        if (byDepth != 0) {
            return byDepth;
        }
        int byPath = path().compareTo(other.path());
        return byPath != 0 ? byPath : attachmentId.compareTo(other.attachmentId);
    }
}
