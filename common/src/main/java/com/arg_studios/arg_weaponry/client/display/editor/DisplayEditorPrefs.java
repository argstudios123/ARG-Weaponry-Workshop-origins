package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.platform.Services;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Client-only display-editor preferences, stored under {@code config/}.
 *
 * <p>This file is the editor's own UI state. It is never mixed into a display document or a
 * content pack.</p>
 */
public final class DisplayEditorPrefs {

    public static final String FILE_NAME = "arg_weaponry_display_editor.json";

    /** Default gizmo opacity, 70%. */
    public static final float DEFAULT_GIZMO_OPACITY = 0.70F;

    public static final float MIN_GIZMO_OPACITY = 0.15F;

    public static final float MAX_GIZMO_OPACITY = 1.0F;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static float gizmoOpacity = DEFAULT_GIZMO_OPACITY;
    private static boolean perspective = true;
    private static boolean loaded;

    private DisplayEditorPrefs() {
    }

    /** @return the live gizmo opacity, loading the file once if needed */
    public static float gizmoOpacity() {
        ensureLoaded();
        return gizmoOpacity;
    }

    /**
     * @param opacity the opacity to store, clamped to {@link #MIN_GIZMO_OPACITY}..{@link #MAX_GIZMO_OPACITY}
     */
    public static void setGizmoOpacity(float opacity) {
        gizmoOpacity = clamp(opacity);
        save();
    }

    /** @return whether the preview uses a perspective camera */
    public static boolean perspective() {
        ensureLoaded();
        return perspective;
    }

    /**
     * @param value {@code true} for perspective, {@code false} for orthographic
     */
    public static void setPerspective(boolean value) {
        ensureLoaded();
        perspective = value;
        save();
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return {@code <game>/config/arg_weaponry_display_editor.json}
     */
    public static Path pathFor(Path gameDirectory) {
        return gameDirectory.resolve("config").resolve(FILE_NAME);
    }

    /**
     * Reads prefs from a file. Missing or malformed files keep the defaults.
     *
     * @param file the prefs file
     * @return the stored gizmo opacity
     */
    public static float loadGizmoOpacity(Path file) {
        return load(file).gizmoOpacity;
    }

    /**
     * @param file the prefs file
     * @return whether the stored camera is perspective (default {@code true})
     */
    public static boolean loadPerspective(Path file) {
        return load(file).perspective;
    }

    private record Stored(float gizmoOpacity, boolean perspective) {
    }

    private static Stored load(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            return new Stored(DEFAULT_GIZMO_OPACITY, true);
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return new Stored(DEFAULT_GIZMO_OPACITY, true);
            }
            JsonObject root = parsed.getAsJsonObject();
            float opacity = DEFAULT_GIZMO_OPACITY;
            JsonElement value = root.get("gizmo_opacity");
            if (value != null && value.isJsonPrimitive()) {
                opacity = clamp(value.getAsFloat());
            }
            boolean persp = true;
            JsonElement camera = root.get("perspective");
            if (camera != null && camera.isJsonPrimitive()) {
                persp = camera.getAsBoolean();
            }
            return new Stored(opacity, persp);
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] Could not read display editor prefs: {}", exception.getMessage());
            return new Stored(DEFAULT_GIZMO_OPACITY, true);
        }
    }

    /**
     * @param file    the prefs file
     * @param opacity the opacity to write
     * @return whether the file was written
     */
    public static boolean saveGizmoOpacity(Path file, float opacity) {
        return save(file, opacity, true);
    }

    /**
     * @param file         the prefs file
     * @param opacity      gizmo opacity
     * @param perspective  perspective camera
     * @return whether the file was written
     */
    public static boolean save(Path file, float opacity, boolean perspective) {
        if (file == null) {
            return false;
        }
        JsonObject root = new JsonObject();
        root.addProperty("gizmo_opacity", clamp(opacity));
        root.addProperty("perspective", perspective);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] Could not write display editor prefs: {}", exception.getMessage());
            return false;
        }
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path game = Services.GAME_DIRECTORY.getGameDirectory();
        Stored stored = load(game == null ? null : pathFor(game));
        gizmoOpacity = stored.gizmoOpacity;
        perspective = stored.perspective;
    }

    private static void save() {
        Path game = Services.GAME_DIRECTORY.getGameDirectory();
        if (game != null) {
            save(pathFor(game), gizmoOpacity, perspective);
        }
    }

    private static float clamp(float value) {
        if (!Float.isFinite(value)) {
            return DEFAULT_GIZMO_OPACITY;
        }
        return Math.max(MIN_GIZMO_OPACITY, Math.min(MAX_GIZMO_OPACITY, value));
    }
}
