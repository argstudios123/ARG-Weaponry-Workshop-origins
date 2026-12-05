package com.arg_studios.arg_weaponry.attachment.group;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Attachment group identifiers and the rules for comparing them.
 *
 * <p>A group is the reusable way a creator says "these attachments belong together": the scope definition declares
 * {@code arg_scope_default} and the weapon declares {@code supported_attachment_tag_groups: ["arg_scope_default"]}, which
 * is what makes the scope compatible with that weapon. Groups are plain strings with a validated shape - there is no
 * global registry and no enum, so a pack can invent any group it likes.</p>
 *
 * <p>Two spellings exist in content: {@code attachment_groups} (what this subsystem documents) and
 * {@code attachment_tag_groups} (what the shipped scope definition uses). Both are read and merged by the parser; the
 * comparison itself is always case sensitive, exactly like every other identifier in the project.</p>
 */
public final class AttachmentGroups {

    /** Group shape: lower case, digits, {@code _ . - :}, at most 128 characters. */
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_.:-]{1,128}");

    private AttachmentGroups() {
    }

    /**
     * @param raw a declared group identifier, may be {@code null}
     * @return the trimmed identifier, or {@code null} when it is not usable
     */
    public static String tryParse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        return ID_PATTERN.matcher(trimmed).matches() ? trimmed : null;
    }

    /**
     * @param ids   a collection of declared identifiers, may be {@code null}
     * @param skip  receives every value that had to be rejected because of its shape
     * @return the accepted identifiers, without duplicates, in declaration order
     */
    public static List<String> parseAll(Collection<String> ids, Collection<String> skip) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<String> accepted = new LinkedHashSet<>();
        List<String> rejected = new ArrayList<>();
        for (String raw : ids) {
            String group = tryParse(raw);
            if (group == null) {
                rejected.add(raw == null ? "null" : raw);
            } else {
                accepted.add(group);
            }
        }
        if (skip != null) {
            skip.addAll(rejected);
        }
        return List.copyOf(accepted);
    }

    /**
     * @param declared the groups an attachment declares
     * @param wanted   the groups a host accepts
     * @return whether the two sets intersect; {@code false} when either side is empty
     */
    public static boolean intersects(Collection<String> declared, Collection<String> wanted) {
        if (declared == null || wanted == null || declared.isEmpty() || wanted.isEmpty()) {
            return false;
        }
        for (String group : declared) {
            if (wanted.contains(group)) {
                return true;
            }
        }
        return false;
    }
}
