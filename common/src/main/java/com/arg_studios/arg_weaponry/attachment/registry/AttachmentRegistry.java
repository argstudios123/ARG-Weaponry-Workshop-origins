package com.arg_studios.arg_weaponry.attachment.registry;

import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategories;
import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategory;
import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategoryCatalog;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The immutable set of attachment definitions of one content-pack generation.
 *
 * <p>Built once per load and replaced as a whole on a reload, so a reader always sees a consistent snapshot and no
 * lookup has to be synchronized. Lookups are map lookups by {@link ResourceId}; the category and group indexes are
 * precomputed so the customization screen never walks the whole registry per frame.</p>
 *
 * <h2>Duplicate ids</h2>
 * <p>The <em>first</em> definition that claims an id wins and every later claim is rejected with an error that names
 * both files. That is the same policy the weapon loader applies to duplicate identities, and it means a broken pack
 * can never silently replace another pack's attachment.</p>
 */
public final class AttachmentRegistry {

    private static final AttachmentRegistry EMPTY =
            new AttachmentRegistry(List.of(), Map.of(), Map.of(), Map.of(), AttachmentCategories.empty(),
                    AttachmentCategoryCatalog.empty());

    private final List<AttachmentDefinition> all;
    private final Map<ResourceId, AttachmentDefinition> byId;
    private final Map<ResourceId, ContentPack> packs;
    private final Map<String, List<AttachmentDefinition>> byGroup;
    private final AttachmentCategories categories;
    private final AttachmentCategoryCatalog categoryCatalog;

    private AttachmentRegistry(List<AttachmentDefinition> all, Map<ResourceId, AttachmentDefinition> byId,
                               Map<ResourceId, ContentPack> packs, Map<String, List<AttachmentDefinition>> byGroup,
                               AttachmentCategories categories, AttachmentCategoryCatalog categoryCatalog) {
        this.all = List.copyOf(all);
        this.byId = Map.copyOf(byId);
        this.packs = Map.copyOf(packs);
        Map<String, List<AttachmentDefinition>> groups = new LinkedHashMap<>();
        byGroup.forEach((group, definitions) -> groups.put(group, List.copyOf(definitions)));
        this.byGroup = Map.copyOf(groups);
        this.categories = categories;
        this.categoryCatalog = categoryCatalog;
    }

    /** @return a registry with no definitions and no categories. */
    public static AttachmentRegistry empty() {
        return EMPTY;
    }

    /**
     * Builds the registry of one content generation.
     *
     * @param loaded the accepted definitions together with their packs, in load order
     * @param report the report that receives duplicate-id findings, may be {@code null}
     * @return the registry, never {@code null}
     */
    public static AttachmentRegistry of(List<AttachmentLoadResult.LoadedAttachment> loaded, ValidationReport report) {
        if (loaded == null || loaded.isEmpty()) {
            return EMPTY;
        }
        Map<ResourceId, AttachmentDefinition> byId = new LinkedHashMap<>();
        Map<ResourceId, ContentPack> packs = new LinkedHashMap<>();
        Map<String, List<AttachmentDefinition>> byGroup = new LinkedHashMap<>();
        List<AttachmentDefinition> accepted = new ArrayList<>(loaded.size());
        List<AttachmentLoadResult.LoadedAttachment> acceptedEntries = new ArrayList<>(loaded.size());
        List<AttachmentCategory> categories = new ArrayList<>();

        for (AttachmentLoadResult.LoadedAttachment entry : loaded) {
            AttachmentDefinition definition = entry.definition();
            AttachmentDefinition previous = byId.get(definition.id());
            if (previous != null) {
                if (report != null) {
                    report.error(definition.fileIdentity().namespace(), definition.fileIdentity().path(), "$",
                            "Duplicate attachment id '" + definition.idString() + "'; it is already provided by '"
                                    + previous.fileIdentity() + "', so '" + definition.fileIdentity()
                                    + "' is ignored");
                }
                continue;
            }
            byId.put(definition.id(), definition);
            packs.put(definition.id(), entry.pack());
            accepted.add(definition);
            acceptedEntries.add(entry);
            categories.add(definition.category());
            for (String group : definition.groups()) {
                byGroup.computeIfAbsent(group, key -> new ArrayList<>()).add(definition);
            }
        }

        return new AttachmentRegistry(accepted, byId, packs, byGroup, AttachmentCategories.of(categories),
                AttachmentCategoryCatalog.of(acceptedEntries, report));
    }


    /** @return every definition, in load order. */
    public List<AttachmentDefinition> all() {
        return all;
    }

    /**
     * @param id an attachment id
     * @return the definition, or empty when no pack provides it
     */
    public Optional<AttachmentDefinition> find(ResourceId id) {
        return id == null ? Optional.empty() : Optional.ofNullable(byId.get(id));
    }

    /**
     * Tolerant lookup by the written form.
     *
     * @param id a {@code namespace:path} string, may be {@code null}
     * @return the definition, or empty when the value is malformed or unknown
     */
    public Optional<AttachmentDefinition> find(String id) {
        ResourceId.Result parsed = ResourceId.tryParse(id);
        return parsed.isValid() ? find(parsed.id()) : Optional.empty();
    }

    /**
     * @param id an attachment id
     * @return the content pack that supplied it, or {@code null} when the id is unknown
     */
    public ContentPack packOf(ResourceId id) {
        return id == null ? null : packs.get(id);
    }

    /**
     * @param group an attachment group
     * @return every definition that declares the group, in load order
     */
    public List<AttachmentDefinition> inGroup(String group) {
        if (group == null) {
            return List.of();
        }
        return byGroup.getOrDefault(group, List.of());
    }

    /**
     * @param category a category
     * @return every definition of that category, in load order
     */
    public List<AttachmentDefinition> inCategory(AttachmentCategory category) {
        if (category == null) {
            return List.of();
        }
        List<AttachmentDefinition> matching = new ArrayList<>();
        for (AttachmentDefinition definition : all) {
            if (definition.category().equals(category)) {
                matching.add(definition);
            }
        }
        return List.copyOf(matching);
    }

    /** @return the categories of this generation, in declaration order. */
    public AttachmentCategories categories() {
        return categories;
    }

    /**
     * @return what the packs declared about their categories: the name key and the icon of each, as the first definition
     *         of the category declared them; never {@code null}
     */
    public AttachmentCategoryCatalog categoryCatalog() {
        return categoryCatalog;
    }

    /** @return every group any definition declares. */
    public Set<String> groups() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(byGroup.keySet()));
    }

    /** @return how many definitions are registered. */
    public int size() {
        return all.size();
    }

    /** @return whether the registry is empty. */
    public boolean isEmpty() {
        return all.isEmpty();
    }
}
