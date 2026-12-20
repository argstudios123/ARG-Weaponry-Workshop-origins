package com.arg_studios.arg_weaponry.attachment.definition;

import com.arg_studios.arg_weaponry.attachment.AttachmentType;
import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategory;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeatures;
import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.attachment.group.AttachmentGroups;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Turns one attachment definition document into an {@link AttachmentDefinition}.
 *
 * <p>Same contract as {@code WeaponDefinitionParser}: every problem is reported through
 * {@link ValidationReport}, parsing continues where it can, and nothing is written back to the document.</p>
 *
 * <h2>Field names</h2>
 * <p>The creator-facing names are kept exactly as the shipped content and the design use them:</p>
 * <ul>
 *   <li>{@code attachment_name}, {@code attachment_id}, {@code type}, {@code attachment_category};</li>
 *   <li>{@code attachment_category_name} (a language key) and {@code attachment_category_icon} (a texture id), the two
 *   optional properties that give the category its label and its icon;</li>
 *   <li>{@code attachment_groups} (documented) and {@code attachment_tag_groups} (the shipped spelling) — both are
 *   read and merged;</li>
 *   <li>{@code advanced_features};</li>
 *   <li>{@code needs_connectors} — whether the attachment is mounted on a connector bone at all (optional, {@code true}
 *   when absent; the singular {@code needs_connector} is still read). An attachment that sets it to {@code false} has no
 *   geometry and lives only as a tree entry, which is what gives a host a virtual slot for its category;</li>
 *   <li>{@code attachment_Id} is accepted as an alias of {@code attachment_id} (the two spellings exist in the design
 *   and in content); when both are present the lower-case one wins and the duplicate is reported.</li>
 * </ul>
 *
 * <h2>Defaults</h2>
 * <p>{@code attachment_id} falls back to the file identity, {@code attachment_model} and {@code attachment_texture}
 * accept the weapon-style {@code display} alias and otherwise fall back to the definition's own relative path, and {@code attachment_category} falls back to the folder the
 * definition lives in ({@code attachments/<category>/…}). Every fallback is reported, so a default can never be
 * mistaken for something the creator wrote.</p>
 */
public final class AttachmentDefinitionParser {

    /** Whether the attachment is mounted on a connector bone; optional, defaults to {@code true}. */
    public static final String NEEDS_CONNECTORS = "needs_connectors";

    /** The earlier singular spelling of {@link #NEEDS_CONNECTORS}, still accepted and reported when used. */
    public static final String NEEDS_CONNECTOR_ALIAS = "needs_connector";

    /** Every top-level property this build recognises. */
    private static final Set<String> KNOWN_PROPERTIES = Set.of(
            "attachment_name", "attachment_id", "attachment_Id", "type", "attachment_category",
            "attachment_category_name", "attachment_category_icon",
            "attachment_groups", "attachment_tag_groups", "advanced_features", "attachment_description",
            "attachment_model", "attachment_texture", "attachment_icon", "supported_attachments",
            "supported_attachment_tag_groups",
            // Whether the attachment is mounted on a connector bone at all. Optional, and true when absent, so every
            // definition written before the flag existed keeps behaving exactly as it did.
            NEEDS_CONNECTORS, NEEDS_CONNECTOR_ALIAS,
            // The optional tooltip block. It is read by the attachment tooltip plan, not by this parser, but the block belongs
            // to the definition: recognising it here keeps a pack that declares one from being warned about its own key.
            "tooltip",
            // Weapon-style alias: one resource id that names both the model and the texture.
            "display", "attachment_display");

    /** Directory below {@code weapons_registry} the definitions live in, used for the folder convention. */
    private static final String ATTACHMENT_DIRECTORY = "attachments/";

    private final String packId;
    private final String sourceName;
    private final ResourceId fileIdentity;
    private final ValidationReport report;

    /**
     * @param packId       the content pack the definition came from
     * @param sourceName   the pack-relative path of the definition file
     * @param fileIdentity the identity derived from that path
     * @param report       the report to collect findings in
     */
    public AttachmentDefinitionParser(String packId, String sourceName, ResourceId fileIdentity,
                                      ValidationReport report) {
        this.packId = packId;
        this.sourceName = sourceName;
        this.fileIdentity = fileIdentity;
        this.report = report;
    }

    /**
     * @param document the definition document
     * @return the parsed definition, or {@code null} when a required property is missing or unusable
     */
    public AttachmentDefinition parse(JsonObject document) {
        if (document == null) {
            return null;
        }
        warnAboutUnknownProperties(document);

        String name = readName(document);
        if (name == null) {
            return null;
        }

        AttachmentType type = readType(document);
        if (type == null) {
            return null;
        }

        ResourceId id = readId(document);
        if (id == null) {
            return null;
        }

        AttachmentCategory category = readCategory(document);
        List<String> groups = readGroups(document);
        FeatureContext featureContext = new FeatureContext(packId, sourceName, "$", id.toString());
        List<AttachmentFeature> features = AttachmentFeatures.parseAll(arrayOf(document, "advanced_features"),
                featureContext, report, "advanced_features");

        // A definition may name its resources one by one ('attachment_model' / 'attachment_texture') or once, with the same
        // weapon-style 'display' id that points at 'models/<id>.json' and 'textures/<id>.png'. The single form is what the
        // shipped examples use, and without this alias such a definition fell back to its own file path, resolved no model,
        // exposed no connector - and disappeared from the customization screen with no explanation.
        ResourceId display = readDisplayResource(document);
        ResourceId model = resolveResource(document, "attachment_model", display, id);
        ResourceId texture = resolveResource(document, "attachment_texture", display, id);
        ResourceId icon = readOptionalResource(document, "attachment_icon");
        // The two optional properties that describe the category itself. They are content, like the name: the pack owns
        // both the language key and the PNG, so a category needs no entry anywhere in this build.
        String categoryNameKey = optionalString(document, "attachment_category_name");
        ResourceId categoryIcon = readOptionalResource(document, "attachment_category_icon");
        String description = optionalString(document, "attachment_description");
        Set<String> supportedAttachments = readResourceIds(document, "supported_attachments", "attachment id");
        List<String> supportedGroups = readGroups(document, "supported_attachment_tag_groups", null);
        boolean needsConnectors = readNeedsConnectors(document);

        return new AttachmentDefinition(fileIdentity, id, name, type, category, groups, needsConnectors, features, model,
                texture, description, icon, categoryNameKey, categoryIcon, supportedAttachments, supportedGroups,
                document);
    }

    /**
     * Reads {@code needs_connectors}: whether this attachment is mounted on a connector bone at all.
     *
     * <p>Optional, and {@code true} when absent - which is every definition written before the flag existed, so nothing
     * changes for them. A value that is not a boolean is reported against its own JSON pointer and falls back to
     * {@code true}: an unreadable flag must not silently turn an optic into an unmountable part.</p>
     *
     * <p>The singular {@code needs_connector} is accepted as the earlier spelling. When both are declared the plural one
     * wins, and exactly one warning per file is reported - however the alias was used - so the rename is visible without
     * flooding the report.</p>
     *
     * @param document the definition document
     * @return whether the attachment needs a connector of its own, {@code true} when it declares nothing usable
     */
    private boolean readNeedsConnectors(JsonObject document) {
        JsonElement primary = document.get(NEEDS_CONNECTORS);
        JsonElement alias = document.get(NEEDS_CONNECTOR_ALIAS);
        if (primary != null && alias != null) {
            report.warning(packId, sourceName, "$." + NEEDS_CONNECTOR_ALIAS, "'" + NEEDS_CONNECTORS + "' and '"
                    + NEEDS_CONNECTOR_ALIAS + "' are both declared; '" + NEEDS_CONNECTORS + "' is authoritative and '"
                    + NEEDS_CONNECTOR_ALIAS + "' is ignored");
        } else if (primary == null && alias != null) {
            report.warning(packId, sourceName, "$." + NEEDS_CONNECTOR_ALIAS, "The property '" + NEEDS_CONNECTOR_ALIAS
                    + "' was renamed to '" + NEEDS_CONNECTORS + "'; the old spelling is still read, and the new one wins"
                    + " when both are declared");
        }
        String key = primary != null ? NEEDS_CONNECTORS : NEEDS_CONNECTOR_ALIAS;
        JsonElement chosen = primary != null ? primary : alias;
        if (chosen == null) {
            return true;
        }
        if (!JsonValues.isBoolean(chosen)) {
            report.warning(packId, sourceName, "$." + key, "'" + key + "' must be true or false, but it is "
                    + JsonValues.describeType(chosen) + "; the attachment keeps needing a connector of its own");
            return true;
        }
        return chosen.getAsBoolean();
    }

    // --- properties ---

    private void warnAboutUnknownProperties(JsonObject document) {
        for (String key : document.keySet()) {
            if (!KNOWN_PROPERTIES.contains(key)) {
                report.warning(packId, sourceName, "$." + key, "The attachment definition does not know the property '"
                        + key + "' and ignores it");
            }
        }
    }

    private String readName(JsonObject document) {
        JsonElement element = document.get("attachment_name");
        if (!JsonValues.isString(element) || element.getAsString().isBlank()) {
            report.error(packId, sourceName, "$.attachment_name", "The attachment definition requires a non-empty"
                    + " 'attachment_name' string");
            return null;
        }
        return element.getAsString().trim();
    }

    private AttachmentType readType(JsonObject document) {
        JsonElement element = document.get("type");
        if (element == null) {
            return AttachmentType.ATTACHMENT;
        }
        if (!JsonValues.isString(element)) {
            report.error(packId, sourceName, "$.type", "The attachment 'type' must be a string, but it is "
                    + JsonValues.describeType(element));
            return null;
        }
        AttachmentType type = AttachmentType.lookup(element.getAsString());
        if (type == null) {
            report.error(packId, sourceName, "$.type", "The attachment type '" + element.getAsString()
                    + "' is not known to this build; known types are [Attachment]");
            return null;
        }
        return type;
    }

    private ResourceId readId(JsonObject document) {
        JsonElement primary = document.get("attachment_id");
        JsonElement alias = document.get("attachment_Id");
        JsonElement chosen = primary != null ? primary : alias;
        if (primary != null && alias != null && !primary.equals(alias)) {
            report.warning(packId, sourceName, "$.attachment_Id", "'attachment_id' and 'attachment_Id' are both"
                    + " declared and differ; 'attachment_id' is authoritative and '" + alias + "' is ignored");
        }
        if (chosen == null) {
            report.warning(packId, sourceName, "$", "The attachment declares no 'attachment_id'; the file identity '"
                    + fileIdentity + "' is used, which is stable but cannot be referenced from another pack");
            return fileIdentity;
        }
        if (!JsonValues.isString(chosen)) {
            report.error(packId, sourceName, "$.attachment_id", "The attachment id must be a string, but it is "
                    + JsonValues.describeType(chosen));
            return null;
        }
        ResourceId.Result parsed = ResourceId.tryParse(chosen.getAsString());
        if (!parsed.isValid()) {
            report.error(packId, sourceName, "$.attachment_id", "The attachment id '" + chosen.getAsString()
                    + "' is not usable: " + parsed.error());
            return null;
        }
        return parsed.id();
    }

    private AttachmentCategory readCategory(JsonObject document) {
        JsonElement element = document.get("attachment_category");
        if (element == null) {
            AttachmentCategory derived = derivedCategory();
            report.info(packId, sourceName, "$", "The attachment declares no 'attachment_category'; '"
                    + derived.id() + "' is used");
            return derived;
        }
        if (!JsonValues.isString(element)) {
            report.warning(packId, sourceName, "$.attachment_category", "The category must be a string, but it is "
                    + JsonValues.describeType(element) + "; '" + derivedCategory().id() + "' is used");
            return derivedCategory();
        }
        AttachmentCategory category = AttachmentCategory.tryParse(element.getAsString());
        if (category == null) {
            report.error(packId, sourceName, "$.attachment_category", "The category '" + element.getAsString()
                    + "' is not a usable identifier (expected [a-z0-9_.-]); it is replaced by '"
                    + derivedCategory().id() + "'");
            return derivedCategory();
        }
        return category;
    }

    /**
     * Derives the category from the folder the definition lives in: {@code attachments/<category>/<file>.json}.
     *
     * @return the derived category, or {@link AttachmentCategory#GENERAL} when the path does not follow the convention
     */
    private AttachmentCategory derivedCategory() {
        String path = fileIdentity.path();
        if (!path.startsWith(ATTACHMENT_DIRECTORY)) {
            return AttachmentCategory.GENERAL;
        }
        String remainder = path.substring(ATTACHMENT_DIRECTORY.length());
        int slash = remainder.indexOf('/');
        if (slash <= 0) {
            return AttachmentCategory.GENERAL;
        }
        AttachmentCategory category = AttachmentCategory.tryParse(remainder.substring(0, slash));
        return category == null ? AttachmentCategory.GENERAL : category;
    }

    private List<String> readGroups(JsonObject document) {
        return readGroups(document, "attachment_groups", "attachment_tag_groups");
    }

    /**
     * Reads two group arrays and merges them, so both the documented spelling and the shipped one work.
     *
     * @param document the definition
     * @param primary  the documented property
     * @param alias    the accepted alternative spelling, or {@code null}
     * @return the accepted groups, without duplicates
     */
    private List<String> readGroups(JsonObject document, String primary, String alias) {
        List<String> declared = new ArrayList<>();
        addStrings(document, primary, declared);
        if (alias != null && document.has(alias)) {
            addStrings(document, alias, declared);
        }
        List<String> rejected = new ArrayList<>();
        List<String> accepted = AttachmentGroups.parseAll(declared, rejected);
        for (String value : rejected) {
            report.warning(packId, sourceName, "$." + primary, "The attachment group '" + value
                    + "' is not a usable identifier (expected [a-z0-9_.:-]) and is ignored");
        }
        return accepted;
    }

    private void addStrings(JsonObject document, String property, List<String> target) {
        JsonArray array = arrayOf(document, property);
        if (array == null) {
            return;
        }
        for (JsonElement element : array) {
            if (JsonValues.isString(element)) {
                target.add(element.getAsString());
            } else {
                report.warning(packId, sourceName, "$." + property, "An entry of '" + property + "' is "
                        + JsonValues.describeType(element) + " instead of a string, and is ignored");
            }
        }
    }

    /**
     * Resolves a resource property, falling back to the definition's own relative path.
     *
     * <p>A creator that mirrors the definition layout under {@code models/} and {@code textures/} needs no property at
     * all; anything else declares {@code attachment_model} / {@code attachment_texture}.</p>
     *
     * @param document the definition
     * @param property the property to read
     * @param id       the attachment id, used for the message
     * @return the resource identifier, never {@code null}
     */
    private ResourceId resolveResource(JsonObject document, String property, ResourceId display, ResourceId id) {
        ResourceId declared = readOptionalResource(document, property);
        if (declared != null) {
            return declared;
        }
        if (display != null) {
            return display;
        }
        report.info(packId, sourceName, "$", "The attachment '" + id + "' declares no '" + property
                + "' and no 'display'; '" + fileIdentity.path() + "' is used (the definition's own relative path)");
        return new ResourceId(fileIdentity.namespace(), fileIdentity.path());
    }

    /**
     * @param document the definition
     * @return the {@code display} alias, or {@code null} when the definition does not use it
     */
    private ResourceId readDisplayResource(JsonObject document) {
        ResourceId display = readOptionalResource(document, "display");
        if (display != null) {
            return display;
        }
        return readOptionalResource(document, "attachment_display");
    }

    private ResourceId readOptionalResource(JsonObject document, String property) {
        JsonElement element = document.get(property);
        if (element == null) {
            return null;
        }
        if (!JsonValues.isString(element)) {
            report.warning(packId, sourceName, "$." + property, "The '" + property + "' must be a string, but it is "
                    + JsonValues.describeType(element) + "; it is ignored");
            return null;
        }
        ResourceId.Result parsed = ResourceId.tryParse(element.getAsString());
        if (!parsed.isValid()) {
            report.warning(packId, sourceName, "$." + property, "The '" + property + "' '"
                    + element.getAsString() + "' is not usable: " + parsed.error() + "; it is ignored");
            return null;
        }
        return parsed.id();
    }

    private Set<String> readResourceIds(JsonObject document, String property, String label) {
        List<String> raw = new ArrayList<>();
        addStrings(document, property, raw);
        Set<String> accepted = new LinkedHashSet<>();
        for (String value : raw) {
            ResourceId.Result parsed = ResourceId.tryParse(value);
            if (!parsed.isValid()) {
                report.warning(packId, sourceName, "$." + property, "The " + label + " '" + value
                        + "' is not usable: " + parsed.error() + "; it is ignored");
                continue;
            }
            accepted.add(parsed.id().asString());
        }
        return accepted;
    }

    private String optionalString(JsonObject document, String property) {
        JsonElement element = document.get(property);
        if (element == null) {
            return null;
        }
        if (!JsonValues.isString(element)) {
            report.warning(packId, sourceName, "$." + property, "The '" + property + "' must be a string, but it is "
                    + JsonValues.describeType(element) + "; it is ignored");
            return null;
        }
        String value = element.getAsString().trim();
        return value.isEmpty() ? null : value;
    }

    private JsonArray arrayOf(JsonObject document, String property) {
        JsonElement element = document.get(property);
        if (element == null) {
            return null;
        }
        if (!element.isJsonArray()) {
            report.warning(packId, sourceName, "$." + property, "The '" + property + "' must be an array, but it is "
                    + JsonValues.describeType(element) + "; it is ignored");
            return null;
        }
        return element.getAsJsonArray();
    }
}
