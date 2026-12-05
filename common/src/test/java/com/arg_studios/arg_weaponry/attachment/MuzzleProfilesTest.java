package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfile;
import com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfiles;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.Set;

/**
 * From an installed tree to the effective profile and the equipped groups.
 *
 * <p>These are the two reads the firing path performs, and they are what makes an installation or a removal take effect on
 * the very next shot: nothing is cached, so the tree is the single source of truth.</p>
 */
class MuzzleProfilesTest {

    @Test
    void anInstalledSuppressorAppliesAndItsRemovalRevertsImmediately() {
        AttachmentRegistry registry = AttachmentRegistryTest.registry(suppressor(), grip());
        AttachmentTree fitted = AttachmentTree.EMPTY.with(AttachmentInstall.of(suppressorId(), "muzzle"));

        MuzzleProfile profile = MuzzleProfiles.of(fitted, registry);
        assertTrue(profile.silenced());
        assertEquals(23.0, profile.damage(25.0), 1.0E-9);
        assertEquals(Set.of("arg_muzzle_default", "arg_suppressors_default"), MuzzleProfiles.groupsOf(fitted, registry));

        AttachmentTree removed = fitted.without("muzzle");
        assertEquals(MuzzleProfile.NONE, MuzzleProfiles.of(removed, registry),
                "the next shot must read the neutral profile again");
        assertTrue(MuzzleProfiles.groupsOf(removed, registry).isEmpty());
    }

    @Test
    void anAttachmentWithoutTheFeatureKeepsItsGroupButChangesNothing() {
        AttachmentRegistry registry = AttachmentRegistryTest.registry(suppressor(), grip());
        AttachmentTree fitted = AttachmentTree.EMPTY.with(AttachmentInstall.of(gripId(), "underbarrel"));

        assertEquals(MuzzleProfile.NONE, MuzzleProfiles.of(fitted, registry));
        assertEquals(Set.of("arg_grip_default"), MuzzleProfiles.groupsOf(fitted, registry),
                "the conditional sound feature asks about fitted groups, whatever the attachment does");
    }

    @Test
    void anInstallWhoseDefinitionNoLongerResolvesContributesNothing() {
        AttachmentRegistry registry = AttachmentRegistryTest.registry(suppressor());
        AttachmentTree stale = AttachmentTree.EMPTY.with(
                AttachmentInstall.of(new ResourceId("arg_pack", "gone"), "muzzle"));

        assertEquals(MuzzleProfile.NONE, MuzzleProfiles.of(stale, registry));
        assertFalse(MuzzleProfiles.of(null, null).silenced());
        assertTrue(MuzzleProfiles.groupsOf(AttachmentTree.EMPTY, registry).isEmpty());
    }

    @Test
    void theExistingAuthorityAcceptsTheDeviceOnItsSlotAndRefusesIncompatibleOnes() {
        // A weapon that declares the suppressor group, exactly like the shipped DMR document does.
        com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy policy =
                com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility.of(parse("""
                        {"supported_attachment_tag_groups": ["arg_suppressors_default"]}
                        """)).policy();
        java.util.List<String> hostSlots = java.util.List.of("scope", "muzzle");
        java.util.List<String> deviceSlots = java.util.List.of("muzzle");

        assertEquals(com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict.ACCEPTED,
                com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority.check(AttachmentTree.EMPTY,
                        suppressor(), policy, hostSlots, deviceSlots, "muzzle",
                        com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits.defaults()),
                "a muzzle device goes on the muzzle slot");

        assertEquals(com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING,
                com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority.check(AttachmentTree.EMPTY,
                        suppressor(), policy, hostSlots, deviceSlots, "scope",
                        com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits.defaults()),
                "and never on the optic slot: its model exposes no connector for it");

        assertEquals(com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict.HOST_POLICY_REJECTED,
                com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority.check(AttachmentTree.EMPTY,
                        definition("other_muzzle", "muzzle", "[\"arg_other_default\"]", "\"attachment_description\": \"x\""),
                        policy, hostSlots, deviceSlots, "muzzle",
                        com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits.defaults()),
                "a muzzle device in a group this weapon does not accept is refused by the host's own policy");
    }

    private static ResourceId suppressorId() {
        return new ResourceId("arg_pack", "arg_suppressor");
    }

    private static ResourceId gripId() {
        return new ResourceId("arg_pack", "skeleton_grip");
    }

    private static AttachmentDefinition suppressor() {
        return definition("arg_suppressor", "muzzle", """
                ["arg_muzzle_default", "arg_suppressors_default"]""", """
                "advanced_features": [
                  {"feature_type": "muzzles", "suppressor": true, "show_muzzle_flash": false,
                   "use_suppressor_sound": true,
                   "modifiers": {"damage_multiplier": 0.92}}
                ]""");
    }

    private static AttachmentDefinition grip() {
        return definition("skeleton_grip", "underbarrel", """
                ["arg_grip_default"]""", "\"attachment_description\": \"a grip\"");
    }

    private static AttachmentDefinition definition(String id, String category, String groups, String extra) {
        String json = "{\"attachment_name\": \"" + id + "\", \"attachment_id\": \"arg_pack:" + id + "\","
                + " \"attachment_category\": \"" + category + "\", \"attachment_tag_groups\": " + groups + ","
                + extra + "}";
        try {
            return new AttachmentDefinitionParser("arg_pack", "attachments/x/" + id + ".json",
                    new ResourceId("arg_pack", "attachments/x/" + id),
                    new ValidationReport()).parse(JsoncReader.parse(json).getAsJsonObject());
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }

    private static com.google.gson.JsonObject parse(String json) {
        try {
            return JsoncReader.parse(json).getAsJsonObject();
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
