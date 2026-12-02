package com.arg_studios.arg_weaponry.client.hud.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.pack.ContentPack;

/** Importing HUD background and overlay textures into a content pack, and listing what is available. */
class WeaponHudTextureImportTest {

    private static final String TEMPLATE = "assets/arg_weaponry/textures/gui/hud/templates/";

    private Path root;
    private ContentPack pack;

    @BeforeEach
    void setUp() throws Exception {
        root = Files.createTempDirectory("arg-hud-textures");
        Files.createDirectories(root.resolve("assets/arg_pack"));
        pack = new ContentPack("texture_pack_" + System.nanoTime(), null, null, root, List.of("arg_pack"));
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
    void theStarterTemplatesShipAsValidPngsAndAreListed() throws Exception {
        byte[] background = resource(TEMPLATE + "hud_background.png");
        byte[] overlay = resource(TEMPLATE + "hud_overlay.png");

        assertNotNull(background, "hud_background.png ships in the mod's resources");
        assertNotNull(overlay, "hud_overlay.png ships in the mod's resources");
        assertTrue(background.length > 100 && overlay.length > 100, "both templates carry real pixel data");

        List<WeaponHudTextureCatalog.Entry> entries = WeaponHudTextureCatalog.entries(List.of());
        assertTrue(entries.stream().anyMatch(entry -> entry.identifier().equals(
                "arg_weaponry:textures/gui/hud/templates/hud_background")), entries.toString());
        assertTrue(entries.stream().anyMatch(entry -> entry.identifier().equals(
                "arg_weaponry:textures/gui/hud/templates/hud_overlay")), entries.toString());
        assertTrue(entries.stream().allMatch(entry -> entry.source() == WeaponHudTextureCatalog.Source.BUILT_IN),
                "the templates are the only built-ins the catalog invents");
    }

    @Test
    void importingCopiesTheFileIntoThePackAndNeverTouchesTheSource() throws Exception {
        Path source = tempPng("frame.png", resource(TEMPLATE + "hud_background.png"));
        byte[] before = Files.readAllBytes(source);

        WeaponHudTextureCatalog.ImportResult result = WeaponHudTextureCatalog.importTexture(List.of(pack), source,
                "frame.png");

        assertTrue(result.ok(), result.message());
        assertEquals("arg_pack:textures/gui/hud/custom_huds/frame", result.identifier());
        Path copied = root.resolve("assets/arg_pack/textures/gui/hud/custom_huds/frame.png");
        assertTrue(Files.isRegularFile(copied), "the PNG is copied into the content pack");
        assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(source)), "the source is untouched");
        assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(copied)), "the copy is byte-identical");
    }

    @Test
    void aNameCollisionGetsASuffixAndNeverOverwrites() throws Exception {
        Path first = tempPng("frame.png", resource(TEMPLATE + "hud_background.png"));
        Path second = tempPng("second/frame.png", resource(TEMPLATE + "hud_overlay.png"));

        WeaponHudTextureCatalog.ImportResult one = WeaponHudTextureCatalog.importTexture(List.of(pack), first,
                "frame.png");
        WeaponHudTextureCatalog.ImportResult two = WeaponHudTextureCatalog.importTexture(List.of(pack), second,
                "frame.png");

        assertTrue(one.ok(), one.message());
        assertTrue(two.ok(), two.message());
        assertEquals(one.identifier(), two.identifier().replace("_2", ""),
                "the second import gets a numeric suffix instead of replacing the first: " + two.identifier());
        byte[] firstBytes = Files.readAllBytes(root.resolve("assets/arg_pack/textures/gui/hud/custom_huds/frame.png"));
        assertTrue(java.util.Arrays.equals(Files.readAllBytes(first), firstBytes),
                "the existing file still holds the first import");
    }

    @Test
    void nonPngAndCorruptFilesAreRejectedWithoutWritingAnything() throws Exception {
        Path notPng = tempPng("notes.png", "not an image".getBytes(StandardCharsets.UTF_8));
        Path json = tempPng("frame.json", "{}".getBytes(StandardCharsets.UTF_8));

        WeaponHudTextureCatalog.ImportResult corrupt = WeaponHudTextureCatalog.importTexture(List.of(pack), notPng,
                "notes.png");
        WeaponHudTextureCatalog.ImportResult wrongType = WeaponHudTextureCatalog.importTexture(List.of(pack), json,
                "frame.json");

        assertFalse(corrupt.ok(), "a file that only ends in .png is refused");
        assertTrue(corrupt.message().toLowerCase(java.util.Locale.ROOT).contains("png"), corrupt.message());
        assertFalse(wrongType.ok(), "only PNG files are supported");
        assertFalse(Files.exists(root.resolve("assets/arg_pack/textures")), "nothing was written");
    }

    @Test
    void anUnsafeDisplayNameCannotEscapeTheImportFolder() throws Exception {
        Path source = tempPng("frame.png", resource(TEMPLATE + "hud_overlay.png"));

        WeaponHudTextureCatalog.ImportResult result = WeaponHudTextureCatalog.importTexture(List.of(pack), source,
                "../../escape/frame.png");

        assertTrue(result.ok(), result.message());
        assertTrue(result.identifier().startsWith("arg_pack:textures/gui/hud/custom_huds/"), result.identifier());
        assertFalse(result.identifier().contains(".."), "the slug removes every path segment");
        Path directory = root.resolve("assets/arg_pack/textures/gui/hud/custom_huds").normalize();
        Path copied = root.resolve("assets").resolve("arg_pack")
                .resolve(result.identifier().substring("arg_pack:".length()) + ".png").normalize();
        assertTrue(copied.startsWith(directory), "the copy stays inside the pack's HUD texture folder");
        assertFalse(Files.exists(root.resolve("escape")), "no directory was created outside the pack");
    }

    @Test
    void theCatalogListsPackTexturesAndSkipsTheEditorsOwnArtwork() throws Exception {
        Path textures = root.resolve("assets/arg_pack/textures/gui/hud");
        Files.createDirectories(textures.resolve("custom_huds"));
        Files.createDirectories(textures.resolve("hud_editor"));
        Files.write(textures.resolve("custom_huds/frame.png"), resource(TEMPLATE + "hud_background.png"));
        Files.write(textures.resolve("hud_editor/panel.png"), resource(TEMPLATE + "hud_background.png"));

        List<WeaponHudTextureCatalog.Entry> entries = WeaponHudTextureCatalog.entries(List.of(pack));

        assertTrue(entries.stream().anyMatch(entry -> entry.identifier()
                .equals("arg_pack:textures/gui/hud/custom_huds/frame")), entries.toString());
        assertFalse(entries.stream().anyMatch(entry -> entry.identifier().contains("hud_editor")),
                "the editor's own artwork is not a HUD texture");
        assertEquals(2, entries.stream().filter(entry -> entry.source() == WeaponHudTextureCatalog.Source.BUILT_IN)
                .count(), "the two starter templates are always offered");
    }

    @Test
    void theDropFolderCandidatesAreListedAndMissingFolderIsHarmless() throws Exception {
        Path game = Files.createTempDirectory("arg-hud-game");
        assertTrue(WeaponHudTextureCatalog.candidates(game).isEmpty(), "a missing drop folder is not an error");
        Path drop = Files.createDirectories(WeaponHudTextureCatalog.dropDirectory(game));
        Files.write(drop.resolve("mine.png"), resource(TEMPLATE + "hud_overlay.png"));
        Files.writeString(drop.resolve("readme.txt"), "ignored");

        List<Path> candidates = WeaponHudTextureCatalog.candidates(game);

        assertEquals(1, candidates.size(), candidates.toString());
        assertEquals("mine.png", candidates.getFirst().getFileName().toString());
    }

    @Test
    void anImportWithoutAWritablePackIsRefused() throws Exception {
        Path source = tempPng("frame.png", resource(TEMPLATE + "hud_overlay.png"));

        WeaponHudTextureCatalog.ImportResult result = WeaponHudTextureCatalog.importTexture(List.of(), source,
                "frame.png");

        assertFalse(result.ok());
        assertNull(result.identifier());
        assertTrue(result.message().toLowerCase(java.util.Locale.ROOT).contains("pack"), result.message());
    }

    private byte[] resource(String path) throws Exception {
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(path)) {
            return stream == null ? null : stream.readAllBytes();
        }
    }

    private Path tempPng(String name, byte[] bytes) throws Exception {
        Path directory = Files.createTempDirectory("arg-hud-source");
        Path file = directory.resolve(name);
        Files.createDirectories(file.getParent());
        Files.write(file, bytes);
        return file;
    }
}
