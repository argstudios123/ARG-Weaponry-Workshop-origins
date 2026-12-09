package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Preview third-person hand offset matches vanilla {@code ItemInHandLayer}.
 */
class DisplayPreviewHandTest {

    @Test
    void rightHandOffsetMatchesVanillaItemInHandLayer() {
        Vector3f offset = DisplayPreviewHand.itemOffset(false);
        assertEquals(1.0F / 16.0F, offset.x, 1.0E-6F);
        assertEquals(0.125F, offset.y, 1.0E-6F);
        assertEquals(-0.625F, offset.z, 1.0E-6F);
    }

    @Test
    void leftHandMirrorsTheXOffset() {
        Vector3f offset = DisplayPreviewHand.itemOffset(true);
        assertEquals(-1.0F / 16.0F, offset.x, 1.0E-6F);
        assertEquals(DisplayPreviewHand.itemOffset(false).y, offset.y, 0.0F);
        assertEquals(DisplayPreviewHand.itemOffset(false).z, offset.z, 0.0F);
    }

    @Test
    void entityItemPlacementIncludesTheStandingItemPose() {
        org.joml.Vector4f origin = DisplayPreviewHand.entityItemPlacement(false)
                .transform(new org.joml.Vector4f(0.0F, 0.0F, 0.0F, 1.0F));
        assertTrue(Math.abs(origin.x) + Math.abs(origin.y) + Math.abs(origin.z) > 0.05F,
                "the vanilla entity chain moves the item off the model origin");
        assertEquals(-18.0F, DisplayPreviewHand.ITEM_POSE_X_DEGREES, 0.05F);
    }
}
