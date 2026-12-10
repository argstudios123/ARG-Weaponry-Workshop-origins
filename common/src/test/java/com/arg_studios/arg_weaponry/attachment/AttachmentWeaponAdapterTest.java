package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.aiming.AttachmentAimZoom;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The two adapters between the attachment subsystem and the weapon data: the weapon's compatibility document and the
 * magnification an installed scope contributes to the existing aiming system.
 */
class AttachmentWeaponAdapterTest {

    @Test
    void theWeaponsAttachmentKeysAreReadFromItsDocument() {
        WeaponAttachmentCompatibility configuration = WeaponAttachmentCompatibility.of(
                json("""
                        {
                          "weapon_name": "m100_dmr",
                          "supported_attachment_tag_groups": [ "arg_scope_default" ],
                          "supported_attachments": [ "arg_pack:dmr_scope" ],
                          "default_attachments": [ "arg_pack:dmr_scope" ],
                          "default_attachment_tag_groups": [ "arg_scope_default" ]
                        }
                        """));

        assertFalse(configuration.policy().isPermissive());
        assertEquals(List.of("arg_pack:dmr_scope"), configuration.defaultAttachments());
        assertEquals(List.of("arg_scope_default"), configuration.defaultGroups());
        assertTrue(configuration.policy().allowsExplicitly(scopeDefinition()));
    }

    @Test
    void aWeaponThatDeclaresNothingIsPermissive() {
        WeaponAttachmentCompatibility configuration =
                WeaponAttachmentCompatibility.of((com.google.gson.JsonObject) null);

        assertTrue(configuration.policy().isPermissive());
        assertTrue(configuration.defaultAttachments().isEmpty());
        assertEquals(AttachmentCompatibilityPolicy.permissive(), configuration.policy());
    }

    @Test
    void theInstalledScopeSuppliesTheAimZoom() {
        AttachmentRegistry registry = registry();
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(id("dmr_scope"), "scope"));

        assertEquals(1.0, AttachmentAimZoom.zoomFor(tree, registry), 1.0E-9);
        assertEquals(3, AttachmentAimZoom.levelCount(tree, registry));
        assertNotNull(AttachmentAimZoom.aimingFor(tree, registry));
    }

    @Test
    void aWeaponWithoutAnOpticalAttachmentKeepsItsOwnZoom() {
        AttachmentRegistry registry = registry();

        assertEquals(0.0, AttachmentAimZoom.zoomFor(AttachmentTree.EMPTY, registry), 1.0E-9);
        assertEquals(0, AttachmentAimZoom.levelCount(AttachmentTree.EMPTY, registry));
        assertNull(AttachmentAimZoom.aimingFor(AttachmentTree.EMPTY, registry));
    }

    @Test
    void theShallowestOpticalAttachmentDecides() {
        AttachmentRegistry registry = registry();
        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(id("dmr_scope"), "scope"))
                .with(AttachmentInstall.of(id("red_dot"), "scope/red_dot"));

        assertEquals(1.0, AttachmentAimZoom.zoomFor(tree, registry), 1.0E-9,
                "the scope (depth 1) is the primary optic, not the nested sight");
    }

    private static AttachmentDefinition scopeDefinition() {
        return new AttachmentDefinitionParser("arg_pack", "attachments/scopes/skeleton_grip_tooltip.json",
                new ResourceId("arg_pack", "attachments/scopes/dmr_scope"), new ValidationReport()).parse(
                json("""
                        {"attachment_name": "dmr_scope", "attachment_id": "arg_pack:dmr_scope",
                         "attachment_category": "scope", "attachment_groups": [ "arg_scope_default" ]}
                        """));
    }

    private static AttachmentRegistry registry() {
        ValidationReport report = new ValidationReport();
        AttachmentDefinition scope = new AttachmentDefinitionParser("arg_pack", "attachments/scopes/skeleton_grip_tooltip.json",
                new ResourceId("arg_pack", "attachments/scopes/dmr_scope"), report).parse(json("""
                        {"attachment_name": "dmr_scope", "attachment_id": "arg_pack:dmr_scope",
                         "attachment_category": "scope",
                         "advanced_features": [ { "feature_type": "Aiming", "zooming_levels": [1, 4, 8] } ]}
                        """));
        AttachmentDefinition sight = new AttachmentDefinitionParser("arg_pack", "attachments/sights/red_dot.json",
                new ResourceId("arg_pack", "attachments/sights/red_dot"), report).parse(json("""
                        {"attachment_name": "red_dot", "attachment_id": "arg_pack:red_dot",
                         "attachment_category": "red_dot",
                         "advanced_features": [ { "feature_type": "Aiming", "zooming_levels": [8] } ]}
                        """));
        return AttachmentRegistry.of(List.of(
                new AttachmentLoadResult.LoadedAttachment(AttachmentRegistryTest.pack(), scope),
                new AttachmentLoadResult.LoadedAttachment(AttachmentRegistryTest.pack(), sight)), report);
    }

    /**
     * @param json a JSON document
     * @return the parsed object
     */
    private static com.google.gson.JsonObject json(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }

    private static ResourceId id(String path) {
        return new ResourceId("arg_pack", path);
    }
}
