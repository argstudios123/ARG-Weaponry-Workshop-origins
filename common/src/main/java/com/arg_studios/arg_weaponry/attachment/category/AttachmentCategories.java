package com.arg_studios.arg_weaponry.attachment.category;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The set of categories a content-pack generation actually uses.
 *
 * <p>It is built from the loaded definitions: the five {@linkplain AttachmentCategory#DEFAULTS defaults} first, then
 * every custom category in the order the definitions declare them. Nothing is registered globally and nothing is
 * limited to the defaults, so a pack that introduces {@code thermal} or {@code charm} simply appears here.</p>
 *
 * <p>Immutable and cheap to rebuild: a resource reload replaces the whole instance together with the registry.</p>
 */
public final class AttachmentCategories {

    private final List<AttachmentCategory> ordered;

    private AttachmentCategories(List<AttachmentCategory> ordered) {
        this.ordered = List.copyOf(ordered);
    }

    /** @return a catalog that only contains the five defaults. */
    public static AttachmentCategories defaults() {
        return new AttachmentCategories(AttachmentCategory.DEFAULTS);
    }

    /**
     * Builds the catalog of one content generation.
     *
     * @param declared the categories the definitions declared, in load order
     * @return the defaults followed by every custom category, without duplicates
     */
    public static AttachmentCategories of(Collection<AttachmentCategory> declared) {
        Set<AttachmentCategory> merged = new LinkedHashSet<>(AttachmentCategory.DEFAULTS);
        if (declared != null) {
            for (AttachmentCategory category : declared) {
                if (category != null) {
                    merged.add(category);
                }
            }
        }
        List<AttachmentCategory> ordered = new ArrayList<>(merged);
        ordered.sort(null);
        return new AttachmentCategories(ordered);
    }

    /** @return every known category, defaults first, in display order. */
    public List<AttachmentCategory> all() {
        return ordered;
    }

    /**
     * @param id a category identifier
     * @return whether this generation knows the category (including the defaults)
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
