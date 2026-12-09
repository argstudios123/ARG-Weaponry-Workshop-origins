package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.item.ItemNames;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionEntries;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionRegistry;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Turns one gun's {@code tooltip} entries into the lines its item tooltip shows.
 *
 * <p>Every stat line is two parts: a label and a value. The label is its own translation key ("Damage:", "Ammo:", ...) so
 * a language can word it freely, and it is drawn white unless the pack asks for another colour; the value keeps the entry's
 * {@code color} (or the block's default, and then gray). An entry's {@code formatting} applies to both parts, and a
 * description line is one part, so it is drawn in the value colour.</p>
 *
 * <h2>Decorations</h2>
 * <ul>
 *   <li>{@code icon} draws an 8x8 sprite before the line, through the object text component 26.3 provides;</li>
 *   <li>{@code show_bar} with {@code bar_max} appends a ten-segment bar to a numeric value, filled to
 *       {@code value / bar_max} and clamped, the empty segments in dark purple;</li>
 *   <li>{@code spacer_after} - and the {@code spacer} entry - add a blank line;</li>
 *   <li>attachment lists become a header line followed by one {@code » name} line per entry;</li>
 *   <li>a description is wrapped at word boundaries after translation, {@value #DEFAULT_MAX_CHARS} characters per line by
 *       default, with {@code \n} forcing a break.</li>
 * </ul>
 *
 * <p>The plan is built before any text is resolved, which keeps two things separate: what is shown, in which order, in which
 * colours, with which icon and with which bar ({@link #plan}), and how a translated line is drawn ({@link #build}). A test can
 * therefore assert everything about a real document without a language file.</p>
 */
public final class GunTooltipBuilder {

    /** How many entries a list may show without asking the player to hold Shift. */
    public static final int LONG_LIST_THRESHOLD = 3;

    /** The number of segments of a bar. */
    public static final int BAR_SEGMENTS = 10;

    /** The colour of a bar's empty segments. */
    public static final int BAR_EMPTY_RGB = 0x3A2A55;

    /** The wrap width a description uses when nothing declares one. */
    public static final int DEFAULT_MAX_CHARS = 40;

    /** The prefix of one attachment list item. */
    public static final String LIST_ITEM_PREFIX = "  \u00BB ";

    /** The character one bar segment is drawn with. */
    public static final String BAR_SEGMENT = "\u25A0";

    /** Label of the damage line, e.g. {@code Damage:}. */
    public static final String DAMAGE_KEY = "tooltip.arg_weaponry.damage";

    /** Label of the magazine line, e.g. {@code Ammo:}. */
    public static final String AMMO_KEY = "tooltip.arg_weaponry.ammo";

    /** Value of the magazine line of a weapon that needs no ammunition, e.g. {@code Unlimited}. */
    public static final String AMMO_UNLIMITED_KEY = "tooltip.arg_weaponry.ammo.unlimited";

    /** Label of the range line, e.g. {@code Range:}. */
    public static final String RANGE_KEY = "tooltip.arg_weaponry.range";

    /** Label of the ammunition line, e.g. {@code Uses:}. */
    public static final String AMMO_USES_KEY = "tooltip.arg_weaponry.ammo_uses";

    /** Label of the supported-attachments line. */
    public static final String SUPPORTED_ATTACHMENTS_KEY = "tooltip.arg_weaponry.supported_attachments";

    /** Label of the supported-tag-groups line. */
    public static final String SUPPORTED_GROUPS_KEY = "tooltip.arg_weaponry.supported_attachment_tag_groups";

    /** The line shown instead of a list that is hidden behind Shift. */
    public static final String HOLD_SHIFT_KEY = "tooltip.arg_weaponry.hold_shift";

    /** The line shown instead of a description that is hidden behind Shift. */
    public static final String HOLD_SHIFT_DESCRIPTION_KEY = "tooltip.arg_weaponry.hold_shift.description";

    /** The one line shown when a description and a list are both hidden behind Shift. */
    public static final String HOLD_SHIFT_DETAILS_KEY = "tooltip.arg_weaponry.hold_shift.details";

    /** The suffix of the range value. */
    public static final String RANGE_UNIT = "m";

    /** The colour of every Shift hint: dark gray, whatever the entries use. */
    private static final int HINT_RGB = 0x555555;

    private GunTooltipBuilder() {
    }
    /** What one planned line is. */
    public enum Kind {
        /** A stat, a description or a list item. */
        CONTENT,
        /** The Shift hint. */
        HINT,
        /** A blank line. */
        SPACER
    }

    /**
     * One line that is about to be drawn, before any text is resolved.
     *
     * @param kind         whether this line is content, the Shift hint or a blank line
     * @param labelKey     the translation key of the label, or {@code null} when the label is literal
     * @param labelLiteral the literal label, or {@code null} when it is a translation key
     * @param valueKey     the translation key of the value, or {@code null}
     * @param value        the value appended after the label, or {@code null}
     * @param rgb          the colour of the value
     * @param labelRgb     the colour of the label
     * @param bold         whether both parts are bold
     * @param italic       whether both parts are italic
     * @param icon         the icon texture, or {@code null}
     * @param barFilled    how many bar segments are filled, or {@code -1} for no bar
     * @param barColor     the colour of the filled segments, or {@code null} for the value colour
     * @param maxChars     the wrap width of a description, or {@code 0} for the default
     */
    public record PlannedLine(Kind kind, String labelKey, String labelLiteral, String valueKey, String value,
                              int rgb, int labelRgb, boolean bold, boolean italic, String icon, int barFilled,
                              Integer barColor, int maxChars) {

        /** @return whether this line is the Shift hint. */
        public boolean hint() {
            return kind == Kind.HINT;
        }

        /** @return whether this line is a blank line. */
        public boolean spacer() {
            return kind == Kind.SPACER;
        }
    }

    /**
     * @param definition a weapon definition, may be {@code null}
     * @param shiftDown  whether the player is holding Shift
     * @return the extra tooltip lines, in display order; empty when the weapon declares no {@code tooltip} block
     */
    public static List<Component> build(WeaponDefinition definition, boolean shiftDown) {
        // The drawing itself lives in its own class: a caller that only plans a tooltip (a test, a diagnostic) never links
        // the client text classes at all, which is what keeps the plan usable without a language or a client.
        return Renderer.render(definition, shiftDown);
    }

    /**
     * Plans the lines of one tooltip, without resolving any text.
     *
     * @param config       the parsed block
     * @param definition   the weapon, may be {@code null}
     * @param shiftDown    whether the player is holding Shift
     * @param translations tells whether a translation key exists; the renderer passes the language, a test its own answer
     * @return the lines to draw, in authored order
     */
    public static List<PlannedLine> plan(GunTooltip config, WeaponDefinition definition, boolean shiftDown,
                                         Predicate<String> translations) {
        if (config == null || definition == null || config.isEmpty()) {
            return List.of();
        }
        Predicate<String> known = translations == null ? key -> true : translations;
        List<Pending> pending = new ArrayList<>();
        for (GunTooltip.Entry entry : config.entries()) {
            addEntry(pending, config, definition, entry, shiftDown, known);
        }
        boolean heldDescription = false;
        boolean heldList = false;
        for (Pending line : pending) {
            heldDescription |= line.held() == Held.DESCRIPTION;
            heldList |= line.held() == Held.LIST;
        }
        List<PlannedLine> lines = new ArrayList<>();
        if (heldDescription || heldList) {
            String hintKey = heldDescription && heldList ? HOLD_SHIFT_DETAILS_KEY
                    : heldDescription ? HOLD_SHIFT_DESCRIPTION_KEY : HOLD_SHIFT_KEY;
            if (known.test(hintKey)) {
                lines.add(new PlannedLine(Kind.HINT, hintKey, null, null, null, HINT_RGB, HINT_RGB, false, false,
                        null, -1, null, 0));
            }
        }
        for (Pending line : pending) {
            if (line.held() != Held.NONE) {
                continue;
            }
            lines.add(new PlannedLine(line.spacer() ? Kind.SPACER : Kind.CONTENT, line.labelKey(),
                    line.labelLiteral(), line.valueKey(), line.value(), line.rgb(), line.labelRgb(), line.bold(),
                    line.italic(), line.icon(), line.barFilled(), line.barColor(), line.maxChars()));
            if (line.spacerAfter()) {
                lines.add(new PlannedLine(Kind.SPACER, null, null, null, null, HINT_RGB, HINT_RGB, false, false, null,
                        -1, null, 0));
            }
        }
        return lines.isEmpty() ? List.of() : List.copyOf(lines);
    }

    /** What one planned line is waiting for. */
    private enum Held {
        /** Nothing: the line is drawn. */
        NONE,
        /** The description is hidden behind Shift. */
        DESCRIPTION,
        /** A long list is hidden behind Shift. */
        LIST
    }

    /**
     * One planned line, before the hint decision.
     *
     * @param labelKey     the translation key of the label, or {@code null}
     * @param labelLiteral the literal label, or {@code null}
     * @param valueKey     the translation key of the value, or {@code null}
     * @param value        the value, or {@code null}
     * @param rgb          the colour of the value
     * @param labelRgb     the colour of the label
     * @param bold         whether both parts are bold
     * @param italic       whether both parts are italic
     * @param icon         the icon texture, or {@code null}
     * @param barFilled    how many segments are filled, or {@code -1}
     * @param barColor     the colour of the filled segments, or {@code null}
     * @param maxChars     the wrap width, or {@code 0}
     * @param spacerAfter  whether a blank line follows
     * @param held         what the line is waiting for
     */
    private record Pending(String labelKey, String labelLiteral, String valueKey, String value, int rgb, int labelRgb,
                           boolean bold, boolean italic, String icon, int barFilled, Integer barColor, int maxChars,
                           boolean spacerAfter, boolean spacer, Held held) {
    }
    /**
     * Plans one entry.
     *
     * @param pending    receives the planned line(s)
     * @param config     the parsed block, for the default colours
     * @param definition the weapon
     * @param entry      the authored entry
     * @param shiftDown  whether the player is holding Shift
     * @param known      tells whether a translation key exists
     */
    private static void addEntry(List<Pending> pending, GunTooltip config, WeaponDefinition definition,
                                 GunTooltip.Entry entry, boolean shiftDown, Predicate<String> known) {
        int rgb = rgbOf(config, entry);
        int labelRgb = labelRgbOf(config, entry);
        boolean bold = entry.bold();
        boolean italic = entry.italic();
        int maxChars = maxCharsOf(config, entry);
        if (entry.type() == GunTooltip.Type.SPACER) {
            pending.add(spacer());
            return;
        }
        switch (entry.type()) {
            case DAMAGE -> addNumeric(pending, known, DAMAGE_KEY, number(definition.damage()), definition.damage(),
                    entry, maxChars, rgb, labelRgb, bold, italic);
            case AMMO_CAPACITY -> {
                AmmoCapacity capacity = definition.ammoCapacity();
                if (capacity == null) {
                    return;
                }
                if (capacity.isUnlimited()) {
                    addValue(pending, known, AMMO_KEY, null, AMMO_UNLIMITED_KEY, entry, -1, maxChars, rgb, labelRgb,
                            bold, italic);
                } else {
                    addNumeric(pending, known, AMMO_KEY, number(capacity.rounds()), capacity.rounds(), entry, maxChars,
                            rgb, labelRgb, bold, italic);
                }
            }
            case MAX_RANGE -> {
                if (definition.range() != null) {
                    addNumeric(pending, known, RANGE_KEY, number(definition.range()) + RANGE_UNIT, definition.range(),
                            entry, maxChars, rgb, labelRgb, bold, italic);
                }
            }
            case AMMO_USES -> addValue(pending, known, AMMO_USES_KEY,
                    join(ammunitionNames(definition)), null, entry, -1, maxChars, rgb, labelRgb, bold, italic);
            case SUPPORTED_ATTACHMENTS -> {
                List<String> names = new ArrayList<>();
                for (String id : strings(definition, WeaponAttachmentCompatibility.SUPPORTED_ATTACHMENTS)) {
                    names.add(attachmentName(id));
                }
                addItems(pending, known, SUPPORTED_ATTACHMENTS_KEY, names, entry, maxChars, rgb, labelRgb, bold,
                        italic, shiftDown);
            }
            case SUPPORTED_TAG_GROUPS -> addItems(pending, known, SUPPORTED_GROUPS_KEY,
                    strings(definition, WeaponAttachmentCompatibility.SUPPORTED_GROUPS), entry, maxChars, rgb,
                    labelRgb, bold, italic, shiftDown);
            case DESCRIPTION -> {
                String text = entry.text();
                if (text == null || text.isBlank() || !known.test(text)) {
                    // A key the current language does not translate is skipped: the raw key is content, not a message.
                    return;
                }
                pending.add(new Pending(text, null, null, null, rgb, rgb, bold, italic, entry.icon(), -1, null,
                        maxChars, entry.spacerAfter(), false,
                        entry.holdShift() && !shiftDown ? Held.DESCRIPTION : Held.NONE));
            }
            default -> {
            }
        }
    }

    /**
     * @return the blank line a spacer entry - or a {@code spacer_after} - adds
     */
    private static Pending spacer() {
        return new Pending(null, null, null, null, HINT_RGB, HINT_RGB, false, false, null, -1, null, 0, false, true,
                Held.NONE);
    }

    private static void addNumeric(List<Pending> pending, Predicate<String> known, String key, String value,
                                   double numeric, GunTooltip.Entry entry, int maxChars, int rgb, int labelRgb,
                                   boolean bold, boolean italic) {
        addValue(pending, known, key, value, null, entry, barFilled(entry, numeric), maxChars, rgb, labelRgb, bold,
                italic);
    }

    private static void addValue(List<Pending> pending, Predicate<String> known, String key, String value,
                                 String valueKey, GunTooltip.Entry entry, int barFilled, int maxChars, int rgb,
                                 int labelRgb, boolean bold, boolean italic) {
        if (!known.test(key)) {
            return;
        }
        boolean empty = barFilled < 0 && value == null && valueKey == null;
        if (empty) {
            // A list with nothing in it is not a line at all.
            return;
        }
        pending.add(new Pending(key, null, valueKey, value, rgb, labelRgb, bold, italic, entry.icon(), barFilled,
                entry.barColor(), maxChars, entry.spacerAfter(), false, Held.NONE));
    }
    /**
     * Adds a header line and one {@code » name} line per entry; a long list still collapses behind Shift.
     *
     * @param pending   receives the lines
     * @param known     tells whether a translation key exists
     * @param key       the header key
     * @param values    the display names
     * @param entry     the authored entry
     * @param maxChars  the wrap width
     * @param rgb       the value colour
     * @param labelRgb  the label colour
     * @param bold      whether the lines are bold
     * @param italic    whether the lines are italic
     * @param shiftDown whether the player is holding Shift
     */
    private static void addItems(List<Pending> pending, Predicate<String> known, String key, List<String> values,
                                 GunTooltip.Entry entry, int maxChars, int rgb, int labelRgb, boolean bold,
                                 boolean italic, boolean shiftDown) {
        if (values.isEmpty() || !known.test(key)) {
            return;
        }
        if (values.size() > LONG_LIST_THRESHOLD && !shiftDown) {
            pending.add(new Pending(key, null, null, null, rgb, labelRgb, bold, italic, entry.icon(), -1, null,
                    maxChars, false, false, Held.LIST));
            return;
        }
        pending.add(new Pending(key, null, null, null, rgb, labelRgb, bold, italic, entry.icon(), -1, null, maxChars,
                false, false, Held.NONE));
        int last = values.size() - 1;
        for (int index = 0; index <= last; index++) {
            pending.add(new Pending(null, LIST_ITEM_PREFIX + values.get(index), null, null, rgb, rgb, bold, italic,
                    null, -1, null, maxChars, index == last && entry.spacerAfter(), false, Held.NONE));
        }
    }

    /**
     * @param config the parsed block
     * @param entry  one entry
     * @return the wrap width: the entry's own, else the block's, else {@value #DEFAULT_MAX_CHARS}
     */
    private static int maxCharsOf(GunTooltip config, GunTooltip.Entry entry) {
        if (entry.maxChars() != null) {
            return entry.maxChars();
        }
        return config.defaultMaxChars() == null ? DEFAULT_MAX_CHARS : config.defaultMaxChars();
    }

    /**
     * @param entry  one entry
     * @param value  the numeric value of the line
     * @return how many of the {@value #BAR_SEGMENTS} segments are filled, or {@code -1} for no bar
     */
    private static int barFilled(GunTooltip.Entry entry, double value) {
        if (!entry.showBar() || entry.barMax() == null || entry.barMax() <= 0.0) {
            return -1;
        }
        int filled = (int) Math.round(value / entry.barMax() * BAR_SEGMENTS);
        return Math.max(0, Math.min(BAR_SEGMENTS, filled));
    }

    /**
     * @param config the parsed block
     * @param entry  one entry
     * @return the entry's own value colour, else the block's default colour, else gray
     */
    private static int rgbOf(GunTooltip config, GunTooltip.Entry entry) {
        if (entry.rgb() != null) {
            return entry.rgb();
        }
        return config.defaultRgb() == null ? GunTooltip.GRAY : config.defaultRgb();
    }

    /**
     * @param config the parsed block
     * @param entry  one entry
     * @return the entry's own label colour, else the block's default label colour, else white
     */
    private static int labelRgbOf(GunTooltip config, GunTooltip.Entry entry) {
        if (entry.labelRgb() != null) {
            return entry.labelRgb();
        }
        return config.defaultLabelRgb() == null ? GunTooltip.WHITE : config.defaultLabelRgb();
    }

    /**
     * Wraps one translated text at word boundaries.
     *
     * <p>A {@code \n} forces a break, a line never exceeds {@code maxChars} characters unless it holds a single word longer
     * than that - which is broken rather than left to overflow - and blank separators produced by a forced break are kept, so
     * the author's paragraph structure survives.</p>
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
        for (String paragraph : text.split("\n", -1)) {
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
     * @param values display names
     * @return them joined for one line, or {@code null} when there are none
     */
    private static String join(List<String> values) {
        return values.isEmpty() ? null : String.join(", ", values);
    }
    /**
     * @param definition a weapon definition
     * @param property   the array property to read
     * @return its string entries in authored order; empty when the weapon does not declare it
     */
    private static List<String> strings(WeaponDefinition definition, String property) {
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
     * @return the display names of the ammunition the weapon accepts, in authored order; an unresolved name is shown as
     *         written
     */
    private static List<String> ammunitionNames(WeaponDefinition definition) {
        List<String> names = new ArrayList<>();
        String namespace = definition.display() == null ? null : definition.display().namespace();
        for (AmmunitionEntries entry : AmmunitionRegistry.entriesOf(definition)) {
            names.add(entry.isItemId() ? itemName(entry.itemId().asString(), entry.ammunitionName())
                    : declaredName(namespace, entry.authored()));
        }
        return names;
    }

    /**
     * Resolves a name no ammunition definition claims through the pack's own language file, so a bare
     * {@code assault_rifles_ammo} can read {@code item.arg_pack.assault_rifles_ammo}.
     *
     * @param namespace the content pack's resource namespace, may be {@code null}
     * @param name      the authored ammunition name
     * @return its translation when there is one, otherwise the name as written
     */
    private static String declaredName(String namespace, String name) {
        if (namespace == null || name == null || name.isBlank()) {
            return name;
        }
        try {
            return ItemNames.of("item." + namespace + "." + name.trim(), name.trim()).getString();
        } catch (RuntimeException | LinkageError unavailable) {
            // No language at all (a headless caller): the authored name is the honest answer.
            return name;
        }
    }

    /**
     * @param attachmentId an authored attachment id, may be {@code null}
     * @return the attachment's display name when the definition resolves, otherwise the id as written
     */
    private static String attachmentName(String attachmentId) {
        if (attachmentId == null || attachmentId.isBlank()) {
            return "";
        }
        AttachmentDefinition definition = AttachmentRepository.registry().find(attachmentId).orElse(null);
        if (definition == null) {
            return attachmentId;
        }
        return itemName(definition.idString(), definition.name());
    }

    /**
     * @param id       the item id, {@code namespace:path}
     * @param declared the name the definition declared, used when the item is not registered or is untranslated
     * @return that item's display name
     */
    private static String itemName(String id, String declared) {
        Identifier identifier = Identifier.tryParse(id);
        Item item = identifier == null ? null : BuiltInRegistries.ITEM.getValue(identifier);
        if (item == null) {
            return declared == null ? id : declared;
        }
        try {
            return ItemNames.of(item.getDescriptionId(), declared).getString();
        } catch (RuntimeException | LinkageError unavailable) {
            return declared == null ? id : declared;
        }
    }

    /**
     * @param value a number
     * @return it without a pointless decimal part, e.g. {@code 8}, {@code 225}, {@code 7.5}
     */
    private static String number(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** Draws planned lines, and therefore the only part of this class that touches client text classes. */
    private static final class Renderer {

        private Renderer() {
        }

        /**
         * @param definition a weapon definition, may be {@code null}
         * @param shiftDown  whether the player is holding Shift
         * @return the drawn lines
         */
        static List<Component> render(WeaponDefinition definition, boolean shiftDown) {
            GunTooltip config = GunTooltip.of(definition);
            if (definition == null || config == null || config.isEmpty()) {
                return List.of();
            }
            Language language = Language.getInstance();
            List<Component> lines = new ArrayList<>();
            for (PlannedLine line : plan(config, definition, shiftDown, language::has)) {
                lines.addAll(draw(line));
            }
            return lines.isEmpty() ? List.of() : List.copyOf(lines);
        }

        /**
         * @param line one planned line
         * @return the components it becomes: one, or several when a description is wrapped
         */
        private static List<Component> draw(PlannedLine line) {
            if (line.spacer()) {
                return List.of(Component.literal(""));
            }
            MutableComponent icon = icon(line.icon());
            Style labelStyle = style(line.labelRgb(), line);
            Style valueStyle = style(line.rgb(), line);
            if (line.maxChars() > 0 && line.labelKey() != null) {
                // A description is wrapped after translation, so a language with long words still fits.
                List<String> wrapped = wrap(Component.translatable(line.labelKey()).getString(), line.maxChars());
                List<Component> drawn = new ArrayList<>(wrapped.size());
                boolean first = true;
                for (String text : wrapped) {
                    MutableComponent part = first && icon != null ? icon : Component.empty();
                    if (first && icon != null) {
                        part.append(Component.literal(" "));
                    }
                    part.append(Component.literal(text).withStyle(labelStyle));
                    drawn.add(part);
                    first = false;
                }
                return drawn.isEmpty() ? List.of(Component.literal("")) : drawn;
            }
            MutableComponent text = icon == null ? Component.empty() : icon.copy();
            if (icon != null) {
                text.append(Component.literal(" "));
            }
            if (line.labelKey() != null) {
                text.append(Component.translatable(line.labelKey()).withStyle(labelStyle));
            } else if (line.labelLiteral() != null) {
                text.append(Component.literal(line.labelLiteral()).withStyle(labelStyle));
            }
            if (line.valueKey() != null) {
                text.append(Component.literal(" ")).append(Component.translatable(line.valueKey())
                        .withStyle(valueStyle));
            } else if (line.value() != null) {
                text.append(Component.literal(" " + line.value()).withStyle(valueStyle));
            }
            appendBar(text, line);
            return List.of(text);
        }

        /**
         * @param line one planned line
         * @return its style, i.e. a colour plus its formatting
         */
        private static Style style(int rgb, PlannedLine line) {
            return Style.EMPTY.withColor(rgb).withBold(line.bold()).withItalic(line.italic());
        }

        /**
         * @param text the line being built
         * @param line one planned line
         */
        private static void appendBar(MutableComponent text, PlannedLine line) {
            if (line.barFilled() < 0) {
                return;
            }
            int filledRgb = line.barColor() == null ? line.rgb() : line.barColor();
            text.append(Component.literal(" "));
            text.append(Component.literal(BAR_SEGMENT.repeat(line.barFilled()))
                    .withStyle(Style.EMPTY.withColor(filledRgb)));
            text.append(Component.literal(BAR_SEGMENT.repeat(BAR_SEGMENTS - line.barFilled()))
                    .withStyle(Style.EMPTY.withColor(BAR_EMPTY_RGB)));
        }

        /**
         * @param texture an authored icon texture, may be {@code null}
         * @return the sprite component, or {@code null} when no icon is declared or it cannot be read
         */
        private static MutableComponent icon(String texture) {
            if (texture == null || texture.isBlank()) {
                return null;
            }
            String id = texture.trim();
            if (id.endsWith(".png")) {
                id = id.substring(0, id.length() - 4);
            }
            if (id.startsWith("textures/")) {
                id = id.substring("textures/".length());
            }
            if (!id.contains(":")) {
                id = Constants.MOD_ID + ":" + id;
            }
            Identifier sprite = Identifier.tryParse(id);
            if (sprite == null) {
                return null;
            }
            try {
                // A sprite the atlas does not hold draws its own empty fallback, so a missing icon costs nothing.
                return Component.object(new AtlasSprite(AtlasIds.GUI, sprite));
            } catch (RuntimeException unreadable) {
                return null;
            }
        }
    }
}
