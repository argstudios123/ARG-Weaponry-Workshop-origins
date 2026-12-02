package com.arg_studios.arg_weaponry.client.hud.editor;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Writes a HUD document to the two destinations the editor offers.
 *
 * <p>The document shape is exactly the one {@link WeaponHudDocument#toJson()} produces, so an export round-trips through the
 * game's own parser. Writes are atomic (temporary file, then one move) and a failed export never leaves a half-written file.
 * Overwrite decisions belong to the screen: this class only writes what it is asked to write.</p>
 */
public final class WeaponHudExporter {

    /** Directory below {@code assets/<namespace>} that receives a content-pack export. */
    public static final String PACK_DIRECTORY = "hud_ui";

    /** The file suffix of every exported document. */
    public static final String FILE_SUFFIX = ".json";

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private WeaponHudExporter() {
    }

    /**
     * The outcome of an export attempt.
     *
     * @param ok      whether the file was written
     * @param message a human readable explanation, shown in the editor status line
     * @param file    the file that was written, or the file the attempt targeted on failure
     */
    public record Result(boolean ok, String message, Path file) {
    }

    /**
     * @param pack      the destination pack
     * @param namespace the pack resource namespace that will own the document
     * @param fileName  the requested file name
     * @return the file a content-pack export writes
     */
    public static Path contentPackTarget(ContentPack pack, String namespace, String fileName) {
        return pack.root().resolve("assets").resolve(namespace).resolve(PACK_DIRECTORY)
                .resolve(WeaponHudCatalog.fileName(fileName));
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @param fileName      the requested file name
     * @return the file a custom-folder export writes
     */
    public static Path customTarget(Path gameDirectory, String fileName) {
        return WeaponHudCatalog.customDirectory(gameDirectory).resolve(WeaponHudCatalog.fileName(fileName));
    }

    /**
     * @param namespace the namespace the document should be identified in, or {@code null} to leave {@code hud_id} alone
     * @param slug      the slug used for the identifier's path
     * @param document  the document to adjust
     * @return the same object, with a rewritten {@code hud_id} when a namespace was supplied
     */
    public static JsonObject withIdentity(JsonObject document, String namespace, String slug) {
        if (namespace != null && !namespace.isBlank() && slug != null && !slug.isBlank()) {
            document.addProperty("hud_id", namespace + ":" + WeaponHudCatalog.slug(slug));
        }
        return document;
    }


    /**
     * Writes one document atomically.
     *
     * @param file     the destination file
     * @param document the complete document
     * @return the outcome, never {@code null}
     */
    public static Result write(Path file, JsonObject document) {
        if (file == null || document == null) {
            return new Result(false, "There is no HUD document to export", file);
        }
        String text = WRITER.toJson(document) + System.lineSeparator();
        Path temporary = null;
        try {
            Files.createDirectories(file.getParent());
            temporary = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".tmp");
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFailure) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            temporary = null;
            Constants.LOG.info("[ARG] Ammo HUD exported to {}", file);
            return new Result(true, "Exported to " + file, file);
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] Ammo HUD export to {} failed: {}", file, exception.getMessage());
            return new Result(false, "Could not write " + file.getFileName() + ": " + describe(exception), file);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // The destination file was never touched.
                }
            }
        }
    }

    /**
     * @param pack the destination pack
     * @return the first resource namespace the pack provides, or {@code null} when it provides none
     */
    public static String firstNamespace(ContentPack pack) {
        if (pack == null || pack.resourceNamespaces().isEmpty()) {
            return null;
        }
        return pack.resourceNamespaces().getFirst();
    }

    /**
     * Finds a HUD document with the same base name anywhere in a pack's {@code hud_ui} directories.
     *
     * <p>The resolver accepts both {@code hud_ui/<name>.json} and {@code hud_ui/weapons/<name>.json}; exporting a second file
     * with the same base name would shadow one of them. This check therefore looks at the whole directory, not only at the
     * exact target path.</p>
     *
     * @param pack     the destination pack
     * @param fileName the requested file name
     * @return the existing file, or {@code null}
     */
    public static Path existingContentPackFile(ContentPack pack, String fileName) {
        if (pack == null || pack.root() == null) {
            return null;
        }
        String base = WeaponHudCatalog.stripSuffix(WeaponHudCatalog.fileName(fileName));
        for (String namespace : pack.resourceNamespaces()) {
            Path root = pack.root().resolve("assets").resolve(namespace).resolve("hud_ui");
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (java.util.stream.Stream<Path> walk = Files.walk(root)) {
                for (Path file : walk.filter(Files::isRegularFile).sorted().toList()) {
                    if (WeaponHudCatalog.stripSuffix(file.getFileName().toString()).equalsIgnoreCase(base)) {
                        return file;
                    }
                }
            } catch (IOException ignored) {
                // An unreadable directory is reported by the write attempt if the user continues.
            }
        }
        return null;
    }

    /**
     * @param directory the custom HUD directory
     * @param fileName  the requested file name
     * @return an existing document with the same base name anywhere in the custom folder, or {@code null}
     */
    public static Path existingCustomFile(Path directory, String fileName) {
        if (directory == null) {
            return null;
        }
        String base = WeaponHudCatalog.stripSuffix(WeaponHudCatalog.fileName(fileName));
        if (!Files.isDirectory(directory)) {
            return null;
        }
        try (java.util.stream.Stream<Path> walk = Files.walk(directory)) {
            for (Path file : walk.filter(Files::isRegularFile).sorted().toList()) {
                if (WeaponHudCatalog.stripSuffix(file.getFileName().toString()).equalsIgnoreCase(base)) {
                    return file;
                }
            }
        } catch (IOException ignored) {
            // An unreadable directory is reported by the write attempt if the user continues.
        }
        return null;
    }

    private static String describe(Throwable exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? exception.getClass().getSimpleName() : message;
    }
}
