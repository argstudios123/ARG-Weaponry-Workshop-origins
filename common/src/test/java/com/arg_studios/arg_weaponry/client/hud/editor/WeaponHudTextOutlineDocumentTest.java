package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfigParser;
import com.arg_studios.arg_weaponry.client.hud.editor.WeaponHudDocument.Target;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.google.gson.JsonObject;

/**
 * {@code text_outline_stroke}: parsing, defaults for old documents, and the editor's save round-trip.
 */
class WeaponHudTextOutlineDocumentTest {

    @Test
    void anExistingDocumentWithoutTheBlockLoadsDisabled() {
        JsonObject root = WeaponHudDocument.createNew("No Stroke").toJson();
        WeaponHudConfig config = WeaponHudConfigParser.parse(root, "test_pack", "hud_ui/test.json", null,
                new ValidationReport());
        assertFalse(config.ammoCounter().outlineStroke().enabled(), "an absent outline is off");
        assertFalse(config.reloading().outlineStroke().enabled());
        assertFalse(config.lowAmmo().text().outlineStroke().enabled());
        assertFalse(config.reserveAmmo().outlineStroke().enabled());
        assertFalse(config.fireMode().outlineStroke().enabled());
    }

    @Test
    void theDocumentedBlockIsParsedPropertyByProperty() {
        JsonObject root = documentWithStroke();
        WeaponHudConfig config = WeaponHudConfigParser.parse(root, "test_pack", "hud_ui/test.json", null,
                new ValidationReport());

        WeaponHudConfig.TextOutlineStroke counter = config.ammoCounter().outlineStroke();
        assertTrue(counter.enabled());
        assertEquals(2.0, counter.thickness(), 1.0E-9);
        assertEquals(100, counter.opacity());
        assertEquals(0xFFADBE9B, counter.color());
        assertEquals(WeaponHudConfig.StrokePosition.OUTER, counter.position());
        assertEquals(WeaponHudConfig.StrokeQuality.CRISP, counter.quality());

        WeaponHudConfig.TextOutlineStroke notification = config.reloading().outlineStroke();
        assertEquals(WeaponHudConfig.StrokePosition.INNER, notification.position());
        assertEquals(WeaponHudConfig.StrokeQuality.SMOOTH, notification.quality());
        assertEquals(60, notification.opacity());
    }

    @Test
    void theEditorWritesAndReadsTheBlockForElementsAndNotifications() {
        WeaponHudDocument document = WeaponHudDocument.createNew("Stroke Round Trip");
        WeaponHudConfig.TextOutlineStroke stroke = new WeaponHudConfig.TextOutlineStroke(true, 3.0, 60, 0xFFADBE9B,
                WeaponHudConfig.StrokePosition.CENTERED, WeaponHudConfig.StrokeQuality.SMOOTH);
        document.setTargetOutlineStroke(Target.AMMO_COUNTER, stroke);
        document.setTargetOutlineStroke(Target.RELOADING, stroke);
        document.setTargetOutlineStroke(Target.LOW_AMMO, stroke);

        JsonObject saved = document.toJson();
        JsonObject counter = saved.getAsJsonObject("elements").getAsJsonObject("ammo_counter")
                .getAsJsonObject("text_outline_stroke");
        assertEquals(true, counter.get("enabled").getAsBoolean());
        assertEquals(3.0, counter.get("stroke_thickness").getAsDouble(), 1.0E-9);
        assertEquals(60, counter.get("stroke_opacity").getAsInt());
        assertEquals("#FFADBE9B", counter.get("stroke_color").getAsString());
        assertEquals("centered", counter.get("stroke_position").getAsString());
        assertEquals("smooth_edges", counter.get("stroke_quality").getAsString());
        assertTrue(saved.getAsJsonObject("reloading_text").has("text_outline_stroke"));
        assertTrue(saved.getAsJsonObject("low_ammo_text_on_crosshair").has("text_outline_stroke"));

        WeaponHudConfig parsed = WeaponHudConfigParser.parse(saved, "test_pack", "hud_ui/test.json", null,
                new ValidationReport());
        assertEquals(stroke, parsed.ammoCounter().outlineStroke());
        assertEquals(stroke, parsed.reloading().outlineStroke());
        assertEquals(stroke, parsed.lowAmmo().text().outlineStroke());
    }


    @Test
    void switchingTheOutlineOffKeepsItsConfiguration() {
        WeaponHudDocument document = WeaponHudDocument.createNew("Stroke Off");
        WeaponHudConfig.TextOutlineStroke stroke = new WeaponHudConfig.TextOutlineStroke(true, 4.0, 40, 0xFF112233,
                WeaponHudConfig.StrokePosition.INNER, WeaponHudConfig.StrokeQuality.SMOOTH);
        document.setTargetOutlineStroke(Target.RESERVE_AMMO, stroke);
        document.setTargetOutlineStroke(Target.RESERVE_AMMO, stroke.withEnabled(false));

        WeaponHudConfig.TextOutlineStroke stored = document.config().reserveAmmo().outlineStroke();
        assertFalse(stored.enabled());
        assertEquals(4.0, stored.thickness(), 1.0E-9);
        assertEquals(40, stored.opacity());
        assertEquals(0xFF112233, stored.color());
        assertEquals(WeaponHudConfig.StrokePosition.INNER, stored.position());
        assertEquals(WeaponHudConfig.StrokeQuality.SMOOTH, stored.quality());
    }

    private static JsonObject documentWithStroke() {
        JsonObject root = WeaponHudDocument.createNew("With Stroke").toJson();
        root.getAsJsonObject("elements").getAsJsonObject("ammo_counter")
                .add("text_outline_stroke", strokeBlock(true, 2, 100, "#FFADBE9B", "outer", "crisp_edges"));
        root.getAsJsonObject("reloading_text")
                .add("text_outline_stroke", strokeBlock(true, 1.5, 60, "#CC00FF00", "inner", "smooth_edges"));
        return root;
    }

    private static JsonObject strokeBlock(boolean enabled, double thickness, int opacity, String colour,
                                          String position, String quality) {
        JsonObject block = new JsonObject();
        block.addProperty("enabled", enabled);
        block.addProperty("stroke_thickness", thickness);
        block.addProperty("stroke_opacity", opacity);
        block.addProperty("stroke_color", colour);
        block.addProperty("stroke_position", position);
        block.addProperty("stroke_quality", quality);
        return block;
    }
}
