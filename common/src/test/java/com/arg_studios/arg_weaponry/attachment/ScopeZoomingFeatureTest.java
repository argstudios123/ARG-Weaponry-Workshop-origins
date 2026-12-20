package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.core.PackDiagnostic;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.aiming.ScopeZoomEasing;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * The scope-side {@code Aiming} schema: the shipped optic, the new zoom-transition fields, and every malformed shape
 * a pack can write.
 *
 * <p>The integration case parses the real {@code dmr_default_scope.json} from the mod's resources and demands zero
 * warnings and zero errors. The rest of the cases pin the padding rules, the nested-type fallbacks and the compact
 * constructor's defensive normalisation.</p>
 */
class ScopeZoomingFeatureTest {

    private static final String SHIPPED_SCOPE = ShippedPackFixture.BUNDLED_PACK
            + "/assets/arg_pack/weapons_registry/attachments/scopes/dmr_default_scope.json";

    private static final String ATTACHMENT_ID = "arg_pack:dmr_default_scope";

    private static final FeatureContext CONTEXT = new FeatureContext("arg_pack",
            "assets/arg_pack/weapons_registry/attachments/scopes/x.json", "$.advanced_features[0]", ATTACHMENT_ID);

    @Test
    void theShippedScopeParsesWithZeroWarningsAndZeroErrors() throws Exception {
        String text;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(SHIPPED_SCOPE)) {
            assertNotNull(in, "the shipped scope is on the test classpath: " + SHIPPED_SCOPE);
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        JsonObject document = JsoncReader.parse(text).getAsJsonObject();
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = new AttachmentDefinitionParser(ShippedPackFixture.PACK_ID, SHIPPED_SCOPE,
                new ResourceId("arg_pack", "attachments/scopes/dmr_default_scope"), report).parse(document);

        assertNotNull(definition);
        assertEquals(0, report.count(Severity.WARNING), () -> "warnings: " + warnings(report));
        assertEquals(0, report.count(Severity.ERROR), () -> "errors: " + errors(report));

        AimingFeature aiming = definition.aiming();
        assertNotNull(aiming);
        assertEquals(List.of(1.1D, 2.0D, 3.0D, 4.0D, 5.0D, 6.0D, 8.0D), aiming.zoomingLevels());
        assertEquals(List.of(0.8D, 0.7D, 0.6D, 0.5D, 0.4D, 0.3D, 0.2D), aiming.sensitivityMultipliers());
        assertEquals(AimingFeature.InputMode.SCROLL, aiming.inputMode());
        assertEquals(220, aiming.transitionDurationMs());
        assertEquals(ScopeZoomEasing.CUBIC_IN, aiming.easingIn());
        assertEquals(ScopeZoomEasing.CUBIC_OUT, aiming.easingOut());
        assertTrue(aiming.interpolateSensitivity());

        assertNotNull(definition.scopeView(), "scope_view still parses after the FeatureContext change");
        assertNotNull(definition.feature(ModelPartVisibilityFeature.class),
                "model_part_visibility still parses after the FeatureContext change");
    }

    @Test
    void missingSensitivityMultipliersDefaultToNeutralAndLogAtInfo() {
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [2, 4, 8]}
                """, report);

        assertNotNull(feature);
        assertEquals(List.of(1.0D, 1.0D, 1.0D), feature.sensitivityMultipliers());
        assertEquals(0, report.count(Severity.WARNING), "an absent optional list is not a warning");
        assertTrue(report.count(Severity.INFO) >= 1, "the default is reported at debug/info");
    }

    @Test
    void aShorterMultiplierArrayPadsWithItsLastValueAndWarns() {
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [2, 4, 8],
                 "aiming_sensitivity_multiplier_levels": [0.8, 0.5]}
                """, report);

        assertNotNull(feature);
        assertEquals(List.of(0.8D, 0.5D, 0.5D), feature.sensitivityMultipliers());
        assertTrue(hasWarning(report, ATTACHMENT_ID), "the warning names the attachment");
        assertTrue(hasWarning(report, "3 zooming_levels"));
        assertTrue(hasWarning(report, "2 aiming_sensitivity_multiplier_levels"));
    }

    @Test
    void aLongerMultiplierArrayIgnoresItsSurplusAndWarns() {
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [2, 4],
                 "aiming_sensitivity_multiplier_levels": [0.8, 0.5, 0.2]}
                """, report);

        assertNotNull(feature);
        assertEquals(List.of(0.8D, 0.5D), feature.sensitivityMultipliers(), "the surplus multiplier is ignored");
        assertTrue(hasWarning(report, ATTACHMENT_ID), "the warning names the attachment");
        assertTrue(hasWarning(report, "2 zooming_levels"));
        assertTrue(hasWarning(report, "3 aiming_sensitivity_multiplier_levels"));
    }

    @Test
    void anEmptyMultiplierArrayPadsWithNeutralAndWarns() {
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [2, 4, 8],
                 "aiming_sensitivity_multiplier_levels": []}
                """, report);

        assertNotNull(feature);
        assertEquals(List.of(1.0D, 1.0D, 1.0D), feature.sensitivityMultipliers());
        assertTrue(hasWarning(report, ATTACHMENT_ID), "the warning names the attachment");
        assertTrue(hasWarning(report, "0 aiming_sensitivity_multiplier_levels"));
    }

    @Test
    void aStringZoomControlsFallsBackToScrollWithAWarning() {
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [2, 4], "zoom_controls": "scroll"}
                """, report);

        assertNotNull(feature, "the typo must not reject the feature");
        assertEquals(AimingFeature.InputMode.SCROLL, feature.inputMode());
        assertTrue(hasWarning(report, "zoom_controls"));
    }

    @Test
    void aNumericZoomTransitionFallsBackToDefaultsWithAWarning() {
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [2, 4], "zoom_transition": 220}
                """, report);

        assertNotNull(feature, "the typo must not reject the feature");
        assertEquals(220, feature.transitionDurationMs());
        assertEquals(ScopeZoomEasing.CUBIC_IN, feature.easingIn());
        assertEquals(ScopeZoomEasing.CUBIC_OUT, feature.easingOut());
        assertTrue(feature.interpolateSensitivity());
        assertTrue(hasWarning(report, "zoom_transition"));
    }

    @Test
    void outOfRangeMultipliersAreClampedAndWarned() {
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [2, 4, 8],
                 "aiming_sensitivity_multiplier_levels": [0.01, 3.0, 0.5]}
                """, report);

        assertNotNull(feature);
        assertEquals(List.of(0.05D, 2.0D, 0.5D), feature.sensitivityMultipliers());
        assertEquals(2, report.count(Severity.WARNING), "one warning per clamped entry");
        assertTrue(hasWarning(report, "clamped to 0.05"));
        assertTrue(hasWarning(report, "clamped to 2.0"));
    }


    @Test
    void unknownEasingNamesFallBackToTheDocumentedDefaultsWithWarnings() {
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [2, 4],
                 "zoom_transition": {"easing_in": "spring", "easing_out": "bounce"}}
                """, report);

        assertNotNull(feature);
        assertEquals(ScopeZoomEasing.CUBIC_IN, feature.easingIn());
        assertEquals(ScopeZoomEasing.CUBIC_OUT, feature.easingOut());
        assertTrue(hasWarning(report, "Unknown easing curve 'spring'"));
        assertTrue(hasWarning(report, "Unknown easing curve 'bounce'"));
    }

    @Test
    void anUnknownInputModeFallsBackToScrollWithAWarning() {
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [2, 4],
                 "zoom_controls": {"input_mode": "press_a_key"}}
                """, report);

        assertNotNull(feature);
        assertEquals(AimingFeature.InputMode.SCROLL, feature.inputMode());
        assertTrue(hasWarning(report, "press_a_key"));
        assertTrue(hasWarning(report, "'scroll' is used"));
    }

    @Test
    void aDroppedZoomLevelAlsoDropsItsMultiplierInsteadOfShiftingTheRest() {
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [0, 2, 4, 2, "x"],
                 "aiming_sensitivity_multiplier_levels": [0.9, 0.8, 0.7, 0.6, 0.5]}
                """, report);

        assertNotNull(feature);
        assertEquals(List.of(2.0D, 4.0D), feature.zoomingLevels());
        assertEquals(List.of(0.8D, 0.7D), feature.sensitivityMultipliers(),
                "the accepted levels keep the multipliers written at their authored indices");
    }

    @Test
    void theCompactConstructorNormalisesADeliberatelyWrongShape() {
        AimingFeature feature = new AimingFeature(List.of(1.0D, 2.0D, 3.0D, 4.0D, 5.0D, 6.0D, 7.0D),
                List.of(0.5D, 0.4D, 0.3D), null, -5, null, null, true, new JsonObject());

        assertEquals(7, feature.sensitivityMultipliers().size());
        assertEquals(List.of(0.5D, 0.4D, 0.3D, 0.3D, 0.3D, 0.3D, 0.3D), feature.sensitivityMultipliers());
        assertEquals(AimingFeature.InputMode.SCROLL, feature.inputMode());
        assertEquals(AimingFeature.DEFAULT_TRANSITION_MS, feature.transitionDurationMs());
        assertEquals(AimingFeature.DEFAULT_EASING_IN, feature.easingIn());
        assertEquals(AimingFeature.DEFAULT_EASING_OUT, feature.easingOut());

        AimingFeature clamped = new AimingFeature(List.of(1.0D, 2.0D), List.of(0.01D, 5.0D), null, 0, null, null,
                false, new JsonObject());
        assertEquals(List.of(0.05D, 2.0D), clamped.sensitivityMultipliers());
        assertEquals(AimingFeature.DEFAULT_TRANSITION_MS, clamped.transitionDurationMs());
        assertFalse(clamped.interpolateSensitivity());
    }

    @Test
    void aMismatchWithoutAnAttachmentIdFallsBackToTheSourceName() {
        FeatureContext context = new FeatureContext("arg_pack", "attachments/scopes/x.json",
                "$.advanced_features[0]");
        ValidationReport report = new ValidationReport();
        AimingFeature feature = feature("""
                {"feature_type": "Aiming", "zooming_levels": [2, 4],
                 "aiming_sensitivity_multiplier_levels": [0.8]}
                """, context, report);

        assertNotNull(feature);
        assertTrue(hasWarning(report, "attachments/scopes/x.json"), "the source path is the fallback label");
    }

    private static AimingFeature feature(String json, ValidationReport report) {
        return feature(json, CONTEXT, report);
    }

    private static AimingFeature feature(String json, FeatureContext context, ValidationReport report) {
        try {
            JsonObject document = JsoncReader.parse(json).getAsJsonObject();
            return AimingFeature.parse(document, context, report);
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }

    private static boolean hasWarning(ValidationReport report, String fragment) {
        return warnings(report).stream().anyMatch(message -> message.contains(fragment));
    }

    private static List<String> warnings(ValidationReport report) {
        return report.diagnostics().stream()
                .filter(diagnostic -> diagnostic.severity() == Severity.WARNING)
                .map(PackDiagnostic::message)
                .toList();
    }

    private static List<String> errors(ValidationReport report) {
        return report.diagnostics().stream()
                .filter(diagnostic -> diagnostic.severity() == Severity.ERROR)
                .map(PackDiagnostic::message)
                .toList();
    }
}

