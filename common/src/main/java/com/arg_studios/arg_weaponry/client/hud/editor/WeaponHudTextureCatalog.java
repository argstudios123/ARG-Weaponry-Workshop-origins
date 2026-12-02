package com.arg_studios.arg_weaponry.client.hud.editor;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.pack.ContentPack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * The PNG textures a HUD background or alpha overlay may use, and the folder creators import new ones from.
 *
 * <h2>What is listed</h2>
 * <p>Every {@code assets/<namespace>/textures/gui/hud/**}{@code .png} of every discovered content pack, plus the two
 * starter templates the mod itself ships under {@code arg_weaponry:textures/gui/hud/templates/}. The identifiers are the
 * values a HUD document already stores - {@code namespace:textures/gui/hud/...} - so a listed entry can be selected without
 * any conversion. The editor's own {@code hud_editor} artwork is excluded: it belongs to the interface, not to a HUD.</p>
 *
 * <h2>Importing</h2>
 * <p>A creator drops PNG files into {@value #DROP_DIRECTORY} below the game directory, or points the editor at any file.
 * Import validates the file, copies it into the first writable content pack under
 * {@code assets/<namespace>/textures/gui/hud/custom_huds/}, and returns the identifier the copied file will have. The
 * source file is never modified, nothing is ever written into the mod's own resources, and an existing file is never
 * overwritten: a name collision gets a numeric suffix instead.</p>
 */
public final class WeaponHudTextureCatalog {

    /** Folder, below the game directory, that creators drop textures into. */
    public static final String DROP_DIRECTORY = "config/arg_weaponry_textures";

    /** Folder, inside a pack's {@code textures/gui/hud} directory, that the editor imports files into. */
    public static final String IMPORT_FOLDER = "custom_huds";

    /** The largest PNG the importer accepts; a HUD texture is never anywhere near this. */
    private static final long MAXIMUM_BYTES = 8L * 1024L * 1024L;

    /** The largest width or height the importer accepts, matching the largest HUD dimension. */
    private static final int MAXIMUM_DIMENSION = 4096;

    /** The PNG signature, checked before anything is copied. */
    private static final int[] PNG_MAGIC = {0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    /** Starter templates shipped in the mod's own namespace, offered as examples and never written to. */
    private static final List<String> BUILT_IN_TEMPLATES = List.of(
            "arg_weaponry:textures/gui/hud/templates/hud_background",
            "arg_weaponry:textures/gui/hud/templates/hud_overlay");

    /** Where an entry comes from. */
    public enum Source {
        /** A template shipped in the mod's resources. */
        BUILT_IN("Built-in template"),
        /** A texture a content pack already ships. */
        PACK("Content pack");

        private final String label;

        Source(String label) {
            this.label = label;
        }

        /** @return the short label shown beside the identifier */
        public String label() {
            return label;
        }
    }

    /**
     * One selectable texture.
     *
     * @param identifier the value a HUD document stores, e.g. {@code arg_pack:textures/gui/hud/custom_huds/frame}
     * @param label      the file name, shown first
     * @param detail     where the texture comes from
     * @param source     the kind of source
     */
    public record Entry(String identifier, String label, String detail, Source source) {
    }

    /**
     * The outcome of an import.
     *
     * @param ok         whether the file was copied
     * @param identifier the {@code namespace:path} of the copied texture, never {@code null} when {@code ok}
     * @param message    a human readable explanation, always set
     */
    public record ImportResult(boolean ok, String identifier, String message) {

        static ImportResult failure(String message) {
            return new ImportResult(false, null, message);
        }
    }

    private WeaponHudTextureCatalog() {
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return the folder creators drop PNGs into; it is not created until something is imported
     */
    public static Path dropDirectory(Path gameDirectory) {
        return gameDirectory == null ? null : gameDirectory.resolve(DROP_DIRECTORY);
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return every {@code .png} in the drop folder, sorted by file name
     */
    public static List<Path> candidates(Path gameDirectory) {
        Path directory = dropDirectory(gameDirectory);
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(directory)) {
            stream.filter(path -> Files.isRegularFile(path)
                            && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png"))
                    .sorted()
                    .forEach(files::add);
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The HUD editor texture folder '{}' could not be read: {}", directory,
                    exception.getMessage());
        }
        return List.copyOf(files);
    }

    /**
     * Lists the textures a HUD may select: the mod's starter templates first, then every pack texture by identifier.
     *
     * @param packs the discovered content packs, may be {@code null}
     * @return the entries, sorted by source and then identifier
     */
    public static List<Entry> entries(List<ContentPack> packs) {
        List<Entry> entries = new ArrayList<>();
        for (String identifier : BUILT_IN_TEMPLATES) {
            if (builtInExists(identifier)) {
                entries.add(new Entry(identifier, fileName(identifier),
                        Source.BUILT_IN.label() + " | arg_weaponry", Source.BUILT_IN));
            }
        }
        if (packs != null) {
            for (ContentPack pack : packs) {
                if (pack == null || pack.root() == null) {
                    continue;
                }
                for (String namespace : pack.resourceNamespaces()) {
                    entries.addAll(packEntries(pack, namespace));
                }
            }
        }
        entries.sort(Comparator.comparing(Entry::source).thenComparing(Entry::identifier));
        return List.copyOf(entries);
    }

    /**
     * Imports one PNG into the first writable content pack.
     *
     * @param packs       every loaded content pack
     * @param file        the file the creator chose, never modified
     * @param displayName the name to derive the file name from, may be {@code null} to use the file name
     * @return the import outcome
     */
    public static ImportResult importTexture(List<ContentPack> packs, Path file, String displayName) {
        if (file == null || !Files.isRegularFile(file) || !Files.isReadable(file)) {
            return ImportResult.failure("The selected texture file could not be read");
        }
        String name = file.getFileName().toString();
        if (!name.toLowerCase(Locale.ROOT).endsWith(".png")) {
            return ImportResult.failure("Only PNG textures are supported (.png)");
        }
        try {
            if (Files.size(file) > MAXIMUM_BYTES) {
                return ImportResult.failure("The texture is larger than " + (MAXIMUM_BYTES / (1024 * 1024))
                        + " MiB; a HUD texture should be far smaller");
            }
            int[] size = pngSize(file);
            if (size == null) {
                return ImportResult.failure("The file is not a PNG image (its signature or IHDR header is invalid)");
            }
            if (size[0] < 1 || size[1] < 1 || size[0] > MAXIMUM_DIMENSION || size[1] > MAXIMUM_DIMENSION) {
                return ImportResult.failure("The texture size " + size[0] + "x" + size[1]
                        + " is outside the supported 1.." + MAXIMUM_DIMENSION + " pixels");
            }
        } catch (IOException exception) {
            return ImportResult.failure("The texture could not be inspected: " + exception.getMessage());
        }
        List<ContentPack> writable = writablePacks(packs);
        if (writable.isEmpty()) {
            return ImportResult.failure("No writable content pack is available to import into");
        }
        String base = baseName(displayName == null || displayName.isBlank() ? name : displayName);
        ContentPack destination = writable.get(0);
        String namespace = destination.resourceNamespaces().get(0);
        Path directory = destination.root().resolve("assets").resolve(namespace)
                .resolve("textures").resolve("gui").resolve("hud").resolve(IMPORT_FOLDER);
        try {
            Files.createDirectories(directory);
        } catch (IOException | RuntimeException exception) {
            return ImportResult.failure("The texture directory could not be created: " + exception.getMessage());
        }
        for (int attempt = 0; attempt < 1000; attempt++) {
            String candidate = attempt == 0 ? base : base + "_" + (attempt + 1);
            Path target = directory.resolve(candidate + ".png");
            if (Files.exists(target)) {
                continue;
            }
            try {
                Files.copy(file, target);
                String identifier = namespace + ":textures/gui/hud/" + IMPORT_FOLDER + "/" + candidate;
                return new ImportResult(true, identifier,
                        "Imported into " + destination.id() + " as " + identifier);
            } catch (FileAlreadyExistsException race) {
                // Another import won the race; try the next suffix rather than overwriting it.
            } catch (IOException | RuntimeException exception) {
                Constants.LOG.warn("[ARG] The texture '{}' could not be imported: {}", file, exception.getMessage());
                return ImportResult.failure("The texture could not be copied: " + exception.getMessage());
            }
        }
        return ImportResult.failure("No free file name was found for '" + base + "'");
    }

    // ---------------------------------------------------------------- discovery

    private static List<Entry> packEntries(ContentPack pack, String namespace) {
        Path root = pack.root().resolve("assets").resolve(namespace).resolve("textures").resolve("gui").resolve("hud");
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        List<Entry> entries = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(root, 6)) {
            stream.filter(path -> Files.isRegularFile(path)
                            && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png"))
                    .filter(path -> !path.startsWith(root.resolve("hud_editor")))
                    .sorted()
                    .forEach(path -> {
                        String relative = root.relativize(path).toString().replace('\\', '/');
                        String identifier = namespace + ":textures/gui/hud/"
                                + relative.substring(0, relative.length() - ".png".length());
                        entries.add(new Entry(identifier, path.getFileName().toString(), pack.id(), Source.PACK));
                    });
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] The HUD editor could not list the textures of pack '{}': {}", pack.id(),
                    exception.getMessage());
        }
        return entries;
    }

    private static boolean builtInExists(String identifier) {
        int separator = identifier.indexOf(':');
        String namespace = identifier.substring(0, separator);
        String path = identifier.substring(separator + 1);
        return WeaponHudTextureCatalog.class.getResource("/assets/" + namespace + "/" + path + ".png") != null;
    }

    private static String fileName(String identifier) {
        int slash = identifier.lastIndexOf('/');
        return slash < 0 ? identifier : identifier.substring(slash + 1);
    }

    /** @return the writable packs, in discovery order */
    private static List<ContentPack> writablePacks(List<ContentPack> packs) {
        List<ContentPack> writable = new ArrayList<>();
        if (packs == null) {
            return writable;
        }
        for (ContentPack pack : packs) {
            if (pack == null || pack.root() == null || pack.resourceNamespaces().isEmpty()) {
                continue;
            }
            if (Files.isDirectory(pack.root()) && Files.isWritable(pack.root())) {
                writable.add(pack);
            }
        }
        return writable;
    }

    /** Strips any directory part and the extension, then slugifies, so a path can never escape the import folder. */
    private static String baseName(String source) {
        String name = source.trim();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        if (name.toLowerCase(Locale.ROOT).endsWith(".png")) {
            name = name.substring(0, name.length() - 4);
        }
        String slug = WeaponHudCatalog.slug(name);
        return slug.isEmpty() ? "custom_texture" : slug;
    }

    /**
     * @param file a PNG file
     * @return {@code {width, height}} from the IHDR chunk, or {@code null} when the file is not a PNG
     */
    private static int[] pngSize(Path file) throws IOException {
        byte[] header = new byte[24];
        try (InputStream stream = Files.newInputStream(file)) {
            if (stream.readNBytes(header, 0, header.length) < header.length) {
                return null;
            }
        }
        for (int index = 0; index < PNG_MAGIC.length; index++) {
            if ((header[index] & 0xFF) != PNG_MAGIC[index]) {
                return null;
            }
        }
        return new int[]{channel(header, 16), channel(header, 20)};
    }

    private static int channel(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 24) | ((bytes[offset + 1] & 0xFF) << 16)
                | ((bytes[offset + 2] & 0xFF) << 8) | (bytes[offset + 3] & 0xFF);
    }
}
