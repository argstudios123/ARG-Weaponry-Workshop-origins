package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibility;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The compatibility schema and the authoritative install/remove rules, including the two independent limits.
 */
class AttachmentAuthorityTest {

    /** The connectors the test attachments themselves expose. */
    private static final List<String> ATTACHMENT_SLOTS = List.of("scope", "red_dot", "barrel");

    private static final List<String> WEAPON_SLOTS = List.of("scope", "muzzle", "underbarrel", "magazine", "stock", "barrel");

    @Test
    void aCategoryMatchingTheSlotIsAcceptedByAPermissiveHost() {
        AttachmentDefinition scope = scope("dmr_scope", "scope");

        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentCompatibility.evaluate(scope, "scope",
                AttachmentCompatibilityPolicy.permissive()));
        assertEquals(AttachmentVerdict.SLOT_MISMATCH, AttachmentCompatibility.evaluate(scope, "muzzle",
                AttachmentCompatibilityPolicy.permissive()));
    }

    @Test
    void aCustomCategoryIsAPlainSlotName() {
        AttachmentDefinition thermal = scope("thermal_camera", "thermal");

        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentCompatibility.evaluate(thermal, "thermal",
                AttachmentCompatibilityPolicy.permissive()));
    }

    @Test
    void aGroupMakesAnOtherwiseIncompatibleAttachmentAccepted() {
        AttachmentDefinition oddScope = AttachmentRegistryTest.definition("dmr_scope", "scope",
                List.of("arg_scope_default"));
        AttachmentCompatibilityPolicy host =
                AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_scope_default"));

        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentCompatibility.evaluate(oddScope, "muzzle", host));
    }

    @Test
    void aSelectiveHostRejectsAnAttachmentItDoesNotName() {
        AttachmentDefinition scope = scope("dmr_scope", "scope");
        AttachmentCompatibilityPolicy host = AttachmentCompatibilityPolicy.of(
                List.of("arg_pack:reflex_sight"), List.of());

        assertEquals(AttachmentVerdict.HOST_POLICY_REJECTED, AttachmentCompatibility.evaluate(scope, "scope", host));
        assertFalse(host.isPermissive());
    }

    @Test
    void anInstallOnTheWeaponLandsInTheTree() {
        AttachmentAuthority.Result result = AttachmentAuthority.install(AttachmentTree.EMPTY,
                scope("dmr_scope", "scope"), AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS,
                ATTACHMENT_SLOTS, "scope", AttachmentLimits.defaults());

        assertTrue(result.accepted());
        assertEquals(1, result.tree().size());
        assertEquals("scope", result.tree().installs().get(0).path());
    }

    @Test
    void aSlotTheModelDoesNotOfferIsRefused() {
        AttachmentAuthority.Result result = AttachmentAuthority.install(AttachmentTree.EMPTY,
                scope("dmr_scope", "scope"), AttachmentCompatibilityPolicy.permissive(), List.of("muzzle"),
                ATTACHMENT_SLOTS, "scope", AttachmentLimits.defaults());

        assertEquals(AttachmentVerdict.CONNECTOR_NOT_FOUND, result.verdict());
        assertTrue(result.tree().isEmpty());
    }

    @Test
    void aNestedAttachmentNeedsItsHostToExist() {
        AttachmentAuthority.Result result = AttachmentAuthority.install(AttachmentTree.EMPTY,
                scope("red_dot", "red_dot"), AttachmentCompatibilityPolicy.permissive(), List.of("red_dot"),
                List.of("red_dot"), "scope/red_dot", AttachmentLimits.defaults());

        assertEquals(AttachmentVerdict.UNKNOWN_HOST, result.verdict());
    }

    private static AttachmentDefinition scope(String id, String category) {
        return AttachmentRegistryTest.definition(id, category, List.of());
    }

    @Test
    void nestedInstallationsSurviveAndRemovalTakesTheWholeSubtree() {
        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(id("dmr_scope"), "scope"))
                .with(AttachmentInstall.of(id("red_dot"), "scope/red_dot"))
                .with(AttachmentInstall.of(id("killflash"), "scope/red_dot/killflash"));

        assertEquals(3, tree.size());
        assertEquals(3, tree.depth());
        assertEquals(List.of("scope", "scope/red_dot", "scope/red_dot/killflash"),
                tree.installs().stream().map(AttachmentInstall::path).toList());

        AttachmentAuthority.Result removed = AttachmentAuthority.remove(tree, "scope");
        assertTrue(removed.accepted());
        assertTrue(removed.tree().isEmpty(), "the dependents go with their host");

        assertEquals(AttachmentVerdict.NOT_INSTALLED, AttachmentAuthority.remove(tree, "muzzle").verdict());
    }

    @Test
    void removingOneOpticLeavesEveryOtherInstallationAlone() {
        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(id("dmr_scope"), "scope"))
                .with(AttachmentInstall.of(id("suppressor"), "muzzle"))
                .with(AttachmentInstall.of(id("heavy_stock"), "stock"));

        AttachmentAuthority.Result removed = AttachmentAuthority.remove(tree, "scope");

        assertTrue(removed.accepted());
        assertEquals(List.of("muzzle", "stock"),
                removed.tree().installs().stream().map(AttachmentInstall::path).toList(),
                "only the requested slot is cleared; the muzzle and the stock stay installed");
        assertEquals(2, removed.tree().size());
        assertEquals(tree, AttachmentAuthority.remove(tree, "scope").tree().with(
                        AttachmentInstall.of(id("dmr_scope"), "scope")),
                "removal is a pure tree operation");
    }

    @Test
    void anAttachmentCannotBeInstalledInsideItself() {
        AttachmentDefinition scope = scope("dmr_scope", "scope");
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(scope.id(), "scope"));

        AttachmentVerdict verdict = AttachmentAuthority.check(tree, scope,
                AttachmentCompatibilityPolicy.permissive(), List.of("scope"), ATTACHMENT_SLOTS, "scope/scope",
                AttachmentLimits.defaults());

        assertEquals(AttachmentVerdict.CYCLE_REJECTED, verdict);
    }

    @Test
    void theTwentyAttachmentLimitCountsEveryLevelAndIsNotADepthLimit() {
        AttachmentLimits limits = AttachmentLimits.configure(20, 30);
        try {
            // Twenty attachments, nested inside one another, so the depth is far beyond what a shallow tree would use.
            AttachmentTree tree = AttachmentTree.EMPTY;
            StringBuilder path = new StringBuilder();
            for (int index = 0; index < 20; index++) {
                if (index == 0) {
                    path.append("scope");
                } else {
                    path.append("/part_").append(index);
                }
                tree = tree.with(AttachmentInstall.of(id("part_" + index), path.toString()));
            }
            assertEquals(20, tree.size());

            AttachmentVerdict verdict = AttachmentAuthority.check(tree, scope("one_more", "barrel"),
                    AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, ATTACHMENT_SLOTS, "barrel", limits);
            assertEquals(AttachmentVerdict.TOTAL_LIMIT_REACHED, verdict,
                    "the total across every level is what the twenty counts, not the depth");
        } finally {
            AttachmentLimits.reset();
        }
    }

    @Test
    void theDepthGuardIsSeparateAndReportedSeparately() {
        AttachmentLimits limits = AttachmentLimits.configure(50, 1);
        try {
            AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(id("dmr_scope"), "scope"));

            assertEquals(AttachmentVerdict.DEPTH_LIMIT_REACHED, AttachmentAuthority.check(tree,
                    scope("red_dot", "scope"), AttachmentCompatibilityPolicy.permissive(), List.of("scope"),
                    List.of("scope"), "scope/scope", limits));
        } finally {
            AttachmentLimits.reset();
        }
        assertEquals(AttachmentLimits.DEFAULT_MAX_TOTAL, AttachmentLimits.current().maxTotal());
        assertEquals(AttachmentLimits.DEFAULT_MAX_DEPTH, AttachmentLimits.current().maxDepth());
    }

    @Test
    void anOccupiedSlotRefusesADifferentAttachmentAndAcceptsTheSameOne() {
        AttachmentDefinition scope = scope("dmr_scope", "scope");
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(scope.id(), "scope"));

        assertEquals(AttachmentVerdict.SLOT_OCCUPIED, AttachmentAuthority.check(tree, scope("reflex_sight", "scope"),
                AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, ATTACHMENT_SLOTS, "scope",
                AttachmentLimits.defaults()));
        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentAuthority.check(tree, scope,
                AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, ATTACHMENT_SLOTS, "scope",
                AttachmentLimits.defaults()));
    }

    @Test
    void anAttachmentWithoutAConnectorForTheSlotIsRefusedEvenWhenTheWeaponNamesIt() {
        AttachmentDefinition scope = AttachmentRegistryTest.definition("dmr_scope", "scope",
                List.of("arg_scope_default"));
        // The shipped weapon names the scope explicitly, which used to make it acceptable on *every* connector.
        AttachmentCompatibilityPolicy naming = AttachmentCompatibilityPolicy.of(
                List.of("arg_pack:dmr_scope"), List.of());

        assertEquals(AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING, AttachmentAuthority.check(AttachmentTree.EMPTY,
                        scope, naming, WEAPON_SLOTS, List.of("scope"), "stock", AttachmentLimits.defaults()),
                "the scope model exposes ac_scope, so it cannot be mounted on the stock connector");
        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentAuthority.check(AttachmentTree.EMPTY, scope, naming,
                        WEAPON_SLOTS, List.of("scope"), "scope", AttachmentLimits.defaults()),
                "it is still accepted on the connector it really exposes");
    }

    @Test
    void anUnknownAttachmentSideLeavesTheCheckToTheContentRules() {
        AttachmentDefinition scope = scope("dmr_scope", "scope");

        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentAuthority.check(AttachmentTree.EMPTY, scope,
                AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, null, "scope",
                AttachmentLimits.defaults()), "a caller without model information is not blocked");
    }

    private static ResourceId id(String path) {
        return new ResourceId("arg_pack", path);
    }
}

