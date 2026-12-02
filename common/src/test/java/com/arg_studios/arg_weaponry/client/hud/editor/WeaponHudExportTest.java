package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfigParser;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.google.gson.JsonObject;

/** Creating a HUD without a weapon, serialising it and exporting it to both destinations. */
class WeaponHudExportTest {

    @TempDir
    Path temp;

    @Test
    void createNewProducesAValidEditableDocumentAndRefusesToSaveWithoutAFile() {
        WeaponHudDocument document = WeaponHudDocument.createNew("My HUD");
        assertTrue(document.unsaved());
        assertEquals("My HUD", document.displayName());
        assertEquals("arg_weaponry:my_hud", document.config().id().toString());
        assertFalse(document.save().ok());

        JsonObject json = document.toJson();
        assertEquals("My HUD", json.get("hud_name").getAsString());
        assertEquals("arg_weaponry:my_hud", json.get("hud_id").getAsString());
        assertTrue(json.getAsJsonObject("elements").has("ammo_counter"));
        assertTrue(json.getAsJsonObject("reloading_text").get("enabled").getAsBoolean());
    }

    @Test
    void exportsToTheCustomFolderAndRoundTripsThroughTheParser() throws Exception {
        WeaponHudDocument document = WeaponHudDocument.createNew("Exported HUD");
        document.setSize(180, 60);
        document.setLocation(com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Location.TOP_LEFT);

        WeaponHudExporter.Result first = document.exportToCustomFolder(temp, "exported_hud", false);
        assertTrue(first.ok(), first.message());
        Path file = temp.resolve("arg_weapon_data/hud_ui/weapon_hud/exported_hud.json");
        assertEquals(file, first.file());
        assertTrue(Files.isRegularFile(file));

        WeaponHudConfigParser.parse(JsoncReader.parse(Files.readString(file)).getAsJsonObject(), "custom", "test",
                null, new ValidationReport());
        WeaponHudDocument reopened = WeaponHudDocument.loadCustom(file).orElseThrow();
        assertEquals(180, reopened.config().width());
        assertEquals(com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Location.TOP_LEFT,
                reopened.config().location());

        WeaponHudExporter.Result duplicate = document.exportToCustomFolder(temp, "exported_hud", false);
        assertFalse(duplicate.ok(), "an existing file is never overwritten silently");
        assertTrue(document.exportToCustomFolder(temp, "exported_hud", true).ok());
    }

    @Test
    void exportsIntoAContentPackWithThatPacksNamespace() throws Exception {
        Path packRoot = temp.resolve("pack");
        Files.createDirectories(packRoot.resolve("assets/arg_pack"));
        ContentPack pack = new ContentPack("pack", ContentPackSource.INSTALLED, null, packRoot,
                List.of("arg_pack"));

        WeaponHudDocument document = WeaponHudDocument.createNew("Pack HUD");
        WeaponHudExporter.Result result = document.exportToContentPack(pack, "pack_hud", false);
        assertTrue(result.ok(), result.message());
        Path file = packRoot.resolve("assets/arg_pack/hud_ui/pack_hud.json");
        assertEquals(file, result.file());
        JsonObject json = JsoncReader.parse(Files.readString(file)).getAsJsonObject();
        assertEquals("arg_pack:pack_hud", json.get("hud_id").getAsString(),
                "the exported document is identified in the destination pack's namespace");

        WeaponHudDocument reopened = WeaponHudDocument.load(pack, "arg_pack:pack_hud").orElseThrow();
        assertEquals("Pack HUD", reopened.config().name());
        assertFalse(reopened.config().enabled() == false);
    }

    @Test
    void detectsADuplicateBaseNameInAnotherHudDirectory() throws Exception {
        Path packRoot = temp.resolve("reuse");
        Files.createDirectories(packRoot.resolve("assets/arg_pack/hud_ui/weapons"));
        Path existing = packRoot.resolve("assets/arg_pack/hud_ui/weapons/ambiguous.json");
        Files.writeString(existing, "{}");
        ContentPack pack = new ContentPack("reuse", ContentPackSource.INSTALLED, null, packRoot,
                List.of("arg_pack"));

        assertEquals(existing, WeaponHudExporter.existingContentPackFile(pack, "ambiguous.json"));
        assertFalse(WeaponHudExporter.contentPackTarget(pack, "arg_pack", "ambiguous").equals(existing),
                "the standard export target is a different path and must not silently shadow it");
    }
}
