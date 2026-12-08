package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentStatLines;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentStatLines.Line;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentStatLines.Tone;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The information panel's statistics: they come from the attachment's own parsed features, never from invented numbers.
 */
class AttachmentStatLinesTest {

    private static final String NAMESPACE = "arg_pack";

    @Test
    void aMuzzlesFeatureBecomesTheStatChangesItDeclares() {
        AttachmentDefinition suppressor = parse("suppressor", "muzzle", """
                [{
                  "feature_type": "muzzles",
                  "suppressor": true,
                  "show_muzzle_flash": false,
                  "modifiers": {
                    "damage_multiplier": 0.9,
                    "recoil_multiplier": 0.8,
                    "spread_multiplier": 1.1,
                    "range_multiplier": 0.95
                  }
                }]""");

        List<Line> lines = AttachmentStatLines.of(suppressor);

        assertEquals(List.of("Silenced", "-10% Damage", "-20% Recoil", "+10% Bullet Spread", "-5% Range",
                "-100% Muzzle Flash"), lines.stream().map(line -> line.numeric()
                ? line.value() + " " + line.label() : line.label()).toList());
        assertEquals(Tone.POSITIVE, lines.get(0).tone(), "silencing the weapon is an improvement");
        assertEquals(Tone.NEGATIVE, lines.get(1).tone(), "less damage is a drawback");
        assertEquals(Tone.POSITIVE, lines.get(2).tone(), "less recoil is an improvement");
        assertEquals(Tone.NEGATIVE, lines.get(3).tone(), "more spread is a drawback");
        assertEquals(Tone.NEGATIVE, lines.get(4).tone(), "less range is a drawback");
        assertFalse(lines.get(1).increases(), "a reduction points down");
        assertTrue(lines.get(3).increases(), "an increase points up");
        assertFalse(lines.get(0).numeric(), "a qualitative line carries no number and no triangle");
    }

    @Test
    void anAttachmentWithoutFeaturesSaysNothingRatherThanInventingStatistics() {
        AttachmentDefinition bare = parse("bare_stock", "stock", "[]");

        assertTrue(AttachmentStatLines.of(bare).isEmpty());
        assertTrue(AttachmentStatLines.of(null).isEmpty());
    }

    @Test
    void anOpticReportsItsMagnificationAndItsOverlay() {
        AttachmentDefinition sight = parse("reflex", "scope", """
                [{
                  "feature_type": "scope_zooming",
                  "zooming_levels": [4.0]
                }, {
                  "feature_type": "reticle",
                  "reticle_overlay": "textures/gui/crosshairs/sight_reticles/red_dot_scope.png",
                  "overlay_bone": "reticle"
                }]""");

        List<Line> lines = AttachmentStatLines.of(sight);

        assertEquals("4x", lines.get(0).value(), "a single authored level is shown as that magnification");
        assertEquals("Zoom Level", lines.get(0).label());
        assertEquals(Tone.POSITIVE, lines.get(0).tone(), "more magnification is presented as an increase");
        assertEquals("Reticle Overlay", lines.get(1).label());
        assertFalse(lines.get(0).signed(), "a zoom readout is not a signed percent");
    }

    @Test
    void aVariableOpticListsEveryAuthoredZoomLevel() {
        AttachmentDefinition scope = parse("dmr_scope", "scope", """
                [{
                  "feature_type": "Aiming",
                  "zooming_levels": [1, 4, 8]
                }]""");

        List<Line> lines = AttachmentStatLines.of(scope);

        assertEquals("1x / 4x / 8x", lines.get(0).value(),
                "every authored magnification is listed, not only the first 1x level");
        assertEquals("Zoom Levels", lines.get(0).label());
        assertEquals(Tone.POSITIVE, lines.get(0).tone());
    }

    @Test
    void aMultiplierThatChangesNothingProducesNoLine() {
        AttachmentDefinition plain = parse("plain_muzzle", "muzzle", """
                [{
                  "feature_type": "muzzles",
                  "modifiers": {
                    "damage_multiplier": 1.0,
                    "recoil_multiplier": 1.0,
                    "spread_multiplier": 1.0,
                    "range_multiplier": 1.0
                  }
                }]""");

        assertTrue(AttachmentStatLines.of(plain).isEmpty(),
                "a neutral multiplier is not a stat change and must not be reported as 0%");
    }

    @Test
    void theCategoryLabelIsTheAttachmentCategoryWithoutItsUnderscores() {
        AttachmentDefinition grip = parse("skeleton_grip", "under_barrel", "[]");

        assertEquals("Under Barrel", AttachmentStatLines.categoryLabel(grip));
        assertEquals("", AttachmentStatLines.categoryLabel(null));
    }

    private static AttachmentDefinition parse(String id, String category, String features) {
        String json = "{\"attachment_name\": \"" + id + "\", \"attachment_id\": \"" + NAMESPACE + ":" + id
                + "\", \"attachment_category\": \"" + category + "\", \"attachment_description\": \"A test attachment.\","
                + " \"advanced_features\": " + features + "}";
        try {
            return new AttachmentDefinitionParser(NAMESPACE, "attachments/test/" + id + ".json",
                    new ResourceId(NAMESPACE, "attachments/test/" + id),
                    new ValidationReport()).parse(JsoncReader.parse(json).getAsJsonObject());
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
