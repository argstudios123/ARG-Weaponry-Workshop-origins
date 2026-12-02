package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.Rotation;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.RotationType;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;

/**
 * The rotation contract: JSON parsing, mode semantics, matrix composition, hit geometry and the editor's inverse mapping.
 *
 * <p>All arithmetic is exercised headlessly against the same {@link HudRotationGeometry} the renderer and editor use, so a
 * renderer that disagrees with the gizmo or hit test fails here before a game launch.</p>
 */
class WeaponHudRotationTest {

    @Test
    void parsesGlobalElementAndNotificationRotation() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "rotation": {
                    "type": "2.5D",
                    "x_axis": 2,
                    "y_axis": 5,
                    "z_axis": 4,
                    "exclude_elements": [ "reloading_text", "fireModeText" ]
                  },
                  "reloading_text": {
                    "rotation": { "type": "3D", "x_axis": 10, "y_axis": 20, "z_axis": 30 }
                  },
                  "elements": {
                    "ammo_counter": {
                      "rotation": { "type": "2D", "z_axis": 45 }
                    }
                  }
                }
                """, new ValidationReport());

        Rotation global = config.rotation();
        assertNotNull(global);
        assertEquals(RotationType.TWO_POINT_FIVE_D, global.type());
        assertEquals(2.0, global.xAxis());
        assertEquals(5.0, global.yAxis());
        assertEquals(4.0, global.zAxis());
        assertTrue(global.excludes("reloading_text"));
        assertTrue(global.excludes("fireModeText"));
        assertFalse(global.excludes("ammo_counter"));

        assertEquals(RotationType.THREE_D, config.reloading().rotation().type());
        assertEquals(30.0, config.reloading().rotation().zAxis());
        assertEquals(RotationType.TWO_D, config.ammoCounter().rotation().type());
        assertEquals(45.0, config.ammoCounter().rotation().zAxis());

        assertNull(config.lowAmmo().text().rotation(), "an omitted block means no rotation");
        assertNull(config.reserveAmmo().rotation(), "an omitted block means no rotation");
    }

    @Test
    void omittedRotationLeavesOldDocumentsUntouched() throws Exception {
        WeaponHudConfig config = parse("""
                { "elements": { "ammo_counter": { "x": 4 } } }
                """, new ValidationReport());

        assertNull(config.rotation());
        assertNull(config.ammoCounter().rotation());
        assertTrue(HudRotationGeometry.identity(null));
        assertTrue(HudRotationGeometry.affine2d(null, null));
    }

    @Test
    void everyOmittedAxisDefaultsToZero() throws Exception {
        WeaponHudConfig config = parse("""
                {
                  "rotation": { "type": "3D" },
                  "elements": { "ammo_counter": { "rotation": { "type": "2.5D", "y_axis": 12 } } }
                }
                """, new ValidationReport());

        assertEquals(0.0, config.rotation().xAxis());
        assertEquals(0.0, config.rotation().yAxis());
        assertEquals(0.0, config.rotation().zAxis());
        assertEquals(0.0, config.ammoCounter().rotation().xAxis());
        assertEquals(12.0, config.ammoCounter().rotation().yAxis());
        assertEquals(0.0, config.ammoCounter().rotation().zAxis());
    }

    @Test
    void outOfRangeAnglesAreClampedAndReported() throws Exception {
        ValidationReport report = new ValidationReport();
        WeaponHudConfig config = parse("""
                { "rotation": { "type": "3D", "x_axis": 9999, "y_axis": -9999 } }
                """, report);

        assertEquals(WeaponHudConfig.Rotation.MAX_ANGLE, config.rotation().xAxis());
        assertEquals(-WeaponHudConfig.Rotation.MAX_ANGLE, config.rotation().yAxis());
        assertEquals(0.0, config.rotation().zAxis());
        assertTrue(report.count(Severity.WARNING) >= 2);
    }

    @Test
    void unknownTypeIsIgnoredAndReported() throws Exception {
        ValidationReport report = new ValidationReport();
        WeaponHudConfig config = parse("""
                {
                  "rotation": { "type": "4D", "x_axis": 10 },
                  "elements": {
                    "ammo_counter": { "rotation": { "type": "isometric", "z_axis": 10 } }
                  }
                }
                """, report);

        assertNull(config.rotation(), "an unknown global type must not rotate the HUD");
        assertNull(config.ammoCounter().rotation(), "an unknown element type must not rotate the element");
        assertTrue(report.count(Severity.WARNING) >= 2);
    }

    @Test
    void twoDIgnoresXAndYAndKeepsPerspectiveOff() {
        Rotation rotation = new Rotation(RotationType.TWO_D, 40.0, 30.0, 90.0, Set.of());
        Matrix4f matrix = HudRotationGeometry.model(rotation, 50.0F, 50.0F);
        HudRotationGeometry.Point point = HudRotationGeometry.project(matrix, 60.0F, 50.0F);

        assertEquals(50.0F, point.x(), 1.0E-4F);
        assertEquals(60.0F, point.y(), 1.0E-4F);
        assertEquals(0.0F, point.z(), 1.0E-4F);
        assertTrue(HudRotationGeometry.affine2d(rotation, null));
    }

    @Test
    void twoPointFiveDAndThreeDAreRealPerspectiveAndDiffer() {
        Rotation gentle = new Rotation(RotationType.TWO_POINT_FIVE_D, 55.0, 0.0, 0.0, Set.of());
        Rotation strong = new Rotation(RotationType.THREE_D, 55.0, 0.0, 0.0, Set.of());
        Matrix4f gentleMatrix = HudRotationGeometry.projectedModel(gentle, 50.0F, 50.0F, 100.0F);
        Matrix4f strongMatrix = HudRotationGeometry.projectedModel(strong, 50.0F, 50.0F, 100.0F);

        HudRotationGeometry.Point gentlePoint = HudRotationGeometry.project(gentleMatrix, 100.0F, 0.0F);
        HudRotationGeometry.Point strongPoint = HudRotationGeometry.project(strongMatrix, 100.0F, 0.0F);

        assertTrue(Math.abs(gentleMatrix.m23()) > 1.0E-6F, "2.5D has a perspective term");
        assertTrue(Math.abs(strongMatrix.m23()) > 1.0E-6F, "3D has a perspective term");
        assertTrue(Math.abs(gentlePoint.x() - strongPoint.x()) > 1.0E-4F
                || Math.abs(gentlePoint.y() - strongPoint.y()) > 1.0E-4F, "the two modes project differently");
        assertFalse(HudRotationGeometry.affine2d(gentle, null));
        assertFalse(HudRotationGeometry.affine2d(strong, null));
    }

    @Test
    void globalAndIndividualRotationsComposeOnce() {
        Rotation global = new Rotation(RotationType.TWO_D, 0.0, 0.0, 30.0, Set.of());
        Rotation individual = new Rotation(RotationType.TWO_D, 0.0, 0.0, 45.0, Set.of());
        Matrix4f composed = HudRotationGeometry.compose(global, 50.0F, 50.0F, 100.0F, individual, 20.0F, 20.0F,
                20.0F);
        Vector3f point = composed.transformPosition(30.0F, 20.0F, 0.0F, new Vector3f());

        Matrix4f sequence = new Matrix4f();
        sequence.translate(50.0F, 50.0F, 0.0F);
        sequence.rotateZ((float) Math.toRadians(30.0));
        sequence.translate(-50.0F, -50.0F, 0.0F);
        sequence.translate(20.0F, 20.0F, 0.0F);
        sequence.rotateZ((float) Math.toRadians(45.0));
        sequence.translate(-20.0F, -20.0F, 0.0F);
        Vector3f expected = sequence.transformPosition(30.0F, 20.0F, 0.0F, new Vector3f());

        assertEquals(expected.x, point.x, 1.0E-4F);
        assertEquals(expected.y, point.y, 1.0E-4F);
    }

    @Test
    void rotationLeavesItsPivotFixedAndHitTestFollowsTheQuad() {
        Rotation rotation = new Rotation(RotationType.TWO_POINT_FIVE_D, 30.0, 20.0, 15.0, Set.of());
        Matrix4f matrix = HudRotationGeometry.projectedModel(rotation, 50.0F, 50.0F, 100.0F);
        HudRotationGeometry.Point pivot = HudRotationGeometry.project(matrix, 50.0F, 50.0F);
        assertEquals(50.0F, pivot.x(), 1.0E-4F);
        assertEquals(50.0F, pivot.y(), 1.0E-4F);

        HudRotationGeometry.Quad quad = HudRotationGeometry.quad(matrix, 0.0F, 0.0F, 100.0F, 100.0F);
        assertTrue(HudRotationGeometry.contains(quad, 50.0, 50.0));
        assertFalse(HudRotationGeometry.contains(quad, 500.0, 500.0));
    }

    @Test
    void screenDeltaInverseUndoesATwoDRotation() {
        Rotation rotation = new Rotation(RotationType.TWO_D, 0.0, 0.0, 90.0, Set.of());
        Matrix4f matrix = HudRotationGeometry.model(rotation, 50.0F, 50.0F);
        float[] local = HudRotationGeometry.screenDeltaToLocal(matrix, 50.0F, 50.0F, 10.0, 0.0);

        assertEquals(0.0F, local[0], 1.0E-3F);
        assertEquals(-10.0F, local[1], 1.0E-3F);
    }

    @Test
    void poseConversionKeepsThePreviewTranslationAndScale() {
        org.joml.Matrix3x2f pose = new org.joml.Matrix3x2f().translate(20.0F, 30.0F).scale(2.0F, 2.0F);
        Matrix4f matrix = HudRotationGeometry.pose4(pose);
        HudRotationGeometry.Point point = HudRotationGeometry.project(matrix, 5.0F, 7.0F);
        assertEquals(30.0F, point.x(), 1.0E-4F);
        assertEquals(44.0F, point.y(), 1.0E-4F);
    }

    private static WeaponHudConfig parse(String json, ValidationReport report) throws Exception {
        JsonObject root = JsoncReader.parse(json).getAsJsonObject();
        return WeaponHudConfigParser.parse(root, "test_pack", "hud_ui/test.json",
                new ResourceId("test_pack", "test"), report);
    }
}
