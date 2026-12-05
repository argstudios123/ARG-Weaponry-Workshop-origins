package com.arg_studios.arg_weaponry.attachment.connector;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * One <strong>Attachment Connector</strong>: a bone that names a mount point on a model.
 *
 * <h2>The naming rule</h2>
 * <ul>
 *   <li>{@code ac_<slot>} — an <em>attachment connector</em>. This is the official prefix. Every attachment model uses it
 *   ({@code ac_scope}, {@code ac_muzzle}, {@code ac_grip}, {@code ac_stock} in the shipped pack), and a weapon or an
 *   attachment host may use it too.</li>
 *   <li>{@code am_<slot>} — an <em>attachment mount</em>. The shipped weapon models use this spelling
 *   ({@code am_scope}, {@code am_muzzle}, {@code am_grip}, {@code am_stock} below {@code attachments_positions}).
 *   It is accepted on the host side so existing content keeps working.</li>
 * </ul>
 *
 * <p>The <em>slot name</em> is the part after the prefix, lower-cased so a bone called {@code ac_Scope} and a category
 * called {@code scope} are the same slot. It is never the same thing as a category: a category is a logical grouping,
 * a slot is a physical mount point, and the compatibility rules decide how the two are related.</p>
 *
 * @param boneName the bone the connector lives on
 * @param slotName the slot name (the bone name without its prefix), lower case
 * @param origin   which prefix named it
 */
public record AttachmentConnector(String boneName, String slotName, Origin origin)
        implements Comparable<AttachmentConnector> {

    /** The official attachment connector prefix. */
    public static final String CONNECTOR_PREFIX = "ac_";

    /** The host mount prefix the shipped weapon models use. */
    public static final String MOUNT_PREFIX = "am_";

    /** Slot shape: lower case, digits, {@code _ . -}, at most 64 characters. */
    private static final Pattern SLOT_PATTERN = Pattern.compile("[a-z0-9_.-]{1,64}");

    /** Which prefix produced a connector. */
    public enum Origin {

        /** {@code ac_<slot>}: the official spelling, valid on a host and on an attachment. */
        CONNECTOR(CONNECTOR_PREFIX),

        /** {@code am_<slot>}: the shipped weapon-side mount spelling. */
        MOUNT(MOUNT_PREFIX);

        private final String prefix;

        Origin(String prefix) {
            this.prefix = prefix;
        }

        /** @return the bone-name prefix of this origin. */
        public String prefix() {
            return prefix;
        }
    }

    public AttachmentConnector {
        if (boneName == null || boneName.isBlank()) {
            throw new IllegalArgumentException("An attachment connector must name its bone");
        }
        if (slotName == null || !SLOT_PATTERN.matcher(slotName).matches()) {
            throw new IllegalArgumentException("Invalid attachment connector slot '" + slotName + "' on bone '"
                    + boneName + "'; expected [a-z0-9_.-] with at most 64 characters");
        }
        if (origin == null) {
            throw new IllegalArgumentException("An attachment connector must name its prefix");
        }
    }

    /**
     * Reads a connector from a bone name.
     *
     * @param boneName a bone name, may be {@code null}
     * @return the connector, or {@code null} when the bone is not a connector
     */
    public static AttachmentConnector parse(String boneName) {
        if (boneName == null || boneName.length() <= CONNECTOR_PREFIX.length()) {
            return null;
        }
        String lower = boneName.toLowerCase(Locale.ROOT);
        Origin origin;
        if (lower.startsWith(CONNECTOR_PREFIX)) {
            origin = Origin.CONNECTOR;
        } else if (lower.startsWith(MOUNT_PREFIX)) {
            origin = Origin.MOUNT;
        } else {
            return null;
        }
        String slot = lower.substring(origin.prefix().length());
        if (!SLOT_PATTERN.matcher(slot).matches()) {
            return null;
        }
        return new AttachmentConnector(boneName, slot, origin);
    }

    /** @return whether the bone used the official {@code ac_} prefix. */
    public boolean isOfficialPrefix() {
        return origin == Origin.CONNECTOR;
    }

    /**
     * @param other another connector
     * @return whether the two name the same slot, whichever prefix each used
     */
    public boolean matchesSlot(AttachmentConnector other) {
        return other != null && slotName.equals(other.slotName);
    }

    @Override
    public String toString() {
        return boneName + " [" + slotName + "]";
    }

    @Override
    public int compareTo(AttachmentConnector other) {
        int bySlot = slotName.compareTo(other.slotName);
        return bySlot != 0 ? bySlot : boneName.compareTo(other.boneName);
    }
}
