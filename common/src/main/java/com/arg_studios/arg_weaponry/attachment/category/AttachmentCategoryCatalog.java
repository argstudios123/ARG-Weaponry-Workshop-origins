package com.arg_studios.arg_weaponry.attachment.category;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What a content pack declares <em>about</em> its categories: the display name and the icon of each one.
 *
 * <h2>Every category is declared by the pack, not by this mod</h2>
 * <p>A category is nothing but the {@code attachment_category} string of a definition. Its name and its icon are two
 * optional properties of that definition:</p>
 * <pre>
 * "attachment_category":      "grips",
 * "attachment_category_name": "arg_pack.category.grips.name",                              // a language key
 * "attachment_category_icon": "arg_pack:textures/gui/attachments/category_icons/grip.png"  // a texture id
 * </pre>
 *
 * <p>The catalog is built once per content generation from the definitions themselves, so no list of categories exists
 * anywhere in this build. Per category the <em>first</em> definition that declares a name (and the first that declares
 * an icon) wins; a later definition declaring a different value is reported once, per category, and then ignored - so a
 * pack cannot end up with an interface whose labels depend on file order.</p>
 *
 * <h2>Fallbacks</h2>
 * <p>Every value is optional. A category with no declared name shows its raw identifier, a declared key the language has
 * no entry for is shown exactly as written, and a category with no (or an unreadable) icon simply draws no icon. Those
 * rules live in {@link #label(String, Function)} and in the client icon resolver, so nothing has to guess.</p>
 *
 * <p>Immutable and cheap to rebuild: a resource reload replaces the whole instance together with the registry.</p>
 */
public final class AttachmentCategoryCatalog {

    private static final AttachmentCategoryCatalog EMPTY = new AttachmentCategoryCatalog(Map.of());

    /**
     * What one category declares.
     *
     * @param nameKey the language key of its name, or {@code null} when no definition declared one
     * @param icon    the texture id of its icon, or {@code null} when no definition declared one
     * @param pack    the pack the icon has to be read from, or {@code null} when there is no icon
     */
    public record Entry(String nameKey, ResourceId icon, ContentPack pack) {

        public Entry {
            nameKey = nameKey == null || nameKey.isBlank() ? null : nameKey.trim();
        }

        /** @return whether this category declared neither a name nor an icon. */
        public boolean isEmpty() {
            return nameKey == null && icon == null;
        }
    }

    private final Map<String, Entry> byCategory;

    private AttachmentCategoryCatalog(Map<String, Entry> byCategory) {
        this.byCategory = Map.copyOf(byCategory);
    }

    /** @return a catalog that declares nothing, used before the first load and by tests. */
    public static AttachmentCategoryCatalog empty() {
        return EMPTY;
    }

    /**
     * Builds the catalog of one content generation.
     *
     * @param loaded the accepted definitions together with their packs, in load order
     * @param report the report that receives conflicting declarations, may be {@code null}
     * @return the catalog, never {@code null}
     */
    public static AttachmentCategoryCatalog of(List<AttachmentLoadResult.LoadedAttachment> loaded,
                                               ValidationReport report) {
        if (loaded == null || loaded.isEmpty()) {
            return EMPTY;
        }
        Map<String, Builder> building = new LinkedHashMap<>();
        Set<String> warned = new HashSet<>();
        for (AttachmentLoadResult.LoadedAttachment entry : loaded) {
            AttachmentDefinition definition = entry.definition();
            AttachmentCategory category = definition.category();
            if (category == null) {
                continue;
            }
            Builder builder = building.computeIfAbsent(category.id(), id -> new Builder());
            String source = definition.fileIdentity() == null ? null : definition.fileIdentity().path();
            List<String> conflicts = builder.declare(definition, entry.pack(), source);
            if (!conflicts.isEmpty() && warned.add(category.id()) && report != null) {
                report.warning(builder.firstPack, builder.declaredBy, "$.attachment_category",
                        "The category '" + category.id() + "' is declared with another "
                                + String.join(" and ", conflicts) + " by '" + source + "'; the first declaration ('"
                                + builder.declaredBy + "') wins and the other is ignored");
            }
        }
        Map<String, Entry> entries = new LinkedHashMap<>();
        building.forEach((category, builder) -> {
            if (!builder.isEmpty()) {
                entries.put(category, builder.build());
            }
        });
        return entries.isEmpty() ? EMPTY : new AttachmentCategoryCatalog(entries);
    }

    /**
     * @param categoryId a category identifier, may be {@code null}
     * @return what the pack declared for it, or {@code null} when it declared nothing
     */
    public Entry find(String categoryId) {
        return categoryId == null ? null : byCategory.get(categoryId);
    }

    /**
     * @param categoryId a category identifier, may be {@code null}
     * @return the declared name key, or {@code null} when the category declares none
     */
    public String nameKey(String categoryId) {
        Entry entry = find(categoryId);
        return entry == null ? null : entry.nameKey();
    }

    /**
     * @param categoryId a category identifier, may be {@code null}
     * @return the declared icon texture id, or {@code null} when the category declares none
     */
    public ResourceId icon(String categoryId) {
        Entry entry = find(categoryId);
        return entry == null ? null : entry.icon();
    }

    /**
     * The name a category is shown with.
     *
     * <p>The rule is the documented one and nothing else: the declared key translated, else the declared key exactly as
     * written, else the raw category identifier. A category never shows an empty label.</p>
     *
     * @param categoryId   a category identifier, may be {@code null}
     * @param translations resolves a language key, returning {@code null} when the language has no entry for it
     * @return the label, or an empty string when there is no category at all
     */
    public String label(String categoryId, Function<String, String> translations) {
        if (categoryId == null || categoryId.isBlank()) {
            return "";
        }
        String key = nameKey(categoryId);
        if (key == null) {
            return categoryId;
        }
        String translated = translations == null ? null : translations.apply(key);
        return translated == null || translated.isBlank() ? key : translated;
    }

    /** @return whether no category declared a name or an icon. */
    public boolean isEmpty() {
        return byCategory.isEmpty();
    }

    /** @return how many categories declared something. */
    public int size() {
        return byCategory.size();
    }

    /** @return the declared categories, in the order they were first loaded. */
    public Set<String> categories() {
        return byCategory.keySet();
    }

    /** Accumulates the declarations of one category, keeping the first of each value. */
    private static final class Builder {

        private String nameKey;
        private ResourceId icon;
        private ContentPack iconPack;
        private String declaredBy;
        private String firstPack;

        /**
         * Records what one definition declares for this category.
         *
         * @param definition one definition of this category
         * @param pack       the pack that supplied it
         * @param source     the pack-relative path of the definition, for diagnostics
         * @return the readable names of the values this definition declared differently, empty when it agreed
         */
        List<String> declare(AttachmentDefinition definition, ContentPack pack, String source) {
            List<String> conflicts = new ArrayList<>(2);
            String declaredName = definition.categoryNameKey();
            if (declaredName != null && !declaredName.isBlank()) {
                if (nameKey == null) {
                    nameKey = declaredName.trim();
                    declaredBy = source;
                    firstPack = pack == null ? null : pack.id();
                } else if (!nameKey.equals(declaredName.trim())) {
                    conflicts.add("name ('" + declaredName.trim() + "' instead of '" + nameKey + "')");
                }
            }
            ResourceId declaredIcon = definition.categoryIcon();
            if (declaredIcon != null) {
                if (icon == null) {
                    icon = declaredIcon;
                    iconPack = pack;
                    if (declaredBy == null) {
                        declaredBy = source;
                        firstPack = pack == null ? null : pack.id();
                    }
                } else if (!icon.asString().equals(declaredIcon.asString())) {
                    conflicts.add("icon ('" + declaredIcon.asString() + "' instead of '" + icon.asString() + "')");
                }
            }
            return conflicts;
        }

        boolean isEmpty() {
            return nameKey == null && icon == null;
        }

        Entry build() {
            return new Entry(nameKey, icon, icon == null ? null : iconPack);
        }
    }
}
