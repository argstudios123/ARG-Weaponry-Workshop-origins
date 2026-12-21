package com.arg_studios.arg_weaponry.optimization;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Reads and writes {@code config/arg_weaponry_render_optimization.json}.
 *
 * <p>The file is the feature's own: it is not part of the mod's main configuration, so editing or deleting it can never
 * affect another setting. A missing file is written with the defaults so it can be found and edited; a missing key takes its
 * default, and a file from an older version is written back with the new keys added and its existing values kept; an
 * unreadable file is reported once, left untouched, and the defaults are used. Comments are allowed, as in the mod's other JSON
 * files.</p>
 */
public final class RenderOptimizationSettingsStore {

    /** Directory below the game directory. */
    public static final String DIRECTORY = "config";

    /** File name inside {@link #DIRECTORY}. */
    public static final String FILE_NAME = "arg_weaponry_render_optimization.json";

    /** JVM property that, set to {@code false}, turns the whole feature off regardless of the file. */
    public static final String KILL_SWITCH_PROPERTY = "arg_weaponry.render_optimization";

    static final String KEY_ENABLED = "enabled";
    static final String KEY_FAST_VERTEX_WRITING = "sodium_fast_vertex_writing";
    static final String KEY_SHADOW_PASS = "iris_shadow_pass";
    static final String KEY_SHADOW_SKIP_SMALL_PARTS = "skip_small_parts";
    static final String KEY_SHADOW_MIN_PART_SIZE = "min_part_size_blocks";
    static final String KEY_SHADOW_SKIP_WEAPONS = "skip_weapons_entirely";
    static final String KEY_VBO = "vbo_rendering";
    static final String KEY_VBO_ENABLED = "enabled";
    static final String KEY_VBO_MIN_TRIANGLES = "min_triangles";
    static final String KEY_VBO_WITH_SHADER_PACKS = "allow_with_shader_packs";

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().create();

    private RenderOptimizationSettingsStore() {
    }

    /**
     * @param gameDirectory the game directory
     * @return the settings file
     */
    public static Path file(Path gameDirectory) {
        return gameDirectory.resolve(DIRECTORY).resolve(FILE_NAME);
    }

    /**
     * Loads the settings, writing the defaults first when the file does not exist yet.
     *
     * @param gameDirectory the game directory, may be {@code null} (then the defaults are used and nothing is written)
     * @return the settings, never {@code null}
     */
    public static RenderOptimizationSettings loadOrCreate(Path gameDirectory) {
        if (isKilledByProperty(System.getProperty(KILL_SWITCH_PROPERTY))) {
            Constants.LOG.info("[ARG] Render optimization is turned off by -D{}=false", KILL_SWITCH_PROPERTY);
            return RenderOptimizationSettings.DISABLED;
        }
        if (gameDirectory == null) {
            return RenderOptimizationSettings.DEFAULTS;
        }
        Path file = file(gameDirectory);
        if (!Files.isRegularFile(file)) {
            save(gameDirectory, RenderOptimizationSettings.DEFAULTS);
            return RenderOptimizationSettings.DEFAULTS;
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            RenderOptimizationSettings settings = parse(text);
            if (!hasEveryKey(text)) {
                // A file from an older version: write it back with the new keys added and every existing value kept.
                save(gameDirectory, settings);
            }
            return settings;
        } catch (IOException | JsoncReader.JsoncException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The render optimization settings '{}' could not be read: {}; using defaults",
                    file, exception.getMessage());
            return RenderOptimizationSettings.DEFAULTS;
        }
    }

    /**
     * @param value the value of the kill-switch property, may be {@code null}
     * @return {@code true} when the property asks for the feature to be off
     */
    static boolean isKilledByProperty(String value) {
        return value != null && value.trim().equalsIgnoreCase("false");
    }

    /**
     * Parses the file contents. Unknown keys are ignored, missing or mistyped keys take their default.
     *
     * @param text the file contents
     * @return the settings, never {@code null}
     * @throws JsoncReader.JsoncException when the text is not JSON
     */
    static RenderOptimizationSettings parse(String text) throws JsoncReader.JsoncException {
        JsonElement parsed = JsoncReader.parse(text);
        if (parsed == null || !parsed.isJsonObject()) {
            return RenderOptimizationSettings.DEFAULTS;
        }
        RenderOptimizationSettings defaults = RenderOptimizationSettings.DEFAULTS;
        JsonObject root = parsed.getAsJsonObject();
        JsonObject shadow = root.get(KEY_SHADOW_PASS) != null && root.get(KEY_SHADOW_PASS).isJsonObject()
                ? root.getAsJsonObject(KEY_SHADOW_PASS) : new JsonObject();
        JsonObject vbo = root.get(KEY_VBO) != null && root.get(KEY_VBO).isJsonObject()
                ? root.getAsJsonObject(KEY_VBO) : new JsonObject();
        Double minSize = JsonValues.asDouble(shadow.get(KEY_SHADOW_MIN_PART_SIZE));
        Double minTriangles = JsonValues.asDouble(vbo.get(KEY_VBO_MIN_TRIANGLES));
        return new RenderOptimizationSettings(
                bool(root.get(KEY_ENABLED), defaults.enabled()),
                bool(root.get(KEY_FAST_VERTEX_WRITING), defaults.fastVertexWriting()),
                bool(shadow.get(KEY_SHADOW_SKIP_SMALL_PARTS), defaults.shadowSkipSmallParts()),
                minSize == null ? defaults.shadowMinPartSize() : minSize,
                bool(shadow.get(KEY_SHADOW_SKIP_WEAPONS), defaults.shadowSkipWeapons()),
                bool(vbo.get(KEY_VBO_ENABLED), defaults.vboEnabled()),
                minTriangles == null || !Double.isFinite(minTriangles)
                        ? defaults.vboMinTriangles()
                        : (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, Math.round(minTriangles))),
                bool(vbo.get(KEY_VBO_WITH_SHADER_PACKS), defaults.vboWithShaderPacks()));
    }

    /**
     * @param text the file contents
     * @return whether every key this version knows is present, so the file needs no update
     * @throws JsoncReader.JsoncException when the text is not JSON
     */
    static boolean hasEveryKey(String text) throws JsoncReader.JsoncException {
        JsonElement parsed = JsoncReader.parse(text);
        if (parsed == null || !parsed.isJsonObject()) {
            return false;
        }
        JsonObject root = parsed.getAsJsonObject();
        return root.has(KEY_ENABLED) && root.has(KEY_FAST_VERTEX_WRITING)
                && hasKeys(root, KEY_SHADOW_PASS, KEY_SHADOW_SKIP_SMALL_PARTS, KEY_SHADOW_MIN_PART_SIZE,
                KEY_SHADOW_SKIP_WEAPONS)
                && hasKeys(root, KEY_VBO, KEY_VBO_ENABLED, KEY_VBO_MIN_TRIANGLES, KEY_VBO_WITH_SHADER_PACKS);
    }

    private static boolean hasKeys(JsonObject root, String section, String... keys) {
        JsonElement element = root.get(section);
        if (element == null || !element.isJsonObject()) {
            return false;
        }
        JsonObject object = element.getAsJsonObject();
        for (String key : keys) {
            if (!object.has(key)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Serialises the settings.
     *
     * @param settings the settings
     * @return the JSON text, ending with a line separator
     */
    static String toJson(RenderOptimizationSettings settings) {
        JsonObject root = new JsonObject();
        root.addProperty(KEY_ENABLED, settings.enabled());
        root.addProperty(KEY_FAST_VERTEX_WRITING, settings.fastVertexWriting());
        JsonObject shadow = new JsonObject();
        shadow.addProperty(KEY_SHADOW_SKIP_SMALL_PARTS, settings.shadowSkipSmallParts());
        shadow.addProperty(KEY_SHADOW_MIN_PART_SIZE, settings.shadowMinPartSize());
        shadow.addProperty(KEY_SHADOW_SKIP_WEAPONS, settings.shadowSkipWeapons());
        root.add(KEY_SHADOW_PASS, shadow);
        JsonObject vbo = new JsonObject();
        vbo.addProperty(KEY_VBO_ENABLED, settings.vboEnabled());
        vbo.addProperty(KEY_VBO_MIN_TRIANGLES, settings.vboMinTriangles());
        vbo.addProperty(KEY_VBO_WITH_SHADER_PACKS, settings.vboWithShaderPacks());
        root.add(KEY_VBO, vbo);
        return WRITER.toJson(root) + System.lineSeparator();
    }

    /**
     * Writes the settings.
     *
     * @param gameDirectory the game directory
     * @param settings      the settings
     * @return whether the file was written
     */
    public static boolean save(Path gameDirectory, RenderOptimizationSettings settings) {
        if (gameDirectory == null || settings == null) {
            return false;
        }
        Path file = file(gameDirectory);
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, toJson(settings), StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The render optimization settings '{}' could not be written: {}",
                    file, exception.getMessage());
            return false;
        }
    }

    private static boolean bool(JsonElement element, boolean fallback) {
        return JsonValues.isBoolean(element) ? element.getAsBoolean() : fallback;
    }
}
