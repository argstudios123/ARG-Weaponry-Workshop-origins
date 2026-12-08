package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentListEntry;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.inventory.AttachmentInventoryCounts;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Inventory gating of the candidate list: unsupported attachments disappear, unsupported-but-owned never happens,
 * supported-but-unowned stay as locked rows, and an occupied slot still offers the other supported attachments as a
 * swap.
 */
class AttachmentInventoryGateTest {

    private static final AttachmentRegistry REGISTRY = AttachmentRegistryTest.registry(
            AttachmentRegistryTest.definition("dmr_scope", "scope", List.of("arg_scope_default")),
            AttachmentRegistryTest.definition("reflex_sight", "scope", List.of()),
            AttachmentRegistryTest.definition("suppressor", "muzzle", List.of()),
            AttachmentRegistryTest.definition("thermal_camera", "thermal", List.of()));

    @Test
    void unsupportedAttachmentsDoNotAppear() {
        AttachmentScreenModel model = model(AttachmentTree.EMPTY, AttachmentInventoryCounts.UNRESTRICTED);

        assertFalse(names(model.candidatesFor("scope")).contains("thermal_camera"));
        assertFalse(names(model.candidatesFor("scope")).contains("suppressor"));
        assertTrue(model.candidatesFor("underbarrel").isEmpty());
    }

    @Test
    void aSupportedAttachmentThePlayerDoesNotOwnIsLocked() {
        AttachmentInventoryCounts owned = AttachmentInventoryCounts.of(Map.of("arg_pack:dmr_scope", 1));
        AttachmentScreenModel model = model(AttachmentTree.EMPTY, owned);

        AttachmentListEntry reflex = entry(model, "scope", "reflex_sight");
        AttachmentListEntry scope = entry(model, "scope", "dmr_scope");
        assertTrue(reflex.locked());
        assertFalse(reflex.canApply());
        assertEquals(0, reflex.ownedCount());
        assertFalse(scope.locked());
        assertTrue(scope.canApply());
        assertEquals(1, scope.ownedCount());
    }

    @Test
    void anEmptyInventoryLocksEverySupportedAttachment() {
        AttachmentScreenModel model = model(AttachmentTree.EMPTY, AttachmentInventoryCounts.EMPTY);
        for (AttachmentListEntry entry : model.candidatesFor("scope")) {
            assertTrue(entry.locked(), entry.name() + " is locked without an inventory item");
            assertFalse(entry.canApply());
        }
    }

    @Test
    void anOccupiedSlotStillListsTheOtherSupportedAttachmentAsASwap() {
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(id("dmr_scope"), "scope"));
        AttachmentScreenModel model = model(tree, AttachmentInventoryCounts.UNRESTRICTED);

        List<String> names = names(model.candidatesFor("scope"));
        assertTrue(names.contains("dmr_scope"));
        assertTrue(names.contains("reflex_sight"), "a swap candidate stays on the list: " + names);
        assertTrue(entry(model, "scope", "dmr_scope").installed());
        assertFalse(entry(model, "scope", "reflex_sight").installed());
    }

    @Test
    void replacingAnOccupantIsAcceptedByTheAuthority() {
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(id("dmr_scope"), "scope"));
        AttachmentAuthority.Result result = AttachmentAuthority.installReplacing(tree,
                AttachmentRegistryTest.definition("reflex_sight", "scope", List.of()),
                AttachmentCompatibilityPolicy.permissive(), List.of("scope", "muzzle"), List.of("scope"),
                "scope", AttachmentLimits.defaults());

        assertTrue(result.accepted());
        assertEquals("arg_pack:reflex_sight", result.tree().installAt("scope").attachmentId().asString());
        assertEquals(AttachmentVerdict.SLOT_OCCUPIED, AttachmentAuthority.check(tree,
                AttachmentRegistryTest.definition("reflex_sight", "scope", List.of()),
                AttachmentCompatibilityPolicy.permissive(), List.of("scope", "muzzle"), List.of("scope"),
                "scope", AttachmentLimits.defaults()),
                "the occupancy check itself is unchanged; only replace treats it as a swap");
    }

    @Test
    void anInstalledAttachmentIsNotLockedEvenWhenThePlayerCarriesNone() {
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(id("dmr_scope"), "scope"));
        AttachmentScreenModel model = model(tree, AttachmentInventoryCounts.EMPTY);
        AttachmentListEntry installed = entry(model, "scope", "dmr_scope");
        assertTrue(installed.installed());
        assertFalse(installed.locked());
    }

    private static AttachmentScreenModel model(AttachmentTree tree, AttachmentInventoryCounts owned) {
        return AttachmentScreenModel.build(REGISTRY, tree, hosts(), (registry, definition) -> null,
                AttachmentLimits.defaults(), owned);
    }

    private static Function<String, AttachmentHost> hosts() {
        Map<String, AttachmentHost> hosts = Map.of(
                "", new AttachmentHost(AttachmentCompatibilityPolicy.permissive(),
                        List.of("scope", "muzzle", "underbarrel")));
        return path -> hosts.getOrDefault(path, AttachmentHost.none());
    }

    private static AttachmentListEntry entry(AttachmentScreenModel model, String slot, String name) {
        return model.candidatesFor(slot).stream().filter(row -> row.name().equals(name)).findFirst().orElseThrow();
    }

    private static List<String> names(List<AttachmentListEntry> entries) {
        return entries.stream().map(AttachmentListEntry::name).toList();
    }

    private static ResourceId id(String path) {
        return new ResourceId("arg_pack", path);
    }
}
