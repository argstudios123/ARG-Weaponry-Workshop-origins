package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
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
 * The alignment rule end to end: {@code host mount frame * inverse(attachment connector frame)}.
 *
 * <p>Each case asserts the relationship the rule describes - the attachment's connector lands exactly on the weapon's mount,
 * with the mount's orientation - rather than the value of one matrix, so the test follows the rule and not today's constants.
 * The shipped models are used wherever possible; synthetic chains cover the rotations and nesting the shipped content does not
 * exercise yet.</p>
 */
class AttachmentAlignmentTest {

    private static final String WEAPON_MODEL = "models/weapons/dmrs/m100_dmr/m100_dmr.json";
    private static final String SCOPE_MODEL = "models/attachments/scopes/sassy_dmr_scope.json";

    @Test
    void theShippedOpticLandsExactlyOnTheShippedMount(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        WeaponModel weapon = model(pack, WEAPON_MODEL);
        WeaponModel optic = model(pack, SCOPE_MODEL);

        Vector3f landed = aligned(weapon, "am_scope", optic, "ac_scope")
                .transformPosition(vector(ConnectorTransform.pivotInModelSpace(optic, "ac_scope")));
        Vec3 mount = ConnectorTransform.pivotInModelSpace(weapon, "am_scope");

        assertEquals(mount.x(), landed.x, 1.0E-4F, "the connector lands on the mount, not near it");
        assertEquals(mount.y(), landed.y, 1.0E-4F);
        assertEquals(mount.z(), landed.z, 1.0E-4F);
    }

    @Test
    void theMountTranslationIsWhatThePoseStackDoesNotCarry(@TempDir Path root) throws Exception {
        WeaponModel weapon = model(ShippedPackFixture.copyInto(root), WEAPON_MODEL);
        Vec3 mount = ConnectorTransform.pivotInModelSpace(weapon, "am_scope");

        Vector3f origin = ConnectorTransform.mountPlacement(weapon, "am_scope").transformPosition(new Vector3f());

        assertEquals(mount.x(), origin.x, 1.0E-4F, "mountPlacement moves the origin to the mount pivot");
        assertEquals(mount.y(), origin.y, 1.0E-4F);
        assertEquals(mount.z(), origin.z, 1.0E-4F);
        assertTrue(mount.y() > 1.0F, "the shipped mount is well above the model origin, so omitting this translation is visible");
    }

    @Test
    void aRotatedConnectorAlignsByItsOrientationAndNotOnlyItsPosition() {
        WeaponModel weapon = model(new ModelBone("am_scope", null, new Vec3(0.0F, 10.0F, 2.0F), Vec3.ZERO,
                List.of(), List.of()));
        ModelBone connector = new ModelBone("ac_scope", null, new Vec3(3.0F, -1.0F, 4.0F),
                new Vec3(0.0F, 90.0F, 0.0F), List.of(), List.of());
        WeaponModel optic = model(connector);

        Matrix4f alignment = aligned(weapon, "am_scope", optic, "ac_scope");
        Vector3f mount = new Vector3f(0.0F, 10.0F, 2.0F);

        // A point one unit along the connector's own axis is first drawn rotated (that is what the model shows) and must then
        // come out one unit along the mount's matching axis. A yaw of +90 degrees maps +X to -Z, so the drawn point is
        // p + (0, 0, -1) and the mount's +X point is the target.
        Vector3f drawnX = new Vector3f(3.0F, -1.0F, 4.0F).add(0.0F, 0.0F, -1.0F);
        Vector3f alignedX = alignment.transformPosition(drawnX);
        assertEquals(mount.x + 1.0F, alignedX.x, 1.0E-4F, "the rotated basis is brought back onto the mount's basis: " + alignedX);
        assertEquals(mount.y, alignedX.y, 1.0E-4F);
        assertEquals(mount.z, alignedX.z, 1.0E-4F);

        // And the rotation is really undone, not merely copied: without the connector's inverse the axis would stay rotated.
        assertEquals(mount.x, alignment.transformPosition(vector(connector.pivot())).x, 1.0E-4F,
                "and the connector pivot itself lands on the mount");
    }

    @Test
    void aConnectorUnderARotatedParentStillAligns() {
        ModelBone connector = new ModelBone("ac_scope", "body", new Vec3(2.0F, 4.0F, 1.0F), Vec3.ZERO, List.of(),
                List.of());
        ModelBone parent = new ModelBone("body", null, new Vec3(0.0F, 4.0F, 0.0F), new Vec3(0.0F, 0.0F, 90.0F),
                List.of(), List.of(connector));
        WeaponModel optic = model(parent);
        WeaponModel weapon = model(new ModelBone("am_scope", null, new Vec3(0.0F, 7.0F, -3.0F), Vec3.ZERO, List.of(),
                List.of()));

        Vec3 composed = ConnectorTransform.pivotInModelSpace(optic, "ac_scope");
        Vector3f landed = aligned(weapon, "am_scope", optic, "ac_scope").transformPosition(vector(composed));

        assertEquals(0.0F, landed.x, 1.0E-4F, "a nested connector is resolved through its parent: " + landed);
        assertEquals(7.0F, landed.y, 1.0E-4F);
        assertEquals(-3.0F, landed.z, 1.0E-4F);
        assertNotEquals(connector.pivot().x(), composed.x(), 1.0E-4F, "the parent rotation really moved the connector");
    }

    @Test
    void everyWeaponMountGetsItsOwnFrame(@TempDir Path root) throws Exception {
        WeaponModel weapon = model(ShippedPackFixture.copyInto(root), WEAPON_MODEL);
        List<String> mounts = List.of("am_stock", "am_scope", "am_grip", "am_muzzle");
        for (String mount : mounts) {
            Vec3 pivot = ConnectorTransform.pivotInModelSpace(weapon, mount);
            Vector3f placed = ConnectorTransform.mountPlacement(weapon, mount).transformPosition(new Vector3f());
            assertEquals(pivot.x(), placed.x, 1.0E-4F, mount + " has its own frame");
            assertEquals(pivot.y(), placed.y, 1.0E-4F);
            assertEquals(pivot.z(), placed.z, 1.0E-4F);
        }
        assertNotEquals(ConnectorTransform.pivotInModelSpace(weapon, "am_stock").z(),
                ConnectorTransform.pivotInModelSpace(weapon, "am_muzzle").z(), 1.0E-3F,
                "the four mounts are genuinely different points");
    }

    @Test
    void applyingTheMountTwiceIsNotTheSameAsApplyingItOnce(@TempDir Path root) throws Exception {
        WeaponModel weapon = model(ShippedPackFixture.copyInto(root), WEAPON_MODEL);
        Matrix4f mount = ConnectorTransform.mountPlacement(weapon, "am_scope");

        Vector3f once = new Matrix4f(mount).transformPosition(new Vector3f());
        Vector3f twice = new Matrix4f(mount).mul(new Matrix4f(mount)).transformPosition(new Vector3f());

        assertNotEquals(once.y, twice.y, 1.0E-4F,
                "the mount matrix is a translation of the pivot, so applying it twice moves any attachment a whole pivot "
                        + "away - the double application this rule exists to avoid");
        assertNotEquals(once.z, twice.z, 1.0E-4F);
    }

    private static Matrix4f aligned(WeaponModel weapon, String mountBone, WeaponModel attachment, String connectorBone) {
        return new Matrix4f(ConnectorTransform.mountPlacement(weapon, mountBone))
                .mul(ConnectorTransform.attachmentPlacement(attachment, ConnectorResolver.find(attachment,
                        slotOf(connectorBone))));
    }

    private static String slotOf(String connectorBone) {
        return connectorBone.startsWith("ac_") ? connectorBone.substring(3) : connectorBone;
    }

    private static Vector3f vector(Vec3 point) {
        return new Vector3f(point.x(), point.y(), point.z());
    }

    private static WeaponModel model(ModelBone... roots) {
        List<ModelBone> all = List.of(roots);
        return new WeaponModel(new ResourceId("arg_pack", "test/preview"), "test", "1.12.0", 16, 16, all, all, 0, 0);
    }

    private static WeaponModel model(ContentPack pack, String relative) throws Exception {
        Path file = pack.root().resolve("assets/arg_pack").resolve(relative);
        assertTrue(Files.isRegularFile(file), "the shipped model is missing: " + file);
        JsonObject document = JsoncReader.parse(Files.readString(file)).getAsJsonObject();
        ResourceId id = new ResourceId("arg_pack", relative.substring("models/".length(), relative.length() - 5));
        WeaponModel model = BedrockGeometryParser.parse(pack.id(), id, relative, document, new ValidationReport());
        assertTrue(model != null, "the shipped model parses: " + relative);
        return model;
    }
}
