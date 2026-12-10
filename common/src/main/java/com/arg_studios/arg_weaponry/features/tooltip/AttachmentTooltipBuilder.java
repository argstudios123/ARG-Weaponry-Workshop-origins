package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.WeaponModifierFeature;
import com.arg_studios.arg_weaponry.attachment.modifier.ModifierKey;
import com.arg_studios.arg_weaponry.attachment.modifier.WeaponModifiers;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Kind;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Names;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Plan;
import com.arg_studios.arg_weaponry.features.tooltip.GunTooltipBuilder.Row;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Turns one attachment's {@code tooltip} block into the rows the attachment tooltip draws.
 *
 * <p>Pure data, like {@link GunTooltipBuilder}: the plan says which rows appear, in which order, with which colours and which
 * values, and the client draws it. Nothing here knows a category, so a scope, a grip, a muzzle device and a stock a pack
 * invents tomorrow all read the same code.</p>
 *
 * <h2>Where the numbers come from</h2>
 * <p>Only from the attachment's own {@code weapon_modifiers} feature: the {@code show_*} keys decide <em>whether</em> a row
 * appears, never what it says. A row is skipped when its effective multiplier is exactly {@code 1.0}, because "+0% recoil" is
 * noise.</p>
 */
public final class AttachmentTooltipBuilder {

    /** The label of the attachment-type row. */
    public static final String TYPE_KEY = "tooltip.arg_weaponry.attachment.type";

    /** The label of the category row. */
    public static final String CATEGORY_KEY = "tooltip.arg_weaponry.attachment.category";

    /** The label of the zoom-levels row. */
    public static final String ZOOM_KEY = "tooltip.arg_weaponry.attachment.zoom";

    /** The header of the supported-weapons section. */
    public static final String WEAPONS_KEY = "tooltip.arg_weaponry.section.supported_weapons";

    /** The colour of an improvement. */
    public static final int GOOD_RGB = 0x55FF7F;

    /** The colour of a drawback. */
    public static final int BAD_RGB = 0xFF6B6B;

    /** The suffix of one zoom level. */
    public static final String ZOOM_SUFFIX = "x";

    /** The separator between two zoom levels. */
    public static final String ZOOM_SEPARATOR = " / ";

    /** The separator between two icon ids of the weapons grid. */
    public static final String ICON_SEPARATOR = ",";

    private AttachmentTooltipBuilder() {
    }

    /**
     * One weapon the attachment fits, as the tooltip needs it: its item id for the icon and the two compatibility lists.
     *
     * @param itemId        the weapon item id, e.g. {@code arg_pack:ak74m}
     * @param attachmentIds the attachment ids the weapon names explicitly, as written
     * @param groups        the attachment tag groups the weapon accepts
     */
    public record SupportedWeapon(String itemId, List<String> attachmentIds, List<String> groups) {

        public SupportedWeapon {
            attachmentIds = attachmentIds == null ? List.of() : List.copyOf(attachmentIds);
            groups = groups == null ? List.of() : List.copyOf(groups);
        }

        /**
         * Reads the two compatibility lists of a weapon definition.
         *
         * <p>Both spellings of the group list are read, because shipped packs use both and the question here is what the
         * weapon <em>accepts</em>, not which spelling its tooltip block uses.</p>
         *
         * @param itemId     the weapon item id
         * @param definition the weapon definition
         * @return the weapon as the grid needs it
         */
        public static SupportedWeapon of(String itemId, WeaponDefinition definition) {
            JsonObject document = definition == null ? null : definition.source();
            List<String> groups = new ArrayList<>(strings(document, "supported_attachment_tag_groups"));
            for (String legacy : strings(document, "supported_attachment_groups")) {
                if (!groups.contains(legacy)) {
                    groups.add(legacy);
                }
            }
            return new SupportedWeapon(itemId, strings(document, "supported_attachments"), groups);
        }
    }

    /**
     * @param definition   the attachment, may be {@code null}
     * @param shiftDown    whether the player is holding Shift
     * @param translations tells whether a translation key exists
     * @param names        resolves a display name
     * @param weapons      every registered weapon, so the grid can name the ones this attachment fits
     * @return the plan, or {@code null} when the attachment declares no tooltip block
     */
    public static Plan plan(AttachmentDefinition definition, boolean shiftDown, Predicate<String> translations,
                            Names names, List<SupportedWeapon> weapons) {
        AttachmentTooltip config = definition == null ? null : AttachmentTooltip.parse(definition.source());
        if (definition == null || config == null || config.isEmpty()) {
            return null;
        }
        Predicate<String> known = translations == null ? key -> true : translations;
        Names resolver = names == null ? Names.FALLBACK : names;
        WeaponModifiers modifiers = modifiers(definition);
        List<Double> zoomLevels = zoomLevels(definition);
        List<String> supported = supportedWeapons(definition, weapons);

        List<Row> rows = new ArrayList<>();
        List<Row> stats = new ArrayList<>();
        boolean holdsDescription = false;
        for (AttachmentTooltip.Entry entry : config.entries()) {
            switch (entry.type()) {
                case ATTACHMENT_TYPE -> addText(stats, known, TYPE_KEY, entryChain(entry.text(), resolver));
                case CATEGORY -> addText(stats, known, CATEGORY_KEY, entryChain(entry.text(), resolver));
                case ZOOM_LEVELS -> {
                    if (!zoomLevels.isEmpty() && known.test(ZOOM_KEY)) {
                        stats.add(stat(ZOOM_KEY, zoomText(zoomLevels), GunTooltipBuilder.LABEL_RGB,
                                GunTooltipBuilder.VALUE_RGB, entry));
                    }
                }
                case MODIFIER -> addModifier(stats, known, entry, modifiers);
                case SUPPORTED_WEAPONS -> {
                }
                case DESCRIPTION -> holdsDescription |= entry.holdShift();
            }
        }
        if (!stats.isEmpty()) {
            rows.add(divider());
            rows.addAll(stats);
        }
        boolean hasWeapons = !supported.isEmpty() && known.test(WEAPONS_KEY);
        if (hasWeapons) {
            rows.add(divider());
            rows.add(new Row(Kind.SECTION, WEAPONS_KEY, null, null, GunTooltipBuilder.SECTION_RGB,
                    GunTooltipBuilder.VALUE_RGB, -1, 0, 0));
            rows.add(new Row(Kind.WEAPONS, null, String.join(ICON_SEPARATOR, supported), null,
                    GunTooltipBuilder.VALUE_RGB, GunTooltipBuilder.VALUE_RGB, -1, 0, 0));
        }
        for (AttachmentTooltip.Entry entry : config.entries()) {
            if (entry.type() != AttachmentTooltip.Type.DESCRIPTION) {
                continue;
            }
            if (entry.text() == null || entry.text().isBlank()) {
                // Only a block that names no text at all is skipped: an untranslated key is shown as written, never hidden.
                continue;
            }
            if (entry.holdShift() && !shiftDown) {
                continue;
            }
            rows.add(divider());
            rows.add(new Row(Kind.DESCRIPTION, entry.text(), null, null, GunTooltipBuilder.DESCRIPTION_RGB,
                    GunTooltipBuilder.DESCRIPTION_RGB, -1, 0, wrapWidth(config, entry)));
        }
        if (!shiftDown && holdsDescription && known.test(GunTooltipBuilder.HOLD_SHIFT_KEY)) {
            rows.add(divider());
            rows.add(new Row(Kind.HINT, GunTooltipBuilder.HOLD_SHIFT_KEY, null, null, GunTooltipBuilder.HINT_RGB,
                    GunTooltipBuilder.HINT_RGB, -1, 0, 0));
        }

        GunTooltipBuilder.Header header = new GunTooltipBuilder.Header(blank(config.title()), config.titleRgb(),
                config.titleFormatting().bold(), config.titleFormatting().italic());
        GunTooltipBuilder.Tag tag = config.typeTag() == null ? null
                : new GunTooltipBuilder.Tag(config.typeTag(), config.typeTagRgb(), config.typeTagFormatting().bold(),
                        config.typeTagFormatting().italic(), config.typeTagUppercase());
        return new Plan(titleKey(definition), definition.name(), header, tag, null, packName(definition), rows, shiftDown);
    }

    /**
     * @param definition an attachment definition
     * @param weapons    every registered weapon
     * @return the item ids of the weapons that accept this attachment, in registration order
     */
    private static List<String> supportedWeapons(AttachmentDefinition definition, List<SupportedWeapon> weapons) {
        if (weapons == null || weapons.isEmpty()) {
            return List.of();
        }
        List<String> ids = new ArrayList<>();
        for (SupportedWeapon weapon : weapons) {
            if (weapon != null && fits(weapon, definition)) {
                ids.add(weapon.itemId());
            }
        }
        return ids.isEmpty() ? List.of() : List.copyOf(ids);
    }

    /**
     * Whether a weapon accepts an attachment, by attachment id or by tag group.
     *
     * <p>Packs write an id with or without its namespace, so both the qualified id and the bare path are compared. The group
     * test is the same rule the compatibility policy applies: a shared group is enough.</p>
     *
     * @param weapon     one weapon
     * @param definition the attachment
     * @return whether the weapon names it or shares one of its groups
     */
    public static boolean fits(SupportedWeapon weapon, AttachmentDefinition definition) {
        if (weapon == null || definition == null) {
            return false;
        }
        String qualified = definition.idString();
        String path = definition.id() == null ? null : definition.id().path();
        for (String written : weapon.attachmentIds()) {
            String writtenPath = written.indexOf(':') >= 0 ? written.substring(written.indexOf(':') + 1) : written;
            if (written.equals(qualified) || writtenPath.equals(path)) {
                return true;
            }
        }
        for (String group : definition.groups()) {
            if (weapon.groups().contains(group)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The modifier rows an attachment tooltip draws, and nothing else.
     *
     * <p>This is the one implementation of "which modifier rows does this attachment opt into": the tooltip's stat block
     * and the attachment screen's details panel both read it, so a row can never appear in one and be missing from the
     * other. A row exists only when the attachment's tooltip block enables its {@code show_*} key and its effective
     * multiplier is not exactly {@code 1.0}; its label key, signed percentage and colour are decided here, once.</p>
     *
     * @param definition   the attachment, may be {@code null}
     * @param translations tells whether a label translation exists; a row whose label the language lacks is omitted, as
     *                     the tooltip omits it. May be {@code null} to accept every label.
     * @return the rows, in the block's authored order, never {@code null}
     */
    public static List<Row> modifierRows(AttachmentDefinition definition, Predicate<String> translations) {
        AttachmentTooltip config = definition == null ? null : AttachmentTooltip.parse(definition.source());
        if (config == null || config.isEmpty()) {
            return List.of();
        }
        Predicate<String> known = translations == null ? key -> true : translations;
        WeaponModifiers modifiers = modifiers(definition);
        List<Row> rows = new ArrayList<>();
        for (AttachmentTooltip.Entry entry : config.entries()) {
            if (entry.type() == AttachmentTooltip.Type.MODIFIER) {
                addModifier(rows, known, entry, modifiers);
            }
        }
        return List.copyOf(rows);
    }

    /**
     * @param definition an attachment definition
     * @return the {@code weapon_modifiers} of the definition, folded
     */
    public static WeaponModifiers modifiers(AttachmentDefinition definition) {
        if (definition == null) {
            return WeaponModifiers.NONE;
        }
        WeaponModifiers modifiers = WeaponModifiers.NONE;
        for (AttachmentFeature feature : definition.features()) {
            if (feature instanceof WeaponModifierFeature modifier) {
                modifiers = modifiers.with(modifier);
            }
        }
        return modifiers;
    }

    /**
     * @param definition an attachment definition
     * @return the {@code zooming_levels} of its {@code scope_zooming} feature, in declared order; empty when it declares none
     */
    public static List<Double> zoomLevels(AttachmentDefinition definition) {
        if (definition == null) {
            return List.of();
        }
        for (AttachmentFeature feature : definition.features()) {
            if (feature instanceof AimingFeature aiming) {
                List<Double> levels = new ArrayList<>(aiming.zoomingLevels());
                if (!levels.isEmpty()) {
                    return List.copyOf(levels);
                }
            }
        }
        return List.of();
    }

    /**
     * @param levels the zoom levels, e.g. {@code [1, 4, 8]}
     * @return them as the row reads, e.g. {@code 1x / 4x / 8x}
     */
    public static String zoomText(List<Double> levels) {
        StringBuilder text = new StringBuilder();
        for (Double level : levels) {
            if (text.length() > 0) {
                text.append(ZOOM_SEPARATOR);
            }
            text.append(number(level)).append(ZOOM_SUFFIX);
        }
        return text.toString();
    }

    /**
     * @param multiplier an effective multiplier, e.g. {@code 0.9}
     * @return the change it makes, signed and in percent, e.g. {@code -10%}
     */
    public static String percent(double multiplier) {
        long change = Math.round((multiplier - 1.0) * 100.0);
        return (change > 0 ? "+" : "") + change + "%";
    }

    /**
     * @param multiplier an effective multiplier
     * @param key        the statistic it belongs to
     * @return whether the change is an improvement
     */
    public static boolean isImprovement(double multiplier, ModifierKey key) {
        return key.lowerIsBetter() ? multiplier < 1.0 : multiplier > 1.0;
    }

    private static void addModifier(List<Row> rows, Predicate<String> known, AttachmentTooltip.Entry entry,
                                    WeaponModifiers modifiers) {
        ModifierKey key = entry.modifier();
        if (key == null || !known.test(key.labelKey())) {
            return;
        }
        double value = modifiers.value(key);
        if (value == 1.0) {
            // Exactly neutral: the attachment changes nothing, so the row would only be noise.
            return;
        }
        int valueRgb = entry.rgb() != null ? entry.rgb()
                : isImprovement(value, key) ? GOOD_RGB : BAD_RGB;
        int labelRgb = entry.labelRgb() != null ? entry.labelRgb() : GunTooltipBuilder.LABEL_RGB;
        rows.add(new Row(Kind.STAT, key.labelKey(), null, percent(value), labelRgb, valueRgb, -1, 0, 0));
    }

    private static void addText(List<Row> rows, Predicate<String> known, String labelKey, String value) {
        if (value == null || value.isBlank() || !known.test(labelKey)) {
            return;
        }
        rows.add(new Row(Kind.STAT, labelKey, null, value, GunTooltipBuilder.LABEL_RGB, GunTooltipBuilder.VALUE_RGB,
                -1, 0, 0));
    }

    private static Row stat(String labelKey, String value, int labelRgb, int valueRgb,
                            AttachmentTooltip.Entry entry) {
        return new Row(Kind.STAT, labelKey, null, value, entry.labelRgb() == null ? labelRgb : entry.labelRgb(),
                entry.rgb() == null ? valueRgb : entry.rgb(), -1, 0, 0);
    }

    private static Row divider() {
        return new Row(Kind.DIVIDER, null, null, null, GunTooltipBuilder.TRACK_RGB, GunTooltipBuilder.TRACK_RGB, -1,
                GunTooltipBuilder.TRACK_RGB, 0);
    }

    /**
     * @param config the parsed block
     * @param entry  a description entry
     * @return its wrap width: the entry's own, else the block's, else the documented default
     */
    private static int wrapWidth(AttachmentTooltip config, AttachmentTooltip.Entry entry) {
        if (entry.maxChars() != null) {
            return entry.maxChars();
        }
        return config.defaultMaxChars() == null ? GunTooltipBuilder.DEFAULT_MAX_CHARS : config.defaultMaxChars();
    }

    /**
     * @param key      an authored lang key
     * @param resolver resolves a display name
     * @return the translation, or the key as written when the pack declares no line for it
     */
    private static String entryChain(String key, Names resolver) {
        if (key == null) {
            return null;
        }
        String resolved = resolver.resolve(key, null);
        return resolved == null || resolved.isBlank() || resolved.equals(key) ? key : resolved;
    }

    /**
     * @param definition an attachment definition
     * @return the item name key of that attachment
     */
    private static String titleKey(AttachmentDefinition definition) {
        String id = definition.idString();
        if (id != null && id.indexOf(':') > 0) {
            return "item." + id.replace(':', '.');
        }
        return "item.arg_pack." + (definition.id() == null ? "attachment" : definition.id().path());
    }

    /**
     * @param definition an attachment definition
     * @return the pack name for the header; the client replaces it with the pack's own {@code pack_name}
     */
    private static String packName(AttachmentDefinition definition) {
        String namespace = definition.id() == null ? null : definition.id().namespace();
        String humanised = com.arg_studios.arg_weaponry.item.ItemDisplayName.humanize(namespace == null ? "" : namespace);
        return humanised.isBlank() ? namespace : humanised;
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * @param value a number
     * @return it without a pointless decimal part
     */
    private static String number(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /**
     * @param document a weapon document, may be {@code null}
     * @param key      the array property to read
     * @return its string entries, in authored order
     */
    private static List<String> strings(JsonObject document, String key) {
        JsonElement element = document == null ? null : document.get(key);
        if (element == null || !element.isJsonArray()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (JsonElement child : (JsonArray) element.getAsJsonArray()) {
            if (child.isJsonPrimitive() && child.getAsJsonPrimitive().isString()) {
                String value = child.getAsString().trim();
                if (!value.isEmpty()) {
                    values.add(value);
                }
            }
        }
        return values;
    }
}
