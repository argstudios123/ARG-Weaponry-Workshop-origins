package com.arg_studios.arg_weaponry.client.hud.editor;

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
 * Local, client-only persistence for the Ammo HUD Editor's own preferences.
 *
 * <p>Same architecture as the recoil previewer's window store: one small JSON file under {@code config/} in the game
 * directory, never sent over the network, and a malformed file falls back to the defaults instead of blocking the
 * editor. Only the inspector's independent UI scale is stored; HUD documents keep their existing JSON schema.</p>
 */
public final class WeaponHudEditorSettings {

    /** Directory below the game directory that holds client configuration. */
    public static final String DIRECTORY = "config";

    /** The dedicated file name. */
    public static final String FILE_NAME = "arg_weaponry_hud_editor.json";

    /** The scale a fresh editor uses. */
    public static final double DEFAULT_UI_SCALE = 1.0;

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().create();

    private WeaponHudEditorSettings() {
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return the settings file
     */
    public static Path file(Path gameDirectory) {
        return gameDirectory.resolve(DIRECTORY).resolve(FILE_NAME);
    }

    /**
     * Reads the stored inspector scale.
     *
     * @param gameDirectory the Minecraft game directory
     * @return the stored scale, or {@link #DEFAULT_UI_SCALE} when it is missing, unreadable or out of range
     */
    public static double loadUiScale(Path gameDirectory) {
        if (gameDirectory == null) {
            return DEFAULT_UI_SCALE;
        }
        Path file = file(gameDirectory);
        if (!Files.isRegularFile(file)) {
            return DEFAULT_UI_SCALE;
        }
        try {
            JsonElement parsed = JsoncReader.parse(Files.readString(file, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return DEFAULT_UI_SCALE;
            }
            Double stored = JsonValues.asDouble(parsed.getAsJsonObject().get("ui_scale"));
            if (stored == null || !Double.isFinite(stored)
                    || stored < WeaponHudEditorLayout.MIN_PANEL_SCALE || stored > WeaponHudEditorLayout.MAX_PANEL_SCALE) {
                return DEFAULT_UI_SCALE;
            }
            return stored;
        } catch (IOException | JsoncReader.JsoncException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The HUD editor settings '{}' could not be read: {}; using defaults",
                    file, exception.getMessage());
            return DEFAULT_UI_SCALE;
        }
    }

    /**
     * Writes the inspector scale, creating the configuration directory when necessary.
     *
     * @param gameDirectory the Minecraft game directory
     * @param uiScale       the scale to persist
     * @return {@code true} when the file was written
     */
    public static boolean saveUiScale(Path gameDirectory, double uiScale) {
        if (gameDirectory == null || !Double.isFinite(uiScale)) {
            return false;
        }
        JsonObject root = new JsonObject();
        root.addProperty("ui_scale", uiScale);
        Path file = file(gameDirectory);
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, WRITER.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The HUD editor settings '{}' could not be written: {}",
                    file, exception.getMessage());
            return false;
        }
    }
}
