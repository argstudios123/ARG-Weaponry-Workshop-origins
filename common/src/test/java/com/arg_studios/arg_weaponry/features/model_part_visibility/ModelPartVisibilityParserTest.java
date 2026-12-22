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

import java.util.Set;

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
        assertFalse(rule.isUnconditional(), "the rule carries a condition");
        assertTrue(rule.when().usesAttachedFlag(), "the condition reads is_attached_to_the_weapon");
        assertFalse(rule.when().usesLiveState(), "no live gun value is declared");
        assertHolds(rule.when(), true, RenderState.STANDALONE);
        assertHolds(rule.when(), false, RenderState.ON_WEAPON);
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
    void theUnifiedObservationKeysAreReadFromOneRule() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {
                  "model_parts": [
                    {
                      "part_name": "sights",
                      "visible": false,
                      "when": {
                        "supports_attachment_tag_groups": "arg_scope_default",
                        "does_not_support_attachment": "arg_pack:dmr_default_scope_tooltip.json",
                        "ammo_count": "ammoCount > 0"
                      }
                    }
                  ]
                }
                """), CONTEXT, report);

        assertNotNull(feature);
        PartCondition when = feature.rules().get(0).when();
        assertEquals(Set.of("arg_scope_default"), when.supportedGroups());
        assertEquals(Set.of("arg_pack:dmr_default_scope_tooltip.json"), when.declaredAttachmentIds());
        assertTrue(when.usesLiveState(), "the ammunition comparison is a live value");
        assertHolds(when, true, RenderState.onGun(Set.of(), Set.of("arg_scope_default"), 5));
        assertHolds(when, false, RenderState.onGun(Set.of(), Set.of("arg_scope_default"), 0));
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
    }

    @Test
    void aBareStringAndAnArrayAreBothAcceptedForEveryListKey() {
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {
                  "model_parts": [
                    {"part_name": "sights", "visible": false,
                     "when": {"supports_attachment_tag_groups": "arg_scope_default"}},
                    {"part_name": "sights", "visible": false,
                     "when": {"supports_attachment_tag_groups": ["arg_scope_default", "arg_sights_default"]}},
                    {"part_name": "sights", "visible": false,
                     "when": {"supports_attachment": "arg_pack:dmr_default_scope_tooltip.json"}},
                    {"part_name": "sights", "visible": false,
                     "when": {"supports_attachment": ["arg_pack:dmr_default_scope_tooltip.json", "arg_pack:reflex_sight"]}},
                    {"part_name": "sights", "visible": false,
                     "when": {"does_not_support_attachment_tag_groups": ["arg_scope_default", "arg_sights_default"]}},
                    {"part_name": "sights", "visible": false,
                     "when": {"does_not_support_attachment": ["arg_pack:dmr_default_scope_tooltip.json", "arg_pack:reflex_sight"]}}
                  ]
                }
                """), CONTEXT, new ValidationReport());

        assertNotNull(feature);
        assertHolds(feature.rules().get(0).when(), true,
                RenderState.onGun(Set.of(), Set.of("arg_scope_default"), 30));
        assertHolds(feature.rules().get(0).when(), false,
                RenderState.onGun(Set.of(), Set.of("arg_grips_default"), 30));
        assertHolds(feature.rules().get(1).when(), true,
                RenderState.onGun(Set.of(), Set.of("arg_sights_default"), 30));
        assertHolds(feature.rules().get(2).when(), true,
                RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"), Set.of(), 30));
        assertHolds(feature.rules().get(3).when(), true,
                RenderState.onGun(Set.of("arg_pack:reflex_sight"), Set.of(), 30));
        assertHolds(feature.rules().get(4).when(), false,
                RenderState.onGun(Set.of(), Set.of("arg_scope_default"), 30));
        assertHolds(feature.rules().get(4).when(), true,
                RenderState.onGun(Set.of(), Set.of("arg_grips_default"), 30));
        assertHolds(feature.rules().get(5).when(), false,
                RenderState.onGun(Set.of("arg_pack:reflex_sight"), Set.of(), 30));
        assertHolds(feature.rules().get(5).when(), true,
                RenderState.onGun(Set.of("arg_pack:other"), Set.of(), 30));
    }

    @Test
    void anArrayMeansAnyEntryForSupportsAndNoneForDoesNotSupport() {
        PartCondition supports = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"supports_attachment_tag_groups": ["arg_scope_default", "arg_sights_default"]}}]}
                """), CONTEXT, new ValidationReport()).rules().get(0).when();
        PartCondition forbids = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"does_not_support_attachment_tag_groups":
                                           ["arg_scope_default", "arg_sights_default"]}}]}
                """), CONTEXT, new ValidationReport()).rules().get(0).when();

        assertHolds(supports, true,
                RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                        Set.of("arg_scope_default"), 30), "the first entry is fitted");
        assertHolds(supports, true,
                RenderState.onGun(Set.of("arg_pack:reflex_sight"), Set.of("arg_sights_default"), 30),
                "any entry is enough");
        assertHolds(supports, false, RenderState.onGun(Set.of(), Set.of("arg_grips_default"), 30),
                "no entry is fitted");

        assertHolds(forbids, false, RenderState.onGun(Set.of(), Set.of("arg_sights_default"), 30),
                "one forbidden entry is fitted, so the condition does not hold");
        assertHolds(forbids, true, RenderState.onGun(Set.of(), Set.of("arg_grips_default"), 30),
                "none of the forbidden entries is fitted");
    }

    @Test
    void theDoesNotSupportsSpellingIsAcceptedAsAnAlias() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"does_not_supports_attachment_tag_groups": "arg_scope_default",
                                           "does_not_supports_attachment": "arg_pack:dmr_default_scope_tooltip.json"}}]}
                """), CONTEXT, report);

        assertNotNull(feature);
        PartCondition when = feature.rules().get(0).when();
        assertEquals(Set.of("arg_scope_default"), when.supportedGroups(),
                "the alias declares the same tag group as the canonical key");
        assertEquals(Set.of("arg_pack:dmr_default_scope_tooltip.json"), when.declaredAttachmentIds());
        assertHolds(when, true, RenderState.onGun(Set.of(), Set.of("arg_grips_default"), 30));
        assertHolds(when, false, RenderState.onGun(Set.of(), Set.of("arg_scope_default"), 30));
        assertHolds(when, false, RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"), Set.of(), 30));
        assertEquals(0, report.count(Severity.WARNING), "an accepted alias is not a finding");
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

    @Test
    void anUnparseableAmmoExpressionIsReportedOnceAndTheRuleIsSkipped() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"ammo_count": "ammoCount is empty"}}]}
                """), CONTEXT, report);

        assertNotNull(feature, "the feature itself is usable; only the one rule is dropped");
        assertTrue(feature.isEmpty(), "a rule that cannot be evaluated must not hide geometry");
        assertEquals(1, report.count(Severity.WARNING));
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void aWronglyTypedNewConditionIsReportedOnceAndTheRuleIsSkipped() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parse(object("""
                {"model_parts": [{"part_name": "sights", "visible": false,
                                  "when": {"supports_attachment": 7}},
                                 {"part_name": "sights", "visible": false,
                                  "when": {"ammo_count": true}}]}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertTrue(feature.isEmpty());
        assertEquals(2, report.count(Severity.WARNING), "one finding per unusable rule");
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void aGunKeepsTheRulesAboutItsOwnAttachmentsAndAmmunition() {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.parseForGun(object("""
                {
                  "model_parts": [
                    {"part_name": "reticle", "visible": false,
                     "when": {"is_attached_to_the_weapon": true}},
                    {"part_name": "sights", "visible": false,
                     "when": {"supports_attachment_tag_groups": "arg_scope_default",
                              "ammo_count": "ammoCount > 0"}}
                  ]
                }
                """), CONTEXT, report);

        assertNotNull(feature);
        assertEquals(1, feature.rules().size(), "the gun keeps the rule about its own attachments and ammunition");
        assertEquals("sights", feature.rules().get(0).partName());
        assertTrue(feature.rules().get(0).when().usesLiveState());
        assertEquals(1, report.count(Severity.WARNING), "one warning per definition, for the dropped rule");
    }

    @Test
    void theShippedDmrSightsRuleIsHiddenOnlyWhileAnOpticIsFitted() {
        // The exact rule the shipped DMR carries, read through the real JSONC reader so its comments are part of the
        // document, and evaluated against the two configurations the game presents.
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.gunFromDocument(object("""
                {
                  "advanced_features": [
                    {"feature_type": "model_part_visibility",
                     "model_parts": [
                       {"part_name": "sights", "visible": false,
                        "when": {"supports_attachment_tag_groups": "arg_scope_default"}}
                     ]}
                  ]
                }
                """), "arg_default_pack", "m100_dmr.json", new ValidationReport());

        assertNotNull(feature);
        PartCondition when = feature.rules().get(0).when();
        assertEquals(Set.of("arg_scope_default"), when.supportedGroups());
        assertHolds(when, true, RenderState.onGun(Set.of("arg_pack:dmr_default_scope_tooltip.json"),
                Set.of("arg_scope_default"), 30), "with the optic fitted the condition holds");
        assertHolds(when, false, RenderState.onGun(Set.of(), Set.of(), 30),
                "with nothing fitted the condition does not hold");
    }

    private static void assertHolds(PartCondition condition, boolean expected, RenderState state) {
        assertHolds(condition, expected, state, "condition truth");
    }

    private static void assertHolds(PartCondition condition, boolean expected, RenderState state, String message) {
        assertEquals(expected ? PartCondition.Truth.TRUE : PartCondition.Truth.FALSE, condition.evaluate(state),
                message);
    }

    private static JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSONC: " + e.describe(), e);
        }
    }
}
