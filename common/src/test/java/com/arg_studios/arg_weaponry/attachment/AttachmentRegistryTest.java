package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategory;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.arg_studios.arg_weaponry.pack.PackMetadata;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

/**
 * The registry: registration, lookups, duplicate ids and the category/group indexes.
 */
class AttachmentRegistryTest {

    private static final String NAMESPACE = "arg_pack";

    @Test
    void definitionsAreRegisteredAndLookupByCategoryAndByGroup() {
        AttachmentRegistry registry = registry(
                definition("dmr_scope", "scope", List.of("arg_scope_default")),
                definition("skeleton_grip", "underbarrel", List.of()));

        assertEquals(2, registry.size());
        assertTrue(registry.find("arg_pack:dmr_scope").isPresent());
        assertTrue(registry.find("arg_pack:missing").isEmpty());
        assertTrue(registry.find("not an id").isEmpty(), "a malformed lookup is empty, never an exception");

        assertEquals(1, registry.inCategory(new AttachmentCategory("scope")).size());
        assertEquals(1, registry.inGroup("arg_scope_default").size());
        assertEquals(List.of("arg_scope_default"), List.copyOf(registry.groups()));
        assertTrue(registry.packOf(new ResourceId(NAMESPACE, "dmr_scope")) != null, "the owning pack is kept");
    }

    @Test
    void aDuplicateIdKeepsTheFirstDefinitionAndReportsTheSecond() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition first = definition("dmr_scope", "scope", List.of(), "first");
        AttachmentDefinition second = definition("dmr_scope", "scope", List.of(), "second");

        AttachmentRegistry registry = AttachmentRegistry.of(List.of(
                new AttachmentLoadResult.LoadedAttachment(pack(), first),
                new AttachmentLoadResult.LoadedAttachment(pack(), second)), report);

        assertEquals(1, registry.size());
        assertEquals("first", registry.find("arg_pack:dmr_scope").orElseThrow().description());
        assertEquals(1, report.count(Severity.ERROR));
    }

    @Test
    void theCategoriesAreExactlyTheOnesTheDefinitionsDeclare() {
        AttachmentRegistry registry = registry(
                definition("thermal_scope", "thermal", List.of()),
                definition("dmr_scope", "scope", List.of()));

        assertEquals(2, registry.categories().size(), "there is no built-in category to merge in");
        assertTrue(registry.categories().contains("thermal"));
        assertTrue(registry.categories().contains("scope"));
        assertEquals(new AttachmentCategory("thermal"), registry.categories().all().get(0),
                "declaration order is kept, so the interface can offer them predictably");
    }

    @Test
    void anEmptyRegistryKnowsNoCategoryAtAll() {
        assertEquals(0, AttachmentRegistry.empty().categories().size());
        assertTrue(AttachmentRegistry.empty().isEmpty());
        assertTrue(AttachmentRegistry.empty().all().isEmpty());
    }

    @Test
    void theFileIdentityFollowsTheAttachmentsDirectoryConvention(@org.junit.jupiter.api.io.TempDir Path root)
            throws java.io.IOException {
        Path file = root.resolve("assets").resolve(NAMESPACE)
                .resolve("weapons_registry/attachments/scopes/skeleton_grip_tooltip.json");
        java.nio.file.Files.createDirectories(file.getParent());
        java.nio.file.Files.writeString(file, "{}");
        Path attachmentsRoot = root.resolve("assets").resolve(NAMESPACE).resolve("weapons_registry/attachments");

        ResourceId identity = com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader
                .identity(NAMESPACE, attachmentsRoot, file);

        assertEquals("arg_pack:attachments/scopes/dmr_default_scope_tooltip.json", identity.asString(),
                "the file identity mirrors the definition file, whatever the file is called");
    }

    // --- helpers ---

    static AttachmentRegistry registry(AttachmentDefinition... definitions) {
        ValidationReport report = new ValidationReport();
        return AttachmentRegistry.of(java.util.Arrays.stream(definitions)
                .map(definition -> new AttachmentLoadResult.LoadedAttachment(pack(), definition))
                .toList(), report);
    }

    static AttachmentDefinition definition(String id, String category, List<String> groups) {
        return definition(id, category, groups, null);
    }

    static AttachmentDefinition definition(String id, String category, List<String> groups, String description) {
        return definition(id, category, groups, description, null);
    }

    /**
     * @param id             the attachment id
     * @param category       its category
     * @param groups         its groups
     * @param needsConnectors the {@code needs_connectors} flag; {@code false} marks a connector-less attachment
     * @return a definition whose document declares that flag
     */
    static AttachmentDefinition definition(String id, String category, List<String> groups, boolean needsConnectors) {
        return definition(id, category, groups, null, "\"needs_connectors\": " + needsConnectors + ", ");
    }

    private static AttachmentDefinition definition(String id, String category, List<String> groups, String description,
                                                   String extraProperty) {
        String groupList = String.join(",", groups.stream().map(group -> "\"" + group + "\"").toList());
        String extra = extraProperty == null ? "" : extraProperty;
        String json = "{\"attachment_name\": \"" + id + "\", " + extra + "\"attachment_id\": \"arg_pack:" + id
                + "\", \"attachment_category\": \"" + category + "\", \"attachment_groups\": [" + groupList + "]"
                + (description == null ? "" : ", \"attachment_description\": \"" + description + "\"") + "}";
        try {
            return new AttachmentDefinitionParser(NAMESPACE, "attachments/x/" + id + ".json",
                    new ResourceId(NAMESPACE, "attachments/x/" + id),
                    new ValidationReport()).parse(JsoncReader.parse(json).getAsJsonObject());
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }

    static ContentPack pack() {
        return pack(Path.of("."));
    }

    static ContentPack pack(Path root) {
        return new ContentPack(NAMESPACE, ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, NAMESPACE, null, null), root, List.of(NAMESPACE));
    }
}
