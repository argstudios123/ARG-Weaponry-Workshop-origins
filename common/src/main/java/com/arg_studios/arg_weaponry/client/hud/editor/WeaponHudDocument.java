package com.arg_studios.arg_weaponry.client.hud.editor;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.hud.AmmoCondition;
import com.arg_studios.arg_weaponry.client.hud.HudFontRasterization;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfigs;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudCustomFolder;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One HUD document open in the editor: the saved values, the edited values and the file they belong to.
 *
 * <h2>The JSON is the source of truth</h2>
 * <p>The document keeps the parsed {@link WeaponHudConfig} the game already loaded - which retains the whole source object - and
 * writes an edit back by <em>patching</em> that source: only the properties the editor exposes are overwritten, so the colours,
 * the fonts, {@code animation}, {@code ads_visibility}, {@code bolt_italic}, {@code hideOnReloadText} and anything a future
 * build adds stay exactly as the pack wrote them. Nothing is renamed, invented or dropped.</p>
 *
 * <h2>Safety</h2>
 * <p>Nothing is written until {@link #save()}; {@link #reset()} restores the last saved values and {@link #discard()} throws the
 * working copy away, so a Cancel can never lose a document. A save is refused while {@link #validation()} reports a problem and
 * is atomic when it happens, and it only ever writes the file the loaded document came from.</p>
 *
 * <p>Free of Minecraft types, so the whole round trip is asserted headlessly.</p>
 */
public final class WeaponHudDocument {

    /** The five editable things the properties panel lists. */
    public enum Target {

        /** The magazine counter. */
        AMMO_COUNTER("Ammo Counter", false),

        /** The reserve counter. */
        RESERVE_AMMO("Reserve Ammo", false),

        /** The fire-mode label. */
        FIRE_MODE("Fire Mode Text", false),

        /** The reloading notification. */
        RELOADING("Reloading Text", true),

        /** The low-ammunition warning. */
        LOW_AMMO("Low Ammo Text", true);

        private final String label;
        private final boolean notification;

        Target(String label, boolean notification) {
            this.label = label;
            this.notification = notification;
        }

        /** @return the name the properties panel shows. */
        public String label() {
            return label;
        }

        /** @return whether this target is a notification rather than an element. */
        public boolean isNotification() {
            return notification;
        }
    }

    /** The outcome of a save attempt. */
    public record Result(boolean ok, String message) {
    }

    /** Pretty printed, no HTML escaping, one trailing newline - the same shape as the shipped documents. */
    private static final Gson WRITER = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final ContentPack pack;
    private final String packId;
    private final String reference;
    private final Path file;
    private WeaponHudConfig saved;
    private WeaponHudConfig current;

    private WeaponHudDocument(ContentPack pack, String packId, String reference, Path file, WeaponHudConfig config) {
        this.pack = pack;
        this.packId = packId;
        this.reference = reference;
        this.file = file;
        this.saved = config;
        this.current = config;
    }

    /**
     * Creates an empty, valid HUD document that belongs to no content pack yet.
     *
     * <p>The identifier uses the mod's own namespace ({@code arg_weaponry}) and the project's identifier rules, so the
     * document is valid before it is exported. Exporting to a content pack rewrites the namespace to the pack's first
     * resource namespace without changing anything else.</p>
     *
     * @param displayName the human readable name the creator typed
     * @return a new working document with sensible defaults; its {@link #file()} is {@code null} until it is exported
     */
    public static WeaponHudDocument createNew(String displayName) {
        return createNew(displayName, Constants.MOD_ID);
    }

    /**
     * Creates an empty, valid HUD document whose identifier uses the namespace the creator chose.
     *
     * <p>The namespace is validated with the same identifier rules as the path. An unusable namespace falls back to the
     * mod's own namespace, so a typo can never produce a document the parser would reject.</p>
     *
     * @param displayName the human readable name the creator typed
     * @param namespace   the content-pack namespace for the generated {@code hud_id}
     * @return a new working document with sensible defaults; its {@link #file()} is {@code null} until it is exported
     */
    public static WeaponHudDocument createNew(String displayName, String namespace) {
        String name = displayName == null || displayName.isBlank() ? "New HUD" : displayName.trim();
        String slug = WeaponHudCatalog.slug(name);
        ResourceId.Result parsed = ResourceId.tryParse((namespace == null ? "" : namespace.trim()) + ":" + slug);
        ResourceId id = parsed.isValid() ? parsed.id() : new ResourceId(Constants.MOD_ID, slug);
        WeaponHudConfig.Element fireMode = WeaponHudConfig.Element.fireMode().withEnabled(true);
        WeaponHudConfig.TextBlock reloading = new WeaponHudConfig.TextBlock(
                WeaponHudConfig.DEFAULT_RELOADING_TEXT, WeaponHudConfig.Anchor.CENTER, 0.0, 0.0,
                WeaponHudConfig.TextBlock.DEFAULT_SIZE, WeaponHudConfig.DEFAULT_TRANSPARENCY,
                new WeaponHudConfig.TextStyle(WeaponHudConfig.TextStyle.DEFAULT_FONT, false, false, false, true, false,
                        WeaponHudConfig.DEFAULT_COLOR, WeaponHudConfig.DEFAULT_EMPTY_COLOR),
                WeaponHudConfig.Animation.DISABLED, WeaponHudConfig.AdsVisibility.SHOW, true);
        WeaponHudConfig.TextBlock lowAmmoText = new WeaponHudConfig.TextBlock(
                WeaponHudConfig.DEFAULT_LOW_AMMO_TEXT, WeaponHudConfig.Anchor.CENTER, 0.0, 0.0,
                WeaponHudConfig.TextBlock.DEFAULT_SIZE, WeaponHudConfig.DEFAULT_TRANSPARENCY,
                new WeaponHudConfig.TextStyle(WeaponHudConfig.TextStyle.DEFAULT_FONT, false, false, false, true, false,
                        WeaponHudConfig.DEFAULT_COLOR, WeaponHudConfig.DEFAULT_EMPTY_COLOR),
                WeaponHudConfig.Animation.DISABLED, WeaponHudConfig.AdsVisibility.SHOW, true);
        WeaponHudConfig.LowAmmo lowAmmo = new WeaponHudConfig.LowAmmo(lowAmmoText,
                AmmoCondition.parse("ammoCount < 5", WeaponHudConfig.DEFAULT_LOW_AMMO_THRESHOLD).condition(),
                "ammoCount < 5");
        WeaponHudConfig config = new WeaponHudConfig(true, name, id, WeaponHudConfig.DEFAULT_WIDTH,
                WeaponHudConfig.DEFAULT_HEIGHT, WeaponHudConfig.DEFAULT_PADDING, WeaponHudConfig.DEFAULT_PADDING, 0.0,
                WeaponHudConfig.Location.BOTTOM_RIGHT, null, null, null, reloading, lowAmmo,
                WeaponHudConfig.Element.ammoCounter(), WeaponHudConfig.Element.reserveAmmo(), fireMode,
                WeaponHudConfig.defaultFireModeLabels(), null, new JsonObject());
        return new WeaponHudDocument(null, "unsaved", null, null, config);
    }

    /**
     * Opens a document that lives in the editor's custom folder.
     *
     * @param file the custom-folder document
     * @return the editable document, or empty when the file cannot be parsed
     */
    public static Optional<WeaponHudDocument> loadCustom(Path file) {
        return loadFile(file, null);
    }

    /**
     * Opens a document from an explicit file and associates it with the pack that owns it (if any).
     *
     * <p>Used after an export: the editor immediately adopts the written file, so Save writes there instead of asking for
     * another destination, and the preview resolves the destination pack's textures.</p>
     *
     * @param file the document on disk
     * @param pack the owning pack, or {@code null} for the custom folder
     * @return the editable document, or empty when the file cannot be parsed
     */
    public static Optional<WeaponHudDocument> loadFile(Path file, ContentPack pack) {
        if (file == null || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        WeaponHudConfig config = WeaponHudCustomFolder.read(file).orElse(null);
        if (config == null) {
            return Optional.empty();
        }
        return Optional.of(new WeaponHudDocument(pack, pack == null ? "custom" : pack.id(), null,
                file.toAbsolutePath().normalize(), config));
    }

    /**
     * Opens a catalog entry, whether it belongs to a pack or to the custom folder.
     *
     * @param entry the entry to open
     * @return the editable document, or empty when it cannot be loaded
     */
    public static Optional<WeaponHudDocument> open(WeaponHudCatalog.Entry entry) {
        if (entry == null) {
            return Optional.empty();
        }
        if (entry.custom() || entry.pack() == null) {
            return loadCustom(entry.file());
        }
        return load(entry.pack(), entry.reference());
    }

    /**
     * Opens the HUD a weapon selects.
     *
     * @param pack      the content pack that provides the document
     * @param reference the weapon's {@code hud_id} / {@code custom_hud_ui}, may be {@code null}
     * @return the document, or empty when the pack provides no editable document (the built-in fallback HUD has no file)
     */
    public static Optional<WeaponHudDocument> load(ContentPack pack, String reference) {
        if (reference == null || reference.isBlank()) {
            return Optional.empty();
        }
        WeaponHudConfig config = WeaponHudConfigs.instance().get(pack, reference);
        if (config == null) {
            return Optional.empty();
        }
        if (pack != null && pack.root() != null && config.sourceName() != null
                && config.sourceName().contains("hud_ui/")) {
            Path root = pack.root().normalize();
            Path file = root.resolve(config.sourceName()).normalize();
            if (file.startsWith(root) && Files.isRegularFile(file)) {
                return Optional.of(new WeaponHudDocument(pack, pack.id(), reference, file, config));
            }
        }
        // The HUD may have come from the custom folder rather than the pack: export it there, or a weapon may reference it
        // directly. It is still an ordinary editable document.
        Path gameDirectory = gameDirectory();
        return WeaponHudCustomFolder.resolve(gameDirectory, reference)
                .flatMap(WeaponHudDocument::loadCustom);
    }

    private static Path gameDirectory() {
        try {
            return com.arg_studios.arg_weaponry.platform.Services.GAME_DIRECTORY.getGameDirectory();
        } catch (RuntimeException | LinkageError exception) {
            return null;
        }
    }

    /** @return the working copy the editor mutates and the preview draws. */
    public WeaponHudConfig config() {
        return current;
    }

    /** @return the values the last save wrote. */
    public WeaponHudConfig savedConfig() {
        return saved;
    }

    /** @return the pack the document belongs to; the preview resolves its textures through it. */
    public ContentPack pack() {
        return pack;
    }

    /** @return the pack the document belongs to. */
    public String packId() {
        return packId;
    }

    /** @return the reference the weapon uses, {@code null} when it named none. */
    public String reference() {
        return reference;
    }

    /** @return the file a save writes, or {@code null} for a document that has not been exported yet. */
    public Path file() {
        return file;
    }

    /** @return whether this document has no file yet, i.e. {@code Save} must ask for an export destination. */
    public boolean unsaved() {
        return file == null;
    }

    /** @return whether the document lives in the custom folder rather than a content pack. */
    public boolean custom() {
        return pack == null;
    }

    /** @return the name shown in the editor header. */
    public String displayName() {
        return current.name() == null || current.name().isBlank()
                ? current.id() == null ? "Untitled HUD" : current.id().path() : current.name();
    }

    /** @return whether the working copy differs from the last saved values. */
    public boolean dirty() {
        return !current.equals(saved);
    }

    /** Restores the last saved values, discarding every unsaved change. */
    public void reset() {
        current = saved;
    }

    /** Discards the working copy; the screen closes afterwards. */
    public void discard() {
        current = saved;
    }

    // --- edits -----------------------------------------------------------------------------------------------------

    /** The editable fields, so a setter only has to name the one it changes. */
    private static final class Editable {
        private boolean enabled;
        private String name;
        private ResourceId id;
        private int width;
        private int height;
        private int paddingX;
        private int paddingY;
        private double inertia;
        private WeaponHudConfig.Location location;
        private WeaponHudConfig.Texture background;
        private WeaponHudConfig.Texture alphaLayer;
        private WeaponHudConfig.AlphaOverlay alphaOverlay;
        private WeaponHudConfig.TextBlock reloading;
        private WeaponHudConfig.LowAmmo lowAmmo;
        private WeaponHudConfig.Element ammo;
        private WeaponHudConfig.Element reserve;
        private WeaponHudConfig.Element fireMode;
        private WeaponHudConfig.Rotation rotation;
    }

    private Editable editable() {
        Editable edit = new Editable();
        edit.enabled = current.enabled();
        edit.name = current.name();
        edit.id = current.id();
        edit.width = current.width();
        edit.height = current.height();
        edit.paddingX = current.paddingX();
        edit.paddingY = current.paddingY();
        edit.inertia = current.inertia();
        edit.location = current.location();
        edit.background = current.background();
        edit.alphaLayer = current.alphaLayer();
        edit.alphaOverlay = current.alphaOverlay();
        edit.reloading = current.reloading();
        edit.lowAmmo = current.lowAmmo();
        edit.ammo = current.ammoCounter();
        edit.reserve = current.reserveAmmo();
        edit.fireMode = current.fireMode();
        edit.rotation = current.rotation();
        return edit;
    }

    private void commit(Editable edit) {
        current = new WeaponHudConfig(edit.enabled, edit.name, edit.id, edit.width, edit.height, edit.paddingX,
                edit.paddingY, edit.inertia, edit.location, edit.background, edit.alphaLayer, edit.alphaOverlay,
                edit.reloading,
                edit.lowAmmo, edit.ammo, edit.reserve, edit.fireMode, current.fireModeLabels(), current.sourceName(),
                current.source(), edit.rotation);
    }

    public void setEnabled(boolean enabled) {
        Editable edit = editable();
        edit.enabled = enabled;
        commit(edit);
    }

    public void setName(String name) {
        Editable edit = editable();
        edit.name = name == null || name.isBlank() ? current.name() : name.trim();
        commit(edit);
    }

    public void setId(ResourceId id) {
        if (id != null) {
            Editable edit = editable();
            edit.id = id;
            commit(edit);
        }
    }

    public void setSize(int width, int height) {
        Editable edit = editable();
        edit.width = width;
        edit.height = height;
        commit(edit);
    }

    public void setPadding(int paddingX, int paddingY) {
        Editable edit = editable();
        edit.paddingX = paddingX;
        edit.paddingY = paddingY;
        commit(edit);
    }

    public void setInertia(double inertia) {
        Editable edit = editable();
        edit.inertia = inertia;
        commit(edit);
    }

    public void setLocation(WeaponHudConfig.Location location) {
        if (location != null) {
            Editable edit = editable();
            edit.location = location;
            commit(edit);
        }
    }

    public void setBackground(WeaponHudConfig.Texture texture) {
        Editable edit = editable();
        edit.background = texture;
        commit(edit);
    }

    public void setAlphaLayer(WeaponHudConfig.Texture texture) {
        Editable edit = editable();
        edit.alphaLayer = texture;
        // Clearing the overlay removes the block as well, so the saved document cannot keep a texture the editor no
        // longer shows. Replacing the texture keeps the block's own rectangle.
        if (texture == null) {
            edit.alphaOverlay = null;
        } else if (edit.alphaOverlay != null) {
            edit.alphaOverlay = new WeaponHudConfig.AlphaOverlay(texture, edit.alphaOverlay.x(),
                    edit.alphaOverlay.y(), edit.alphaOverlay.width(), edit.alphaOverlay.height());
        }
        commit(edit);
    }

    /**
     * Moves and resizes the {@code alpha_overlay} block's rectangle, keeping its texture.
     *
     * <p>Only a document that already declares the block is changed: a document that uses the flat
     * {@code alpha_layer_texture} keeps that structure, because merging the two shapes is the creator's decision, not a
     * side effect of moving a slider.</p>
     *
     * @param x      {@code x}, in GUI pixels
     * @param y      {@code y}, in GUI pixels
     * @param width  {@code overlay_size.size_by_width}, in GUI pixels
     * @param height {@code overlay_size.size_by_height}, in GUI pixels
     */
    public void setAlphaOverlayGeometry(int x, int y, int width, int height) {
        Editable edit = editable();
        if (edit.alphaOverlay == null) {
            return;
        }
        edit.alphaOverlay = new WeaponHudConfig.AlphaOverlay(edit.alphaOverlay.texture(), x, y, width, height);
        commit(edit);
    }

    /**
     * Grows or shrinks the HUD width by a number of GUI pixels, keeping the height.
     *
     * <p>This is what the preview's width arrows call, so the arrow press and the inspector row share one clamping rule.</p>
     *
     * @param delta the change, positive to grow
     */
    public void resizeWidth(int delta) {
        Editable edit = editable();
        edit.width = clampDimension(edit.width + delta);
        commit(edit);
    }

    /**
     * Grows or shrinks the HUD height by a number of GUI pixels, keeping the width.
     *
     * @param delta the change, positive to grow
     */
    public void resizeHeight(int delta) {
        Editable edit = editable();
        edit.height = clampDimension(edit.height + delta);
        commit(edit);
    }

    /**
     * Grows or shrinks the alpha overlay's width, leaving the HUD and the overlay's position alone.
     *
     * @param delta the change, positive to grow
     * @return whether an overlay block exists to change
     */
    public boolean resizeOverlayWidth(int delta) {
        Editable edit = editable();
        if (edit.alphaOverlay == null) {
            return false;
        }
        WeaponHudConfig.AlphaOverlay overlay = edit.alphaOverlay;
        edit.alphaOverlay = new WeaponHudConfig.AlphaOverlay(overlay.texture(), overlay.x(), overlay.y(),
                overlay.width() + delta, overlay.height());
        commit(edit);
        return true;
    }

    /**
     * Grows or shrinks the alpha overlay's height, leaving the HUD and the overlay's position alone.
     *
     * @param delta the change, positive to grow
     * @return whether an overlay block exists to change
     */
    public boolean resizeOverlayHeight(int delta) {
        Editable edit = editable();
        if (edit.alphaOverlay == null) {
            return false;
        }
        WeaponHudConfig.AlphaOverlay overlay = edit.alphaOverlay;
        edit.alphaOverlay = new WeaponHudConfig.AlphaOverlay(overlay.texture(), overlay.x(), overlay.y(),
                overlay.width(), overlay.height() + delta);
        commit(edit);
        return true;
    }

    /**
     * Moves the alpha overlay inside the HUD, leaving the HUD and the overlay's size alone.
     *
     * @param deltaX the horizontal change, positive to the right
     * @param deltaY the vertical change, positive downwards
     * @return whether an overlay block exists to move
     */
    public boolean moveOverlay(int deltaX, int deltaY) {
        Editable edit = editable();
        if (edit.alphaOverlay == null) {
            return false;
        }
        WeaponHudConfig.AlphaOverlay overlay = edit.alphaOverlay;
        edit.alphaOverlay = new WeaponHudConfig.AlphaOverlay(overlay.texture(), overlay.x() + deltaX,
                overlay.y() + deltaY, overlay.width(), overlay.height());
        commit(edit);
        return true;
    }

    /** @return {@code value} clamped to the accepted HUD dimension range */
    static int clampDimension(int value) {
        return Math.max(WeaponHudConfig.MIN_DIMENSION, Math.min(WeaponHudConfig.MAX_DIMENSION, value));
    }

    /**
     * Creates the {@code alpha_overlay} block from a texture the document already selects.
     *
     * <p>This is the editor's safe migration path: a legacy document that only declares {@code alpha_layer_texture} gains
     * the object structure on request, never automatically, and never with an invented texture - if no texture is selected
     * nothing happens and the caller can report why.</p>
     *
     * @return whether the block was created; {@code false} when the document already has one or selects no texture
     */
    public boolean enableAlphaOverlay() {
        Editable edit = editable();
        if (edit.alphaOverlay != null || edit.alphaLayer == null) {
            return false;
        }
        edit.alphaOverlay = new WeaponHudConfig.AlphaOverlay(edit.alphaLayer, 0, 0, edit.width, edit.height);
        commit(edit);
        return true;
    }

    /** Replaces one element or notification with the edited value. */
    public void setTarget(Target target, Object value) {
        Editable edit = editable();
        switch (target) {
            case AMMO_COUNTER -> edit.ammo = (WeaponHudConfig.Element) value;
            case RESERVE_AMMO -> edit.reserve = (WeaponHudConfig.Element) value;
            case FIRE_MODE -> edit.fireMode = (WeaponHudConfig.Element) value;
            case RELOADING -> edit.reloading = (WeaponHudConfig.TextBlock) value;
            case LOW_AMMO -> edit.lowAmmo = new WeaponHudConfig.LowAmmo((WeaponHudConfig.TextBlock) value,
                    current.lowAmmo().condition(), current.lowAmmo().conditionSource());
            default -> {
                return;
            }
        }
        commit(edit);
    }

    /**
     * Replaces the global HUD rotation.
     *
     * @param rotation the new block, or {@code null} for no rotation
     */
    public void setGlobalRotation(WeaponHudConfig.Rotation rotation) {
        Editable edit = editable();
        edit.rotation = rotation;
        commit(edit);
    }

    /**
     * Replaces one element's or notification's individual rotation, keeping every other property.
     *
     * @param target   the element or notification
     * @param rotation the new block, or {@code null} for no rotation
     */
    public void setTargetRotation(Target target, WeaponHudConfig.Rotation rotation) {
        WeaponHudConfig.Element element = element(target);
        if (element != null) {
            setTarget(target, element.withRotation(rotation));
            return;
        }
        WeaponHudConfig.TextBlock block = block(target);
        if (block != null) {
            setTarget(target, block.withRotation(rotation));
        }
    }

    /**
     * Replaces the styling shared by an element or notification.
     *
     * <p>Only the style fields change; position, size, enabled state, animation and ADS visibility are carried over, so a
     * colour edit can never move an element.</p>
     *
     * @param target the element or notification
     * @param style  the new font/weight/colour style
     */
    public void setTargetStyle(Target target, WeaponHudConfig.TextStyle style) {
        if (style == null) {
            return;
        }
        if (element(target) != null) {
            setElementStyle(target, style);
            return;
        }
        WeaponHudConfig.TextBlock block = block(target);
        if (block != null) {
            setTarget(target, new WeaponHudConfig.TextBlock(block.text(), block.anchor(), block.x(), block.y(),
                    block.size(), block.transparency(), style, block.animation(), block.adsVisibility(),
                    block.enabled(), block.outlineStroke(), block.rotation()));
        }
    }

    /** @return the style implied by an element's individual style fields. */
    public static WeaponHudConfig.TextStyle elementStyle(WeaponHudConfig.Element element) {
        return new WeaponHudConfig.TextStyle(element.font(), element.border(), element.dropShadow(), element.italic(),
                element.bold(), element.boltItalic(), element.color(), element.lowAmmoColor(), element.filtering(),
                element.resolutionScale());
    }

    /**
     * Replaces an element's individual style fields, keeping its position, size, visibility and behaviour switches.
     *
     * @param target the element
     * @param style  the new style
     */
    public void setElementStyle(Target target, WeaponHudConfig.TextStyle style) {
        WeaponHudConfig.Element element = element(target);
        if (element == null || style == null) {
            return;
        }
        setTarget(target, new WeaponHudConfig.Element(element.enabled(), element.x(), element.y(), element.size(),
                element.transparency(), style.textColor(), element.emptyColor(), style.lowAmmoColor(), style.font(),
                style.border(), style.dropShadow(), style.italic(), style.bold(), style.boltItalic(),
                element.hideOnReloadText(), element.digitalStyle(), element.outlineStroke(), style.filtering(),
                style.resolutionScale(), element.rotation()));
    }

    /**
     * @param target       the element or notification
     * @param transparency the new {@code 0..100} opacity
     */
    public void setTargetTransparency(Target target, int transparency) {
        WeaponHudConfig.Element element = element(target);
        if (element != null) {
            setTarget(target, new WeaponHudConfig.Element(element.enabled(), element.x(), element.y(), element.size(),
                    transparency, element.color(), element.emptyColor(), element.lowAmmoColor(), element.font(),
                    element.border(), element.dropShadow(), element.italic(), element.bold(), element.boltItalic(),
                    element.hideOnReloadText(), element.digitalStyle(), element.outlineStroke(), element.filtering(),
                    element.resolutionScale(), element.rotation()));
            return;
        }
        WeaponHudConfig.TextBlock block = block(target);
        if (block != null) {
            setTarget(target, new WeaponHudConfig.TextBlock(block.text(), block.anchor(), block.x(), block.y(),
                    block.size(), transparency, block.style(), block.animation(), block.adsVisibility(),
                    block.enabled(), block.outlineStroke(), block.rotation()));
        }
    }

    /**
     * Replaces one element's or notification's glyph outline, keeping everything else untouched.
     *
     * @param target the element or notification
     * @param stroke the new outline, or {@code null} to disable it
     */
    public void setTargetOutlineStroke(Target target, WeaponHudConfig.TextOutlineStroke stroke) {
        WeaponHudConfig.TextOutlineStroke value = stroke == null
                ? WeaponHudConfig.TextOutlineStroke.DISABLED : stroke;
        WeaponHudConfig.Element element = element(target);
        if (element != null) {
            setTarget(target, element.withOutlineStroke(value));
            return;
        }
        WeaponHudConfig.TextBlock block = block(target);
        if (block != null) {
            setTarget(target, block.withOutlineStroke(value));
        }
    }

    /**
     * @param target the notification
     * @param anchor the new screen anchor for its text
     */
    public void setTargetAnchor(Target target, WeaponHudConfig.Anchor anchor) {
        WeaponHudConfig.TextBlock block = block(target);
        if (block == null || anchor == null) {
            return;
        }
        setTarget(target, new WeaponHudConfig.TextBlock(block.text(), anchor, block.x(), block.y(), block.size(),
                block.transparency(), block.style(), block.animation(), block.adsVisibility(), block.enabled(),
                block.outlineStroke(), block.rotation()));
    }

    /**
     * @param target    the notification
     * @param animation its animation, or {@link WeaponHudConfig.Animation#DISABLED}
     */
    public void setTargetAnimation(Target target, WeaponHudConfig.Animation animation) {
        WeaponHudConfig.TextBlock block = block(target);
        if (block == null || animation == null) {
            return;
        }
        setTarget(target, new WeaponHudConfig.TextBlock(block.text(), block.anchor(), block.x(), block.y(),
                block.size(), block.transparency(), block.style(), animation, block.adsVisibility(), block.enabled(),
                block.outlineStroke(), block.rotation()));
    }

    /**
     * @param target        the notification
     * @param adsVisibility what aiming does to it
     */
    public void setTargetAdsVisibility(Target target, WeaponHudConfig.AdsVisibility adsVisibility) {
        WeaponHudConfig.TextBlock block = block(target);
        if (block == null || adsVisibility == null) {
            return;
        }
        setTarget(target, new WeaponHudConfig.TextBlock(block.text(), block.anchor(), block.x(), block.y(),
                block.size(), block.transparency(), block.style(), block.animation(), adsVisibility, block.enabled(),
                block.outlineStroke(), block.rotation()));
    }

    /**
     * Writes the low-ammunition condition. The grammar is validated by the game's own parser; an invalid expression is
     * still stored so the creator can see and correct it, and the preview treats it as never matching.
     *
     * @param expression the condition, for example {@code ammoCount < 5}, or {@code low_ammo}
     */
    public void setLowAmmoCondition(String expression) {
        String value = expression == null ? "" : expression.trim();
        WeaponHudConfig.LowAmmo currentLow = current.lowAmmo();
        AmmoCondition condition = AmmoCondition.parse(value, WeaponHudConfig.DEFAULT_LOW_AMMO_THRESHOLD).condition();
        Editable edit = editable();
        edit.lowAmmo = new WeaponHudConfig.LowAmmo(currentLow.text(), condition, value.isEmpty() ? null : value);
        commit(edit);
    }

    /**
     * @param mode  the fire mode name ({@code single}, {@code burst}, {@code auto})
     * @param label the label the HUD shows for it
     */
    public void setFireModeLabel(String mode, String label) {
        if (mode == null || label == null) {
            return;
        }
        java.util.Map<String, String> labels = new java.util.LinkedHashMap<>(current.fireModeLabels());
        if (!labels.containsKey(mode)) {
            return;
        }
        labels.put(mode, label.trim().isEmpty() ? mode.toUpperCase(java.util.Locale.ROOT) : label.trim());
        Editable edit = editable();
        current = new WeaponHudConfig(edit.enabled, edit.name, edit.id, edit.width, edit.height, edit.paddingX,
                edit.paddingY, edit.inertia, edit.location, edit.background, edit.alphaLayer, edit.alphaOverlay,
                edit.reloading, edit.lowAmmo, edit.ammo, edit.reserve, edit.fireMode, labels, current.sourceName(),
                current.source(), current.rotation());
    }

    /** @return the element a target names, or {@code null} for a notification. */
    public WeaponHudConfig.Element element(Target target) {
        return switch (target) {
            case AMMO_COUNTER -> current.ammoCounter();
            case RESERVE_AMMO -> current.reserveAmmo();
            case FIRE_MODE -> current.fireMode();
            default -> null;
        };
    }

    /** @return the text block a target names, or {@code null} for an element. */
    public WeaponHudConfig.TextBlock block(Target target) {
        return switch (target) {
            case RELOADING -> current.reloading();
            case LOW_AMMO -> current.lowAmmo().text();
            default -> null;
        };
    }

    // --- validation, writing, saving -------------------------------------------------------------------------------

    /**
     * Exports the working copy into the editor's custom folder.
     *
     * @param gameDirectory the Minecraft game directory
     * @param fileName      the requested file name
     * @param overwrite     whether an existing file may be replaced
     * @return the outcome; a validation failure lists every problem instead of writing a partial document
     */
    public WeaponHudExporter.Result exportToCustomFolder(Path gameDirectory, String fileName, boolean overwrite) {
        List<String> problems = validation();
        if (!problems.isEmpty()) {
            return new WeaponHudExporter.Result(false, "Fix first: " + String.join("; ", problems), null);
        }
        if (gameDirectory == null) {
            return new WeaponHudExporter.Result(false, "The Minecraft game directory is not available", null);
        }
        Path target = WeaponHudExporter.customTarget(gameDirectory, fileName);
        if (Files.exists(target) && !overwrite) {
            return new WeaponHudExporter.Result(false, target.getFileName() + " already exists", target);
        }
        JsonObject document = toJson();
        String namespace = current.id() == null ? Constants.MOD_ID : current.id().namespace();
        WeaponHudExporter.withIdentity(document, namespace, WeaponHudCatalog.stripSuffix(
                WeaponHudCatalog.fileName(fileName)));
        return WeaponHudExporter.write(target, document);
    }

    /**
     * Exports the working copy into a content pack's {@code assets/<namespace>/hud_ui/} directory.
     *
     * @param pack     the destination pack
     * @param fileName the requested file name
     * @param overwrite whether an existing file may be replaced
     * @return the outcome
     */
    public WeaponHudExporter.Result exportToContentPack(ContentPack pack, String fileName, boolean overwrite) {
        List<String> problems = validation();
        if (!problems.isEmpty()) {
            return new WeaponHudExporter.Result(false, "Fix first: " + String.join("; ", problems), null);
        }
        if (pack == null) {
            return new WeaponHudExporter.Result(false, "Choose a content pack first", null);
        }
        String namespace = WeaponHudExporter.firstNamespace(pack);
        if (namespace == null) {
            return new WeaponHudExporter.Result(false, "Content pack '" + pack.id() + "' provides no resource namespace",
                    null);
        }
        Path target = WeaponHudExporter.contentPackTarget(pack, namespace, fileName);
        if (Files.exists(target) && !overwrite) {
            return new WeaponHudExporter.Result(false, target.getFileName() + " already exists", target);
        }
        JsonObject document = toJson();
        WeaponHudExporter.withIdentity(document, namespace, WeaponHudCatalog.stripSuffix(
                WeaponHudCatalog.fileName(fileName)));
        return WeaponHudExporter.write(target, document);
    }

    /** The inertia ceiling the HUD parser documents; a document above it would lag the player by more than a second. */
    public static final double MAX_INERTIA = 20.0;

    /**
     * @return every problem that would stop a save, empty when the document is valid
     */
    public List<String> validation() {
        List<String> problems = new ArrayList<>();
        if (current.width() < WeaponHudConfig.MIN_DIMENSION || current.width() > WeaponHudConfig.MAX_DIMENSION) {
            problems.add("Width must be between " + WeaponHudConfig.MIN_DIMENSION + " and "
                    + WeaponHudConfig.MAX_DIMENSION + " GUI pixels");
        }
        if (current.height() < WeaponHudConfig.MIN_DIMENSION || current.height() > WeaponHudConfig.MAX_DIMENSION) {
            problems.add("Height must be between " + WeaponHudConfig.MIN_DIMENSION + " and "
                    + WeaponHudConfig.MAX_DIMENSION + " GUI pixels");
        }
        if (current.paddingX() < 0 || current.paddingX() > WeaponHudConfig.MAX_DIMENSION
                || current.paddingY() < 0 || current.paddingY() > WeaponHudConfig.MAX_DIMENSION) {
            problems.add("Padding must be between 0 and " + WeaponHudConfig.MAX_DIMENSION + " GUI pixels");
        }
        if (!Double.isFinite(current.inertia()) || current.inertia() < 0.0 || current.inertia() > MAX_INERTIA) {
            problems.add("Inertia must be between 0 and " + MAX_INERTIA);
        }
        if (current.id() == null) {
            problems.add("The HUD needs a 'namespace:name' identifier");
        }
        if (current.name() == null || current.name().isBlank()) {
            problems.add("The HUD needs a name");
        }
        if (current.lowAmmo() != null && !current.lowAmmo().conditionIsUsable()) {
            problems.add("The low-ammo condition is not valid; expected ammoCount < 5 or low_ammo");
        }
        for (Target target : Target.values()) {
            WeaponHudConfig.Element element = element(target);
            if (element != null && (!Double.isFinite(element.x()) || !Double.isFinite(element.y()))) {
                problems.add(target.label() + " has an unusable position");
            }
            WeaponHudConfig.TextBlock block = block(target);
            if (block != null && (!Double.isFinite(block.x()) || !Double.isFinite(block.y()))) {
                problems.add(target.label() + " has an unusable position");
            }
        }
        return problems;
    }

    /**
     * The document a save would write: the original JSON with the editor's values patched into it.
     *
     * <p>Everything the editor does not expose - colours, fonts, {@code animation}, {@code ads_visibility}, the notification
     * conditions, and any key a future build adds - is carried over untouched.</p>
     *
     * @return the patched document, never {@code null}
     */
    public JsonObject toJson() {
        JsonObject root = current.source() == null ? new JsonObject() : current.source().deepCopy();
        root.addProperty("enabled_hud", current.enabled());
        root.addProperty("hud_name", current.name());
        if (current.id() != null) {
            root.addProperty("hud_id", current.id().toString());
        }
        JsonObject size = child(root, "hud_size");
        addNumber(size, "size_by_width", current.width());
        addNumber(size, "size_by_height", current.height());
        JsonObject padding = child(root, "padding");
        addNumber(padding, "X_axis", current.paddingX());
        addNumber(padding, "y_axis", current.paddingY());
        addNumber(root, "inertia", current.inertia());
        root.addProperty("hud_location", current.location().key());
        rotation(root, current.rotation(), true);
        texture(root, "background_texture", current.background());
        alphaOverlay(root, current.alphaLayer(), current.alphaOverlay());
        notification(root, "reloading_text", "text", current.reloading(), null);
        notification(root, "low_ammo_text_on_crosshair", "low_ammo_text", current.lowAmmo().text(),
                current.lowAmmo().conditionSource());
        JsonObject elements = child(root, "elements");
        element(elements, "ammo_counter", current.ammoCounter());
        element(elements, "reserve_ammo", current.reserveAmmo());
        element(elements, "fireModeText", current.fireMode());
        JsonObject labels = child(root, "fire_mode_labels");
        for (Map.Entry<String, String> label : current.fireModeLabels().entrySet()) {
            labels.addProperty(label.getKey(), label.getValue());
        }
        return root;
    }

    /**
     * Writes the document.
     *
     * @return the outcome; a refusal carries every validation problem, a failure the reason the file could not be written
     */
    public Result save() {
        if (file == null) {
            return new Result(false, "This HUD has no file yet - use Export HUD to choose a destination");
        }
        List<String> problems = validation();
        if (!problems.isEmpty()) {
            return new Result(false, "Fix first: " + String.join("; ", problems));
        }
        JsonObject document = toJson();
        String text = WRITER.toJson(document) + System.lineSeparator();
        Path temporary = null;
        try {
            Files.createDirectories(file.getParent());
            temporary = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".tmp");
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFailure) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            temporary = null;
        } catch (IOException exception) {
            Constants.LOG.warn("[ARG] Could not save the HUD document {}: {}", file, exception.getMessage());
            return new Result(false, "Could not write " + file.getFileName() + ": " + exception.getMessage());
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // a leftover temporary file is harmless; the document itself was never touched
                }
            }
        }
        saved = new WeaponHudConfig(current.enabled(), current.name(), current.id(), current.width(), current.height(),
                current.paddingX(), current.paddingY(), current.inertia(), current.location(), current.background(),
                current.alphaLayer(), current.alphaOverlay(), current.reloading(), current.lowAmmo(),
                current.ammoCounter(), current.reserveAmmo(), current.fireMode(), current.fireModeLabels(),
                current.sourceName(), document, current.rotation());
        current = saved;
        Constants.LOG.info("[ARG] Weapon HUD '{}' saved to {}", current.name(), file);
        return new Result(true, "Saved " + file.getFileName());
    }

    private static JsonObject child(JsonObject owner, String key) {
        if (owner.has(key) && owner.get(key).isJsonObject()) {
            return owner.getAsJsonObject(key);
        }
        JsonObject created = new JsonObject();
        owner.add(key, created);
        return created;
    }

    private static void texture(JsonObject root, String key, WeaponHudConfig.Texture texture) {
        if (texture == null) {
            root.remove(key);
        } else {
            root.addProperty(key, texture.authored());
        }
    }

    /**
     * Writes the alpha layer in the shape the document uses.
     *
     * <p>A document that declares {@code alpha_overlay} keeps that object - {@code overlay_texture}, {@code x},
     * {@code y} and {@code overlay_size.size_by_width}/{@code size_by_height} - and never gains the flat property. A
     * document that only declares {@code alpha_layer_texture} keeps the flat property and never gains the object. Unknown
     * keys inside an existing block are preserved, exactly like every other patched object.</p>
     *
     * @param root    the document being written
     * @param layer   the effective alpha-layer texture
     * @param overlay the overlay block, or {@code null} for a flat document
     */
    private static void alphaOverlay(JsonObject root, WeaponHudConfig.Texture layer,
                                     WeaponHudConfig.AlphaOverlay overlay) {
        if (overlay == null) {
            root.remove("alpha_overlay");
            texture(root, "alpha_layer_texture", layer);
            return;
        }
        root.remove("alpha_layer_texture");
        JsonObject block = root.has("alpha_overlay") && root.get("alpha_overlay").isJsonObject()
                ? root.getAsJsonObject("alpha_overlay") : new JsonObject();
        block.addProperty("overlay_texture", overlay.texture().authored());
        addNumber(block, "x", overlay.x());
        addNumber(block, "y", overlay.y());
        JsonObject size = block.has("overlay_size") && block.get("overlay_size").isJsonObject()
                ? block.getAsJsonObject("overlay_size") : new JsonObject();
        addNumber(size, "size_by_width", overlay.width());
        addNumber(size, "size_by_height", overlay.height());
        block.add("overlay_size", size);
        root.add("alpha_overlay", block);
    }

    /** Writes every exposed element property; unknown keys already inside the element object are kept. */
    private static void element(JsonObject elements, String key, WeaponHudConfig.Element element) {
        JsonObject target = elements.has(key) && elements.get(key).isJsonObject()
                ? elements.getAsJsonObject(key) : null;
        if (target == null && !element.enabled()) {
            return;
        }
        JsonObject patched = target == null ? new JsonObject() : target;
        patched.addProperty("enabled", element.enabled());
        addNumber(patched, "x", element.x());
        addNumber(patched, "y", element.y());
        addNumber(patched, "size", element.size());
        patched.addProperty("transparency", element.transparency());
        patched.addProperty("color", color(element.color()));
        patched.addProperty("empty_color", color(element.emptyColor()));
        patched.addProperty("low_ammo_color", color(element.lowAmmoColor()));
        font(patched, element.font(), element.filtering(), element.resolutionScale());
        patched.addProperty("border", element.border());
        patched.addProperty("dropShadow", element.dropShadow());
        patched.addProperty("italic", element.italic());
        patched.addProperty("bold", element.bold());
        patched.addProperty("bolt_italic", element.boltItalic());
        patched.addProperty("hideOnReloadText", element.hideOnReloadText());
        patched.addProperty("digitalStyle", element.digitalStyle());
        stroke(patched, element.outlineStroke());
        rotation(patched, element.rotation(), false);
        elements.add(key, patched);
    }

    /** Writes a notification, its shared style, its optional animation, ADS visibility and (for low ammo) its condition. */
    private static void notification(JsonObject root, String key, String textKey, WeaponHudConfig.TextBlock block,
                                     String conditionSource) {
        JsonObject target = root.has(key) && root.get(key).isJsonObject() ? root.getAsJsonObject(key) : null;
        if (target == null && !block.enabled()) {
            return;
        }
        JsonObject patched = target == null ? new JsonObject() : target;
        patched.addProperty("enabled", block.enabled());
        patched.addProperty(textKey, block.text());
        patched.addProperty("location", block.anchor().key());
        addNumber(patched, "x", block.x());
        addNumber(patched, "y", block.y());
        addNumber(patched, "size", block.size());
        patched.addProperty("transparency", block.transparency());
        style(patched, block.style());
        stroke(patched, block.outlineStroke());
        rotation(patched, block.rotation(), false);
        if (block.animation().enabled() || patched.has("animation")) {
            JsonObject animation = child(patched, "animation");
            animation.addProperty("enabled", block.animation().enabled());
            animation.addProperty("type", block.animation().type().key());
            addNumber(animation, "speed", block.animation().speed());
            addNumber(animation, "minimum_alpha", block.animation().minimumAlpha());
            addNumber(animation, "maximum_alpha", block.animation().maximumAlpha());
        }
        if (block.adsVisibility().affectsAiming() || patched.has("ads_visibility")) {
            JsonObject ads = child(patched, "ads_visibility");
            ads.addProperty("mode", block.adsVisibility().mode().key());
            ads.addProperty("transparency", block.adsVisibility().transparency());
            addNumber(ads, "transition_speed", block.adsVisibility().transitionSpeed());
        }
        if (conditionSource != null && !conditionSource.isBlank()) {
            patched.addProperty("condition", conditionSource);
        }
        root.add(key, patched);
    }

    /**
     * Writes a rotation block, preserving any unknown keys already inside it. A null rotation removes the block, so the
     * editor's reset action returns the document to the pre-rotation schema rather than leaving a zero block behind.
     */
    private static void rotation(JsonObject owner, WeaponHudConfig.Rotation rotation, boolean global) {
        if (rotation == null) {
            owner.remove("rotation");
            return;
        }
        JsonObject block = owner.has("rotation") && owner.get("rotation").isJsonObject()
                ? owner.getAsJsonObject("rotation") : new JsonObject();
        block.addProperty("type", rotation.type().key());
        addNumber(block, "x_axis", rotation.xAxis());
        addNumber(block, "y_axis", rotation.yAxis());
        addNumber(block, "z_axis", rotation.zAxis());
        if (global && !rotation.excludeElements().isEmpty()) {
            JsonArray excluded = new JsonArray();
            for (String key : rotation.excludeElements()) {
                excluded.add(key);
            }
            block.add("exclude_elements", excluded);
        } else {
            block.remove("exclude_elements");
        }
        owner.add("rotation", block);
    }

    /** Writes the glyph outline in the documented {@code text_outline_stroke} shape. */
    private static void stroke(JsonObject owner, WeaponHudConfig.TextOutlineStroke outline) {
        JsonObject block = owner.has("text_outline_stroke") && owner.get("text_outline_stroke").isJsonObject()
                ? owner.getAsJsonObject("text_outline_stroke") : new JsonObject();
        block.addProperty("enabled", outline.enabled());
        addNumber(block, "stroke_thickness", outline.thickness());
        block.addProperty("stroke_opacity", outline.opacity());
        block.addProperty("stroke_color", color(outline.color()));
        block.addProperty("stroke_position", outline.position().key());
        block.addProperty("stroke_quality", outline.quality().key());
        owner.add("text_outline_stroke", block);
    }

    private static void style(JsonObject owner, WeaponHudConfig.TextStyle style) {
        font(owner, style.font(), style.filtering(), style.resolutionScale());
        owner.addProperty("border", style.border());
        owner.addProperty("dropShadow", style.dropShadow());
        owner.addProperty("italic", style.italic());
        owner.addProperty("bold", style.bold());
        owner.addProperty("bolt_italic", style.boltItalic());
        owner.addProperty("text_color", color(style.textColor()));
        owner.addProperty("low_ammo_color", color(style.lowAmmoColor()));
    }

    private static String color(int value) {
        return String.format(java.util.Locale.ROOT, "#%08X", value);
    }

    /** Writes a number as an integer when it is one, so a saved document stays as tidy as the shipped files. */
    private static void addNumber(JsonObject owner, String key, double value) {
        double rounded = Math.round(value * 1000.0) / 1000.0;
        if (rounded == Math.rint(rounded) && Math.abs(rounded) < 1.0E9) {
            owner.addProperty(key, (long) rounded);
        } else {
            owner.addProperty(key, rounded);
        }
    }

    /**
     * Writes the font in the mutually exclusive shape the schema uses.
     *
     * <p>The game's own font is written as {@code "font": "default"} and never carries a {@code custom_font} block. A custom font
     * is written only as {@code custom_font: { font, filtering }}, so the two configurations can never coexist in one object.
     * Unknown keys already inside an existing {@code custom_font} block are preserved, like every other patched object.</p>
     *
     * @param owner     the element or notification object being written
     * @param font      the effective font identifier
     * @param filtering how a custom font's glyph textures are sampled
     * @param resolutionScale the custom font rasterization multiplier
     */
    private static void font(JsonObject owner, String font, WeaponHudConfig.FontFiltering filtering,
                             double resolutionScale) {
        String value = font == null || font.isBlank() ? WeaponHudConfig.TextStyle.DEFAULT_FONT : font;
        if (WeaponHudConfig.TextStyle.DEFAULT_FONT.equals(value)) {
            owner.remove("custom_font");
            owner.addProperty("font", WeaponHudConfig.TextStyle.DEFAULT_FONT);
            return;
        }
        owner.remove("font");
        JsonObject block = owner.has("custom_font") && owner.get("custom_font").isJsonObject()
                ? owner.getAsJsonObject("custom_font") : new JsonObject();
        block.addProperty("font", value);
        WeaponHudConfig.FontFiltering mode = filtering == null
                ? WeaponHudConfig.TextStyle.DEFAULT_FILTERING : filtering;
        block.addProperty("filtering", mode.key());
        block.addProperty("resolution_scale", HudFontRasterization.normalizeResolution(resolutionScale));
        owner.add("custom_font", block);
    }
}
