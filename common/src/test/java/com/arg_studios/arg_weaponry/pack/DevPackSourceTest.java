package com.arg_studios.arg_weaponry.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The development-only source/installed pack bridge.
 *
 * <p>Two facts matter here, and both are asserted the way the game experiences them: a normal game directory has no source
 * pack above it, so every method is a no-op and a released jar is unaffected; a checkout does have one, so a launch copies
 * the source pack over the installed copy without ever deleting what only exists there.</p>
 */
class DevPackSourceTest {

    private static final String PACK_ID = "arg_default_pack";

    @Test
    void aNormalGameDirectoryFindsNoSourcePack(@TempDir Path game) throws Exception {
        Files.createDirectories(game.resolve("saves"));

        assertNull(DevPackSource.findSourcePack(game, PACK_ID),
                "a player's game directory has no repository above it");
        assertEquals(0, DevPackSource.syncIntoInstalled(game, PACK_ID), "so nothing is copied");
        assertFalse(DevPackSource.copyWrittenFile(game, PACK_ID, game.resolve("display.json")));
        assertEquals(game.resolve("arg_weaponry").resolve(PACK_ID), DevPackSource.installedPack(game, PACK_ID),
                "the installed copy is where the installer puts it");
    }

    @Test
    void aCheckoutSyncsTheSourcePackIntoTheInstalledCopyWithoutDeletingAnything(@TempDir Path root) throws Exception {
        Path source = root.resolve(DevPackSource.SOURCE_PACKS).resolve(PACK_ID);
        Files.createDirectories(source);
        Path sourceFile = source.resolve("assets/arg_pack/display/weapons/dmrs/m100_dmr/m100_dmr.json");
        Files.createDirectories(sourceFile.getParent());
        Files.writeString(sourceFile, "{\"display_views\":{}}\n", StandardCharsets.UTF_8);
        Path game = root.resolve("fabric/runs/client");
        Files.createDirectories(game);

        assertEquals(source, DevPackSource.findSourcePack(game, PACK_ID), "the repository is found above the run folder");

        Path installed = DevPackSource.installedPack(game, PACK_ID);
        Path installedFile = installed.resolve(source.relativize(sourceFile).toString());
        Files.createDirectories(installed);
        Path localOnly = installed.resolve("assets/arg_pack/dev_only.json");
        Files.createDirectories(localOnly.getParent());
        Files.writeString(localOnly, "{\"local\":true}\n", StandardCharsets.UTF_8);

        assertEquals(1, DevPackSource.syncIntoInstalled(game, PACK_ID), "the missing file is copied");
        assertEquals("{\"display_views\":{}}\n", Files.readString(installedFile, StandardCharsets.UTF_8));
        assertTrue(Files.isRegularFile(localOnly), "a file that only exists in the run folder is never deleted");
        assertEquals(0, DevPackSource.syncIntoInstalled(game, PACK_ID), "an identical pack is not copied again");

        Files.writeString(sourceFile, "{\"display_views\":{\"ground\":{}}}\n", StandardCharsets.UTF_8);
        assertEquals(1, DevPackSource.syncIntoInstalled(game, PACK_ID), "an edited source file is copied again");
        assertTrue(Files.readString(installedFile, StandardCharsets.UTF_8).contains("ground"));

        // A write inside the source pack is mirrored to the installed copy, so a reload sees it without a restart.
        Files.writeString(sourceFile, "{\"display_views\":{\"fixed\":{}}}\n", StandardCharsets.UTF_8);
        assertTrue(DevPackSource.copyWrittenFile(game, PACK_ID, sourceFile));
        assertTrue(Files.readString(installedFile, StandardCharsets.UTF_8).contains("fixed"));
        assertFalse(DevPackSource.copyWrittenFile(game, PACK_ID, game.resolve("elsewhere.json")),
                "a file outside the source pack is not mirrored");
        assertNotNull(DevPackSource.findSourcePack(game, PACK_ID));
    }
}
