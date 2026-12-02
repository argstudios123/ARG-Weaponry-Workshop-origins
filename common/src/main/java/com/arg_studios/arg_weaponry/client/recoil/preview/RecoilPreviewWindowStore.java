package com.arg_studios.arg_weaponry.client.recoil.preview;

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
 * Local, client-only persistence for the previewer's window rectangle.
 *
 * <p>The file lives under {@code config/} in the game directory and is never sent over the network. Only the four
 * rectangle values are stored; a malformed file falls back to the default layout rather than preventing the screen
 * from opening.</p>
 */
public final class RecoilPreviewWindowStore {

    /** Directory below the game directory that holds client configuration. */
    public static final String DIRECTORY = "config";

    /** The dedicated file name. */
    public static final String FILE_NAME = "arg_weaponry_recoil_preview_window.json";

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().create();

    private RecoilPreviewWindowStore() {
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return the layout file
     */
    public static Path file(Path gameDirectory) {
        return gameDirectory.resolve(DIRECTORY).resolve(FILE_NAME);
    }

    /**
     * Reads the saved rectangle.
     *
     * @param gameDirectory the Minecraft game directory
     * @return the saved rectangle, or the default rectangle when the file is missing or unusable
     */
    public static RecoilPreviewWindowLayout.Bounds load(Path gameDirectory) {
        if (gameDirectory == null) {
            return defaultBounds();
        }
        Path file = file(gameDirectory);
        if (!Files.isRegularFile(file)) {
            return defaultBounds();
        }
        try {
            JsonElement parsed = JsoncReader.parse(Files.readString(file, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return defaultBounds();
            }
            JsonObject root = parsed.getAsJsonObject();
            Integer x = JsonValues.asInt(root.get("x"));
            Integer y = JsonValues.asInt(root.get("y"));
            Integer width = JsonValues.asInt(root.get("width"));
            Integer height = JsonValues.asInt(root.get("height"));
            if (x == null || y == null || width == null || height == null || width <= 0 || height <= 0) {
                return defaultBounds();
            }
            return new RecoilPreviewWindowLayout.Bounds(x, y, width, height);
        } catch (IOException | JsoncReader.JsoncException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The recoil previewer layout '{}' could not be read: {}; using defaults",
                    file, exception.getMessage());
            return defaultBounds();
        }
    }

    /** @return the default rectangle before any screen size is known. */
    public static RecoilPreviewWindowLayout.Bounds defaultBounds() {
        return new RecoilPreviewWindowLayout.Bounds(RecoilPreviewWindowLayout.SCREEN_MARGIN,
                RecoilPreviewWindowLayout.SCREEN_MARGIN, RecoilPreviewWindowLayout.DEFAULT_WIDTH,
                RecoilPreviewWindowLayout.DEFAULT_HEIGHT);
    }

    /**
     * Writes the rectangle, creating the configuration directory when necessary.
     *
     * @param gameDirectory the Minecraft game directory
     * @param bounds        the rectangle to persist
     * @return {@code true} when the file was written
     */
    public static boolean save(Path gameDirectory, RecoilPreviewWindowLayout.Bounds bounds) {
        if (gameDirectory == null || bounds == null) {
            return false;
        }
        JsonObject root = new JsonObject();
        root.addProperty("x", bounds.x());
        root.addProperty("y", bounds.y());
        root.addProperty("width", bounds.width());
        root.addProperty("height", bounds.height());
        Path file = file(gameDirectory);
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, WRITER.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The recoil previewer layout '{}' could not be written: {}",
                    file, exception.getMessage());
            return false;
        }
    }
}

