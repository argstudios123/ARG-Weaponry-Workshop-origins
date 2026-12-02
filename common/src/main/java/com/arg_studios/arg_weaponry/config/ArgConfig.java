package com.arg_studios.arg_weaponry.config;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.platform.Services;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;


public final class ArgConfig {

    /** The directory below the game directory that holds configuration files. */
    public static final String CONFIG_DIRECTORY = "config";

    /** The file name of the global configuration. */
    public static final String FILE_NAME = "arg_weaponry.json";

    /** The documented default of {@code toggle_aiming}. */
    public static final boolean DEFAULT_TOGGLE_AIMING = true;

    /**
     * The documented default of {@code hud_enabled}.
     *
     * <p>The weapon HUD is on by default: it is the only place the player sees how much ammunition is loaded, and a weapon
     * that silently shows nothing would look broken. Turning it off affects nothing else - firing, reloading, aiming and the
     * animation system are untouched.</p>
     */
    public static final boolean DEFAULT_HUD_ENABLED = true;

    /**
     * The documented default of {@code bullet_holes_enabled}.
     *
     * <p>Bullet holes are a presentation feature that content packs already describe in detail, so the global switch is on
     * by default. It is checked before any packet is sent and again before any decal, particle or sound is created, and a
     * weapon JSON can never override it.</p>
     */
    public static final boolean DEFAULT_BULLET_HOLES_ENABLED = true;

    /**
     * The documented default of {@code block_destruction_enabled}.
     *
     * <p>Block Destruction is an opt-in weapon feature described by content packs, so the global switch is on by default:
     * a weapon that declares a valid {@code block_destruction} entry keeps working after this option is introduced. The
     * switch is checked on the server before any counter is read or updated; a weapon JSON can never override it.</p>
     */
    public static final boolean DEFAULT_BLOCK_DESTRUCTION_ENABLED = true;

    private static final String TOGGLE_AIMING_KEY = "toggle_aiming";

    private static final String HUD_ENABLED_KEY = "hud_enabled";

    private static final String BULLET_HOLES_ENABLED_KEY = "bullet_holes_enabled";

    private static final String BLOCK_DESTRUCTION_ENABLED_KEY = "block_destruction_enabled";

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().create();

    private static volatile ArgConfig current =
            new ArgConfig(DEFAULT_TOGGLE_AIMING, DEFAULT_HUD_ENABLED, DEFAULT_BULLET_HOLES_ENABLED,
                    DEFAULT_BLOCK_DESTRUCTION_ENABLED);

    /** The file the live instance was loaded from, or {@code null} until {@link #load()} ran. */
    private static Path loadedFile;

    private final boolean toggleAiming;
    private final boolean hudEnabled;
    private final boolean bulletHolesEnabled;
    private final boolean blockDestructionEnabled;

    /**
     * @param toggleAiming whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     */
    public ArgConfig(boolean toggleAiming) {
        this(toggleAiming, DEFAULT_HUD_ENABLED, DEFAULT_BULLET_HOLES_ENABLED, DEFAULT_BLOCK_DESTRUCTION_ENABLED);
    }

    /**
     * @param toggleAiming whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled   whether the weapon HUD may draw
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled) {
        this(toggleAiming, hudEnabled, DEFAULT_BULLET_HOLES_ENABLED, DEFAULT_BLOCK_DESTRUCTION_ENABLED);
    }

    /**
     * @param toggleAiming       whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled         whether the weapon HUD may draw
     * @param bulletHolesEnabled whether the Bullet Holes system may create decals, particles and sounds
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled) {
        this(toggleAiming, hudEnabled, bulletHolesEnabled, DEFAULT_BLOCK_DESTRUCTION_ENABLED);
    }

    /**
     * @param toggleAiming            whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled              whether the weapon HUD may draw
     * @param bulletHolesEnabled      whether the Bullet Holes system may create decals, particles and sounds
     * @param blockDestructionEnabled whether Block Destruction may count impacts or remove blocks
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled,
                     boolean blockDestructionEnabled) {
        this.toggleAiming = toggleAiming;
        this.hudEnabled = hudEnabled;
        this.bulletHolesEnabled = bulletHolesEnabled;
        this.blockDestructionEnabled = blockDestructionEnabled;
    }

    /** @return the defaults, i.e. the configuration used before a file was loaded. */
    public static ArgConfig defaults() {
        return new ArgConfig(DEFAULT_TOGGLE_AIMING, DEFAULT_HUD_ENABLED, DEFAULT_BULLET_HOLES_ENABLED,
                DEFAULT_BLOCK_DESTRUCTION_ENABLED);
    }

    /** @return the live configuration, never {@code null}. */
    public static ArgConfig current() {
        return current;
    }

    /** @return whether right-click toggles aiming instead of being held. */
    public static boolean toggleAiming() {
        return current.toggleAiming;
    }

    /** @return the value of this instance's {@code toggle_aiming}. */
    public boolean toggleAimingValue() {
        return toggleAiming;
    }

    /** @return whether the weapon HUD may draw; read every frame, so a change applies immediately. */
    public static boolean hudEnabled() {
        return current.hudEnabled;
    }

    /** @return the value of this instance's {@code hud_enabled}. */
    public boolean hudEnabledValue() {
        return hudEnabled;
    }

    /** @return whether the Bullet Holes system may create decals, particles and sounds. */
    public static boolean bulletHolesEnabled() {
        return current.bulletHolesEnabled;
    }

    /** @return the value of this instance's {@code bullet_holes_enabled}. */
    public boolean bulletHolesEnabledValue() {
        return bulletHolesEnabled;
    }

    /**
     * @return whether Block Destruction is globally enabled. The server checks this before reading or updating a
     *         counter, so a disabled switch produces no destruction processing at all.
     */
    public static boolean blockDestructionEnabled() {
        return current.blockDestructionEnabled;
    }

    /** @return the value of this instance's {@code block_destruction_enabled}. */
    public boolean blockDestructionEnabledValue() {
        return blockDestructionEnabled;
    }

    /**
     * Changes the live value and persists it immediately.
     *
     * <p>The new value is visible to {@link #toggleAiming()} on the next call, which is what lets the aiming input
     * handler switch behaviour without a game restart.</p>
     *
     * @param toggleAiming the new value
     */
    public static synchronized void setToggleAiming(boolean toggleAiming) {
        current = new ArgConfig(toggleAiming, current.hudEnabled, current.bulletHolesEnabled,
                current.blockDestructionEnabled);
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * Changes whether the weapon HUD draws and persists it immediately.
     *
     * <p>The renderer reads {@link #hudEnabled()} every frame, so the change is visible on the next frame without a restart.
     * The other setting is preserved.</p>
     *
     * @param hudEnabled the new value
     */
    public static synchronized void setHudEnabled(boolean hudEnabled) {
        current = new ArgConfig(current.toggleAiming, hudEnabled, current.bulletHolesEnabled,
                current.blockDestructionEnabled);
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * Changes whether Bullet Holes are enabled and persists it immediately.
     *
     * <p>The next impact packet and the next rendered frame both read {@link #bulletHolesEnabled()}, so turning the switch
     * off removes every existing decal on the next client tick. No weapon JSON can override this value.</p>
     *
     * @param bulletHolesEnabled the new value
     */
    public static synchronized void setBulletHolesEnabled(boolean bulletHolesEnabled) {
        current = new ArgConfig(current.toggleAiming, current.hudEnabled, bulletHolesEnabled,
                current.blockDestructionEnabled);
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * Changes the global Block Destruction switch and persists it immediately.
     *
     * <p>The server reads {@link #blockDestructionEnabled()} before it resolves a weapon's threshold or touches a
     * counter. Turning it off therefore stops every destruction path on the next shot, including counters; turning it
     * back on resumes the normal per-weapon configuration. No weapon JSON can override this value.</p>
     *
     * @param blockDestructionEnabled the new value
     */
    public static synchronized void setBlockDestructionEnabled(boolean blockDestructionEnabled) {
        current = new ArgConfig(current.toggleAiming, current.hudEnabled, current.bulletHolesEnabled,
                blockDestructionEnabled);
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * Loads the configuration from the game directory.
     *
     * <p>Called once by the shared bootstrap during mod initialisation, before any client tick can read the value.
     * Safe to call again: the file is re-read and the live instance replaced.</p>
     */
    public static synchronized void load() {
        Path file = configFile();
        loadedFile = file;
        current = read(file);
        Constants.LOG.info("[ARG] Global configuration: toggle_aiming={}, hud_enabled={}, bullet_holes_enabled={}, "
                        + "block_destruction_enabled={} ({})",
                current.toggleAiming, current.hudEnabled, current.bulletHolesEnabled,
                current.blockDestructionEnabled, file);
    }

    /** Re-reads the file the live instance came from; does nothing before {@link #load()} ran. */
    public static synchronized void reload() {
        if (loadedFile == null) {
            return;
        }
        current = read(loadedFile);
    }

    /** @return {@code <game directory>/config/arg_weaponry.json}; never {@code null}. */
    public static Path configFile() {
        return Services.GAME_DIRECTORY.getGameDirectory().resolve(CONFIG_DIRECTORY).resolve(FILE_NAME);
    }

    /**
     * Reads a configuration file, creating it with the defaults when it does not exist.
     *
     * @param file the file to read
     * @return the parsed configuration, or {@link #defaults()} when the file is missing or unusable
     */
    public static ArgConfig read(Path file) {
        if (file == null) {
            return defaults();
        }
        if (!Files.isRegularFile(file)) {
            ArgConfig created = defaults();
            write(file, created);
            return created;
        }
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] The global configuration '{}' could not be read: {}; the defaults are used "
                    + "and the file is left untouched", file, exception.getMessage());
            return defaults();
        }
    }

    /**
     * Parses a configuration document.
     *
     * @param text the file content
     * @return the parsed configuration, or {@link #defaults()} when the document is not usable
     */
    public static ArgConfig parse(String text) {
        JsonElement parsed;
        try {
            parsed = JsoncReader.parse(text);
        } catch (JsoncReader.JsoncException exception) {
            Constants.LOG.warn("[ARG] The global configuration is not valid JSON: {}; the defaults are used",
                    exception.describe());
            return defaults();
        }
        if (!parsed.isJsonObject()) {
            Constants.LOG.warn("[ARG] The global configuration must be a JSON object; the defaults are used");
            return defaults();
        }
        JsonObject root = parsed.getAsJsonObject();
        // Each key is read on its own, so a file written by an older build - or by hand with only some of the keys -
        // keeps the other values' documented defaults instead of resetting the whole document.
        return new ArgConfig(flag(root, TOGGLE_AIMING_KEY, DEFAULT_TOGGLE_AIMING),
                flag(root, HUD_ENABLED_KEY, DEFAULT_HUD_ENABLED),
                flag(root, BULLET_HOLES_ENABLED_KEY, DEFAULT_BULLET_HOLES_ENABLED),
                flag(root, BLOCK_DESTRUCTION_ENABLED_KEY, DEFAULT_BLOCK_DESTRUCTION_ENABLED));
    }

    /**
     * Reads one boolean property.
     *
     * @param root     the document
     * @param key      the property name
     * @param fallback the documented default
     * @return the value as written, or {@code fallback} when it is absent or unusable
     */
    private static boolean flag(JsonObject root, String key, boolean fallback) {
        JsonElement value = root.get(key);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            Constants.LOG.warn("[ARG] '{}' must be true or false, but the configuration declares {}; the default "
                    + "({}) is used", key, value, fallback);
            return fallback;
        }
        return value.getAsBoolean();
    }

    /**
     * Writes a configuration file, creating the directory if needed.
     *
     * @param file   the target file
     * @param config the configuration to write
     */
    public static void write(Path file, ArgConfig config) {
        if (file == null) {
            return;
        }
        JsonObject root = new JsonObject();
        root.addProperty(TOGGLE_AIMING_KEY, config == null ? DEFAULT_TOGGLE_AIMING : config.toggleAiming);
        root.addProperty(HUD_ENABLED_KEY, config == null ? DEFAULT_HUD_ENABLED : config.hudEnabled);
        root.addProperty(BULLET_HOLES_ENABLED_KEY,
                config == null ? DEFAULT_BULLET_HOLES_ENABLED : config.bulletHolesEnabled);
        root.addProperty(BLOCK_DESTRUCTION_ENABLED_KEY,
                config == null ? DEFAULT_BLOCK_DESTRUCTION_ENABLED : config.blockDestructionEnabled);
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, WRITER.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] The global configuration '{}' could not be written: {}", file,
                    exception.getMessage());
        }
    }

    @Override
    public String toString() {
        return "ArgConfig{toggle_aiming=" + toggleAiming + ", hud_enabled=" + hudEnabled
                + ", bullet_holes_enabled=" + bulletHolesEnabled
                + ", block_destruction_enabled=" + blockDestructionEnabled + "}";
    }
}
