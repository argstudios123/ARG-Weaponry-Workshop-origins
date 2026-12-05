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
 * <h2>Default categories are defaults, not restrictions</h2>
 * <p>{@link #SCOPE}, {@link #MAGAZINE}, {@link #UNDERBARREL}, {@link #BARREL} and {@link #MUZZLE} exist so a creator does
 * not have to declare anything for the common cases, and so the screen can order them predictably. A definition may
 * declare any other identifier ({@code laser}, {@code thermal}, {@code tactical}, {@code launcher}, {@code charm},
 * {@code custom_optics}, …) and it is used exactly the same way; nothing in the subsystem enumerates categories.</p>
 *
 * @param id the category identifier as declared, for example {@code scope}
 */
public record AttachmentCategory(String id) implements Comparable<AttachmentCategory> {

    /**
     * Identifier shape shared with {@code ResourceId}: lower case, digits, {@code _ . -}, at most 64 characters.
     *
     * <p>Declared before the constants on purpose: static fields are initialised in textual order, and every constant
     * below runs this class's canonical constructor, which validates with this pattern.</p>
     */
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_.-]{1,64}");

    /** The category a definition falls back to when it declares none and no directory convention applies. */
    public static final AttachmentCategory GENERAL = new AttachmentCategory("general");

    /** The default optical category. */
    public static final AttachmentCategory SCOPE = new AttachmentCategory("scope");

    /** The default magazine category. */
    public static final AttachmentCategory MAGAZINE = new AttachmentCategory("magazine");

    /** The default underbarrel category. */
    public static final AttachmentCategory UNDERBARREL = new AttachmentCategory("underbarrel");

    /** The default barrel category. */
    public static final AttachmentCategory BARREL = new AttachmentCategory("barrel");

    /** The default muzzle category. */
    public static final AttachmentCategory MUZZLE = new AttachmentCategory("muzzle");

    /** The default categories, in the order the screen offers them before any custom category. */
    public static final java.util.List<AttachmentCategory> DEFAULTS =
            java.util.List.of(SCOPE, MAGAZINE, UNDERBARREL, BARREL, MUZZLE);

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

    /** @return whether this is one of the five identifiers the subsystem ships with. */
    public boolean isDefault() {
        return DEFAULTS.contains(this);
    }

    /** @return the position of this category in the screen's default ordering. */
    public int defaultOrder() {
        int index = DEFAULTS.indexOf(this);
        return index < 0 ? DEFAULTS.size() : index;
    }

    @Override
    public String toString() {
        return id;
    }

    @Override
    public int compareTo(AttachmentCategory other) {
        int byDefault = Integer.compare(defaultOrder(), other.defaultOrder());
        return byDefault != 0 ? byDefault : id.compareTo(other.id);
    }
}
