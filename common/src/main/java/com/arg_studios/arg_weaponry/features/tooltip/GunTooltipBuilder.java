package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionEntries;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionRegistry;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Turns one gun's {@code tooltip} entries into the rows the gun tooltip draws.
 *
 * <p>The plan is pure data: what is shown, in which order, with which colours and how full each bar is. The client draws
 * it, so a test can assert the whole layout without a game. The look itself is fixed here - flat, one row per stat, label
 * left and value in a column - and a pack only chooses which rows appear and may override a colour, a bar or a wrap width.</p>
 */
public final class GunTooltipBuilder {

    /** How many attachment lines are shown without holding Shift. */
    public static final int VISIBLE_ATTACHMENTS = 3;

    /** The wrap width a description uses when nothing declares one. */
    public static final int DEFAULT_MAX_CHARS = 40;

    /** The bar maximum of the damage row. */
    public static final double DAMAGE_BAR_MAX = 20.0;

    /** The bar maximum of the magazine row. */
    public static final double AMMO_BAR_MAX = 100.0;

    /** The bar maximum of the range row. */
    public static final double RANGE_BAR_MAX = 300.0;

    /** The label colour: white. */
    public static final int LABEL_RGB = 0xFFFFFF;

    /** The value colour. */
    public static final int VALUE_RGB = 0xC9B0FF;

    /** The bar track colour. */
    public static final int TRACK_RGB = 0x3A2A55;

    /** The damage bar colour. */
    public static final int DAMAGE_BAR_RGB = 0xFF6B6B;

    /** The magazine bar colour. */
    public static final int AMMO_BAR_RGB = 0xFFD24A;

    /** The range bar colour. */
    public static final int RANGE_BAR_RGB = 0x55E0FF;

    /** The description colour. */
    public static final int DESCRIPTION_RGB = 0x7E7396;

    /** The section header colour. */
    public static final int SECTION_RGB = 0xA070FF;

    /** The hint colour. */
    public static final int HINT_RGB = 0x5E5478;

    /** Label of the damage row, e.g. {@code Damage:}. */
    public static final String DAMAGE_KEY = "tooltip.arg_weaponry.damage";

    /** Label of the magazine row. */
    public static final String AMMO_KEY = "tooltip.arg_weaponry.ammo";

    /** Value of the magazine row of a weapon that needs no ammunition. */
    public static final String AMMO_UNLIMITED_KEY = "tooltip.arg_weaponry.ammo.unlimited";

    /** Label of the range row. */
    public static final String RANGE_KEY = "tooltip.arg_weaponry.range";

    /** Label of the ammunition row. */
    public static final String AMMO_USES_KEY = "tooltip.arg_weaponry.ammo_uses";

    /** The attachments section header. */
    public static final String ATTACHMENTS_KEY = "tooltip.arg_weaponry.section.attachments";

    /** The tag groups section header. */
    public static final String GROUPS_KEY = "tooltip.arg_weaponry.section.groups";

    /** The line shown below the body while details are hidden. */
    public static final String HOLD_SHIFT_KEY = "tooltip.arg_weaponry.hold_shift";

    /** The suffix of the range value. */
    public static final String RANGE_UNIT = "m";

    private GunTooltipBuilder() {
    }

    /**
     * Resolves a display name. Implemented on the client with the game's language file, and by {@link #FALLBACK} everywhere
     * else, which keeps this class free of game types so a headless test can plan a tooltip.
     */
    @FunctionalInterface
    public interface Names {

        /** Uses the declared name when a key has no translation. */
        Names FALLBACK = (key, fallback) -> fallback == null || fallback.isBlank() ? key : fallback;

        /**
         * @param key      a translation key
         * @param fallback the declared name, or {@code null}
         * @return the display name
         */
        String resolve(String key, String fallback);
    }

    /** What one row is. */
    public enum Kind {
        /** A 1px divider. */
        DIVIDER,
        /** A label, a value and an optional bar. */
        STAT,
        /** A small section header. */
        SECTION,
        /** One line of a section, e.g. an attachment display name. */
        ITEM,
        /** One wrapped line of the description. */
        DESCRIPTION,
        /** The Shift hint. */
        HINT
    }

    /**
     * One row of the tooltip body.
     *
     * @param kind      what the row is
     * @param key       a translation key, or {@code null}
     * @param text      literal text, or {@code null}
     * @param value     the value of a stat row, or {@code null}
     * @param labelRgb  the label colour
     * @param valueRgb  the value colour
     * @param barFilled how many segments of the bar are filled, or {@code -1} for no bar
     * @param barColor  the colour of the filled segments
     * @param maxChars  the wrap width of a description, or {@code 0}
     */
    public record Row(Kind kind, String key, String text, String value, int labelRgb, int valueRgb, int barFilled,
                      int barColor, int maxChars) {
    }

    /**
     * The whole tooltip of one gun.
     *
     * @param titleKey      the translation key of the gun's name
     * @param titleFallback the declared name, used when the key is untranslated
     * @param typeTagKey    the translation key of the type tag, or {@code null}
     * @param packNameKey   the translation key of the pack name, or {@code null}
     * @param packName      the pack id, used when the key is untranslated
     * @param rows          the body rows, in display order
     */
    public record Plan(String titleKey, String titleFallback, String typeTagKey, String packNameKey, String packName,
                       List<Row> rows) {

        public Plan {
            rows = rows == null ? List.of() : List.copyOf(rows);
        }
    }

    /**
     * @param definition the weapon, may be {@code null}
     * @param shiftDown  whether the player is holding Shift
     * @param translations tells whether a translation key exists
     * @return the plan, or {@code null} when the weapon declares no tooltip block
     */
    public static Plan plan(WeaponDefinition definition, boolean shiftDown, Predicate<String> translations) {
        return plan(definition, shiftDown, translations, Names.FALLBACK);
    }

    /**
     * @param definition   the weapon, may be {@code null}
     * @param shiftDown    whether the player is holding Shift
     * @param translations tells whether a translation key exists
     * @param names        resolves every display name
     * @return the plan, or {@code null} when the weapon declares no tooltip block
     */
    public static Plan plan(WeaponDefinition definition, boolean shiftDown, Predicate<String> translations,
                            Names names) {
        Names resolver = names == null ? Names.FALLBACK : names;
        GunTooltip config = GunTooltip.of(definition);
        if (definition == null || config == null || config.isEmpty()) {
            return null;
        }
        Predicate<String> known = translations == null ? key -> true : translations;
        List<Row> rows = new ArrayList<>();
        rows.add(divider());

        for (GunTooltip.Entry entry : config.entries()) {
            addStat(rows, definition, entry, known, resolver);
        }
        List<String> attachments = values(definition, WeaponAttachmentCompatibility.SUPPORTED_ATTACHMENTS);
        List<String> groups = values(definition, WeaponAttachmentCompatibility.SUPPORTED_GROUPS);
        List<String> descriptions = new ArrayList<>();
        List<GunTooltip.Entry> descriptionEntries = new ArrayList<>();
        boolean holdsDescription = false;
        for (GunTooltip.Entry entry : config.entries()) {
            if (entry.type() == GunTooltip.Type.DESCRIPTION) {
                if (entry.text() == null || entry.text().isBlank() || !known.test(entry.text())) {
                    continue;
                }
                descriptionEntries.add(entry);
                holdsDescription |= entry.holdShift();
            }
        }
        boolean hiddenAttachments = attachments.size() > VISIBLE_ATTACHMENTS;
        boolean holdsDetails = hiddenAttachments || !groups.isEmpty() || holdsDescription;
        if (!attachments.isEmpty() && known.test(ATTACHMENTS_KEY)) {
            rows.add(new Row(Kind.SECTION, ATTACHMENTS_KEY, null, null, SECTION_RGB, VALUE_RGB, -1, 0, 0));
            int shown = shiftDown ? attachments.size() : Math.min(VISIBLE_ATTACHMENTS, attachments.size());
            for (int index = 0; index < shown; index++) {
                rows.add(new Row(Kind.ITEM, null, attachmentName(attachments.get(index), resolver), null, VALUE_RGB, VALUE_RGB,
                        -1, 0, 0));
            }
        }
        if (shiftDown && !groups.isEmpty() && known.test(GROUPS_KEY)) {
            rows.add(divider());
            rows.add(new Row(Kind.SECTION, GROUPS_KEY, null, null, SECTION_RGB, VALUE_RGB, -1, 0, 0));
            for (String group : groups) {
                rows.add(new Row(Kind.ITEM, null, group, null, VALUE_RGB, VALUE_RGB, -1, 0, 0));
            }
        }
        for (GunTooltip.Entry entry : descriptionEntries) {
            if (entry.holdShift() && !shiftDown) {
                continue;
            }
            rows.add(divider());
            rows.add(new Row(Kind.DESCRIPTION, entry.text(), null, null, DESCRIPTION_RGB, DESCRIPTION_RGB, -1, 0,
                    wrapWidth(config, entry)));
        }
        if (!shiftDown && holdsDetails && known.test(HOLD_SHIFT_KEY)) {
            rows.add(divider());
            rows.add(new Row(Kind.HINT, HOLD_SHIFT_KEY, null, null, HINT_RGB, HINT_RGB, -1, 0, 0));
        }
        String packId = definition.display() == null ? null : definition.display().namespace();
        return new Plan(titleKey(definition, packId), definition.name(), config.typeTag(),
                packId == null ? null : packId + ".name", packId, rows);
    }

    /**
     * Adds one stat row.
     *
     * @param rows       receives the row
     * @param definition the weapon
     * @param entry      the configured entry
     * @param known      tells whether a translation key exists
     */
    private static void addStat(List<Row> rows, WeaponDefinition definition, GunTooltip.Entry entry,
                                Predicate<String> known, Names names) {
        int labelRgb = entry.labelRgb() == null ? LABEL_RGB : entry.labelRgb();
        int valueRgb = entry.rgb() == null ? VALUE_RGB : entry.rgb();
        switch (entry.type()) {
            case DAMAGE -> addStatRow(rows, known, DAMAGE_KEY, number(definition.damage()), definition.damage(),
                    DAMAGE_BAR_MAX, DAMAGE_BAR_RGB, entry, labelRgb, valueRgb);
            case AMMO_CAPACITY -> {
                AmmoCapacity capacity = definition.ammoCapacity();
                if (capacity == null) {
                    return;
                }
                if (capacity.isUnlimited()) {
                    if (known.test(AMMO_KEY)) {
                        rows.add(new Row(Kind.STAT, AMMO_KEY, null, null, labelRgb, valueRgb, -1, 0, 0));
                    }
                } else {
                    addStatRow(rows, known, AMMO_KEY, number(capacity.rounds()), capacity.rounds(), AMMO_BAR_MAX,
                            AMMO_BAR_RGB, entry, labelRgb, valueRgb);
                }
            }
            case MAX_RANGE -> {
                if (definition.range() != null) {
                    addStatRow(rows, known, RANGE_KEY, number(definition.range()) + RANGE_UNIT, definition.range(),
                            RANGE_BAR_MAX, RANGE_BAR_RGB, entry, labelRgb, valueRgb);
                }
            }
            case AMMO_USES -> {
                List<String> values = ammunitionNames(definition, names);
                if (!values.isEmpty() && known.test(AMMO_USES_KEY)) {
                    rows.add(new Row(Kind.STAT, AMMO_USES_KEY, null, String.join(", ", values), labelRgb, valueRgb, -1,
                            0, 0));
                }
            }
            default -> {
            }
        }
    }

    private static void addStatRow(List<Row> rows, Predicate<String> known, String key, String value, double numeric,
                                   double defaultMax, int defaultBarRgb, GunTooltip.Entry entry, int labelRgb,
                                   int valueRgb) {
        if (!known.test(key)) {
            return;
        }
        boolean bar = entry.showBar() == null || entry.showBar();
        int filled = bar ? barFilled(entry, numeric, defaultMax) : -1;
        int barRgb = entry.barColor() == null ? defaultBarRgb : entry.barColor();
        rows.add(new Row(Kind.STAT, key, null, value, labelRgb, valueRgb, filled, barRgb, 0));
    }

    /**
     * @param entry      the configured entry
     * @param value      the numeric value
     * @param defaultMax the bar maximum of the row's type
     * @return how many of the {@value #BAR_SEGMENTS} segments are filled, clamped into the bar
     */
    private static int barFilled(GunTooltip.Entry entry, double value, double defaultMax) {
        double max = entry.barMax() == null ? defaultMax : entry.barMax();
        if (max <= 0.0) {
            return -1;
        }
        int filled = (int) Math.round(value / max * BAR_SEGMENTS);
        return Math.max(0, Math.min(BAR_SEGMENTS, filled));
    }

    /** One row of one stat, and therefore the number of segments of every bar. */
    public static final int BAR_SEGMENTS = 10;

    /**
     * @return the 1px divider row
     */
    private static Row divider() {
        return new Row(Kind.DIVIDER, null, null, null, TRACK_RGB, TRACK_RGB, -1, TRACK_RGB, 0);
    }

    /**
     * @param config the parsed block
     * @param entry  a description entry
     * @return its wrap width: the entry's own, else the block's, else {@value #DEFAULT_MAX_CHARS}
     */
    private static int wrapWidth(GunTooltip config, GunTooltip.Entry entry) {
        if (entry.maxChars() != null) {
            return entry.maxChars();
        }
        return config.defaultMaxChars() == null ? DEFAULT_MAX_CHARS : config.defaultMaxChars();
    }

    /**
     * Wraps one translated text at word boundaries.
     *
     * @param text     the translated text, may be {@code null}
     * @param maxChars the widest line, at least 1
     * @return the lines, in reading order
     */
    public static List<String> wrap(String text, int maxChars) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        int width = Math.max(1, maxChars);
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\\n", -1)) {
            lines.addAll(wrapParagraph(paragraph.trim(), width));
        }
        return lines.isEmpty() ? List.of() : List.copyOf(lines);
    }

    private static List<String> wrapParagraph(String paragraph, int width) {
        List<String> lines = new ArrayList<>();
        if (paragraph.isEmpty()) {
            lines.add("");
            return lines;
        }
        StringBuilder current = new StringBuilder();
        for (String word : paragraph.split(" ")) {
            if (word.isEmpty()) {
                continue;
            }
            while (word.length() > width) {
                if (current.length() > 0) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                lines.add(word.substring(0, width));
                word = word.substring(width);
            }
            if (current.length() == 0) {
                current.append(word);
            } else if (current.length() + 1 + word.length() <= width) {
                current.append(' ').append(word);
            } else {
                lines.add(current.toString());
                current.setLength(0);
                current.append(word);
            }
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    /**
     * @param definition a weapon definition
     * @param property   the array property to read
     * @return its string entries in authored order; empty when the weapon does not declare it
     */
    private static List<String> values(WeaponDefinition definition, String property) {
        JsonObject document = definition.source();
        JsonElement element = document == null ? null : document.get(property);
        if (element == null || !element.isJsonArray()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) {
                String value = entry.getAsString().trim();
                if (!value.isEmpty()) {
                    values.add(value);
                }
            }
        }
        return values;
    }

    /**
     * @param definition a weapon definition
     * @return the display names of the ammunition it accepts, in authored order
     */
    private static List<String> ammunitionNames(WeaponDefinition definition, Names names) {
        List<String> values = new ArrayList<>();
        String namespace = definition.display() == null ? null : definition.display().namespace();
        for (AmmunitionEntries entry : AmmunitionRegistry.entriesOf(definition)) {
            values.add(entry.isItemId() ? itemName(entry.itemId().asString(), entry.ammunitionName(), names)
                    : declaredName(namespace, entry.authored(), names));
        }
        return values;
    }

    /**
     * @param attachmentId an authored attachment id, may be {@code null}
     * @return the attachment's display name when the definition resolves, otherwise the id as written
     */
    private static String attachmentName(String attachmentId, Names names) {
        if (attachmentId == null || attachmentId.isBlank()) {
            return "";
        }
        AttachmentDefinition definition = AttachmentRepository.registry().find(attachmentId).orElse(null);
        if (definition == null) {
            return attachmentId;
        }
        return itemName(definition.idString(), definition.name(), names);
    }

    /**
     * @param namespace the content pack's resource namespace, may be {@code null}
     * @param name      the authored name
     * @return its translation when the pack declares one, otherwise the name as written
     */
    private static String declaredName(String namespace, String name, Names names) {
        if (namespace == null || name == null || name.isBlank()) {
            return name;
        }
        return names.resolve("item." + namespace + "." + name.trim(), name.trim());
    }

    /**
     * @param id       the item id, {@code namespace:path}
     * @param declared the name the definition declared
     * @return that item's display name
     */
    private static String itemName(String id, String declared, Names names) {
        if (id == null || id.isBlank()) {
            return declared == null ? "" : declared;
        }
        int colon = id.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : id.substring(0, colon);
        String path = colon < 0 ? id : id.substring(colon + 1);
        return names.resolve("item." + namespace + "." + path, declared);
    }

    /**
     * @param value a number
     * @return it without a pointless decimal part, e.g. {@code 8}, {@code 225}, {@code 7.5}
     */
    private static String number(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /**
     * @param definition a weapon definition
     * @param packId     the resource namespace of the content pack, may be {@code null}
     * @return the translation key of the weapon item's name
     */
    private static String titleKey(WeaponDefinition definition, String packId) {
        String declared = definition.declaredWeaponId();
        if (declared != null && declared.indexOf(':') > 0 && declared.indexOf(':') < declared.length() - 1) {
            return "item." + declared.replace(':', '.');
        }
        String path = definition.authoritativeId() == null ? null : definition.authoritativeId().path();
        return "item." + (packId == null ? "arg_pack" : packId) + "."
                + (path == null || path.isBlank() ? "weapon" : path);
    }
}
