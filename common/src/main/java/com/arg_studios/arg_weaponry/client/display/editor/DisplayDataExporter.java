package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreviewExporter;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Reads and writes the in-game display editor's documents.
 *
 * <p>The export lives beside the recoil exports, under
 * {@code <game directory>/arg_weapon_data/arg_display_data/<weapon id>.json}, and keeps the exact
 * {@code display_views} schema the content packs and the previous Blockbench workflow use. Writes are atomic (temporary file
 * then one move), so a failed export can never leave a half-written document. Content packs are never modified.</p>
 */
public final class DisplayDataExporter {

    /** Directory below the game directory that receives display exports. */
    public static final String DIRECTORY = "arg_weapon_data/arg_display_data";

    /** Suffix of every exported file. */
    public static final String FILE_SUFFIX = RecoilPreviewExporter.FILE_SUFFIX;

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private DisplayDataExporter() {
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @param identifier    the selected weapon's identifier
     * @return the file this weapon's display document is exported to
     */
    public static Path pathFor(Path gameDirectory, String identifier) {
        return gameDirectory.resolve(DIRECTORY).resolve(RecoilPreviewExporter.fileNameFor(identifier));
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @param identifier    the selected weapon's identifier
     * @return the exported document text, or {@code null} when no file exists
     */
    public static String read(Path gameDirectory, String identifier) {
        if (gameDirectory == null) {
            return null;
        }
        Path file = pathFor(gameDirectory, identifier);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] Could not read the display export {}: {}", file, exception.getMessage());
            return null;
        }
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @param identifier    the selected weapon's identifier
     * @param document      the {@code display_views} document
     * @return the written text, or {@code null} when the write failed
     */
    public static String write(Path gameDirectory, String identifier, JsonObject document) {
        if (gameDirectory == null || document == null) {
            return null;
        }
        String text = WRITER.toJson(document) + System.lineSeparator();
        Path file = pathFor(gameDirectory, identifier);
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
            Constants.LOG.info("[ARG] Weapon display exported to {}", file);
            return text;
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] Weapon display export to {} failed: {}", file, exception.getMessage());
            return null;
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // Harmless: the target file was not modified.
                }
            }
        }
    }
}
