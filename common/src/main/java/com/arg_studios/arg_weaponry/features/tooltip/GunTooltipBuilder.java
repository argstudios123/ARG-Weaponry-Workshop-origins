package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.item.ItemNames;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionEntries;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the extra tooltip lines of one gun from its {@code tooltip} block.
 *
 * <p>Nothing here is hard-coded per weapon: every line is either a label from the mod's own language file or a value the
 * definition already carries, so a pack that edits its damage, capacity, range, ammunition list or attachment support
 * changes the tooltip without touching a key.</p>
 *
 * <h2>Line by line</h2>
 * <ul>
 *   <li>the description is one gray line; its key comes from the block, and a key the current language does not translate is
 *       skipped rather than printed as a raw key;</li>
 *   <li>damage, capacity, range and ammunition read {@code damage}, {@code ammo_capacity}, {@code range} and
 *       {@code ammo_to_use}; a value the weapon does not declare is skipped, never invented;</li>
 *   <li>the supported attachments and tag groups read the same compatibility data the attachment authority enforces.</li>
 * </ul>
 *
 * <p>A long list (more than {@link #LONG_LIST_THRESHOLD} entries) collapses into one "hold Shift" line unless Shift is held,
 * which keeps a permissive weapon's tooltip readable without hiding the information.</p>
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

    /** The one line shown instead of a long list while Shift is not held. */
    public static final String HOLD_SHIFT_KEY = "tooltip.arg_weaponry.hold_shift";

    private GunTooltipBuilder() {
    }

    /**
     * @param definition a weapon definition, may be {@code null}
     * @param shiftDown  whether the player is holding Shift, which expands long lists
     * @return the extra tooltip lines, in display order; empty when the weapon declares no {@code tooltip} block
     */
    public static List<Component> build(WeaponDefinition definition, boolean shiftDown) {
        GunTooltip config = GunTooltip.of(definition);
        if (definition == null || config == null || config.isEmpty()) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>();
        addDescription(lines, config.description());
        if (config.showDamage()) {
            addLine(lines, DAMAGE_KEY, number(definition.damage()));
        }
        if (config.showAmmoCapacity()) {
            AmmoCapacity capacity = definition.ammoCapacity();
            if (capacity != null && capacity.isUnlimited()) {
                addLine(lines, AMMO_UNLIMITED_KEY);
            } else if (capacity != null) {
                addLine(lines, AMMO_KEY, number(capacity.rounds()));
            }
        }
        if (config.showMaxRange() && definition.range() != null) {
            addLine(lines, RANGE_KEY, number(definition.range()));
        }
        if (config.showWhichAmmoItUses()) {
            addList(lines, AMMO_USES_KEY, ammunitionNames(definition), shiftDown);
        }
        AttachmentCompatibilityPolicy policy = WeaponAttachmentCompatibility.of(definition).policy();
        if (config.showSupportedAttachments()) {
            List<String> names = new ArrayList<>();
            for (String id : policy.supportedAttachments()) {
                names.add(attachmentName(id));
            }
            addList(lines, SUPPORTED_ATTACHMENTS_KEY, names, shiftDown);
        }
        if (config.showSupportedAttachmentTagGroups()) {
            addList(lines, SUPPORTED_GROUPS_KEY, new ArrayList<>(policy.supportedGroups()), shiftDown);
        }
        return lines.isEmpty() ? List.of() : List.copyOf(lines);
    }

    /**
     * @param lines          the tooltip being built
     * @param descriptionKey the authored translation key, may be {@code null}
     */
    private static void addDescription(List<Component> lines, String descriptionKey) {
        if (descriptionKey == null || descriptionKey.isBlank() || !Language.getInstance().has(descriptionKey)) {
            // A key the current language does not translate is skipped: the raw key is content, not a message.
            return;
        }
        lines.add(Component.translatable(descriptionKey).withStyle(ChatFormatting.GRAY));
    }

    /**
     * @param lines the tooltip being built
     * @param key   the label key
     * @param value the value substituted into the label
     */
    private static void addLine(List<Component> lines, String key, String value) {
        if (!Language.getInstance().has(key)) {
            return;
        }
        lines.add(Component.translatable(key, value).withStyle(ChatFormatting.GRAY));
    }

    /**
     * @param lines the tooltip being built
     * @param key   the label key
     */
    private static void addLine(List<Component> lines, String key) {
        if (!Language.getInstance().has(key)) {
            return;
        }
        lines.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
    }

    /**
     * Adds one list line, or the "hold Shift" hint when the list is long and Shift is not held.
     *
     * @param lines     the tooltip being built
     * @param key       the label key
     * @param values    the entries, in display order
     * @param shiftDown whether the player is holding Shift
     */
    private static void addList(List<Component> lines, String key, List<String> values, boolean shiftDown) {
        if (values.isEmpty() || !Language.getInstance().has(key)) {
            return;
        }
        if (values.size() > LONG_LIST_THRESHOLD && !shiftDown) {
            if (Language.getInstance().has(HOLD_SHIFT_KEY) && !containsText(lines, HOLD_SHIFT_KEY)) {
                lines.add(Component.translatable(HOLD_SHIFT_KEY).withStyle(ChatFormatting.DARK_GRAY));
            }
            return;
        }
        lines.add(Component.translatable(key, String.join(", ", values)).withStyle(ChatFormatting.GRAY));
    }

    private static boolean containsText(List<Component> lines, String key) {
        String text = Component.translatable(key).getString();
        for (Component line : lines) {
            if (line.getString().equals(text)) {
                return true;
            }
        }
        return false;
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
