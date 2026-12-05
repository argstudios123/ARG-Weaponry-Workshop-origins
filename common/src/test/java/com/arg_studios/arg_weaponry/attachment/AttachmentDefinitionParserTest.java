package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategory;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

/**
 * The attachment definition schema: the creator-facing field names, the defaults, and what happens to a broken document.
 */
class AttachmentDefinitionParserTest {

    private static final ResourceId FILE = new ResourceId("arg_pack", "attachments/scopes/dmr_scope");

    /** Exactly the document the design uses, including the capital-I id spelling. */
    private static final String DESIGN_DOCUMENT = """
            {
              "attachment_name": "dmr_scope",
              "attachment_Id": "arg_pack:dmr_scope",
              "type": "Attachment",
              "attachment_category": "scope",
              "attachment_groups": [ "arg_scope_default" ],
              "advanced_features": [
                { "feature_type": "Aiming", "zooming_levels": [1, 4, 8] },
                { "feature_type": "scope_view",
                  "scope_overlay_texture": "textures/gui/dmr_scope_overlay.png",
                  "parallax": true }
              ]
            }
            """;

    @Test
    void theDesignDocumentLoadsExactlyAsWritten() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = parse(DESIGN_DOCUMENT, report);

        assertNotNull(definition);
        assertEquals("dmr_scope", definition.name());
        assertEquals(new ResourceId("arg_pack", "dmr_scope"), definition.id(), "attachment_Id is accepted");
        assertEquals(AttachmentType.ATTACHMENT, definition.type());
        assertEquals(AttachmentCategory.SCOPE, definition.category());
        assertEquals(java.util.List.of("arg_scope_default"), definition.groups());
        assertEquals(2, definition.features().size());

        AimingFeature aiming = definition.aiming();
        assertNotNull(aiming);
        assertEquals(java.util.List.of(1.0, 4.0, 8.0), aiming.zoomingLevels());
        assertEquals(1.0, aiming.baseZoom());
        assertEquals(8.0, aiming.zoomAt(2));

        ScopeViewFeature scopeView = definition.scopeView();
        assertNotNull(scopeView);
        assertEquals("textures/gui/dmr_scope_overlay.png", scopeView.overlayTexture());
        assertEquals(ScopeViewFeature.DEFAULT_BONE, scopeView.overlayBone());
        assertTrue(scopeView.parallax(), "the flag is preserved even though it is not interpreted yet");
        assertTrue(scopeView.sizesFromGeometry());
        assertEquals(0, report.count(Severity.ERROR), "a valid definition must not report an error");
    }

    @Test
    void bothGroupSpellingsAreReadAndMerged() {
        AttachmentDefinition definition = parse("""
                {
                  "attachment_name": "dmr_scope",
                  "attachment_id": "arg_pack:dmr_scope",
                  "attachment_groups": [ "a" ],
                  "attachment_tag_groups": [ "b", "a" ]
                }
                """, new ValidationReport());

        assertNotNull(definition);
        assertEquals(java.util.List.of("a", "b"), definition.groups());
    }

    @Test
    void aModelAndTextureDefaultToTheDefinitionsOwnPath() {
        AttachmentDefinition definition = parse("""
                {"attachment_name": "dmr_scope", "attachment_id": "arg_pack:dmr_scope"}
                """, new ValidationReport());

        assertNotNull(definition);
        assertEquals("arg_pack:attachments/scopes/dmr_scope", definition.model().asString());
        assertEquals("arg_pack:attachments/scopes/dmr_scope", definition.texture().asString());
        assertEquals("scopes", definition.category().id(), "the folder name is the category when nothing is declared");
    }

    @Test
    void anExplicitModelAndTextureWin() {
        AttachmentDefinition definition = parse("""
                {
                  "attachment_name": "dmr_scope",
                  "attachment_id": "arg_pack:dmr_scope",
                  "attachment_model": "arg_pack:attachments/scopes/sassy_scope",
                  "attachment_texture": "arg_pack:attachments/scopes/sassy_scope"
                }
                """, new ValidationReport());

        assertNotNull(definition);
        assertEquals("arg_pack:attachments/scopes/sassy_scope", definition.model().asString());
        assertEquals("arg_pack:attachments/scopes/sassy_scope", definition.texture().asString());
    }

    @Test
    void aMissingNameRejectsTheDefinition() {
        ValidationReport report = new ValidationReport();

        assertNull(parse("{\"attachment_id\": \"arg_pack:x\"}", report), "a name is required");
        assertFalse(report.diagnostics().isEmpty());
    }

    @Test
    void anUnknownTypeRejectsTheDefinition() {
        ValidationReport report = new ValidationReport();

        assertNull(parse("{\"attachment_name\": \"x\", \"type\": \"Ammunition\"}", report));
        assertEquals(1, report.count(Severity.ERROR));
    }

    @Test
    void aMissingIdFallsBackToTheFileIdentityAndSaysSo() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = parse("{\"attachment_name\": \"x\"}", report);

        assertNotNull(definition);
        assertEquals(FILE, definition.id());
        assertEquals(1, report.count(Severity.WARNING));
    }

    @Test
    void theLowerCaseIdWinsWhenBothSpellingsDisagree() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = parse("""
                {"attachment_name": "x", "attachment_id": "arg_pack:one", "attachment_Id": "arg_pack:two"}
                """, report);

        assertNotNull(definition);
        assertEquals("arg_pack:one", definition.idString());
        assertEquals(1, report.count(Severity.WARNING));
    }

    @Test
    void anUnknownFeatureTypeIsSkippedWithAWarning() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = parse("""
                {
                  "attachment_name": "x",
                  "attachment_id": "arg_pack:x",
                  "advanced_features": [ { "feature_type": "Handling", "colour": "red" } ]
                }
                """, report);

        assertNotNull(definition);
        assertTrue(definition.features().isEmpty());
        assertEquals(1, report.count(Severity.WARNING));
        assertEquals(0, report.count(Severity.ERROR), "an unknown feature must not reject the attachment");
    }

    @Test
    void aFeatureWithoutItsConfigurationIsReportedAndSkipped() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = parse("""
                {
                  "attachment_name": "x",
                  "attachment_id": "arg_pack:x",
                  "advanced_features": [
                    { "feature_type": "Aiming" },
                    { "feature_type": "reticle" }
                  ]
                }
                """, report);

        assertNotNull(definition);
        assertTrue(definition.features().isEmpty(), "both features are unusable");
        assertEquals(2, report.count(Severity.ERROR));
    }

    @Test
    void theForegroundRingFlagIsOptionalAndDefaultsToOn() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition defaults = parse("""
                {
                  "attachment_name": "x",
                  "attachment_id": "arg_pack:x",
                  "advanced_features": [
                    { "feature_type": "scope_view", "scope_overlay_texture": "textures/gui/mask.png" }
                  ]
                }
                """, report);

        assertNotNull(defaults);
        com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature plain =
                (com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature)
                        defaults.features().get(0);
        assertTrue(plain.foregroundRing(), "an optic that says nothing keeps the foreground layer");
        assertEquals(0, report.count(Severity.WARNING), "and is not reported for a key it never wrote");

        ValidationReport off = new ValidationReport();
        AttachmentDefinition disabled = parse("""
                {
                  "attachment_name": "x",
                  "attachment_id": "arg_pack:x",
                  "advanced_features": [
                    { "feature_type": "scope_view",
                      "scope_overlay_texture": "textures/gui/mask.png",
                      "foreground_ring": false }
                  ]
                }
                """, off);

        assertNotNull(disabled);
        com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature turnedOff =
                (com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature)
                        disabled.features().get(0);
        assertFalse(turnedOff.foregroundRing(), "a creator can turn the foreground layer off");
        assertEquals(0, off.count(Severity.WARNING), "the key is known, so it is not reported as unknown");
    }

    @Test
    void aMalformedForegroundRingFlagIsReportedAndTreatedAsOn() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = parse("""
                {
                  "attachment_name": "x",
                  "attachment_id": "arg_pack:x",
                  "advanced_features": [
                    { "feature_type": "scope_view",
                      "scope_overlay_texture": "textures/gui/mask.png",
                      "foreground_ring": "sometimes" }
                  ]
                }
                """, report);

        assertNotNull(definition);
        com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature scopeView =
                (com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature)
                        definition.features().get(0);
        assertTrue(scopeView.foregroundRing(), "an unreadable flag falls back to the documented default");
        assertEquals(1, report.count(Severity.WARNING), "and is reported once");
    }

    @Test
    void aScopeWithoutArtworkIsKeptBecauseItsApertureAloneCanBeTheLens() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = parse("""
                {
                  "attachment_name": "x",
                  "attachment_id": "arg_pack:x",
                  "advanced_features": [
                    { "feature_type": "scope_view" }
                  ]
                }
                """, report);

        assertNotNull(definition);
        assertEquals(1, definition.features().size(), "the feature survives: its geometry may open the bore by itself");
        assertEquals(0, report.count(Severity.ERROR), "an optic may have no artwork at all");
    }

    @Test
    void anInvalidZoomLevelIsDroppedAndTheOthersSurvive() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = parse("""
                {
                  "attachment_name": "x",
                  "attachment_id": "arg_pack:x",
                  "advanced_features": [
                    { "feature_type": "Aiming", "zooming_levels": [0, 2, 4, 2, "x"] }
                  ]
                }
                """, report);

        assertNotNull(definition);
        AimingFeature aiming = definition.aiming();
        assertNotNull(aiming);
        assertEquals(java.util.List.of(2.0, 4.0), aiming.zoomingLevels());
        assertFalse(report.diagnostics().isEmpty());
    }

    @Test
    void anUnknownPropertyIsReportedButTheDefinitionLoads() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = parse("""
                {"attachment_name": "x", "attachment_id": "arg_pack:x", "attachment_colour": "purple"}
                """, report);

        assertNotNull(definition);
        assertFalse(report.diagnostics().isEmpty());
    }

    @Test
    void aCustomCategoryIsAccepted() {
        AttachmentDefinition definition = parse("""
                {"attachment_name": "thermal", "attachment_id": "arg_pack:thermal",
                 "attachment_category": "thermal"}
                """, new ValidationReport());

        assertNotNull(definition);
        assertEquals("thermal", definition.category().id());
        assertFalse(definition.category().isDefault());
    }

    private static AttachmentDefinition parse(String json, ValidationReport report) {
        try {
            JsonObject document = JsoncReader.parse(json).getAsJsonObject();
            return new AttachmentDefinitionParser("arg_pack",
                    "assets/arg_pack/weapons_registry/attachments/scopes/x.json", FILE, report).parse(document);
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
