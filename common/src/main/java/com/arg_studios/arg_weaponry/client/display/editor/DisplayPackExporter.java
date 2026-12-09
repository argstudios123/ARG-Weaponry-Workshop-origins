package com.arg_studios.arg_weaponry.client.display.editor;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplayLoader;
import com.arg_studios.arg_weaponry.item.AmmunitionItem;
import com.arg_studios.arg_weaponry.item.AttachmentItem;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackResources;
import com.arg_studios.arg_weaponry.platform.Services;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Writes edited {@code display_views} into the item's content-pack display file, preserving every other field.
 */
public final class DisplayPackExporter {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private DisplayPackExporter() {
    }

    /**
     * Where the pack file would be written, without writing it.
     *
     * @param editor the editor
     * @return the target file, or {@code null} when it cannot be resolved
     */
    public static Path target(DisplayEditor editor) {
        if (editor == null || !editor.hasSubject()) {
            return null;
        }
        ContentPack pack = packOf(editor);
        ResourceId displayId = displayIdOf(editor);
        if (pack == null || displayId == null) {
            return null;
        }
        Path resolved = ContentPackResources.find(pack, displayId, WeaponDisplayLoader.DISPLAY_DIRECTORY,
                ContentPackResources.JSON_SUFFIXES).map(ContentPackResources.Resolved::file).orElse(null);
        Path source = projectSource(pack, displayId);
        if (source != null && Files.isRegularFile(source)) {
            return source;
        }
        if (resolved != null && Files.isWritable(resolved.getParent())) {
            return resolved;
        }
        Path game = Services.GAME_DIRECTORY.getGameDirectory();
        if (game == null) {
            return resolved;
        }
        return game.resolve("arg_weaponry").resolve(pack.id()).resolve("assets").resolve(displayId.namespace())
                .resolve(WeaponDisplayLoader.DISPLAY_DIRECTORY).resolve(displayId.path() + ".json");
    }

    /**
     * Writes {@code display_views} into the existing display document.
     *
     * @param editor  the editor
     * @param target  the file to write
     * @param views   the edited {@code display_views} object
     * @return a dialog outcome
     */
    public static DisplayEditor.ExportOutcome write(DisplayEditor editor, Path target, JsonObject views) {
        if (target == null) {
            return new DisplayEditor.ExportOutcome(false, null, "Export failed",
                    "The content-pack display file could not be resolved.");
        }
        try {
            Files.createDirectories(target.getParent());
            JsonObject document = withDisplayViews(readOrEmpty(target), views);
            if (Files.isRegularFile(target)) {
                Path backup = target.resolveSibling(target.getFileName() + "." + STAMP.format(LocalDateTime.now())
                        + ".bak");
                Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(target, toPretty(document), StandardCharsets.UTF_8);
            return new DisplayEditor.ExportOutcome(true, target, "Display JSON exported",
                    editor.displayName() + "\n" + target.toAbsolutePath());
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] Content-pack display export failed: {}", exception.getMessage());
            return new DisplayEditor.ExportOutcome(false, target, "Export failed", exception.getMessage());
        }
    }

    /**
     * Replaces {@code display_views} and keeps every other field in the original order, with
     * {@code display_views} last.
     *
     * @param existing the current document
     * @param views    the edited views
     * @return a copy with {@code display_views} set
     */
    public static JsonObject withDisplayViews(JsonObject existing, JsonObject views) {
        JsonObject document = new JsonObject();
        if (existing != null) {
            for (var entry : existing.entrySet()) {
                if (!"display_views".equals(entry.getKey()) && !"display".equals(entry.getKey())) {
                    document.add(entry.getKey(), entry.getValue().deepCopy());
                }
            }
        }
        document.add("display_views", views == null ? new JsonObject() : views.deepCopy());
        return document;
    }

    /**
     * Pretty-printed JSON used by both Export JSON and Export to Content Pack.
     *
     * @param document the document
     * @return text with a trailing newline
     */
    public static String toPretty(JsonObject document) {
        return GSON.toJson(document == null ? new JsonObject() : document) + System.lineSeparator();
    }

    /**
     * Reads the item's original display document from the content pack, or an empty object.
     *
     * @param editor the editor
     * @return the original JSON object
     */
    public static JsonObject readOriginal(DisplayEditor editor) {
        Path file = target(editor);
        if (file == null || !Files.isRegularFile(file)) {
            return new JsonObject();
        }
        try {
            return readOrEmpty(file);
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] Could not read original display document: {}", exception.getMessage());
            return new JsonObject();
        }
    }

    private static JsonObject readOrEmpty(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return new JsonObject();
        }
        JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
        return parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
    }

    private static Path projectSource(ContentPack pack, ResourceId displayId) {
        Path cwd = Path.of("").toAbsolutePath();
        Path bundled = cwd.resolve("common/src/main/resources/assets/arg_weaponry/weapon_packs")
                .resolve(pack.id()).resolve("assets").resolve(displayId.namespace())
                .resolve(WeaponDisplayLoader.DISPLAY_DIRECTORY).resolve(displayId.path() + ".json");
        return Files.isRegularFile(bundled) ? bundled : null;
    }

    private static ContentPack packOf(DisplayEditor editor) {
        if (editor.item() instanceof WeaponItem weapon) {
            return weapon.pack();
        }
        if (editor.item() instanceof AttachmentItem attachment) {
            return attachment.pack();
        }
        if (editor.item() instanceof AmmunitionItem ammo) {
            return ammo.pack();
        }
        return null;
    }

    private static ResourceId displayIdOf(DisplayEditor editor) {
        if (editor.item() instanceof WeaponItem weapon && weapon.definition() != null) {
            return weapon.definition().display();
        }
        if (editor.item() instanceof AttachmentItem attachment && attachment.definition() != null) {
            return attachment.definition().displayDocument();
        }
        if (editor.item() instanceof AmmunitionItem ammo && ammo.definition() != null) {
            return ammo.definition().display();
        }
        return null;
    }
}
