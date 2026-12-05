package com.arg_studios.arg_weaponry.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The global impact-effects master switch in {@code config/arg_weaponry.json}. */
class ArgConfigImpactEffectsTest {

    @TempDir
    Path root;

    @Test
    void theMasterSwitchDefaultsToOn() {
        assertTrue(ArgConfig.DEFAULT_IMPACT_EFFECTS_ENABLED);
        assertTrue(ArgConfig.parse("{}").impactEffectsEnabledValue());
        assertTrue(ArgConfig.defaults().impactEffectsEnabledValue());
    }

    @Test
    void aFileWithoutTheKeyKeepsTheDocumentedDefault() {
        ArgConfig config = ArgConfig.parse("{\"toggle_aiming\": false}");

        assertFalse(config.toggleAimingValue());
        assertTrue(config.impactEffectsEnabledValue(), "an older file must not silently disable impact effects");
    }

    @Test
    void theFlatKeyIsReadAsWritten() {
        assertFalse(ArgConfig.parse("{\"impact_effects_enabled\": false}").impactEffectsEnabledValue());
        assertTrue(ArgConfig.parse("{\"impact_effects_enabled\": true}").impactEffectsEnabledValue());
        assertTrue(ArgConfig.parse("{\"impact_effects_enabled\": \"no\"}").impactEffectsEnabledValue(),
                "a wrongly typed value cannot disable the feature");
    }

    @Test
    void theLogicalNestedPathIsRead() {
        assertFalse(ArgConfig.parse("{\"impact_effects\": {\"enabled\": false}}").impactEffectsEnabledValue());
        assertTrue(ArgConfig.parse("{\"impact_effects\": {\"enabled\": true}}").impactEffectsEnabledValue());
    }

    @Test
    void theNestedPathWinsOverTheFlatKey() {
        ArgConfig config = ArgConfig.parse(
                "{\"impact_effects_enabled\": true, \"impact_effects\": {\"enabled\": false}}");

        assertFalse(config.impactEffectsEnabledValue(),
                "the documented logical path must not be silently overridden by a stale flat key");
    }

    @Test
    void aWronglyTypedNestedObjectFallsBackToTheFlatKey() {
        ArgConfig config = ArgConfig.parse("{\"impact_effects\": \"off\", \"impact_effects_enabled\": false}");

        assertFalse(config.impactEffectsEnabledValue());
    }

    @Test
    void theSwitchIsPersistedTogetherWithTheOtherSettings() throws Exception {
        Path file = root.resolve(ArgConfig.FILE_NAME);
        ArgConfig original = new ArgConfig(true, true, true, true, false);

        ArgConfig.write(file, original);

        String written = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(written.contains("impact_effects_enabled"), "the key is present for a player to edit");
        assertFalse(ArgConfig.read(file).impactEffectsEnabledValue());
        assertTrue(ArgConfig.read(file).toggleAimingValue());
        assertTrue(ArgConfig.read(file).hudEnabledValue());
        assertTrue(ArgConfig.read(file).bulletHolesEnabledValue());
        assertTrue(ArgConfig.read(file).blockDestructionEnabledValue());
    }

    @Test
    void changingAnotherSwitchPreservesTheImpactSwitch() {
        try {
            ArgConfig.setImpactEffectsEnabled(false);
            ArgConfig.setHudEnabled(false);

            assertFalse(ArgConfig.impactEffectsEnabled(), "the other setters must not reset this one");
        } finally {
            ArgConfig.setImpactEffectsEnabled(ArgConfig.DEFAULT_IMPACT_EFFECTS_ENABLED);
            ArgConfig.setHudEnabled(ArgConfig.DEFAULT_HUD_ENABLED);
        }
    }

    @Test
    void theFourArgumentConstructorKeepsTheImpactDefault() {
        assertTrue(new ArgConfig(true, true, true, true).impactEffectsEnabledValue());
    }
}
