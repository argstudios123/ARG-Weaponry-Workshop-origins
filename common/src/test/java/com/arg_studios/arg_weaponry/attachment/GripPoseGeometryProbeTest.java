package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnector;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorTransform;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.GripPoseFeature;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentDefinitionLoader;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentLoadResult;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.client.render.WeaponModelCache;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.grip.GripPoseGeometry;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Temporary numeric probe of the shipped support-hand placement: the grip feature, the locator in weapon space, the arm
 * bone's pivot, the arm's reference cube and its hand end, and the error each candidate anchor produces.
 */
class GripPoseGeometryProbeTest {

    @Test
    void printTheShippedSupportHandPlacement(@TempDir Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        AttachmentRegistry registry = registry(pack);
        AttachmentDefinition grip = registry.find("arg_pack:skeleton_grip").orElse(null);
        assertNotNull(grip, "the shipped skeleton grip is registered");
        GripPoseFeature feature = grip.feature(GripPoseFeature.class);
        assertNotNull(feature, "the shipped skeleton grip declares grip_pose");
        log("feature mode=%s locator=%s blendIn=%.2f blendOut=%.2f", feature.mode(), feature.handTargetBone(),
                feature.blendInSeconds(), feature.blendOutSeconds());

        WeaponModel weapon = WeaponModelCache.instance()
                .get(pack, new ResourceId("arg_pack", "weapons/dmrs/m100_dmr/m100_dmr"));
        WeaponModel attachment = ConnectorCatalog.instance().model(pack, grip.model());
        assertNotNull(weapon);
        assertNotNull(attachment);

        ModelBone armBone = supportArmBone(weapon);
        assertNotNull(armBone, "the weapon declares a cube-carrying left arm bone");
        ModelBone locator = attachment.bone(feature.handTargetBone());
        AttachmentConnector own = ConnectorResolver.find(attachment, "grip");
        assertNotNull(locator, "the attachment model declares the locator");
        assertNotNull(own, "the attachment model declares its own connector");
        log("arm bone '%s' pivot=%s rotation=%s", armBone.name(), fmt(armBone.pivot()), fmt(armBone.rotation()));
        log("locator '%s' pivot=%s rotation=%s parent=%s", locator.name(), fmt(locator.pivot()),
                fmt(locator.rotation()), locator.parent());
        log("attachment connector bone '%s' slot '%s' official=%s", own.boneName(), own.slotName(),
                own.isOfficialPrefix());
        log("weapon exposes a mount for slot '%s': %s", own.slotName(),
                ConnectorResolver.find(weapon, own.slotName()) != null);
        probe(weapon, attachment, armBone, locator, own);
    }

    private static void probe(WeaponModel weapon, WeaponModel attachment, ModelBone armBone, ModelBone locator,
                              AttachmentConnector own) {
        AttachmentConnector host = ConnectorResolver.find(weapon, own.slotName());
        assertNotNull(host, "the weapon exposes a mount for the slot");
        log("host mount bone '%s' pivot in model space = %s", host.boneName(),
                fmt(ConnectorTransform.pivotInModelSpace(weapon, host.boneName())));
        GripPoseGeometry.Placement placement = GripPoseGeometry.place(weapon, null, armBone, attachment, host, own,
                locator);
        assertNotNull(placement, "the placement resolves");
        log("locator target = %s", fmt(placement.locator()));
        log("visible palm before = %s", fmt(placement.palmBefore()));
        log("palm-anchored offset = %s (|%.3f| units, %.3f blocks)", fmt(placement.offset()),
                length(placement.offset()), length(placement.offset()) / 16.0F);
        log("rotation channel = %s", placement.rotation() == null ? "kept from the animation" : placement.rotation());

        Vector3f palmAfter = new Vector3f(placement.palmBefore()).add(toVector(placement.offset()));
        log("visible palm after the offset = %s ; distance to the locator %.4f units", fmt(palmAfter),
                palmAfter.distance(placement.locator()));
        assertTrue(palmAfter.distance(placement.locator()) < 1.0E-3F,
                "the visible palm lands exactly on the attachment's hand locator");
        assertNull(placement.rotation(), "an unrotated locator leaves the arm's orientation to the animation");
    }

    private static float length(Vec3 vector) {
        return (float) Math.sqrt(vector.x() * vector.x() + vector.y() * vector.y() + vector.z() * vector.z());
    }

    private static Vector3f toVector(Vec3 point) {
        return new Vector3f(point.x(), point.y(), point.z());
    }

    private static ModelBone supportArmBone(WeaponModel model) {
        ModelBone fallback = null;
        for (ModelBone bone : model.bonesInOrder()) {
            if (ModelBoneNames.armSideOf(bone.name()) != ModelBoneNames.ArmSide.LEFT) {
                continue;
            }
            if (fallback == null) {
                fallback = bone;
            }
            for (BoneMesh mesh : bone.meshes()) {
                if (mesh.source() == BoneMesh.Source.CUBE) {
                    return bone;
                }
            }
        }
        return fallback;
    }

    private static AttachmentRegistry registry(ContentPack pack) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult loaded = AttachmentDefinitionLoader.load(List.of(pack), report);
        return AttachmentRegistry.of(loaded.definitions(), report);
    }

    private static String fmt(Vec3 vector) {
        return fmt(new Vector3f(vector.x(), vector.y(), vector.z()));
    }

    private static String fmt(Vector3f vector) {
        return String.format(Locale.ROOT, "(%.4f, %.4f, %.4f)", vector.x, vector.y, vector.z);
    }

    private static void log(String format, Object... arguments) {
        System.out.println("[PROBE] " + String.format(Locale.ROOT, format, arguments));
    }
}
