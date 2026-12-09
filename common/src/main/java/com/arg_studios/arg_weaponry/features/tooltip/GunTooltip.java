package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The optional {@code tooltip} block of one gun definition: the lines its item tooltip shows, in authored order.
 *
 * <p>Authored as a top-level array, one object per line:</p>
 * <pre>
 * "tooltip": [
 *   { "default_color_for_all_entries": "A070FF" },              // optional, not a line
 *   { "damage": true, "color": "#A070FF", "formatting": ["none"] },
 *   { "show_ammo_capacity": true },
 *   { "description": true, "hold_shift_for_description": true, "text": "arg_pack:ak74m.tooltip.desc" }
 * ]
 * </pre>
 *
 * <p>The key that is {@code true} decides an entry's type - {@code damage} (also accepted as {@code show_damage}),
 * {@code show_ammo_capacity}, {@code show_max_range}, {@code show_which_ammo_it_uses},
 * {@code show_supported_attachments}, {@code show_supported_attachment_tag_groups} and {@code description}. An entry whose
 * key is {@code false}, and an entry with no recognised key, shows nothing. Every value a line displays is read from the
 * weapon's existing data; only a description carries content of its own, as a translation key.</p>
 *
 * <p>An entry may also carry a {@code color} ({@code "#RRGGBB"}, {@code "RRGGBB"} or a vanilla colour name) and a
 * {@code formatting} array ({@code none}, {@code bold}, {@code italic}, {@code bold_italic} - {@code bolt_itatic} is
 * accepted) - both optional. A missing colour inherits the block's default colour and then falls back to gray; an
 * unreadable colour is gray and reported once.</p>
 *
 * <p>The older object form ({@code "tooltip": { "show_damage": true, ... }}) is still read as a fallback, in the order
 * that schema documented.</p>
 *
 * @param defaultRgb the colour entries without their own {@code color} inherit, or {@code null} when none is declared
 * @param defaultLabelRgb the colour labels inherit when they declare no {@code label_color}, or {@code null} for white
 * @param entries    the entries, in authored order; the settings entry is not one of them
 */
public record GunTooltip(Integer defaultRgb, Integer defaultLabelRgb, List<Entry> entries) {

    /** The top-level property of a weapon document this class reads. */
    public static final String PROPERTY = "tooltip";

    /** The settings entry that sets the colour of every entry without its own. */
    public static final String DEFAULT_COLOR = "default_color_for_all_entries";

    /** The settings entry that sets the label colour of every entry without its own {@code label_color}. */
    public static final String DEFAULT_LABEL_COLOR = "default_label_color_for_all_entries";

    /** The damage line key. */
    public static final String DAMAGE = "damage";

    /** The documented spelling of the damage line key. */
    public static final String SHOW_DAMAGE = "show_damage";

    /** The magazine-capacity line key. */
    public static final String SHOW_AMMO_CAPACITY = "show_ammo_capacity";

    /** The range line key. */
    public static final String SHOW_MAX_RANGE = "show_max_range";

    /** The ammunition line key. */
    public static final String SHOW_WHICH_AMMO_IT_USES = "show_which_ammo_it_uses";

    /** The supported-attachments line key. */
    public static final String SHOW_SUPPORTED_ATTACHMENTS = "show_supported_attachments";

    /** The supported-tag-groups line key. */
    public static final String SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS = "show_supported_attachment_tag_groups";

    /** The description line key. */
    public static final String DESCRIPTION = "description";

    /** The translation key of a description line. */
    public static final String TEXT = "text";

    /** Whether a description line is only shown while Shift is held. */
    public static final String HOLD_SHIFT_FOR_DESCRIPTION = "hold_shift_for_description";

    /** The colour of one entry. */
    public static final String COLOR = "color";

    /** The colour of one entry's label, when it differs from the value. */
    public static final String LABEL_COLOR = "label_color";

    /** The formatting list of one entry. */
    public static final String FORMATTING = "formatting";

    /** The colour an unreadable {@code color} falls back to. */
    public static final int GRAY = 0xAAAAAA;

    /** The colour a label is drawn in when nothing declares one. */
    public static final int WHITE = 0xFFFFFF;

    /** The vanilla colour names, so a pack may write {@code "red"} instead of {@code "#FF5555"}. */
    private static final Map<String, Integer> NAMED_COLORS = Map.ofEntries(
            Map.entry("black", 0x000000), Map.entry("dark_blue", 0x0000AA), Map.entry("dark_green", 0x00AA00),
            Map.entry("dark_aqua", 0x00AAAA), Map.entry("dark_red", 0xAA0000), Map.entry("dark_purple", 0xAA00AA),
            Map.entry("gold", 0xFFAA00), Map.entry("gray", 0xAAAAAA), Map.entry("grey", 0xAAAAAA),
            Map.entry("dark_gray", 0x555555), Map.entry("dark_grey", 0x555555), Map.entry("blue", 0x5555FF),
            Map.entry("green", 0x55FF55), Map.entry("aqua", 0x55FFFF), Map.entry("red", 0xFF5555),
            Map.entry("light_purple", 0xFF55FF), Map.entry("yellow", 0xFFFF55), Map.entry("white", 0xFFFFFF));

    /** Problems already logged, so a broken colour is explained once instead of once per tooltip. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** What one entry shows. */
    public enum Type {
        /** The weapon's damage. */
        DAMAGE,
        /** Its magazine capacity. */
        AMMO_CAPACITY,
        /** Its maximum range. */
        MAX_RANGE,
        /** The ammunition it accepts. */
        AMMO_USES,
        /** The attachment ids it explicitly supports. */
        SUPPORTED_ATTACHMENTS,
        /** The attachment tag groups it supports. */
        SUPPORTED_TAG_GROUPS,
        /** A description line. */
        DESCRIPTION
    }

    /** How one entry is drawn. */
    public enum Formatting {
        /** Plain text. */
        NONE,
        /** Bold. */
        BOLD,
        /** Italic. */
        ITALIC,
        /** Both. */
        BOLD_ITALIC
    }

    /**
     * One line: what it shows, and how.
     *
     * @param type       what the line shows
     * @param text       the translation key of a description, {@code null} for every other type
     * @param holdShift  whether a description is only shown while Shift is held
     * @param rgb        the colour, or {@code null} to inherit the block's default (and then gray)
     * @param labelRgb   the label's colour, or {@code null} to inherit the block's default (and then white)
     * @param formatting how the line is drawn
     */
    public record Entry(Type type, String text, boolean holdShift, Integer rgb, Integer labelRgb,
                        Formatting formatting) {

        public Entry {
            formatting = formatting == null ? Formatting.NONE : formatting;
        }

        /** @return whether the line is drawn bold. */
        public boolean bold() {
            return formatting == Formatting.BOLD || formatting == Formatting.BOLD_ITALIC;
        }

        /** @return whether the line is drawn italic. */
        public boolean italic() {
            return formatting == Formatting.ITALIC || formatting == Formatting.BOLD_ITALIC;
        }
    }

    public GunTooltip {
        entries = entries == null ? List.of() : List.copyOf(entries);
    }

    /**
     * @param definition a weapon definition, may be {@code null}
     * @return the declared tooltip, or {@code null} when the weapon declares none
     */
    public static GunTooltip of(WeaponDefinition definition) {
        return definition == null ? null : parse(definition.source());
    }

    /**
     * @param document a weapon document, may be {@code null}
     * @return the declared tooltip, or {@code null} when the document declares none
     */
    public static GunTooltip parse(JsonObject document) {
        if (document == null) {
            return null;
        }
        JsonElement element = document.get(PROPERTY);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (element.isJsonArray()) {
            return parseArray(element.getAsJsonArray());
        }
        if (element.isJsonObject()) {
            return legacy(element.getAsJsonObject());
        }
        return null;
    }

    /** @return whether this block shows nothing, i.e. the tooltip is the vanilla one. */
    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /**
     * Reads the array form: the settings entry, then one line per entry that declares a true key.
     *
     * @param array the authored array
     * @return the parsed block
     */
    private static GunTooltip parseArray(JsonArray array) {
        List<Entry> entries = new ArrayList<>();
        Integer defaultRgb = null;
        Integer defaultLabelRgb = null;
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            // One settings entry may set both defaults, so both keys are read before it is skipped as a line.
            boolean settings = false;
            if (entry.has(DEFAULT_COLOR)) {
                Integer parsed = color(text(entry, DEFAULT_COLOR));
                if (parsed != null) {
                    defaultRgb = parsed;
                    settings = true;
                }
            }
            if (entry.has(DEFAULT_LABEL_COLOR)) {
                Integer parsed = color(text(entry, DEFAULT_LABEL_COLOR));
                if (parsed != null) {
                    defaultLabelRgb = parsed;
                    settings = true;
                }
            }
            if (settings) {
                continue;
            }
            Entry line = entry(entry);
            if (line != null) {
                entries.add(line);
            }
        }
        return new GunTooltip(defaultRgb, defaultLabelRgb, entries);
    }

    /**
     * Reads one array entry.
     *
     * @param object the authored entry
     * @return the line, or {@code null} when the entry declares no true key
     */
    private static Entry entry(JsonObject object) {
        Integer rgb = color(text(object, COLOR));
        Integer labelRgb = color(text(object, LABEL_COLOR));
        Formatting formatting = formatting(object.get(FORMATTING));
        if (flag(object, DAMAGE) || flag(object, SHOW_DAMAGE)) {
            return new Entry(Type.DAMAGE, null, false, rgb, labelRgb, formatting);
        }
        if (flag(object, SHOW_AMMO_CAPACITY)) {
            return new Entry(Type.AMMO_CAPACITY, null, false, rgb, labelRgb, formatting);
        }
        if (flag(object, SHOW_MAX_RANGE)) {
            return new Entry(Type.MAX_RANGE, null, false, rgb, labelRgb, formatting);
        }
        if (flag(object, SHOW_WHICH_AMMO_IT_USES)) {
            return new Entry(Type.AMMO_USES, null, false, rgb, labelRgb, formatting);
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENTS)) {
            return new Entry(Type.SUPPORTED_ATTACHMENTS, null, false, rgb, labelRgb, formatting);
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS)) {
            return new Entry(Type.SUPPORTED_TAG_GROUPS, null, false, rgb, labelRgb, formatting);
        }
        if (flag(object, DESCRIPTION)) {
            return new Entry(Type.DESCRIPTION, text(object, TEXT), flag(object, HOLD_SHIFT_FOR_DESCRIPTION), rgb,
                    labelRgb, formatting);
        }
        return null;
    }

    /**
     * Reads the older object form, in the order that schema documented.
     *
     * @param object the authored object
     * @return the parsed block
     */
    private static GunTooltip legacy(JsonObject object) {
        List<Entry> entries = new ArrayList<>();
        if (flag(object, SHOW_DAMAGE)) {
            entries.add(new Entry(Type.DAMAGE, null, false, null, null, Formatting.NONE));
        }
        if (flag(object, SHOW_AMMO_CAPACITY)) {
            entries.add(new Entry(Type.AMMO_CAPACITY, null, false, null, null, Formatting.NONE));
        }
        if (flag(object, SHOW_MAX_RANGE)) {
            entries.add(new Entry(Type.MAX_RANGE, null, false, null, null, Formatting.NONE));
        }
        if (flag(object, SHOW_WHICH_AMMO_IT_USES)) {
            entries.add(new Entry(Type.AMMO_USES, null, false, null, null, Formatting.NONE));
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENTS)) {
            entries.add(new Entry(Type.SUPPORTED_ATTACHMENTS, null, false, null, null, Formatting.NONE));
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS)) {
            entries.add(new Entry(Type.SUPPORTED_TAG_GROUPS, null, false, null, null, Formatting.NONE));
        }
        String description = text(object, DESCRIPTION);
        if (description != null && !description.isBlank()) {
            entries.add(new Entry(Type.DESCRIPTION, description, false, null, null, Formatting.NONE));
        }
        return new GunTooltip(null, null, entries);
    }

    /**
     * @param object an entry
     * @param key    a flag key
     * @return whether that key is present and true
     */
    private static boolean flag(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return JsonValues.isBoolean(element) && element.getAsBoolean();
    }

    private static String text(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return JsonValues.isString(element) ? element.getAsString().trim() : null;
    }

    /**
     * @param raw an authored colour, may be {@code null}
     * @return its RGB value, {@link #GRAY} with one warning when it cannot be read, or {@code null} when none is declared
     */
    private static Integer color(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.startsWith("#")) {
            value = value.substring(1);
        }
        Integer named = NAMED_COLORS.get(value);
        if (named != null) {
            return named;
        }
        if (value.length() == 6) {
            try {
                return Integer.parseInt(value, 16);
            } catch (NumberFormatException notHex) {
                // reported below
            }
        }
        if (REPORTED.add(raw)) {
            Constants.LOG.warn("[ARG] The tooltip colour '{}' is not '#RRGGBB' or a vanilla colour name; the line is "
                    + "drawn gray", raw);
        }
        return GRAY;
    }

    /**
     * @param element an authored {@code formatting} value, may be {@code null}
     * @return the formatting to draw with; anything unreadable is ignored, and nothing readable means plain text
     */
    private static Formatting formatting(JsonElement element) {
        if (element == null) {
            return Formatting.NONE;
        }
        List<String> names = new ArrayList<>();
        if (element.isJsonArray()) {
            for (JsonElement value : element.getAsJsonArray()) {
                if (JsonValues.isString(value)) {
                    names.add(value.getAsString().trim().toLowerCase(Locale.ROOT));
                }
            }
        } else if (JsonValues.isString(element)) {
            names.add(element.getAsString().trim().toLowerCase(Locale.ROOT));
        }
        Set<String> accepted = new LinkedHashSet<>(names);
        boolean bold = accepted.contains("bold");
        boolean italic = accepted.contains("italic") || accepted.contains("bolt_itatic");
        if (accepted.contains("bold_italic")) {
            bold = true;
            italic = true;
        }
        return bold && italic ? Formatting.BOLD_ITALIC : bold ? Formatting.BOLD : italic ? Formatting.ITALIC
                : Formatting.NONE;
    }
}
