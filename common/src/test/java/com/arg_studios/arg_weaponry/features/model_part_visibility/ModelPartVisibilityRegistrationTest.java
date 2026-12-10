package com.arg_studios.arg_weaponry.features.model_part_visibility;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AttachmentFeatures;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionDefinition;
import com.arg_studios.arg_weaponry.weapon.ammo.AmmunitionDefinitionParser;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The feature is registered for the three content kinds it applies to: attachments, ammunition and guns.
 *
 * <p>An attachment reaches it through the shared {@code advanced_features} registry - the same one {@code Aiming} and
 * {@code scope_view} use - and ammunition through its own definition parser. Both carry the parsed rules with the
 * definition, which is what lets a renderer ask the resolver instead of reading JSON.</p>
 */
class ModelPartVisibilityRegistrationTest {

    private static final ResourceId ATTACHMENT_FILE = new ResourceId("arg_pack", "attachments/scopes/test_scope");

    @Test
    void theTypeIsRegisteredLikeTheOtherFeatures() {
        assertTrue(AttachmentFeatures.isKnown(ModelPartVisibilityFeature.TYPE),
                "an attachment's 'advanced_features' array resolves the type");
        assertTrue(AttachmentFeatures.registeredTypes().contains(ModelPartVisibilityFeature.TYPE));
        assertTrue(AttachmentFeatures.DOCUMENTED_TYPES.contains(ModelPartVisibilityFeature.TYPE));
    }

    @Test
    void anAttachmentCarriesTheParsedFeature() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition definition = new AttachmentDefinitionParser("arg_pack",
                "assets/arg_pack/weapons_registry/attachments/scopes/test_scope.json", ATTACHMENT_FILE, report)
                .parse(object("""
                        {
                          "attachment_name": "test_scope",
                          "attachment_id": "arg_pack:test_scope",
                          "type": "attachment",
                          "attachment_category": "scope",
                          "advanced_features": [
                            // the comments a shipped content file carries are fine
                            {"feature_type": "scope_view", "overlay_bone": "scope_overlay"},
                            {"feature_type": "model_part_visibility",
                             "model_parts": [
                               {"part_name": "scope_overlay", "visible": false,
                                "when": {"is_attached_to_the_weapon": false}}
                             ]}
                          ]
                        }
                        """));

        assertNotNull(definition);
        List<AttachmentFeature> features = definition.features();
        assertEquals(2, features.size(), "the new type parses alongside the existing ones");
        ModelPartVisibilityFeature visibility = definition.feature(ModelPartVisibilityFeature.class);
        assertNotNull(visibility, "and is exposed as its own type, not as one of the existing features");
        assertEquals(1, visibility.rules().size());
        assertEquals("scope_overlay", visibility.rules().get(0).partName());
        assertEquals(0, report.count(Severity.WARNING), report.diagnostics().toString());
    }

    @Test
    void anAttachmentWithoutTheFeatureIsUnchanged() {
        AttachmentDefinition definition = new AttachmentDefinitionParser("arg_pack",
                "assets/arg_pack/weapons_registry/attachments/scopes/plain.json", ATTACHMENT_FILE,
                new ValidationReport()).parse(object("""
                        {
                          "attachment_name": "plain",
                          "attachment_id": "arg_pack:plain",
                          "type": "attachment",
                          "attachment_category": "muzzle"
                        }
                        """));

        assertNotNull(definition);
        assertTrue(definition.features().isEmpty());
        assertNull(definition.feature(ModelPartVisibilityFeature.class));
    }

    @Test
    void ammunitionCarriesTheParsedFeature() {
        AmmunitionDefinitionParser parser = new AmmunitionDefinitionParser("arg_pack", "ammunition/test_ammo.json",
                new ResourceId("arg_pack", "ammunition/test_ammo"), new ValidationReport());
        AmmunitionDefinition definition = parser.parse(object("""
                {
                  "ammo_name": "test_ammo",
                  "ammo_id": "arg_pack:test_ammo",
                  "type": "ammo",
                  "advanced_features": [
                    {"feature_type": "model_part_visibility",
                     "model_parts": [{"part_name": "casing", "visible": false,
                                      "when": {"is_attached_to_the_weapon": false}}]}
                  ]
                }
                """));

        assertNotNull(definition);
        assertTrue(definition.hasModelPartVisibility());
        ModelPartVisibilityFeature visibility = definition.modelPartVisibility();
        assertNotNull(visibility);
        assertEquals("casing", visibility.rules().get(0).partName());
    }

    @Test
    void ammunitionWithoutTheFeatureIsUnchanged() {
        AmmunitionDefinitionParser parser = new AmmunitionDefinitionParser("arg_pack", "ammunition/plain.json",
                new ResourceId("arg_pack", "ammunition/plain"), new ValidationReport());
        AmmunitionDefinition definition = parser.parse(object("""
                {"ammo_name": "plain", "ammo_id": "arg_pack:plain", "type": "ammo"}
                """));

        assertNotNull(definition);
        assertNull(definition.modelPartVisibility());
        assertFalse(definition.hasModelPartVisibility());
    }

    private static JsonObject object(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSONC: " + e.describe(), e);
        }
    }
}
