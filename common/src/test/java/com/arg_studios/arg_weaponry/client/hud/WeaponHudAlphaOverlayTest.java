package com.arg_studios.arg_weaponry.client.hud;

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

import com.arg_studios.arg_weaponry.client.hud.editor.WeaponHudDocument;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;

/**
 * The {@code alpha_overlay} block: its own texture, offset and size, plus the legacy flat {@code alpha_layer_texture}.
 *
 * <p>These tests pin the shipped structure - {@code overlay_texture}, {@code x}, {@code y},
 * {@code overlay_size.size_by_width}/{@code size_by_height} - and the rule that a document which only declares the flat
 * property keeps loading and keeps being written in its own shape.</p>
 */
class WeaponHudAlphaOverlayTest {

    private static final String OVERLAY_TEXTURE = "arg_pack:textures/gui/hud/custom_huds/default_pack_ui_overlay";
    private static final String FLAT_TEXTURE = "arg_pack:textures/gui/hud/custom_huds/legacy_overlay";

    private static final String DOCUMENT = """
            {
              "enabled_hud": true,
              "hud_name": "overlay_ui",
              "hud_id": "arg_pack:overlay_ui",
              "hud_size": { "size_by_width": 123, "size_by_height": 50 },
              "padding": { "X_axis": 4, "y_axis": 4 },
              "hud_location": "bottom_right",
              "background_texture": "arg_pack:textures/gui/hud/custom_huds/default_pack_ui",
              "alpha_overlay": {
                "overlay_texture": "%s",
                "x": 3,
                "y": -2,
                "overlay_size": { "size_by_width": 123, "size_by_height": 50 }
              },
              "reloading_text": { "enabled": true, "text": "RELOADING..." },
              "elements": { "ammo_counter": { "enabled": true, "x": 4, "y": 6, "size": 2.0 } }
            }
            """.formatted(OVERLAY_TEXTURE);

    private static final String LEGACY_DOCUMENT = """
            {
              "enabled_hud": true,
              "hud_name": "legacy_ui",
              "hud_id": "arg_pack:legacy_ui",
              "alpha_layer_texture": "%s",
              "elements": { "ammo_counter": { "enabled": true, "x": 4, "y": 6, "size": 2.0 } }
            }
            """.formatted(FLAT_TEXTURE);

    private Path root;
    private ContentPack pack;

    @BeforeEach
    void setUp() throws Exception {
        root = Files.createTempDirectory("arg-hud-overlay");
        write("overlay_ui", DOCUMENT);
        write("legacy_ui", LEGACY_DOCUMENT);
        pack = new ContentPack("overlay_pack_" + System.nanoTime(), null, null, root, List.of("arg_pack"));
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
    void theOverlayBlockIsReadWithItsOwnRectangleAndNoWarnings() throws Exception {
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = WeaponHudConfigParser.parse(read(DOCUMENT), "arg_pack",
                "hud_ui/weapons/overlay_ui.json", new ResourceId("arg_pack", "overlay_ui"), report);

        assertTrue(report.diagnostics().isEmpty(), "alpha_overlay is part of the schema: " + report.diagnostics());
        WeaponHudConfig.AlphaOverlay overlay = config.alphaOverlay();
        assertNotNull(overlay, "the block is kept, not flattened into alpha_layer_texture");
        assertEquals(OVERLAY_TEXTURE, overlay.texture().authored());
        assertEquals(3, overlay.x());
        assertEquals(-2, overlay.y());
        assertEquals(123, overlay.width());
        assertEquals(50, overlay.height());
        assertEquals(OVERLAY_TEXTURE, config.alphaLayer().authored(),
                "the effective layer is the block's texture, so the renderer keeps drawing it");
    }

    @Test
    void aLegacyFlatAlphaLayerStillLoadsWithoutAnOverlayBlock() throws Exception {
        WeaponHudConfig config = WeaponHudConfigParser.parse(read(LEGACY_DOCUMENT), "arg_pack",
                "hud_ui/weapons/legacy_ui.json", new ResourceId("arg_pack", "legacy_ui"), new ValidationReport());

        assertNull(config.alphaOverlay(), "no block was declared, so nothing is invented");
        assertNotNull(config.alphaLayer());
        assertEquals(FLAT_TEXTURE, config.alphaLayer().authored());
    }

    @Test
    void anOverlayBlockWithoutATextureFallsBackToTheFlatProperty() throws Exception {
        String json = """
                {
                  "alpha_layer_texture": "%s",
                  "alpha_overlay": { "x": 5, "y": 6 }
                }
                """.formatted(FLAT_TEXTURE);
        ValidationReport report = new ValidationReport();

        WeaponHudConfig config = WeaponHudConfigParser.parse(read(json), "arg_pack", "hud_ui/test.json", null,
                report);

        assertNull(config.alphaOverlay(), "a block with no texture is ignored, not half-applied");
        assertEquals(FLAT_TEXTURE, config.alphaLayer().authored());
        assertFalse(report.diagnostics().isEmpty(), "and the missing texture is reported");
    }

    @Test
    void savingKeepsTheOverlayObjectAndNeverAddsTheFlatProperty() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "overlay_ui").orElseThrow();

        JsonObject json = document.toJson();

        assertFalse(json.has("alpha_layer_texture"), "the two shapes are never written together");
        JsonObject overlay = json.getAsJsonObject("alpha_overlay");
        assertNotNull(overlay);
        assertEquals(OVERLAY_TEXTURE, overlay.get("overlay_texture").getAsString());
        assertEquals(3, overlay.get("x").getAsInt());
        assertEquals(-2, overlay.get("y").getAsInt());
        JsonObject size = overlay.getAsJsonObject("overlay_size");
        assertEquals(123, size.get("size_by_width").getAsInt());
        assertEquals(50, size.get("size_by_height").getAsInt());
    }

    @Test
    void editingTheOverlayRectangleRewritesOnlyThatBlock() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "overlay_ui").orElseThrow();

        document.setAlphaOverlayGeometry(7, 8, 90, 40);
        JsonObject overlay = document.toJson().getAsJsonObject("alpha_overlay");

        assertEquals(7, overlay.get("x").getAsInt());
        assertEquals(8, overlay.get("y").getAsInt());
        assertEquals(90, overlay.getAsJsonObject("overlay_size").get("size_by_width").getAsInt());
        assertEquals(40, overlay.getAsJsonObject("overlay_size").get("size_by_height").getAsInt());
        assertEquals(OVERLAY_TEXTURE, overlay.get("overlay_texture").getAsString(),
                "moving the overlay never changes its texture");
    }

    @Test
    void replacingTheOverlayTextureKeepsTheRectangle() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "overlay_ui").orElseThrow();
        String replacement = "arg_pack:textures/gui/hud/custom_huds/other_overlay";

        document.setAlphaLayer(new WeaponHudConfig.Texture(ResourceId.tryParse(replacement).id(), replacement));
        JsonObject overlay = document.toJson().getAsJsonObject("alpha_overlay");

        assertEquals(replacement, overlay.get("overlay_texture").getAsString());
        assertEquals(3, overlay.get("x").getAsInt(), "the block's own rectangle is preserved");
        assertEquals(123, overlay.getAsJsonObject("overlay_size").get("size_by_width").getAsInt());
    }

    @Test
    void aLegacyDocumentIsStillSavedWithTheFlatProperty() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "legacy_ui").orElseThrow();

        JsonObject json = document.toJson();

        assertEquals(FLAT_TEXTURE, json.get("alpha_layer_texture").getAsString());
        assertFalse(json.has("alpha_overlay"), "editing a legacy document does not silently migrate it");
    }

    @Test
    void enablingAnOverlayUsesTheCurrentTextureAndHudSizeWithoutTouchingAnythingElse() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "legacy_ui").orElseThrow();

        assertTrue(document.enableAlphaOverlay(), "the legacy document already selects a texture");
        JsonObject json = document.toJson();
        JsonObject overlay = json.getAsJsonObject("alpha_overlay");

        assertEquals(FLAT_TEXTURE, overlay.get("overlay_texture").getAsString());
        assertEquals(0, overlay.get("x").getAsInt());
        assertEquals(0, overlay.get("y").getAsInt());
        JsonObject hudSize = json.getAsJsonObject("hud_size");
        assertEquals(hudSize.get("size_by_width").getAsInt(),
                overlay.getAsJsonObject("overlay_size").get("size_by_width").getAsInt());
        assertEquals(hudSize.get("size_by_height").getAsInt(),
                overlay.getAsJsonObject("overlay_size").get("size_by_height").getAsInt());
        assertFalse(json.has("alpha_layer_texture"), "the structure is migrated once, not duplicated");
    }

    @Test
    void enablingAnOverlayWithoutATextureCreatesNothing() throws Exception {
        write("bare_ui", "{\"enabled_hud\": true, \"hud_name\": \"bare_ui\"}");
        WeaponHudDocument document = WeaponHudDocument.load(pack, "bare_ui").orElseThrow();

        assertFalse(document.enableAlphaOverlay(), "the editor never invents a texture to make a block appear");
        assertFalse(document.toJson().has("alpha_overlay"));
    }

    @Test
    void editingTheOverlayGeometryLeavesTheHudSizePaddingAndBackgroundAlone() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "overlay_ui").orElseThrow();
        int width = document.config().width();
        int height = document.config().height();
        int paddingX = document.config().paddingX();
        int paddingY = document.config().paddingY();
        String background = document.config().background().authored();

        document.setAlphaOverlayGeometry(11, 12, 77, 33);

        assertEquals(width, document.config().width());
        assertEquals(height, document.config().height());
        assertEquals(paddingX, document.config().paddingX());
        assertEquals(paddingY, document.config().paddingY());
        assertEquals(background, document.config().background().authored());
        assertEquals(11, document.config().alphaOverlay().x());
        assertEquals(33, document.config().alphaOverlay().height());
    }

    @Test
    void theHudWidthArrowChangesOnlyTheWidth() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "overlay_ui").orElseThrow();
        int width = document.config().width();
        int height = document.config().height();

        document.resizeWidth(15);

        assertEquals(width + 15, document.config().width());
        assertEquals(height, document.config().height(), "the height arrow is the only thing that changes height");
        document.resizeWidth(-15);
        assertEquals(width, document.config().width());
    }

    @Test
    void theOverlayWidthArrowLeavesTheHudAndTheOverlayPositionAlone() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "overlay_ui").orElseThrow();
        int hudWidth = document.config().width();
        int hudHeight = document.config().height();
        WeaponHudConfig.AlphaOverlay before = document.config().alphaOverlay();

        assertTrue(document.resizeOverlayWidth(20));

        WeaponHudConfig.AlphaOverlay after = document.config().alphaOverlay();
        assertEquals(before.width() + 20, after.width());
        assertEquals(before.x(), after.x());
        assertEquals(before.y(), after.y());
        assertEquals(hudWidth, document.config().width(), "moving an overlay arrow never resizes the HUD");
        assertEquals(hudHeight, document.config().height());
    }

    @Test
    void theOverlayHeightArrowLeavesTheHudAloneAndClampsAtTheMinimum() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "overlay_ui").orElseThrow();
        int hudWidth = document.config().width();
        int hudHeight = document.config().height();

        assertTrue(document.resizeOverlayHeight(5));
        assertEquals(55, document.config().alphaOverlay().height());

        document.resizeOverlayHeight(-10_000);
        assertEquals(WeaponHudConfig.MIN_DIMENSION, document.config().alphaOverlay().height());
        assertEquals(hudWidth, document.config().width());
        assertEquals(hudHeight, document.config().height());
    }

    @Test
    void draggingTheOverlayChangesOnlyItsPosition() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "overlay_ui").orElseThrow();
        int sizeX = document.config().alphaOverlay().width();
        int sizeY = document.config().alphaOverlay().height();
        int hudWidth = document.config().width();
        int hudHeight = document.config().height();

        assertTrue(document.moveOverlay(4, -3));

        assertEquals(7, document.config().alphaOverlay().x());
        assertEquals(-5, document.config().alphaOverlay().y());
        assertEquals(sizeX, document.config().alphaOverlay().width());
        assertEquals(sizeY, document.config().alphaOverlay().height());
        assertEquals(hudWidth, document.config().width());
        assertEquals(hudHeight, document.config().height());
    }

    @Test
    void overlayArrowsDoNothingWhenThereIsNoOverlayBlock() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "legacy_ui").orElseThrow();

        assertFalse(document.resizeOverlayWidth(10));
        assertFalse(document.resizeOverlayHeight(10));
        assertFalse(document.moveOverlay(1, 1));
        assertNull(document.config().alphaOverlay(), "nothing is invented by an arrow press");
    }

    @Test
    void changingOnePaddingAxisLeavesTheOtherAlone() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.load(pack, "overlay_ui").orElseThrow();
        int paddingY = document.config().paddingY();

        document.setPadding(12, paddingY);
        assertEquals(12, document.config().paddingX());
        assertEquals(paddingY, document.config().paddingY(), "the padding X handle cannot move padding Y");

        document.setPadding(document.config().paddingX(), 9);
        assertEquals(12, document.config().paddingX());
        assertEquals(9, document.config().paddingY());
    }

    private JsonObject read(String json) throws Exception {
        return JsoncReader.parse(json).getAsJsonObject();
    }

    private void write(String name, String json) throws Exception {
        Path file = root.resolve("assets/arg_pack/hud_ui/weapons/" + name + ".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, json, StandardCharsets.UTF_8);
    }
}
