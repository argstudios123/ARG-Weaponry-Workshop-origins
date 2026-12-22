package com.arg_studios.arg_weaponry.features.conditions;

import com.arg_studios.arg_weaponry.attachment.group.AttachmentGroups;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.google.gson.JsonElement;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The one implementation of "is an attachment that declares one of these tag groups fitted right now?".
 *
 * <p>Two advanced features ask this question with the same authored shape - a string or an array of strings naming
 * {@code attachment_tag_groups} values - and they must never disagree about it:</p>
 * <ul>
 *   <li>the {@code sound} feature, on a weapon or on an attachment, for {@code when.supports_attachment_tag_groups} and
 *       its inverse {@code when.does_not_supports_attachment_tag_groups} (also spelled
 *       {@code does_not_support_attachment_tag_groups});</li>
 *   <li>the {@code model_part_visibility} feature, for the same two conditions.</li>
 * </ul>
 *
 * <p>The question is always about what is <strong>fitted</strong> - the groups the installed attachments declare - not
 * about the groups a host would accept: a weapon "supports" a muzzle device before one is fitted, and a condition that
 * asked about that would be true permanently.</p>
 *
 * <h2>Why this class exists</h2>
 * <p>The reading and the comparison used to live inside the sound feature's own rules. They were moved here unchanged so
 * the visibility feature can reuse them instead of growing a second, subtly different copy; the sound rules now call this
 * class and their results are byte-for-byte what they were. Nothing here throws, and an unusable group identifier is
 * dropped exactly as before - which means a condition whose every group is unusable matches nothing.</p>
 *
 * <p>Pure: no Minecraft type, no registry, no I/O.</p>
 */
public final class AttachmentTagGroupCondition {

    private AttachmentTagGroupCondition() {
    }

    /**
     * Reads the declared group list of one condition.
     *
     * <p>A bare string is one group, an array is several, and anything else - or a missing element - declares none.
     * Every identifier is normalized through {@link AttachmentGroups#tryParse(String)}; a value whose shape is not a
     * group identifier is dropped.</p>
     *
     * @param element the authored value, may be {@code null}
     * @return the declared groups, without duplicates, in declaration order; empty when nothing usable is declared
     */
    public static Set<String> read(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return Set.of();
        }
        Set<String> groups = new LinkedHashSet<>();
        if (JsonValues.isString(element)) {
            String group = AttachmentGroups.tryParse(element.getAsString());
            if (group != null) {
                groups.add(group);
            }
        } else if (element.isJsonArray()) {
            for (JsonElement entry : element.getAsJsonArray()) {
                if (JsonValues.isString(entry)) {
                    String group = AttachmentGroups.tryParse(entry.getAsString());
                    if (group != null) {
                        groups.add(group);
                    }
                }
            }
        }
        return groups.isEmpty() ? Set.of() : Set.copyOf(groups);
    }

    /**
     * @param requiredGroups the groups the condition requires, may be {@code null} or empty
     * @param fittedGroups   the groups the fitted attachments declare, may be {@code null}
     * @return whether at least one required group is fitted; an empty requirement always holds
     */
    public static boolean anyFitted(Set<String> requiredGroups, Set<String> fittedGroups) {
        return requiredGroups == null || requiredGroups.isEmpty()
                || AttachmentGroups.intersects(requiredGroups, fittedGroups);
    }

    /**
     * @param excludedGroups the groups the condition forbids, may be {@code null} or empty
     * @param fittedGroups   the groups the fitted attachments declare, may be {@code null}
     * @return whether none of the forbidden groups is fitted; an empty requirement always holds
     */
    public static boolean noneFitted(Set<String> excludedGroups, Set<String> fittedGroups) {
        return !AttachmentGroups.intersects(excludedGroups, fittedGroups);
    }

    /**
     * @param requiredGroups the groups a condition requires, may be {@code null} or empty
     * @return whether the condition declares no group at all, i.e. it cannot restrict anything
     */
    public static boolean isUnrestricted(Set<String> requiredGroups) {
        return requiredGroups == null || requiredGroups.isEmpty();
    }
}
