package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentHosts;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

/**
 * One connector carries one attachment.
 *
 * <p>The reported defect was two same-category optics installed at once. The cause was structural, not categorical: a
 * host model uses one connector to mate with <em>its own</em> host ({@code ac_scope} on a scope), and the resolver offered
 * that same connector as a place to nest another attachment, so a second optic could be stacked on the first optic's
 * mount. These cases pin the rule that fixes it - and pin that it is identity based, so a creator's categories and a
 * host's dedicated accessory connectors keep working.</p>
 */
class ExclusiveAttachmentSlotTest {

    private static final List<String> WEAPON_SLOTS = List.of("scope", "muzzle", "underbarrel", "stock");

    /** The connectors the fixture attachments expose: their own mount, plus one dedicated accessory rail. */
    private static final List<String> ATTACHMENT_SLOTS = List.of("scope", "muzzle", "accessory");

    @Test
    void oneAttachmentOccupiesTheSlot() {
        AttachmentAuthority.Result result = install(AttachmentTree.EMPTY, "dmr_scope", "scope", WEAPON_SLOTS, "scope");

        assertTrue(result.accepted());
        assertEquals(List.of("scope"), result.tree().installs().stream().map(AttachmentInstall::path).toList());
    }

    @Test
    void aSecondAttachmentInTheSameSlotIsRefused() {
        AttachmentTree tree = tree("dmr_scope", "scope");

        assertEquals(AttachmentVerdict.SLOT_OCCUPIED,
                AttachmentAuthority.check(tree, definition("reflex_sight", "scope"),
                        AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, ATTACHMENT_SLOTS, "scope",
                        AttachmentLimits.defaults()));
    }

    @Test
    void theHostsOwnMountCannotCarryASecondOptic() {
        AttachmentTree tree = tree("dmr_scope", "scope");

        // The unfiltered connector list is passed on purpose: the authority must refuse on its own, so a caller that
        // resolves slots differently (a preset replay, a modified client) cannot talk it into the duplicate.
        assertEquals(AttachmentVerdict.MOUNT_CONNECTOR_OCCUPIED,
                AttachmentAuthority.check(tree, definition("reflex_sight", "scope"),
                        AttachmentCompatibilityPolicy.permissive(), List.of("scope"), ATTACHMENT_SLOTS, "scope/scope",
                        AttachmentLimits.defaults()));
    }

    @Test
    void aDedicatedAccessoryConnectorStaysAvailable() {
        AttachmentTree tree = tree("dmr_scope", "scope");

        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentAuthority.check(tree, definition("red_dot", "accessory"),
                        AttachmentCompatibilityPolicy.permissive(), List.of("accessory"), ATTACHMENT_SLOTS,
                        "scope/accessory", AttachmentLimits.defaults()),
                "a host that declares a separate connector for nesting keeps it");
    }

    @Test
    void theRuleIsTheSlotNameAndNotTheCategory() {
        AttachmentTree tree = tree("dmr_scope", "scope");
        // The same category as the host, on a different connector name: allowed, because the connector identity is what
        // is exclusive - not the category string. A creator can therefore support two rails without touching code.
        AttachmentCompatibilityPolicy host =
                AttachmentCompatibilityPolicy.of(List.of(), List.of("arg_scope_accessories"));
        AttachmentDefinition sameCategory = AttachmentRegistryTest.definition("rail_optic", "scope",
                List.of("arg_scope_accessories"));

        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentAuthority.check(tree, sameCategory, host, List.of("accessory"), ATTACHMENT_SLOTS,
                        "scope/accessory", AttachmentLimits.defaults()));
    }

    @Test
    void removingTheAttachmentFreesItsSlot() {
        AttachmentTree installed = tree("dmr_scope", "scope");
        AttachmentTree freed = AttachmentAuthority.remove(installed, "scope").tree();

        assertTrue(freed.isEmpty());
        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentAuthority.check(freed, definition("reflex_sight", "scope"),
                        AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, ATTACHMENT_SLOTS, "scope",
                        AttachmentLimits.defaults()),
                "the freed slot accepts the replacement through the normal install path");
    }

    @Test
    void anIndependentSlotStaysUsable() {
        AttachmentTree tree = tree("dmr_scope", "scope");

        assertEquals(AttachmentVerdict.ACCEPTED,
                AttachmentAuthority.check(tree, definition("suppressor", "muzzle"),
                        AttachmentCompatibilityPolicy.permissive(), WEAPON_SLOTS, ATTACHMENT_SLOTS, "muzzle",
                        AttachmentLimits.defaults()),
                "exclusivity is per connector, never a weapon-wide count");
    }

    @Test
    void aCustomCategoryIsAPlainSlotName() {
        AttachmentDefinition thermal = definition("thermal_camera", "thermal");
        AttachmentAuthority.Result first = AttachmentAuthority.install(AttachmentTree.EMPTY, thermal,
                AttachmentCompatibilityPolicy.permissive(), List.of("thermal"), List.of("thermal"), "thermal",
                AttachmentLimits.defaults());

        assertTrue(first.accepted());
        assertEquals(AttachmentVerdict.SLOT_OCCUPIED,
                AttachmentAuthority.check(first.tree(), definition("thermal_camera_2", "thermal"),
                        AttachmentCompatibilityPolicy.permissive(), List.of("thermal"), List.of("thermal"),
                        "thermal", AttachmentLimits.defaults()),
                "a creator-invented category gets the same one-per-connector rule with no code");
    }

    @Test
    void aHostWithdrawsOnlyItsOwnMatingConnector() {
        AttachmentHost host = new AttachmentHost(AttachmentCompatibilityPolicy.permissive(),
                List.of("scope", "accessory"));

        AttachmentHost available = host.withoutSlot("scope");

        assertEquals(List.of("accessory"), available.slots(), "the nesting rail survives");
        assertSame(host, host.withoutSlot("barrel"), "an absent slot changes nothing");
        assertSame(host, host.withoutSlot(null), "a null slot changes nothing");
        assertEquals(List.of("scope", "accessory"), host.slots(), "the host is a value and is never mutated");
    }

    @Test
    void theResolvedHostOfAnInstalledOpticOffersNoSecondMount(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentTree tree = tree(new ResourceId("arg_pack", "reflex_sight"), "scope");
        AttachmentHosts.clear();

        AttachmentHost host = AttachmentHosts.resolve(registry, tree, "scope", pack, null);

        assertFalse(host.slots().contains("scope"),
                "the Reflex Sight's ac_scope mounts it on the weapon, so it is not offered for a second optic");
        assertTrue(host.slots().isEmpty(), "that model declares no other connector");
    }

    // --- fixtures -------------------------------------------------------------------------------------------------

    private static AttachmentAuthority.Result install(AttachmentTree tree, String id, String category,
                                                      List<String> hostSlots, String path) {
        return AttachmentAuthority.install(tree, definition(id, category),
                AttachmentCompatibilityPolicy.permissive(), hostSlots, ATTACHMENT_SLOTS, path,
                AttachmentLimits.defaults());
    }

    private static AttachmentTree tree(String id, String path) {
        return tree(new ResourceId("arg_pack", id), path);
    }

    private static AttachmentTree tree(ResourceId id, String path) {
        return AttachmentTree.EMPTY.with(AttachmentInstall.of(id, path));
    }

    private static AttachmentDefinition definition(String id, String category) {
        return AttachmentRegistryTest.definition(id, category, List.of());
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }
}
