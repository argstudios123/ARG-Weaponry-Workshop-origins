package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Blockbench display-mode cameras convert 16-unit positions into block-space look-ats.
 */
class DisplayPreviewCameraTest {

    @Test
    void blockbenchFirstPersonCameraIsAtEyeHeightLookingForward() {
        DisplayPreviewCamera.Look look = DisplayPreviewCamera.FIRST_PERSON;
        assertEquals(0.0F, look.fromX(), 0.0F);
        assertEquals(24.0F / 16.0F, look.fromY(), 1.0E-4F);
        assertEquals(32.4F / 16.0F, look.fromZ(), 1.0E-4F);
        assertEquals(24.0F / 16.0F, look.atY(), 1.0E-4F);
        assertTrue(look.firstPerson());
    }

    @Test
    void blockbenchThirdPersonLooksFromTheSouthwestAtTheTorso() {
        DisplayPreviewCamera.Look look = DisplayPreviewCamera.THIRDPERSON;
        assertEquals(-44.0F / 16.0F, look.fromX(), 1.0E-4F);
        assertEquals(14.0F / 16.0F, look.atY(), 1.0E-4F);
        assertTrue(look.distance() > 1.0F);
    }
}
