package com.arg_studios.arg_weaponry.features.model_part_visibility;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

/**
 * The {@code model_part_visibility} schema: the documented shape, the "no condition" case and the failure policy.
 *
 * <p>Every document here is read through {@link JsoncReader}, the same JSONC reader the content pipeline uses, so the
 * {@code //} comments these files carry in the shipped pack are part of what is being proven - not a test-only
 * convenience.</p>
 */
class ModelPartVisibilityParserTest {

    private static final FeatureContext CONTEXT = new FeatureContext("arg_pack", "attachment.json", "$.advanced_features[0]");

    @Test
    void theDocumentedShapeParses() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {
                  "feature_type": "model_part_visibility", // the type this build registers
                  "model_parts": [
                    {
                      "part_name": "scope_overlay", // a bone of this item's own model
                      "visible": false,
                      "when": { "is_attached_to_the_weapon": false }
                    }
                  ]
                }
                """), CONTEXT, report);

        assertNotNull(feature, "the documented object is usable");
        assertEquals(ModelPartVisibilityFeature.TYPE, feature.type());
        assertEquals(1, feature.rules().size());
        ModelPartVisibilityFeature.ModelPartRule rule = feature.rules().get(0);
        assertEquals("scope_overlay", rule.partName());
        assertFalse(rule.visible(), "the creator asked for the bone to be hidden");
        assertEquals(1, rule.conditions().size());
        assertEquals(Boolean.FALSE, rule.conditions().get(
                ModelPartVisibilityFeature.ModelPartRule.IS_ATTACHED_TO_THE_WEAPON));
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void aMissingWhenAppliesInEveryState() {
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "ironsights", "visible": false}]}
                """), CONTEXT, new ValidationReport());

        assertNotNull(feature);
        ModelPartVisibilityFeature.ModelPartRule rule = feature.rules().get(0);
        assertTrue(rule.isUnconditional());
        assertTrue(rule.matches(RenderState.STANDALONE));
        assertTrue(rule.matches(RenderState.ON_WEAPON));
    }

    @Test
    void anEmptyWhenAlsoAppliesInEveryState() {
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "ironsights", "visible": false, "when": {}}]}
                """), CONTEXT, new ValidationReport());

        assertNotNull(feature);
        assertTrue(feature.rules().get(0).isUnconditional());
    }

    @Test
    void aRuleOfOneStateDoesNotApplyInTheOther() {
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "scope_overlay", "visible": false,
                                  "when": {"is_attached_to_the_weapon": false}}]}
                """), CONTEXT, new ValidationReport());

        assertNotNull(feature);
        ModelPartVisibilityFeature.ModelPartRule rule = feature.rules().get(0);
        assertTrue(rule.matches(RenderState.STANDALONE));
        assertFalse(rule.matches(RenderState.ON_WEAPON));
    }

    @Test
    void anUnknownConditionKeyIsReportedOnceAndTheRuleIsSkipped() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "scope_overlay", "visible": false,
                                  "when": {"is_holstered": true}}]}
                """), CONTEXT, report);

        assertNotNull(feature, "the feature itself is usable; only the one rule is dropped");
        assertTrue(feature.isEmpty(), "nothing is hidden by a rule that cannot be evaluated");
        assertEquals(1, report.count(Severity.WARNING), "one warning, and no exception");
        assertTrue(report.diagnostics().get(0).location().endsWith("when.is_holstered"),
                () -> "the finding points at the condition: " + report.diagnostics().get(0).location());
    }

    @Test
    void aWrongValueTypeIsReportedOnceAndTheRuleIsSkipped() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "scope_overlay", "visible": "no"}]}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertTrue(feature.isEmpty());
        assertEquals(1, report.count(Severity.WARNING));
        assertEquals(0, report.count(Severity.ERROR), "a broken rule never rejects the item");
    }

    @Test
    void aMissingPartNameIsReportedOnceAndTheRuleIsSkipped() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"visible": false}]}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertTrue(feature.isEmpty());
        assertEquals(1, report.count(Severity.WARNING));
    }

    @Test
    void aNonBooleanConditionValueIsReportedOnceAndTheRuleIsSkipped() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "scope_overlay", "visible": false,
                                  "when": {"is_attached_to_the_weapon": "sometimes"}}]}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertTrue(feature.isEmpty());
        assertEquals(1, report.count(Severity.WARNING));
    }

    @Test
    void aMissingModelPartsArrayIsReportedOnceAndYieldsNoFeature() {
        ValidationReport report = new ValidationReport();
        assertNull(ModelPartVisibilityParser.parse(object("{\"feature_type\": \"model_part_visibility\"}"),
                CONTEXT, report), "an entry with no rules cannot change anything");
        assertEquals(1, report.count(Severity.WARNING));
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void anUnknownPropertyIsReportedAndTheRulesStillParse() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "scope_overlay", "visible": false}], "model_part": []}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertEquals(1, feature.rules().size(), "a property the feature does not know cannot disable the rules");
        assertEquals(1, report.count(Severity.WARNING));
    }

    @Test
    void aGunDropsAnAttachmentConditionWithOneWarning() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parseForGun(object("""
                {
                  "model_parts": [
                    {"part_name": "scope_overlay", "visible": false,
                     "when": {"is_attached_to_the_weapon": false}},
                    {"part_name": "reticle", "visible": false,
                     "when": {"is_attached_to_the_weapon": true}},
                    {"part_name": "ironsights", "visible": false}
                  ]
                }
                """), CONTEXT, report);

        assertNotNull(feature);
        assertEquals(1, feature.rules().size(), "only the unconditional rule survives on a gun");
        assertEquals("ironsights", feature.rules().get(0).partName());
        assertEquals(1, report.count(Severity.WARNING),
                "one warning per definition, not one per refused rule");
    }

    @Test
    void theEntryIsFoundAmongTheOtherAdvancedFeatures() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.fromDocument(object("""
                {
                  "advanced_features": [
                    {"feature_type": "scope_view", "overlay_bone": "scope_overlay"},
                    {"feature_type": "model_part_visibility",
                     "model_parts": [{"part_name": "scope_overlay", "visible": false}]}
                  ]
                }
                """), "arg_pack", "attachment.json", report);

        assertNotNull(feature);
        assertEquals(1, feature.rules().size());
        assertEquals(0, report.count(Severity.WARNING), "the other entry is none of this reader's business");
    }

    @Test
    void aSecondEntryIsIgnoredWithAWarning() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.fromDocument(object("""
                {
                  "advanced_features": [
                    {"feature_type": "model_part_visibility",
                     "model_parts": [{"part_name": "reticle", "visible": false}]},
                    {"feature_type": "model_part_visibility",
                     "model_parts": [{"part_name": "scope_overlay", "visible": false}]}
                  ]
                }
                """), "arg_pack", "attachment.json", report);

        assertNotNull(feature);
        assertEquals("reticle", feature.rules().get(0).partName(), "the first entry is authoritative");
        assertEquals(1, report.count(Severity.WARNING));
    }

    @Test
    void aDocumentWithoutTheEntryYieldsNoFeature() {
        ValidationReport report = new ValidationReport();
        assertNull(ModelPartVisibilityParser.fromDocument(object("""
                {"advanced_features": [{"feature_type": "scope_view", "overlay_bone": "scope_overlay"}]}
                """), "arg_pack", "attachment.json", report));
        assertEquals(0, report.count(Severity.WARNING), "an absent optional feature is not a finding");
    }

    private static JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSONC: " + e.describe(), e);
        }
    }
}
