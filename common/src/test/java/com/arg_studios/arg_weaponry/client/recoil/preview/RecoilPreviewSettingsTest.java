package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Player opacity config for the recoil previewer: missing and broken files use the shipped defaults, and a saved file
 * round-trips every field.
 */
class RecoilPreviewSettingsTest {

    @TempDir
    Path gameDirectory;

    @AfterEach
    void restoreShippedCache() {
        RecoilPreviewSettings.reloadShipped();
    }

    @Test
    void theShippedResourceIsOneHundredPercentOnEverySlider() {
        RecoilPreviewSettings.Values shipped = RecoilPreviewSettings.shipped();

        assertEquals(100, shipped.globalOpacity());
        assertEquals(100, shipped.backgroundOpacity());
        assertEquals(100, shipped.elementOpacity());
        assertEquals(100, shipped.textOpacity());
        assertEquals(1.0F, shipped.backgroundAlpha(), 0.0001F);
        assertEquals(1.0F, shipped.elementAlpha(), 0.0001F);
        assertEquals(1.0F, shipped.textAlpha(), 0.0001F);
    }

    @Test
    void missingConfigUsesTheShippedDefaults() {
        RecoilPreviewSettings.Values loaded = RecoilPreviewSettings.load(gameDirectory);

        assertEquals(RecoilPreviewSettings.shipped(), loaded);
        assertEquals(100, loaded.globalOpacity());
        assertEquals(100, loaded.backgroundOpacity());
        assertEquals(100, loaded.elementOpacity());
        assertEquals(100, loaded.textOpacity());
    }

    @Test
    void aSavedConfigRoundTripsEveryField() {
        RecoilPreviewSettings.Values original = new RecoilPreviewSettings.Values(80, 60, 40, 25);

        assertTrue(RecoilPreviewSettings.save(gameDirectory, original));

        RecoilPreviewSettings.Values loaded = RecoilPreviewSettings.load(gameDirectory);
        assertEquals(original, loaded);
        assertEquals(80, loaded.globalOpacity());
        assertEquals(60, loaded.backgroundOpacity());
        assertEquals(40, loaded.elementOpacity());
        assertEquals(25, loaded.textOpacity());
    }

    @Test
    void aBrokenConfigFallsBackToShippedDefaultsWithoutThrowing() throws Exception {
        Path file = RecoilPreviewSettings.file(gameDirectory);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{ this is not json", StandardCharsets.UTF_8);

        RecoilPreviewSettings.Values loaded = RecoilPreviewSettings.load(gameDirectory);

        assertEquals(RecoilPreviewSettings.shipped(), loaded);
        assertEquals(100, loaded.globalOpacity());
    }

    @Test
    void anEmptyObjectFallsBackToShippedDefaultsPerKey() throws Exception {
        Path file = RecoilPreviewSettings.file(gameDirectory);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{}", StandardCharsets.UTF_8);

        RecoilPreviewSettings.Values loaded = RecoilPreviewSettings.load(gameDirectory);

        assertEquals(RecoilPreviewSettings.shipped(), loaded);
    }

    @Test
    void finalAlphaIsTheProductClampedToOnePercent() {
        RecoilPreviewSettings.Values half = new RecoilPreviewSettings.Values(50, 50, 100, 20);
        assertEquals(0.25F, half.backgroundAlpha(), 0.0001F);
        assertEquals(0.50F, half.elementAlpha(), 0.0001F);
        assertEquals(0.10F, half.textAlpha(), 0.0001F);

        RecoilPreviewSettings.Values floor = new RecoilPreviewSettings.Values(1, 1, 1, 1);
        assertEquals(RecoilPreviewSettings.MIN_ALPHA, floor.backgroundAlpha(), 0.0001F);
        assertEquals(RecoilPreviewSettings.MIN_ALPHA, floor.elementAlpha(), 0.0001F);
        assertEquals(RecoilPreviewSettings.MIN_ALPHA, floor.textAlpha(), 0.0001F);
    }

    @Test
    void fromJsonFillsMissingKeysFromTheSuppliedDefaults() {
        RecoilPreviewSettings.Values defaults = new RecoilPreviewSettings.Values(70, 60, 50, 40);
        JsonObject root = JsonParser.parseString("{\"global_opacity\": 90}").getAsJsonObject();

        RecoilPreviewSettings.Values values = RecoilPreviewSettings.Values.fromJson(root, defaults);

        assertEquals(90, values.globalOpacity());
        assertEquals(60, values.backgroundOpacity());
        assertEquals(50, values.elementOpacity());
        assertEquals(40, values.textOpacity());
    }

    @Test
    void writeThenReadKeepsTheJsonKeysTheScreenPersists() throws Exception {
        RecoilPreviewSettings.Values original = new RecoilPreviewSettings.Values(33, 44, 55, 66);
        Path file = gameDirectory.resolve("roundtrip.json");

        assertTrue(RecoilPreviewSettings.write(file, original));

        JsonObject parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        assertTrue(parsed.has("global_opacity"));
        assertTrue(parsed.has("background_opacity"));
        assertTrue(parsed.has("element_opacity"));
        assertTrue(parsed.has("text_opacity"));
        assertEquals(33, parsed.get("global_opacity").getAsInt());
        assertEquals(44, parsed.get("background_opacity").getAsInt());
        assertEquals(55, parsed.get("element_opacity").getAsInt());
        assertEquals(66, parsed.get("text_opacity").getAsInt());
    }
}
