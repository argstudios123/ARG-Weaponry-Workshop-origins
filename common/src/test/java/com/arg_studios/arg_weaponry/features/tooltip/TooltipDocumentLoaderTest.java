package com.arg_studios.arg_weaponry.features.tooltip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.core.PackDiagnostic;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Plan;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponType;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * The {@code "tooltip"} reference: a weapon or attachment may keep its tooltip block in a document of its own below the
 * pack's {@code tooltips/} directory instead of writing it inline.
 *
 * <p>The reference is resolved the way a {@code display} reference is, so the namespace must be one the pack provides and
 * the path is relative to {@code tooltips/}, subfolders included. What is loaded is exactly the array an inline block would
 * have been, which is what makes the plan of a referenced tooltip identical to the plan of the same block written inline.</p>
 */
class TooltipDocumentLoaderTest {

    /** Pretends every translation key exists. */
    private static final Predicate<String> ALL_TRANSLATED = key -> true;

    /** The namespace the fixtures provide, which is also their pack identity. */
    private static final String NAMESPACE = "arg_pack";

    /** The definition that writes the reference, as it appears in diagnostics. */
    private static final String REFERRER = "assets/arg_pack/weapons_registry/weapons/test_rifle.json";

    /** The tooltip block both the inline and the referenced fixtures carry. */
    private static final String BLOCK = """
            [{"title": "arg_pack:test_rifle.tooltip.title", "title_color": "#FFFFFF"},
             {"damage": true, "bar_max": 10},
             {"description": true, "text": "arg_pack:test_rifle.tooltip.desc"}]
            """;

    @Test
    void aWeaponTooltipIsLoadedFromASubfolderOfTheTooltipsDirectory(@TempDir Path root) throws Exception {
        write(root, "assets/arg_pack/tooltips/weapons/deep/nested/test_rifle_tooltip.json", """
                {
                  "name": "test_rifle_tooltip",   // informational only, never resolved
                  "tooltip": [
                    {"title": "arg_pack:test_rifle.tooltip.title"},
                    {"damage": true, "bar_max": 10},
                    {"description": true, "text": "arg_pack:test_rifle.tooltip.desc"}
                  ]
                }
                """);
        JsonObject document = json(weaponText("\"arg_pack:weapons/deep/nested/test_rifle_tooltip\""));
        ValidationReport report = new ValidationReport();

        assertTrue(TooltipDocumentLoader.resolveInto(pack(root), document, REFERRER, report),
                "the path below 'tooltips/' is resolved, subfolders included");
        assertTrue(document.get("tooltip").isJsonArray(), "the reference was replaced by the block it names");
        GunTooltip config = GunTooltip.parse(document);
        assertNotNull(config, "the unchanged parser reads the loaded array");
        assertEquals("arg_pack:test_rifle.tooltip.title", config.title());
        assertEquals(List.of(GunTooltip.Type.DAMAGE, GunTooltip.Type.DESCRIPTION),
                config.entries().stream().map(GunTooltip.Entry::type).toList());
        assertTrue(tooltipWarnings(report).isEmpty(), "a resolvable reference explains nothing");
    }

    @Test
    void oneTooltipDocumentMayServeSeveralItems(@TempDir Path root) throws Exception {
        write(root, "assets/arg_pack/weapons_registry/attachments/grips/skeleton_grip.json", """
                {"attachment_name": "skeleton_grip", "attachment_id": "arg_pack:skeleton_grip",
                 "attachment_category": "grips", "tooltip": "arg_pack:attachments/grip_tooltip"}
                """);
        write(root, "assets/arg_pack/weapons_registry/attachments/grips/skeleton_stock.json", """
                {"attachment_name": "skeleton_stock", "attachment_id": "arg_pack:skeleton_stock",
                 "attachment_category": "grips", "tooltip": "arg_pack:attachments/grip_tooltip"}
                """);
        write(root, "assets/arg_pack/tooltips/attachments/grip_tooltip.json", """
                {
                  "name": "grip_tooltip",
                  "tooltip": [
                    {"title": "arg_pack:skeleton_grip.tooltip.title"},
                    {"show_recoil_value": true},
                    {"description": true, "hold_shift_for_description": true, "text": "arg_pack:grip.tooltip.desc"}
                  ]
                }
                """);

        ValidationReport report = new ValidationReport();
        AttachmentLoadResult result = AttachmentDefinitionLoader.load(List.of(pack(root)), report);

        assertEquals(2, result.definitions().size(), "both attachments load through the real loader");
        assertEquals(0, result.rejected().size());
        assertTrue(tooltipWarnings(report).isEmpty());
        for (AttachmentLoadResult.LoadedAttachment loaded : result.definitions()) {
            AttachmentDefinition definition = loaded.definition();
            assertTrue(definition.source().get("tooltip").isJsonArray(),
                    "both definitions read the array of the one shared document");
            AttachmentTooltip config = AttachmentTooltip.parse(definition.source());
            assertNotNull(config, "the unchanged parser reads the loaded array of " + definition.name());
            assertEquals("arg_pack:skeleton_grip.tooltip.title", config.title());
            assertEquals(List.of(AttachmentTooltip.Type.MODIFIER, AttachmentTooltip.Type.MODIFIER,
                            AttachmentTooltip.Type.DESCRIPTION),
                    config.entries().stream().map(AttachmentTooltip.Entry::type).toList());
        }
    }

    @Test
    void anInlineArrayIsLeftExactlyAsItWas(@TempDir Path root) throws Exception {
        JsonObject inline = json(weaponText(BLOCK));
        JsonObject before = inline.deepCopy();

        assertFalse(TooltipDocumentLoader.resolveInto(pack(root), inline, REFERRER, new ValidationReport()),
                "an inline block is not a reference");
        assertEquals(before, inline, "the document is untouched");
        assertNotNull(GunTooltip.parse(inline), "and it still parses exactly as before");
    }

    @Test
    void aDefinitionWithoutATooltipKeepsTheVanillaTooltip(@TempDir Path root) throws Exception {
        JsonObject plain = json("""
                {"weapon_name": "test_rifle", "weapon_id": "arg_pack:test_rifle", "damage": 8.0}
                """);
        JsonObject before = plain.deepCopy();

        assertFalse(TooltipDocumentLoader.resolveInto(pack(root), plain, REFERRER, new ValidationReport()));
        assertEquals(before, plain);
        assertNull(GunTooltip.parse(plain), "no block means no data-driven tooltip");
        assertNull(plan(plain), "so the vanilla tooltip is drawn");
    }

    @Test
    void aMissingDocumentWarnsOnceAndKeepsTheVanillaTooltip(@TempDir Path root) throws Exception {
        JsonObject document = json(weaponText("\"arg_pack:weapons/ghost_tooltip\""));
        ValidationReport report = new ValidationReport();

        assertFalse(TooltipDocumentLoader.resolveInto(pack(root), document, REFERRER, report),
                "nothing was found, so nothing is resolved");
        assertTrue(document.get("tooltip").isJsonPrimitive(), "the reference is left exactly as written");
        assertNull(GunTooltip.parse(document), "an unresolved reference means the vanilla tooltip");
        assertNull(plan(document));

        List<PackDiagnostic> warnings = tooltipWarnings(report);
        assertEquals(1, warnings.size(), "exactly one warning, not one per tooltip");
        PackDiagnostic warning = warnings.getFirst();
        assertEquals(REFERRER, warning.source(), "the warning names the definition that referenced the file");
        assertTrue(warning.message().contains("arg_pack:tooltips/weapons/ghost_tooltip.json"),
                "and the file that was tried: " + warning.message());
        assertTrue(warning.message().contains("vanilla tooltip"), "and the consequence: " + warning.message());
    }

    @Test
    void aBrokenDocumentWarnsOnceAndKeepsTheVanillaTooltip(@TempDir Path root) throws Exception {
        write(root, "assets/arg_pack/tooltips/weapons/broken_tooltip.json", "{ \"tooltip\": [ ");
        JsonObject document = json(weaponText("\"arg_pack:weapons/broken_tooltip\""));
        ValidationReport report = new ValidationReport();

        assertFalse(TooltipDocumentLoader.resolveInto(pack(root), document, REFERRER, report));
        assertNull(GunTooltip.parse(document));

        List<PackDiagnostic> warnings = tooltipWarnings(report);
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().message().contains("tooltips/weapons/broken_tooltip.json"),
                "the warning names the broken file: " + warnings.getFirst().message());
        assertTrue(warnings.getFirst().message().contains("not valid JSON"));
    }

    @Test
    void anUnusableReferenceWarnsOnceAndKeepsTheVanillaTooltip(@TempDir Path root) throws Exception {
        JsonObject document = json(weaponText("\"ghost_tooltip\""));
        ValidationReport report = new ValidationReport();

        assertFalse(TooltipDocumentLoader.resolveInto(pack(root), document, REFERRER, report));
        assertNull(GunTooltip.parse(document));

        List<PackDiagnostic> warnings = tooltipWarnings(report);
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().message().contains("not a valid resource identifier"),
                warnings.getFirst().message());
    }

    @Test
    void aFileLoadedTooltipPlansExactlyLikeTheIdenticalInlineArray(@TempDir Path inlineRoot,
                                                                   @TempDir Path fileRoot) throws Exception {
        write(fileRoot, "assets/arg_pack/tooltips/weapons/test_rifle_tooltip.json",
                "{\"name\": \"test_rifle_tooltip\", \"tooltip\": " + BLOCK + "}");
        JsonObject inline = json(weaponText(BLOCK));
        JsonObject referenced = json(weaponText("\"arg_pack:weapons/test_rifle_tooltip\""));
        assertTrue(TooltipDocumentLoader.resolveInto(pack(fileRoot), referenced, REFERRER, new ValidationReport()));

        Plan fromInline = plan(inline);
        Plan fromFile = plan(referenced);

        assertNotNull(fromInline, "the inline fixture plans a tooltip");
        assertEquals(fromInline, fromFile, "a loaded block must plan exactly like the same block written inline");
    }

    @Test
    void everyTooltipReferenceOfTheShippedPackResolves() throws Exception {
        Path root = shippedPack();
        ContentPack pack = pack(root);
        ValidationReport report = new ValidationReport();
        int checked = 0;
        Path registry = root.resolve("assets").resolve(NAMESPACE).resolve("weapons_registry");
        try (Stream<Path> walk = Files.walk(registry)) {
            for (Path file : walk.filter(Files::isRegularFile).sorted().toList()) {
                if (!file.getFileName().toString().endsWith(".json")) {
                    continue;
                }
                String text = Files.readString(file);
                if (text.isBlank()) {
                    // An empty definition is a placeholder the loaders already describe; it names no reference.
                    continue;
                }
                JsonElement declared = json(text).get(GunTooltip.PROPERTY);
                if (declared == null || !declared.isJsonPrimitive() || !declared.getAsJsonPrimitive().isString()) {
                    continue;
                }
                checked++;
                String relative = root.relativize(file).toString().replace('\\', '/');
                assertTrue(TooltipDocumentLoader.load(pack, declared.getAsString(), relative, report).isPresent(),
                        "the shipped reference '" + declared.getAsString() + "' of " + relative + " must resolve");
            }
        }
        assertTrue(checked >= 5, "the shipped pack declares its tooltips by reference: checked " + checked);
        assertEquals(List.of(), tooltipWarnings(report), "no shipped reference may fail to resolve");
    }

    // --- fixtures ---

    /**
     * @param source a weapon document carrying a tooltip block
     * @return the planned tooltip of that weapon
     */
    private static Plan plan(JsonObject source) {
        return GunTooltipBuilder.plan(weapon(source), false, ALL_TRANSLATED);
    }

    /**
     * @param source a weapon document
     * @return a weapon definition carrying that document, built without the game's codecs
     */
    private static WeaponDefinition weapon(JsonObject source) {
        return new WeaponDefinition(
                new ResourceId(NAMESPACE, "weapons/test_rifle"),
                new ResourceId(NAMESPACE, "weapons/test_rifle"),
                "arg_pack:test_rifle",
                "test_rifle",
                WeaponType.GUN,
                new ResourceId(NAMESPACE, "weapons/test_rifle/test_rifle"),
                List.of(),
                8.0,
                AmmoCapacity.of(30),
                List.of(),
                1,
                false,
                WeaponDefinition.DEFAULT_TIME_BETWEEN_BURSTS,
                600,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                null,
                Map.of(),
                Map.of(),
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                120.0,
                null,
                source);
    }

    /**
     * @param tooltipValue the JSON value written for {@code tooltip}, verbatim
     * @return a minimal weapon document that points at, or carries, a tooltip block
     */
    private static String weaponText(String tooltipValue) {
        return """
                {"weapon_name": "test_rifle", "weapon_id": "arg_pack:test_rifle", "type": "melee",
                 "display": "arg_pack:weapons/test_rifle/test_rifle", "damage": 8.0,
                 "tooltip": %s}
                """.formatted(tooltipValue);
    }

    /**
     * @param root a pack directory
     * @return the pack descriptor for it
     */
    private static ContentPack pack(Path root) {
        return new ContentPack(NAMESPACE, ContentPackSource.BUNDLED, null, root, List.of(NAMESPACE));
    }

    /**
     * @return the mod's own bundled default pack, from the source tree or from the build output
     */
    private static Path shippedPack() {
        Path nested = Path.of("common/src/main/resources/assets/arg_weaponry/weapon_packs/arg_default_pack");
        if (Files.isDirectory(nested)) {
            return nested;
        }
        return Path.of("src/main/resources/assets/arg_weaponry/weapon_packs/arg_default_pack");
    }

    /**
     * @param root     the pack directory
     * @param relative the pack-relative path of the file
     * @param content  the file content, JSONC comments included
     * @throws IOException when the file cannot be written
     */
    private static void write(Path root, String relative, String content) throws IOException {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    /**
     * @param text a JSONC document
     * @return the parsed object
     * @throws JsoncReader.JsoncException when the document is not valid JSONC
     */
    private static JsonObject json(String text) throws JsoncReader.JsoncException {
        return JsoncReader.parse(text).getAsJsonObject();
    }

    /**
     * @param report the report of one resolution
     * @return the warnings emitted about a {@code tooltip} reference
     */
    private static List<PackDiagnostic> tooltipWarnings(ValidationReport report) {
        return report.diagnostics().stream()
                .filter(diagnostic -> diagnostic.severity() == Severity.WARNING)
                .filter(diagnostic -> "$.tooltip".equals(diagnostic.location()))
                .toList();
    }
}
