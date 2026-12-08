package com.arg_studios.arg_weaponry.attachment.compatibility;

/**
 * Why an installation or removal was refused, or that it was accepted.
 *
 * <p>A verdict is data, not an exception: the authority returns it, the server forwards it to the client and the screen
 * shows it. The constants are stable wire values (they travel as their explicit network id, never as an ordinal), so a
 * later constant can be added without changing what an existing one means.</p>
 */
public enum AttachmentVerdict {

    /** The change is allowed. */
    ACCEPTED("accepted"),

    /** The requested attachment id is not provided by any loaded content pack. */
    UNKNOWN_ATTACHMENT("the attachment is not provided by any content pack"),

    /** The slot path names a host that is not installed, so there is nothing to attach to. */
    UNKNOWN_HOST("the host of that slot is not installed"),

    /** The host model does not expose a connector with that slot name. */
    CONNECTOR_NOT_FOUND("no connector with that slot name exists on the host"),

    /** The host's declared compatibility policy does not accept the attachment. */
    HOST_POLICY_REJECTED("the host does not support this attachment"),

    /** The attachment's category is not the connector's slot, and the host does not explicitly allow it. */
    SLOT_MISMATCH("the attachment's category does not match the connector"),

    /** The slot already holds a different attachment. */
    SLOT_OCCUPIED("the slot already holds an attachment"),

    /** Installing the attachment would put it inside itself. */
    CYCLE_REJECTED("the attachment would be installed inside itself"),

    /** The tree would exceed {@link com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits#maxTotal()}. */
    TOTAL_LIMIT_REACHED("the weapon already carries the maximum number of attachments"),

    /** The installation would be deeper than the nesting guard. */
    DEPTH_LIMIT_REACHED("the attachment would be nested too deeply"),

    /** Nothing is installed at that slot path, so there is nothing to remove. */
    NOT_INSTALLED("nothing is installed at that slot"),

    /** The request arrived without a weapon in the hand the server resolved. */
    NOT_A_WEAPON("the held item is not an attachment host"),

    /**
     * The attachment's own model exposes no connector for that slot.
     *
     * <p>A weapon can mount a scope on its {@code am_scope} only if the scope's model has an {@code ac_scope}; without
     * one there is nothing to align, and the attachment would have to be drawn at an arbitrary bone. This is the
     * attachment-side half of the connector rule, and it is what stops an attachment the weapon explicitly names from
     * being installed on every unrelated connector of that weapon.</p>
     */
    ATTACHMENT_CONNECTOR_MISSING("the attachment has no connector for that slot"),

    /** No preset with the requested name is stored on the weapon. */
    PRESET_UNKNOWN("the weapon has no preset with that name"),

    /** The preset name is empty, too long or made of control characters. */
    PRESET_NAME_INVALID("the preset name is not usable"),

    /** The weapon already holds {@code AttachmentPresets.MAX_PRESETS} presets and this name is new. */
    PRESET_LIMIT_REACHED("the weapon already holds the maximum number of presets"),

    /** There is nothing to save: the weapon has no attachment installed. */
    PRESET_EMPTY("the weapon has no attachment to save as a preset"),

    /**
     * The connector is the one the host attachment is itself mounted with, so it cannot carry another attachment.
     *
     * <p>A model uses one connector to mate with its own host ({@code ac_scope} for a scope, for example). That connector
     * is occupied by the host itself: installing a second attachment on it would stack one optic on the other optic's
     * mount, which is what allowed two same-category attachments to coexist. A host that wants to carry a nested
     * attachment declares a <em>different</em> connector for it (for example {@code ac_scope_accessory}), and that one
     * stays available. The rule is identity based - slot names, never categories - so a creator's custom categories need
     * no code at all.</p>
     */
    MOUNT_CONNECTOR_OCCUPIED("that connector mounts this attachment on its host, so it cannot carry another attachment"),

    /**
     * The weapon supports the attachment, but the player is not carrying one and is not in creative mode.
     *
     * <p>Appended, never inserted: {@link #networkId()} is {@code ordinal() + 1}, so a new constant has to sit at the
     * end or every later verdict on the wire would shift.</p>
     */
    NOT_IN_INVENTORY("the attachment is not in the inventory");

    private final String description;

    AttachmentVerdict(String description) {
        this.description = description;
    }

    /** @return a short human readable explanation, used by the screen and the log. */
    public String description() {
        return description;
    }

    /** @return whether the change was allowed. */
    public boolean isAccepted() {
        return this == ACCEPTED;
    }

    /**
     * The stable wire value.
     *
     * @return the network id, unique and never reused
     */
    public int networkId() {
        return ordinal() + 1;
    }

    /**
     * @param id a wire value
     * @return the verdict
     * @throws IllegalArgumentException when the id belongs to no constant
     */
    public static AttachmentVerdict byNetworkId(int id) {
        for (AttachmentVerdict verdict : values()) {
            if (verdict.networkId() == id) {
                return verdict;
            }
        }
        throw new IllegalArgumentException("Unknown attachment verdict id " + id);
    }
}
