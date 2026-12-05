package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibility;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * Compatibility through tag groups, with several groups on either side.
 *
 * <p>The rule is "at least one shared group", expressed by {@code AttachmentCompatibilityPolicy#allowsExplicitly}, so these
 * cases pin the multi-group behaviour that the JSON already accepts: an attachment may belong to many groups, a weapon may
 * support many, and any single overlap is enough - while the connector still has to exist and the category rule still applies</n * to a permissive host.</p>
 */
class AttachmentGroupCompatibilityTest {

    private static final List<String> WEAPON_SLOTS = List.of("stock", "scope", "muzzle");

    private static AttachmentDefinition scope(String id, List<String> groups) {
        return AttachmentRegistryTest.definition(id, "scope", groups);
    }

    private static AttachmentDefinition scope(String id, String group) {
        return scope(id, List.of(group));
    }

    @Test
    void oneGroupOnEachSideMatches() {
        AttachmentCompatibilityPolicy weapon = AttachmentCompatibilityPolicy.of(List.of(),
                List.of("arg_scope_default"));

        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentCompatibility.evaluate(scope("dmr_scope", "arg_scope_default"), "scope", weapon));
    }

    @Test
    void anAttachmentMayBelongToSeveralGroups() {
        AttachmentCompatibilityPolicy weapon = AttachmentCompatibilityPolicy.of(List.of(),
                List.of("arg_precision_optics"));

        AttachmentDefinition attachment = scope("dmr_scope",
                List.of("arg_scope_default", "arg_precision_optics", "arg_dmr_attachments"));

        assertEquals(3, attachment.groups().size(), "every declared group is kept");
        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentCompatibility.evaluate(attachment, "scope", weapon),
                "matching through the second of three groups is enough");
    }

    @Test
    void aWeaponMaySupportSeveralGroups() {
        AttachmentCompatibilityPolicy weapon = AttachmentCompatibilityPolicy.of(List.of(),
                List.of("arg_scope_default", "arg_precision_optics", "arg_dmr_attachments"));

        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentCompatibility.evaluate(scope("dmr_scope", "arg_dmr_attachments"), "scope", weapon));
        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentCompatibility.evaluate(scope("acog", "arg_precision_optics"), "scope", weapon));
    }

    @Test
    void anySharedGroupIsEnoughAndNoneIsRefused() {
        AttachmentCompatibilityPolicy weapon = AttachmentCompatibilityPolicy.of(List.of(),
                List.of("arg_scope_default"));

        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentCompatibility.evaluate(scope("x", List.of("other", "arg_scope_default")), "scope", weapon));
        assertEquals(AttachmentVerdict.HOST_POLICY_REJECTED,
                AttachmentCompatibility.evaluate(scope("y", List.of("other", "another")), "scope", weapon),
                "a selective weapon refuses an attachment it does not name and does not share a group with");
    }

    @Test
    void aDirectIdIsStillAcceptedWithoutAnyGroup() {
        AttachmentCompatibilityPolicy weapon = AttachmentCompatibilityPolicy.of(
                List.of("arg_pack:dmr_scope"), List.of("arg_scope_default"));

        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentCompatibility.evaluate(scope("dmr_scope", List.of()), "scope", weapon),
                "naming the attachment explicitly keeps working exactly as before");
    }

    @Test
    void aMatchingGroupDoesNotOverrideTheConnectorRule() {
        AttachmentDefinition attachment = scope("dmr_scope", "arg_scope_default");
        // The attachment model exposes ac_scope only, so the muzzle connector cannot take it even though the group matches.
        AttachmentAuthority.Result result = AttachmentAuthority.install(AttachmentTree.EMPTY, attachment,
                AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_scope_default")), WEAPON_SLOTS,
                List.of("scope"), "muzzle", AttachmentLimits.defaults());

        assertFalse(result.accepted(), "a shared group never substitutes for the physical connector");
        assertEquals(AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING, result.verdict());
        assertTrue(result.tree().isEmpty());
    }

    @Test
    void theConnectorSlotStillHasToBelongToTheWeapon() {
        AttachmentAuthority.Result result = AttachmentAuthority.install(AttachmentTree.EMPTY,
                scope("dmr_scope", "arg_scope_default"),
                AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_scope_default")), List.of("muzzle"),
                List.of("scope"), "scope", AttachmentLimits.defaults());

        assertEquals(AttachmentVerdict.CONNECTOR_NOT_FOUND, result.verdict());
    }

    @Test
    void theAuthorityAcceptsASharedGroupAndStoresTheTree() {
        AttachmentAuthority.Result result = AttachmentAuthority.install(AttachmentTree.EMPTY,
                scope("dmr_scope", List.of("unrelated", "arg_scope_default")),
                AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_scope_default")), WEAPON_SLOTS,
                List.of("scope"), "scope", AttachmentLimits.defaults());

        assertTrue(result.accepted());
        assertEquals(AttachmentVerdict.ACCEPTED, result.verdict());
        assertEquals(1, result.tree().size());
        assertEquals("scope", result.tree().installs().get(0).path());
    }

    @Test
    void theServerSideRejectionLeavesTheTreeUntouched() {
        AttachmentTree before = AttachmentTree.EMPTY;

        AttachmentAuthority.Result result = AttachmentAuthority.install(before, scope("dmr_scope", "arg_other_group"),
                AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_scope_default")), WEAPON_SLOTS,
                List.of("scope"), "scope", AttachmentLimits.defaults());

        assertFalse(result.accepted(), "the same authority the server uses refuses the incompatible group");
        assertEquals(AttachmentVerdict.HOST_POLICY_REJECTED, result.verdict());
        assertTrue(result.tree().isEmpty(), "and the weapon keeps exactly what it had");
        assertEquals(before, result.tree());
    }

    @Test
    void aPermissiveWeaponStillAcceptsByCategoryAlone() {
        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentCompatibility.evaluate(
                scope("plain_scope", List.of("whatever")), "scope", AttachmentCompatibilityPolicy.permissive()));
    }
}
