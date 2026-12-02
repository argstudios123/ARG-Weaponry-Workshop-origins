package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The runtime fallback for HUDs exported to the game-directory custom folder. */
class WeaponHudCustomFolderTest {

    private static final String DOCUMENT = """
            {
              "enabled_hud": true,
              "hud_name": "Custom HUD",
              "hud_id": "arg_weaponry:custom_hud",
              "hud_size": { "size_by_width": 123, "size_by_height": 50 },
              "padding": { "X_axis": 4, "y_axis": 4 },
              "hud_location": "bottom_right",
              "elements": {
                "ammo_counter": { "enabled": true, "x": 8, "y": 8, "size": 1.75, "digitalStyle": true }
              }
            }
            """;

    @TempDir
    Path temp;

    @Test
    void resolvesBareAndNamespacedReferences() throws Exception {
        Path file = WeaponHudCustomFolder.directory(temp).resolve("custom_hud.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, DOCUMENT);

        assertEquals(Optional.of(file), WeaponHudCustomFolder.resolve(temp, "custom_hud"));
        assertEquals(Optional.of(file), WeaponHudCustomFolder.resolve(temp, "arg_weaponry:custom_hud"));
        assertEquals(Optional.of(file), WeaponHudCustomFolder.resolve(temp, "arg_pack:custom_hud.json"));
        assertFalse(WeaponHudCustomFolder.resolve(temp, "missing").isPresent());
        assertFalse(WeaponHudCustomFolder.resolve(temp, "../custom_hud").isPresent());
    }

    @Test
    void readsTheDocumentWithTheProductionParser() throws Exception {
        Path file = WeaponHudCustomFolder.directory(temp).resolve("custom_hud.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, DOCUMENT);

        WeaponHudConfig config = WeaponHudCustomFolder.read(file).orElseThrow();
        assertTrue(config.enabled());
        assertEquals("Custom HUD", config.name());
        assertEquals("arg_weaponry:custom_hud", config.id().toString());
        assertEquals(123, config.width());
        assertTrue(config.ammoCounter().digitalStyle());
    }

    @Test
    void theRuntimeCacheDiscoversACustomFolderDocumentByReference() throws Exception {
        Path file = WeaponHudCustomFolder.directory(temp).resolve("custom_hud.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, DOCUMENT);
        WeaponHudConfigs.instance().clear();
        try {
            assertTrue(WeaponHudConfigs.instance().findInCustomFolder(temp, "custom_hud").isPresent());
            assertTrue(WeaponHudConfigs.instance().findInCustomFolder(temp, "arg_weaponry:custom_hud").isPresent());
        } finally {
            WeaponHudConfigs.instance().clear();
        }
    }
}
