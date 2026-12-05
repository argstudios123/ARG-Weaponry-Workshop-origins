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

    /**
     * The documented default of {@code impact_effects.enabled}.
     *
     * <p>The environmental impact effects (block debris, material impacts, water and lava splashes) are a presentation
     * feature, so the global switch is on by default. It is checked on the server <em>before</em> any impact is resolved
     * or broadcast, so a disabled switch produces no packets and no particles at all. No content-pack JSON can override
     * it, and it never affects damage, cadence, movement, hitscan, Bullet Holes or Block Destruction.</p>
     */
    public static final boolean DEFAULT_IMPACT_EFFECTS_ENABLED = true;

    private static final String TOGGLE_AIMING_KEY = "toggle_aiming";

    private static final String HUD_ENABLED_KEY = "hud_enabled";

    private static final String BULLET_HOLES_ENABLED_KEY = "bullet_holes_enabled";

    private static final String BLOCK_DESTRUCTION_ENABLED_KEY = "block_destruction_enabled";

    /**
     * The logical property path {@code impact_effects.enabled}.
     *
     * <p>The rest of this file uses flat boolean keys, so the value is <em>written</em> as the flat
     * {@code impact_effects_enabled} key, exactly like the other switches. Both spellings are <em>read</em>: the nested
     * object is honoured when a player (or the documentation) uses the logical path, and the flat key is honoured
     * otherwise. When both are present the nested object wins, so the logical path is never silently ignored.</p>
     */
    private static final String IMPACT_EFFECTS_KEY = "impact_effects";

    private static final String IMPACT_EFFECTS_ENABLED_KEY = "impact_effects_enabled";

    private static final String IMPACT_EFFECTS_ENABLED_NESTED_KEY = "enabled";

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().create();

    private static volatile ArgConfig current =
            new ArgConfig(DEFAULT_TOGGLE_AIMING, DEFAULT_HUD_ENABLED, DEFAULT_BULLET_HOLES_ENABLED,
                    DEFAULT_BLOCK_DESTRUCTION_ENABLED, DEFAULT_IMPACT_EFFECTS_ENABLED);

    /** The file the live instance was loaded from, or {@code null} until {@link #load()} ran. */
    private static Path loadedFile;

    private final boolean toggleAiming;
    private final boolean hudEnabled;
    private final boolean bulletHolesEnabled;
    private final boolean blockDestructionEnabled;
    private final boolean impactEffectsEnabled;

    /**
     * @param toggleAiming whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     */
    public ArgConfig(boolean toggleAiming) {
        this(toggleAiming, DEFAULT_HUD_ENABLED, DEFAULT_BULLET_HOLES_ENABLED, DEFAULT_BLOCK_DESTRUCTION_ENABLED,
                DEFAULT_IMPACT_EFFECTS_ENABLED);
    }

    /**
     * @param toggleAiming whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled   whether the weapon HUD may draw
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled) {
        this(toggleAiming, hudEnabled, DEFAULT_BULLET_HOLES_ENABLED, DEFAULT_BLOCK_DESTRUCTION_ENABLED,
                DEFAULT_IMPACT_EFFECTS_ENABLED);
    }

    /**
     * @param toggleAiming       whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled         whether the weapon HUD may draw
     * @param bulletHolesEnabled whether the Bullet Holes system may create decals, particles and sounds
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled) {
        this(toggleAiming, hudEnabled, bulletHolesEnabled, DEFAULT_BLOCK_DESTRUCTION_ENABLED,
                DEFAULT_IMPACT_EFFECTS_ENABLED);
    }

    /**
     * @param toggleAiming            whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled              whether the weapon HUD may draw
     * @param bulletHolesEnabled      whether the Bullet Holes system may create decals, particles and sounds
     * @param blockDestructionEnabled whether Block Destruction may count impacts or remove blocks
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled,
                     boolean blockDestructionEnabled) {
        this(toggleAiming, hudEnabled, bulletHolesEnabled, blockDestructionEnabled, DEFAULT_IMPACT_EFFECTS_ENABLED);
    }

    /**
     * @param toggleAiming            whether one right-click toggles aiming ({@code true}) or aiming is held ({@code false})
     * @param hudEnabled              whether the weapon HUD may draw
     * @param bulletHolesEnabled      whether the Bullet Holes system may create decals, particles and sounds
     * @param blockDestructionEnabled whether Block Destruction may count impacts or remove blocks
     * @param impactEffectsEnabled    whether the environmental impact effects may spawn any particle
     */
    public ArgConfig(boolean toggleAiming, boolean hudEnabled, boolean bulletHolesEnabled,
                     boolean blockDestructionEnabled, boolean impactEffectsEnabled) {
        this.toggleAiming = toggleAiming;
        this.hudEnabled = hudEnabled;
        this.bulletHolesEnabled = bulletHolesEnabled;
        this.blockDestructionEnabled = blockDestructionEnabled;
        this.impactEffectsEnabled = impactEffectsEnabled;
    }

    /** @return the defaults, i.e. the configuration used before a file was loaded. */
    public static ArgConfig defaults() {
        return new ArgConfig(DEFAULT_TOGGLE_AIMING, DEFAULT_HUD_ENABLED, DEFAULT_BULLET_HOLES_ENABLED,
                DEFAULT_BLOCK_DESTRUCTION_ENABLED, DEFAULT_IMPACT_EFFECTS_ENABLED);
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
     * @return whether the environmental impact effects are globally enabled. The server checks this before it resolves a
     *         surface, resolves an override or broadcasts an impact, so a disabled switch produces no packets and no
     *         particles at all. Damage, cadence, movement, hitscan, Bullet Holes and Block Destruction are unaffected.
     */
    public static boolean impactEffectsEnabled() {
        return current.impactEffectsEnabled;
    }

    /** @return the value of this instance's logical {@code impact_effects.enabled}. */
    public boolean impactEffectsEnabledValue() {
        return impactEffectsEnabled;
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
                current.blockDestructionEnabled, current.impactEffectsEnabled);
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
                current.blockDestructionEnabled, current.impactEffectsEnabled);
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
                current.blockDestructionEnabled, current.impactEffectsEnabled);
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
                blockDestructionEnabled, current.impactEffectsEnabled);
        if (loadedFile != null) {
            write(loadedFile, current);
        }
    }

    /**
     * Changes the global impact-effects switch and persists it immediately.
     *
     * <p>The server reads {@link #impactEffectsEnabled()} before it resolves a block surface or a fluid impact, so
     * turning it off stops every particle this feature would spawn on the next shot. The other settings are preserved,
     * and nothing outside this feature is touched.</p>
     *
     * @param impactEffectsEnabled the new value
     */
    public static synchronized void setImpactEffectsEnabled(boolean impactEffectsEnabled) {
        current = new ArgConfig(current.toggleAiming, current.hudEnabled, current.bulletHolesEnabled,
                current.blockDestructionEnabled, impactEffectsEnabled);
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
                        + "block_destruction_enabled={}, impact_effects.enabled={} ({})",
                current.toggleAiming, current.hudEnabled, current.bulletHolesEnabled,
                current.blockDestructionEnabled, current.impactEffectsEnabled, file);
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
                flag(root, BLOCK_DESTRUCTION_ENABLED_KEY, DEFAULT_BLOCK_DESTRUCTION_ENABLED),
                impactEffectsFlag(root));
    }

    /**
     * Reads the impact-effects master switch from either accepted spelling.
     *
     * <p>The logical property path is {@code impact_effects.enabled}, so the nested object is read first. A file that
     * only carries the flat {@code impact_effects_enabled} key (the form this class writes) is honoured as well, and a
     * file that carries neither keeps the documented default. When both are present the nested object wins, so the
     * documented path is never silently overridden by a stale flat key.</p>
     *
     * @param root the document
     * @return the value as written, or {@link #DEFAULT_IMPACT_EFFECTS_ENABLED}
     */
    private static boolean impactEffectsFlag(JsonObject root) {
        JsonElement nested = root.get(IMPACT_EFFECTS_KEY);
        if (nested != null && !nested.isJsonNull()) {
            if (nested.isJsonObject()) {
                return flag(nested.getAsJsonObject(), IMPACT_EFFECTS_ENABLED_NESTED_KEY,
                        DEFAULT_IMPACT_EFFECTS_ENABLED);
            }
            Constants.LOG.warn("[ARG] '{}' must be an object with an 'enabled' property, but the configuration "
                    + "declares {}; the default ({}) is used for the nested form", IMPACT_EFFECTS_KEY, nested,
                    DEFAULT_IMPACT_EFFECTS_ENABLED);
        }
        return flag(root, IMPACT_EFFECTS_ENABLED_KEY, DEFAULT_IMPACT_EFFECTS_ENABLED);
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
        // Written in the file's established flat form. The documented logical path impact_effects.enabled is accepted
        // when reading, so both spellings keep working without changing the shape of this file.
        root.addProperty(IMPACT_EFFECTS_ENABLED_KEY,
                config == null ? DEFAULT_IMPACT_EFFECTS_ENABLED : config.impactEffectsEnabled);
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
                + ", block_destruction_enabled=" + blockDestructionEnabled
                + ", impact_effects.enabled=" + impactEffectsEnabled + "}";
    }
}
