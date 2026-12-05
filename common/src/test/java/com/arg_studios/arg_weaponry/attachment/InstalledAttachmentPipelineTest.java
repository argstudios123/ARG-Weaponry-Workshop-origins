package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.AttachmentPreview;
import com.arg_studios.arg_weaponry.attachment.client.aiming.AttachmentAimZoom;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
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
 * The installed-attachment pipeline, from the tree the server writes to the model the renderer draws.
 *
 * <p>This is the regression guard for "the screen says INSTALLED but no model appears". It follows exactly the steps
 * {@code AttachmentRenderer.submitAttachment} takes for an installation, using the shipped pack: definition lookup, pack
 * lookup, model resolution, the attachment's own connector for the slot, the texture the geometry is drawn with - and then
 * the mount matrix, to prove the model really lands on the weapon instead of somewhere inside it or off in space.</p>
 *
 * <p>It also pins that the features come from the installed tree and that none of this depends on the preview ghost.</p>
 */
class InstalledAttachmentPipelineTest {

    private static final String WEAPON_MODEL = "models/weapons/dmrs/m100_dmr/m100_dmr.json";
    private static final ResourceId REFLEX = new ResourceId("arg_pack", "reflex_sight");

    @Test
    void anInstalledAttachmentResolvesToADrawableModel(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(REFLEX, "scope"));

        AttachmentDefinition definition = registry.find(tree.installAt("scope").attachmentId()).orElse(null);
        assertNotNull(definition, "the installed id resolves against the client registry");
        ContentPack owner = registry.packOf(definition.id());
        assertNotNull(owner, "the owning pack travels with the definition");

        WeaponModel model = ConnectorCatalog.instance().model(owner, definition.model());
        assertNotNull(model, "the model the renderer would draw resolves: " + definition.model());

        AttachmentConnector own = ConnectorResolver.find(model, "scope");
        assertNotNull(own, "the renderer looks the attachment's connector up by the path's slot name");
        assertEquals("ac_scope", own.boneName());

        ResourceId texture = definition.texture();
        assertNotNull(texture);
        Path png = owner.root().resolve("assets").resolve(texture.namespace()).resolve("textures")
                .resolve(texture.path() + ".png");
        assertTrue(Files.isRegularFile(png), "the attachment's atlas is shipped: " + png);
    }

    @Test
    void theInstalledModelLandsOnTheWeaponRail(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentDefinition definition = registry.find(REFLEX).orElseThrow();
        WeaponModel weapon = model(pack, WEAPON_MODEL);
        WeaponModel reflex = ConnectorCatalog.instance().model(registry.packOf(definition.id()), definition.model());
        assertNotNull(reflex);

        // Exactly the two matrices AttachmentRenderer applies: the host mount, then the attachment's inverse frame.
        AttachmentConnector mount = ConnectorResolver.find(weapon, "scope");
        AttachmentConnector own = ConnectorResolver.find(reflex, "scope");
        assertNotNull(mount);
        assertNotNull(own);
        Matrix4f mounted = new Matrix4f()
                .mul(ConnectorTransform.mountPlacement(weapon, mount.boneName()))
                .mul(ConnectorTransform.attachmentPlacement(reflex, own));

        // The attachment's mating connector lands exactly on the weapon's mount point.
        Vec3 weaponMount = ConnectorTransform.pivotInModelSpace(weapon, mount.boneName());
        Vec3 ownPivot = ConnectorTransform.pivotInModelSpace(reflex, own.boneName());
        Vector3f mountedPivot = mounted.transformPosition(new Vector3f(ownPivot.x(), ownPivot.y(), ownPivot.z()));
        assertEquals(weaponMount.x(), mountedPivot.x, 1.0E-4F);
        assertEquals(weaponMount.y(), mountedPivot.y, 1.0E-4F);
        assertEquals(weaponMount.z(), mountedPivot.z, 1.0E-4F);

        // And its body sits on the rail: above the receiver, centred, within the optic's own footprint.
        ModelBone body = reflex.bone("body");
        assertNotNull(body, "the shipped optic's body bone");
        Bounds bounds = bounds(body, mounted);
        assertTrue(bounds.minY > 8.0F, "the optic sits above the rail (y " + bounds.minY + ")");
        assertTrue(bounds.maxY < 13.0F, "and not floating far above it (y " + bounds.maxY + ")");
        assertTrue(Math.abs(bounds.minX) < 2.0F && Math.abs(bounds.maxX) < 2.0F,
                "it is centred on the weapon (x " + bounds.minX + ".." + bounds.maxX + ")");
        assertTrue(bounds.minZ > 0.0F && bounds.maxZ < 10.0F,
                "it sits over the receiver (z " + bounds.minZ + ".." + bounds.maxZ + ")");
    }

    @Test
    void theInstalledTreeSuppliesTheFeatures(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentTree installed = AttachmentTree.EMPTY.with(AttachmentInstall.of(REFLEX, "scope"));

        AimingFeature aiming = AttachmentAimZoom.aimingFor(installed, registry);
        assertNotNull(aiming, "the magnification comes from the installed attachment, not from the weapon");
        assertEquals(1, aiming.levelCount());

        AttachmentDefinition definition = registry.find(REFLEX).orElseThrow();
        assertTrue(!definition.overlays().isEmpty(), "and its reticle overlay is part of the same definition");

        AttachmentTree removed = installed.without("scope");
        assertNull(AttachmentAimZoom.aimingFor(removed, registry),
                "removing the optic deactivates its features with it");
    }

    @Test
    void theInstalledModelDoesNotDependOnThePreview(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(REFLEX, "scope"));
        AttachmentPreview.clear();

        // The renderer prefers the installed tree; the ghost is only consulted when a slot is empty. An install must
        // therefore be drawable with no preview state at all - the defect must not be "fixed" by drawing a ghost.
        assertNotNull(tree.installAt("scope"));
        assertNull(AttachmentPreview.ghostFor("any-weapon", "scope"));
        assertEquals(1, tree.size());
        assertNotNull(registry.find(REFLEX).orElse(null));
    }

    // --- fixtures -------------------------------------------------------------------------------------------------

    private record Bounds(float minX, float maxX, float minY, float maxY, float minZ, float maxZ) {
    }

    private static Bounds bounds(ModelBone bone, Matrix4f transform) {
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE;
        float maxZ = -Float.MAX_VALUE;
        for (BoneMesh mesh : bone.meshes()) {
            float[] positions = mesh.positionsUnsafe();
            for (int index = 0; index + 2 < positions.length; index += 3) {
                Vector3f point = transform.transformPosition(
                        new Vector3f(positions[index], positions[index + 1], positions[index + 2]));
                minX = Math.min(minX, point.x);
                maxX = Math.max(maxX, point.x);
                minY = Math.min(minY, point.y);
                maxY = Math.max(maxY, point.y);
                minZ = Math.min(minZ, point.z);
                maxZ = Math.max(maxZ, point.z);
            }
        }
        return new Bounds(minX, maxX, minY, maxY, minZ, maxZ);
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
