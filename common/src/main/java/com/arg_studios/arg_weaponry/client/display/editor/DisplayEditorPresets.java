package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.platform.Services;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Named display-transform presets for the in-game editor.
 *
 * <p>Stored in {@code config/arg_weaponry_display_presets.json} under the game directory. Applying a
 * preset only writes the editor's working copy; Export is still required to produce a display document.</p>
 */
public final class DisplayEditorPresets {

    public static final String FILE_NAME = "arg_weaponry_display_presets.json";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private DisplayEditorPresets() {
    }

    /**
     * One saved transform.
     *
     * @param name   the preset name
     * @param values nine numbers: TX TY TZ RX RY RZ SX SY SZ
     */
    public record Preset(String name, float[] values) {

        public Preset {
            name = name == null ? "" : name.trim();
            values = values == null ? DisplayEditorValues.neutral() : values.clone();
        }
    }

    /** @return the config file, or {@code null} when the game directory is unknown */
    public static Path path() {
        Path game = Services.GAME_DIRECTORY.getGameDirectory();
        return game == null ? null : pathFor(game);
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return {@code <game>/config/arg_weaponry_display_presets.json}
     */
    public static Path pathFor(Path gameDirectory) {
        return gameDirectory.resolve("config").resolve(FILE_NAME);
    }

    /** @return every stored preset, empty when the file is missing */
    public static List<Preset> load() {
        return load(path());
    }

    /**
     * @param file the presets file
     * @return every stored preset
     */
    public static List<Preset> load(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return List.of();
            }
            JsonArray array = parsed.getAsJsonObject().getAsJsonArray("presets");
            if (array == null) {
                return List.of();
            }
            List<Preset> presets = new ArrayList<>();
            for (JsonElement element : array) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject object = element.getAsJsonObject();
                String name = object.has("name") ? object.get("name").getAsString() : "";
                float[] values = DisplayEditorValues.neutral();
                read(object, "translation", values, DisplayEditorValues.TRANSLATION, 0.0F);
                read(object, "rotation", values, DisplayEditorValues.ROTATION, 0.0F);
                read(object, "scale", values, DisplayEditorValues.SCALE, 1.0F);
                if (!name.isBlank()) {
                    presets.add(new Preset(name, values));
                }
            }
            return List.copyOf(presets);
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] Could not read display presets: {}", exception.getMessage());
            return List.of();
        }
    }

    /**
     * @param presets the presets to write
     * @return whether the file was written
     */
    public static boolean save(List<Preset> presets) {
        return save(path(), presets);
    }

    /**
     * @param file    the presets file
     * @param presets the presets to write
     * @return whether the file was written
     */
    public static boolean save(Path file, List<Preset> presets) {
        if (file == null) {
            return false;
        }
        JsonArray array = new JsonArray();
        if (presets != null) {
            for (Preset preset : presets) {
                if (preset == null || preset.name().isBlank()) {
                    continue;
                }
                JsonObject object = new JsonObject();
                object.addProperty("name", preset.name());
                object.add("translation", vector(preset.values(), DisplayEditorValues.TRANSLATION));
                object.add("rotation", vector(preset.values(), DisplayEditorValues.ROTATION));
                object.add("scale", vector(preset.values(), DisplayEditorValues.SCALE));
                array.add(object);
            }
        }
        JsonObject root = new JsonObject();
        root.add("presets", array);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] Could not write display presets: {}", exception.getMessage());
            return false;
        }
    }

    private static void read(JsonObject object, String key, float[] target, int offset, float neutral) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonArray()) {
            for (int axis = 0; axis < 3; axis++) {
                target[offset + axis] = neutral;
            }
            return;
        }
        JsonArray array = element.getAsJsonArray();
        for (int axis = 0; axis < 3; axis++) {
            try {
                JsonElement value = array.size() > axis ? array.get(axis) : null;
                target[offset + axis] = value == null ? neutral : value.getAsFloat();
            } catch (RuntimeException exception) {
                target[offset + axis] = neutral;
            }
        }
    }

    private static JsonArray vector(float[] values, int offset) {
        JsonArray array = new JsonArray();
        for (int axis = 0; axis < 3; axis++) {
            array.add(values[offset + axis]);
        }
        return array;
    }
}
