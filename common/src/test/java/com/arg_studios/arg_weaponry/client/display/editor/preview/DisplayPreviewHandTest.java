package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
