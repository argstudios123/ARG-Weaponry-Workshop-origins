package com.arg_studios.arg_weaponry.config;

import com.arg_studios.arg_weaponry.Constants;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * The attachment interface's shipped display profile: the values the Default button restores and a first-time install
 * uses.
 *
 * <p>The live player configuration still lives in {@code config/arg_weaponry.json}. This profile is the built-in preset
 * packed inside the mod jar. The Display Settings "Profile" button overwrites it in a development workspace so the next
 * build ships the values the artist just tuned.</p>
 */
public final class AttachmentsUiProfile {

    /** Classpath resource that ships with the mod. */
    public static final String RESOURCE = "/assets/arg_weaponry/attachments/display_profile.json";

    /** Path of that resource inside this repository, relative to the project root. */
    public static final String SOURCE_RELATIVE =
            "common/src/main/resources/assets/arg_weaponry/attachments/display_profile.json";

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static volatile Values cached;

    private AttachmentsUiProfile() {
    }

    /**
     * One complete display-settings snapshot.
     *
     * @param scale             global zoom
     * @param elementScale      component scale
     * @param textureOpacity    backdrop material opacity
     * @param backgroundOpacity panel/surface opacity
     * @param elementOpacity    furniture opacity
     * @param font              font mode id
     * @param soundVolume       cue volume share
     */
    public record Values(double scale, double elementScale, double textureOpacity, double backgroundOpacity,
                         double elementOpacity, String font, double soundVolume) {

        public Values {
            scale = ArgConfig.clampScale(scale);
            elementScale = ArgConfig.clampElementScale(elementScale);
            textureOpacity = ArgConfig.clampOpacity(textureOpacity);
            backgroundOpacity = ArgConfig.clampBackgroundOpacity(backgroundOpacity);
            elementOpacity = ArgConfig.clampElementOpacity(elementOpacity);
            font = ArgConfig.clampFont(font);
            soundVolume = ArgConfig.clampSoundVolume(soundVolume);
        }

        /** @return the compile-time fallback used when the resource is missing. */
        public static Values fallback() {
            return new Values(ArgConfig.DEFAULT_ATTACHMENTS_UI_SCALE, ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_SCALE,
                    ArgConfig.DEFAULT_ATTACHMENTS_TEXTURE_OPACITY, ArgConfig.DEFAULT_ATTACHMENTS_BACKGROUND_OPACITY,
                    ArgConfig.DEFAULT_ATTACHMENTS_ELEMENT_OPACITY, ArgConfig.DEFAULT_ATTACHMENTS_FONT,
                    ArgConfig.DEFAULT_ATTACHMENTS_SOUND_VOLUME);
        }

        /** @return this snapshot as the JSON object the resource file stores. */
        public JsonObject toJson() {
            JsonObject root = new JsonObject();
            root.addProperty("scale", scale);
            root.addProperty("element_scale", elementScale);
            root.addProperty("texture_opacity", textureOpacity);
            root.addProperty("background_opacity", backgroundOpacity);
            root.addProperty("sound_volume", soundVolume);
            root.addProperty("element_opacity", elementOpacity);
            root.addProperty("font", font);
            return root;
        }

        /**
         * @param root a JSON object, may be {@code null}
         * @return the values it names, with missing keys filled from {@link #fallback()}
         */
        public static Values fromJson(JsonObject root) {
            Values fallback = fallback();
            if (root == null) {
                return fallback;
            }
            return new Values(
                    number(root, "scale", fallback.scale),
                    number(root, "element_scale", fallback.elementScale),
                    number(root, "texture_opacity", fallback.textureOpacity),
                    number(root, "background_opacity", fallback.backgroundOpacity),
                    number(root, "element_opacity", fallback.elementOpacity),
                    text(root, "font", fallback.font),
                    number(root, "sound_volume", fallback.soundVolume));
        }

        private static double number(JsonObject root, String key, double fallback) {
            if (!root.has(key) || !root.get(key).isJsonPrimitive() || !root.get(key).getAsJsonPrimitive().isNumber()) {
                return fallback;
            }
            return root.get(key).getAsDouble();
        }

        private static String text(JsonObject root, String key, String fallback) {
            if (!root.has(key) || !root.get(key).isJsonPrimitive() || !root.get(key).getAsJsonPrimitive().isString()) {
                return fallback;
            }
            return root.get(key).getAsString();
        }
    }

    /** @return the shipped profile, loaded once from the jar (or the fallback when the resource is missing). */
    public static Values shipped() {
        Values live = cached;
        if (live == null) {
            live = loadResource();
            cached = live;
        }
        return live;
    }

    /**
     * Replaces the in-memory shipped profile. The Default button reads this immediately; packing it into the next build
     * still requires writing the resource file.
     *
     * @param values the new profile
     */
    public static synchronized void replace(Values values) {
        cached = values == null ? Values.fallback() : values;
    }

    /** Reloads the profile from the jar resource, discarding an in-memory replacement. */
    public static synchronized void reload() {
        cached = loadResource();
    }

    /**
     * Writes {@code values} as the shipped profile.
     *
     * <p>In a development workspace this updates {@link #SOURCE_RELATIVE} so the next Gradle build packs the new defaults.
     * A copy is always written next to the live configuration so a packaged jar still has a file the artist can copy into
     * the repository.</p>
     *
     * @param values the live settings to export
     * @return the path that should be committed (the source file when found, otherwise the config copy)
     */
    public static synchronized Path export(Values values) {
        Values snapshot = values == null ? Values.fallback() : values;
        replace(snapshot);
        String json = WRITER.toJson(snapshot.toJson()) + System.lineSeparator();
        Path source = writableSourceFile().orElse(null);
        Path configCopy = configCopyFile();
        IOException sourceError = null;
        if (source != null) {
            try {
                Files.createDirectories(source.getParent());
                Files.writeString(source, json, StandardCharsets.UTF_8);
            } catch (IOException exception) {
                sourceError = exception;
                source = null;
            }
        }
        try {
            if (configCopy != null) {
                Files.createDirectories(configCopy.getParent());
                Files.writeString(configCopy, json, StandardCharsets.UTF_8);
            }
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] The attachment display profile could not be written to '{}': {}", configCopy,
                    exception.getMessage());
        }
        if (source != null) {
            Constants.LOG.info("[ARG] Attachment display profile exported to {} (ships with the next build)", source);
            return source;
        }
        if (sourceError != null) {
            Constants.LOG.warn("[ARG] The source display profile could not be written: {}", sourceError.getMessage());
        }
        Constants.LOG.info("[ARG] Attachment display profile exported to {} - copy it to {} to ship it",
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

    /** @return {@code <game>/config/arg_weaponry_display_profile.json}, or {@code null} before the config path exists. */
    public static Path configCopyFile() {
        try {
            Path config = ArgConfig.configFile();
            Path parent = config == null ? null : config.getParent();
            return parent == null ? null : parent.resolve("arg_weaponry_display_profile.json");
        } catch (RuntimeException ignored) {
            return Path.of("config", "arg_weaponry_display_profile.json");
        }
    }

    private static Values loadResource() {
        try (InputStream stream = AttachmentsUiProfile.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                Constants.LOG.warn("[ARG] Shipped attachment display profile {} is missing; compile-time defaults are used",
                        RESOURCE);
                return Values.fallback();
            }
            String text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            return Values.fromJson(root);
        } catch (RuntimeException | IOException exception) {
            Constants.LOG.warn("[ARG] Shipped attachment display profile {} could not be read: {}; compile-time defaults "
                    + "are used", RESOURCE, exception.getMessage());
            return Values.fallback();
        }
    }
}
