package com.arg_studios.arg_weaponry.features.tooltip;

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
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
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
 * <p>The plan is built before any text is resolved, which keeps two things separate: what is shown, in which order, in which
 * colour and with which formatting ({@link #plan}), and how a translated line is drawn ({@link #build}). A test can therefore
 * assert the order, colours and formatting of a real document without a language file, and the renderer only has to add the
 * text.</p>
 *
 * <p>Every value a line displays is read from the definition: damage, capacity, range, the ammunition it accepts and the
 * attachments it supports. A value the weapon does not declare is skipped, never invented. A description is shown only when
 * the current language actually translates its key, so a missing translation drops the line instead of printing a key.</p>
 *
 * <p>Two things can hide behind Shift: a description that asks for it, and any list longer than
 * {@link #LONG_LIST_THRESHOLD} entries. When only one of them does, the hint names it; when both do, one
 * "Hold Shift for details" line replaces both, so a tooltip never shows two hints.</p>
 */
public final class GunTooltipBuilder {

    /** How many entries a list may show without asking the player to hold Shift. */
    public static final int LONG_LIST_THRESHOLD = 3;

    /** Label of the damage line; {@code %s} is the damage. */
    public static final String DAMAGE_KEY = "tooltip.arg_weaponry.damage";

    /** Label of the magazine line; {@code %s} is the capacity. */
    public static final String AMMO_KEY = "tooltip.arg_weaponry.ammo";

    /** Label of the magazine line of a weapon that needs no ammunition. */
    public static final String AMMO_UNLIMITED_KEY = "tooltip.arg_weaponry.ammo.unlimited";

    /** Label of the range line; {@code %s} is the range in blocks. */
    public static final String RANGE_KEY = "tooltip.arg_weaponry.range";

    /** Label of the ammunition line; {@code %s} is the list of ammunition names. */
    public static final String AMMO_USES_KEY = "tooltip.arg_weaponry.ammo_uses";

    /** Label of the supported-attachments line; {@code %s} is the list. */
    public static final String SUPPORTED_ATTACHMENTS_KEY = "tooltip.arg_weaponry.supported_attachments";

    /** Label of the supported-tag-groups line; {@code %s} is the list. */
    public static final String SUPPORTED_GROUPS_KEY = "tooltip.arg_weaponry.supported_attachment_tag_groups";

    /** The line shown instead of a list that is hidden behind Shift. */
    public static final String HOLD_SHIFT_KEY = "tooltip.arg_weaponry.hold_shift";

    /** The line shown instead of a description that is hidden behind Shift. */
    public static final String HOLD_SHIFT_DESCRIPTION_KEY = "tooltip.arg_weaponry.hold_shift.description";

    /** The one line shown when a description and a list are both hidden behind Shift. */
    public static final String HOLD_SHIFT_DETAILS_KEY = "tooltip.arg_weaponry.hold_shift.details";

    private GunTooltipBuilder() {
    }

    /**
     * One line that is about to be drawn, before any text is resolved.
     *
     * @param labelKey the translation key of the line, or of a hint when {@code hint} is true
     * @param value    the value substituted into {@code %s}, or {@code null} when the label takes none
     * @param rgb      the colour to draw with, never {@code null}
     * @param bold     whether the line is bold
     * @param italic   whether the line is italic
     * @param hint     whether this line is the Shift hint rather than content
     */
    public record PlannedLine(String labelKey, String value, int rgb, boolean bold, boolean italic, boolean hint) {
    }

    /**
     * @param definition a weapon definition, may be {@code null}
     * @param shiftDown  whether the player is holding Shift
     * @return the extra tooltip lines, in display order; empty when the weapon declares no {@code tooltip} block
     */
    public static List<Component> build(WeaponDefinition definition, boolean shiftDown) {
        GunTooltip config = GunTooltip.of(definition);
        if (definition == null || config == null || config.isEmpty()) {
            return List.of();
        }
        Language language = Language.getInstance();
        List<Component> lines = new ArrayList<>();
        for (PlannedLine line : plan(config, definition, shiftDown, language::has)) {
            MutableComponent text = line.value() == null
                    ? Component.translatable(line.labelKey())
                    : Component.translatable(line.labelKey(), line.value());
            Style style = Style.EMPTY.withColor(line.rgb()).withBold(line.bold()).withItalic(line.italic());
            lines.add(text.withStyle(style));
        }
        return lines.isEmpty() ? List.of() : List.copyOf(lines);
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
        String hintKey = heldDescription && heldList ? HOLD_SHIFT_DETAILS_KEY
                : heldDescription ? HOLD_SHIFT_DESCRIPTION_KEY : HOLD_SHIFT_KEY;
        List<PlannedLine> lines = new ArrayList<>();
        boolean hintShown = false;
        for (Pending line : pending) {
            if (line.held() == Held.NONE) {
                lines.add(new PlannedLine(line.labelKey(), line.value(), line.rgb(), line.bold(), line.italic(),
                        false));
                continue;
            }
            // The hint takes the place of the first hidden line, and appears only once.
            if (!hintShown && known.test(hintKey)) {
                lines.add(new PlannedLine(hintKey, null, HINT_RGB, false, false, true));
                hintShown = true;
            }
        }
        return lines.isEmpty() ? List.of() : List.copyOf(lines);
    }

    /** The colour of every Shift hint: dark gray, whatever the entries use. */
    private static final int HINT_RGB = 0x555555;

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
     * @param labelKey the translation key
     * @param value    the value substituted into {@code %s}, or {@code null}
     * @param rgb      the colour
     * @param bold     whether the line is bold
     * @param italic   whether the line is italic
     * @param held     what the line is waiting for
     */
    private record Pending(String labelKey, String value, int rgb, boolean bold, boolean italic, Held held) {
    }

    /**
     * Plans one entry.
     *
     * @param pending     receives the planned line(s)
     * @param config      the parsed block, for the default colour
     * @param definition  the weapon
     * @param entry       the authored entry
     * @param shiftDown   whether the player is holding Shift
     * @param known       tells whether a translation key exists
     */
    private static void addEntry(List<Pending> pending, GunTooltip config, WeaponDefinition definition,
                                 GunTooltip.Entry entry, boolean shiftDown, Predicate<String> known) {
        int rgb = rgbOf(config, entry);
        boolean bold = entry.bold();
        boolean italic = entry.italic();
        switch (entry.type()) {
            case DAMAGE -> addLine(pending, known, DAMAGE_KEY, number(definition.damage()), rgb, bold, italic);
            case AMMO_CAPACITY -> {
                AmmoCapacity capacity = definition.ammoCapacity();
                if (capacity == null) {
                    return;
                }
                if (capacity.isUnlimited()) {
                    addLine(pending, known, AMMO_UNLIMITED_KEY, null, rgb, bold, italic);
                } else {
                    addLine(pending, known, AMMO_KEY, number(capacity.rounds()), rgb, bold, italic);
                }
            }
            case MAX_RANGE -> {
                if (definition.range() != null) {
                    addLine(pending, known, RANGE_KEY, number(definition.range()), rgb, bold, italic);
                }
            }
            case AMMO_USES -> addList(pending, known, AMMO_USES_KEY, ammunitionNames(definition), rgb, bold, italic,
                    shiftDown);
            case SUPPORTED_ATTACHMENTS -> {
                List<String> names = new ArrayList<>();
                for (String id : strings(definition, WeaponAttachmentCompatibility.SUPPORTED_ATTACHMENTS)) {
                    names.add(attachmentName(id));
                }
                addList(pending, known, SUPPORTED_ATTACHMENTS_KEY, names, rgb, bold, italic, shiftDown);
            }
            case SUPPORTED_TAG_GROUPS -> addList(pending, known, SUPPORTED_GROUPS_KEY,
                    strings(definition, WeaponAttachmentCompatibility.SUPPORTED_GROUPS), rgb, bold, italic,
                    shiftDown);
            case DESCRIPTION -> {
                String text = entry.text();
                if (text == null || text.isBlank() || !known.test(text)) {
                    // A key the current language does not translate is skipped: the raw key is content, not a message.
                    return;
                }
                pending.add(new Pending(text, null, rgb, bold, italic,
                        entry.holdShift() && !shiftDown ? Held.DESCRIPTION : Held.NONE));
            }
            default -> {
            }
        }
    }

    private static void addLine(List<Pending> pending, Predicate<String> known, String key, String value, int rgb,
                                boolean bold, boolean italic) {
        if (known.test(key)) {
            pending.add(new Pending(key, value, rgb, bold, italic, Held.NONE));
        }
    }

    private static void addList(List<Pending> pending, Predicate<String> known, String key, List<String> values,
                                int rgb, boolean bold, boolean italic, boolean shiftDown) {
        if (values.isEmpty() || !known.test(key)) {
            return;
        }
        boolean held = values.size() > LONG_LIST_THRESHOLD && !shiftDown;
        pending.add(new Pending(key, held ? null : String.join(", ", values), rgb, bold, italic,
                held ? Held.LIST : Held.NONE));
    }

    /**
     * @param config the parsed block
     * @param entry  one entry
     * @return the entry's own colour, else the block's default colour, else gray
     */
    private static int rgbOf(GunTooltip config, GunTooltip.Entry entry) {
        if (entry.rgb() != null) {
            return entry.rgb();
        }
        return config.defaultRgb() == null ? GunTooltip.GRAY : config.defaultRgb();
    }

    /**
     * @param definition a weapon definition
     * @return the display names of the ammunition the weapon accepts, in authored order; an unresolved name is shown as
     *         written
     */
    private static List<String> ammunitionNames(WeaponDefinition definition) {
        List<String> names = new ArrayList<>();
        for (AmmunitionEntries entry : AmmunitionRegistry.entriesOf(definition)) {
            names.add(entry.isItemId() ? itemName(entry.itemId().asString(), entry.ammunitionName()) : entry.authored());
        }
        return names;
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
        return ItemNames.of(item.getDescriptionId(), declared).getString();
    }

    /**
     * @param value a number
     * @return it without a pointless decimal part, e.g. {@code 8}, {@code 225}, {@code 7.5}
     */
    private static String number(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
