package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentListEntry;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Where the customization screen's candidate list comes from.
 *
 * <p>The list is built from the loaded attachment <em>registry</em> plus the weapon's compatibility rules and the connector's
 * own connectors - there is no inventory anywhere in the path, and these cases pin that: the shipped scope is offered on the
 * weapon's {@code scope} connector with nothing installed and nothing carried, and it is not offered on {@code stock}.
 * The screen model has no {@code ItemStack} parameter at all, which is the structural statement of the same fact.</p>
 */
class AttachmentDiscoveryTest {

    @Test
    void theShippedScopeIsOfferedOnItsOwnConnectorWithoutAnyInventory(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AttachmentScreenModel model = model(registry);

        List<String> scopeCandidates = ids(model.candidatesFor("scope"));

        assertTrue(scopeCandidates.contains("dmr_default_scope_tooltip.json"),
                "the scope is discovered from the content pack, not from the player's inventory: " + scopeCandidates);
    }

    @Test
    void theShippedScopeIsNotOfferedOnStockOrMuzzle(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AttachmentScreenModel model = model(registry);

        assertFalse(ids(model.candidatesFor("stock")).contains("dmr_default_scope_tooltip.json"),
                "the scope's model has no ac_stock, and its category is not 'stock'");
        assertFalse(ids(model.candidatesFor("muzzle")).contains("dmr_default_scope_tooltip.json"));
        assertFalse(ids(model.candidatesFor("grip")).contains("dmr_default_scope_tooltip.json"));
    }

    @Test
    void discoveryOnlyNeedsTheRegistryAndTheConnectorSlot(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        // An empty tree, an empty inventory and an empty preset list: the only inputs are the registry and the host.
        AttachmentHost host = new AttachmentHost(
                WeaponAttachmentCompatibility.permissive().policy(), List.of("scope"));

        AttachmentScreenModel model = AttachmentScreenModel.build(registry, AttachmentTree.EMPTY,
                hostPath -> hostPath.isEmpty() ? host : AttachmentHost.none(), AttachmentLimits.defaults());

        assertEquals(List.of("scope"), model.slots().stream().map(slot -> slot.path()).toList());
        assertTrue(ids(model.candidatesFor("scope")).contains("dmr_default_scope_tooltip.json"));
    }

    @Test
    void theShippedDefinitionResolvesItsModelThroughTheDisplayAlias(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        var definition = registry.find("arg_pack:dmr_default_scope_tooltip.json").orElseThrow();

        assertEquals("arg_pack", definition.model().namespace());
        assertEquals("attachments/scopes/sassy_dmr_scope", definition.model().path(),
                "'display' names the display document, and that document names the model");
        assertEquals("attachments/scopes/sassy_dmr_scope", definition.texture().path(),
                "and the texture, exactly like a weapon's display document");
        assertEquals(java.util.List.of("scope"),
                com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors.slots(registry, definition),
                "the model exposes ac_scope, so the connector gate accepts it");
    }

    @Test
    void anIncompatibleDefinitionNeverReachesTheList(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        // A selective host that names a different attachment: the shipped scope must disappear from every slot.
        AttachmentHost selective = new AttachmentHost(
                com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy.of(
                        List.of("arg_pack:something_else"), List.of()), List.of("scope"));

        AttachmentScreenModel model = AttachmentScreenModel.build(registry, AttachmentTree.EMPTY,
                hostPath -> hostPath.isEmpty() ? selective : AttachmentHost.none(), AttachmentLimits.defaults());

        assertTrue(model.candidatesFor("scope").isEmpty(),
                "a host that does not accept it does not list it");
    }

    @Test
    void theShippedDefinitionCarriesTheCategoryAndGroupTheSlotFiltrationUses(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        var definition = registry.find("arg_pack:dmr_default_scope_tooltip.json").orElse(null);

        assertNotNull(definition, "the shipped scope parses");
        assertEquals("scope", definition.category().id(), "its category is the connector slot it mounts on");
        assertTrue(definition.groups().contains("arg_scope_default"), "and its group is the one the DMR supports");
    }

    /**
     * @param registry the registry
     * @return a model for a weapon offering the DMR's four connectors
     */
    private static AttachmentScreenModel model(AttachmentRegistry registry) {
        AttachmentHost host = new AttachmentHost(WeaponAttachmentCompatibility.permissive().policy(),
                List.of("stock", "scope", "grip", "muzzle"));
        return AttachmentScreenModel.build(registry, AttachmentTree.EMPTY,
                hostPath -> hostPath.isEmpty() ? host : AttachmentHost.none(), AttachmentLimits.defaults());
    }

    private static List<String> ids(List<AttachmentListEntry> entries) {
        Set<String> ids = new TreeSet<>();
        for (AttachmentListEntry entry : entries) {
            ids.add(entry.definition().id().path());
        }
        return List.copyOf(ids);
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }
}
