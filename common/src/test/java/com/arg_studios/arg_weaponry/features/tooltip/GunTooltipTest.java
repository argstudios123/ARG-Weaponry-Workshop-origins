package com.arg_studios.arg_weaponry.features.tooltip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

/**
 * The {@code tooltip} block schema: every key, the absent block and the description rule.
 *
 * <p>Every document here is read through {@link JsoncReader}, so the {@code //} comments the shipped packs carry are part of
 * what is proven - the shipped AK-74M declares its block with comments in the middle of the values.</p>
 */
class GunTooltipTest {

    @Test
    void everyKeyIsReadFromTheBlock() {
        GunTooltip tooltip = GunTooltip.parse(object("""
                {
                  "tooltip": {
                    "show_damage": true,
                    "show_ammo_capacity": true,
                    "show_max_range": true,
                    "show_which_ammo_it_uses": true,
                    "show_supported_attachments": true,
                    "show_supported_attachment_tag_groups": true,
                    "description": "arg_pack:ak74m.tooltip.desc" // the lang key, not the text
                  }
                }
                """));

        assertNotNull(tooltip);
        assertTrue(tooltip.showDamage());
        assertTrue(tooltip.showAmmoCapacity());
        assertTrue(tooltip.showMaxRange());
        assertTrue(tooltip.showWhichAmmoItUses());
        assertTrue(tooltip.showSupportedAttachments());
        assertTrue(tooltip.showSupportedAttachmentTagGroups());
        assertEquals("arg_pack:ak74m.tooltip.desc", tooltip.description());
        assertFalse(tooltip.isEmpty());
    }

    @Test
    void aWeaponWithoutTheBlockKeepsTheVanillaTooltip() {
        assertNull(GunTooltip.parse(object("{\"weapon_name\": \"test\"}")),
                "no block means no tooltip: the vanilla one is untouched");
        assertNull(GunTooltip.parse(null));
        assertNull(GunTooltip.parse(object("{\"tooltip\": \"everything\"}")),
                "a block that is not an object is not read");
    }

    @Test
    void everyKeyIsOptionalAndDefaultsToFalse() {
        GunTooltip tooltip = GunTooltip.parse(object("{\"tooltip\": {\"show_damage\": true}}"));

        assertNotNull(tooltip);
        assertTrue(tooltip.showDamage());
        assertFalse(tooltip.showAmmoCapacity(), "an absent key shows nothing");
        assertFalse(tooltip.showMaxRange());
        assertFalse(tooltip.showWhichAmmoItUses());
        assertFalse(tooltip.showSupportedAttachments());
        assertFalse(tooltip.showSupportedAttachmentTagGroups());
        assertNull(tooltip.description());
        assertTrue(GunTooltip.parse(object("{\"tooltip\": {}}")).isEmpty(),
                "an empty block changes nothing about the tooltip");
        assertFalse(GunTooltip.parse(object("{\"tooltip\": {\"show_damage\": \"yes\"}}")).showDamage(),
                "a flag that is not a boolean counts as false instead of failing the definition");
    }

    @Test
    void anAbsentOrBlankDescriptionIsNoDescription() {
        assertNull(GunTooltip.parse(object("{\"tooltip\": {\"show_damage\": true}}")).description());
        assertNull(GunTooltip.parse(object("{\"tooltip\": {\"description\": \"   \"}}")).description());
        assertNull(GunTooltip.parse(object("{\"tooltip\": {\"description\": 7}}")).description(),
                "a description that is not a string is ignored");
        assertEquals("some.key", GunTooltip.parse(object("{\"tooltip\": {\"description\": \" some.key \"}}"))
                .description(), "the key is trimmed");
    }

    private static JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException exception) {
            throw new AssertionError("the test document is not valid JSONC: " + exception.describe(), exception);
        }
    }
}
