package com.arg_studios.arg_weaponry.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

/**
 * A weapon's {@code model_part_visibility} entry, read through the weapon parser's seam.
 *
 * <p>A gun is never drawn as part of another gun's attachment stack, so {@code is_attached_to_the_weapon} has no meaning on
 * a weapon's own model: the rule is reported once for the definition and dropped, while a rule without that condition
 * hides a bone of the gun's own model in every context.</p>
 */
class WeaponModelPartVisibilityTest {

    @Test
    void anAttachmentConditionIsIgnoredWithOneWarning() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = read("""
                {
                  "advanced_features": [
                    {
                      "feature_type": "model_part_visibility",
                      "model_parts": [
                        {"part_name": "ironsights", "visible": false,
                         "when": {"is_attached_to_the_weapon": true}},
                        {"part_name": "laser_slot", "visible": false,
                         "when": {"is_attached_to_the_weapon": false}}
                      ]
                    }
                  ]
                }
                """, report);

        assertNotNull(feature, "the entry is read, so its problems are reported at load time");
        assertTrue(feature.isEmpty(), "both rules test a state a gun does not have");
        assertEquals(1, report.count(Severity.WARNING),
                "one warning for the whole definition, not one per rule and never one per frame");
        assertEquals(0, report.count(Severity.ERROR), "an ignored rule never rejects the weapon");
    }

    @Test
    void anUnconditionalRuleAppliesToTheGunsOwnModel() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = read("""
                {
                  "advanced_features": [
                    {"feature_type": "model_part_visibility",
                     "model_parts": [{"part_name": "laser_slot", "visible": false}]}
                  ]
                }
                """, report);

        assertNotNull(feature);
        assertEquals(1, feature.rules().size());
        assertEquals("laser_slot", feature.rules().get(0).partName());
        assertFalse(feature.rules().get(0).visible());
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
    }

    @Test
    void aWeaponWithoutTheEntryIsUnchanged() {
        ValidationReport report = new ValidationReport();
        assertNull(read("""
                {"advanced_features": [{"feature_type": "dynamic_crosshair", "enabled": true}]}
                """, report));
        assertEquals(0, report.count(Severity.WARNING), "an absent optional feature is not a finding");
    }

    @Test
    void aMalformedRuleIsReportedOnceAndTheWeaponKeepsEveryBone() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = read("""
                {
                  "advanced_features": [
                    {"feature_type": "model_part_visibility",
                     "model_parts": [{"part_name": "laser_slot", "visible": 3}]}
                  ]
                }
                """, report);

        assertNotNull(feature);
        assertTrue(feature.isEmpty());
        assertEquals(1, report.count(Severity.WARNING));
        assertEquals(0, report.count(Severity.ERROR));
    }

    private static ModelPartVisibilityFeature read(String json, ValidationReport report) {
        return new WeaponDefinitionParser("arg_pack", "weapons/test_weapon.json",
                new ResourceId("arg_pack", "weapons/test_weapon"), report).readModelPartVisibility(object(json));
    }

    private static JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSONC: " + e.describe(), e);
        }
    }
}
