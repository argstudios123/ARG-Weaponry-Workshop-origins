package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategoryCatalog;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentTextKeys;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.Map;

/**
 * Category names and icons come from the pack, never from a list this build ships: the first declaration wins, everything
 * else falls back predictably.
 */
class AttachmentCategoryCatalogTest {

    private static final String NAMESPACE = "arg_pack";

    private static final String GRIP_NAME = "arg_pack.category.grips.name";

    private static final String GRIP_ICON = "arg_pack:textures/gui/attachments/category_icons/grip_category.png";

    @Test
    void theFirstDefinitionThatDeclaresANameAndAnIconWins() {
        ValidationReport report = new ValidationReport();
        AttachmentCategoryCatalog catalog = catalog(report,
                definition("grip_a", "grips", GRIP_NAME, GRIP_ICON),
                definition("grip_b", "grips", GRIP_NAME, GRIP_ICON));

        AttachmentCategoryCatalog.Entry entry = catalog.find("grips");
        assertEquals(GRIP_NAME, entry.nameKey());
        assertEquals(GRIP_ICON, entry.icon().asString(), "the icon id is kept exactly as the pack wrote it");
        assertEquals("Grip", catalog.label("grips", Map.of(GRIP_NAME, "Grip")::get));
        assertEquals(0, report.count(Severity.WARNING), "agreeing declarations never warn");
        assertEquals(1, catalog.size());
    }

    @Test
    void aDeclaredKeyTheLanguageLacksIsShownExactlyAsWritten() {
        AttachmentCategoryCatalog catalog = catalog(new ValidationReport(),
                definition("stock", "stock", "arg_pack.category.stock.name", null));

        assertEquals("arg_pack.category.stock.name", catalog.label("stock", key -> null));
        assertEquals("arg_pack.category.stock.name", catalog.label("stock", null));
    }

    @Test
    void theScreenLabelOfAnUntranslatedDeclaredKeyIsTheReadableCategoryName() {
        AttachmentCategoryCatalog catalog = catalog(new ValidationReport(),
                definition("stock", "stocks", "arg_pack.category.stocks.name", null));
        String declaredKey = catalog.nameKey("stocks");

        assertEquals("arg_pack.category.stocks.name", declaredKey);
        assertEquals("arg_pack.category.stocks.name", catalog.label("stocks", key -> null),
                "the catalog keeps the declaration exactly as the pack wrote it");
        assertEquals("Stocks", AttachmentTextKeys.categoryLabel("stocks", declaredKey, null),
                "the screen resolves the same declaration to a readable name instead of showing the raw key");
    }

    @Test
    void aCategoryNothingWasDeclaredForFallsBackToItsRawIdentifier() {
        AttachmentCategoryCatalog empty = AttachmentCategoryCatalog.empty();

        assertEquals("thermal", empty.label("thermal", key -> "unused"));
        assertEquals("thermal", empty.label("thermal", null));
        assertNull(empty.nameKey("thermal"));
        assertNull(empty.icon("thermal"));
        assertEquals("", empty.label(null, null));
        assertEquals("", empty.label("   ", null));
        assertTrue(empty.isEmpty());
    }

    @Test
    void aCategoryThatDeclaredOnlyAnIconStillShowsItsRawIdentifier() {
        AttachmentCategoryCatalog catalog = catalog(new ValidationReport(),
                definition("laser", "laser", null, "arg_pack:textures/gui/attachments/category_icons/laser.png"));

        assertEquals("laser", catalog.label("laser", key -> null));
        assertEquals("arg_pack:textures/gui/attachments/category_icons/laser.png",
                catalog.icon("laser").asString());
        assertNull(catalog.nameKey("laser"));
    }

    @Test
    void aConflictingDeclarationWarnsOnceAndTheFirstValueWins() {
        ValidationReport report = new ValidationReport();
        AttachmentCategoryCatalog catalog = catalog(report,
                definition("grip_a", "grips", "arg_pack.category.a.name", "arg_pack:a.png"),
                definition("grip_b", "grips", "arg_pack.category.b.name", "arg_pack:b.png"),
                definition("grip_c", "grips", "arg_pack.category.c.name", "arg_pack:c.png"));

        assertEquals("arg_pack.category.a.name", catalog.nameKey("grips"));
        assertEquals("arg_pack:a.png", catalog.icon("grips").asString());
        assertEquals(1, report.count(Severity.WARNING), "one warning per category, not one per later file");
        String message = report.diagnostics().get(0).message();
        assertTrue(message.contains("'grips'"), "the warning names the category: " + message);
        assertTrue(message.contains("wins"), "the warning says the first declaration wins: " + message);
        assertTrue(message.contains("arg_pack.category.b.name"), "the warning names the ignored value: " + message);
    }

    @Test
    void eachConflictingCategoryGetsItsOwnWarning() {
        ValidationReport report = new ValidationReport();
        catalog(report,
                definition("grip_a", "grips", "arg_pack.category.a.name", null),
                definition("grip_b", "grips", "arg_pack.category.b.name", null),
                definition("scope_a", "scope", "arg_pack.category.c.name", null),
                definition("scope_b", "scope", "arg_pack.category.d.name", null));

        assertEquals(2, report.count(Severity.WARNING), "a warning is per category, not per pack or per pass");
    }

    private static AttachmentCategoryCatalog catalog(ValidationReport report,
                                                      AttachmentDefinition... definitions) {
        return AttachmentCategoryCatalog.of(java.util.Arrays.stream(definitions)
                .map(definition -> new AttachmentLoadResult.LoadedAttachment(AttachmentRegistryTest.pack(), definition))
                .toList(), report);
    }

    private static AttachmentDefinition definition(String id, String category, String nameKey, String icon) {
        StringBuilder json = new StringBuilder("{")
                .append("\"attachment_name\": \"").append(id).append("\", ")
                .append("\"attachment_id\": \"").append(NAMESPACE).append(':').append(id).append("\", ")
                .append("\"attachment_category\": \"").append(category).append('"');
        if (nameKey != null) {
            json.append(", \"attachment_category_name\": \"").append(nameKey).append('"');
        }
        if (icon != null) {
            json.append(", \"attachment_category_icon\": \"").append(icon).append('"');
        }
        json.append('}');
        try {
            return new AttachmentDefinitionParser(NAMESPACE, "attachments/test/" + id + ".json",
                    new ResourceId(NAMESPACE, "attachments/test/" + id), new ValidationReport())
                    .parse(JsoncReader.parse(json.toString()).getAsJsonObject());
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
