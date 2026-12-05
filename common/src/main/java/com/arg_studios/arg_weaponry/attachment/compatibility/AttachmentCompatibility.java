package com.arg_studios.arg_weaponry.attachment.compatibility;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;

/**
 * The one place the "may this attachment go on this connector" question is answered.
 *
 * <p>It is deliberately tiny and pure. It implements exactly the documented schema:</p>
 * <ol>
 *   <li>a host that declares a compatibility policy must accept the attachment - either by naming it or by sharing one of
 *   its groups;</li>
 *   <li>otherwise (or additionally) the attachment's <em>category</em> must equal the connector's <em>slot name</em>.</li>
 * </ol>
 *
 * <p>The category/slot equivalence is the single, explicit link between the logical grouping and the physical mount
 * point. A creator who wants a {@code thermal} attachment on a connector the model calls {@code thermal} writes
 * {@code "attachment_category": "thermal"} and a bone called {@code ac_thermal} - no code change, no registration. A
 * creator who wants to mix the two declares the attachment (or its group) in the host's policy instead.</p>
 */
public final class AttachmentCompatibility {

    private AttachmentCompatibility() {
    }

    /**
     * Evaluates the content-level rules of one (host, slot, attachment) triple.
     *
     * @param candidate the attachment being installed
     * @param slotName  the connector's slot name
     * @param policy    the host's declared policy
     * @return {@link AttachmentVerdict#ACCEPTED} or the reason it was refused
     */
    public static AttachmentVerdict evaluate(AttachmentDefinition candidate, String slotName,
                                             AttachmentCompatibilityPolicy policy) {
        if (candidate == null) {
            return AttachmentVerdict.UNKNOWN_ATTACHMENT;
        }
        if (slotName == null || slotName.isBlank()) {
            return AttachmentVerdict.CONNECTOR_NOT_FOUND;
        }
        AttachmentCompatibilityPolicy effective =
                policy == null ? AttachmentCompatibilityPolicy.permissive() : policy;
        boolean named = effective.allowsExplicitly(candidate);
        boolean categoryMatches = candidate.category().id().equalsIgnoreCase(slotName.trim());
        if (categoryMatches) {
            // The slot rule is satisfied; a selective host still has to accept the attachment itself.
            return effective.isPermissive() || named ? AttachmentVerdict.ACCEPTED
                    : AttachmentVerdict.HOST_POLICY_REJECTED;
        }
        return named ? AttachmentVerdict.ACCEPTED : AttachmentVerdict.SLOT_MISMATCH;
    }
}
