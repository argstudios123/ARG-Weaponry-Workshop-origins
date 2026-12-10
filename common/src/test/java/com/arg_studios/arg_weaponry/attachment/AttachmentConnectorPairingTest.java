package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The real pairing between the shipped weapon and the shipped optic.
 *
 * <p>Reads the actual files - the DMR geometry, the attachment definition, its display document and the optic geometry - and
 * pins the two facts a player depends on: {@code am_scope} exists on the weapon and {@code ac_scope} exists on the optic, the
 * frames coincide when the optic is mounted, and the optic is offered on Scope and refused on Stock (which is correct, not a
 * defect).</p>
 */
class AttachmentConnectorPairingTest {

    private static final String WEAPON_MODEL = "models/weapons/dmrs/m100_dmr/m100_dmr.json";
    private static final String SCOPE_MODEL = "models/attachments/scopes/sassy_dmr_scope.json";
    private static final List<String> WEAPON_SLOTS = List.of("stock", "scope", "grip", "muzzle");

    @Test
    void theShippedWeaponExposesAmScope(@TempDir Path root) throws Exception {
        WeaponModel weapon = model(ShippedPackFixture.copyInto(root), WEAPON_MODEL);

        AttachmentConnector mount = ConnectorResolver.find(weapon, "scope");

        assertNotNull(mount, "the DMR's geometry has an am_scope bone");
        assertEquals("am_scope", mount.boneName());
        assertEquals(AttachmentConnector.Origin.MOUNT, mount.origin(), "am_ bones are host connectors");
    }

    @Test
    void theShippedOpticExposesAcScope(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        var definition = registry.find("arg_pack:dmr_default_scope_tooltip.json").orElseThrow();
        WeaponModel optic = model(registry.packOf(definition.id()), SCOPE_MODEL);

        AttachmentConnector connector = ConnectorResolver.find(optic, "scope");

        assertNotNull(connector, "the optic's geometry has an ac_scope bone");
        assertEquals("ac_scope", connector.boneName());
        assertEquals(AttachmentConnector.Origin.CONNECTOR, connector.origin(),
                "ac_ bones are attachment connectors");
        assertEquals(List.of("scope"), AttachmentConnectors.slots(registry, definition),
                "which is exactly what the discovery step reports");
    }

    @Test
    void theTwoFramesCoincideWhenTheOpticIsMounted(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        WeaponModel optic = model(pack, SCOPE_MODEL);
        Matrix4f placement = ConnectorTransform.attachmentPlacement(optic, ConnectorResolver.find(optic, "scope"));
        Vec3 pivot = ConnectorTransform.pivotInModelSpace(optic, "ac_scope");

        Vector3f mounted = placement.transformPosition(new Vector3f(pivot.x(), pivot.y(), pivot.z()));

        assertEquals(0.0F, mounted.x, 1.0E-4F, "ac_scope lands on the host frame's origin");
        assertEquals(0.0F, mounted.y, 1.0E-4F);
        assertEquals(0.0F, mounted.z, 1.0E-4F);
        assertEquals(1.0F, placement.transformDirection(new Vector3f(1, 0, 0)).length(), 1.0E-4F,
                "and the optic is neither scaled nor rotated by the alignment");
    }

    @Test
    void theOpticIsOfferedOnScopeAndRefusedOnStock(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = registry(ShippedPackFixture.copyInto(root));
        AttachmentHost host = new AttachmentHost(WeaponAttachmentCompatibility.permissive().policy(), WEAPON_SLOTS);
        AttachmentScreenModel model = AttachmentScreenModel.build(registry, AttachmentTree.EMPTY,
                hostPath -> hostPath.isEmpty() ? host : AttachmentHost.none(), AttachmentLimits.defaults());

        assertTrue(model.candidatesFor("scope").stream()
                        .anyMatch(entry -> entry.definition().idString().equals("arg_pack:dmr_default_scope_tooltip.json")),
                "a scope belongs on the scope connector");
        assertTrue(model.candidatesFor("stock").isEmpty(), "and never on the stock connector");
    }

    @Test
    void theStockRefusalNamesTheConnectorAndSaysWhereItFits(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = opticOnly(ShippedPackFixture.copyInto(root));
        AttachmentHost host = new AttachmentHost(WeaponAttachmentCompatibility.permissive().policy(), WEAPON_SLOTS);

        String reason = AttachmentScreenModel.rejectionReason(registry, AttachmentTree.EMPTY,
                hostPath -> hostPath.isEmpty() ? host : AttachmentHost.none(), AttachmentConnectors::slots, "stock",
                AttachmentLimits.defaults());

        assertTrue(reason.contains("Stock"), "the sentence names the connector that refused it: " + reason);
        assertTrue(reason.contains("arg_pack:dmr_default_scope_tooltip.json"), "and the attachment: " + reason);
        assertTrue(reason.contains("fits Scope"), "and where it does go: " + reason);
    }

    @Test
    void theScopeConnectorNeedsNoExplanation(@TempDir Path root) throws Exception {
        AttachmentRegistry registry = opticOnly(ShippedPackFixture.copyInto(root));
        AttachmentHost host = new AttachmentHost(WeaponAttachmentCompatibility.permissive().policy(), WEAPON_SLOTS);

        assertEquals("", AttachmentScreenModel.rejectionReason(registry, AttachmentTree.EMPTY,
                hostPath -> hostPath.isEmpty() ? host : AttachmentHost.none(), AttachmentConnectors::slots, "scope",
                AttachmentLimits.defaults()), "a connector that offers the optic has nothing to explain");
    }

    /**
     * The registry with the shipped optic alone.
     *
     * <p>These two cases are about the optic's sentence, and a pack may ship any number of other attachments (a muzzle
     * device, a stock, a grip) which are legitimately refused on the optic's connector. Restricting the registry keeps the
     * assertion about the optic instead of about whichever definition happens to be read first.</p>
     *
     * @param pack the shipped pack
     * @return a registry containing only {@code arg_pack:dmr_default_scope_tooltip.json}
     */
    private static AttachmentRegistry opticOnly(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions().stream()
                .filter(entry -> entry.definition().idString().equals("arg_pack:dmr_default_scope_tooltip.json"))
                .toList(), report);
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }

    private static WeaponModel model(ContentPack pack, String relative) throws Exception {
        Path file = pack.root().resolve("assets/arg_pack").resolve(relative);
        assertTrue(Files.isRegularFile(file), "the shipped model is missing: " + file);
        JsonObject document = JsoncReader.parse(Files.readString(file)).getAsJsonObject();
        ResourceId id = new ResourceId("arg_pack", relative.substring("models/".length(), relative.length() - 5));
        WeaponModel model = BedrockGeometryParser.parse(pack.id(), id, relative, document, new ValidationReport());
        assertNotNull(model, "the shipped model parses: " + relative);
        return model;
    }
}
