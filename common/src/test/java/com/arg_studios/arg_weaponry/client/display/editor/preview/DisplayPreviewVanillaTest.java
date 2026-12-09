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
        assertEquals(0.56F, right.x, 1.0E-5F);
        assertEquals(-0.56F, left.x, 1.0E-5F);
        assertEquals(right.y, left.y, 0.0F);
        assertEquals(right.z, left.z, 0.0F);
    }

    @Test
    void itemFrameItemIsHalfScaleInFrontOfTheFrame() {
        Vector3f origin = DisplayPreviewVanilla.itemFrameItem().transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        assertEquals(DisplayPreviewVanilla.ITEM_FRAME_ITEM_SCALE, 0.5F, 0.0F);
        assertTrue(origin.z != 0.0F, "the item sits off the frame backing");
    }

    @Test
    void shelfItemIsQuarterScaleOnTheFrontFace() {
        Matrix4f item = DisplayPreviewVanilla.shelfItem(-0.5F, 0.5F);
        Vector3f origin = item.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f unit = item.transformPosition(1.0F, 0.0F, 0.0F, new Vector3f()).sub(origin);
        assertEquals(DisplayPreviewVanilla.SHELF_ITEM_SCALE, unit.length(), 1.0E-4F);
        assertEquals(0.5F, origin.x, 1.0E-4F);
    }
}
