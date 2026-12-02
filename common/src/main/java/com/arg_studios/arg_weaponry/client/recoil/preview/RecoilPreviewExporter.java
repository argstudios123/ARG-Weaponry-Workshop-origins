package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.recoil.RecoilProfile;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Writes a previewed {@code sustained_firing_recoil} block as a standalone, paste-ready JSON document.
 *
 * <p>The export never touches a content pack: the only file written is
 * {@code <game directory>/arg_weapon_data/sustained_firing_recoil_data/<weapon>.json}. The document contains exactly one top-level block, so its contents
 * can be copied into the corresponding weapon definition unchanged.</p>
 *
 * <p>Existing exports are replaced safely: the new document is written to a temporary file in the same directory and
 * then moved over the target in one operation, so a failed write can never leave a half-written configuration behind.
 * An existing file is reported as overwritten instead of being silently merged.</p>
 */
public final class RecoilPreviewExporter {

    /** Directory below the game directory that receives exported recoil configurations. */
    public static final String DIRECTORY = "arg_weapon_data/sustained_firing_recoil_data";

    /** Suffix of every exported file. */
    public static final String FILE_SUFFIX = ".json";

    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private RecoilPreviewExporter() {
    }

    /**
     * The outcome of one export.
     *
     * @param success     whether the document was written
     * @param file        the target file, or {@code null} when the target could not be resolved
     * @param overwritten whether a previous export was replaced
     * @param message     a short, player-readable result message
     */
    public record Result(boolean success, Path file, boolean overwritten, String message) {
    }

    /**
     * Builds the exported document.
     *
     * @param config the block to export
     * @return the JSON tree, with the schema's own key spelling and property order
     */
    public static JsonObject document(RecoilProfile.Sustained config) {
        RecoilProfile.Sustained safe = config == null ? RecoilProfile.Sustained.NONE : config;
        JsonObject block = new JsonObject();
        // Ordered exactly as the documented block, so the exported file reads like the definition it will be pasted into.
        block.addProperty("sustained_recoil_global_strength", clean(safe.sustainedRecoilGlobalStrength()));
        block.addProperty("positionZCap", clean(safe.positionZCap()));
        block.addProperty("positionZIncrement", clean(safe.positionZIncrement()));
        block.addProperty("pitchIncrement", clean(safe.pitchIncrement()));
        block.addProperty("positionYIncrement", clean(safe.positionYIncrement()));
        block.addProperty("aiming_modifier", clean(safe.aimingModifier()));
        JsonObject root = new JsonObject();
        root.add("sustained_firing_recoil", block);
        return root;
    }

    /**
     * Keeps the exported text free of binary floating-point noise (for example {@code 0.30000000000000004}) without
     * changing any value at the precision these properties are authored at.
     *
     * @param value a sanitised property value
     * @return the value rounded to six decimals, or zero when it is not finite
     */
    private static double clean(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.round(value * 1_000_000.0) / 1_000_000.0;
    }

    /**
     * @param config the block to export
     * @return the formatted JSON document, without a trailing line separator
     */
    public static String json(RecoilProfile.Sustained config) {
        return WRITER.toJson(document(config));
    }

    /**
     * Turns a weapon identity into the export file name.
     *
     * <p>{@code arg_pack:weapons/assault_rifles/ak47} becomes {@code ak47.json}, which is the identifier a creator
     * recognises. A namespace is never part of the file name, and every character that is unsafe on a filesystem is
     * replaced with an underscore.</p>
     *
     * @param identifier the selected weapon's {@code weapon_id} or registry id, may be {@code null}
     * @return a non-empty file name ending in {@value #FILE_SUFFIX}
     */
    public static String fileNameFor(String identifier) {
        String raw = identifier == null ? "" : identifier.trim();
        int colon = raw.indexOf(':');
        if (colon >= 0) {
            raw = raw.substring(colon + 1);
        }
        int slash = raw.lastIndexOf('/');
        if (slash >= 0) {
            raw = raw.substring(slash + 1);
        }
        if (raw.toLowerCase(java.util.Locale.ROOT).endsWith(FILE_SUFFIX)) {
            raw = raw.substring(0, raw.length() - FILE_SUFFIX.length());
        }
        String safe = raw.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        if (safe.isEmpty() || safe.equals(".") || safe.equals("..")) {
            safe = "weapon";
        }
        return safe + FILE_SUFFIX;
    }

    /**
     * Writes one preview configuration into {@code <gameDirectory>/arg_weapon_data/sustained_firing_recoil_data}.
     *
     * @param gameDirectory the Minecraft game directory
     * @param identifier    the selected weapon's identifier
     * @param config        the block to export
     * @return the result, never {@code null}
     */
    public static Result export(Path gameDirectory, String identifier, RecoilProfile.Sustained config) {
        if (gameDirectory == null) {
            return new Result(false, null, false, "Export failed: the game directory is not available");
        }
        String fileName = fileNameFor(identifier);
        Path directory = gameDirectory.resolve(DIRECTORY);
        Path target = directory.resolve(fileName);
        boolean overwritten = Files.isRegularFile(target);
        Path temporary = null;
        try {
            Files.createDirectories(directory);
            temporary = Files.createTempFile(directory, fileName + ".", ".tmp");
            Files.writeString(temporary, json(config) + System.lineSeparator(), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFailure) {
                // Some filesystems cannot rename atomically; the replace is still a single move, never an append.
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            temporary = null;
            Constants.LOG.info("[ARG] Recoil preview exported to {} ({}existing file)", target,
                    overwritten ? "replaced " : "no ");
            return new Result(true, target, overwritten,
                    (overwritten ? "Overwrote " : "Exported ") + target);
        } catch (IOException | RuntimeException exception) {
            Constants.LOG.warn("[ARG] Recoil preview export to {} failed: {}", target, exception.getMessage());
            return new Result(false, target, overwritten, "Export failed: " + exception.getMessage());
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // A leftover temporary file is harmless; the target was not modified.
                }
            }
        }
    }
}

