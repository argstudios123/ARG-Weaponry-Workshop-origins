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
 *   { "default_color_for_all_entries": "A070FF", "max_characters_per_line": 40 },
 *   { "damage": true, "color": "#A070FF", "icon": "arg_weaponry:textures/gui/tooltip/damage.png",
 *     "show_bar": true, "bar_max": 20, "spacer_after": true },
 *   { "description": true, "text": "arg_pack:ak74m.tooltip.desc", "hold_shift_for_description": true },
 *   { "spacer": true }
 * ]
 * </pre>
 *
 * <p>The key that is {@code true} decides an entry's type - {@code damage} (also accepted as {@code show_damage}),
 * {@code show_ammo_capacity}, {@code show_max_range}, {@code show_which_ammo_it_uses},
 * {@code show_supported_attachments}, {@code show_supported_attachment_tag_groups}, {@code description} and the plain
 * {@code spacer}. An entry whose key is {@code false}, and an entry with no recognised key, shows nothing.</p>
 *
 * <p>Every entry may also carry a {@code color} and {@code label_color} ({@code "#RRGGBB"}, {@code "RRGGBB"} or a vanilla
 * colour name), a {@code formatting} array, an {@code icon} texture, a {@code show_bar} with its {@code bar_max} and
 * {@code bar_color}, and a {@code spacer_after}. The settings entry carries the defaults: {@code default_color_for_all_entries},
 * {@code default_label_color_for_all_entries} and {@code max_characters_per_line}.</p>
 *
 * @param defaultRgb      the colour entries without their own {@code color} inherit, or {@code null} for gray
 * @param defaultLabelRgb the colour labels inherit when they declare no {@code label_color}, or {@code null} for white
 * @param defaultMaxChars the wrap width descriptions inherit, or {@code null} for the builder's default
 * @param entries         the entries, in authored order; the settings entry is not one of them
 */
public record GunTooltip(Integer defaultRgb, Integer defaultLabelRgb, Integer defaultMaxChars, List<Entry> entries) {

    /** The top-level property of a weapon document this class reads. */
    public static final String PROPERTY = "tooltip";

    /** The settings entry that sets the colour of every entry without its own. */
    public static final String DEFAULT_COLOR = "default_color_for_all_entries";

    /** The settings entry that sets the label colour of every entry without its own {@code label_color}. */
    public static final String DEFAULT_LABEL_COLOR = "default_label_color_for_all_entries";

    /** The wrap width of a description, in the settings entry and in a description entry. */
    public static final String MAX_CHARS = "max_characters_per_line";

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

    /** A blank line. */
    public static final String SPACER = "spacer";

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

    /** The icon texture of one entry. */
    public static final String ICON = "icon";

    /** Whether one entry draws a bar after its value. */
    public static final String SHOW_BAR = "show_bar";

    /** The value a full bar represents. */
    public static final String BAR_MAX = "bar_max";

    /** The colour of a bar's filled segments. */
    public static final String BAR_COLOR = "bar_color";

    /** Whether a blank line follows the entry. */
    public static final String SPACER_AFTER = "spacer_after";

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
        DESCRIPTION,
        /** A blank line. */
        SPACER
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
     * @param type        what the line shows
     * @param text        the translation key of a description, {@code null} for every other type
     * @param holdShift   whether a description is only shown while Shift is held
     * @param rgb         the value colour, or {@code null} to inherit the block's default (and then gray)
     * @param labelRgb    the label colour, or {@code null} to inherit the block's default (and then white)
     * @param formatting  how the line is drawn
     * @param icon        the icon texture, or {@code null}
     * @param showBar     whether a bar follows the value
     * @param barMax      what a full bar represents, or {@code null} when not declared
     * @param barColor    the colour of the filled segments, or {@code null} to use the value colour
     * @param spacerAfter whether a blank line follows the entry
     * @param maxChars    the wrap width of a description, or {@code null} to inherit the default
     */
    public record Entry(Type type, String text, boolean holdShift, Integer rgb, Integer labelRgb,
                        Formatting formatting, String icon, boolean showBar, Double barMax, Integer barColor,
                        boolean spacerAfter, Integer maxChars) {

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
        Integer defaultMaxChars = null;
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            // A settings entry is the one that declares no line type: only then are its defaults read, so a description
            // may carry its own 'max_characters_per_line' without turning into a settings entry.
            if (!hasType(entry)) {
                if (entry.has(DEFAULT_COLOR)) {
                    Integer parsed = color(text(entry, DEFAULT_COLOR));
                    if (parsed != null) {
                        defaultRgb = parsed;
                    }
                }
                if (entry.has(DEFAULT_LABEL_COLOR)) {
                    Integer parsed = color(text(entry, DEFAULT_LABEL_COLOR));
                    if (parsed != null) {
                        defaultLabelRgb = parsed;
                    }
                }
                if (entry.has(MAX_CHARS)) {
                    Integer parsed = positive(entry.get(MAX_CHARS));
                    if (parsed != null) {
                        defaultMaxChars = parsed;
                    }
                }
                continue;
            }
            Entry line = entry(entry);
            if (line != null) {
                entries.add(line);
            }
        }
        return new GunTooltip(defaultRgb, defaultLabelRgb, defaultMaxChars, entries);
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
        if (flag(object, SPACER)) {
            return line(Type.SPACER, object, rgb, labelRgb, formatting);
        }
        if (flag(object, DAMAGE) || flag(object, SHOW_DAMAGE)) {
            return line(Type.DAMAGE, object, rgb, labelRgb, formatting);
        }
        if (flag(object, SHOW_AMMO_CAPACITY)) {
            return line(Type.AMMO_CAPACITY, object, rgb, labelRgb, formatting);
        }
        if (flag(object, SHOW_MAX_RANGE)) {
            return line(Type.MAX_RANGE, object, rgb, labelRgb, formatting);
        }
        if (flag(object, SHOW_WHICH_AMMO_IT_USES)) {
            return line(Type.AMMO_USES, object, rgb, labelRgb, formatting);
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENTS)) {
            return line(Type.SUPPORTED_ATTACHMENTS, object, rgb, labelRgb, formatting);
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS)) {
            return line(Type.SUPPORTED_TAG_GROUPS, object, rgb, labelRgb, formatting);
        }
        if (flag(object, DESCRIPTION)) {
            return line(Type.DESCRIPTION, object, rgb, labelRgb, formatting);
        }
        return null;
    }

    /**
     * @param type       the line's type
     * @param object     the authored entry
     * @param rgb        the value colour
     * @param labelRgb   the label colour
     * @param formatting the formatting
     * @return the entry with every optional decoration read
     */
    private static Entry line(Type type, JsonObject object, Integer rgb, Integer labelRgb, Formatting formatting) {
        boolean description = type == Type.DESCRIPTION;
        return new Entry(type, description ? text(object, TEXT) : null,
                description && flag(object, HOLD_SHIFT_FOR_DESCRIPTION), rgb, labelRgb, formatting,
                text(object, ICON), flag(object, SHOW_BAR), decimal(object.get(BAR_MAX)), color(text(object, BAR_COLOR)),
                flag(object, SPACER_AFTER), positive(object.get(MAX_CHARS)));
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
            entries.add(plain(Type.DAMAGE));
        }
        if (flag(object, SHOW_AMMO_CAPACITY)) {
            entries.add(plain(Type.AMMO_CAPACITY));
        }
        if (flag(object, SHOW_MAX_RANGE)) {
            entries.add(plain(Type.MAX_RANGE));
        }
        if (flag(object, SHOW_WHICH_AMMO_IT_USES)) {
            entries.add(plain(Type.AMMO_USES));
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENTS)) {
            entries.add(plain(Type.SUPPORTED_ATTACHMENTS));
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS)) {
            entries.add(plain(Type.SUPPORTED_TAG_GROUPS));
        }
        String description = text(object, DESCRIPTION);
        if (description != null && !description.isBlank()) {
            entries.add(new Entry(Type.DESCRIPTION, description, false, null, null, Formatting.NONE, null, false, null,
                    null, false, null));
        }
        return new GunTooltip(null, null, null, entries);
    }

    /**
     * @param type a line type
     * @return that line with no decoration at all
     */
    private static Entry plain(Type type) {
        return new Entry(type, null, false, null, null, Formatting.NONE, null, false, null, null, false, null);
    }

    /**
     * @param object an entry
     * @return whether the entry declares a line type at all
     */
    private static boolean hasType(JsonObject object) {
        return flag(object, SPACER) || flag(object, DAMAGE) || flag(object, SHOW_DAMAGE)
                || flag(object, SHOW_AMMO_CAPACITY) || flag(object, SHOW_MAX_RANGE)
                || flag(object, SHOW_WHICH_AMMO_IT_USES) || flag(object, SHOW_SUPPORTED_ATTACHMENTS)
                || flag(object, SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS) || flag(object, DESCRIPTION);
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
     * @param element an authored number, may be {@code null}
     * @return its value, or {@code null} when it is not a usable number
     */
    private static Double decimal(JsonElement element) {
        Double value = JsonValues.asDouble(element);
        return value == null || !Double.isFinite(value) || value <= 0.0 ? null : value;
    }

    /**
     * @param element an authored number, may be {@code null}
     * @return it as a positive whole number, or {@code null} when it is not one
     */
    private static Integer positive(JsonElement element) {
        Double value = decimal(element);
        if (value == null) {
            return null;
        }
        int whole = (int) Math.floor(value);
        return whole < 1 ? null : whole;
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
