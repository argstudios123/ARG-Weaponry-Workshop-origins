package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.client.gui.component.AttachmentSlotEntry;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.connector.HostModelResolution;
import com.arg_studios.arg_weaponry.attachment.connector.HostSource;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.networking.AttachmentHosts;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * End-to-end guard for the "the attachment screen shows no connectors" defect.
 *
 * <p>It runs the real production path over the mod's own default pack - the shipped weapon document → the display
 * document it names → the geometry file → connector resolution → the screen model - using the real files and the real
 * weapon-side compatibility keys. Any regression in that chain fails here instead of silently showing an empty sidebar in
 * game.</p>
 *
 * <p>The shipped <em>definition object</em> is not built: constructing a {@code WeaponDefinition} initialises
 * {@code FireMode}, whose codecs are Minecraft classes that the headless test classpath deliberately does not contain.
 * The attachment subsystem therefore resolves a host from a {@link HostSource} (pack, display id, name, policy), which is
 * exactly what the production adapter {@code HostSource.of(pack, definition)} produces from a real definition.</p>
 */
class M100DmrConnectorDiscoveryTest {

    /** The shipped weapon document of the DMR. */
    private static final String WEAPON_DOCUMENT = "assets/arg_pack/weapons_registry/weapons/dmrs/m100_dmr.json";

    @Test
    void theDmrWeaponModelExposesItsFourMounts(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        HostSource source = dmrHostSource(pack);

        AttachmentHosts.clear();
        ValidationReport report = new ValidationReport();
        HostModelResolution resolution = AttachmentHosts.resolveHostModel(source, report);

        assertEquals(HostModelResolution.Status.RESOLVED, resolution.status(),
                "the shipped model must resolve, but got: " + resolution.describeFailure("m100_dmr"));
        assertEquals(List.of("stock", "scope", "grip", "muzzle"), resolution.slots(),
                "the shipped model declares am_stock, am_scope, am_grip and am_muzzle");
        assertTrue(report.diagnostics().isEmpty(),
                "a clean pack must resolve without a finding, but got " + report.diagnostics());
    }

    @Test
    void theScreenModelListsThoseSlotsAndOffersTheScopeForTheScopeConnector(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        HostSource source = dmrHostSource(pack);

        ValidationReport attachmentReport = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), attachmentReport);
        AttachmentRegistry registry = AttachmentRegistry.of(loaded.definitions(), attachmentReport);

        AttachmentHosts.clear();
        HostModelResolution resolution = AttachmentHosts.resolveHostModel(source, new ValidationReport());
        AttachmentHost weaponHost = new AttachmentHost(source.policy(), resolution.slots());
        AttachmentScreenModel model = AttachmentScreenModel.build(registry, AttachmentTree.EMPTY,
                hostPath -> hostPath.isEmpty() ? weaponHost : AttachmentHost.none(), AttachmentLimits.defaults());

        assertEquals(List.of("stock", "scope", "grip", "muzzle"),
                model.slots().stream().map(AttachmentSlotEntry::path).toList(),
                "every connector of the weapon must reach the sidebar");

        List<String> offered = model.candidatesFor("scope").stream()
                .map(entry -> entry.definition().idString()).toList();
        assertTrue(offered.contains("arg_pack:dmr_default_scope_tooltip.json"),
                "the shipped scope is compatible with the shipped scope connector, but got " + offered);
    }

    /**
     * The screenshot that prompted this phase: the sidebar highlighted "Stock" while the scope sat in "Scope", and the
     * scope was also offered for connectors it cannot mount on.
     *
     * <p>Two separate causes, both asserted here: the screen started on the first connector instead of the first occupied
     * one, and the weapon's explicit {@code supported_attachments} entry made the scope acceptable on every connector even
     * though its model only exposes {@code ac_scope}.</p>
     */
    @Test
    void theInstalledScopeSelectsItsOwnConnectorAndIsNotOfferedForTheOthers(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        HostSource source = dmrHostSource(pack);

        ValidationReport attachmentReport = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), attachmentReport);
        AttachmentRegistry registry = AttachmentRegistry.of(loaded.definitions(), attachmentReport);

        AttachmentHosts.clear();
        com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors.clear();
        HostModelResolution resolution = AttachmentHosts.resolveHostModel(source, new ValidationReport());
        AttachmentHost weaponHost = new AttachmentHost(source.policy(), resolution.slots());
        AttachmentTree tree = AttachmentTree.EMPTY.with(
                com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall.of(
                        new ResourceId("arg_pack", "dmr_default_scope_tooltip.json"), "scope"));

        AttachmentScreenModel model = AttachmentScreenModel.build(registry, tree,
                hostPath -> hostPath.isEmpty() ? weaponHost : AttachmentHost.none(), AttachmentLimits.defaults());

        assertEquals("scope", model.preferredSlot(),
                "the screen must open on the connector that holds the installed scope");
        assertEquals("arg_pack:dmr_default_scope_tooltip.json", model.slot("scope").orElseThrow().installed().idString());
        assertEquals(List.of("arg_pack:dmr_default_scope_tooltip.json"), model.candidatesFor("scope").stream()
                .filter(entry -> entry.installed())
                .map(entry -> entry.definition().idString()).toList(),
                "the scope is listed as installed on its own connector");
        assertTrue(model.candidatesFor("stock").stream()
                        .noneMatch(entry -> entry.definition().idString().equals("arg_pack:dmr_default_scope_tooltip.json")),
                "the scope model has no ac_stock, so it must not be offered for the stock connector, but got "
                        + model.candidatesFor("stock"));
        assertTrue(model.candidatesFor("grip").stream()
                        .noneMatch(entry -> entry.definition().idString().equals("arg_pack:dmr_default_scope_tooltip.json")),
                "nor for the grip connector");
    }

    /**
     * @param pack the shipped pack
     * @return the host source of the shipped DMR, built from its real weapon document
     */
    private static HostSource dmrHostSource(ContentPack pack) throws Exception {
        Path document = pack.root().resolve(WEAPON_DOCUMENT);
        assertTrue(Files.isRegularFile(document), "the shipped weapon document is missing: " + document);
        JsonObject json = JsoncReader.parse(Files.readString(document)).getAsJsonObject();
        ResourceId display = ResourceId.tryParse(json.get("display").getAsString()).id();
        ResourceId id = ResourceId.tryParse(json.get("weapon_id").getAsString()).id();
        assertNotNull(display, "the shipped weapon declares its display document");
        return new HostSource(pack, display, id.asString(), new ResourceId("arg_pack", "weapons/dmrs/m100_dmr"),
                WeaponAttachmentCompatibility.of(json).policy());
    }
}
