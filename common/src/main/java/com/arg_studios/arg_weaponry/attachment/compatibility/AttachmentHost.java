package com.arg_studios.arg_weaponry.attachment.compatibility;

import java.util.List;

/**
 * One host the authority evaluates against: the weapon itself, or an installed attachment.
 *
 * <p>It is a value: the compatibility policy its content declares and the connector slots its model really offers. The
 * server builds it from its own registries; the screen builds it from the client's copy of the same data, which is why
 * both sides can run the identical {@code AttachmentAuthority} check and reach the identical answer.</p>
 *
 * @param policy       the host's declared compatibility policy
 * @param slots        the slot names the host model offers
 * @param virtualSlots the slot names the host offers without a connector bone, in addition to {@code slots}; never a
 *                     name that {@code slots} already contains. A virtual slot is a logical mount - a magazine on a gun
 *                     with the {@code magazine_override} feature is the only one today - and it accepts an attachment
 *                     without requiring a connector on that attachment's model
 */
public record AttachmentHost(AttachmentCompatibilityPolicy policy, List<String> slots, List<String> virtualSlots) {

    public AttachmentHost {
        policy = policy == null ? AttachmentCompatibilityPolicy.permissive() : policy;
        slots = slots == null ? List.of() : List.copyOf(slots);
        virtualSlots = virtualSlots == null ? List.of() : List.copyOf(virtualSlots);
    }

    /**
     * A host whose mount points are all real connector bones.
     *
     * @param policy the host's declared compatibility policy
     * @param slots  the slot names the host model offers
     */
    public AttachmentHost(AttachmentCompatibilityPolicy policy, List<String> slots) {
        this(policy, slots, List.of());
    }

    /** @return a host that offers no connector at all. */
    public static AttachmentHost none() {
        return new AttachmentHost(AttachmentCompatibilityPolicy.permissive(), List.of());
    }

    /**
     * A host that no longer offers one slot.
     *
     * <p>Used for an installed attachment: the connector it is mounted with is occupied by the attachment itself, so it
     * must not be offered as a place to install something else. Every other connector the model declares - a dedicated
     * accessory rail, for example - stays available, which is what keeps legitimate nesting working.</p>
     *
     * @param slot the slot name to withdraw, may be {@code null}
     * @return this host when it does not offer that slot, otherwise a copy without it
     */
    public AttachmentHost withoutSlot(String slot) {
        if (slot == null || !slots.contains(slot)) {
            return this;
        }
        List<String> remaining = new java.util.ArrayList<>(slots.size());
        for (String candidate : slots) {
            if (!candidate.equals(slot)) {
                remaining.add(candidate);
            }
        }
        // Virtual slots are not connectors, so occupying one never withdraws anything else.
        return new AttachmentHost(policy, remaining, virtualSlots);
    }

    /** @return every slot this host offers: the connector slots first, then the virtual ones, without duplicates. */
    public List<String> allSlots() {
        if (virtualSlots.isEmpty()) {
            return slots;
        }
        List<String> all = new java.util.ArrayList<>(slots.size() + virtualSlots.size());
        all.addAll(slots);
        for (String virtual : virtualSlots) {
            boolean known = false;
            for (String slot : all) {
                if (slot.equalsIgnoreCase(virtual)) {
                    known = true;
                    break;
                }
            }
            if (!known) {
                all.add(virtual);
            }
        }
        return List.copyOf(all);
    }

    /**
     * @param slot a slot name, may be {@code null}
     * @return whether that slot is offered without a connector bone, i.e. whether an attachment may be installed there
     *         without exposing a matching connector of its own
     */
    public boolean hasVirtualSlot(String slot) {
        return VirtualSlots.offers(virtualSlots, slot);
    }

    /** @return whether the host offers any mount point, connector bone or virtual slot. */
    public boolean hasSlots() {
        return !slots.isEmpty() || !virtualSlots.isEmpty();
    }
}
