package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Anchor;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Animation;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.AdsMode;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.AdsVisibility;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.AnimationType;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Element;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Location;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.LowAmmo;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.TextBlock;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.TextStyle;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Texture;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;


public final class WeaponHudConfigParser {

    private static final Set<String> ROOT_KEYS = Set.of("enabled_hud", "hud_name", "hud_id", "hud_size", "padding",
            "inertia", "hud_location", "background_texture", "alpha_layer_texture", "alpha_overlay", "reloading_text",
            "low_ammo_text_on_crosshair", "elements", "fire_mode_labels", "rotation");

    private static final Set<String> SIZE_KEYS = Set.of("size_by_width", "size_by_height");

    private static final Set<String> PADDING_KEYS = Set.of("X_axis", "x_axis", "y_axis", "Y_axis");

    /** Every property a notification may declare. */
    private static final Set<String> TEXT_KEYS = Set.of("enabled", "text", "low_ammo_text", "location", "x", "y",
            "size", "transparency", "animation", "ads_visibility", "font", "custom_font", "border", "dropShadow",
            "drop_shadow", "italic", "bold",
            "bolt_italic", "text_color", "textColor", "low_ammo_color", "lowAmmoColor", "condition", "when",
            "threshold", "text_outline_stroke", "rotation");

    /** Every property an {@code alpha_overlay} object may declare; the structure is kept exactly as authored. */
    private static final Set<String> OVERLAY_KEYS = Set.of("overlay_texture", "x", "y", "overlay_size");

    /** Every property an {@code ads_visibility} object may declare. */
    private static final Set<String> ADS_KEYS = Set.of("mode", "transparency", "transition_speed", "transitionSpeed");

    /** Every property an {@code animation} object may declare. */
    private static final Set<String> ANIMATION_KEYS = Set.of("enabled", "type", "speed", "minimum_alpha",
            "maximum_alpha", "minimumAlpha", "maximumAlpha");

    private static final Set<String> ELEMENT_KEYS = Set.of("enabled", "x", "y", "size", "transparency", "color", "emptyColor",
            "empty_color", "low_ammo_color", "lowAmmoColor", "font", "custom_font", "border", "dropShadow", "drop_shadow",
            "italic", "bold", "bolt_italic", "hideOnReloadText", "hide_on_reload_text", "digitalStyle",
            "digital_style", "showSlash", "show_slash", "text_outline_stroke", "rotation");

    /** Every property a {@code rotation} object may declare. */
    private static final Set<String> ROTATION_KEYS = Set.of("type", "x_axis", "y_axis", "z_axis",
            "exclude_elements");

    /** Every property a {@code custom_font} object may declare. */
    private static final Set<String> CUSTOM_FONT_KEYS = Set.of("font", "filtering", "resolution_scale");

    /** Every property a {@code text_outline_stroke} object may declare. */
    private static final Set<String> STROKE_KEYS = Set.of("enabled", "stroke_thickness", "stroke_opacity",
            "stroke_color", "stroke_position", "stroke_quality");

    /** Properties this build recognises but no longer acts on; they are reported once and otherwise ignored. */
    private static final Set<String> RETIRED_ELEMENT_KEYS = Set.of("showSlash", "show_slash");

    private static final Set<String> ELEMENTS_KEYS = Set.of("ammo_counter", "reserve_ammo", "fireModeText");

    /** Largest accepted {@code inertia}; beyond this the HUD would trail the player by more than a second. */
    static final double MAX_INERTIA = 20.0;

    private WeaponHudConfigParser() {
    }

    private record SizeCfg(int width, int height) {
    }

    private record PaddingCfg(int x, int y) {
    }

    /** The font one text block or element declares: the game's own font, or a custom one with its sampling and resolution. */
    private record FontCfg(String font, WeaponHudConfig.FontFiltering filtering, double resolutionScale) {

        /** What a block that declares neither {@code font} nor {@code custom_font} uses. */
        static final FontCfg DEFAULT = new FontCfg(TextStyle.DEFAULT_FONT, TextStyle.DEFAULT_FILTERING,
                HudFontRasterization.DEFAULT_RESOLUTION);
    }

    /**
     * Parses one HUD document.
     *
     * @param root       the parsed document, may be {@code null}
     * @param packId     the owning content pack, for diagnostics
     * @param sourceName the document's pack-relative path, for diagnostics
     * @param hintedId   the identifier implied by the file name, used when the document declares none, may be {@code null}
     * @param report     the report to collect warnings in
     * @return the configuration, never {@code null}
     */
    public static WeaponHudConfig parse(JsonObject root, String packId, String sourceName, ResourceId hintedId,
                                        ValidationReport report) {
        if (root == null) {
            report.warning(packId, sourceName, "The HUD document is empty; the built-in defaults are used");
            return WeaponHudConfig.defaults();
        }
        warnUnknown(root, ROOT_KEYS, packId, sourceName, "$", report);

        boolean enabled = readEnabled(root, packId, sourceName, report);
        String name = optionalString(root, "hud_name", packId, sourceName, "$.hud_name", report);
        ResourceId id = readId(root, hintedId, packId, sourceName, report);
        SizeCfg size = readSize(root, packId, sourceName, report);
        PaddingCfg padding = readPadding(root, packId, sourceName, report);
        double inertia = readInertia(root, packId, sourceName, report);
        WeaponHudConfig.Rotation rotation = readRotation(root, "$", true, packId, sourceName, report);
        Location location = readLocation(root, packId, sourceName, report);
        Texture background = readTexture(root, "background_texture", packId, sourceName, report);
        Texture alphaLayer = readTexture(root, "alpha_layer_texture", packId, sourceName, report);
        // The overlay block wins when it is usable: it carries the same texture plus its own rectangle. A document that
        // only declares the flat alpha_layer_texture keeps exactly the behaviour it had.
        WeaponHudConfig.AlphaOverlay alphaOverlay = readAlphaOverlay(root, size.width(), size.height(), packId,
                sourceName, report);
        if (alphaOverlay != null) {
            alphaLayer = alphaOverlay.texture();
        }
        TextBlock reloading = readReloadingText(root, packId, sourceName, report);
        LowAmmo lowAmmo = readLowAmmo(root, packId, sourceName, report);

        JsonObject elements = childObject(root, "elements", packId, sourceName, "$.elements", report);
        if (elements != null) {
            warnUnknown(elements, ELEMENTS_KEYS, packId, sourceName, "$.elements", report);
        }
        Element ammo = readElement(elements, "ammo_counter", "$.elements.ammo_counter", Element.ammoCounter(),
                packId, sourceName, report);
        Element reserve = readElement(elements, "reserve_ammo", "$.elements.reserve_ammo", Element.reserveAmmo(),
                packId, sourceName, report);
        Element fireMode = readElement(elements, "fireModeText", "$.elements.fireModeText", Element.fireMode(),
                packId, sourceName, report);
        Map<String, String> labels = readFireModeLabels(root, packId, sourceName, report);

        return new WeaponHudConfig(enabled, name == null ? sourceName : name, id, size.width(),
                size.height(), padding.x(), padding.y(), inertia, location, background, alphaLayer, alphaOverlay,
                reloading, lowAmmo, ammo, reserve, fireMode, labels, sourceName, root, rotation);
    }

    // ---------------------------------------------------------------- sections

    /**
     * Reads {@code enabled_hud}.
     *
     * <p>Absent means enabled - a HUD document that says nothing about it wants to draw. A value that is present but is not
     * a boolean disables the HUD: the creator clearly meant to switch something, and drawing a HUD whose own switch cannot be
     * read would hide the mistake instead of reporting it.</p>
     */
    private static boolean readEnabled(JsonObject root, String packId, String sourceName, ValidationReport report) {
        JsonElement raw = root.get("enabled_hud");
        if (raw == null || raw.isJsonNull()) {
            return true;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isBoolean()) {
            report.warning(packId, sourceName, "$.enabled_hud", "This property must be true or false, but the "
                    + "document declares " + raw + "; the HUD is disabled until it is fixed");
            return false;
        }
        return raw.getAsBoolean();
    }

    private static ResourceId readId(JsonObject root, ResourceId hintedId, String packId, String sourceName,
                                     ValidationReport report) {
        String raw = optionalString(root, "hud_id", packId, sourceName, "$.hud_id", report);
        if (raw == null) {
            return hintedId;
        }
        ResourceId.Result result = ResourceId.tryParse(raw);
        if (result.isValid()) {
            return result.id();
        }
        report.warning(packId, sourceName, "$.hud_id", "The HUD identifier '" + raw + "' is not usable ("
                + result.error() + "); the identifier implied by the file name is used instead");
        return hintedId;
    }

    private static SizeCfg readSize(JsonObject root, String packId, String sourceName, ValidationReport report) {
        JsonObject size = childObject(root, "hud_size", packId, sourceName, "$.hud_size", report);
        if (size == null) {
            return new SizeCfg(WeaponHudConfig.DEFAULT_WIDTH, WeaponHudConfig.DEFAULT_HEIGHT);
        }
        warnUnknown(size, SIZE_KEYS, packId, sourceName, "$.hud_size", report);
        int width = dimension(size, "size_by_width", WeaponHudConfig.DEFAULT_WIDTH, packId, sourceName, report);
        int height = dimension(size, "size_by_height", WeaponHudConfig.DEFAULT_HEIGHT, packId, sourceName, report);
        return new SizeCfg(width, height);
    }

    private static PaddingCfg readPadding(JsonObject root, String packId, String sourceName, ValidationReport report) {
        JsonObject padding = childObject(root, "padding", packId, sourceName, "$.padding", report);
        if (padding == null) {
            return new PaddingCfg(WeaponHudConfig.DEFAULT_PADDING, WeaponHudConfig.DEFAULT_PADDING);
        }
        warnUnknown(padding, PADDING_KEYS, packId, sourceName, "$.padding", report);
        int x = offset(padding, "X_axis", "x_axis", WeaponHudConfig.DEFAULT_PADDING, packId, sourceName,
                "$.padding.X_axis", report);
        int y = offset(padding, "y_axis", "Y_axis", WeaponHudConfig.DEFAULT_PADDING, packId, sourceName,
                "$.padding.y_axis", report);
        return new PaddingCfg(x, y);
    }

    private static double readInertia(JsonObject root, String packId, String sourceName, ValidationReport report) {
        JsonElement raw = root.get("inertia");
        if (raw == null || raw.isJsonNull()) {
            return 0.0;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber()) {
            report.warning(packId, sourceName, "$.inertia", "The inertia must be a number; 0 is used");
            return 0.0;
        }
        double value = raw.getAsDouble();
        if (!Double.isFinite(value) || value < 0.0) {
            report.warning(packId, sourceName, "$.inertia", "The inertia must be zero or positive but is " + value
                    + "; 0 is used");
            return 0.0;
        }
        return Math.min(value, MAX_INERTIA);
    }

    private static Location readLocation(JsonObject root, String packId, String sourceName, ValidationReport report) {
        JsonElement raw = root.get("hud_location");
        if (raw == null || raw.isJsonNull()) {
            return Location.BOTTOM_RIGHT;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isString()) {
            report.warning(packId, sourceName, "$.hud_location", "The HUD location must be a string; expected one of "
                    + Location.accepted() + ". '" + Location.BOTTOM_RIGHT.key() + "' is used");
            return Location.BOTTOM_RIGHT;
        }
        String text = raw.getAsString();
        Location location = Location.from(text, Location.BOTTOM_RIGHT);
        if (!location.key().equals(text)) {
            report.warning(packId, sourceName, "$.hud_location", "Unknown HUD location '" + text
                    + "'; expected one of " + Location.accepted() + ". '" + location.key() + "' is used");
        }
        return location;
    }

    private static Texture readTexture(JsonObject root, String key, String packId, String sourceName,
                                       ValidationReport report) {
        return textureValue(root, key, "$." + key, packId, sourceName, report);
    }

    /**
     * Reads one texture identifier from an object.
     *
     * <p>Shared by every texture property - {@code background_texture}, the flat {@code alpha_layer_texture} and the
     * {@code alpha_overlay.overlay_texture} - so all three accept exactly the same spelling and report the same kind of
     * warning for an unusable value.</p>
     *
     * @param owner    the object that holds the property
     * @param key      the property name
     * @param pointer  the JSON pointer used in diagnostics
     * @return the texture, or {@code null} when it is absent or unusable
     */
    private static Texture textureValue(JsonObject owner, String key, String pointer, String packId,
                                        String sourceName, ValidationReport report) {
        String raw = optionalString(owner, key, packId, sourceName, pointer, report);
        if (raw == null) {
            return null;
        }
        ResourceId.Result result = ResourceId.tryParse(raw);
        if (!result.isValid()) {
            report.warning(packId, sourceName, pointer, "The texture identifier '" + raw + "' is not usable ("
                    + result.error() + "); the HUD draws without that texture");
            return null;
        }
        return new Texture(result.id(), raw);
    }

    /**
     * Reads the optional {@code alpha_overlay} block.
     *
     * <p>The block is read verbatim: {@code overlay_texture}, {@code x}, {@code y} and
     * {@code overlay_size.size_by_width}/{@code size_by_height}. It is the creator-facing structure this project ships,
     * so it is neither flattened nor renamed; a document that omits it keeps using the flat
     * {@code alpha_layer_texture} with the background rectangle.</p>
     *
     * @param root       the document
     * @param hudWidth   {@code hud_size.size_by_width}, used when the block omits {@code overlay_size}
     * @param hudHeight  {@code hud_size.size_by_height}, used when the block omits {@code overlay_size}
     * @return the overlay, or {@code null} when the document declares none or it has no usable texture
     */
    private static WeaponHudConfig.AlphaOverlay readAlphaOverlay(JsonObject root, int hudWidth, int hudHeight,
                                                                 String packId, String sourceName,
                                                                 ValidationReport report) {
        String pointer = "$.alpha_overlay";
        JsonObject overlay = childObject(root, "alpha_overlay", packId, sourceName, pointer, report);
        if (overlay == null) {
            return null;
        }
        warnUnknown(overlay, OVERLAY_KEYS, packId, sourceName, pointer, report);
        Texture texture = textureValue(overlay, "overlay_texture", pointer + ".overlay_texture", packId, sourceName,
                report);
        if (texture == null) {
            report.warning(packId, sourceName, pointer + ".overlay_texture", "The alpha overlay needs an "
                    + "overlay_texture; the block is ignored and alpha_layer_texture is used instead");
            return null;
        }
        int x = overlayOffset(overlay, "x", pointer + ".x", packId, sourceName, report);
        int y = overlayOffset(overlay, "y", pointer + ".y", packId, sourceName, report);
        int width = hudWidth;
        int height = hudHeight;
        JsonObject size = childObject(overlay, "overlay_size", packId, sourceName, pointer + ".overlay_size", report);
        if (size != null) {
            warnUnknown(size, SIZE_KEYS, packId, sourceName, pointer + ".overlay_size", report);
            width = overlayDimension(size, "size_by_width", hudWidth, pointer + ".overlay_size.size_by_width",
                    packId, sourceName, report);
            height = overlayDimension(size, "size_by_height", hudHeight, pointer + ".overlay_size.size_by_height",
                    packId, sourceName, report);
        }
        return new WeaponHudConfig.AlphaOverlay(texture, x, y, width, height);
    }

    /** Reads an overlay offset, clamped to the range a layout can meaningfully use. */
    private static int overlayOffset(JsonObject overlay, String key, String pointer, String packId,
                                     String sourceName, ValidationReport report) {
        double raw = number(overlay, key, 0.0, pointer, packId, sourceName, report);
        int value = (int) Math.round(raw);
        if (value < -WeaponHudConfig.AlphaOverlay.MAX_OFFSET || value > WeaponHudConfig.AlphaOverlay.MAX_OFFSET) {
            report.warning(packId, sourceName, pointer, "The overlay offset must be between "
                    + (-WeaponHudConfig.AlphaOverlay.MAX_OFFSET) + " and " + WeaponHudConfig.AlphaOverlay.MAX_OFFSET
                    + " but is " + value + "; 0 is used");
            return 0;
        }
        return value;
    }

    /** Reads one {@code overlay_size} dimension, falling back to the HUD size when it is unusable. */
    private static int overlayDimension(JsonObject size, String key, int fallback, String pointer, String packId,
                                        String sourceName, ValidationReport report) {
        double raw = number(size, key, fallback, pointer, packId, sourceName, report);
        int value = (int) Math.round(raw);
        if (value < WeaponHudConfig.MIN_DIMENSION || value > WeaponHudConfig.MAX_DIMENSION) {
            report.warning(packId, sourceName, pointer, "The overlay dimension must be between "
                    + WeaponHudConfig.MIN_DIMENSION + " and " + WeaponHudConfig.MAX_DIMENSION + " but is " + value
                    + "; " + fallback + " is used");
            return fallback;
        }
        return value;
    }

    /**
     * Reads an optional {@code rotation} block.
     *
     * <p>Absent means null, i.e. no rotation. An unknown {@code type} is reported and the whole block is ignored, which is
     * safer than treating a typo as 2D and rotating content the pack did not intend to rotate. All axes are degrees and
     * default to zero. {@code exclude_elements} is only read on the global block; an element that declares it is warned
     * about and the key is ignored.</p>
     */
    private static WeaponHudConfig.Rotation readRotation(JsonObject owner, String pointer, boolean global,
                                                         String packId, String sourceName, ValidationReport report) {
        String where = pointer + ".rotation";
        JsonObject block = childObject(owner, "rotation", packId, sourceName, where, report);
        if (block == null) {
            return null;
        }
        warnUnknown(block, ROTATION_KEYS, packId, sourceName, where, report);
        String rawType = optionalString(block, "type", packId, sourceName, where + ".type", report);
        WeaponHudConfig.RotationType type = WeaponHudConfig.RotationType.from(rawType);
        if (type == null) {
            report.warning(packId, sourceName, where + ".type", rawType == null
                    ? "The rotation block must name a type (" + WeaponHudConfig.RotationType.accepted()
                    + "); the rotation is ignored"
                    : "Unknown rotation type '" + rawType + "'; expected " + WeaponHudConfig.RotationType.accepted()
                    + ". The rotation is ignored");
            return null;
        }
        double x = rotationAngle(block, "x_axis", where, packId, sourceName, report);
        double y = rotationAngle(block, "y_axis", where, packId, sourceName, report);
        double z = rotationAngle(block, "z_axis", where, packId, sourceName, report);
        Set<String> excluded = new LinkedHashSet<>();
        if (block.has("exclude_elements")) {
            if (!global) {
                report.warning(packId, sourceName, where + ".exclude_elements",
                        "exclude_elements is only meaningful on the global HUD rotation; it is ignored here");
            } else {
                JsonElement raw = block.get("exclude_elements");
                if (!raw.isJsonArray()) {
                    report.warning(packId, sourceName, where + ".exclude_elements",
                            "exclude_elements must be an array of element keys; it is ignored");
                } else {
                    JsonArray array = raw.getAsJsonArray();
                    for (int index = 0; index < array.size(); index++) {
                        JsonElement entry = array.get(index);
                        if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) {
                            String key = entry.getAsString().trim();
                            if (!key.isEmpty()) {
                                excluded.add(key);
                            }
                        } else {
                            report.warning(packId, sourceName, where + ".exclude_elements[" + index + "]",
                                    "Every excluded element must be a string key; this entry is ignored");
                        }
                    }
                }
            }
        }
        return new WeaponHudConfig.Rotation(type, x, y, z, excluded);
    }

    /**
     * Reads one rotation angle and reports a value outside the documented safe range. The rotation record also clamps, but
     * reporting here means a typo is visible instead of being silently changed.
     */
    private static double rotationAngle(JsonObject block, String key, String where, String packId,
                                        String sourceName, ValidationReport report) {
        double raw = number(block, key, 0.0, where + "." + key, packId, sourceName, report);
        double clamped = Math.max(-WeaponHudConfig.Rotation.MAX_ANGLE,
                Math.min(WeaponHudConfig.Rotation.MAX_ANGLE, raw));
        if (!Double.isFinite(raw) || raw != clamped) {
            report.warning(packId, sourceName, where + "." + key, "The rotation angle must be between "
                    + -WeaponHudConfig.Rotation.MAX_ANGLE + " and " + WeaponHudConfig.Rotation.MAX_ANGLE
                    + " degrees but is " + raw + "; " + clamped + " is used");
        }
        return clamped;
    }

    private static TextBlock readReloadingText(JsonObject root, String packId, String sourceName,
                                               ValidationReport report) {
        String pointer = "$.reloading_text";
        JsonObject reloading = childObject(root, "reloading_text", packId, sourceName, pointer, report);
        if (reloading == null) {
            // A document that does not describe the notification does not want it: every property keeps its documented
            // default, but the block is disabled, so an omission can never make a notification appear.
            return new TextBlock(WeaponHudConfig.DEFAULT_RELOADING_TEXT, Anchor.CENTER, 0.0, 0.0, TextStyle.DEFAULT,
                    true).withEnabled(false);
        }
        warnUnknown(reloading, TEXT_KEYS, packId, sourceName, pointer, report);
        return readTextBlock(reloading, "text", WeaponHudConfig.DEFAULT_RELOADING_TEXT, pointer, packId, sourceName,
                report);
    }

    private static LowAmmo readLowAmmo(JsonObject root, String packId, String sourceName, ValidationReport report) {
        String pointer = "$.low_ammo_text_on_crosshair";
        JsonObject lowAmmo = childObject(root, "low_ammo_text_on_crosshair", packId, sourceName, pointer, report);
        double threshold = readThreshold(lowAmmo, pointer, packId, sourceName, report);
        if (lowAmmo == null) {
            // Same rule as the reloading text: the default condition still tints the elements, but an absent block is
            // never drawn.
            return new LowAmmo(new TextBlock(WeaponHudConfig.DEFAULT_LOW_AMMO_TEXT, Anchor.CENTER, 0.0, 0.0,
                    TextStyle.DEFAULT, true).withEnabled(false), AmmoCondition.parse(null, threshold).condition(),
                    null);
        }
        warnUnknown(lowAmmo, TEXT_KEYS, packId, sourceName, pointer, report);
        TextBlock text = readTextBlock(lowAmmo, "low_ammo_text", WeaponHudConfig.DEFAULT_LOW_AMMO_TEXT, pointer,
                packId, sourceName, report);
        // 'condition' is the documented property; 'when' is the spelling the previous schema used for the same thing.
        String conditionKey = lowAmmo.has("condition") ? "condition" : "when";
        String conditionSource = optionalString(lowAmmo, conditionKey, packId, sourceName,
                pointer + "." + conditionKey, report);
        AmmoCondition.Parsed parsed = AmmoCondition.parse(conditionSource, threshold);
        if (!parsed.isValid()) {
            report.warning(packId, sourceName, pointer + "." + conditionKey, parsed.problem()
                    + ". The notification never shows until the condition is fixed");
        }
        return new LowAmmo(text, parsed.condition(), conditionSource);
    }

    private static double readThreshold(JsonObject lowAmmo, String pointer, String packId, String sourceName,
                                        ValidationReport report) {
        if (lowAmmo == null) {
            return WeaponHudConfig.DEFAULT_LOW_AMMO_THRESHOLD;
        }
        JsonElement raw = lowAmmo.get("threshold");
        if (raw == null || raw.isJsonNull()) {
            return WeaponHudConfig.DEFAULT_LOW_AMMO_THRESHOLD;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber()) {
            report.warning(packId, sourceName, pointer + ".threshold", "The threshold must be a number; "
                    + WeaponHudConfig.DEFAULT_LOW_AMMO_THRESHOLD + " is used");
            return WeaponHudConfig.DEFAULT_LOW_AMMO_THRESHOLD;
        }
        double value = raw.getAsDouble();
        if (!Double.isFinite(value) || value <= 0.0) {
            report.warning(packId, sourceName, pointer + ".threshold", "The threshold must be positive but is "
                    + value + "; " + WeaponHudConfig.DEFAULT_LOW_AMMO_THRESHOLD + " is used");
            return WeaponHudConfig.DEFAULT_LOW_AMMO_THRESHOLD;
        }
        return value;
    }

    /**
     * Reads one notification: its text, anchor, offsets, enable switch and the styling it shares with the elements.
     */
    private static TextBlock readTextBlock(JsonObject owner, String textKey, String defaultText, String pointer,
                                           String packId, String sourceName, ValidationReport report) {
        String text = optionalString(owner, textKey, packId, sourceName, pointer + "." + textKey, report);
        if (text == null) {
            text = defaultText;
        }
        boolean enabled = flag(owner, "enabled", true, pointer + ".enabled", packId, sourceName, report);
        Anchor anchor = Anchor.CENTER;
        JsonElement rawAnchor = owner.get("location");
        if (rawAnchor != null && !rawAnchor.isJsonNull()) {
            if (!rawAnchor.isJsonPrimitive() || !rawAnchor.getAsJsonPrimitive().isString()) {
                report.warning(packId, sourceName, pointer + ".location", "The text location must be a string; "
                        + "expected one of " + Anchor.accepted() + ". '" + Anchor.CENTER.key() + "' is used");
            } else {
                String raw = rawAnchor.getAsString();
                anchor = Anchor.from(raw, Anchor.CENTER);
                if (!anchor.key().equals(raw)) {
                    report.warning(packId, sourceName, pointer + ".location", "Unknown text location '" + raw
                            + "'; expected one of " + Anchor.accepted() + ". '" + anchor.key() + "' is used");
                }
            }
        }
        TextStyle style = readTextStyle(owner, pointer, packId, sourceName, report);
        double size = size(owner, TextBlock.DEFAULT_SIZE, pointer + ".size", packId, sourceName, report);
        int transparency = transparency(owner, pointer + ".transparency", packId, sourceName, report);
        Animation animation = readAnimation(owner, pointer, packId, sourceName, report);
        AdsVisibility adsVisibility = readAdsVisibility(owner, pointer, packId, sourceName, report);
        return new TextBlock(text, anchor, number(owner, "x", 0.0, pointer + ".x", packId, sourceName, report),
                number(owner, "y", 0.0, pointer + ".y", packId, sourceName, report), size, transparency, style,
                animation, adsVisibility, enabled, readStroke(owner, pointer, packId, sourceName, report),
                readRotation(owner, pointer, false, packId, sourceName, report));
    }

    /** Reads the styling shared by the notifications: font, weight, border, shadow and the two colours. */
    private static TextStyle readTextStyle(JsonObject owner, String pointer, String packId, String sourceName,
                                           ValidationReport report) {
        FontCfg fontConfig = readFont(owner, pointer, FontCfg.DEFAULT, packId, sourceName, report);
        boolean border = flag(owner, "border", false, pointer + ".border", packId, sourceName, report);
        boolean dropShadow = flag(owner, firstPresent(owner, "dropShadow", "drop_shadow"), false,
                pointer + ".dropShadow", packId, sourceName, report);
        boolean italic = flag(owner, "italic", false, pointer + ".italic", packId, sourceName, report);
        boolean bold = flag(owner, "bold", false, pointer + ".bold", packId, sourceName, report);
        boolean boltItalic = flag(owner, "bolt_italic", false, pointer + ".bolt_italic", packId, sourceName, report);
        String textKey = firstPresent(owner, "text_color", "textColor");
        int textColor = color(owner, textKey, WeaponHudConfig.DEFAULT_COLOR, pointer + "." + textKey, packId,
                sourceName, report);
        int lowAmmoColor = owner.has("low_ammo_color") || owner.has("lowAmmoColor")
                ? color(owner, firstPresent(owner, "low_ammo_color", "lowAmmoColor"), textColor,
                        pointer + ".low_ammo_color", packId, sourceName, report)
                : textColor;
        return new TextStyle(fontConfig.font(), border, dropShadow, italic, bold, boltItalic, textColor,
                lowAmmoColor, fontConfig.filtering(), fontConfig.resolutionScale());
    }

    /**
     * Reads the mutually exclusive font configuration: {@code "font": "default"} or
     * {@code "custom_font": { "font": ..., "filtering": ... }}.
     *
     * <p>Before {@code custom_font} existed a document named a custom font through {@code font} alone; that form still loads,
     * with nearest sampling and the default resolution, so every existing HUD keeps working. When both forms are present
     * {@code custom_font} wins and the conflict is reported. Anything unusable - a blank font name, a non-object block, an
     * unknown filtering value or a non-finite resolution - falls back to a documented default and is reported, never fatal.
     * {@code resolution_scale} is clamped to {@value HudFontRasterization#MIN_RESOLUTION}..
     * {@value HudFontRasterization#MAX_RESOLUTION} and defaults to {@value HudFontRasterization#DEFAULT_RESOLUTION}.</p>
     */
    private static FontCfg readFont(JsonObject owner, String pointer, FontCfg defaults, String packId,
                                    String sourceName, ValidationReport report) {
        JsonObject custom = childObject(owner, "custom_font", packId, sourceName, pointer + ".custom_font", report);
        boolean classic = owner.has("font") && !owner.get("font").isJsonNull();
        if (custom != null) {
            if (classic) {
                report.warning(packId, sourceName, pointer, "'font' and 'custom_font' are mutually exclusive; "
                        + "'custom_font' is used and 'font' is ignored");
            }
            warnUnknown(custom, CUSTOM_FONT_KEYS, packId, sourceName, pointer + ".custom_font", report);
            String font = optionalString(custom, "font", packId, sourceName, pointer + ".custom_font.font", report);
            if (font == null || font.isBlank()) {
                report.warning(packId, sourceName, pointer + ".custom_font.font", "The custom font must name a font "
                        + "document; the game's own font is used");
                return FontCfg.DEFAULT;
            }
            if (TextStyle.DEFAULT_FONT.equals(font)) {
                report.warning(packId, sourceName, pointer + ".custom_font.font", "'custom_font.font' must not be "
                        + "'default'; use \"font\": \"default\" instead. The game's own font is used");
                return FontCfg.DEFAULT;
            }
            String rawFiltering = optionalString(custom, "filtering", packId, sourceName,
                    pointer + ".custom_font.filtering", report);
            WeaponHudConfig.FontFiltering filtering = TextStyle.DEFAULT_FILTERING;
            if (rawFiltering != null) {
                filtering = WeaponHudConfig.FontFiltering.from(rawFiltering, TextStyle.DEFAULT_FILTERING);
                if (!filtering.key().equals(rawFiltering)) {
                    report.warning(packId, sourceName, pointer + ".custom_font.filtering", "Unknown font filtering '"
                            + rawFiltering + "'; expected " + WeaponHudConfig.FontFiltering.accepted()
                            + ". '" + TextStyle.DEFAULT_FILTERING.key() + "' is used");
                }
            }
            String resolutionPointer = pointer + ".custom_font.resolution_scale";
            double rawResolution = number(custom, "resolution_scale", HudFontRasterization.DEFAULT_RESOLUTION,
                    resolutionPointer, packId, sourceName, report);
            double resolution = HudFontRasterization.normalizeResolution(rawResolution);
            if (rawResolution != resolution) {
                report.warning(packId, sourceName, resolutionPointer, "The font resolution scale must be between "
                        + HudFontRasterization.MIN_RESOLUTION + " and " + HudFontRasterization.MAX_RESOLUTION
                        + " but is " + rawResolution + "; " + resolution + " is used");
            }
            return new FontCfg(font, filtering, resolution);
        }
        String font = optionalString(owner, "font", packId, sourceName, pointer + ".font", report);
        if (font == null || font.isEmpty()) {
            return defaults;
        }
        return new FontCfg(font, TextStyle.DEFAULT_FILTERING, HudFontRasterization.DEFAULT_RESOLUTION);
    }

    /**
     * Reads a notification's {@code ads_visibility} object.
     *
     * <p>Optional, and never fatal: an absent object means {@link AdsVisibility#SHOW} - aiming changes nothing, which is the
     * behaviour every HUD had before this property existed. An unreadable {@code mode} also falls back to {@code show}, so a
     * typo can never make a notification vanish while the player aims; a {@code transparency} outside {@code 0..100} is
     * clamped like every other transparency, and a non-positive or non-numeric {@code transition_speed} falls back to the
     * documented {@code 0.15} seconds instead of producing an instant jump.</p>
     */
    private static AdsVisibility readAdsVisibility(JsonObject owner, String pointer, String packId, String sourceName,
                                                   ValidationReport report) {
        String where = pointer + ".ads_visibility";
        JsonObject ads = childObject(owner, "ads_visibility", packId, sourceName, where, report);
        if (ads == null) {
            return AdsVisibility.SHOW;
        }
        warnUnknown(ads, ADS_KEYS, packId, sourceName, where, report);
        AdsMode mode = AdsMode.SHOW;
        String rawMode = optionalString(ads, "mode", packId, sourceName, where + ".mode", report);
        if (rawMode != null) {
            mode = AdsMode.from(rawMode, AdsMode.SHOW);
            if (!mode.key().equals(rawMode)) {
                report.warning(packId, sourceName, where + ".mode", "Unknown ADS mode '" + rawMode
                        + "'; expected one of " + AdsMode.accepted() + ". 'show' is used, so aiming keeps the notification "
                        + "visible");
            }
        }
        int transparency = transparency(ads, where + ".transparency", packId, sourceName, report,
                AdsVisibility.DEFAULT_TRANSPARENCY);
        double speed = transitionSpeed(ads, where, packId, sourceName, report);
        return new AdsVisibility(mode, transparency, speed);
    }

    /**
     * Reads {@code transition_speed}: a duration in seconds.
     *
     * <p>The documented value is {@code 0.15}. Anything that is not a number, or is zero or negative, is reported and replaced
     * by that default - a notification that jumped between opacities would be worse than one that fades a little faster than
     * the pack asked for. A value beyond the accepted maximum is clamped and reported.</p>
     */
    private static double transitionSpeed(JsonObject owner, String pointer, String packId, String sourceName,
                                          ValidationReport report) {
        String key = firstPresent(owner, "transition_speed", "transitionSpeed");
        JsonElement raw = owner.get(key);
        if (raw == null || raw.isJsonNull()) {
            return AdsVisibility.DEFAULT_TRANSITION_SECONDS;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber()) {
            report.warning(packId, sourceName, pointer + "." + key, "This property must be a number of seconds, but the "
                    + "document declares " + raw + "; " + AdsVisibility.DEFAULT_TRANSITION_SECONDS + " is used");
            return AdsVisibility.DEFAULT_TRANSITION_SECONDS;
        }
        double value = raw.getAsDouble();
        if (!Double.isFinite(value) || value <= 0.0) {
            report.warning(packId, sourceName, pointer + "." + key, "The transition speed must be a positive number of "
                    + "seconds but is " + value + "; " + AdsVisibility.DEFAULT_TRANSITION_SECONDS + " is used");
            return AdsVisibility.DEFAULT_TRANSITION_SECONDS;
        }
        if (value < AdsVisibility.MIN_TRANSITION_SECONDS || value > AdsVisibility.MAX_TRANSITION_SECONDS) {
            double clamped = Math.min(AdsVisibility.MAX_TRANSITION_SECONDS,
                    Math.max(AdsVisibility.MIN_TRANSITION_SECONDS, value));
            report.warning(packId, sourceName, pointer + "." + key, "The transition speed must be between "
                    + AdsVisibility.MIN_TRANSITION_SECONDS + " and " + AdsVisibility.MAX_TRANSITION_SECONDS
                    + " seconds but is " + value + "; " + clamped + " is used");
            return clamped;
        }
        return value;
    }

    /**
     * Reads a notification's {@code animation} object.
     *
     * <p>An absent object means "draw me statically", which is also what {@code enabled: false}, an unknown
     * {@code type} and an animation this build cannot honour produce - a notification is never made to disappear or to
     * flicker because of a property the creator mistyped, and nothing here is mandatory.</p>
     */
    private static Animation readAnimation(JsonObject owner, String pointer, String packId, String sourceName,
                                           ValidationReport report) {
        String where = pointer + ".animation";
        JsonObject animation = childObject(owner, "animation", packId, sourceName, where, report);
        if (animation == null) {
            return Animation.DISABLED;
        }
        warnUnknown(animation, ANIMATION_KEYS, packId, sourceName, where, report);
        boolean enabled = flag(animation, "enabled", true, where + ".enabled", packId, sourceName, report);
        AnimationType type = AnimationType.NONE;
        String rawType = optionalString(animation, "type", packId, sourceName, where + ".type", report);
        if (rawType != null) {
            type = AnimationType.from(rawType, AnimationType.NONE);
            if (!type.key().equals(rawType)) {
                report.warning(packId, sourceName, where + ".type", "Unknown animation '" + rawType
                        + "'; expected one of " + AnimationType.accepted()
                        + ". The notification is drawn statically");
            }
        }
        double speed = ranged(animation, "speed", "speed", Animation.DEFAULT_SPEED, Animation.MIN_SPEED,
                Animation.MAX_SPEED, where + ".speed", packId, sourceName, report);
        double minimum = ranged(animation, "minimum_alpha", "minimumAlpha", Animation.DEFAULT_MINIMUM_ALPHA, 0.0,
                1.0, where + "." + firstPresent(animation, "minimum_alpha", "minimumAlpha"), packId, sourceName,
                report);
        double maximum = ranged(animation, "maximum_alpha", "maximumAlpha", Animation.DEFAULT_MAXIMUM_ALPHA, 0.0,
                1.0, where + "." + firstPresent(animation, "maximum_alpha", "maximumAlpha"), packId, sourceName,
                report);
        if (minimum > maximum) {
            report.warning(packId, sourceName, where + ".minimum_alpha", "The minimum alpha " + minimum
                    + " is above the maximum alpha " + maximum + "; the two are swapped so the animation still runs");
        }
        return new Animation(enabled, type, speed, minimum, maximum);
    }

    /**
     * Reads the optional {@code text_outline_stroke} block.
     *
     * <p>A document that does not declare the block gets {@link WeaponHudConfig.TextOutlineStroke#DISABLED}, which is
     * what keeps every existing HUD loading unchanged.</p>
     *
     * @param owner      the notification or element object
     * @param pointer    the JSON path of {@code owner}
     * @param packId     the pack being read, for diagnostics
     * @param sourceName the document being read, for diagnostics
     * @param report     the report wrong values are added to
     * @return the parsed outline, or the disabled one when the block is absent or unusable
     */
    private static WeaponHudConfig.TextOutlineStroke readStroke(JsonObject owner, String pointer, String packId,
                                                                String sourceName, ValidationReport report) {
        JsonObject block = childObject(owner, "text_outline_stroke", packId, sourceName,
                pointer + ".text_outline_stroke", report);
        if (block == null) {
            return WeaponHudConfig.TextOutlineStroke.DISABLED;
        }
        String base = pointer + ".text_outline_stroke";
        warnUnknown(block, STROKE_KEYS, packId, sourceName, base, report);
        boolean enabled = flag(block, "enabled", false, base + ".enabled", packId, sourceName, report);
        double thickness = number(block, "stroke_thickness", 2.0, base + ".stroke_thickness", packId, sourceName,
                report);
        int opacity = (int) Math.round(number(block, "stroke_opacity", 100.0, base + ".stroke_opacity", packId,
                sourceName, report));
        int color = color(block, "stroke_color", WeaponHudConfig.DEFAULT_COLOR, base + ".stroke_color", packId,
                sourceName, report);
        return new WeaponHudConfig.TextOutlineStroke(enabled, thickness, opacity, color,
                readStrokePosition(block, base, packId, sourceName, report),
                readStrokeQuality(block, base, packId, sourceName, report));
    }

    private static WeaponHudConfig.StrokePosition readStrokePosition(JsonObject block, String base, String packId,
                                                                     String sourceName, ValidationReport report) {
        String raw = optionalString(block, "stroke_position", packId, sourceName, base + ".stroke_position", report);
        if (raw == null) {
            return WeaponHudConfig.StrokePosition.OUTER;
        }
        WeaponHudConfig.StrokePosition position = WeaponHudConfig.StrokePosition.from(raw,
                WeaponHudConfig.StrokePosition.OUTER);
        if (!position.key().equals(raw)) {
            report.warning(packId, sourceName, base + ".stroke_position", "Unknown stroke position '" + raw
                    + "'; expected one of " + WeaponHudConfig.StrokePosition.accepted() + ". '"
                    + position.key() + "' is used");
        }
        return position;
    }

    private static WeaponHudConfig.StrokeQuality readStrokeQuality(JsonObject block, String base, String packId,
                                                                   String sourceName, ValidationReport report) {
        String raw = optionalString(block, "stroke_quality", packId, sourceName, base + ".stroke_quality", report);
        if (raw == null) {
            return WeaponHudConfig.StrokeQuality.CRISP;
        }
        WeaponHudConfig.StrokeQuality quality = WeaponHudConfig.StrokeQuality.from(raw,
                WeaponHudConfig.StrokeQuality.CRISP);
        if (!quality.key().equals(raw)) {
            report.warning(packId, sourceName, base + ".stroke_quality", "Unknown stroke quality '" + raw
                    + "'; expected one of " + WeaponHudConfig.StrokeQuality.accepted() + ". '"
                    + quality.key() + "' is used");
        }
        return quality;
    }

    private static Element readElement(JsonObject elements, String key, String pointer, Element defaults,
                                       String packId, String sourceName, ValidationReport report) {
        if (elements == null) {
            // No element is described, so none is drawn - while an element that *is* described keeps the documented
            // defaults for every property it omits (including enabled, which is on when the object exists).
            return defaults.withEnabled(false);
        }
        JsonObject element = childObject(elements, key, packId, sourceName, pointer, report);
        if (element == null) {
            return defaults.withEnabled(false);
        }
        warnUnknown(element, ELEMENT_KEYS, packId, sourceName, pointer, report);
        boolean enabled = flag(element, "enabled", defaults.enabled(), pointer + ".enabled", packId, sourceName, report);
        double x = number(element, "x", defaults.x(), pointer + ".x", packId, sourceName, report);
        double y = number(element, "y", defaults.y(), pointer + ".y", packId, sourceName, report);
        double size = size(element, defaults.size(), pointer + ".size", packId, sourceName, report);
        int transparency = transparency(element, pointer + ".transparency", packId, sourceName, report,
                defaults.transparency());
        int color = color(element, "color", defaults.color(), pointer + ".color", packId, sourceName, report);
        String emptyKey = firstPresent(element, "emptyColor", "empty_color");
        int emptyColor = color(element, emptyKey, defaults.emptyColor(), pointer + "." + emptyKey, packId,
                sourceName, report);
        FontCfg fontConfig = readFont(element, pointer,
                new FontCfg(defaults.font(), defaults.filtering(), defaults.resolutionScale()), packId, sourceName,
                report);
        boolean border = flag(element, "border", defaults.border(), pointer + ".border", packId, sourceName, report);
        boolean dropShadow = flag(element, firstPresent(element, "dropShadow", "drop_shadow"), defaults.dropShadow(),
                pointer + ".dropShadow", packId, sourceName, report);
        boolean italic = flag(element, "italic", defaults.italic(), pointer + ".italic", packId, sourceName, report);
        boolean bold = flag(element, "bold", defaults.bold(), pointer + ".bold", packId, sourceName, report);
        boolean boltItalic = flag(element, "bolt_italic", defaults.boltItalic(), pointer + ".bolt_italic", packId,
                sourceName, report);
        boolean hideOnReload = flag(element, firstPresent(element, "hideOnReloadText", "hide_on_reload_text"),
                defaults.hideOnReloadText(), pointer + ".hideOnReloadText", packId, sourceName, report);
        boolean digital = flag(element, firstPresent(element, "digitalStyle", "digital_style"),
                defaults.digitalStyle(), pointer + ".digitalStyle", packId, sourceName, report);
        String lowKey = firstPresent(element, "low_ammo_color", "lowAmmoColor");
        int lowAmmoColor = element.has("low_ammo_color") || element.has("lowAmmoColor")
                ? color(element, lowKey, color, pointer + "." + lowKey, packId, sourceName, report)
                : color;
        for (String retired : RETIRED_ELEMENT_KEYS) {
            if (element.has(retired)) {
                report.info(packId, sourceName, pointer + "." + retired, "This property is retired and is ignored: "
                        + "the reserve counter never shows the magazine capacity");
            }
        }
        return new Element(enabled, x, y, size, transparency, color, emptyColor, lowAmmoColor, fontConfig.font(),
                border, dropShadow, italic, bold, boltItalic, hideOnReload, digital,
                readStroke(element, pointer, packId, sourceName, report), fontConfig.filtering(),
                fontConfig.resolutionScale(), readRotation(element, pointer, false, packId, sourceName, report));
    }

    private static Map<String, String> readFireModeLabels(JsonObject root, String packId, String sourceName,
                                                          ValidationReport report) {
        JsonObject labels = childObject(root, "fire_mode_labels", packId, sourceName, "$.fire_mode_labels", report);
        if (labels == null) {
            return WeaponHudConfig.defaultFireModeLabels();
        }
        Map<String, String> parsed = new LinkedHashMap<>(WeaponHudConfig.defaultFireModeLabels());
        for (String key : labels.keySet()) {
            String label = optionalString(labels, key, packId, sourceName, "$.fire_mode_labels." + key, report);
            if (label == null) {
                continue;
            }
            if (!parsed.containsKey(key)) {
                report.warning(packId, sourceName, "$.fire_mode_labels." + key, "Unknown fire mode '" + key
                        + "'; this build knows " + parsed.keySet());
                continue;
            }
            parsed.put(key, label);
        }
        return parsed;
    }

    // ---------------------------------------------------------------- generic reads

    private static JsonObject childObject(JsonObject owner, String key, String packId, String sourceName,
                                          String pointer, ValidationReport report) {
        JsonElement raw = owner.get(key);
        if (raw == null || raw.isJsonNull()) {
            return null;
        }
        if (!raw.isJsonObject()) {
            report.warning(packId, sourceName, pointer, "This property must be an object; it is ignored and the "
                    + "documented defaults are used");
            return null;
        }
        return raw.getAsJsonObject();
    }

    private static Boolean optionalBoolean(JsonObject owner, String key, String packId, String sourceName,
                                           String pointer, ValidationReport report) {
        JsonElement raw = owner.get(key);
        if (raw == null || raw.isJsonNull()) {
            return null;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isBoolean()) {
            report.warning(packId, sourceName, pointer, "This property must be true or false, but the document "
                    + "declares " + raw + "; the documented default is used");
            return null;
        }
        return raw.getAsBoolean();
    }

    private static String optionalString(JsonObject owner, String key, String packId, String sourceName,
                                         String pointer, ValidationReport report) {
        if (owner == null) {
            return null;
        }
        JsonElement raw = owner.get(key);
        if (raw == null || raw.isJsonNull()) {
            return null;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isString()) {
            report.warning(packId, sourceName, pointer, "This property must be a string, but the document declares "
                    + raw + "; the documented default is used");
            return null;
        }
        return raw.getAsString();
    }

    private static boolean flag(JsonObject owner, String key, boolean fallback, String pointer, String packId,
                                String sourceName, ValidationReport report) {
        Boolean value = optionalBoolean(owner, key, packId, sourceName, pointer, report);
        return value == null ? fallback : value;
    }

    /** Reads {@code key}, or the alias when {@code key} is absent, so both spellings of a name are accepted. */
    private static String firstPresent(JsonObject owner, String key, String alias) {
        if (owner.get(key) != null) {
            return key;
        }
        return owner.get(alias) != null ? alias : key;
    }

    private static double number(JsonObject owner, String key, double fallback, String pointer, String packId,
                                 String sourceName, ValidationReport report) {
        JsonElement raw = owner.get(key);
        if (raw == null || raw.isJsonNull()) {
            return fallback;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber()) {
            report.warning(packId, sourceName, pointer, "This property must be a number, but the document declares "
                    + raw + "; " + fallback + " is used");
            return fallback;
        }
        double value = raw.getAsDouble();
        if (!Double.isFinite(value)) {
            report.warning(packId, sourceName, pointer, "This property must be a finite number; " + fallback
                    + " is used");
            return fallback;
        }
        return value;
    }

    private static double size(JsonObject owner, double fallback, String pointer, String packId, String sourceName,
                               ValidationReport report) {
        double value = number(owner, "size", fallback, pointer, packId, sourceName, report);
        if (value < Element.MIN_SIZE || value > Element.MAX_SIZE) {
            report.warning(packId, sourceName, pointer, "The element size must be between " + Element.MIN_SIZE
                    + " and " + Element.MAX_SIZE + " but is " + value + "; " + fallback + " is used");
            return fallback;
        }
        return value;
    }

    /**
     * Reads {@code transparency}: {@code 100} is fully opaque, {@code 0} invisible.
     *
     * <p>A value outside {@code 0..100} is clamped rather than rejected - the creator's intent is unambiguous - and reported so
     * the document can be corrected.</p>
     */
    private static int transparency(JsonObject owner, String pointer, String packId, String sourceName,
                                    ValidationReport report) {
        return transparency(owner, pointer, packId, sourceName, report, WeaponHudConfig.DEFAULT_TRANSPARENCY);
    }

    private static int transparency(JsonObject owner, String pointer, String packId, String sourceName,
                                    ValidationReport report, int fallback) {
        JsonElement raw = owner.get("transparency");
        if (raw == null || raw.isJsonNull()) {
            return fallback;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber()) {
            report.warning(packId, sourceName, pointer, "This property must be a number between "
                    + WeaponHudConfig.MIN_TRANSPARENCY + " and " + WeaponHudConfig.MAX_TRANSPARENCY
                    + ", but the document declares " + raw + "; " + fallback + " is used");
            return fallback;
        }
        int value = (int) Math.round(raw.getAsDouble());
        if (value < WeaponHudConfig.MIN_TRANSPARENCY || value > WeaponHudConfig.MAX_TRANSPARENCY) {
            int clamped = Math.min(WeaponHudConfig.MAX_TRANSPARENCY,
                    Math.max(WeaponHudConfig.MIN_TRANSPARENCY, value));
            report.warning(packId, sourceName, pointer, "The transparency must be between "
                    + WeaponHudConfig.MIN_TRANSPARENCY + " and " + WeaponHudConfig.MAX_TRANSPARENCY + " but is " + value
                    + "; " + clamped + " is used");
            return clamped;
        }
        return value;
    }

    private static int dimension(JsonObject owner, String key, int fallback, String packId, String sourceName,
                                 ValidationReport report) {
        JsonElement raw = owner.get(key);
        if (raw == null || raw.isJsonNull()) {
            return fallback;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber()) {
            report.warning(packId, sourceName, "$.hud_size." + key, "This property must be a number, but the "
                    + "document declares " + raw + "; " + fallback + " is used");
            return fallback;
        }
        int value = raw.getAsInt();
        if (value < WeaponHudConfig.MIN_DIMENSION || value > WeaponHudConfig.MAX_DIMENSION) {
            report.warning(packId, sourceName, "$.hud_size." + key, "The HUD dimension must be between "
                    + WeaponHudConfig.MIN_DIMENSION + " and " + WeaponHudConfig.MAX_DIMENSION + " but is " + value
                    + "; " + fallback + " is used");
            return fallback;
        }
        return value;
    }

    private static int offset(JsonObject owner, String key, String alias, int fallback, String packId,
                              String sourceName, String pointer, ValidationReport report) {
        JsonElement raw = owner.get(key);
        String used = key;
        if (raw == null || raw.isJsonNull()) {
            raw = owner.get(alias);
            used = alias;
        }
        if (raw == null || raw.isJsonNull()) {
            return fallback;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber()) {
            report.warning(packId, sourceName, pointer, "This property must be a number, but the document declares "
                    + raw + "; " + fallback + " is used");
            return fallback;
        }
        double value = raw.getAsDouble();
        if (!Double.isFinite(value) || value < 0.0 || value > WeaponHudConfig.MAX_DIMENSION) {
            report.warning(packId, sourceName, pointer, "The padding must be between 0 and "
                    + WeaponHudConfig.MAX_DIMENSION + " but '" + used + "' is " + value + "; " + fallback + " is used");
            return fallback;
        }
        return (int) Math.round(value);
    }

    /**
     * Reads a number that must lie in a closed range, accepting a camelCase alias.
     *
     * <p>An out-of-range value is clamped and reported, because an animation speed of {@code 0} or an opacity of {@code 4}
     * has one obvious intended meaning; a value that is not a number falls back to the documented default.</p>
     */
    private static double ranged(JsonObject owner, String key, String alias, double fallback, double minimum,
                                 double maximum, String pointer, String packId, String sourceName,
                                 ValidationReport report) {
        JsonElement raw = owner.get(key);
        String used = key;
        if (raw == null || raw.isJsonNull()) {
            raw = owner.get(alias);
            used = alias;
        }
        if (raw == null || raw.isJsonNull()) {
            return fallback;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber()) {
            report.warning(packId, sourceName, pointer, "This property must be a number between " + minimum
                    + " and " + maximum + ", but the document declares " + raw + "; " + fallback + " is used");
            return fallback;
        }
        double value = raw.getAsDouble();
        if (!Double.isFinite(value)) {
            report.warning(packId, sourceName, pointer, "This property must be a finite number; " + fallback
                    + " is used");
            return fallback;
        }
        if (value < minimum || value > maximum) {
            double clamped = Math.min(maximum, Math.max(minimum, value));
            report.warning(packId, sourceName, pointer, "The value of '" + used + "' must be between " + minimum
                    + " and " + maximum + " but is " + value + "; " + clamped + " is used");
            return clamped;
        }
        return value;
    }

    private static int color(JsonObject owner, String key, int fallback, String pointer, String packId,
                             String sourceName, ValidationReport report) {
        JsonElement raw = owner.get(key);
        if (raw == null || raw.isJsonNull()) {
            return fallback;
        }
        if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isString()) {
            report.warning(packId, sourceName, pointer, "A colour must be a string such as '#FFFFFF'; the default "
                    + "colour is used");
            return fallback;
        }
        String text = raw.getAsString();
        int parsed = parseColor(text, 0);
        if (parsed == 0) {
            report.warning(packId, sourceName, pointer, "The colour '" + text + "' is not usable; expected '#RGB', "
                    + "'#RRGGBB' or '#AARRGGBB'. The default colour is used");
            return fallback;
        }
        return parsed;
    }

    /**
     * Parses a creator-facing colour.
     *
     * @param raw      the value as written, may be {@code null} and may carry a leading {@code #}
     * @param fallback the colour to use when the value is unusable
     * @return the colour as an ARGB int, or {@code fallback}
     */
    public static int parseColor(String raw, int fallback) {
        int parsed = parseColorStrict(raw);
        return parsed == 0 ? fallback : parsed;
    }

    /**
     * @param raw the value as written
     * @return the colour as an ARGB int, or {@code 0} when the value is unusable (no colour can be {@code 0}, because a
     *         fully transparent black would be pointless in a HUD)
     */
    private static int parseColorStrict(String raw) {
        if (raw == null) {
            return 0;
        }
        String text = raw.trim();
        if (text.startsWith("#")) {
            text = text.substring(1);
        }
        if (text.isEmpty() || text.length() == 5 || text.length() == 7) {
            return 0;
        }
        try {
            return switch (text.length()) {
                case 3 -> {
                    int r = Integer.parseInt(text.substring(0, 1), 16);
                    int g = Integer.parseInt(text.substring(1, 2), 16);
                    int b = Integer.parseInt(text.substring(2, 3), 16);
                    yield 0xFF000000 | (r * 17) << 16 | (g * 17) << 8 | (b * 17);
                }
                case 6 -> 0xFF000000 | Integer.parseInt(text, 16);
                case 8 -> (int) Long.parseLong(text, 16);
                default -> 0;
            };
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static void warnUnknown(JsonObject owner, Set<String> known, String packId, String sourceName,
                                    String pointer, ValidationReport report) {
        for (String key : owner.keySet()) {
            if (!known.contains(key)) {
                report.warning(packId, sourceName, pointer + "." + key, "Unknown property; this build has no "
                        + "behaviour for it, so it has no effect");
            }
        }
    }
}
