package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackResources;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * The shipped HUD's assets, checked as assets.
 *
 * <p>Three questions are answered here, and each one is a reason a HUD can fail even though its JSON is perfect:</p>
 * <ol>
 *   <li>do the configured textures exist in the pack, at the path the renderer will ask the texture manager for?</li>
 *   <li>are they real PNGs with the transparency the HUD needs?</li>
 *   <li>does the configured font document have the shape this Minecraft version's font loader reads?</li>
 * </ol>
 * <p>The third check is structural rather than a codec run: this module's test source set is deliberately headless (no
 * Minecraft classes), so the vendor codec cannot be executed here. What is asserted is the documented provider schema of
 * this version ({@code reference}, {@code ttf} with {@code file}/{@code size}/{@code oversample}/{@code shift}, and
 * {@code bitmap} with {@code file}/{@code ascent}/{@code height}/{@code chars}), and the client run is what proves the
 * fonts actually load.</p>
 */
class WeaponHudResourcesTest {

    private static final String PACK_ID = "arg_default_pack";
    private static final String NAMESPACE = "arg_pack";
    private static final String HUD_TEXTURE_DIRECTORY = "gui/hud/custom_huds";
    private static final String FONT_DIRECTORY = "font";

    @Test
    void theShippedTexturesExistWhereTheShippedHudPointsAtThem() {
        ContentPack pack = shippedPack();

        // The document names arg_pack:textures/gui/hud/custom_huds/default_pack_ui; the renderer strips the 'textures/'
        // prefix (and any '.png') before asking the pack, so the stripped path is what has to exist.
        assertTrue(ContentPackResources.findTexture(pack,
                new ResourceId(NAMESPACE, HUD_TEXTURE_DIRECTORY + "/default_pack_ui"), "textures").isPresent());
        assertTrue(ContentPackResources.findTexture(pack,
                new ResourceId(NAMESPACE, HUD_TEXTURE_DIRECTORY + "/default_pack_ui_overlay"), "textures")
                .isPresent());
        WeaponHudConfig config = WeaponHudConfigs.instance().get(pack, "default_pack_ui");
        assertEquals(HUD_TEXTURE_DIRECTORY + "/default_pack_ui", strip(config.background().id().path()),
                "the authored path strips to the file that exists");
        WeaponHudConfigs.instance().clear();
    }

    @Test
    void theShippedTexturesAreValidPngsWithTransparency() throws Exception {
        BufferedImage background = readPng("assets/" + NAMESPACE + "/textures/" + HUD_TEXTURE_DIRECTORY
                + "/default_pack_ui.png");
        BufferedImage overlay = readPng("assets/" + NAMESPACE + "/textures/" + HUD_TEXTURE_DIRECTORY
                + "/default_pack_ui_overlay.png");

        assertEquals(123, background.getWidth(), "the placeholder matches the shipped hud_size");
        assertEquals(50, background.getHeight());
        assertEquals(123, overlay.getWidth());
        assertEquals(50, overlay.getHeight());

        assertTrue(hasTransparency(background), "the background keeps its rounded corners transparent");
        assertTrue(hasTransparency(overlay), "the alpha layer is decorative, so it must be transparent in places");
        assertTrue(countDrawn(overlay) > 0, "the alpha layer has something to draw");
        assertTrue(countDrawn(overlay) < 123 * 50 / 2, "and it is not a second full HUD image");
    }

    @Test
    void theShippedFontDocumentUsesTheReferenceProvider() throws Exception {
        JsonObject font = JsoncReader.parse(Files.readString(
                shippedPath("assets/" + NAMESPACE + "/" + FONT_DIRECTORY + "/hud/compact.json"),
                StandardCharsets.UTF_8)).getAsJsonObject();

        JsonArray providers = font.getAsJsonArray("providers");
        assertTrue(providers != null && providers.size() == 1, "a font document lists its providers");
        JsonObject provider = providers.get(0).getAsJsonObject();
        assertEquals("reference", provider.get("type").getAsString(),
                "the placeholder references the game's own font, so it needs no glyph atlas");
        assertEquals("minecraft:default", provider.get("id").getAsString());
    }

    @Test
    void aTtfFontDocumentHasEveryFieldTheLoaderRequires() throws Exception {
        JsonObject ttf = JsoncReader.parse("""
                {
                  "providers": [
                    { "type": "ttf", "file": "my_pack:hud/compact.ttf", "shift": [0, 0], "size": 11,
                      "oversample": 2.0 }
                  ]
                }
                """).getAsJsonObject().getAsJsonArray("providers").get(0).getAsJsonObject();

        assertEquals("ttf", ttf.get("type").getAsString());
        assertEquals("my_pack:hud/compact.ttf", ttf.get("file").getAsString(),
                "the file is a resource identifier, so the pack's namespace carries it");
        assertEquals(11.0F, ttf.get("size").getAsFloat(), 1.0E-6);
        assertEquals(2.0F, ttf.get("oversample").getAsFloat(), 1.0E-6);
        assertEquals(2, ttf.getAsJsonArray("shift").size(), "shift is an [x, y] pair");
    }

    @Test
    void aBitmapFontDocumentHasEveryFieldTheLoaderRequires() throws Exception {
        JsonObject bitmap = JsoncReader.parse("""
                {
                  "providers": [
                    { "type": "bitmap", "file": "my_pack:hud/compact.png", "ascent": 7, "height": 8,
                      "chars": [ "00000000" ] }
                  ]
                }
                """).getAsJsonObject().getAsJsonArray("providers").get(0).getAsJsonObject();

        assertEquals("bitmap", bitmap.get("type").getAsString());
        assertEquals("my_pack:hud/compact.png", bitmap.get("file").getAsString());
        assertEquals(7, bitmap.get("ascent").getAsInt());
        assertEquals(8, bitmap.get("height").getAsInt());
        assertEquals(1, bitmap.getAsJsonArray("chars").size(), "the glyph grid is a list of template rows");
    }

    @Test
    void everyAssetTheShippedHudNamesExists() {
        ContentPack pack = shippedPack();
        WeaponHudConfig config = WeaponHudConfigs.instance().get(pack, "default_pack_ui");
        WeaponHudConfig fontHud = WeaponHudConfigs.instance().get(pack, "example_custom_font_ui");
        WeaponHudConfigs.instance().clear();

        for (WeaponHudConfig hud : List.of(config, fontHud)) {
            if (hud.background() != null) {
                assertTrue(ContentPackResources.findTexture(pack,
                        new ResourceId(hud.background().id().namespace(), strip(hud.background().id().path())),
                        "textures").isPresent(), "background of " + hud.id());
            }
            if (hud.alphaLayer() != null) {
                assertTrue(ContentPackResources.findTexture(pack,
                        new ResourceId(hud.alphaLayer().id().namespace(), strip(hud.alphaLayer().id().path())),
                        "textures").isPresent(), "alpha layer of " + hud.id());
            }
            for (WeaponHudConfig.Element element : List.of(hud.ammoCounter(), hud.reserveAmmo(), hud.fireMode())) {
                if (!element.usesCustomFont()) {
                    continue;
                }
                ResourceId font = ResourceId.tryParse(element.font()).id();
                if (font == null) {
                    // An unqualified font name is resolved against the HUD's pack namespace at runtime. A missing document
                    // falls back to the game's own font with a diagnostic, so only explicit namespace:path references are
                    // asserted to exist here.
                    continue;
                }
                assertTrue(ContentPackResources.find(pack, font, FONT_DIRECTORY,
                        ContentPackResources.JSON_SUFFIXES).isPresent(),
                        "the font '" + element.font() + "' of " + hud.id() + " must exist as a font document");
            }
        }
    }

    private static String strip(String path) {
        String value = path.startsWith("textures/") ? path.substring("textures/".length()) : path;
        return value.endsWith(".png") ? value.substring(0, value.length() - 4) : value;
    }

    private static ContentPack shippedPack() {
        return new ContentPack(PACK_ID, ContentPackSource.BUNDLED, null, shippedPackRoot(), List.of(NAMESPACE));
    }

    private static BufferedImage readPng(String relativePath) throws Exception {
        Path path = shippedPath(relativePath);
        try (InputStream stream = Files.newInputStream(path)) {
            BufferedImage image = ImageIO.read(stream);
            assertTrue(image != null, "the file is a readable PNG: " + path);
            return image;
        }
    }

    private static boolean hasTransparency(BufferedImage image) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) >>> 24) < 0xFF) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int countDrawn(BufferedImage image) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) >>> 24) > 0) {
                    count++;
                }
            }
        }
        return count;
    }

    private static Path shippedPath(String relativeToPackRoot) {
        return shippedPackRoot().resolve(relativeToPackRoot);
    }

    private static Path shippedPackRoot() {
        Path path = Path.of("src/main/resources/assets/arg_weaponry/weapon_packs/arg_default_pack");
        return Files.isDirectory(path) ? path
                : Path.of("common/src/main/resources/assets/arg_weaponry/weapon_packs/arg_default_pack");
    }
}
