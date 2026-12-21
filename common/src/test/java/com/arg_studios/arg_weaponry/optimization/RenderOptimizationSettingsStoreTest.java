package com.arg_studios.arg_weaponry.optimization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The render optimization's own settings file: defaults, partial files, bad values and the kill switch.
 */
class RenderOptimizationSettingsStoreTest {

    @TempDir
    Path gameDirectory;

    @AfterEach
    void clearProperty() {
        System.clearProperty(RenderOptimizationSettingsStore.KILL_SWITCH_PROPERTY);
    }

    @Test
    void missingFileIsWrittenWithTheDefaults() throws Exception {
        RenderOptimizationSettings loaded = RenderOptimizationSettingsStore.loadOrCreate(gameDirectory);

        assertEquals(RenderOptimizationSettings.DEFAULTS, loaded);
        Path file = RenderOptimizationSettingsStore.file(gameDirectory);
        assertTrue(Files.isRegularFile(file));
        assertEquals(RenderOptimizationSettings.DEFAULTS,
                RenderOptimizationSettingsStore.parse(Files.readString(file, StandardCharsets.UTF_8)));
    }

    @Test
    void everyValueSurvivesARoundTrip() throws Exception {
        RenderOptimizationSettings custom = new RenderOptimizationSettings(true, false, false, 0.125, true, true, 500, true);

        assertEquals(custom, RenderOptimizationSettingsStore.parse(RenderOptimizationSettingsStore.toJson(custom)));
    }

    @Test
    void missingKeysTakeTheirDefault() throws Exception {
        RenderOptimizationSettings parsed = RenderOptimizationSettingsStore.parse("{ \"sodium_fast_vertex_writing\": false }");

        assertFalse(parsed.fastVertexWriting());
        assertEquals(RenderOptimizationSettings.DEFAULTS.enabled(), parsed.enabled());
        assertEquals(RenderOptimizationSettings.DEFAULTS.shadowSkipSmallParts(), parsed.shadowSkipSmallParts());
        assertEquals(RenderOptimizationSettings.DEFAULTS.shadowMinPartSize(), parsed.shadowMinPartSize());
        assertEquals(RenderOptimizationSettings.DEFAULTS.shadowSkipWeapons(), parsed.shadowSkipWeapons());
        assertEquals(RenderOptimizationSettings.DEFAULTS.vboEnabled(), parsed.vboEnabled());
        assertEquals(RenderOptimizationSettings.DEFAULTS.vboMinTriangles(), parsed.vboMinTriangles());
    }

    @Test
    void theGpuPathPausesForShaderPacksUnlessAskedNotTo() throws Exception {
        assertFalse(RenderOptimizationSettings.DEFAULTS.vboWithShaderPacks());
        assertFalse(RenderOptimizationSettingsStore.parse("{ \"vbo_rendering\": { \"enabled\": true } }")
                .vboWithShaderPacks());
        assertTrue(RenderOptimizationSettingsStore.parse(
                "{ \"vbo_rendering\": { \"allow_with_shader_packs\": true } }").vboWithShaderPacks());
    }

    @Test
    void theGpuPathIsOffUnlessSwitchedOn() throws Exception {
        assertFalse(RenderOptimizationSettings.DEFAULTS.vboEnabled());
        RenderOptimizationSettings parsed = RenderOptimizationSettingsStore.parse(
                "{ \"vbo_rendering\": { \"enabled\": true, \"min_triangles\": 200 } }");
        assertTrue(parsed.vboEnabled());
        assertEquals(200, parsed.vboMinTriangles());
    }

    @Test
    void theTriangleThresholdIsKeptInRange() throws Exception {
        assertEquals(RenderOptimizationSettings.MIN_VBO_MIN_TRIANGLES, RenderOptimizationSettingsStore.parse(
                "{ \"vbo_rendering\": { \"min_triangles\": -5 } }").vboMinTriangles());
        assertEquals(RenderOptimizationSettings.MAX_VBO_MIN_TRIANGLES, RenderOptimizationSettingsStore.parse(
                "{ \"vbo_rendering\": { \"min_triangles\": 1e12 } }").vboMinTriangles());
        assertEquals(RenderOptimizationSettings.DEFAULT_VBO_MIN_TRIANGLES, RenderOptimizationSettingsStore.parse(
                "{ \"vbo_rendering\": { \"min_triangles\": \"many\" } }").vboMinTriangles());
    }

    @Test
    void aFileFromTheFirstVersionGainsTheNewKeysAndKeepsItsValues() throws Exception {
        Path file = RenderOptimizationSettingsStore.file(gameDirectory);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{ \"enabled\": true, \"sodium_fast_vertex_writing\": false, \"iris_shadow_pass\": "
                + "{ \"skip_small_parts\": false, \"min_part_size_blocks\": 0.1, \"skip_weapons_entirely\": true } }",
                StandardCharsets.UTF_8);

        RenderOptimizationSettings loaded = RenderOptimizationSettingsStore.loadOrCreate(gameDirectory);

        assertFalse(loaded.fastVertexWriting());
        assertFalse(loaded.shadowSkipSmallParts());
        assertEquals(0.1, loaded.shadowMinPartSize());
        assertTrue(loaded.shadowSkipWeapons());
        String rewritten = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(RenderOptimizationSettingsStore.hasEveryKey(rewritten));
        assertEquals(loaded, RenderOptimizationSettingsStore.parse(rewritten));
    }

    @Test
    void aCompleteFileIsNotRewritten() throws Exception {
        Path file = RenderOptimizationSettingsStore.file(gameDirectory);
        Files.createDirectories(file.getParent());
        String text = "// my comment\n" + RenderOptimizationSettingsStore.toJson(RenderOptimizationSettings.DEFAULTS);
        Files.writeString(file, text, StandardCharsets.UTF_8);

        RenderOptimizationSettingsStore.loadOrCreate(gameDirectory);

        assertEquals(text, Files.readString(file, StandardCharsets.UTF_8));
    }

    @Test
    void commentsAreAllowed() throws Exception {
        RenderOptimizationSettings parsed = RenderOptimizationSettingsStore.parse(
                "{\n  // turn everything off\n  \"enabled\": false\n}");

        assertFalse(parsed.enabled());
    }

    @Test
    void mistypedValuesFallBackInsteadOfFailing() throws Exception {
        RenderOptimizationSettings parsed = RenderOptimizationSettingsStore.parse(
                "{ \"enabled\": \"yes\", \"iris_shadow_pass\": { \"min_part_size_blocks\": \"big\" } }");

        assertEquals(RenderOptimizationSettings.DEFAULTS, parsed);
    }

    @Test
    void partSizeIsKeptInASafeRange() throws Exception {
        assertEquals(RenderOptimizationSettings.MAX_SHADOW_MIN_PART_SIZE, RenderOptimizationSettingsStore.parse(
                "{ \"iris_shadow_pass\": { \"min_part_size_blocks\": 40 } }").shadowMinPartSize());
        assertEquals(RenderOptimizationSettings.DEFAULT_SHADOW_MIN_PART_SIZE, RenderOptimizationSettingsStore.parse(
                "{ \"iris_shadow_pass\": { \"min_part_size_blocks\": -1 } }").shadowMinPartSize());
    }

    @Test
    void anUnreadableFileFallsBackToTheDefaultsAndIsLeftAlone() throws Exception {
        Path file = RenderOptimizationSettingsStore.file(gameDirectory);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{ not json", StandardCharsets.UTF_8);

        assertEquals(RenderOptimizationSettings.DEFAULTS, RenderOptimizationSettingsStore.loadOrCreate(gameDirectory));
        assertEquals("{ not json", Files.readString(file, StandardCharsets.UTF_8));
    }

    @Test
    void theKillSwitchTurnsEverythingOff() {
        System.setProperty(RenderOptimizationSettingsStore.KILL_SWITCH_PROPERTY, "false");

        assertEquals(RenderOptimizationSettings.DISABLED, RenderOptimizationSettingsStore.loadOrCreate(gameDirectory));
        assertFalse(Files.exists(RenderOptimizationSettingsStore.file(gameDirectory)));
    }

    @Test
    void onlyAnExplicitFalseIsAKillSwitch() {
        assertTrue(RenderOptimizationSettingsStore.isKilledByProperty("false"));
        assertTrue(RenderOptimizationSettingsStore.isKilledByProperty(" FALSE "));
        assertFalse(RenderOptimizationSettingsStore.isKilledByProperty(null));
        assertFalse(RenderOptimizationSettingsStore.isKilledByProperty("true"));
        assertFalse(RenderOptimizationSettingsStore.isKilledByProperty("0"));
    }
}
