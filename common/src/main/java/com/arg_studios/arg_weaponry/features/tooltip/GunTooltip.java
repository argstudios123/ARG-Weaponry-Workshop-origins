package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The optional {@code tooltip} block of one gun definition.
 *
 * <p>Authored as an array - one object per configured line - or, for older packs, as the object form that came before it.
 * The drawing itself is fixed by the feature (see {@link GunTooltipBuilder}); a pack only chooses which parts appear and may
 * override a colour, a bar or the wrap width:</p>
 * <pre>
 * "tooltip": [
 *   { "type_tag": "arg_pack:ak74m.type.assault_rifle", "max_characters_per_line": 40 },
 *   { "damage": true, "bar_max": 20 },
 *   { "show_ammo_capacity": true },
 *   { "description": true, "text": "arg_pack:ak74m.tooltip.desc" }
 * ]
 * </pre>
 *
 * <p>Keys: {@code damage} (also {@code show_damage}), {@code show_ammo_capacity}, {@code show_max_range},
 * {@code show_which_ammo_it_uses}, {@code show_supported_attachments}, {@code show_supported_attachment_tag_groups} and
 * {@code description}. Overrides: {@code color}, {@code label_color}, {@code bar_color}, {@code bar_max},
 * {@code show_bar}, {@code max_characters_per_line}. Nothing here is required: an absent key keeps the documented default.</p>
 *
 * @param title          the translation key that replaces the item name in the header, or {@code null}
 * @param titleRgb       the colour of the header title
 * @param titleFormatting the style of the header title
 * @param typeTag        the translation key of the header's type tag, or {@code null}
 * @param typeTagRgb     the colour of the type tag
 * @param typeTagFormatting the style of the type tag
 * @param typeTagUppercase whether the type tag is drawn in upper case
 * @param defaultMaxChars the wrap width descriptions inherit, or {@code null} for the default
 * @param entries        the configured entries, in authored order
 */
public record GunTooltip(String title, int titleRgb, Formatting titleFormatting, String typeTag, int typeTagRgb,
                         Formatting typeTagFormatting, boolean typeTagUppercase, Integer defaultMaxChars,
                         List<Entry> entries) {

    /** The colour of a title that declares none: white. */
    public static final int DEFAULT_TITLE_RGB = 0xFFFFFF;

    /** The colour of a type tag that declares none: the accent purple. */
    public static final int DEFAULT_TYPE_TAG_RGB = 0xA070FF;

    /** The top-level property of a weapon document this class reads. */
    public static final String PROPERTY = "tooltip";

    /** The header's type tag, e.g. {@code assault rifle}. */
    public static final String TYPE_TAG = "type_tag";

    /** The translation key that replaces the item name in the header. */
    public static final String TITLE = "title";

    /** The colour of the header title. */
    public static final String TITLE_COLOR = "title_color";

    /** The style of the header title, e.g. {@code ["bold"]}. */
    public static final String TITLE_FORMATTING = "title_formatting";

    /** The colour of the type tag. */
    public static final String TYPE_TAG_COLOR = "type_tag_color";

    /** The style of the type tag, e.g. {@code ["none"]}. */
    public static final String TYPE_TAG_FORMATTING = "type_tag_formatting";

    /** Whether the type tag is drawn in upper case; false unless declared. */
    public static final String TYPE_TAG_UPPERCASE = "type_tag_uppercase";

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

    /** The attachment section key. */
    public static final String SHOW_SUPPORTED_ATTACHMENTS = "show_supported_attachments";

    /** The tag-group section key, shown in the Shift details. */
    public static final String SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS = "show_supported_attachment_tag_groups";

    /** The description key. */
    public static final String DESCRIPTION = "description";

    /** The translation key of a description line. */
    public static final String TEXT = "text";

    /** Whether a description is only shown while Shift is held. */
    public static final String HOLD_SHIFT_FOR_DESCRIPTION = "hold_shift_for_description";

    /** The value colour of one entry. */
    public static final String COLOR = "color";

    /** The label colour of one entry. */
    public static final String LABEL_COLOR = "label_color";

    /** The colour of one entry's bar. */
    public static final String BAR_COLOR = "bar_color";

    /** What a full bar of one entry represents. */
    public static final String BAR_MAX = "bar_max";

    /** Whether one entry draws its bar; {@code false} turns it off. */
    public static final String SHOW_BAR = "show_bar";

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

    /** What one entry configures. */
    public enum Type {
        /** The weapon's damage. */
        DAMAGE,
        /** Its magazine capacity. */
        AMMO_CAPACITY,
        /** Its maximum range. */
        MAX_RANGE,
        /** The ammunition it accepts. */
        AMMO_USES,
        /** The attachments it supports. */
        SUPPORTED_ATTACHMENTS,
        /** The attachment tag groups it supports, shown in the Shift details. */
        SUPPORTED_TAG_GROUPS,
        /** A description. */
        DESCRIPTION
    }

    /**
     * One configured entry.
     *
     * @param type       what the entry configures
     * @param text       the translation key of a description, {@code null} otherwise
     * @param holdShift  whether a description is only shown while Shift is held
     * @param rgb        the value colour override, or {@code null}
     * @param labelRgb   the label colour override, or {@code null}
     * @param barColor   the bar colour override, or {@code null}
     * @param barMax     what a full bar represents, or {@code null} for the type's default
     * @param showBar    {@code false} to draw no bar, {@code null} to use the type's default
     * @param maxChars   the wrap width of a description, or {@code null}
     */
    public record Entry(Type type, String text, boolean holdShift, Integer rgb, Integer labelRgb, Integer barColor,
                        Double barMax, Boolean showBar, Integer maxChars) {
    }

    public GunTooltip {
        entries = entries == null ? List.of() : List.copyOf(entries);
        titleFormatting = titleFormatting == null ? Formatting.BOLD : titleFormatting;
        typeTagFormatting = typeTagFormatting == null ? Formatting.NONE : typeTagFormatting;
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

    /** @return whether this block configures nothing, i.e. the tooltip is the vanilla one. */
    public boolean isEmpty() {
        return entries.isEmpty() && typeTag == null && title == null;
    }

    /**
     * @param array the authored array
     * @return the parsed block
     */
    private static GunTooltip parseArray(JsonArray array) {
        List<Entry> entries = new ArrayList<>();
        Settings settings = new Settings();
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            if (hasType(entry)) {
                entries.add(entry(entry));
            } else {
                // A settings entry: it configures the header and the defaults, never a line. A block may declare several
                // of them, and they are merged in the authored order, so the later one wins where both set a key.
                settings.apply(entry);
            }
        }
        return settings.build(entries);
    }

    /**
     * @param object the authored entry
     * @return the configured entry
     */
    private static Entry entry(JsonObject object) {
        Integer rgb = color(text(object, COLOR));
        Integer labelRgb = color(text(object, LABEL_COLOR));
        Integer barColor = color(text(object, BAR_COLOR));
        Double barMax = decimal(object.get(BAR_MAX));
        Boolean showBar = JsonValues.isBoolean(object.get(SHOW_BAR)) ? object.get(SHOW_BAR).getAsBoolean() : null;
        Integer maxChars = positive(object.get(MAX_CHARS));
        if (flag(object, DAMAGE) || flag(object, SHOW_DAMAGE)) {
            return new Entry(Type.DAMAGE, null, false, rgb, labelRgb, barColor, barMax, showBar, maxChars);
        }
        if (flag(object, SHOW_AMMO_CAPACITY)) {
            return new Entry(Type.AMMO_CAPACITY, null, false, rgb, labelRgb, barColor, barMax, showBar, maxChars);
        }
        if (flag(object, SHOW_MAX_RANGE)) {
            return new Entry(Type.MAX_RANGE, null, false, rgb, labelRgb, barColor, barMax, showBar, maxChars);
        }
        if (flag(object, SHOW_WHICH_AMMO_IT_USES)) {
            return new Entry(Type.AMMO_USES, null, false, rgb, labelRgb, barColor, barMax, showBar, maxChars);
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENTS)) {
            return new Entry(Type.SUPPORTED_ATTACHMENTS, null, false, rgb, labelRgb, barColor, barMax, showBar,
                    maxChars);
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS)) {
            return new Entry(Type.SUPPORTED_TAG_GROUPS, null, false, rgb, labelRgb, barColor, barMax, showBar,
                    maxChars);
        }
        return new Entry(Type.DESCRIPTION, text(object, TEXT), flag(object, HOLD_SHIFT_FOR_DESCRIPTION), rgb, labelRgb,
                barColor, barMax, showBar, maxChars);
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
            entries.add(new Entry(Type.DAMAGE, null, false, null, null, null, null, null, null));
        }
        if (flag(object, SHOW_AMMO_CAPACITY)) {
            entries.add(new Entry(Type.AMMO_CAPACITY, null, false, null, null, null, null, null, null));
        }
        if (flag(object, SHOW_MAX_RANGE)) {
            entries.add(new Entry(Type.MAX_RANGE, null, false, null, null, null, null, null, null));
        }
        if (flag(object, SHOW_WHICH_AMMO_IT_USES)) {
            entries.add(new Entry(Type.AMMO_USES, null, false, null, null, null, null, null, null));
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENTS)) {
            entries.add(new Entry(Type.SUPPORTED_ATTACHMENTS, null, false, null, null, null, null, null, null));
        }
        if (flag(object, SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS)) {
            entries.add(new Entry(Type.SUPPORTED_TAG_GROUPS, null, false, null, null, null, null, null, null));
        }
        String description = text(object, DESCRIPTION);
        if (description != null && !description.isBlank()) {
            entries.add(new Entry(Type.DESCRIPTION, description, false, null, null, null, null, null, null));
        }
        Settings settings = new Settings();
        settings.apply(object);
        return settings.build(entries);
    }

    /**
     * @param object an entry
     * @return whether the entry configures a line at all
     */
    private static boolean hasType(JsonObject object) {
        return flag(object, DAMAGE) || flag(object, SHOW_DAMAGE) || flag(object, SHOW_AMMO_CAPACITY)
                || flag(object, SHOW_MAX_RANGE) || flag(object, SHOW_WHICH_AMMO_IT_USES)
                || flag(object, SHOW_SUPPORTED_ATTACHMENTS) || flag(object, SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS)
                || flag(object, DESCRIPTION);
    }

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
     * @return its RGB value, or {@code null} when it cannot be read; the attachment tooltip reuses this so both blocks accept
     *         exactly the same spellings
     */
    public static Integer parseColor(String raw) {
        return color(raw);
    }

    /**
     * @param raw an authored colour, may be {@code null}
     * @return its RGB value, {@code 0xAAAAAA} with one warning when it cannot be read, or {@code null}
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
            Constants.LOG.warn("[ARG] The tooltip colour '{}' is not '#RRGGBB' or a vanilla colour name; the default is "
                    + "used", raw);
        }
        return null;
    }

    /**
     * The style of one header line.
     *
     * <p>Authored as an array of names - {@code ["bold"]}, {@code ["italic"]}, {@code ["bold_italic"]}, {@code ["none"]} -
     * so a pack never has to know the game's own style names, and case does not matter. {@code bolt_itatic} is accepted as the
     * common misspelling of {@code bold_italic}.</p>
     *
     * @param bold   whether the text is bold
     * @param italic whether the text is italic
     */
    public record Formatting(boolean bold, boolean italic) {

        /** Plain text. */
        public static final Formatting NONE = new Formatting(false, false);

        /** Bold text, the default of the title. */
        public static final Formatting BOLD = new Formatting(true, false);

        /** Italic text. */
        public static final Formatting ITALIC = new Formatting(false, true);

        /** Bold and italic text. */
        public static final Formatting BOLD_ITALIC = new Formatting(true, true);

        /**
         * @param element an authored value, may be {@code null}
         * @return the declared style, or {@code null} when the key is absent or names nothing readable
         */
        public static Formatting parse(JsonElement element) {
            if (element == null || element.isJsonNull()) {
                return null;
            }
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                return token(element.getAsString());
            }
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
                return element.getAsBoolean() ? BOLD : NONE;
            }
            if (!element.isJsonArray()) {
                return null;
            }
            boolean bold = false;
            boolean italic = false;
            boolean recognized = false;
            for (JsonElement child : element.getAsJsonArray()) {
                Formatting style = child.isJsonPrimitive() && child.getAsJsonPrimitive().isString()
                        ? token(child.getAsString()) : null;
                if (style != null) {
                    bold |= style.bold();
                    italic |= style.italic();
                    recognized = true;
                }
            }
            return recognized ? new Formatting(bold, italic) : null;
        }

        /**
         * @param raw one authored style name
         * @return the style, or {@code null} when the name is unknown
         */
        private static Formatting token(String raw) {
            if (raw == null) {
                return null;
            }
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "none", "plain", "normal" -> NONE;
                case "bold" -> BOLD;
                case "italic" -> ITALIC;
                case "bold_italic", "bold-italic", "bolditalic", "bolt_itatic", "bolt_italic", "bold_itatic" ->
                        BOLD_ITALIC;
                default -> {
                    if (REPORTED.add("format:" + raw)) {
                        Constants.LOG.warn("[ARG] The tooltip formatting '{}' is not 'none', 'bold', 'italic' or "
                                + "'bold_italic'; it is ignored", raw);
                    }
                    yield null;
                }
            };
        }

        /**
         * @return whether this style needs anything drawn differently from plain text
         */
        public boolean isPlain() {
            return !bold && !italic;
        }
    }

    /**
     * The settings entries of one block, merged in the authored order so a later entry wins where two set the same key.
     *
     * <p>A block may declare several of them - the shipped AK-74M has one for the title keys and one for the type tag keys -
     * and none of them draws a line.</p>
     */
    private static final class Settings {

        private String title;
        private Integer titleRgb;
        private Formatting titleFormatting;
        private String typeTag;
        private Integer typeTagRgb;
        private Formatting typeTagFormatting;
        private boolean typeTagUppercase;
        private Integer maxChars;

        /**
         * @param entry one settings entry
         */
        void apply(JsonObject entry) {
            String declaredTitle = text(entry, TITLE);
            if (declaredTitle != null && !declaredTitle.isBlank()) {
                title = declaredTitle;
            }
            String declaredTag = text(entry, TYPE_TAG);
            if (declaredTag != null && !declaredTag.isBlank()) {
                typeTag = declaredTag;
            }
            Integer width = positive(entry.get(MAX_CHARS));
            if (width != null) {
                maxChars = width;
            }
            Integer titleColor = color(text(entry, TITLE_COLOR));
            if (titleColor != null) {
                titleRgb = titleColor;
            }
            Formatting titleStyle = Formatting.parse(entry.get(TITLE_FORMATTING));
            if (titleStyle != null) {
                titleFormatting = titleStyle;
            }
            Integer tagColor = color(text(entry, TYPE_TAG_COLOR));
            if (tagColor != null) {
                typeTagRgb = tagColor;
            }
            Formatting tagStyle = Formatting.parse(entry.get(TYPE_TAG_FORMATTING));
            if (tagStyle != null) {
                typeTagFormatting = tagStyle;
            }
            if (JsonValues.isBoolean(entry.get(TYPE_TAG_UPPERCASE))) {
                typeTagUppercase = entry.get(TYPE_TAG_UPPERCASE).getAsBoolean();
            }
        }

        /**
         * @param entries the configured lines, in authored order
         * @return the parsed block
         */
        GunTooltip build(List<Entry> entries) {
            return new GunTooltip(title, titleRgb == null ? DEFAULT_TITLE_RGB : titleRgb,
                    titleFormatting == null ? Formatting.BOLD : titleFormatting, typeTag,
                    typeTagRgb == null ? DEFAULT_TYPE_TAG_RGB : typeTagRgb,
                    typeTagFormatting == null ? Formatting.NONE : typeTagFormatting, typeTagUppercase, maxChars,
                    entries);
        }
    }
}
