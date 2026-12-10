package com.arg_studios.arg_weaponry.attachment.category;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A logical attachment category.
 *
 * <p>A category is <em>not</em> a connector. It is the grouping a definition declares
 * ({@code attachment_category}) and that the customization screen shows; the physical mount point is a bone whose name
 * starts with {@code ac_}/{@code am_} (see {@code attachment.connector}). The two are related by one explicit,
 * documented rule - an attachment is offered on a connector when its category equals the connector's slot name, unless
 * the host explicitly allows it - which keeps custom categories possible without inventing a second naming scheme.</p>
 *
 * <h2>There are no built-in categories</h2>
 * <p>This build ships no list, no enum and no switch of categories: the categories a pack uses are exactly the
 * {@code attachment_category} strings its definitions declare ({@code scope}, {@code muzzle}, {@code grips},
 * {@code thermal}, {@code charm}, …). Everything a category displays - its name and its icon - is declared by the pack
 * itself (see {@link AttachmentCategoryCatalog}), so a new category is content, never a code change.</p>
 *
 * @param id the category identifier as declared, for example {@code scope}
 */
public record AttachmentCategory(String id) implements Comparable<AttachmentCategory> {

    /**
     * Identifier shape shared with {@code ResourceId}: lower case, digits, {@code _ . -}, at most 64 characters.
     *
     * <p>Declared before {@link #GENERAL} on purpose: static fields are initialised in textual order, and the constant
     * below runs this class's canonical constructor, which validates with this pattern.</p>
     */
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_.-]{1,64}");

    /** The category a definition falls back to when it declares none and no directory convention applies. */
    public static final AttachmentCategory GENERAL = new AttachmentCategory("general");

    public AttachmentCategory {
        if (id == null || !ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("Invalid attachment category '" + id
                    + "'; expected [a-z0-9_.-] with at most 64 characters");
        }
    }

    /**
     * Tolerant factory for content input.
     *
     * @param raw the declared value, may be {@code null}
     * @return the category, or {@code null} when the value is not a usable identifier
     */
    public static AttachmentCategory tryParse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalised = raw.trim().toLowerCase(Locale.ROOT);
        if (!ID_PATTERN.matcher(normalised).matches()) {
            return null;
        }
        return new AttachmentCategory(normalised);
    }

    @Override
    public String toString() {
        return id;
    }

    @Override
    public int compareTo(AttachmentCategory other) {
        return other == null ? -1 : id.compareTo(other.id);
    }
}
