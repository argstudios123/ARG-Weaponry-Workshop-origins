package com.arg_studios.arg_weaponry.features.tooltip;

import com.arg_studios.arg_weaponry.json.JsonValues;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Set;

/**
 * The optional {@code tooltip} block of one gun definition: which lines its item tooltip shows.
 *
 * <p>Authored as one top-level object of the weapon document, every key optional:</p>
 * <pre>
 * "tooltip": {
 *   "show_damage": true,
 *   "show_ammo_capacity": true,
 *   "show_max_range": true,
 *   "show_which_ammo_it_uses": true,
 *   "show_supported_attachments": false,
 *   "show_supported_attachment_tag_groups": true,
 *   "description": "arg_pack:ak74m.tooltip.desc"
 * }
 * </pre>
 *
 * <p>Every flag defaults to {@code false}, so a key a pack leaves out shows nothing, and a weapon without the block keeps
 * the vanilla tooltip untouched - {@link GunTooltipBuilder} then adds no line at all. The values the lines show are read
 * from the weapon's existing data (its damage, capacity, range, {@code ammo_to_use} and attachment compatibility), never
 * copied into this block; only {@code description} carries content of its own, a translation key.</p>
 *
 * <p>Reading is tolerant, exactly like the rest of the content layer: a missing, {@code null} or non-object block yields
 * {@code null} (no tooltip), a flag that is not a boolean counts as {@code false}, and a {@code description} that is not a
 * string counts as absent. Nothing throws.</p>
 *
 * @param showDamage                         whether the damage line is shown
 * @param showAmmoCapacity                   whether the magazine-capacity line is shown
 * @param showMaxRange                       whether the range line is shown
 * @param showWhichAmmoItUses                whether the ammunition line is shown
 * @param showSupportedAttachments           whether the explicitly supported attachment ids are listed
 * @param showSupportedAttachmentTagGroups   whether the supported attachment tag groups are listed
 * @param description                        the translation key of a description line, or {@code null}
 */
public record GunTooltip(boolean showDamage, boolean showAmmoCapacity, boolean showMaxRange,
                         boolean showWhichAmmoItUses, boolean showSupportedAttachments,
                         boolean showSupportedAttachmentTagGroups, String description) {

    /** The top-level property of a weapon document this class reads. */
    public static final String PROPERTY = "tooltip";

    /** Whether the damage line is shown. */
    public static final String SHOW_DAMAGE = "show_damage";

    /** Whether the magazine-capacity line is shown. */
    public static final String SHOW_AMMO_CAPACITY = "show_ammo_capacity";

    /** Whether the range line is shown. */
    public static final String SHOW_MAX_RANGE = "show_max_range";

    /** Whether the ammunition line is shown. */
    public static final String SHOW_WHICH_AMMO_IT_USES = "show_which_ammo_it_uses";

    /** Whether the supported attachment ids are listed. */
    public static final String SHOW_SUPPORTED_ATTACHMENTS = "show_supported_attachments";

    /** Whether the supported attachment tag groups are listed. */
    public static final String SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS = "show_supported_attachment_tag_groups";

    /** The translation key of the description line. */
    public static final String DESCRIPTION = "description";

    /** Every property this block accepts. */
    public static final Set<String> KEYS = Set.of(SHOW_DAMAGE, SHOW_AMMO_CAPACITY, SHOW_MAX_RANGE,
            SHOW_WHICH_AMMO_IT_USES, SHOW_SUPPORTED_ATTACHMENTS, SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS, DESCRIPTION);

    public GunTooltip {
        if (description != null) {
            String trimmed = description.trim();
            description = trimmed.isEmpty() ? null : trimmed;
        }
    }

    /**
     * @param definition a weapon definition, may be {@code null}
     * @return the declared tooltip configuration, or {@code null} when the weapon declares none
     */
    public static GunTooltip of(WeaponDefinition definition) {
        return definition == null ? null : parse(definition.source());
    }

    /**
     * @param document a weapon document, may be {@code null}
     * @return the declared tooltip configuration, or {@code null} when the document declares none
     */
    public static GunTooltip parse(JsonObject document) {
        if (document == null) {
            return null;
        }
        JsonElement element = document.get(PROPERTY);
        if (element == null || !element.isJsonObject()) {
            return null;
        }
        JsonObject tooltip = element.getAsJsonObject();
        return new GunTooltip(flag(tooltip, SHOW_DAMAGE), flag(tooltip, SHOW_AMMO_CAPACITY),
                flag(tooltip, SHOW_MAX_RANGE), flag(tooltip, SHOW_WHICH_AMMO_IT_USES),
                flag(tooltip, SHOW_SUPPORTED_ATTACHMENTS), flag(tooltip, SHOW_SUPPORTED_ATTACHMENT_TAG_GROUPS),
                text(tooltip, DESCRIPTION));
    }

    /** @return whether this block shows nothing, i.e. the tooltip is the vanilla one. */
    public boolean isEmpty() {
        return !showDamage && !showAmmoCapacity && !showMaxRange && !showWhichAmmoItUses && !showSupportedAttachments
                && !showSupportedAttachmentTagGroups && description == null;
    }

    private static boolean flag(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return JsonValues.isBoolean(element) && element.getAsBoolean();
    }

    private static String text(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return JsonValues.isString(element) ? element.getAsString() : null;
    }
}
