package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentViewAnchors;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.client.render.ViewBoneTransform;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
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
 * The dynamic aiming anchor: which transform the camera uses while an optic is installed.
 *
 * <p>The arithmetic is computed from the shipped Blockbench files, so the three documented scenarios are asserted with
 * numbers rather than a screenshot:</p>
 * <ol>
 *   <li>no optic - there is no scope placement, and the weapon's own {@code aiming_view} stays in charge;</li>
 *   <li>the Reflex Sight - its {@code scope_view} bone places the camera, and the placement is not the iron-sight one;</li>
 *   <li>the DMR scope - its model has no {@code scope_view}, so no placement is produced and the caller falls back.</li>
 * </ol>
 */
class AttachmentViewAnchorsTest {

    private static final String WEAPON_MODEL = "models/weapons/dmrs/m100_dmr/m100_dmr.json";
    private static final String REFLEX_MODEL = "models/attachments/scopes/reflex_sight.json";

    @Test
    void nothingIsInstalledSoTheWeaponKeepsItsOwnAimingView(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        WeaponModel weapon = model(pack, WEAPON_MODEL);

        assertNull(AttachmentViewAnchors.resolve(weapon, AttachmentTree.EMPTY, registry(pack)),
                "an empty tree supplies no scope view, so the weapon's aiming_view stays in charge");
    }

    @Test
    void anOpticWithoutAScopeViewBoneFallsBack(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        WeaponModel weapon = model(pack, WEAPON_MODEL);
        AttachmentRegistry registry = registryWithSuppressor(pack);

        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(
                new ResourceId("arg_pack", "plain_muzzle"), "muzzle"));

        assertNull(AttachmentViewAnchors.resolve(weapon, tree, registry),
                "an attachment whose model has no 'scope_view' must leave the weapon's aiming_view in charge");
    }

    @Test
    void anOpticWithoutTheBoneDoesNotHideOneThatHasIt(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        WeaponModel weapon = model(pack, WEAPON_MODEL);
        AttachmentRegistry registry = registryWithSuppressor(pack);

        AttachmentTree tree = AttachmentTree.EMPTY
                .with(AttachmentInstall.of(new ResourceId("arg_pack", "plain_muzzle"), "muzzle"))
                .with(AttachmentInstall.of(new ResourceId("arg_pack", "reflex_sight"), "scope"));

        assertNotNull(AttachmentViewAnchors.resolve(weapon, tree, registry),
                "the walk skips the bone-less attachment and still finds the optic that supplies an anchor");
    }

    @Test
    void removingTheOpticRemovesTheAnchor(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        WeaponModel weapon = model(pack, WEAPON_MODEL);
        ResourceId reflexId = new ResourceId("arg_pack", "reflex_sight");

        AttachmentTree installed = AttachmentTree.EMPTY.with(AttachmentInstall.of(reflexId, "scope"));
        assertTrue(AttachmentViewAnchors.resolve(weapon, installed, registry) != null);

        AttachmentTree removed = installed.without("scope");
        assertNull(AttachmentViewAnchors.resolve(weapon, removed, registry),
                "a removed optic contributes no placement on the next frame");
    }

    @Test
    void theReflexSightSuppliesTheAimingPlacement(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        WeaponModel weapon = model(pack, WEAPON_MODEL);

        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(
                new ResourceId("arg_pack", "reflex_sight"), "scope"));
        Matrix4f placement = AttachmentViewAnchors.resolve(weapon, tree, registry);

        assertNotNull(placement, "the reflex sight models 'scope_view', so it supplies the anchor");
        Vec3 anchor = AttachmentViewAnchors.anchorPoint(weapon, tree, registry);
        assertNotNull(anchor, "the anchor point is resolved with the placement");

        Vector3f camera = placement.transformPosition(new Vector3f(anchor.x(), anchor.y(), anchor.z()));
        assertEquals(0.0F, camera.x, 1.0E-4F, "the scope_view point lands on the camera position");
        assertEquals(0.0F, camera.y, 1.0E-4F);
        assertEquals(0.0F, camera.z, 1.0E-4F);

        // The placement keeps the project's single model-to-block scale and its X mirror; nothing else is invented.
        float scale = ViewBoneTransform.SCALE / ViewBoneTransform.MODEL_UNITS_PER_BLOCK;
        assertEquals(scale, placement.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F)).length(), 1.0E-4F);
        assertEquals(scale, placement.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F)).length(), 1.0E-4F);

        // The anchor is the optic's own authored point, not the weapon's iron-sight point.
        Vec3 ironSights = ConnectorTransform.pivotInModelSpace(weapon, ModelBoneNames.AIMING_VIEW);
        assertNotEquals(ironSights.toString(), anchor.toString(),
                "the optic's anchor is not the weapon's iron-sight anchor");
        assertNotEquals(0.0F, Math.abs(anchor.z()), 1.0E-4F, "the eye sits further forward than the weapon origin");
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }

    /**
     * The shipped registry plus one attachment whose model has no {@code scope_view}, so the fallback can be asserted
     * with real geometry. The suppressor model is used because it is a shipped model with an {@code ac_muzzle} connector.
     *
     * @param pack the copied shipped pack
     * @return the fixture registry
     */
    private static AttachmentRegistry registryWithSuppressor(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult shipped = AttachmentDefinitionLoader.load(List.of(pack), report);
        AttachmentDefinition plain;
        try {
            plain = new com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser(
                    ShippedPackFixture.PACK_ID, "attachments/muzzle/plain_muzzle.json",
                    new ResourceId("arg_pack", "attachments/muzzle/plain_muzzle"), report).parse(
                    JsoncReader.parse("""
                            {"attachment_name": "plain_muzzle",
                             "attachment_id": "arg_pack:plain_muzzle",
                             "type": "attachment",
                             "attachment_category": "muzzle",
                             "attachment_model": "arg_pack:attachments/muzzle/sassy_suppressor",
                             "attachment_texture": "arg_pack:attachments/muzzle/sassy_suppressor"}
                            """).getAsJsonObject());
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the fixture document is not valid JSON: " + e.getMessage(), e);
        }
        assertNotNull(plain);
        List<AttachmentLoadResult.LoadedAttachment> all = new java.util.ArrayList<>(shipped.definitions());
        all.add(new AttachmentLoadResult.LoadedAttachment(pack, plain));
        return AttachmentRegistry.of(all, report);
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
