package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Vanilla parent placements: left/right hands are mirrors, shelf and item-frame match 26.3.
 */
class DisplayPreviewVanillaTest {

    @Test
    void thirdPersonLeftAndRightAreMirrorsForTheSameAuthoredValues() {
        DisplayTransform transform = new DisplayTransform(new Vec3(2.0F, 1.0F, -3.0F), new Vec3(10.0F, 20.0F, 30.0F),
                new Vec3(0.5F, 0.5F, 0.5F));
        Matrix4f right = DisplayPreviewVanilla.thirdPersonItem(false)
                .mul(StaticWeaponPlacement.localTransform(transform, false));
        Matrix4f left = DisplayPreviewVanilla.thirdPersonItem(true)
                .mul(StaticWeaponPlacement.localTransform(transform, true));
        Vector3f r = right.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f l = left.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        assertEquals(-r.x, l.x, 0.05F, "left-hand world X is the mirror of right-hand world X");
        assertEquals(r.y, l.y, 0.05F);
        assertEquals(r.z, l.z, 0.08F);
    }

    @Test
    void firstPersonLeftNegatesX() {
        Vector3f right = DisplayPreviewVanilla.firstPersonItem(false)
                .transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f left = DisplayPreviewVanilla.firstPersonItem(true)
                .transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        assertEquals(DisplayPreviewVanilla.FIRST_PERSON_AREA_X, right.x, 1.0E-5F);
        assertEquals(-DisplayPreviewVanilla.FIRST_PERSON_AREA_X, left.x, 1.0E-5F);
        assertEquals(DisplayPreviewVanilla.FIRST_PERSON_AREA_Y, right.y, 1.0E-5F);
        assertEquals(DisplayPreviewVanilla.FIRST_PERSON_AREA_Z, right.z, 1.0E-5F);
        assertEquals(right.y, left.y, 0.0F);
        assertEquals(right.z, left.z, 0.0F);
    }

    @Test
    void itemFrameItemIsHalfScaleInFrontOfTheFrame() {
        Vector3f origin = DisplayPreviewVanilla.itemFrameItem().transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f unit = DisplayPreviewVanilla.itemFrameItem()
                .transformPosition(1.0F, 0.0F, 0.0F, new Vector3f()).sub(origin);
        assertEquals(DisplayPreviewVanilla.ITEM_FRAME_ITEM_SCALE, unit.length(), 1.0E-4F);
        assertEquals(0.0F, origin.x, 1.0E-4F);
        assertEquals(0.5F, origin.y, 1.0E-4F);
        assertTrue(origin.z < -0.5F, "the item sits in front of the north face of the support block");
    }

    @Test
    void shelfItemIsQuarterScaleOnTheFrontFace() {
        Matrix4f item = DisplayPreviewVanilla.shelfItem(-0.5F, 0.5F);
        Vector3f origin = item.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f unit = item.transformPosition(1.0F, 0.0F, 0.0F, new Vector3f()).sub(origin);
        assertEquals(DisplayPreviewVanilla.SHELF_ITEM_SCALE, unit.length(), 1.0E-4F);
        assertEquals(0.0F, origin.x, 1.0E-4F);
        assertEquals(0.5F, origin.y, 1.0E-4F);
    }

    @Test
    void identityFixedItemCentreLiesInTheFrameOpeningAndMatchesTheGizmo() {
        Matrix4f item = DisplayPreviewProjection.itemMatrix("fixed", DisplayTransform.IDENTITY);
        Vector3f centre = item.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        assertTrue(DisplayPreviewVanilla.contains(centre, DisplayPreviewVanilla.itemFrameSlotBounds()),
                "fixed item centre " + centre + " should lie in the frame opening");
        assertGizmoOriginEqualsItemCentre("fixed", item, centre);
    }

    @Test
    void identityShelfItemCentreLiesInTheCentreSlotAndMatchesTheGizmo() {
        Matrix4f item = DisplayPreviewProjection.itemMatrix("on_shelf", DisplayTransform.IDENTITY);
        Vector3f centre = item.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        assertTrue(DisplayPreviewVanilla.contains(centre, DisplayPreviewVanilla.shelfSlotBounds()),
                "shelf item centre " + centre + " should lie in the centre slot");
        assertGizmoOriginEqualsItemCentre("on_shelf", item, centre);
        Vector3f left = DisplayPreviewVanilla.shelfItem(0, 0.0F, 0.0F)
                .transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f right = DisplayPreviewVanilla.shelfItem(2, 0.0F, 0.0F)
                .transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        assertEquals(DisplayPreviewVanilla.SHELF_SLOT_SPACING, Math.abs(centre.x - left.x), 1.0E-4F);
        assertEquals(DisplayPreviewVanilla.SHELF_SLOT_SPACING, Math.abs(right.x - centre.x), 1.0E-4F);
        assertEquals(centre.y, left.y, 1.0E-4F);
        assertEquals(centre.z, left.z, 1.0E-4F);
    }

    private static void assertGizmoOriginEqualsItemCentre(String context, Matrix4f item, Vector3f centre) {
        DisplayPreviewProjection.Camera camera = DisplayPreviewProjection.viewport(
                0.0F, 0.0F, 1.0F, 35.0F, -20.0F, 0.0F, 0.5F, 0.0F, false, 8, 8, 400, 300);
        Matrix4f parent = DisplayPreviewProjection.itemAnchor(context);
        Matrix4f gizmo = DisplayPreviewProjection.gizmoPose(item, parent, false, false, camera, new Vector3f());
        Vector3f gizmoOrigin = gizmo.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        assertEquals(centre.x, gizmoOrigin.x, 1.0E-4F, context);
        assertEquals(centre.y, gizmoOrigin.y, 1.0E-4F, context);
        assertEquals(centre.z, gizmoOrigin.z, 1.0E-4F, context);
    }
}
