package com.arg_studios.arg_weaponry.client.display.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * The display editor's export contract: the same {@code display_views} schema, neutral properties omitted rather than
 * invented, and the file under {@code arg_weapon_data/arg_display_data}.
 */
class DisplayEditorValuesTest {

    private static final String EXAMPLE = """
            {
              "display_views": {
                "thirdperson_righthand": {
                  "translation": [0, -2.25, -4.25],
                  "rotation": [1.5, 0, 0],
                  "scale": [0.6, 0.6, 0.6]
                },
                "thirdperson_lefthand": {
                  "translation": [0, -2.5, -4.25],
                  "scale": [0.6, 0.6, 0.6]
                },
                "gui": { "rotation": [0, -71.25, 0] },
                "ground": { "translation": [0, -5, 0], "scale": [0.6, 0.6, 0.6] },
                "fixed": { "translation": [-4.75, -4.5, -1.5], "rotation": [0, 88.5, 0] },
                "on_shelf": { "translation": [5.25, 0, -1.25], "rotation": [39.29, -67.91, 12.46] }
              }
            }
            """;

    @Test
    void anUntouchedEditorExportsNoContexts() {
        DisplayEditorValues values = new DisplayEditorValues();
        assertEquals("{\"display_views\":{}}", values.document().toString());
    }

    @Test
    void theExampleDocumentRoundTripsExactly() {
        DisplayEditorValues values = new DisplayEditorValues();
        assertTrue(values.loadJson(EXAMPLE));
        JsonObject views = values.document().getAsJsonObject("display_views");
        assertEquals(-2.25F, views.getAsJsonObject("thirdperson_righthand").getAsJsonArray("translation").get(1)
                .getAsFloat(), 0.0F);
        assertTrue(views.getAsJsonObject("thirdperson_righthand").has("scale"), "scale is always written");
        assertEquals(0.0F, values.get("thirdperson_righthand", DisplayEditorValues.ROTATION + 2), 0.0F,
                "an omitted component keeps its neutral value");
    }

    @Test
    void neutralPropertiesAreOmittedInsteadOfWrittenBack() {
        DisplayEditorValues values = new DisplayEditorValues();
        values.set("ground", DisplayEditorValues.TRANSLATION + 1, -5.0F);
        JsonObject document = values.document();
        JsonObject ground = document.getAsJsonObject("display_views").getAsJsonObject("ground");

        assertTrue(ground.has("translation"));
        assertFalse(ground.has("rotation"), "a neutral rotation is omitted");
        assertTrue(ground.has("scale"), "scale is always written");
        assertEquals(1.0F, ground.getAsJsonArray("scale").get(0).getAsFloat(), 0.0F);
        assertFalse(document.getAsJsonObject("display_views").has("head"), "an untouched context is omitted");
    }

    @Test
    void resetAndResetAllRestoreNeutralValues() {
        DisplayEditorValues values = new DisplayEditorValues();
        assertTrue(values.loadJson(EXAMPLE));
        values.reset("ground");
        assertFalse(values.document().getAsJsonObject("display_views").has("ground"));
        values.resetAll();
        assertEquals("{\"display_views\":{}}", values.document().toString());
    }

    @Test
    void malformedInputLeavesTheEditorUntouched() {
        DisplayEditorValues values = new DisplayEditorValues();
        assertFalse(values.loadJson("not json"));
        assertFalse(values.loadJson(null));
        assertEquals("{\"display_views\":{}}", values.document().toString());
    }

    @Test
    void theScaleLockKeepsAllThreeAxesEqual() {
        DisplayEditorValues values = new DisplayEditorValues();
        values.set("thirdperson_righthand", DisplayEditorValues.SCALE + 1, 0.35F, true);

        assertEquals(0.35F, values.get("thirdperson_righthand", DisplayEditorValues.SCALE), 0.0F);
        assertEquals(0.35F, values.get("thirdperson_righthand", DisplayEditorValues.SCALE + 1), 0.0F);
        assertEquals(0.35F, values.get("thirdperson_righthand", DisplayEditorValues.SCALE + 2), 0.0F);
        com.google.gson.JsonArray scale = values.document().getAsJsonObject("display_views")
                .getAsJsonObject("thirdperson_righthand").getAsJsonArray("scale");
        assertEquals(0.35, scale.get(0).getAsDouble(), 1.0E-6, "the exported scale is uniform");
        assertEquals(0.35, scale.get(2).getAsDouble(), 1.0E-6);
    }

    @Test
    void theScaleLockNeverTouchesTranslationOrRotation() {
        DisplayEditorValues values = new DisplayEditorValues();
        values.set("ground", DisplayEditorValues.TRANSLATION, -5.0F, true);
        values.set("ground", DisplayEditorValues.ROTATION + 2, 12.0F, true);

        assertEquals(-5.0F, values.get("ground", DisplayEditorValues.TRANSLATION), 0.0F);
        assertEquals(0.0F, values.get("ground", DisplayEditorValues.TRANSLATION + 1), 0.0F,
                "other translation axes stay independent");
        assertEquals(12.0F, values.get("ground", DisplayEditorValues.ROTATION + 2), 0.0F);
        assertEquals(0.0F, values.get("ground", DisplayEditorValues.ROTATION), 0.0F,
                "other rotation axes stay independent");
    }

    @Test
    void withoutTheScaleLockTheAxesStayIndependent() {
        DisplayEditorValues values = new DisplayEditorValues();
        values.set("fixed", DisplayEditorValues.SCALE, 0.4F);
        values.set("fixed", DisplayEditorValues.SCALE + 1, 0.7F);

        assertEquals(0.4F, values.get("fixed", DisplayEditorValues.SCALE), 0.0F);
        assertEquals(0.7F, values.get("fixed", DisplayEditorValues.SCALE + 1), 0.0F);
        assertEquals(1.0F, values.get("fixed", DisplayEditorValues.SCALE + 2), 0.0F);
    }

    @Test
    void guiAndFirstPersonAreEditableAndRoundTrip() {
        DisplayEditorValues values = new DisplayEditorValues();
        assertTrue(DisplayEditorValues.ITEM_CONTEXTS.contains("gui"));
        assertTrue(DisplayEditorValues.ITEM_CONTEXTS.contains("firstperson_righthand"));
        assertTrue(DisplayEditorValues.ITEM_CONTEXTS.contains("firstperson_lefthand"));
        assertTrue(values.loadJson(EXAMPLE));
        assertEquals(-71.25F, values.get("gui", DisplayEditorValues.ROTATION + 1), 1.0E-6F);
        assertTrue(values.document().getAsJsonObject("display_views").has("gui"));
        values.set("firstperson_righthand", DisplayEditorValues.TRANSLATION + 1, 1.5F);
        assertTrue(values.document().getAsJsonObject("display_views").has("firstperson_righthand"));
    }

    @Test
    void aWeaponExportOmitsFirstPersonAndGui() {
        DisplayEditorValues values = new DisplayEditorValues();
        values.set("firstperson_righthand", DisplayEditorValues.TRANSLATION + 1, 1.5F);
        values.set("gui", DisplayEditorValues.ROTATION + 1, -45.0F);
        values.set("ground", DisplayEditorValues.TRANSLATION + 1, -5.0F);
        JsonObject views = values.document(DisplayEditorKind.WEAPON).getAsJsonObject("display_views");
        assertFalse(views.has("firstperson_righthand"));
        assertFalse(views.has("firstperson_lefthand"));
        assertFalse(views.has("gui"));
        assertTrue(views.has("ground"));
    }

    @Test
    void anAttachmentExportKeepsFirstPersonAndGui() {
        DisplayEditorValues values = new DisplayEditorValues();
        values.set("firstperson_lefthand", DisplayEditorValues.TRANSLATION, 2.0F);
        values.set("gui", DisplayEditorValues.SCALE, 0.5F);
        JsonObject views = values.document(DisplayEditorKind.ATTACHMENT).getAsJsonObject("display_views");
        assertTrue(views.has("firstperson_lefthand"));
        assertTrue(views.has("gui"));
    }

    @Test
    void weaponContextsAreWorldAndThirdPersonOnly() {
        assertEquals(List.of("thirdperson_righthand", "thirdperson_lefthand", "ground", "fixed", "head", "on_shelf"),
                DisplayEditorValues.WEAPON_CONTEXTS);
        assertFalse(DisplayEditorValues.WEAPON_CONTEXTS.contains("gui"));
        assertFalse(DisplayEditorValues.WEAPON_CONTEXTS.contains("firstperson_righthand"));
        assertEquals(9, DisplayEditorValues.ITEM_CONTEXTS.size());
    }

    @Test
    void chipLabelsCoverEveryEditableContext() {
        for (String context : DisplayEditorValues.CONTEXTS) {
            String label = DisplayEditorValues.chipLabel(context);
            assertFalse(label.isBlank(), context);
            assertTrue(label.length() <= 12, context + " -> " + label);
        }
    }

    @Test
    void theExportPathUsesTheWeaponIdUnderArgWeaponData() {
        Path file = DisplayDataExporter.pathFor(Path.of("/game"), "arg_pack:weapons/dmrs/m100_dmr/m100_dmr");
        assertNotNull(file);
        assertEquals(Path.of("/game/arg_weapon_data/arg_display_data/m100_dmr.json"), file);
    }
}
