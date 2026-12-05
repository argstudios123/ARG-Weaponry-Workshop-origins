package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.BoneOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.FeatureContext;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ReticleOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ReticleVisibility;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The generic {@code reticle} overlay feature: the documented shape, an arbitrary bone name, and the failure policy.
 *
 * <p>The point of these cases is that nothing here is about a scope: the feature only ever names a texture and a bone, so
 * the same parser serves a weapon model, an optic or a future overlay.</p>
 */
class ReticleOverlayFeatureTest {

    private static final FeatureContext CONTEXT = new FeatureContext("arg_pack", "attachment.json", "$");

    @Test
    void theDocumentedShapeParses() {
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {
                  "feature_type": "reticle",
                  "reticle_overlay": "textures/gui/reticle_overlay.png",
                  "overlay_bone": "reticle"
                }
                """), CONTEXT, new ValidationReport());

        assertNotNull(feature, "the documented object is valid");
        assertEquals(ReticleOverlayFeature.TYPE, feature.type());
        assertEquals("textures/gui/reticle_overlay.png", feature.overlayTexture());
        assertEquals("reticle", feature.overlayBone());
        assertFalse(feature.parallax(), "parallax is opt-in");
        assertEquals(0.0, feature.overlaySize(), "the configured size is zero, so the bone's geometry decides it");
        assertTrue(feature.sizesFromGeometry());
    }

    @Test
    void anyBoneNameIsAccepted() {
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "arg_pack:textures/gui/custom.png", "overlay_bone": "lens_glow"}
                """), CONTEXT, new ValidationReport());

        assertNotNull(feature);
        assertEquals("lens_glow", feature.overlayBone(), "the bone name is creator data, never a fixed list");
        assertEquals("arg_pack:textures/gui/custom.png", feature.overlayTexture(),
                "a full identifier is kept exactly as written for the client to resolve");
    }

    @Test
    void aMissingBoneFallsBackToTheDocumentedDefault() {
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png"}
                """), CONTEXT, new ValidationReport());

        assertNotNull(feature);
        assertEquals(ReticleOverlayFeature.DEFAULT_BONE, feature.overlayBone());
    }

    @Test
    void aMissingTextureIsAnErrorAndYieldsNoFeature() {
        ValidationReport report = new ValidationReport();
        assertNull(ReticleOverlayFeature.parse(object("{\"overlay_bone\": \"reticle\"}"), CONTEXT, report));
        assertEquals(1, report.count(Severity.ERROR), "a reticle that cannot paint anything is a content error");
    }

    @Test
    void anUnknownPropertyIsReportedAndIgnored() {
        ValidationReport report = new ValidationReport();
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "overlay_bone": "reticle", "overlay_glow": true}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertEquals(1, report.count(Severity.WARNING));
    }

    @Test
    void theGlowFlagIsOptionalAndOffWithoutAFinding() {
        ValidationReport report = new ValidationReport();
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "overlay_bone": "reticle"}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertFalse(feature.glow(), "a definition written before the key existed stays shaded");
        assertEquals(0, report.count(Severity.WARNING), "an optional key that is absent is not a finding");
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void anExplicitGlowFlagIsAcceptedWithoutAFinding() {
        ValidationReport report = new ValidationReport();
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "overlay_bone": "reticle", "glow": true}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertTrue(feature.glow(), "a lit reticle is what a reflex sight asks for");
        assertEquals(0, report.count(Severity.WARNING), "'glow' is a documented property, not an unknown one");
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void aMalformedGlowFlagWarnsOnceAndFallsBackToShaded() {
        ValidationReport report = new ValidationReport();
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "overlay_bone": "reticle", "glow": "yes please"}
                """), CONTEXT, report);

        assertNotNull(feature, "a broken flag must not cost the creator the whole overlay");
        assertFalse(feature.glow());
        assertEquals(1, report.count(Severity.WARNING));
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void aReticleIsAimingOnlyWhenTheVisibilityIsAbsent() {
        ValidationReport report = new ValidationReport();
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "overlay_bone": "reticle"}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertEquals(ReticleVisibility.AIMING_ONLY, feature.visibility(), "the documented default");
        assertTrue(feature.aimingOnly(), "so the renderer fades it with the aim transition");
        assertEquals(0, report.count(Severity.WARNING), "an optional key that is absent is not a finding");
    }

    @Test
    void anExplicitAlwaysKeepsTheOldBehaviourWithoutAFinding() {
        ValidationReport report = new ValidationReport();
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "reticle_visibility": "always"}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertEquals(ReticleVisibility.ALWAYS, feature.visibility());
        assertFalse(feature.aimingOnly(), "a reticle that says 'always' is drawn at the hip again");
        assertEquals(0, report.count(Severity.WARNING));
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void theVisibilityIsCaseAndWhitespaceInsensitive() {
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "reticle_visibility": "  ALWAYS  "}
                """), CONTEXT, new ValidationReport());

        assertNotNull(feature);
        assertEquals(ReticleVisibility.ALWAYS, feature.visibility());
    }

    @Test
    void theOnAimingSpellingIsAcceptedAsAnAlias() {
        ValidationReport report = new ValidationReport();
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "reticle_visibility": "on_aiming"}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertEquals(ReticleVisibility.AIMING_ONLY, feature.visibility());
        assertEquals(0, report.count(Severity.WARNING), "'on_aiming' is an accepted spelling, not a finding");
    }

    @Test
    void anUnknownVisibilityWarnsOnceAndFallsBackToAimingOnly() {
        ValidationReport report = new ValidationReport();
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "reticle_visibility": "sometimes"}
                """), CONTEXT, report);

        assertNotNull(feature, "an unusable value must not cost the creator the whole overlay");
        assertEquals(ReticleVisibility.AIMING_ONLY, feature.visibility());
        assertTrue(feature.aimingOnly());
        assertEquals(1, report.count(Severity.WARNING));
        assertEquals(0, report.count(Severity.ERROR));
    }

    @Test
    void aNonStringVisibilityIsTreatedAsMissing() {
        ValidationReport report = new ValidationReport();
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "reticle_visibility": 3}
                """), CONTEXT, report);

        assertNotNull(feature);
        assertEquals(ReticleVisibility.DEFAULT, feature.visibility());
        assertEquals(1, report.count(Severity.WARNING));
    }

    @Test
    void anOversizedQuadIsClamped() {
        ReticleOverlayFeature feature = ReticleOverlayFeature.parse(object("""
                {"reticle_overlay": "textures/gui/x.png", "overlay_size": 4096}
                """), CONTEXT, new ValidationReport());

        assertNotNull(feature);
        assertEquals(ReticleOverlayFeature.MAX_OVERLAY_SIZE, feature.overlaySize());
        assertFalse(feature.sizesFromGeometry());
    }

    @Test
    void theFeatureBecomesAGenericOverlayOnTheDefinition() {
        com.arg_studios.arg_weaponry.weapon.ResourceId file =
                new com.arg_studios.arg_weaponry.weapon.ResourceId("arg_pack", "attachments/optics/custom_optic");
        AttachmentDefinition definition = new com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser(
                "arg_pack", "assets/arg_pack/weapons_registry/attachments/optics/custom_optic.json", file,
                new ValidationReport()).parse(object("""
                {
                  "attachment_name": "custom_optic",
                  "attachment_id": "arg_pack:custom_optic",
                  "type": "attachment",
                  "attachment_category": "any_category",
                  "advanced_features": [
                    {"feature_type": "reticle", "reticle_overlay": "textures/gui/x.png", "overlay_bone": "lens"}
                  ]
                }
                """));

        assertNotNull(definition);
        List<BoneOverlayFeature> overlays = definition.overlays();
        assertEquals(1, overlays.size(), "the definition exposes it through the shared overlay list");
        assertEquals("lens", overlays.get(0).overlayBone());
        assertNull(definition.scopeView(), "a 'reticle' feature is not a 'scope_view' feature");
        assertEquals("any_category", definition.category().id(), "no category is privileged by the feature");
    }

    private static com.google.gson.JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
