package com.arg_studios.arg_weaponry.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The global Bullet Holes master switch in {@code config/arg_weaponry.json}. */
class ArgConfigBulletHolesTest {

    @TempDir
    Path root;

    @Test
    void theMasterSwitchDefaultsToOn() {
        assertTrue(ArgConfig.DEFAULT_BULLET_HOLES_ENABLED);
        assertTrue(ArgConfig.parse("{}").bulletHolesEnabledValue());
        assertTrue(ArgConfig.defaults().bulletHolesEnabledValue());
    }

    @Test
    void aFileWithoutTheKeyKeepsTheDocumentedDefault() {
        ArgConfig config = ArgConfig.parse("{\"toggle_aiming\": false}");

        assertFalse(config.toggleAimingValue());
        assertTrue(config.bulletHolesEnabledValue(), "an older file must not silently disable bullet holes");
    }

    @Test
    void theSwitchIsReadAsWritten() {
        assertFalse(ArgConfig.parse("{\"bullet_holes_enabled\": false}").bulletHolesEnabledValue());
        assertTrue(ArgConfig.parse("{\"bullet_holes_enabled\": true}").bulletHolesEnabledValue());
        assertTrue(ArgConfig.parse("{\"bullet_holes_enabled\": \"no\"}").bulletHolesEnabledValue(),
                "a wrongly typed value cannot disable the feature");
    }

    @Test
    void theSwitchIsPersistedTogetherWithTheOtherSettings() throws Exception {
        Path file = root.resolve(ArgConfig.FILE_NAME);
        ArgConfig original = new ArgConfig(true, true, false);

        ArgConfig.write(file, original);

        String written = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(written.contains("bullet_holes_enabled"), "the key is present for a player to edit");
        assertFalse(ArgConfig.read(file).bulletHolesEnabledValue());
        assertTrue(ArgConfig.read(file).toggleAimingValue());
        assertTrue(ArgConfig.read(file).hudEnabledValue());
    }
}
