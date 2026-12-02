package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * The editor's document: the round trip from the pack's JSON, through an edit, and back to disk.
 *
 * <p>Every assertion goes through the real parser ({@link WeaponHudDocument#load} resolves the document exactly as the game
 * does) and the real file, so what is proven is what a creator will get: the values the editor exposes change, everything else
 * - colours, fonts, {@code animation}, {@code ads_visibility}, the notification conditions and keys this build has never heard
 * of - survives untouched, and nothing is written until Save.</p>
 */
class WeaponHudDocumentTest {

    /** The reference schema, plus keys the editor does not expose (on purpose) and a future property. */
    private static final String DOCUMENT = """
            {
              "enabled_hud": true,
              "hud_name": "test_ui",
              "hud_id": "arg_pack:test_ui",
              "hud_size": { "size_by_width": 123, "size_by_height": 50 },
              "padding": { "X_axis": 4, "y_axis": 4 },
              "inertia": 0.3,
              "hud_location": "bottom_right",
              "background_texture": "arg_pack:textures/gui/hud/custom_huds/test_bg",
              "alpha_layer_texture": "arg_pack:textures/gui/hud/custom_huds/test_overlay",
              "future_root_property": { "keep": "me" },
              "reloading_text": {
                "enabled": true,
                "text": "RELOADING...",
                "location": "center",
                "font": "default",
                "x": 0,
                "y": 0,
                "size": 2.0,
                "transparency": 100,
                "bold": true,
                "bolt_italic": true,
                "text_color": "#FFAD3E9B",
                "ads_visibility": { "mode": "hide", "transparency": 25, "transition_speed": 0.15 },
                "animation": {
                  "enabled": true, "type": "blinking", "speed": 1.0,
                  "minimum_alpha": 0.25, "maximum_alpha": 1.0
                }
              },
              "low_ammo_text_on_crosshair": {
                "enabled": true,
                "location": "center",
                "low_ammo_text": "LOW ON AMMO",
                "x": 52,
                "y": 34,
                "size": 2.0,
                "transparency": 100,
                "text_color": "#FFAD3E9B",
                "condition": "ammoCount < 5",
                "ads_visibility": { "mode": "fade", "transparency": 25, "transition_speed": 0.15 },
                "animation": { "enabled": true, "type": "blinking" }
              },
              "elements": {
                "ammo_counter": {
                  "enabled": true, "x": 8, "y": 8, "size": 1.75, "transparency": 100,
                  "color": "#FFFFFFFF", "empty_color": "#FFADBE9B", "low_ammo_color": "#FFADBE9B",
                  "font": "default", "bold": true, "bolt_italic": true, "digitalStyle": true,
                  "future_element_property": "keep me too"
                },
                "reserve_ammo": {
                  "enabled": true, "x": 64, "y": 12, "size": 1.0, "color": "#EDBFFFBF",
                  "bold": false, "hideOnReloadText": false, "digitalStyle": true
                },
                "fireModeText": {
                  "enabled": true, "x": 64, "y": 28, "size": 1.0, "color": "#FFFFFFFF",
                  "hideOnReloadText": true
                }
              }
            }
            """;

    private Path root;
    private ContentPack pack;
    private WeaponHudDocument document;

    @BeforeEach
    void setUp() throws Exception {
        root = Files.createTempDirectory("arg-hud-editor");
        Path file = root.resolve("assets/arg_pack/hud_ui/weapons/test_ui.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, DOCUMENT, StandardCharsets.UTF_8);
        pack = new ContentPack("test_pack_" + System.nanoTime(), null, null, root, List.of("arg_pack"));
        document = WeaponHudDocument.load(pack, "test_ui").orElseThrow(() -> new AssertionError("no document"));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (root == null) {
            return;
        }
        try (var paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (Exception ignored) {
                    // a leftover temporary directory is harmless
                }
            });
        }
    }

    @Test
    void aLoadedDocumentKeepsEverythingTheEditorDoesNotExpose() {
        JsonObject json = document.toJson();

        assertEquals("me", json.getAsJsonObject("future_root_property").get("keep").getAsString());
        assertEquals("keep me too", json.getAsJsonObject("elements").getAsJsonObject("ammo_counter")
                .get("future_element_property").getAsString());
        assertEquals("#FFFFFFFF", json.getAsJsonObject("elements").getAsJsonObject("ammo_counter")
                .get("color").getAsString(), "an untouched colour is written back exactly as authored");
        assertEquals("blinking", json.getAsJsonObject("reloading_text").getAsJsonObject("animation")
                .get("type").getAsString());
        assertEquals("hide", json.getAsJsonObject("reloading_text").getAsJsonObject("ads_visibility")
                .get("mode").getAsString());
        assertEquals(0.25, json.getAsJsonObject("reloading_text").getAsJsonObject("animation")
                .get("minimum_alpha").getAsDouble(), 1.0E-9);
        assertEquals("ammoCount < 5", json.getAsJsonObject("low_ammo_text_on_crosshair")
                .get("condition").getAsString());
        assertTrue(json.getAsJsonObject("reloading_text").get("bolt_italic").getAsBoolean());
        assertTrue(json.getAsJsonObject("elements").getAsJsonObject("fireModeText")
                .get("hideOnReloadText").getAsBoolean());
    }

    @Test
    void draggingAnElementWritesItsPositionAndNothingElse() {
        upload(WeaponHudDocument.Target.AMMO_COUNTER, 14, 18);

        JsonObject ammo = document.toJson().getAsJsonObject("elements").getAsJsonObject("ammo_counter");
        assertEquals(14, ammo.get("x").getAsInt());
        assertEquals(18, ammo.get("y").getAsInt());
        assertEquals(1.75, ammo.get("size").getAsDouble(), 1.0E-9, "the size the drag did not touch is kept");
        assertEquals("#FFFFFFFF", ammo.get("color").getAsString());
        assertTrue(ammo.get("digitalStyle").getAsBoolean());
        assertEquals("keep me too", ammo.get("future_element_property").getAsString());
    }

    @Test
    void draggingANotificationWritesItsScreenAnchorOffsets() {
        WeaponHudConfig.TextBlock block = document.block(WeaponHudDocument.Target.LOW_AMMO)
                .withPosition(60, 40);
        document.setTarget(WeaponHudDocument.Target.LOW_AMMO, block);

        JsonObject low = document.toJson().getAsJsonObject("low_ammo_text_on_crosshair");
        assertEquals(60, low.get("x").getAsInt());
        assertEquals(40, low.get("y").getAsInt());
        assertEquals("center", low.get("location").getAsString(), "the anchor is untouched by a drag");
        assertEquals("fade", low.getAsJsonObject("ads_visibility").get("mode").getAsString());
    }

    @Test
    void theAnchorDimensionsPaddingAndInertiaAreWritten() {
        document.setLocation(WeaponHudConfig.Location.TOP_LEFT);
        document.setSize(200, 80);
        document.setPadding(10, 12);
        document.setInertia(0.45);

        JsonObject json = document.toJson();
        assertEquals("top_left", json.get("hud_location").getAsString());
        assertEquals(200, json.getAsJsonObject("hud_size").get("size_by_width").getAsInt());
        assertEquals(80, json.getAsJsonObject("hud_size").get("size_by_height").getAsInt());
        assertEquals(10, json.getAsJsonObject("padding").get("X_axis").getAsInt());
        assertEquals(12, json.getAsJsonObject("padding").get("y_axis").getAsInt());
        assertEquals(0.45, json.get("inertia").getAsDouble(), 1.0E-9);
    }

    @Test
    void nothingIsWrittenUntilSave() throws Exception {
        upload(WeaponHudDocument.Target.RESERVE_AMMO, 70, 20);

        assertEquals(DOCUMENT, Files.readString(document.file(), StandardCharsets.UTF_8),
                "an edit is only in memory");
        assertTrue(document.dirty());
    }

    @Test
    void saveWritesTheFileAndBecomesTheNewBaseline() throws Exception {
        upload(WeaponHudDocument.Target.AMMO_COUNTER, 21, 9);

        assertTrue(document.save().ok());

        assertFalse(document.dirty(), "a save clears the dirty state");
        JsonObject written = JsonParser.parseString(Files.readString(document.file(), StandardCharsets.UTF_8))
                .getAsJsonObject();
        assertEquals(21, written.getAsJsonObject("elements").getAsJsonObject("ammo_counter").get("x").getAsInt());
        assertEquals("me", written.getAsJsonObject("future_root_property").get("keep").getAsString(),
                "unknown properties survive an actual save");
        assertEquals("blinking", written.getAsJsonObject("reloading_text").getAsJsonObject("animation")
                .get("type").getAsString());
        assertEquals("#EDBFFFBF", written.getAsJsonObject("elements").getAsJsonObject("reserve_ammo")
                .get("color").getAsString());

        document.reset();
        assertEquals(21, (int) document.element(WeaponHudDocument.Target.AMMO_COUNTER).x(),
                "reset now restores the saved value, not the one from before the save");
    }

    @Test
    void resetRestoresTheLastSavedConfiguration() {
        upload(WeaponHudDocument.Target.FIRE_MODE, 80, 30);
        document.setLocation(WeaponHudConfig.Location.TOP_RIGHT);

        document.reset();

        assertFalse(document.dirty());
        assertEquals(64.0, document.element(WeaponHudDocument.Target.FIRE_MODE).x(), 1.0E-9);
        assertEquals(28.0, document.element(WeaponHudDocument.Target.FIRE_MODE).y(), 1.0E-9);
        assertEquals(WeaponHudConfig.Location.BOTTOM_RIGHT, document.config().location());
    }

    @Test
    void discardThrowsTheWorkingCopyAway() {
        upload(WeaponHudDocument.Target.AMMO_COUNTER, 30, 4);
        document.discard();
        assertEquals(8.0, document.element(WeaponHudDocument.Target.AMMO_COUNTER).x(), 1.0E-9);
    }

    @Test
    void anInvalidDocumentIsRefusedAndLeavesTheFileAlone() throws Exception {
        document.setSize(0, 50);
        assertFalse(document.validation().isEmpty());

        WeaponHudDocument.Result result = document.save();

        assertFalse(result.ok());
        assertTrue(result.message().contains("Width"), result.message());
        assertEquals(DOCUMENT, Files.readString(document.file(), StandardCharsets.UTF_8));
    }

    @Test
    void theReserveCounterNeverGainsASlashOrACapacity() throws Exception {
        upload(WeaponHudDocument.Target.RESERVE_AMMO, 70, 20);
        document.save();

        String written = Files.readString(document.file(), StandardCharsets.UTF_8);
        assertFalse(written.contains("showSlash"), "the retired property is never reintroduced");
        assertFalse(written.contains("show_slash"));
        assertFalse(written.contains("capacity"), "no magazine capacity is written for the reserve counter");
    }

    @Test
    void anAbsentElementIsOnlyWrittenWhenTheEditorEnablesIt() throws Exception {
        Path minimal = root.resolve("assets/arg_pack/hud_ui/weapons/minimal_ui.json");
        Files.writeString(minimal, """
                {
                  "enabled_hud": true,
                  "hud_name": "minimal_ui",
                  "hud_id": "arg_pack:minimal_ui",
                  "elements": { "ammo_counter": { "enabled": true, "x": 8, "y": 8 } }
                }
                """, StandardCharsets.UTF_8);
        WeaponHudDocument minimalDocument = WeaponHudDocument.load(pack, "minimal_ui").orElseThrow();

        JsonObject before = minimalDocument.toJson();
        assertFalse(before.getAsJsonObject("elements").has("reserve_ammo"),
                "an element the document never described is not resurrected by a save");
        assertFalse(before.has("reloading_text"));

        minimalDocument.setTarget(WeaponHudDocument.Target.RESERVE_AMMO,
                minimalDocument.element(WeaponHudDocument.Target.RESERVE_AMMO).withEnabled(true));
        JsonObject after = minimalDocument.toJson();
        assertTrue(after.getAsJsonObject("elements").has("reserve_ammo"),
                "but enabling it explicitly does write it");
        assertTrue(after.getAsJsonObject("elements").getAsJsonObject("reserve_ammo").get("enabled")
                .getAsBoolean());
    }

    @Test
    void noAnimationOrAdsBlockIsInvented() throws Exception {
        Path plain = root.resolve("assets/arg_pack/hud_ui/weapons/plain_ui.json");
        Files.writeString(plain, """
                {
                  "hud_name": "plain_ui",
                  "reloading_text": { "enabled": true, "text": "RELOADING" },
                  "low_ammo_text_on_crosshair": { "enabled": true }
                }
                """, StandardCharsets.UTF_8);
        WeaponHudDocument plainDocument = WeaponHudDocument.load(pack, "plain_ui").orElseThrow();

        JsonObject json = plainDocument.toJson();

        assertFalse(json.getAsJsonObject("reloading_text").has("animation"),
                "animation stays optional: a document without one never gains one");
        assertFalse(json.getAsJsonObject("reloading_text").has("ads_visibility"));
        assertFalse(json.getAsJsonObject("low_ammo_text_on_crosshair").has("animation"));
    }

    @Test
    void aCustomFontIsWrittenOnlyAsTheCustomFontBlock() {
        document.setTarget(WeaponHudDocument.Target.AMMO_COUNTER, document
                .element(WeaponHudDocument.Target.AMMO_COUNTER)
                .withFont("arg_pack:editor/dejavu")
                .withFiltering(WeaponHudConfig.FontFiltering.LINEAR));

        JsonObject ammo = document.toJson().getAsJsonObject("elements").getAsJsonObject("ammo_counter");
        assertFalse(ammo.has("font"), "the two font configurations are mutually exclusive");
        JsonObject custom = ammo.getAsJsonObject("custom_font");
        assertEquals("arg_pack:editor/dejavu", custom.get("font").getAsString());
        assertEquals("linear", custom.get("filtering").getAsString());
        assertEquals(2.0, custom.get("resolution_scale").getAsDouble(), 1.0E-9,
                "an omitted resolution is written as the documented default");
        assertEquals(1.75, ammo.get("size").getAsDouble(), 1.0E-9, "unrelated properties are untouched");
        assertEquals("keep me too", ammo.get("future_element_property").getAsString());
    }

    @Test
    void switchingBackToTheDefaultFontRemovesTheCustomBlock() {
        document.setTarget(WeaponHudDocument.Target.AMMO_COUNTER, document
                .element(WeaponHudDocument.Target.AMMO_COUNTER)
                .withFont("arg_pack:editor/dejavu")
                .withFiltering(WeaponHudConfig.FontFiltering.LINEAR));
        document.setTarget(WeaponHudDocument.Target.AMMO_COUNTER, document
                .element(WeaponHudDocument.Target.AMMO_COUNTER)
                .withFont(WeaponHudConfig.TextStyle.DEFAULT_FONT));

        JsonObject ammo = document.toJson().getAsJsonObject("elements").getAsJsonObject("ammo_counter");
        assertTrue(ammo.has("font"));
        assertEquals("default", ammo.get("font").getAsString());
        assertFalse(ammo.has("custom_font"), "the default configuration carries no custom settings");
    }

    @Test
    void aNotificationFontIsWrittenOnlyAsTheCustomFontBlock() {
        document.setTargetStyle(WeaponHudDocument.Target.RELOADING, document
                .block(WeaponHudDocument.Target.RELOADING).style()
                .withFont("arg_pack:hud/compact")
                .withFiltering(WeaponHudConfig.FontFiltering.NEAREST));

        JsonObject reloading = document.toJson().getAsJsonObject("reloading_text");
        assertFalse(reloading.has("font"));
        JsonObject custom = reloading.getAsJsonObject("custom_font");
        assertEquals("arg_pack:hud/compact", custom.get("font").getAsString());
        assertEquals("nearest", custom.get("filtering").getAsString());
        assertEquals(2.0, custom.get("resolution_scale").getAsDouble(), 1.0E-9);
        assertEquals("blinking", reloading.getAsJsonObject("animation").get("type").getAsString(),
                "the rest of the notification is untouched");
    }

    @Test
    void aDefaultFontDocumentKeepsOnlyThePlainFontProperty() {
        JsonObject reloading = document.toJson().getAsJsonObject("reloading_text");
        assertEquals("default", reloading.get("font").getAsString());
        assertFalse(reloading.has("custom_font"));

        JsonObject ammo = document.toJson().getAsJsonObject("elements").getAsJsonObject("ammo_counter");
        assertEquals("default", ammo.get("font").getAsString());
        assertFalse(ammo.has("custom_font"));
    }

    @Test
    void savingAndReloadingPreserveTheSelectedFontAndFiltering() {
        document.setTarget(WeaponHudDocument.Target.RESERVE_AMMO, document
                .element(WeaponHudDocument.Target.RESERVE_AMMO)
                .withFont("arg_pack:editor/dejavu")
                .withFiltering(WeaponHudConfig.FontFiltering.LINEAR)
                .withResolutionScale(4.5));

        assertTrue(document.save().ok(), document.validation().toString());

        WeaponHudDocument reloaded = WeaponHudDocument.load(pack, "test_ui").orElseThrow();
        assertEquals("arg_pack:editor/dejavu", reloaded.element(WeaponHudDocument.Target.RESERVE_AMMO).font());
        assertEquals(WeaponHudConfig.FontFiltering.LINEAR,
                reloaded.element(WeaponHudDocument.Target.RESERVE_AMMO).filtering());
        assertEquals(4.5, reloaded.element(WeaponHudDocument.Target.RESERVE_AMMO).resolutionScale(), 1.0E-9);
    }

    @Test
    void theResolutionScaleIsWrittenAndRoundTripsIndependentlyPerTarget() {
        document.setTarget(WeaponHudDocument.Target.AMMO_COUNTER, document
                .element(WeaponHudDocument.Target.AMMO_COUNTER)
                .withFont("arg_pack:editor/dejavu")
                .withResolutionScale(5.0));
        document.setTargetStyle(WeaponHudDocument.Target.RELOADING, document
                .block(WeaponHudDocument.Target.RELOADING).style()
                .withFont("arg_pack:editor/dejavu")
                .withResolutionScale(3.5));

        JsonObject json = document.toJson();
        assertEquals(5.0, json.getAsJsonObject("elements").getAsJsonObject("ammo_counter")
                .getAsJsonObject("custom_font").get("resolution_scale").getAsDouble(), 1.0E-9);
        assertEquals(3.5, json.getAsJsonObject("reloading_text")
                .getAsJsonObject("custom_font").get("resolution_scale").getAsDouble(), 1.0E-9);

        assertTrue(document.save().ok(), document.validation().toString());
        WeaponHudDocument reloaded = WeaponHudDocument.load(pack, "test_ui").orElseThrow();
        assertEquals(5.0, reloaded.element(WeaponHudDocument.Target.AMMO_COUNTER).resolutionScale(), 1.0E-9);
        assertEquals(3.5, reloaded.block(WeaponHudDocument.Target.RELOADING).style().resolutionScale(), 1.0E-9);
    }

    /** Applies an edit, the way a drag does. */
    private void upload(WeaponHudDocument.Target target, double x, double y) {
        WeaponHudConfig.Element element = document.element(target);
        if (element != null) {
            document.setTarget(target, element.withPosition(x, y));
        } else {
            document.setTarget(target, document.block(target).withPosition(x, y));
        }
    }
}
