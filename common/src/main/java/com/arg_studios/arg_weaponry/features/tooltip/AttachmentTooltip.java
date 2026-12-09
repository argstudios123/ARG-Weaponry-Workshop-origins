package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.attachment.modifier.ModifierKey;
import com.arg_studios.arg_weaponry.json.JsonValues;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The optional {@code tooltip} block of one attachment definition.
 *
 * <p>Same shape and same rules as a gun's block: an array of objects, where an object without any enabled line key is a
 * settings object (several are merged in order, later wins) and everything else contributes lines in the order it is written.
 * Nothing is opt-out: a key that is missing, {@code false} or commented out draws nothing, while any non-false value - {@code
 * true} or a number such as {@code 0.92} - switches its line on. The numbers a tooltip shows always come from the
 * {@code weapon_modifiers} feature, never from the {@code show_*} value.</p>
 *
 * <p>Nothing here knows a category: a scope, a grip, a muzzle device or a stock a pack invents tomorrow reads the same keys.
 * Which modifier keys exist is {@link ModifierKey}'s business.</p>
 *
 * @param title          the translation key that replaces the item name, or {@code null}
 * @param titleRgb       the colour of the title
 * @param titleFormatting the style of the title
 * @param typeTag        the translation key of the type tag, or {@code null}
 * @param typeTagRgb     the colour of the tag
 * @param typeTagFormatting the style of the tag
 * @param typeTagUppercase whether the tag is drawn in upper case
 * @param defaultMaxChars the wrap width descriptions inherit, or {@code null}
 * @param entries        the configured lines, in authored order
 */
public record AttachmentTooltip(String title, int titleRgb, GunTooltip.Formatting titleFormatting, String typeTag,
                                int typeTagRgb, GunTooltip.Formatting typeTagFormatting, boolean typeTagUppercase,
                                Integer defaultMaxChars, List<Entry> entries) {

    /** The top-level property of an attachment document this class reads. */
    public static final String PROPERTY = "tooltip";

    /** The line naming the attachment type. */
    public static final String ATTACHMENT_TYPE = "attachment_type";

    /** The line naming the attachment category. */
    public static final String CATEGORY = "category";

    /** The line listing the zoom levels of an optic. */
    public static final String SHOW_ZOOM_LEVELS = "show_zoom_levels";

    /** The line listing the supported weapons. */
    public static final String SHOW_SUPPORTED_WEAPONS = "show_supported_weapons";

    /** The alias that shows both recoil rows at once. */
    public static final String SHOW_RECOIL_VALUE = "show_recoil_value";

    /** The alias that shows the aim-speed row. */
    public static final String SHOW_AIM_SPEED = "show_aim_speed";

    /** What one line is. */
    public enum Type {
        /** The attachment type. */
        ATTACHMENT_TYPE,
        /** The attachment category. */
        CATEGORY,
        /** The zoom levels of an optic. */
        ZOOM_LEVELS,
        /** One modifier row. */
        MODIFIER,
        /** The supported-weapons section. */
        SUPPORTED_WEAPONS,
        /** A description. */
        DESCRIPTION
    }

    /**
     * One configured line.
     *
     * @param type      what the line is
     * @param modifier  the statistic of a modifier row, {@code null} otherwise
     * @param text      the authored text of a type, category or description line, or {@code null}
     * @param holdShift whether a description is only shown while Shift is held
     * @param rgb       the value colour override, or {@code null}
     * @param labelRgb  the label colour override, or {@code null}
     * @param maxChars  the wrap width of a description, or {@code null}
     */
    public record Entry(Type type, ModifierKey modifier, String text, boolean holdShift, Integer rgb, Integer labelRgb,
                        Integer maxChars) {
    }

    public AttachmentTooltip {
        entries = entries == null ? List.of() : List.copyOf(entries);
        titleFormatting = titleFormatting == null ? GunTooltip.Formatting.BOLD : titleFormatting;
        typeTagFormatting = typeTagFormatting == null ? GunTooltip.Formatting.NONE : typeTagFormatting;
        titleRgb = titleRgb == 0 ? GunTooltip.DEFAULT_TITLE_RGB : titleRgb;
        typeTagRgb = typeTagRgb == 0 ? GunTooltip.DEFAULT_TYPE_TAG_RGB : typeTagRgb;
    }

    /** @return whether this block configures nothing, i.e. the tooltip is the vanilla one. */
    public boolean isEmpty() {
        return entries.isEmpty() && typeTag == null && title == null;
    }

    /**
     * @param document an attachment document, may be {@code null}
     * @return the declared block, or {@code null} when the document declares none
     */
    public static AttachmentTooltip parse(JsonObject document) {
        if (document == null) {
            return null;
        }
        JsonElement element = document.get(PROPERTY);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        List<Entry> entries = new ArrayList<>();
        Settings settings = new Settings();
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (!child.isJsonObject()) {
                    continue;
                }
                JsonObject object = child.getAsJsonObject();
                if (lines(object, entries)) {
                    settings.notUsed();
                } else {
                    settings.apply(object);
                }
            }
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (!lines(object, entries)) {
                settings.apply(object);
            }
        } else {
            return null;
        }
        return settings.build(entries);
    }

    /**
     * Reads every enabled line of one object.
     *
     * @param object  the authored object
     * @param entries receives the lines, in a stable order
     * @return whether the object declared at least one enabled line
     */
    private static boolean lines(JsonObject object, List<Entry> entries) {
        boolean found = false;
        if (enabled(object, ATTACHMENT_TYPE)) {
            entries.add(new Entry(Type.ATTACHMENT_TYPE, null, text(object, ATTACHMENT_TYPE), false, null, null, null));
            found = true;
        }
        if (enabled(object, CATEGORY)) {
            entries.add(new Entry(Type.CATEGORY, null, text(object, CATEGORY), false, null, null, null));
            found = true;
        }
        if (enabled(object, SHOW_ZOOM_LEVELS)) {
            entries.add(new Entry(Type.ZOOM_LEVELS, null, null, false, null, null, null));
            found = true;
        }
        if (enabled(object, SHOW_RECOIL_VALUE)) {
            entries.add(modifier(ModifierKey.RECOIL, object));
            entries.add(modifier(ModifierKey.HORIZONTAL_RECOIL, object));
            found = true;
        }
        if (enabled(object, SHOW_AIM_SPEED)) {
            entries.add(modifier(ModifierKey.AIM_SPEED, object));
            found = true;
        }
        for (ModifierKey key : ModifierKey.ALL) {
            if (enabled(object, "show_" + key.key())) {
                entries.add(modifier(key, object));
                found = true;
            }
        }
        if (enabled(object, SHOW_SUPPORTED_WEAPONS)) {
            entries.add(new Entry(Type.SUPPORTED_WEAPONS, null, null, false, null, null, null));
            found = true;
        }
        if (enabled(object, GunTooltip.DESCRIPTION)) {
            entries.add(new Entry(Type.DESCRIPTION, null, text(object, GunTooltip.TEXT),
                    flag(object, GunTooltip.HOLD_SHIFT_FOR_DESCRIPTION), null, null, null));
            found = true;
        }
        return found;
    }

    private static Entry modifier(ModifierKey key, JsonObject object) {
        return new Entry(Type.MODIFIER, key, null, false, GunTooltip.parseColor(text(object, GunTooltip.COLOR)),
                GunTooltip.parseColor(text(object, GunTooltip.LABEL_COLOR)), null);
    }

    /**
     * @param object an authored object
     * @param key    a line key
     * @return whether the key switches its line on: anything that is not absent, comment-only or {@code false}
     */
    private static boolean enabled(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return false;
        }
        if (JsonValues.isBoolean(element)) {
            return element.getAsBoolean();
        }
        return JsonValues.isString(element) || JsonValues.isNumber(element);
    }

    private static boolean flag(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return JsonValues.isBoolean(element) && element.getAsBoolean();
    }

    private static String text(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return JsonValues.isString(element) ? element.getAsString().trim() : null;
    }

    /** The settings entries of one block, merged in order so a later entry wins. */
    private static final class Settings {

        private String title;
        private Integer titleRgb;
        private GunTooltip.Formatting titleFormatting;
        private String typeTag;
        private Integer typeTagRgb;
        private GunTooltip.Formatting typeTagFormatting;
        private boolean typeTagUppercase;
        private Integer maxChars;

        void notUsed() {
            // A line object never contributes settings; kept as an explicit no-op for the reader.
        }

        void apply(JsonObject entry) {
            String declaredTitle = text(entry, GunTooltip.TITLE);
            if (declaredTitle != null && !declaredTitle.isBlank()) {
                title = declaredTitle;
            }
            String declaredTag = text(entry, GunTooltip.TYPE_TAG);
            if (declaredTag != null && !declaredTag.isBlank()) {
                typeTag = declaredTag;
            }
            Integer width = JsonValues.asInt(entry.get(GunTooltip.MAX_CHARS));
            if (width != null && width > 0) {
                maxChars = width;
            }
            Integer titleColor = GunTooltip.parseColor(text(entry, GunTooltip.TITLE_COLOR));
            if (titleColor != null) {
                titleRgb = titleColor;
            }
            GunTooltip.Formatting titleStyle = GunTooltip.Formatting.parse(entry.get(GunTooltip.TITLE_FORMATTING));
            if (titleStyle != null) {
                titleFormatting = titleStyle;
            }
            Integer tagColor = GunTooltip.parseColor(text(entry, GunTooltip.TYPE_TAG_COLOR));
            if (tagColor != null) {
                typeTagRgb = tagColor;
            }
            GunTooltip.Formatting tagStyle = GunTooltip.Formatting.parse(entry.get(GunTooltip.TYPE_TAG_FORMATTING));
            if (tagStyle != null) {
                typeTagFormatting = tagStyle;
            }
            if (JsonValues.isBoolean(entry.get(GunTooltip.TYPE_TAG_UPPERCASE))) {
                typeTagUppercase = entry.get(GunTooltip.TYPE_TAG_UPPERCASE).getAsBoolean();
            }
        }

        AttachmentTooltip build(List<Entry> entries) {
            return new AttachmentTooltip(title, titleRgb == null ? GunTooltip.DEFAULT_TITLE_RGB : titleRgb,
                    titleFormatting == null ? GunTooltip.Formatting.BOLD : titleFormatting, typeTag,
                    typeTagRgb == null ? GunTooltip.DEFAULT_TYPE_TAG_RGB : typeTagRgb,
                    typeTagFormatting == null ? GunTooltip.Formatting.NONE : typeTagFormatting, typeTagUppercase, maxChars,
                    entries);
        }
    }
}
