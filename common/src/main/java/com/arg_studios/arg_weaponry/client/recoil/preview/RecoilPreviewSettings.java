package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Opacity settings for the sustained-recoil previewer only.
 *
 * <p>The live player file is {@code config/arg_weaponry_recoil_previewer.json}. The values packed in the jar live at
 * {@link #RESOURCE}. A missing or unreadable player file uses those shipped values, and a missing shipped resource uses
 * one hundred percent on every slider.</p>
 */
public final class RecoilPreviewSettings {

    /** Classpath resource packed in the mod jar. */
    public static final String RESOURCE = "/assets/arg_weaponry/recoil_previewer/default_settings.json";

    /** Path of that resource inside this repository, relative to the project root. */
    public static final String SOURCE_RELATIVE =
            "common/src/main/resources/assets/arg_weaponry/recoil_previewer/default_settings.json";

    /** Directory below the game directory that holds client configuration. */
    public static final String DIRECTORY = "config";

    /** Player-specific file name. */
    public static final String FILE_NAME = "arg_weaponry_recoil_previewer.json";

    /** Smallest slider value, in percent. */
    public static final int MIN_PERCENT = 1;

    /** Largest slider value, in percent. */
    public static final int MAX_PERCENT = 100;

    /** Smallest alpha the screen is allowed to use, so it cannot vanish. */
    public static final float MIN_ALPHA = 0.01F;

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static volatile Values cachedShipped;

    private RecoilPreviewSettings() {
    }

    /**
     * One complete opacity snapshot.
     *
     * @param globalOpacity     multiplies every layer
     * @param backgroundOpacity panel and background fills
     * @param elementOpacity    buttons, toggles, sliders, list rows and number boxes
     * @param textOpacity       every glyph
     */
    public record Values(int globalOpacity, int backgroundOpacity, int elementOpacity, int textOpacity) {

        public Values {
            globalOpacity = clampPercent(globalOpacity);
            backgroundOpacity = clampPercent(backgroundOpacity);
            elementOpacity = clampPercent(elementOpacity);
            textOpacity = clampPercent(textOpacity);
        }

        /** @return one hundred percent on every slider. */
        public static Values fallback() {
            return new Values(MAX_PERCENT, MAX_PERCENT, MAX_PERCENT, MAX_PERCENT);
        }

        /** @return this snapshot as the JSON object both files store. */
        public JsonObject toJson() {
            JsonObject root = new JsonObject();
            root.addProperty("global_opacity", globalOpacity);
            root.addProperty("background_opacity", backgroundOpacity);
            root.addProperty("element_opacity", elementOpacity);
            root.addProperty("text_opacity", textOpacity);
            return root;
        }

        /**
         * @param root a JSON object, may be {@code null}
         * @return the values it names, with missing keys filled from {@code defaults}
         */
        public static Values fromJson(JsonObject root, Values defaults) {
            Values fallback = defaults == null ? fallback() : defaults;
            if (root == null) {
                return fallback;
            }
            return new Values(
                    percent(root, "global_opacity", fallback.globalOpacity),
                    percent(root, "background_opacity", fallback.backgroundOpacity),
                    percent(root, "element_opacity", fallback.elementOpacity),
                    percent(root, "text_opacity", fallback.textOpacity));
        }

        /** @return {@code global × background}, never below {@link #MIN_ALPHA}. */
        public float backgroundAlpha() {
            return finalAlpha(backgroundOpacity);
        }

        /** @return {@code global × element}, never below {@link #MIN_ALPHA}. */
        public float elementAlpha() {
            return finalAlpha(elementOpacity);
        }

        /** @return {@code global × text}, never below {@link #MIN_ALPHA}. */
        public float textAlpha() {
            return finalAlpha(textOpacity);
        }

        private float finalAlpha(int specific) {
            return Math.max(MIN_ALPHA, (globalOpacity / 100.0F) * (specific / 100.0F));
        }

        private static int percent(JsonObject root, String key, int fallback) {
            Double value = JsonValues.asDouble(root.get(key));
            if (value == null || !Double.isFinite(value)) {
                return fallback;
            }
            return clampPercent((int) Math.round(value));
        }
    }

    /** @return {@code value} kept inside {@code 1}-{@code 100}. */
    public static int clampPercent(int value) {
        return Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, value));
    }

    /** @return the shipped defaults, loaded once from the jar (or the 100% fallback when the resource is missing). */
    public static Values shipped() {
        Values live = cachedShipped;
        if (live == null) {
            live = loadResource();
            cachedShipped = live;
        }
        return live;
    }

    /**
     * Replaces the in-memory shipped defaults. Reset reads this immediately; packing it into the next build still
     * requires writing the resource file.
     *
     * @param values the new defaults
     */
    public static synchronized void replaceShipped(Values values) {
        cachedShipped = values == null ? Values.fallback() : values;
    }

    /** Reloads the shipped defaults from the jar resource, discarding an in-memory replacement. */
    public static synchronized void reloadShipped() {
        cachedShipped = loadResource();
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return the player configuration file
     */
    public static Path file(Path gameDirectory) {
        return gameDirectory.resolve(DIRECTORY).resolve(FILE_NAME);
    }

    /**
     * Reads the player file, or the shipped defaults when it is missing or unusable.
     *
     * @param gameDirectory the Minecraft game directory
     * @return the values to show on the sliders
     */
    public static Values load(Path gameDirectory) {
        Values shipped = shipped();
        if (gameDirectory == null) {
            return shipped;
        }
        Path file = file(gameDirectory);
        if (!Files.isRegularFile(file)) {
            return shipped;
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            Parsed parsed = parseObject(text);
            if (parsed.object() == null) {
                Constants.LOG.warn("[ARG] Recoil previewer settings '{}' could not be read: {}; using shipped defaults",
                        file, parsed.error());
                return shipped;
            }
            return Values.fromJson(parsed.object(), shipped);
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] Recoil previewer settings '{}' could not be read: {}; using shipped defaults",
                    file, exception.getMessage());
            return shipped;
        }
    }

    /**
     * Writes the player file, creating the configuration directory when necessary.
     *
     * @param gameDirectory the Minecraft game directory
     * @param values        the values to persist
     * @return {@code true} when the file was written
     */
    public static boolean save(Path gameDirectory, Values values) {
        if (gameDirectory == null || values == null) {
            return false;
        }
        return write(file(gameDirectory), values);
    }

    /**
     * Writes {@code values} as JSON to {@code file}.
     *
     * @param file   the destination
     * @param values the values to persist
     * @return {@code true} when the file was written
     */
    public static boolean write(Path file, Values values) {
        if (file == null || values == null) {
            return false;
        }
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, WRITER.toJson(values.toJson()) + System.lineSeparator(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] Recoil previewer settings '{}' could not be written: {}",
                    file, exception.getMessage());
            return false;
        }
    }

    /**
     * Writes {@code values} as the shipped defaults.
     *
     * <p>In a development workspace this updates {@link #SOURCE_RELATIVE} so the next Gradle build packs the new
     * defaults. A copy is always written next to the live player file so a packaged jar still has a file the artist can
     * copy into the repository.</p>
     *
     * @param gameDirectory the Minecraft game directory, used for the config-side copy
     * @param values        the live settings to export
     * @return the path that should be committed (the source file when found, otherwise the config copy)
     */
    public static synchronized Path exportShipped(Path gameDirectory, Values values) {
        Values snapshot = values == null ? Values.fallback() : values;
        replaceShipped(snapshot);
        Path source = writableSourceFile().orElse(null);
        Path configCopy = gameDirectory == null ? null : file(gameDirectory);
        IOException sourceError = null;
        if (source != null) {
            if (write(source, snapshot)) {
                Constants.LOG.info("[ARG] Recoil previewer defaults exported to {} (ships with the next build)", source);
            } else {
                sourceError = new IOException("write failed");
                source = null;
            }
        }
        if (configCopy != null && (source == null || !configCopy.equals(source))) {
            write(configCopy, snapshot);
        }
        if (source != null) {
            return source;
        }
        if (sourceError != null) {
            Constants.LOG.warn("[ARG] The source recoil previewer defaults could not be written: {}",
                    sourceError.getMessage());
        }
        Constants.LOG.info("[ARG] Recoil previewer defaults exported to {} - copy it to {} to ship it",
                configCopy, SOURCE_RELATIVE);
        return configCopy;
    }

    /**
     * @return the repository resource file when the process is running from this project's Gradle run directory
     */
    public static Optional<Path> writableSourceFile() {
        Path current = Path.of("").toAbsolutePath().normalize();
        for (int depth = 0; depth < 8 && current != null; depth++) {
            Path candidate = current.resolve(SOURCE_RELATIVE);
            Path parent = candidate.getParent();
            if (parent != null && Files.isDirectory(parent)) {
                return Optional.of(candidate);
            }
            current = current.getParent();
        }
        return Optional.empty();
    }

    private static Values loadResource() {
        try (InputStream stream = RecoilPreviewSettings.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                Constants.LOG.warn("[ARG] Shipped recoil previewer defaults {} are missing; 100% is used", RESOURCE);
                return Values.fallback();
            }
            String text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            Parsed parsed = parseObject(text);
            if (parsed.object() == null) {
                Constants.LOG.warn("[ARG] Shipped recoil previewer defaults {} could not be read: {}; 100% is used",
                        RESOURCE, parsed.error());
                return Values.fallback();
            }
            return Values.fromJson(parsed.object(), Values.fallback());
        } catch (RuntimeException | IOException exception) {
            Constants.LOG.warn("[ARG] Shipped recoil previewer defaults {} could not be read: {}; 100% is used",
                    RESOURCE, exception.getMessage());
            return Values.fallback();
        }
    }

    private static Parsed parseObject(String text) {
        try {
            var element = JsoncReader.parse(text);
            if (element != null && element.isJsonObject()) {
                return new Parsed(element.getAsJsonObject(), null);
            }
            return new Parsed(null, "top-level value is not an object");
        } catch (JsoncReader.JsoncException | RuntimeException exception) {
            return new Parsed(null, exception.getMessage());
        }
    }

    private record Parsed(JsonObject object, String error) {
    }
}
