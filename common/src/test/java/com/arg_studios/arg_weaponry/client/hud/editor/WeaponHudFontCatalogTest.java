package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The font manager: file classification, editor-import bookkeeping, provider support and TrueType settings.
 */
class WeaponHudFontCatalogTest {

    @Test
    void trueTypeFilesAreRecognisedAndOtherEncodingsAreRejected(@TempDir Path directory) throws IOException {
        assertEquals(WeaponHudFontCatalog.FontFileKind.TRUETYPE,
                WeaponHudFontCatalog.fontFileKind(write(directory, "a.ttf", new byte[]{0, 1, 0, 0})));
        assertEquals(WeaponHudFontCatalog.FontFileKind.TRUETYPE,
                WeaponHudFontCatalog.fontFileKind(write(directory, "b.ttf", "true".getBytes(StandardCharsets.US_ASCII))));
        assertEquals(WeaponHudFontCatalog.FontFileKind.CFF_OPENTYPE,
                WeaponHudFontCatalog.fontFileKind(write(directory, "c.otf", "OTTO".getBytes(StandardCharsets.US_ASCII))));
        assertEquals(WeaponHudFontCatalog.FontFileKind.COLLECTION,
                WeaponHudFontCatalog.fontFileKind(write(directory, "d.ttc", "ttcf".getBytes(StandardCharsets.US_ASCII))));
        assertEquals(WeaponHudFontCatalog.FontFileKind.UNKNOWN,
                WeaponHudFontCatalog.fontFileKind(write(directory, "e.ttf", "nope".getBytes(StandardCharsets.US_ASCII))));
        assertEquals(WeaponHudFontCatalog.FontFileKind.UNKNOWN,
                WeaponHudFontCatalog.fontFileKind(directory.resolve("missing.ttf")));
        assertEquals(WeaponHudFontCatalog.FontFileKind.UNKNOWN, WeaponHudFontCatalog.fontFileKind(null));
    }

    @Test
    void onlyEditorImportsCanBeRemoved() {
        assertTrue(WeaponHudFontCatalog.isImported("arg_pack:editor/custom_font"));
        assertFalse(WeaponHudFontCatalog.isImported("arg_pack:hud/compact"));
        assertFalse(WeaponHudFontCatalog.isImported("default"));
        assertFalse(WeaponHudFontCatalog.isImported(null), "the default font is never an import");

        assertFalse(WeaponHudFontCatalog.removeImported(List.of(), "arg_pack:hud/compact"),
                "a pack-authored font must never be deleted");
        assertFalse(WeaponHudFontCatalog.removeImported(List.of(), "arg_pack:editor/custom"));
        assertFalse(WeaponHudFontCatalog.removeImported(List.of(), null));
    }

    @Test
    void systemFontDirectoriesAreAbsoluteAndPlatformAware() {
        List<Path> directories = WeaponHudFontCatalog.systemFontDirectories();
        assertFalse(directories.isEmpty(), "every supported platform contributes at least one directory");
        for (Path directory : directories) {
            assertTrue(directory.isAbsolute(), "font directories are absolute: " + directory);
        }
    }

    @Test
    void trueTypeSettingsRoundTripAndKeepTheRestOfTheDefinition(@TempDir Path directory) throws IOException {
        Path font = directory.resolve("custom.json");
        Files.writeString(font, "{\"providers\":[{\"type\":\"ttf\",\"file\":\"arg_pack:editor/custom.ttf\","
                + "\"size\":11.0,\"oversample\":2.0,\"shift\":[0,0]}]}");
        assertEquals(new WeaponHudFontCatalog.Rasterization(11.0, 2.0, 0, 0),
                WeaponHudFontCatalog.readRasterization(font).orElseThrow());
        assertTrue(WeaponHudFontCatalog.writeRasterization(font,
                new WeaponHudFontCatalog.Rasterization(16.0, 4.0, 1, -2)));
        assertEquals(new WeaponHudFontCatalog.Rasterization(16.0, 4.0, 1, -2),
                WeaponHudFontCatalog.readRasterization(font).orElseThrow());
        assertTrue(Files.readString(font).contains("arg_pack:editor/custom.ttf"),
                "the provider's other properties are preserved");
    }

    @Test
    void aNonTrueTypeDefinitionHasNoRasterizationSettings(@TempDir Path directory) throws IOException {
        Path font = directory.resolve("bitmap.json");
        Files.writeString(font, "{\"providers\":[{\"type\":\"bitmap\"}]}");
        assertTrue(WeaponHudFontCatalog.readRasterization(font).isEmpty());
        assertFalse(WeaponHudFontCatalog.writeRasterization(font, WeaponHudFontCatalog.Rasterization.DEFAULTS));
        assertEquals(List.of("bitmap", "ttf", "space", "unihex", "reference"),
                WeaponHudFontCatalog.SUPPORTED_PROVIDERS);
    }

    @Test
    void settingsAreClampedToSaneRanges() {
        WeaponHudFontCatalog.Rasterization wide = new WeaponHudFontCatalog.Rasterization(999.0, 0.1, 999, -999);
        assertEquals(WeaponHudFontCatalog.Rasterization.MAX_SIZE, wide.size(), 1.0E-9);
        assertEquals(WeaponHudFontCatalog.Rasterization.MIN_OVERSAMPLE, wide.oversample(), 1.0E-9);
        assertEquals(64, wide.shiftX());
        assertEquals(-64, wide.shiftY());
    }

    private static Path write(Path directory, String name, byte[] head) throws IOException {
        Path file = directory.resolve(name);
        Files.write(file, head);
        return file;
    }
}
