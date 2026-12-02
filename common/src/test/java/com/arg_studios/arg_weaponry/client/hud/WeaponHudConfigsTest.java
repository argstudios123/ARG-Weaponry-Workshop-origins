package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;

/**
 * How a weapon's HUD reference becomes a document.
 *
 * <p>The two directories the shipped pack uses, the bare and the namespaced spelling, the caching rules and the fallback to
 * the built-in HUD are all asserted against a real temporary pack folder, because that is what a creator edits.</p>
 */
class WeaponHudConfigsTest {

    private static final String PACK = "test_pack";

    @TempDir
    Path root;

    private ContentPack pack;

    @BeforeEach
    void setUp() {
        WeaponHudConfigs.instance().clear();
        pack = new ContentPack(PACK, ContentPackSource.BUNDLED, null, root, List.of(PACK));
    }

    @Test
    void aDocumentBelowHudUiIsResolvedByBareName() throws Exception {
        write("assets/" + PACK + "/hud_ui/my_ui.json", hud(200, 40));

        WeaponHudConfig config = WeaponHudConfigs.instance().get(pack, "my_ui");

        assertEquals(200, config.width());
        assertEquals(40, config.height());
        assertEquals(PACK + ":my_ui", config.id().toString(), "the file name is the implied identifier");
        assertEquals("assets/" + PACK + "/hud_ui/my_ui.json", config.sourceName());
    }

    @Test
    void aDocumentBelowTheWeaponsSubdirectoryIsResolvedToo() throws Exception {
        write("assets/" + PACK + "/hud_ui/weapons/default_pack_ui.json", hud(123, 50));

        WeaponHudConfig config = WeaponHudConfigs.instance().get(pack, "default_pack_ui");

        assertEquals(123, config.width());
        assertEquals("assets/" + PACK + "/hud_ui/weapons/default_pack_ui.json", config.sourceName());
    }

    @Test
    void theFlatDirectoryWinsWhenBothExist() throws Exception {
        write("assets/" + PACK + "/hud_ui/weapons/both.json", hud(10, 10));
        write("assets/" + PACK + "/hud_ui/both.json", hud(20, 20));

        assertEquals(20, WeaponHudConfigs.instance().get(pack, "both").width());
    }

    @Test
    void aNamespacedReferenceResolvesInItsOwnNamespace() throws Exception {
        write("assets/" + PACK + "/hud_ui/my_ui.json", hud(111, 22));

        assertEquals(111, WeaponHudConfigs.instance().get(pack, PACK + ":my_ui").width());
        assertEquals(111, WeaponHudConfigs.instance().get(pack, PACK + ":my_ui.json").width(),
                "a reference that carries the extension still resolves");
    }

    @Test
    void aReferenceToANamespaceThePackDoesNotProvideIsRefused() throws Exception {
        write("assets/" + PACK + "/hud_ui/my_ui.json", hud(111, 22));

        assertTrue(WeaponHudConfigs.instance().find(pack, "another_pack:my_ui").isEmpty());
        assertNull(WeaponHudConfigs.impliedId(pack, "another_pack:my_ui"));
    }

    @Test
    void aMissingDocumentFallsBackToTheBuiltInHud() {
        WeaponHudConfig config = WeaponHudConfigs.instance().get(pack, "does_not_exist");

        assertEquals(WeaponHudConfig.defaults().width(), config.width());
        assertEquals("built-in defaults", config.sourceName());
        assertTrue(WeaponHudConfigs.instance().find(pack, "does_not_exist").isEmpty());
    }

    @Test
    void aWeaponWithNoHudReferenceGetsTheBuiltInHud() {
        assertEquals("built-in defaults", WeaponHudConfigs.instance().get(pack, null).sourceName());
        assertEquals("built-in defaults", WeaponHudConfigs.instance().get(null, "my_ui").sourceName());
    }

    @Test
    void aBrokenDocumentFallsBackToTheBuiltInHudInsteadOfFailing() throws Exception {
        write("assets/" + PACK + "/hud_ui/broken.json", "{ \"hud_size\": ");

        WeaponHudConfig config = WeaponHudConfigs.instance().get(pack, "broken");

        assertEquals("built-in defaults", config.sourceName());
        assertTrue(WeaponHudConfigs.instance().find(pack, "broken").isPresent(),
                "a readable but unusable document still answers, with the defaults");
    }

    @Test
    void theCacheIsKeyedPerPackAndIsClearedByAReload() throws Exception {
        write("assets/" + PACK + "/hud_ui/my_ui.json", hud(200, 40));

        WeaponHudConfigs.instance().get(pack, "my_ui");
        WeaponHudConfigs.instance().get(pack, "my_ui");
        assertEquals(1, WeaponHudConfigs.instance().size(), "the second lookup is a cache hit");

        WeaponHudConfigs.instance().clear();
        assertEquals(0, WeaponHudConfigs.instance().size());
    }

    @Test
    void anEditedDocumentIsReadAgain() throws Exception {
        Path file = write("assets/" + PACK + "/hud_ui/my_ui.json", hud(200, 40));
        assertEquals(200, WeaponHudConfigs.instance().get(pack, "my_ui").width());

        Files.writeString(file, hud(300, 60), StandardCharsets.UTF_8);
        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + 5000));

        assertEquals(300, WeaponHudConfigs.instance().get(pack, "my_ui").width(), "the cache notices a changed file");
    }

    @Test
    void theShippedPackResolvesTheHudItsWeaponsSelect() {
        Path shipped = shippedPackRoot();
        ContentPack argPack = new ContentPack("arg_default_pack", ContentPackSource.BUNDLED, null, shipped,
                List.of("arg_pack"));

        WeaponHudConfig config = WeaponHudConfigs.instance().get(argPack, "default_pack_ui");

        assertFalse(config.sourceName().equals("built-in defaults"),
                "the shipped HUD must be found: " + config.sourceName());
        assertEquals(123, config.width());
        assertEquals("arg_pack:default_pack_ui", config.id().toString());
        assertTrue(WeaponHudConfigs.instance().get(argPack, "arg_pack:default_pack_ui").background() != null);
        assertEquals("arg_pack:example_custom_font_ui",
                WeaponHudConfigs.instance().get(argPack, "example_custom_font_ui").id().toString());
    }

    private Path write(String path, String content) throws Exception {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

    private static String hud(int width, int height) {
        return """
                {
                  "enabled_hud": true,
                  "hud_size": { "size_by_width": %d, "size_by_height": %d }
                }
                """.formatted(width, height);
    }

    private static Path shippedPackRoot() {
        Path path = Path.of("src/main/resources/assets/arg_weaponry/weapon_packs/arg_default_pack");
        if (!Files.isDirectory(path)) {
            path = Path.of("common/src/main/resources/assets/arg_weaponry/weapon_packs/arg_default_pack");
        }
        return path;
    }
}
