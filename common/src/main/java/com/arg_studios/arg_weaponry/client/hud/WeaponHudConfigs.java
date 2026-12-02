package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackResources;
import com.arg_studios.arg_weaponry.platform.Services;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonElement;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Loads and caches the HUD documents of the content packs.
 *
 * <h2>Where a HUD lives</h2>
 * <p>A HUD is an ordinary pack resource below {@code assets/<namespace>/hud_ui/}, i.e.
 * {@code assets/arg_pack/hud_ui/default_pack_ui.json} - the directory {@code WeaponReferenceValidator} has always resolved
 * {@code custom_hud_ui} against. A weapon selects one with {@code hud_id} (or the older {@code custom_hud_ui}); the value is
 * either a bare name, which is looked up in every namespace the pack provides, or a full {@code namespace:name}
 * identifier, which is looked up in that namespace only.</p>
 *
 * <h2>Caching</h2>
 * <p>The rules are the ones the render caches already use: an entry remembers the file's size and modification time and is
 * re-read when they change, a miss is remembered once instead of being retried every frame, and {@link #clear()} - called
 * from the client resource-reload hook and after an editor export - forgets everything, including the misses.</p>
 *
 * <h2>Custom folder fallback</h2>
 * <p>When no pack provides the reference, {@link WeaponHudCustomFolder} is consulted. That is how a HUD exported through the
 * editor to {@code <gameDir>/arg_weapon_data/hud_ui/weapon_hud/} becomes available to a weapon without turning the folder
 * into a second content-pack format: the same parser reads the same schema. A pack document always wins, so existing
 * weapon-level references and bundled HUDs keep their exact behaviour.</p>
 *
 * <h2>Failure policy</h2>
 * <p>Every failure is a warning, never an error: a weapon whose HUD cannot be read keeps working and gets the built-in
 * default HUD, which needs no pack file at all. The diagnostics name the value the weapon wrote and every path that was
 * tried, so a creator can see what is missing without reading the log twice.</p>
 */
public final class WeaponHudConfigs {

    /** The directory below {@code assets/<namespace>} that holds HUD documents. */
    public static final String DIRECTORY = "hud_ui";

    /**
     * The subdirectory the bundled pack has always kept its weapon HUDs in.
     *
     * <p>Both spellings are accepted, {@code hud_ui/<name>.json} first and {@code hud_ui/weapons/<name>.json} second, because
     * the shipped pack ships the latter and every weapon in it selects its HUD by bare name. Nothing is guessed beyond these
     * two documented directories: a reference either resolves there or the weapon gets the default HUD and a warning naming
     * the paths that were tried.</p>
     */
    public static final String WEAPONS_DIRECTORY = "hud_ui/weapons";

    /** The directories a HUD reference is resolved in, in order. */
    private static final List<String> DIRECTORIES = List.of(DIRECTORY, WEAPONS_DIRECTORY);

    /** Entry stored for a reference that was looked up and does not exist; dropped by {@link #clear()}. */
    private static final Entry ABSENT = new Entry(null, null);

    private static final WeaponHudConfigs INSTANCE = new WeaponHudConfigs();

    private final Map<String, Entry> entries = new HashMap<>();

    /** Custom-folder documents, keyed separately because they have no owning content pack. */
    private final Map<String, CustomEntry> customEntries = new HashMap<>();

    private WeaponHudConfigs() {
    }

    /** @return the shared cache instance. */
    public static WeaponHudConfigs instance() {
        return INSTANCE;
    }

    private record Entry(ContentPackResources.Resolved resource, WeaponHudConfig config) {
    }

    private record CustomEntry(Path file, long size, long lastModified, WeaponHudConfig config) {

        private boolean isUnchanged() {
            try {
                return Files.size(file) == size && Files.getLastModifiedTime(file).toMillis() == lastModified;
            } catch (IOException exception) {
                return false;
            }
        }
    }

    /**
     * Resolves the document a weapon's HUD reference names, without parsing it.
     *
     * @param pack      the owning content pack
     * @param reference the value the weapon wrote, may be {@code null} or bare
     * @return the document, or empty when the pack provides none
     */
    public static Optional<ContentPackResources.Resolved> resolve(ContentPack pack, String reference) {
        if (pack == null || reference == null || reference.isBlank()) {
            return Optional.empty();
        }
        String value = reference.trim();
        int separator = value.indexOf(':');
        List<String> namespaces = new ArrayList<>();
        if (separator > 0) {
            String namespace = value.substring(0, separator);
            value = value.substring(separator + 1);
            if (!pack.providesNamespace(namespace)) {
                return Optional.empty();
            }
            namespaces.add(namespace);
        } else {
            namespaces.addAll(pack.resourceNamespaces());
        }
        String path = stripJsonSuffix(value);
        if (path == null) {
            return Optional.empty();
        }
        for (String namespace : namespaces) {
            for (String directory : DIRECTORIES) {
                Optional<ContentPackResources.Resolved> found = ContentPackResources.find(pack,
                        new ResourceId(namespace, path), directory, ContentPackResources.JSON_SUFFIXES);
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        return Optional.empty();
    }

    /**
     * @param pack      the owning content pack
     * @param reference the HUD the weapon selected, may be {@code null}
     * @return the identifier the document has (or would have), for diagnostics; {@code null} when the pack cannot provide
     *         the reference's namespace
     */
    public static ResourceId impliedId(ContentPack pack, String reference) {
        if (pack == null || reference == null || reference.isBlank()) {
            return null;
        }
        String value = reference.trim();
        int separator = value.indexOf(':');
        String namespace = separator > 0 ? value.substring(0, separator)
                : pack.resourceNamespaces().isEmpty() ? null : pack.resourceNamespaces().get(0);
        if (namespace == null || !pack.providesNamespace(namespace)) {
            return null;
        }
        String path = stripJsonSuffix(separator > 0 ? value.substring(separator + 1) : value);
        if (path == null) {
            return null;
        }
        try {
            return new ResourceId(namespace, path);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Returns the HUD a weapon selects, falling back to the built-in default.
     *
     * @param pack      the owning content pack, may be {@code null}
     * @param reference the value the weapon wrote, may be {@code null}
     * @return the configuration, never {@code null}
     */
    public synchronized WeaponHudConfig get(ContentPack pack, String reference) {
        return find(pack, reference).orElseGet(WeaponHudConfig::defaults);
    }

    /**
     * Returns the HUD a weapon selects, without falling back.
     *
     * @param pack      the owning content pack, may be {@code null}
     * @param reference the value the weapon wrote, may be {@code null}
     * @return the configuration, or empty when it is absent or unusable
     */
    public synchronized Optional<WeaponHudConfig> find(ContentPack pack, String reference) {
        if (reference == null || reference.isBlank()) {
            return Optional.empty();
        }
        String key = (pack == null ? "none" : pack.id()) + "|" + reference;
        Entry entry = entries.get(key);
        if (entry == ABSENT) {
            Optional<WeaponHudConfig> custom = findCustom(reference);
            if (custom.isEmpty()) {
                return Optional.empty();
            }
            return custom;
        }
        // The hot path, once per frame: the cached document is still the file on disk, so nothing is resolved or parsed. The
        // check is a size/mtime comparison, which a changed or deleted file fails, and the slow path below then re-resolves it.
        if (entry != null && entry.resource() != null && entry.resource().isUnchanged()) {
            return Optional.ofNullable(entry.config());
        }
        if (pack != null) {
            Optional<ContentPackResources.Resolved> resolved = resolve(pack, reference);
            if (resolved.isPresent()) {
                WeaponHudConfig config = read(pack, reference, resolved.get());
                entries.put(key, new Entry(resolved.get(), config));
                return Optional.ofNullable(config);
            }
        }
        Optional<WeaponHudConfig> custom = findCustom(reference);
        if (custom.isPresent()) {
            return custom;
        }
        if (pack != null) {
            reportMiss(pack, reference);
        }
        entries.put(key, ABSENT);
        return Optional.empty();
    }

    private Optional<WeaponHudConfig> findCustom(String reference) {
        return findInCustomFolder(customGameDirectory(), reference);
    }

    /**
     * Looks a reference up in a custom folder, without requiring a pack.
     *
     * <p>Public so the runtime fallback and the editor share exactly the same lookup, and so a headless test can point it at
     * a temporary game directory.</p>
     *
     * @param gameDirectory the game directory
     * @param reference     the reference a weapon wrote
     * @return the parsed configuration, or empty
     */
    public synchronized Optional<WeaponHudConfig> findInCustomFolder(Path gameDirectory, String reference) {
        if (gameDirectory == null || reference == null || reference.isBlank()) {
            return Optional.empty();
        }
        Optional<Path> resolved = WeaponHudCustomFolder.resolve(gameDirectory, reference);
        if (resolved.isEmpty()) {
            return Optional.empty();
        }
        Path file;
        long size;
        long lastModified;
        try {
            file = resolved.get().toAbsolutePath().normalize();
            size = Files.size(file);
            lastModified = Files.getLastModifiedTime(file).toMillis();
        } catch (IOException exception) {
            return Optional.empty();
        }
        String key = file + "|" + reference;
        CustomEntry cached = customEntries.get(key);
        if (cached != null && cached.isUnchanged()) {
            return Optional.ofNullable(cached.config());
        }
        WeaponHudConfig config = WeaponHudCustomFolder.read(file).orElse(null);
        if (config == null) {
            customEntries.remove(key);
            return Optional.empty();
        }
        customEntries.put(key, new CustomEntry(file, size, lastModified, config));
        return Optional.of(config);
    }

    /**
     * The game directory used for custom-folder discovery.
     *
     * <p>Returns {@code null} when no loader services are available (the headless test harness), which simply disables the
     * fallback there instead of failing a pack lookup.</p>
     */
    private static Path customGameDirectory() {
        try {
            return Services.GAME_DIRECTORY.getGameDirectory();
        } catch (RuntimeException | LinkageError exception) {
            return null;
        }
    }

    /** Drops every cached document, including remembered misses. */
    public synchronized void clear() {
        entries.clear();
        customEntries.clear();
    }

    /** @return the number of cached entries, including remembered misses. */
    public synchronized int size() {
        return entries.size() + customEntries.size();
    }

    private static String stripJsonSuffix(String value) {
        String path = value;
        if (path.endsWith(".json")) {
            path = path.substring(0, path.length() - ".json".length());
        }
        if (path.isEmpty() || path.startsWith("/") || path.endsWith("/") || path.contains("//")) {
            return null;
        }
        return path;
    }

    private WeaponHudConfig read(ContentPack pack, String reference, ContentPackResources.Resolved resource) {
        String relativePath = resource.file().toString();
        Path root = pack.root();
        if (root != null) {
            relativePath = root.relativize(resource.file()).toString().replace('\\', '/');
        }
        ValidationReport report = new ValidationReport();
        Optional<String> text = ContentPackResources.readText(resource);
        if (text.isEmpty()) {
            report.warning(pack.id(), relativePath, "The HUD document could not be read; the built-in defaults "
                    + "are used");
            report.logAll();
            return WeaponHudConfig.defaults();
        }
        JsonElement parsed;
        try {
            parsed = JsoncReader.parse(text.get());
        } catch (JsoncReader.JsoncException exception) {
            report.warning(pack.id(), relativePath, "The HUD document is not valid JSON: " + exception.describe()
                    + ". The built-in defaults are used");
            report.logAll();
            return WeaponHudConfig.defaults();
        }
        if (!parsed.isJsonObject()) {
            report.warning(pack.id(), relativePath, "The HUD document must be a JSON object; the built-in defaults "
                    + "are used");
            report.logAll();
            return WeaponHudConfig.defaults();
        }
        WeaponHudConfig config = WeaponHudConfigParser.parse(parsed.getAsJsonObject(), pack.id(), relativePath,
                resource.id(), report);
        report.logAll();
        if (config.enabled()) {
            Constants.LOG.info("[ARG] Loaded weapon HUD '{}' (reference '{}')", resource.id(), reference);
        }
        return config;
    }

    private void reportMiss(ContentPack pack, String reference) {
        List<String> tried = new ArrayList<>();
        int separator = reference.indexOf(':');
        List<String> namespaces = separator > 0 ? List.of(reference.substring(0, separator))
                : pack.resourceNamespaces();
        String path = stripJsonSuffix(separator > 0 ? reference.substring(separator + 1) : reference);
        for (String namespace : namespaces) {
            for (String directory : DIRECTORIES) {
                tried.add(namespace + ":" + directory + "/" + (path == null ? reference : path) + ".json");
            }
        }
        ResourceId implied = impliedId(pack, reference);
        Constants.LOG.warn("[ARG] The weapon HUD '{}' of content pack '{}' could not be resolved (tried {}); the "
                        + "built-in default HUD is used", implied == null ? reference : implied.toString(), pack.id(),
                tried);
    }
}
