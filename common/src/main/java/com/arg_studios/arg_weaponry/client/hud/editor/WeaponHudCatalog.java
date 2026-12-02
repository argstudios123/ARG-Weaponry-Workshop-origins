package com.arg_studios.arg_weaponry.client.hud.editor;

import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The HUD documents the editor can open, and the naming rules its create/export workflows use.
 *
 * <p>Two sources are indexed: every {@code assets/<namespace>/hud_ui/<path>.json} document of the discovered content
 * packs (both {@code hud_ui/} and the bundled pack's {@code hud_ui/weapons/}), and the custom folder
 * {@code arg_weapon_data/hud_ui/weapon_hud/} below the game directory. Heat UI documents are deliberately excluded:
 * this editor edits ammo HUDs only.</p>
 *
 * <p>Everything here is filesystem-only. The screen supplies the game directory and the discovered packs, so the catalogue
 * can be asserted without a running client.</p>
 */
public final class WeaponHudCatalog {

    /** Directory below the game directory that holds editor-exported HUD documents. */
    public static final String CUSTOM_DIRECTORY = "arg_weapon_data/hud_ui/weapon_hud";

    /** The suffix every document carries. */
    public static final String FILE_SUFFIX = ".json";

    /** The longest file name the editor will produce, before the suffix. */
    public static final int MAX_FILE_NAME_LENGTH = 80;

    private WeaponHudCatalog() {
    }

    /**
     * One openable HUD document.
     *
     * @param displayName the authored {@code hud_name}, or the file name when it cannot be read
     * @param detail      the pack and path, shown under the name
     * @param pack        the owning content pack, {@code null} for a custom-folder document
     * @param file        the document on disk
     * @param reference   the reference that resolves this document through the HUD cache
     * @param custom      whether the document lives in the custom folder
     */
    public record Entry(String displayName, String detail, ContentPack pack, Path file, String reference,
                        boolean custom) {

        /** @return the file name without its {@code .json} suffix. */
        public String baseName() {
            return stripSuffix(file.getFileName().toString());
        }
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return the directory editor exports and the runtime custom-HUD lookup use
     */
    public static Path customDirectory(Path gameDirectory) {
        return gameDirectory.resolve(CUSTOM_DIRECTORY);
    }

    /**
     * Lists every ammo HUD document.
     *
     * @param gameDirectory the Minecraft game directory, may be {@code null}
     * @param packs         the discovered content packs
     * @return the documents, sorted by display name and then path; never {@code null}
     */
    public static List<Entry> entries(Path gameDirectory, List<ContentPack> packs) {
        List<Entry> entries = new ArrayList<>();
        Set<Path> seen = new LinkedHashSet<>();
        if (packs != null) {
            for (ContentPack pack : packs) {
                if (pack == null || pack.root() == null) {
                    continue;
                }
                for (String namespace : pack.resourceNamespaces()) {
                    Path root = pack.root().resolve("assets").resolve(namespace).resolve("hud_ui");
                    collectPackEntries(entries, seen, pack, namespace, root);
                }
            }
        }
        if (gameDirectory != null) {
            collectCustomEntries(entries, seen, customDirectory(gameDirectory));
        }
        entries.sort(Comparator.comparing(Entry::displayName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(entry -> entry.file().toString()));
        return List.copyOf(entries);
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return only the custom-folder documents, sorted
     */
    public static List<Entry> customEntries(Path gameDirectory) {
        List<Entry> entries = new ArrayList<>();
        if (gameDirectory != null) {
            collectCustomEntries(entries, new LinkedHashSet<>(), customDirectory(gameDirectory));
        }
        entries.sort(Comparator.comparing(Entry::displayName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(entry -> entry.file().toString()));
        return List.copyOf(entries);
    }

    private static void collectPackEntries(List<Entry> entries, Set<Path> seen, ContentPack pack, String namespace,
                                           Path hudRoot) {
        if (!Files.isDirectory(hudRoot)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(hudRoot)) {
            for (Path file : walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(FILE_SUFFIX))
                    .sorted()
                    .toList()) {
                String relative = hudRoot.relativize(file).toString().replace('\\', '/');
                String normalized = relative.toLowerCase(Locale.ROOT);
                // This editor is the Ammo HUD Editor. Heat UI is a different HUD and its documents are not ammo HUDs.
                if (normalized.contains("heat_ui/") || normalized.startsWith("heat_ui")) {
                    continue;
                }
                Path absolute = file.toAbsolutePath().normalize();
                if (!seen.add(absolute)) {
                    continue;
                }
                String path = relative.substring(0, relative.length() - FILE_SUFFIX.length());
                String reference = namespace + ":" + path;
                String display = readName(file, stripSuffix(file.getFileName().toString()));
                entries.add(new Entry(display, pack.id() + "  |  " + namespace + ":" + relative, pack, absolute,
                        reference, false));
            }
        } catch (IOException ignored) {
            // A pack that cannot be listed simply contributes no entries; its other resources still load normally.
        }
    }

    private static void collectCustomEntries(List<Entry> entries, Set<Path> seen, Path directory) {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(directory)) {
            for (Path file : walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(FILE_SUFFIX))
                    .sorted()
                    .toList()) {
                Path absolute = file.toAbsolutePath().normalize();
                if (!seen.add(absolute)) {
                    continue;
                }
                String base = stripSuffix(file.getFileName().toString());
                String display = readName(file, base);
                String relative = directory.relativize(file).toString().replace('\\', '/');
                entries.add(new Entry(display, "Custom folder  |  " + relative, null, absolute, base, true));
            }
        } catch (IOException ignored) {
            // An unreadable custom folder means there is nothing to open, not a broken editor.
        }
    }

    /**
     * Reads {@code hud_name} for the list, falling back to the file name.
     *
     * @param file     the document
     * @param fallback the file name without the suffix
     * @return the display name, never {@code null}
     */
    public static String readName(Path file, String fallback) {
        try {
            JsonElement parsed = JsoncReader.parse(Files.readString(file, StandardCharsets.UTF_8));
            if (parsed.isJsonObject()) {
                JsonObject root = parsed.getAsJsonObject();
                JsonElement name = root.get("hud_name");
                if (name != null && name.isJsonPrimitive() && name.getAsJsonPrimitive().isString()
                        && !name.getAsString().isBlank()) {
                    return name.getAsString().trim();
                }
            }
        } catch (IOException | JsoncReader.JsoncException | RuntimeException ignored) {
            // A broken document still appears in the list; opening it reports the parser's diagnostics.
        }
        return fallback;
    }

    /**
     * Turns a human readable HUD name into a valid identifier/file slug using the project's existing identifier rules.
     *
     * @param name the name the creator typed
     * @return a lower-case slug that is valid as a {@code hud_id} path and as a file name
     */
    public static String slug(String name) {
        String value = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        value = value.replaceAll("[^a-z0-9._-]+", "_");
        value = value.replaceAll("_+", "_");
        value = value.replaceAll("^[._-]+|[._-]+$", "");
        if (value.isEmpty()) {
            value = "new_hud";
        }
        if (value.length() > MAX_FILE_NAME_LENGTH) {
            value = value.substring(0, MAX_FILE_NAME_LENGTH);
            value = value.replaceAll("[._-]+$", "");
        }
        return value.isEmpty() ? "new_hud" : value;
    }

    /**
     * @param file the document, or a name
     * @return the same name without a trailing {@code .json}, case-insensitively
     */
    public static String stripSuffix(String file) {
        if (file == null) {
            return "";
        }
        return file.toLowerCase(Locale.ROOT).endsWith(FILE_SUFFIX)
                ? file.substring(0, file.length() - FILE_SUFFIX.length()) : file;
    }

    /**
     * @param requested the file name the creator typed, with or without {@code .json}
     * @return the normalised file name, always ending in {@code .json}
     */
    public static String fileName(String requested) {
        return slug(stripSuffix(requested == null ? "" : requested.trim())) + FILE_SUFFIX;
    }

    /**
     * Finds an unused file name, appending {@code _2}, {@code _3}, ... when the requested one exists.
     *
     * @param directory the target directory
     * @param requested the requested file name
     * @return a name that does not exist in the directory yet
     */
    public static String uniqueFileName(Path directory, String requested) {
        String name = fileName(requested);
        if (!Files.exists(directory.resolve(name))) {
            return name;
        }
        String base = stripSuffix(name);
        for (int index = 2; index < 10_000; index++) {
            String next = base + "_" + index + FILE_SUFFIX;
            if (!Files.exists(directory.resolve(next))) {
                return next;
            }
        }
        return base + "_" + System.currentTimeMillis() + FILE_SUFFIX;
    }

    /**
     * @param packs        the discovered packs
     * @param customFolder the custom HUD directory
     * @param fileName     the file name to test, with or without the suffix
     * @return whether any HUD with that file name already exists
     */
    public static boolean fileNameExists(List<ContentPack> packs, Path customFolder, String fileName) {
        String name = fileName(fileName);
        String base = stripSuffix(name);
        if (customFolder != null && Files.isRegularFile(customFolder.resolve(name))) {
            return true;
        }
        if (packs == null) {
            return false;
        }
        for (ContentPack pack : packs) {
            if (pack == null || pack.root() == null) {
                continue;
            }
            for (String namespace : pack.resourceNamespaces()) {
                Path root = pack.root().resolve("assets").resolve(namespace).resolve("hud_ui");
                if (!Files.isDirectory(root)) {
                    continue;
                }
                try (Stream<Path> walk = Files.walk(root)) {
                    boolean found = walk.filter(Files::isRegularFile)
                            .anyMatch(file -> stripSuffix(file.getFileName().toString()).equalsIgnoreCase(base));
                    if (found) {
                        return true;
                    }
                } catch (IOException ignored) {
                    // Treat an unreadable directory as containing no conflict; the export itself reports write errors.
                }
            }
        }
        return false;
    }
}
