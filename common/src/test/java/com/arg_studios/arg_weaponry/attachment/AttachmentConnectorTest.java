package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The connector naming rule, the resolution of a model's connectors, and the alignment matrix that puts an attachment
 * connector onto its host connector.
 */
class AttachmentConnectorTest {

    @Test
    void theTwoPrefixesAndTheSlotNameRule() {
        AttachmentConnector official = AttachmentConnector.parse("ac_scope");
        assertNotNull(official);
        assertEquals("scope", official.slotName());
        assertTrue(official.isOfficialPrefix());

        AttachmentConnector mount = AttachmentConnector.parse("am_muzzle");
        assertNotNull(mount);
        assertEquals("muzzle", mount.slotName());
        assertTrue(!mount.isOfficialPrefix());

        assertEquals("scope", AttachmentConnector.parse("ac_Scope").slotName(), "the slot name is case-insensitive");
        assertEquals("scope_accessory", AttachmentConnector.parse("ac_scope_accessory").slotName(),
                "a slot may contain underscores");
    }

    @Test
    void aBoneWithoutAPrefixOrWithAnEmptySlotIsNotAConnector() {
        assertNull(AttachmentConnector.parse("scope"));
        assertNull(AttachmentConnector.parse("ac_"));
        assertNull(AttachmentConnector.parse("am_"));
        assertNull(AttachmentConnector.parse(null));
        assertNull(AttachmentConnector.parse("camera"));
    }

    @Test
    void theResolverFindsEverySlotInHierarchyOrder() {
        WeaponModel model = weaponModel();

        assertEquals(List.of("muzzle", "scope", "grip"), ConnectorResolver.slotNames(model));
        assertEquals(3, ConnectorResolver.connectors(model).size());
        assertEquals("muzzle", ConnectorResolver.find(model, "muzzle").slotName());
        assertNull(ConnectorResolver.find(model, "stock"));
        assertNotNull(ConnectorResolver.find(model, "SCOPE"), "the lookup is case-insensitive");
    }

    @Test
    void anOfficialConnectorWinsOverALegacyMountForTheSameSlot() {
        ModelBone official = bone("ac_scope", null, new Vec3(1, 2, 3), Vec3.ZERO);
        ModelBone legacy = bone("am_scope", null, new Vec3(9, 9, 9), Vec3.ZERO);
        WeaponModel model = model(List.of(official, legacy), List.of(official, legacy));

        assertEquals("ac_scope", ConnectorResolver.find(model, "scope").boneName());
    }

    @Test
    void anUnrotatedConnectorIsPlacedOnTheOrigin() {
        Matrix4f placement = ConnectorTransform.attachmentPlacement(weaponModel(),
                AttachmentConnector.parse("am_scope"));

        Vector3f origin = placement.transformPosition(new Vector3f(0.0F, 8.4F, 5.4F));
        assertEquals(0.0F, origin.x, 1.0E-5);
        assertEquals(0.0F, origin.y, 1.0E-5);
        assertEquals(0.0F, origin.z, 1.0E-5);
    }

    @Test
    void anUnknownConnectorProducesTheIdentity() {
        assertTrue(ConnectorTransform.attachmentPlacement(weaponModel(), null).equals(new Matrix4f(), 0.0F));
        assertTrue(ConnectorTransform.attachmentPlacement(weaponModel(),
                new AttachmentConnector("ac_missing", "missing", AttachmentConnector.Origin.CONNECTOR))
                .equals(new Matrix4f(), 0.0F));
    }

    // --- helpers ---

    static ModelBone bone(String name, String parent, Vec3 pivot, Vec3 rotation) {
        return new ModelBone(name, parent, pivot, rotation, List.of(), List.of());
    }

    /** A weapon whose {@code attachments_positions} bone carries the three shipped mounts. */
    static WeaponModel weaponModel() {
        ModelBone muzzle = bone("am_muzzle", "attachments_positions", new Vec3(0, 6.6F, -22.7F), Vec3.ZERO);
        ModelBone scope = bone("am_scope", "attachments_positions", new Vec3(0, 8.4F, 5.4F), Vec3.ZERO);
        ModelBone grip = bone("am_grip", "attachments_positions", new Vec3(0, 4.9F, -5.4F), Vec3.ZERO);
        ModelBone mounts = new ModelBone("attachments_positions", null, Vec3.ZERO, Vec3.ZERO, List.of(),
                List.of(muzzle, scope, grip));
        return model(List.of(mounts, muzzle, scope, grip), List.of(mounts));
    }

    static WeaponModel model(List<ModelBone> bones, List<ModelBone> roots) {
        return new WeaponModel(new ResourceId("arg_pack", "test/model"), "geometry.test", "1.12.0", 128, 128,
                bones, roots, 0, 0);
    }

    @Test
    void aRotatedAncestorIsUndoneByThePlacement() {
        Vec3 rotation = new Vec3(0.0F, 90.0F, 0.0F);
        ModelBone connector = bone("ac_scope", "root", new Vec3(0, 5, 0), Vec3.ZERO);
        ModelBone root = new ModelBone("root", null, Vec3.ZERO, rotation, List.of(), List.of(connector));
        WeaponModel model = model(List.of(root, connector), List.of(root));

        Matrix4f placement = ConnectorTransform.attachmentPlacement(model,
                AttachmentConnector.parse("ac_scope"));

        // The connector pivot lands on the origin ...
        Vector3f origin = placement.transformPosition(new Vector3f(0.0F, 5.0F, 0.0F));
        assertEquals(0.0F, origin.x, 1.0E-4);
        assertEquals(0.0F, origin.y, 1.0E-4);
        assertEquals(0.0F, origin.z, 1.0E-4);

        // ... and an offset the ancestor turned by 90 degrees comes out along the connector's own +X.
        Vec3 rotated = com.arg_studios.arg_weaponry.weapon.model.BedrockRotation.rotate(new Vec3(1, 0, 0),
                com.arg_studios.arg_weaponry.weapon.model.RotationConvention.toRenderSpace(rotation));
        Vector3f mapped = placement.transformPosition(
                new Vector3f(rotated.x(), 5.0F + rotated.y(), rotated.z()));
        assertEquals(1.0F, mapped.x, 1.0E-4);
        assertEquals(0.0F, mapped.y, 1.0E-4);
        assertEquals(0.0F, mapped.z, 1.0E-4);
    }
}
