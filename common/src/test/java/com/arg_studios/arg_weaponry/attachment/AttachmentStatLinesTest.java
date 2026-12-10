package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentStatLines;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentStatLines.Line;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentStatLines.Tone;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.modifier.ModifierKey;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The details panel's rows: they are the attachment tooltip's modifier rows, and nothing invented for a category.
 */
class AttachmentStatLinesTest {

    private static final String NAMESPACE = "arg_pack";

    private static final Map<String, String> LABELS = Map.of(
            ModifierKey.DAMAGE.labelKey(), "Damage",
            ModifierKey.RECOIL.labelKey(), "Recoil",
            ModifierKey.HORIZONTAL_RECOIL.labelKey(), "Horizontal Recoil",
            ModifierKey.SPREAD.labelKey(), "Spread",
            ModifierKey.RANGE.labelKey(), "Range",
            ModifierKey.AIM_SPEED.labelKey(), "Aim Speed");

    private static final Function<String, String> TRANSLATIONS = LABELS::get;

    @Test
    void aGripShowsOnlyTheModifierRowsItsTooltipOptsInto() {
        AttachmentDefinition grip = parse("skeleton_grip", "grips", """
                {
                  "tooltip": [{
                    "show_recoil_value": true,
                    "show_spread_multiplier": true,
                    "show_aim_speed": true
                  }],
                  "advanced_features": [{
                    "feature_type": "weapon_modifiers",
                    "modifiers": {
                      "recoil_multiplier": 0.9,
                      "horizontal_recoil_multiplier": 0.9,
                      "spread_multiplier": 1.2,
                      "aim_speed_multiplier": 0.95,
                      "damage_multiplier": 0.5
                    }
                  }]
                }""");

        List<Line> rows = AttachmentStatLines.of(grip, TRANSLATIONS);

        assertEquals(List.of("-10% Recoil", "-10% Horizontal Recoil", "+20% Spread", "-5% Aim Speed"),
                rows.stream().map(row -> row.value() + " " + row.label()).toList(),
                "only the opted-in rows appear, in the authored order, and damage is not opted in");
        assertEquals(Tone.POSITIVE, rows.get(0).tone(), "less recoil is an improvement");
        assertEquals(Tone.POSITIVE, rows.get(1).tone(), "less horizontal recoil is an improvement");
        assertEquals(Tone.NEGATIVE, rows.get(2).tone(), "more spread is a drawback");
        assertEquals(Tone.NEGATIVE, rows.get(3).tone(), "slower aim is a drawback");
        assertFalse(rows.get(0).increases(), "a reduction points down");
        assertTrue(rows.get(2).increases(), "an increase points up");
    }

    @Test
    void aCategoryIsIrrelevantToTheRows() {
        AttachmentDefinition muzzle = parse("arg_suppressor", "muzzle", """
                {
                  "tooltip": [{ "show_damage_multiplier": 0.92 }],
                  "advanced_features": [{
                    "feature_type": "weapon_modifiers",
                    "modifiers": { "damage_multiplier": 1.05 }
                  }]
                }""");

        List<Line> rows = AttachmentStatLines.of(muzzle, TRANSLATIONS);

        assertEquals(1, rows.size(), "any attachment with weapon_modifiers reads the same code");
        assertEquals("+5% Damage", rows.get(0).value() + " " + rows.get(0).label());
        assertEquals(Tone.POSITIVE, rows.get(0).tone());
    }

    @Test
    void aTooltipThatOptsIntoNothingProducesNoRow() {
        AttachmentDefinition plain = parse("plain_grip", "grips", """
                {
                  "advanced_features": [{
                    "feature_type": "weapon_modifiers",
                    "modifiers": { "recoil_multiplier": 0.5 }
                  }]
                }""");

        assertTrue(AttachmentStatLines.of(plain, TRANSLATIONS).isEmpty(),
                "the panel never shows what the tooltip hides");
    }

    @Test
    void aNeutralMultiplierProducesNoRow() {
        AttachmentDefinition neutral = parse("neutral_grip", "grips", """
                {
                  "tooltip": [{ "show_recoil_multiplier": true, "show_spread_multiplier": true }],
                  "advanced_features": [{
                    "feature_type": "weapon_modifiers",
                    "modifiers": { "recoil_multiplier": 1.0, "spread_multiplier": 1.0 }
                  }]
                }""");

        assertTrue(AttachmentStatLines.of(neutral, TRANSLATIONS).isEmpty(),
                "a neutral multiplier is not a stat change and must not be reported as 0%");
    }

    @Test
    void anOpticKeepsItsZoomRowAndGainsTheModifierRows() {
        AttachmentDefinition scope = parse("dmr_scope", "scope", """
                {
                  "tooltip": [{ "show_aim_speed": true }],
                  "advanced_features": [{
                    "feature_type": "Aiming",
                    "zooming_levels": [1, 4, 8]
                  }, {
                    "feature_type": "weapon_modifiers",
                    "modifiers": { "aim_speed_multiplier": 1.2 }
                  }]
                }""");

        List<Line> rows = AttachmentStatLines.of(scope, TRANSLATIONS);

        assertEquals("1x / 4x / 8x", rows.get(0).value(), "the zoom row is kept for scopes");
        assertEquals("Zoom Levels", rows.get(0).label());
        assertEquals(Tone.POSITIVE, rows.get(0).tone(), "more magnification is presented as an increase");
        assertEquals("+20% Aim Speed", rows.get(1).value() + " " + rows.get(1).label());
    }

    @Test
    void anUntranslatedLabelFollowsTheTooltipsRule() {
        AttachmentDefinition grip = parse("skeleton_grip", "grips", """
                {
                  "tooltip": [{ "show_recoil_multiplier": true }],
                  "advanced_features": [{
                    "feature_type": "weapon_modifiers",
                    "modifiers": { "recoil_multiplier": 0.9 }
                  }]
                }""");

        assertEquals(ModifierKey.RECOIL.labelKey(), AttachmentStatLines.of(grip, null).get(0).label(),
                "without a resolver the key is shown exactly as written, like the tooltip's text fallback");
        assertTrue(AttachmentStatLines.of(grip, key -> null).isEmpty(),
                "when the language has no entry the tooltip hides the row, so the panel hides it too");
    }

    @Test
    void theRowsUseTheTooltipsGreenAndRed() {
        assertEquals(0xFF55FF7F, Tone.POSITIVE.argb());
        assertEquals(0xFFFF6B6B, Tone.NEGATIVE.argb());
        assertEquals(0, Tone.NEUTRAL.argb(), "a neutral row uses the interface's own text colour");
    }

    @Test
    void anAttachmentWithoutAnyFeatureSaysNothingRatherThanInventingRows() {
        AttachmentDefinition bare = parse("bare_stock", "stock", "{}");

        assertTrue(AttachmentStatLines.of(bare, TRANSLATIONS).isEmpty());
        assertTrue(AttachmentStatLines.of(null, TRANSLATIONS).isEmpty());
    }

    @Test
    void thereIsNoRowCap() {
        AttachmentDefinition scope = parse("full_scope", "scope", """
                {
                  "tooltip": [{
                    "show_damage_multiplier": true,
                    "show_recoil_multiplier": true,
                    "show_horizontal_recoil_multiplier": true,
                    "show_spread_multiplier": true,
                    "show_range_multiplier": true,
                    "show_aim_speed": true
                  }],
                  "advanced_features": [{
                    "feature_type": "Aiming",
                    "zooming_levels": [1, 4]
                  }, {
                    "feature_type": "weapon_modifiers",
                    "modifiers": {
                      "damage_multiplier": 1.1,
                      "recoil_multiplier": 0.9,
                      "horizontal_recoil_multiplier": 0.9,
                      "spread_multiplier": 1.1,
                      "range_multiplier": 1.2,
                      "aim_speed_multiplier": 1.3
                    }
                  }]
                }""");

        // The zoom row plus six modifier rows: the panel must return all seven, not stop at an arbitrary limit.
        assertEquals(7, AttachmentStatLines.of(scope, TRANSLATIONS).size());
    }

    private static AttachmentDefinition parse(String id, String category, String extra) {
        String properties = extra == null ? "" : extra.trim();
        if (properties.startsWith("{") && properties.endsWith("}")) {
            properties = properties.substring(1, properties.length() - 1).trim();
        }
        String json = "{\"attachment_name\": \"" + id + "\", \"attachment_id\": \"" + NAMESPACE + ":" + id
                + "\", \"attachment_category\": \"" + category + "\"" + (properties.isEmpty() ? "" : ", " + properties)
                + "}";
        try {
            return new AttachmentDefinitionParser(NAMESPACE, "attachments/test/" + id + ".json",
                    new ResourceId(NAMESPACE, "attachments/test/" + id),
                    new ValidationReport()).parse(JsoncReader.parse(json).getAsJsonObject());
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
