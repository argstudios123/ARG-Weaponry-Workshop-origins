package com.arg_studios.arg_weaponry.features.conditions;

import com.arg_studios.arg_weaponry.json.JsonValues;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Set;

/**
 * An attachment condition written as a {@code when} <em>object</em>: which fitted attachments make an entry apply.
 *
 * <p>Every place that accepts a {@code when} can use the same object the {@code model_part_visibility} feature has
 * always accepted - the animation lists, the reload steps and the {@code sound} feature included - so a pack writes "this
 * clip is for these two magazines" the same way wherever it is needed:</p>
 *
 * <pre>
 *   "when": { "supports_attachments": ["arg_pack:extended_mag_1", "arg_pack:drum_mag"] }
 *   "when": [ "ammoCount == 0", { "supports_attachment_tag_groups": "arg_rifle_mags" } ]
 * </pre>
 *
 * <h2>Vocabulary</h2>
 * <ul>
 *   <li>{@code supports_attachment}, {@code supports_attachments}, {@code has_attachment}, {@code has_attachments} -
 *   at least one of the named attachment <em>ids</em> is fitted;</li>
 *   <li>{@code does_not_support_attachment}, {@code does_not_supports_attachment}, {@code does_not_support_attachments},
 *   {@code does_not_supports_attachments}, {@code missing_attachment}, {@code missing_attachments} - none of the named
 *   ids is fitted;</li>
 *   <li>{@code supports_attachment_tag_groups}, {@code has_attachment_group} - at least one of the named
 *   {@code attachment_tag_groups} is declared by a fitted attachment;</li>
 *   <li>{@code does_not_support_attachment_tag_groups}, {@code does_not_supports_attachment_tag_groups},
 *   {@code missing_attachment_group} - none of the named groups is fitted.</li>
 * </ul>
 *
 * <p>An object that declares none of these keys is {@link #NONE}: it carries no attachment restriction, and whatever
 * else it declares is read by the place's own grammar (a {@code when} object may therefore mix an attachment condition
 * with the words that place understands).</p>
 *
 * <p>Pure: no Minecraft type, no registry, no I/O.</p>
 *
 * @param requiredIds    attachment ids one of which must be fitted, empty for "no requirement"
 * @param excludedIds    attachment ids none of which may be fitted, empty for "nothing excluded"
 * @param requiredGroups tag groups one of which must be declared by a fitted attachment
 * @param excludedGroups tag groups none of which may be declared by a fitted attachment
 */
public record AttachmentCondition(Set<String> requiredIds, Set<String> excludedIds, Set<String> requiredGroups,
                                  Set<String> excludedGroups) {

    /** The condition that restricts nothing: what a {@code when} without attachment keys means. */
    public static final AttachmentCondition NONE =
            new AttachmentCondition(Set.of(), Set.of(), Set.of(), Set.of());

    private static final List<String> REQUIRES_IDS = List.of("supports_attachment", "supports_attachments",
            "has_attachment", "has_attachments");

    private static final List<String> EXCLUDES_IDS = List.of("does_not_support_attachment",
            "does_not_supports_attachment", "does_not_support_attachments", "does_not_supports_attachments",
            "missing_attachment", "missing_attachments");

    private static final List<String> REQUIRES_GROUPS = List.of("supports_attachment_tag_groups",
            "has_attachment_group");

    private static final List<String> EXCLUDES_GROUPS = List.of("does_not_supports_attachment_tag_groups",
            "does_not_support_attachment_tag_groups", "missing_attachment_group");

    public AttachmentCondition {
        requiredIds = requiredIds == null ? Set.of() : Set.copyOf(requiredIds);
        excludedIds = excludedIds == null ? Set.of() : Set.copyOf(excludedIds);
        requiredGroups = requiredGroups == null ? Set.of() : Set.copyOf(requiredGroups);
        excludedGroups = excludedGroups == null ? Set.of() : Set.copyOf(excludedGroups);
    }

    /**
     * Evaluates this condition against the attachments fitted right now.
     *
     * @param fitted the fitted attachments, may be {@code null} or {@link FittedAttachments#UNKNOWN}
     * @return {@link Boolean#TRUE}/{@link Boolean#FALSE}, or {@code null} when this condition restricts something and the
     *         fitted attachments were not supplied - which the caller reports as an unsupported condition rather than
     *         guessing
     */
    public Boolean evaluate(FittedAttachments fitted) {
        if (isNone()) {
            return Boolean.TRUE;
        }
        if (fitted == null || !fitted.known()) {
            return null;
        }
        return matches(fitted.idsOrEmpty(), fitted.groupsOrEmpty());
    }

    /**
     * @param key a {@code when} object key
     * @return whether the key is one of the attachment keys this condition reads
     */
    public static boolean isAttachmentKey(String key) {
        return key != null && (REQUIRES_IDS.contains(key) || EXCLUDES_IDS.contains(key)
                || REQUIRES_GROUPS.contains(key) || EXCLUDES_GROUPS.contains(key));
    }

    /** @return {@code true} when this condition restricts nothing. */
    public boolean isNone() {
        return requiredIds.isEmpty() && excludedIds.isEmpty() && requiredGroups.isEmpty() && excludedGroups.isEmpty();
    }

    /**
     * @param ids    the ids of the fitted attachments, may be {@code null}
     * @param groups the tag groups of the fitted attachments, may be {@code null}
     * @return whether every part of this condition holds for that configuration
     */
    public boolean matches(Set<String> ids, Set<String> groups) {
        return AttachmentIdCondition.anyFitted(requiredIds, ids)
                && AttachmentIdCondition.noneFitted(excludedIds, ids)
                && AttachmentTagGroupCondition.anyFitted(requiredGroups, groups)
                && AttachmentTagGroupCondition.noneFitted(excludedGroups, groups);
    }

    /**
     * Reads the attachment condition of one {@code when} value.
     *
     * <p>A {@code when} that is not an object (the string and array spellings) declares no attachment condition here: the
     * place's own grammar reads it exactly as it always did. An object contributes its attachment keys and leaves every
     * other key to that grammar.</p>
     *
     * @param when the authored {@code when} value, may be {@code null}
     * @param warn where a value that is not a usable identifier is reported, may be {@code null}
     * @return the condition, never {@code null}; {@link #NONE} when the value declares no attachment key
     */
    public static AttachmentCondition read(JsonElement when, java.util.function.Consumer<String> warn) {
        if (when == null || !when.isJsonObject()) {
            return NONE;
        }
        JsonObject object = when.getAsJsonObject();
        AttachmentCondition condition = new AttachmentCondition(
                ids(object, REQUIRES_IDS, warn), ids(object, EXCLUDES_IDS, warn),
                groups(object, REQUIRES_GROUPS), groups(object, EXCLUDES_GROUPS));
        return condition.isNone() ? NONE : condition;
    }

    private static Set<String> ids(JsonObject object, List<String> keys,
                                   java.util.function.Consumer<String> warn) {
        Set<String> ids = null;
        for (String key : keys) {
            JsonElement element = object.get(key);
            if (element == null || element.isJsonNull()) {
                continue;
            }
            if (warn != null) {
                for (String unusable : AttachmentIdCondition.unusable(element)) {
                    warn.accept("'when." + key + "' names '" + unusable + "', which is not an attachment id; expected"
                            + " 'namespace:path' such as 'arg_pack:extended_mag_1' (for tag groups use"
                            + " 'supports_attachment_tag_groups')");
                }
            }
            ids = union(ids, AttachmentIdCondition.read(element));
        }
        return ids == null ? Set.of() : ids;
    }

    private static Set<String> groups(JsonObject object, List<String> keys) {
        Set<String> groups = null;
        for (String key : keys) {
            JsonElement element = object.get(key);
            if (element == null || element.isJsonNull()) {
                continue;
            }
            groups = union(groups, AttachmentTagGroupCondition.read(element));
        }
        return groups == null ? Set.of() : groups;
    }

    private static Set<String> union(Set<String> current, Set<String> more) {
        if (more == null || more.isEmpty()) {
            return current;
        }
        if (current == null || current.isEmpty()) {
            return more;
        }
        java.util.Set<String> combined = new java.util.LinkedHashSet<>(current);
        combined.addAll(more);
        return Set.copyOf(combined);
    }
}
