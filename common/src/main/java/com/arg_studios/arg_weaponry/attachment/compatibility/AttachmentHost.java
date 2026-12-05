package com.arg_studios.arg_weaponry.attachment.compatibility;

import java.util.List;

/**
 * One host the authority evaluates against: the weapon itself, or an installed attachment.
 *
 * <p>It is a value: the compatibility policy its content declares and the connector slots its model really offers. The
 * server builds it from its own registries; the screen builds it from the client's copy of the same data, which is why
 * both sides can run the identical {@code AttachmentAuthority} check and reach the identical answer.</p>
 *
 * @param policy the host's declared compatibility policy
 * @param slots  the slot names the host model offers
 */
public record AttachmentHost(AttachmentCompatibilityPolicy policy, List<String> slots) {

    public AttachmentHost {
        policy = policy == null ? AttachmentCompatibilityPolicy.permissive() : policy;
        slots = slots == null ? List.of() : List.copyOf(slots);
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
        return new AttachmentHost(policy, remaining);
    }

    /** @return whether the host model exposes at least one connector. */
    public boolean hasSlots() {
        return !slots.isEmpty();
    }
}
