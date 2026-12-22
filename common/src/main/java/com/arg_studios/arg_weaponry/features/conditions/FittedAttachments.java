package com.arg_studios.arg_weaponry.features.conditions;

import java.util.Set;

/**
 * The attachments fitted to a weapon right now, as a condition sees them: their ids and their tag groups.
 *
 * <p>Every place that reads a {@code when} - {@code model_part_visibility}, the {@code sound} feature, the animation
 * lists, the reload steps - asks about the same two sets, so they travel together. A context that was never supplied is
 * {@link #UNKNOWN}: an attachment condition then cannot be answered, and the entry carrying it is reported as
 * unsupported and skipped instead of being guessed (an "excluded" condition would otherwise look satisfied simply
 * because nothing was known to be fitted).</p>
 *
 * <p>Pure: no Minecraft type, no registry, no I/O.</p>
 *
 * @param ids    the ids of the fitted attachments, may be {@code null} when unknown
 * @param groups the tag groups of the fitted attachments, may be {@code null} when unknown
 */
public record FittedAttachments(Set<String> ids, Set<String> groups) {

    /** The context nothing is known about: an attachment condition is unsupported against it. */
    public static final FittedAttachments UNKNOWN = new FittedAttachments(null, null);

    /** The context of a weapon with no attachments fitted. */
    public static final FittedAttachments EMPTY = new FittedAttachments(Set.of(), Set.of());

    /**
     * @param ids    the ids of the fitted attachments, may be {@code null}
     * @param groups the tag groups of the fitted attachments, may be {@code null}
     * @return the context; {@link #EMPTY} when both are empty and {@link #UNKNOWN} when both are {@code null}
     */
    public static FittedAttachments of(Set<String> ids, Set<String> groups) {
        if (ids == null && groups == null) {
            return UNKNOWN;
        }
        Set<String> idsCopy = ids == null ? Set.of() : Set.copyOf(ids);
        Set<String> groupsCopy = groups == null ? Set.of() : Set.copyOf(groups);
        return idsCopy.isEmpty() && groupsCopy.isEmpty() ? EMPTY : new FittedAttachments(idsCopy, groupsCopy);
    }

    /** @return {@code true} when the fitted attachments were supplied and an attachment condition can be answered. */
    public boolean known() {
        return ids != null || groups != null;
    }

    /** @return the ids, never {@code null}. */
    public Set<String> idsOrEmpty() {
        return ids == null ? Set.of() : ids;
    }

    /** @return the tag groups, never {@code null}. */
    public Set<String> groupsOrEmpty() {
        return groups == null ? Set.of() : groups;
    }
}
