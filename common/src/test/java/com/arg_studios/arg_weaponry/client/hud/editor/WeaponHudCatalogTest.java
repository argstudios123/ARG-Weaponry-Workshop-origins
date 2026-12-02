package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;

/** The document catalogue: pack discovery, heat exclusion, custom-folder discovery and safe file names. */
class WeaponHudCatalogTest {

    @TempDir
    Path temp;

    @Test
    void listsPackAndCustomDocumentsButNeverHeatUi() throws Exception {
        Path packRoot = temp.resolve("pack");
        Files.createDirectories(packRoot.resolve("assets/arg_pack/hud_ui/weapons"));
        Files.createDirectories(packRoot.resolve("assets/arg_pack/hud_ui/heat_ui"));
        Files.writeString(packRoot.resolve("assets/arg_pack/hud_ui/weapons/ammo_one.json"),
                "{\"hud_name\":\"Ammo One\",\"hud_id\":\"arg_pack:ammo_one\"}");
        Files.writeString(packRoot.resolve("assets/arg_pack/hud_ui/heat_ui/heat.json"),
                "{\"hud_name\":\"Heat\",\"hud_id\":\"arg_pack:heat\"}");
        ContentPack pack = new ContentPack("pack", ContentPackSource.INSTALLED, null, packRoot,
                List.of("arg_pack"));

        Path game = temp.resolve("game");
        Path custom = WeaponHudCatalog.customDirectory(game);
        Files.createDirectories(custom);
        Files.writeString(custom.resolve("custom_one.json"),
                "{\"hud_name\":\"Custom One\",\"hud_id\":\"arg_weaponry:custom_one\"}");

        List<WeaponHudCatalog.Entry> entries = WeaponHudCatalog.entries(game, List.of(pack));
        assertEquals(2, entries.size());
        assertTrue(entries.stream().anyMatch(entry -> entry.displayName().equals("Ammo One") && !entry.custom()));
        assertTrue(entries.stream().anyMatch(entry -> entry.displayName().equals("Custom One") && entry.custom()));
        assertFalse(entries.stream().anyMatch(entry -> entry.displayName().equals("Heat")));
    }

    @Test
    void slugsAreValidIdentifierAndFileNames() {
        assertEquals("new_hud", WeaponHudCatalog.slug(""));
        assertEquals("my_hud", WeaponHudCatalog.slug("My HUD!"));
        assertEquals("my_hud_2", WeaponHudCatalog.slug("My HUD 2"));
        assertEquals("a.b-c_d", WeaponHudCatalog.slug("A.B-C_D"));
        assertEquals("my_hud.json", WeaponHudCatalog.fileName("My HUD"));
    }

    @Test
    void duplicateNamesAreFoundAcrossPacksAndCustomFolder() throws Exception {
        Path packRoot = temp.resolve("pack");
        Files.createDirectories(packRoot.resolve("assets/arg_pack/hud_ui"));
        Files.writeString(packRoot.resolve("assets/arg_pack/hud_ui/taken.json"), "{}");
        ContentPack pack = new ContentPack("pack", ContentPackSource.INSTALLED, null, packRoot,
                List.of("arg_pack"));
        Path custom = WeaponHudCatalog.customDirectory(temp.resolve("game"));
        Files.createDirectories(custom);
        Files.writeString(custom.resolve("custom.json"), "{}");

        assertTrue(WeaponHudCatalog.fileNameExists(List.of(pack), custom, "taken.json"));
        assertTrue(WeaponHudCatalog.fileNameExists(List.of(pack), custom, "custom"));
        assertFalse(WeaponHudCatalog.fileNameExists(List.of(pack), custom, "free"));
        assertEquals("custom_2.json", WeaponHudCatalog.uniqueFileName(custom, "custom"));
    }
}
