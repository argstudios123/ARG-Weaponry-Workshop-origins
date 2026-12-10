package com.arg_studios.arg_weaponry.attachment.category;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The set of categories a content-pack generation actually uses.
 *
 * <p>It is built from the loaded definitions alone: every category in the order the definitions declare it, and nothing
 * else. There is no built-in list to merge in, so a pack that ships {@code scope} and {@code thermal} knows exactly
 * those two - and a pack that ships nothing knows none.</p>
 *
 * <p>Immutable and cheap to rebuild: a resource reload replaces the whole instance together with the registry.</p>
 */
public final class AttachmentCategories {

    private static final AttachmentCategories EMPTY = new AttachmentCategories(List.of());

    private final List<AttachmentCategory> ordered;

    private AttachmentCategories(List<AttachmentCategory> ordered) {
        this.ordered = List.copyOf(ordered);
    }

    /** @return a catalog that contains no category at all. */
    public static AttachmentCategories empty() {
        return EMPTY;
    }

    /**
     * Builds the catalog of one content generation.
     *
     * @param declared the categories the definitions declared, in load order
     * @return every declared category, in declaration order, without duplicates
     */
    public static AttachmentCategories of(Collection<AttachmentCategory> declared) {
        Set<AttachmentCategory> merged = new LinkedHashSet<>();
        if (declared != null) {
            for (AttachmentCategory category : declared) {
                if (category != null) {
                    merged.add(category);
                }
            }
        }
        return merged.isEmpty() ? EMPTY : new AttachmentCategories(new ArrayList<>(merged));
    }

    /** @return every known category, in declaration order. */
    public List<AttachmentCategory> all() {
        return ordered;
    }

    /**
     * @param id a category identifier
     * @return whether this generation declares the category
     */
    public boolean contains(String id) {
        AttachmentCategory category = AttachmentCategory.tryParse(id);
        return category != null && ordered.contains(category);
    }

    /** @return how many categories are known. */
    public int size() {
        return ordered.size();
    }
}
