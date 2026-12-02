package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.hud.editor.WeaponHudCatalog;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

/**
 * Reads HUD documents from the game-directory folder the editor exports to.
 *
 * <p>Content packs are not mounted as resource packs, so a document exported to
 * {@code <gameDir>/arg_weapon_data/hud_ui/weapon_hud/} would otherwise be invisible to the game. {@link WeaponHudConfigs}
 * asks this class when a pack does not provide the weapon's HUD reference, which makes an exported HUD immediately usable
 * without introducing a second schema: the file is parsed by the same {@link WeaponHudConfigParser}.</p>
 *
 * <p>Pure filesystem code, so the lookup and its failure cases are testable headlessly and behave the same on Fabric and
 * NeoForge.</p>
 */
public final class WeaponHudCustomFolder {

    private WeaponHudCustomFolder() {
    }

    /**
     * @param gameDirectory the Minecraft game directory
     * @return the custom HUD directory
     */
    public static Path directory(Path gameDirectory) {
        return WeaponHudCatalog.customDirectory(gameDirectory);
    }

    /**
     * Resolves a weapon/HUD reference against the custom folder.
     *
     * <p>The reference may be bare ({@code my_hud}) or namespaced ({@code arg_weaponry:my_hud}); only the path part is used
     * for the file name, exactly as the content-pack lookup only uses the path. Both {@code .json} and suffix-less spellings
     * are accepted.</p>
     *
     * @param gameDirectory the Minecraft game directory
     * @param reference     the reference a weapon wrote, may be {@code null}
     * @return the document, or empty when there is no matching file
     */
    public static Optional<Path> resolve(Path gameDirectory, String reference) {
        if (gameDirectory == null || reference == null || reference.isBlank()) {
            return Optional.empty();
        }
        String value = reference.trim();
        int separator = value.indexOf(':');
        if (separator > 0) {
            value = value.substring(separator + 1);
        }
        String path = WeaponHudCatalog.stripSuffix(value);
        if (path.isEmpty() || path.startsWith("/") || path.endsWith("/") || path.contains("..")) {
            return Optional.empty();
        }
        Path root = directory(gameDirectory).normalize();
        Path candidate = root.resolve(path + WeaponHudCatalog.FILE_SUFFIX).normalize();
        if (candidate.startsWith(root) && Files.isRegularFile(candidate)) {
            return Optional.of(candidate);
        }
        // A namespaced reference such as arg_pack:my_hud exported to the custom folder is stored as my_hud.json.
        String base = path.substring(path.lastIndexOf('/') + 1);
        if (!base.equals(path)) {
            Path flattened = root.resolve(base + WeaponHudCatalog.FILE_SUFFIX).normalize();
            if (flattened.startsWith(root) && Files.isRegularFile(flattened)) {
                return Optional.of(flattened);
            }
        }
        return Optional.empty();
    }

    /**
     * Reads and parses a custom HUD document.
     *
     * @param file the document
     * @return the parsed configuration, or empty when the file is missing or unreadable
     */
    public static Optional<WeaponHudConfig> read(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] The custom HUD document {} could not be read: {}", file, exception.getMessage());
            return Optional.empty();
        }
        JsonElement parsed;
        try {
            parsed = JsoncReader.parse(text);
        } catch (JsoncReader.JsoncException exception) {
            Constants.LOG.warn("[ARG] The custom HUD document {} is not valid JSON: {}", file,
                    exception.describe());
            return Optional.empty();
        }
        if (!parsed.isJsonObject()) {
            Constants.LOG.warn("[ARG] The custom HUD document {} must be a JSON object", file);
            return Optional.empty();
        }
        JsonObject root = parsed.getAsJsonObject();
        String relative = file.getFileName().toString();
        ValidationReport report = new ValidationReport();
        ResourceId hinted = hint(root, file);
        WeaponHudConfig config = WeaponHudConfigParser.parse(root, "custom_hud", relative, hinted, report);
        report.logAll();
        if (config.enabled()) {
            Constants.LOG.info("[ARG] Loaded custom weapon HUD from {}", file);
        }
        return Optional.of(config);
    }

    private static ResourceId hint(JsonObject root, Path file) {
        JsonElement raw = root.get("hud_id");
        if (raw != null && raw.isJsonPrimitive() && raw.getAsJsonPrimitive().isString()) {
            ResourceId.Result parsed = ResourceId.tryParse(raw.getAsString());
            if (parsed.isValid()) {
                return parsed.id();
            }
        }
        String base = file.getFileName().toString();
        int dot = base.toLowerCase(Locale.ROOT).lastIndexOf(WeaponHudCatalog.FILE_SUFFIX);
        if (dot > 0) {
            base = base.substring(0, dot);
        }
        try {
            return new ResourceId(Constants.MOD_ID, WeaponHudCatalog.slug(base));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}