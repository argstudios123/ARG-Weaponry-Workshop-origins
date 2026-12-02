package com.arg_studios.arg_weaponry.client.hud.editor;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The fonts the HUD renderer can actually load, and the import folder for new ones.
 *
 * <h2>What counts as a font</h2>
 * <p>{@code WeaponHudRenderer} resolves a style's {@code font} through a content pack: {@code namespace:path} names
 * {@code assets/<namespace>/font/<path>.json}. That is Minecraft's own font-definition format, so the catalog lists
 * exactly those files - every font a pack ships is selectable, and nothing is offered that the renderer could not use.
 * The game's built-in font is always listed as {@code default}, which is the value existing documents already store.</p>
 *
 * <h2>Importing</h2>
 * <p>A creator drops a font definition (Minecraft font JSON) into {@value #DROP_DIRECTORY} in the game directory. Import
 * copies it into the first content pack's {@code assets/<namespace>/font/editor/} folder, which is a location the
 * renderer already searches, and returns the new {@code namespace:path} id. The screen then asks the game to reload
 * resources so the font manager picks the file up.</p>
 */
public final class WeaponHudFontCatalog {

    /** Folder, below the game directory, that creators drop font definitions into. */
    public static final String DROP_DIRECTORY = "config/arg_weaponry_fonts";

    /** The id existing documents use for the game's own font. */
    public static final String DEFAULT_ID = "default";

    /** The folder, inside a pack's {@code font} directory, that the editor imports files into. */
    public static final String IMPORT_FOLDER = "editor";

    /** How a font file is actually encoded; Minecraft's TTF provider only accepts real TrueType outlines. */
    public enum FontFileKind {
        TRUETYPE, CFF_OPENTYPE, COLLECTION, UNKNOWN
    }

    /**
     * One font file that can be imported.
     *
     * @param file   the file on this machine
     * @param system whether it came from an operating-system font directory
     */
    public record Candidate(Path file, boolean system) {

        /** @return the file name, used as the import label */
        public String label() {
            return file.getFileName().toString();
        }
    }

    /**
     * The outcome of an import.
     *
     * @param ok         whether the font was copied
     * @param identifier the {@code namespace:path} the imported font will have after a resource reload
     * @param message    a human readable explanation, always set
     */
    public record ImportResult(boolean ok, String identifier, String message) {

        static ImportResult failure(String message) {
            return new ImportResult(false, null, message);
        }
    }

    private WeaponHudFontCatalog() {
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return the folder creators drop font definitions into; it is not created until something is imported
     */
    public static Path dropDirectory(Path gameDirectory) {
        return gameDirectory == null ? null : gameDirectory.resolve(DROP_DIRECTORY);
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return every {@code .json} font definition in the drop folder, sorted by file name
     */
    public static List<Path> customFiles(Path gameDirectory) {
        Path directory = dropDirectory(gameDirectory);
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(directory)) {
            stream.filter(path -> Files.isRegularFile(path)
                            && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                    .sorted()
                    .forEach(files::add);
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The HUD editor font folder '{}' could not be read: {}", directory,
                    exception.getMessage());
        }
        return List.copyOf(files);
    }


    /** Where a discovered font comes from, in the order the selector presents them. */
    public enum FontSource {
        BUILT_IN("Minecraft"),
        RESOURCE_PACK("Resource pack"),
        GUNPACK("Gunpack"),
        IMPORTED("Imported"),
        SYSTEM("System file");

        private final String label;

        FontSource(String label) {
            this.label = label;
        }

        /** @return the short label shown next to the identifier */
        public String label() {
            return label;
        }
    }

    /**
     * One selectable font.
     *
     * @param id     the value stored in {@code font}
     * @param label  the text shown in the dialog
     * @param source where the definition comes from
     * @param detail the source pack, provider types, or the reason it cannot be previewed
     * @param loaded whether the definition is in the loaded resource stack and can be previewed
     */
    public record Entry(String id, String label, FontSource source, String detail, boolean loaded) {

        public Entry(String id, String label) {
            this(id, label, FontSource.BUILT_IN, "", true);
        }
    }

    /** The provider types Minecraft 26.3 can actually load. */
    public static final List<String> SUPPORTED_PROVIDERS = List.of("bitmap", "ttf", "space", "unihex", "reference");

    /**
     * A TrueType provider's rasterization settings.
     *
     * @param size       the font size in pixels
     * @param oversample the oversampling factor
     * @param shiftX     the horizontal glyph shift
     * @param shiftY     the vertical glyph shift
     */
    public record Rasterization(double size, double oversample, int shiftX, int shiftY) {

        public static final Rasterization DEFAULTS = new Rasterization(11.0, 2.0, 0, 0);
        public static final double MIN_SIZE = 1.0;
        public static final double MAX_SIZE = 64.0;
        public static final double MIN_OVERSAMPLE = 1.0;
        public static final double MAX_OVERSAMPLE = 16.0;

        public Rasterization {
            size = Double.isFinite(size) ? Math.min(MAX_SIZE, Math.max(MIN_SIZE, size)) : 11.0;
            oversample = Double.isFinite(oversample)
                    ? Math.min(MAX_OVERSAMPLE, Math.max(MIN_OVERSAMPLE, oversample)) : 2.0;
            shiftX = Math.max(-64, Math.min(64, shiftX));
            shiftY = Math.max(-64, Math.min(64, shiftY));
        }

        public Rasterization withSize(double value) {
            return new Rasterization(value, oversample, shiftX, shiftY);
        }

        public Rasterization withOversample(double value) {
            return new Rasterization(size, value, shiftX, shiftY);
        }

        public Rasterization withShift(int x, int y) {
            return new Rasterization(size, oversample, x, y);
        }
    }

    /**
     * @param packs every loaded content pack
     * @return the fonts the packs ship, classified but without resource-stack discovery
     */
    public static List<Entry> entries(List<ContentPack> packs) {
        return entries(packs, Map.of(), Map.of());
    }

    /**
     * Builds the selector's list from every source.
     *
     * <p>{@code definitions} and {@code sourcePacks} come from Minecraft's resource manager, so they already follow the
     * real resource-pack priority. A definition missing from that map is still listed when a pack ships it, but marked as
     * not loaded so the dialog can say so instead of silently drawing the default font.</p>
     *
     * @param packs       every loaded content pack
     * @param definitions font id to its JSON text, as resolved by the resource manager
     * @param sourcePacks font id to the pack that won the resource lookup
     * @return every selectable font, sorted by id
     */
    public static List<Entry> entries(List<ContentPack> packs, Map<String, String> definitions,
                                      Map<String, String> sourcePacks) {
        Map<String, String> gunpackIds = new TreeMap<>();
        Map<String, Entry> fonts = new TreeMap<>();
        fonts.put(DEFAULT_ID, new Entry(DEFAULT_ID, "Default (game font)", FontSource.BUILT_IN,
                "minecraft:default", true));
        scanPacks(packs, gunpackIds);
        for (Map.Entry<String, String> packFont : gunpackIds.entrySet()) {
            String id = packFont.getKey();
            if (isImported(id)) {
                fonts.put(id, new Entry(id, "Imported " + id, FontSource.IMPORTED, packFont.getValue(), false));
            } else {
                fonts.put(id, new Entry(id, id, FontSource.GUNPACK, packFont.getValue(), false));
            }
        }
        for (Map.Entry<String, String> definition : definitions.entrySet()) {
            String id = definition.getKey();
            ProviderReport providers = inspectProviders(definition.getValue());
            FontSource source = id.startsWith("minecraft:") ? FontSource.BUILT_IN
                    : isImported(id) ? FontSource.IMPORTED
                    : gunpackIds.containsKey(id) ? FontSource.GUNPACK
                    : FontSource.RESOURCE_PACK;
            String detail = providers.detail();
            if (source == FontSource.GUNPACK) {
                detail = "gunpack " + gunpackIds.get(id) + " - " + providers.detail();
            } else if (source == FontSource.RESOURCE_PACK) {
                detail = sourcePacks.getOrDefault(id, "resource pack") + " - " + providers.detail();
            } else if (source == FontSource.IMPORTED) {
                detail = "editor import - " + providers.detail();
            }
            String label = source == FontSource.IMPORTED ? "Imported " + id : id;
            fonts.put(id, new Entry(id, label, source, detail, providers.supported()));
        }
        return List.copyOf(fonts.values());
    }

    private static void scanPacks(List<ContentPack> packs, Map<String, String> ids) {
        if (packs == null) {
            return;
        }
        for (ContentPack pack : packs) {
            if (pack == null || pack.root() == null) {
                continue;
            }
            for (String namespace : pack.resourceNamespaces()) {
                Path fontRoot = pack.root().resolve("assets").resolve(namespace).resolve("font");
                if (!Files.isDirectory(fontRoot)) {
                    continue;
                }
                try (Stream<Path> stream = Files.walk(fontRoot)) {
                    stream.filter(path -> Files.isRegularFile(path)
                                    && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                            .forEach(path -> {
                                String relative = fontRoot.relativize(path).toString().replace('\\', '/');
                                ids.put(namespace + ":" + relative.substring(0, relative.length() - 5), pack.id());
                            });
                } catch (IOException | RuntimeException exception) {
                    Constants.LOG.warn("[ARG] The fonts of namespace '{}' could not be listed: {}", namespace,
                            exception.getMessage());
                }
            }
        }
    }

    private record ProviderReport(boolean supported, String detail) {
    }

    /** Reads the provider types of a definition and reports whether Minecraft 26.3 can load all of them. */
    private static ProviderReport inspectProviders(String json) {
        if (json == null || json.isBlank()) {
            return new ProviderReport(false, "empty definition");
        }
        try {
            com.google.gson.JsonElement parsed = com.google.gson.JsonParser.parseString(json);
            if (!parsed.isJsonObject() || !parsed.getAsJsonObject().has("providers")
                    || !parsed.getAsJsonObject().get("providers").isJsonArray()) {
                return new ProviderReport(false, "invalid font definition");
            }
            List<String> types = new ArrayList<>();
            for (com.google.gson.JsonElement provider : parsed.getAsJsonObject().getAsJsonArray("providers")) {
                if (!provider.isJsonObject() || !provider.getAsJsonObject().has("type")) {
                    return new ProviderReport(false, "a provider has no type");
                }
                String type = provider.getAsJsonObject().get("type").getAsString();
                if (!SUPPORTED_PROVIDERS.contains(type)) {
                    return new ProviderReport(false, "unsupported provider '" + type + "'");
                }
                if (!types.contains(type)) {
                    types.add(type);
                }
            }
            if (types.isEmpty()) {
                return new ProviderReport(false, "no providers");
            }
            return new ProviderReport(true, String.join(" + ", types));
        } catch (RuntimeException exception) {
            return new ProviderReport(false, "invalid font definition: " + exception.getMessage());
        }
    }

    /**
     * @param packs      every loaded content pack
     * @param identifier a font identifier
     * @return the definition file when the identifier names a font inside an editor import folder
     */
    public static Optional<Path> definitionFile(List<ContentPack> packs, String identifier) {
        if (!isImported(identifier) || packs == null) {
            return Optional.empty();
        }
        int separator = identifier.indexOf(':');
        String namespace = identifier.substring(0, separator);
        String path = identifier.substring(separator + 1);
        if (!path.startsWith(IMPORT_FOLDER + "/")) {
            return Optional.empty();
        }
        for (ContentPack pack : packs) {
            if (pack == null || pack.root() == null || !pack.providesNamespace(namespace)) {
                continue;
            }
            Path file = pack.root().resolve("assets").resolve(namespace).resolve("font").resolve(path + ".json");
            if (Files.isRegularFile(file)) {
                return Optional.of(file);
            }
        }
        return Optional.empty();
    }

    /**
     * Reads the first TrueType provider's rasterization settings.
     *
     * @param fontJson a font definition
     * @return the settings, or empty when the file is missing or has no TrueType provider
     */
    public static Optional<Rasterization> readRasterization(Path fontJson) {
        Optional<com.google.gson.JsonObject> definition = definitionObject(fontJson);
        if (definition.isEmpty()) {
            return Optional.empty();
        }
        Optional<com.google.gson.JsonObject> provider = ttfProvider(definition.get());
        if (provider.isEmpty()) {
            return Optional.empty();
        }
        com.google.gson.JsonObject ttf = provider.get();
        double size = number(ttf, "size", Rasterization.DEFAULTS.size());
        double oversample = number(ttf, "oversample", Rasterization.DEFAULTS.oversample());
        int[] shift = shift(ttf);
        return Optional.of(new Rasterization(size, oversample, shift[0], shift[1]));
    }

    /**
     * Writes the first TrueType provider's rasterization settings and leaves every other property untouched.
     *
     * @param fontJson      a font definition
     * @param rasterization the settings to store
     * @return whether the file was written
     */
    public static boolean writeRasterization(Path fontJson, Rasterization rasterization) {
        Optional<com.google.gson.JsonObject> definition = definitionObject(fontJson);
        if (definition.isEmpty() || rasterization == null) {
            return false;
        }
        Optional<com.google.gson.JsonObject> provider = ttfProvider(definition.get());
        if (provider.isEmpty()) {
            return false;
        }
        com.google.gson.JsonObject ttf = provider.get();
        ttf.addProperty("size", (float) rasterization.size());
        ttf.addProperty("oversample", (float) rasterization.oversample());
        com.google.gson.JsonArray shift = new com.google.gson.JsonArray();
        shift.add(rasterization.shiftX());
        shift.add(rasterization.shiftY());
        ttf.add("shift", shift);
        try {
            String json = new GsonBuilder().setPrettyPrinting().create().toJson(definition.get());
            Files.writeString(fontJson, json, java.nio.charset.StandardCharsets.UTF_8);
            return true;
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The font settings of '{}' could not be written: {}", fontJson,
                    exception.getMessage());
            return false;
        }
    }

    private static Optional<com.google.gson.JsonObject> definitionObject(Path fontJson) {
        if (fontJson == null || !Files.isRegularFile(fontJson)) {
            return Optional.empty();
        }
        try {
            com.google.gson.JsonElement parsed = com.google.gson.JsonParser.parseString(
                    Files.readString(fontJson, java.nio.charset.StandardCharsets.UTF_8));
            return parsed.isJsonObject() ? Optional.of(parsed.getAsJsonObject()) : Optional.empty();
        } catch (IOException | RuntimeException exception) {
            return Optional.empty();
        }
    }

    private static Optional<com.google.gson.JsonObject> ttfProvider(com.google.gson.JsonObject definition) {
        if (!definition.has("providers") || !definition.get("providers").isJsonArray()) {
            return Optional.empty();
        }
        for (com.google.gson.JsonElement provider : definition.getAsJsonArray("providers")) {
            if (provider.isJsonObject() && provider.getAsJsonObject().has("type")
                    && "ttf".equals(provider.getAsJsonObject().get("type").getAsString())) {
                return Optional.of(provider.getAsJsonObject());
            }
        }
        return Optional.empty();
    }

    private static double number(com.google.gson.JsonObject owner, String key, double fallback) {
        if (!owner.has(key) || !owner.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return owner.get(key).getAsDouble();
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private static int[] shift(com.google.gson.JsonObject provider) {
        if (!provider.has("shift") || !provider.get("shift").isJsonArray()) {
            return new int[]{0, 0};
        }
        com.google.gson.JsonArray array = provider.getAsJsonArray("shift");
        if (array.size() < 2) {
            return new int[]{0, 0};
        }
        try {
            return new int[]{array.get(0).getAsInt(), array.get(1).getAsInt()};
        } catch (RuntimeException exception) {
            return new int[]{0, 0};
        }
    }

    /**
     * @param packs every loaded content pack
     * @return the packs that can receive an imported font, i.e. those with a writable folder and a namespace
     */
    public static List<ContentPack> writablePacks(List<ContentPack> packs) {
        List<ContentPack> writable = new ArrayList<>();
        if (packs != null) {
            for (ContentPack pack : packs) {
                if (pack != null && pack.root() != null && !pack.resourceNamespaces().isEmpty()
                        && Files.isDirectory(pack.root())) {
                    writable.add(pack);
                }
            }
        }
        return List.copyOf(writable);
    }

    /**
     * @return the font directories of the operating system, in the platform's own layout
     */
    public static List<Path> systemFontDirectories() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String home = System.getProperty("user.home", ".");
        List<Path> directories = new ArrayList<>();
        if (os.contains("win")) {
            String windows = System.getenv("WINDIR");
            directories.add(Path.of(windows == null ? "C:/Windows" : windows, "Fonts"));
            String local = System.getenv("LOCALAPPDATA");
            if (local != null && !local.isBlank()) {
                directories.add(Path.of(local, "Microsoft", "Windows", "Fonts"));
            }
        } else if (os.contains("mac")) {
            directories.add(Path.of("/System/Library/Fonts"));
            directories.add(Path.of("/Library/Fonts"));
            directories.add(Path.of(home, "Library", "Fonts"));
        } else {
            directories.add(Path.of("/usr/share/fonts"));
            directories.add(Path.of("/usr/local/share/fonts"));
            directories.add(Path.of(home, ".fonts"));
            directories.add(Path.of(home, ".local", "share", "fonts"));
        }
        return List.copyOf(directories);
    }

    /**
     * Lists every font file the editor could import: the drop folder first, then the system directories.
     *
     * @param gameDirectory the Minecraft game directory
     * @return the candidates, sorted by name, never {@code null}
     */
    public static List<Candidate> candidates(Path gameDirectory) {
        List<Candidate> candidates = new ArrayList<>();
        for (Path file : fontFiles(dropDirectory(gameDirectory))) {
            candidates.add(new Candidate(file, false));
        }
        for (Path directory : systemFontDirectories()) {
            for (Path file : fontFiles(directory)) {
                candidates.add(new Candidate(file, true));
            }
        }
        candidates.sort((first, second) -> String.CASE_INSENSITIVE_ORDER.compare(first.label(), second.label()));
        return List.copyOf(candidates);
    }

    private static List<Path> fontFiles(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(directory, 4)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.endsWith(".ttf") || name.endsWith(".otf");
                    })
                    .limit(400)
                    .forEach(files::add);
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The font folder '{}' could not be read: {}", directory,
                    exception.getMessage());
        }
        return files;
    }

    /**
     * @param file a font file
     * @return how the file is encoded; only {@link FontFileKind#TRUETYPE} can be loaded by Minecraft's TTF provider
     */
    public static FontFileKind fontFileKind(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            return FontFileKind.UNKNOWN;
        }
        try (InputStream stream = Files.newInputStream(file)) {
            byte[] head = stream.readNBytes(4);
            if (head.length < 4) {
                return FontFileKind.UNKNOWN;
            }
            String tag = new String(head, java.nio.charset.StandardCharsets.US_ASCII);
            if ("OTTO".equals(tag)) {
                return FontFileKind.CFF_OPENTYPE;
            }
            if ("ttcf".equals(tag)) {
                return FontFileKind.COLLECTION;
            }
            if ("true".equals(tag) || (head[0] == 0 && head[1] == 1 && head[2] == 0 && head[3] == 0)) {
                return FontFileKind.TRUETYPE;
            }
            return FontFileKind.UNKNOWN;
        } catch (IOException | RuntimeException exception) {
            return FontFileKind.UNKNOWN;
        }
    }

    /**
     * Imports a TrueType file into the first writable content pack and writes the matching font definition.
     *
     * <p>The definition's {@code file} is {@code <namespace>:editor/<name>.ttf}, because Minecraft prefixes that
     * identifier with {@code font/} itself - the file therefore lives in {@code assets/<namespace>/font/editor/}.</p>
     *
     * @param packs       every loaded content pack
     * @param file        the font file chosen by the creator
     * @param displayName the name to derive the file and identifier from
     * @return the import outcome
     */
    public static ImportResult importTrueType(List<ContentPack> packs, Path file, String displayName) {
        if (file == null || !Files.isRegularFile(file)) {
            return ImportResult.failure("The selected font file could not be read");
        }
        FontFileKind kind = fontFileKind(file);
        if (kind == FontFileKind.CFF_OPENTYPE) {
            return ImportResult.failure("OpenType fonts with PostScript outlines (.otf) are not supported by "
                    + "Minecraft's TTF provider; use a TrueType (.ttf) version");
        }
        if (kind != FontFileKind.TRUETYPE) {
            return ImportResult.failure("Only TrueType font files (.ttf) can be loaded; this file is not one");
        }
        List<ContentPack> writable = writablePacks(packs);
        if (writable.isEmpty()) {
            return ImportResult.failure("No writable content pack is available to import into");
        }
        String source = displayName == null || displayName.isBlank()
                ? file.getFileName().toString() : displayName;
        String lower = source.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".ttf") || lower.endsWith(".otf")) {
            source = source.substring(0, source.length() - 4);
        }
        String base = WeaponHudCatalog.slug(source);
        if (base.isEmpty()) {
            base = "custom_font";
        }
        ContentPack destination = writable.get(0);
        String namespace = destination.resourceNamespaces().get(0);
        Path fontDirectory = destination.root().resolve("assets").resolve(namespace).resolve("font")
                .resolve(IMPORT_FOLDER);
        try {
            Files.createDirectories(fontDirectory);
            Files.copy(file, fontDirectory.resolve(base + ".ttf"), StandardCopyOption.REPLACE_EXISTING);
            String json = new GsonBuilder().setPrettyPrinting().create().toJson(definition(namespace, base));
            Files.writeString(fontDirectory.resolve(base + ".json"), json,
                    java.nio.charset.StandardCharsets.UTF_8);
            String identifier = namespace + ":" + IMPORT_FOLDER + "/" + base;
            return new ImportResult(true, identifier,
                    "Imported into " + destination.id() + " as " + identifier);
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The font '{}' could not be imported: {}", file, exception.getMessage());
            return ImportResult.failure("The font could not be copied: " + exception.getMessage());
        }
    }

    private static JsonObject definition(String namespace, String base) {
        JsonObject provider = new JsonObject();
        provider.addProperty("type", "ttf");
        provider.addProperty("file", namespace + ":" + IMPORT_FOLDER + "/" + base + ".ttf");
        provider.addProperty("size", 11.0F);
        provider.addProperty("oversample", 2.0F);
        JsonArray shift = new JsonArray();
        shift.add(0);
        shift.add(0);
        provider.add("shift", shift);
        JsonArray providers = new JsonArray();
        providers.add(provider);
        JsonObject root = new JsonObject();
        root.add("providers", providers);
        return root;
    }

    /**
     * @param identifier a font identifier
     * @return whether it points at a font the editor imported
     */
    public static boolean isImported(String identifier) {
        return identifier != null && identifier.contains(":" + IMPORT_FOLDER + "/");
    }

    /**
     * Deletes an imported font and its definition, refusing anything outside the editor's import folder.
     *
     * @param packs      every loaded content pack
     * @param identifier the imported font's identifier
     * @return {@code true} when the definition was removed
     */
    public static boolean removeImported(List<ContentPack> packs, String identifier) {
        if (!isImported(identifier) || packs == null) {
            return false;
        }
        int separator = identifier.indexOf(':');
        String namespace = identifier.substring(0, separator);
        String path = identifier.substring(separator + 1);
        String base = path.substring(path.lastIndexOf('/') + 1);
        for (ContentPack pack : packs) {
            if (pack == null || pack.root() == null || !pack.providesNamespace(namespace)) {
                continue;
            }
            Path directory = pack.root().resolve("assets").resolve(namespace).resolve("font").resolve(IMPORT_FOLDER);
            boolean removed = false;
            for (String suffix : new String[]{".json", ".ttf", ".otf"}) {
                try {
                    removed |= Files.deleteIfExists(directory.resolve(base + suffix));
                } catch (IOException | RuntimeException exception) {
                    Constants.LOG.warn("[ARG] The imported font '{}' could not be removed: {}", identifier,
                            exception.getMessage());
                }
            }
            if (removed) {
                return true;
            }
        }
        return false;
    }

    /**
     * Copies one font definition into the first content pack that has a resource namespace.
     *
     * @param packs    every loaded content pack
     * @param fontJson the font definition to import
     * @return the id the imported font will have after the next resource reload
     */
    public static Optional<String> importFont(List<ContentPack> packs, Path fontJson) {
        if (fontJson == null || !Files.isRegularFile(fontJson) || packs == null) {
            return Optional.empty();
        }
        String fileName = fontJson.getFileName().toString();
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".json")) {
            return Optional.empty();
        }
        String baseName = fileName.substring(0, fileName.length() - 5);
        for (ContentPack pack : packs) {
            if (pack == null || pack.root() == null || pack.resourceNamespaces().isEmpty()) {
                continue;
            }
            String namespace = pack.resourceNamespaces().get(0);
            Path directory = pack.root().resolve("assets").resolve(namespace).resolve("font").resolve("editor");
            try {
                Files.createDirectories(directory);
                Files.copy(fontJson, directory.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
                return Optional.of(namespace + ":editor/" + baseName);
            } catch (IOException | RuntimeException exception) {
                Constants.LOG.warn("[ARG] The font '{}' could not be imported into pack '{}': {}", fontJson,
                        pack.id(), exception.getMessage());
            }
        }
        return Optional.empty();
    }
}
