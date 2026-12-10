package com.arg_studios.arg_weaponry.client.display.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Export JSON writes the complete display file: original top-level fields, then display_views.
 */
class DisplayDocumentExportTest {

    private static final Path PACK = resolvePack();

    private static Path resolvePack() {
        Path nested = Path.of("common/src/main/resources/assets/arg_weaponry/weapon_packs/"
                + "arg_default_pack/assets/arg_pack/display");
        if (Files.isDirectory(nested)) {
            return nested;
        }
        return Path.of("src/main/resources/assets/arg_weaponry/weapon_packs/"
                + "arg_default_pack/assets/arg_pack/display");
    }

    @Test
    void weaponExportKeepsTopLevelFieldsAndWeaponContexts() throws IOException {
        JsonObject original = read(PACK.resolve("weapons/assault_rifles/ak74m/ak74m.json"));
        DisplayEditorValues values = new DisplayEditorValues();
        values.loadJson(original.toString());
        JsonObject views = values.document(DisplayEditorKind.WEAPON).getAsJsonObject("display_views");
        JsonObject exported = DisplayPackExporter.withDisplayViews(original, views);
        assertEquals(original.get("animations").getAsString(), exported.get("animations").getAsString());
        assertEquals(original.get("model").getAsString(), exported.get("model").getAsString());
        assertEquals(original.get("texture").getAsString(), exported.get("texture").getAsString());
        assertEquals(original.get("slot").getAsString(), exported.get("slot").getAsString());
        Object[] keys = exported.keySet().toArray();
        assertEquals("display_views", keys[keys.length - 1]);
        JsonObject outViews = exported.getAsJsonObject("display_views");
        assertFalse(outViews.has("firstperson_righthand"));
        assertFalse(outViews.has("gui"));
        assertTrue(outViews.has("thirdperson_righthand"));
        assertTrue(outViews.has("on_shelf"));
        assertTrue(outViews.getAsJsonObject("thirdperson_righthand").has("scale"));
        String pretty = DisplayPackExporter.toPretty(exported);
        String again = DisplayPackExporter.toPretty(DisplayPackExporter.withDisplayViews(original, views));
        assertEquals(pretty, again, "Export JSON and content-pack export share one writer");
    }

    @Test
    void attachmentExportKeepsTopLevelFieldsAndFirstPerson() throws IOException {
        JsonObject original = read(PACK.resolve("attachments/scopes/dmr_default_scope_tooltip.json.json"));
        DisplayEditorValues values = new DisplayEditorValues();
        values.loadJson(original.toString());
        JsonObject views = values.document(DisplayEditorKind.ATTACHMENT).getAsJsonObject("display_views");
        JsonObject exported = DisplayPackExporter.withDisplayViews(original, views);
        assertEquals(original.get("model").getAsString(), exported.get("model").getAsString());
        assertEquals(original.get("texture").getAsString(), exported.get("texture").getAsString());
        assertEquals(original.get("slot").getAsString(), exported.get("slot").getAsString());
        JsonObject outViews = exported.getAsJsonObject("display_views");
        for (String context : DisplayEditorValues.ITEM_CONTEXTS) {
            if (outViews.has(context)) {
                assertTrue(outViews.getAsJsonObject(context).has("scale"), context);
            }
        }
        if (original.getAsJsonObject("display_views").has("gui")) {
            assertTrue(outViews.has("gui"));
        }
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
