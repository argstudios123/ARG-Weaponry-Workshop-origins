package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.crosshair.CrosshairVisibility;
import org.junit.jupiter.api.Test;

/**
 * Where ARG's custom weapon crosshair may be drawn.
 *
 * <p>The rule is stated over the camera and the screen, so both third-person modes (rear and front) are covered by the same
 * "not first person" fact - the camera is not at the player's eye in either, and a crosshair there marks nothing.</p>
 */
class CrosshairVisibilityTest {

    @Test
    void theCrosshairIsDrawnInFirstPerson() {
        assertTrue(CrosshairVisibility.allowsCustomCrosshair(true, false));
    }

    @Test
    void bothThirdPersonModesHideIt() {
        // Third person rear and third person front are both "not the first-person camera".
        assertFalse(CrosshairVisibility.allowsCustomCrosshair(false, false));
    }

    @Test
    void theAttachmentScreenHidesIt() {
        assertFalse(CrosshairVisibility.allowsCustomCrosshair(true, true),
                "the customization screen owns the interface, so the gameplay crosshair is not drawn over it");
        assertFalse(CrosshairVisibility.allowsCustomCrosshair(false, true));
    }
}
