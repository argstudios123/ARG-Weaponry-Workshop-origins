package com.arg_studios.arg_weaponry.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The global Block Destruction master switch in {@code config/arg_weaponry.json}. */
class ArgConfigBlockDestructionTest {

    @TempDir
    Path root;

    @Test
    void theMasterSwitchDefaultsToOn() {
        assertTrue(ArgConfig.DEFAULT_BLOCK_DESTRUCTION_ENABLED);
        assertTrue(ArgConfig.parse("{}").blockDestructionEnabledValue());
        assertTrue(ArgConfig.defaults().blockDestructionEnabledValue());
    }

    @Test
    void aFileWithoutTheKeyKeepsTheDocumentedDefault() {
        ArgConfig config = ArgConfig.parse("{\"toggle_aiming\": false}");

        assertFalse(config.toggleAimingValue());
        assertTrue(config.blockDestructionEnabledValue(), "an older file must not silently disable block destruction");
    }

    @Test
    void theSwitchIsReadAsWritten() {
        assertFalse(ArgConfig.parse("{\"block_destruction_enabled\": false}").blockDestructionEnabledValue());
        assertTrue(ArgConfig.parse("{\"block_destruction_enabled\": true}").blockDestructionEnabledValue());
        assertTrue(ArgConfig.parse("{\"block_destruction_enabled\": \"no\"}").blockDestructionEnabledValue(),
                "a wrongly typed value cannot disable the feature");
    }

    @Test
    void theSwitchIsPersistedTogetherWithTheOtherSettings() throws Exception {
        Path file = root.resolve(ArgConfig.FILE_NAME);
        ArgConfig original = new ArgConfig(false, false, false, false);

        ArgConfig.write(file, original);

        String written = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(written.contains("block_destruction_enabled"), "the key is present for a player to edit");
        ArgConfig read = ArgConfig.read(file);
        assertFalse(read.blockDestructionEnabledValue());
        assertFalse(read.toggleAimingValue());
        assertFalse(read.hudEnabledValue());
        assertFalse(read.bulletHolesEnabledValue());
    }

    @Test
    void theLiveSwitchCanBeChangedAndRestoredWithoutTouchingTheOtherSettings() {
        boolean aiming = ArgConfig.toggleAiming();
        boolean hud = ArgConfig.hudEnabled();
        boolean bulletHoles = ArgConfig.bulletHolesEnabled();
        try {
            ArgConfig.setBlockDestructionEnabled(false);
            assertFalse(ArgConfig.blockDestructionEnabled(), "the server reads this before touching a counter");
            assertTrue(aiming == ArgConfig.toggleAiming());
            assertTrue(hud == ArgConfig.hudEnabled());
            assertTrue(bulletHoles == ArgConfig.bulletHolesEnabled());
        } finally {
            ArgConfig.setBlockDestructionEnabled(ArgConfig.DEFAULT_BLOCK_DESTRUCTION_ENABLED);
        }
    }
}
