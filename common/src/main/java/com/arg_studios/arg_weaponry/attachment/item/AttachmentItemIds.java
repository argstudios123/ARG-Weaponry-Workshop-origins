package com.arg_studios.arg_weaponry.attachment.item;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.weapon.ResourceId;


public final class AttachmentItemIds {

    public enum Decision {

        REGISTER,
        INVALID,

        WRONG_NAMESPACE,

        DUPLICATE
    }

    private AttachmentItemIds() {
    }


    public static ResourceId itemIdFor(AttachmentDefinition definition) {
        return definition == null ? null : definition.id();
    }

    /**
     * Decides what to do with one definition.
     *
     * @param definition        the definition, may be {@code null}
     * @param namespaceProvided whether the owning pack provides the id's namespace
     * @param alreadyRegistered whether an item with that id is already in the registry
     * @return the decision
     */
    public static Decision decide(AttachmentDefinition definition, boolean namespaceProvided,
                                  boolean alreadyRegistered) {
        ResourceId id = itemIdFor(definition);
        if (id == null) {
            return Decision.INVALID;
        }
        if (!namespaceProvided) {
            return Decision.WRONG_NAMESPACE;
        }
        return alreadyRegistered ? Decision.DUPLICATE : Decision.REGISTER;
    }
}
