package com.arg_studios.arg_weaponry.features.conditions;

import com.arg_studios.arg_weaponry.weapon.ResourceId;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The one implementation of "is an attachment with one of these <em>ids</em> fitted right now?".
 *
 * <p>The sibling of {@link AttachmentTagGroupCondition}: that class answers the same question about
 * {@code attachment_tag_groups}, this one about exact {@code namespace:path} attachment ids. Both are used by the
 * {@code sound} feature's {@code when} and by {@code model_part_visibility}, so the two features cannot disagree about
 * what "fitted" means.</p>
 *
 * <p>A value is read the same way everywhere: a single string or an array of strings, each normalized through
 * {@link ResourceId#tryParse(String)} to its canonical {@code namespace:path}. A value that is not a valid identifier is
 * kept as written rather than dropped, so it simply never matches a real attachment - the difference between "you wrote
 * a typo" and "nothing is fitted" stays visible instead of silently making the condition always true.</p>
 *
 * <p>Pure: no Minecraft type, no registry, no I/O.</p>
 */
public final class AttachmentIdCondition {

    private AttachmentIdCondition() {
    }

    /**
     * Reads the declared attachment-id list of one condition.
     *
     * @param element the authored value, may be {@code null}
     * @return the declared ids, without duplicates, in declaration order; empty when nothing usable is declared
     */
    public static Set<String> read(com.google.gson.JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return Set.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        if (com.arg_studios.arg_weaponry.json.JsonValues.isString(element)) {
            add(ids, element.getAsString());
        } else if (element.isJsonArray()) {
            for (com.google.gson.JsonElement entry : element.getAsJsonArray()) {
                if (com.arg_studios.arg_weaponry.json.JsonValues.isString(entry)) {
                    add(ids, entry.getAsString());
                }
            }
        }
        return ids.isEmpty() ? Set.of() : Set.copyOf(ids);
    }

    /**
     * @param element the authored value, may be {@code null}
     * @return the declared values that are <em>not</em> a valid {@code namespace:path} identifier, in declaration order;
     *         empty when every value is a usable id
     */
    public static Set<String> unusable(com.google.gson.JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return Set.of();
        }
        Set<String> rejected = new LinkedHashSet<>();
        if (com.arg_studios.arg_weaponry.json.JsonValues.isString(element)) {
            if (!ResourceId.tryParse(element.getAsString().trim()).isValid()) {
                rejected.add(element.getAsString().trim());
            }
        } else if (element.isJsonArray()) {
            for (com.google.gson.JsonElement entry : element.getAsJsonArray()) {
                if (com.arg_studios.arg_weaponry.json.JsonValues.isString(entry)
                        && !ResourceId.tryParse(entry.getAsString().trim()).isValid()) {
                    rejected.add(entry.getAsString().trim());
                }
            }
        }
        return rejected.isEmpty() ? Set.of() : Set.copyOf(rejected);
    }

    private static void add(Set<String> ids, String raw) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        String trimmed = raw.trim();
        ResourceId.Result parsed = ResourceId.tryParse(trimmed);
        ids.add(parsed.isValid() ? parsed.id().asString() : trimmed);
    }

    /**
     * The ids of the attachments installed in one tree, as canonical {@code namespace:path} strings.
     *
     * <p>This is the "fitted" side of every id comparison: the exact attachments fitted to the weapon, at every nesting
     * depth, in installation order.</p>
     *
     * @param tree the installed tree, may be {@code null}
     * @return the ids of the installed attachments; empty when nothing is installed
     */
    public static Set<String> idsOf(com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree tree) {
        if (tree == null || tree.isEmpty()) {
            return Set.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        for (com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall install : tree.installs()) {
            ids.add(install.attachmentId().asString());
        }
        return ids.isEmpty() ? Set.of() : Set.copyOf(ids);
    }

    /**
     * @param requiredIds the ids the condition requires, may be {@code null} or empty
     * @param fittedIds   the ids of the fitted attachments, may be {@code null}
     * @return whether at least one required id is fitted; an empty requirement always holds
     */
    public static boolean anyFitted(Set<String> requiredIds, Set<String> fittedIds) {
        if (requiredIds == null || requiredIds.isEmpty()) {
            return true;
        }
        if (fittedIds == null || fittedIds.isEmpty()) {
            return false;
        }
        for (String id : requiredIds) {
            if (fittedIds.contains(id)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param excludedIds the ids the condition forbids, may be {@code null} or empty
     * @param fittedIds   the ids of the fitted attachments, may be {@code null}
     * @return whether none of the forbidden ids is fitted; an empty requirement always holds
     */
    public static boolean noneFitted(Set<String> excludedIds, Set<String> fittedIds) {
        if (excludedIds == null || excludedIds.isEmpty()) {
            return true;
        }
        if (fittedIds == null || fittedIds.isEmpty()) {
            return true;
        }
        for (String id : excludedIds) {
            if (fittedIds.contains(id)) {
                return false;
            }
        }
        return true;
    }
}
