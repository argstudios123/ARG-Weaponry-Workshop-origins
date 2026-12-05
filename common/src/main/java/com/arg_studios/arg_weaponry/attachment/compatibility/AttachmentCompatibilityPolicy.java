package com.arg_studios.arg_weaponry.attachment.compatibility;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.group.AttachmentGroups;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;


public record AttachmentCompatibilityPolicy(Set<String> supportedAttachments, List<String> supportedGroups) {

    public AttachmentCompatibilityPolicy {
        supportedAttachments = Set.copyOf(supportedAttachments);
        supportedGroups = List.copyOf(supportedGroups);
    }

    /** @return a policy that accepts anything the slot rule allows. */
    public static AttachmentCompatibilityPolicy permissive() {
        return new AttachmentCompatibilityPolicy(Set.of(), List.of());
    }

    /**
     * Builds a policy from declared values.
     *
     * @param supportedAttachments attachment ids as written
     * @param supportedGroups      group ids as written
     * @return the policy
     */
    public static AttachmentCompatibilityPolicy of(Collection<String> supportedAttachments,
                                                   Collection<String> supportedGroups) {
        return new AttachmentCompatibilityPolicy(
                supportedAttachments == null ? Set.of() : new LinkedHashSet<>(supportedAttachments),
                AttachmentGroups.parseAll(supportedGroups, null));
    }

    /** @return whether the host declares no restriction at all. */
    public boolean isPermissive() {
        return supportedAttachments.isEmpty() && supportedGroups.isEmpty();
    }

    /**
     * @param definition an attachment definition
     * @return whether the host names it directly or shares one of its groups
     */
    public boolean allowsExplicitly(AttachmentDefinition definition) {
        if (definition == null) {
            return false;
        }
        if (supportedAttachments.contains(definition.idString())) {
            return true;
        }
        return AttachmentGroups.intersects(definition.groups(), supportedGroups);
    }

    /** @return a human readable description, for diagnostics and the customization screen. */
    public String describe() {
        if (isPermissive()) {
            return "no declared restriction";
        }
        StringBuilder builder = new StringBuilder();
        if (!supportedAttachments.isEmpty()) {
            builder.append("attachments ").append(supportedAttachments);
        }
        if (!supportedGroups.isEmpty()) {
            if (!builder.isEmpty()) {
                builder.append(", ");
            }
            builder.append("groups ").append(supportedGroups);
        }
        return builder.toString();
    }
}
