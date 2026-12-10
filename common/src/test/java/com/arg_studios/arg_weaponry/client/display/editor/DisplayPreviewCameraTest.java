package com.arg_studios.arg_weaponry.client.display.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewCamera;
import org.junit.jupiter.api.Test;

/**
 * Blockbench display-mode camera: turntable orbit, pan matching the mouse, per-slot presets.
 */
class DisplayPreviewCameraTest {

    @Test
    void panMovesTheModelInTheSameDirectionAsTheMouse() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        camera.syncContext("thirdperson_righthand");
        camera.pan(20.0, 0.0, 1.0);
        assertTrue(camera.panX() > 0.0F, "dragging right moves the model right");
        camera.pan(0.0, 20.0, 1.0);
        assertTrue(camera.panY() > 0.0F, "dragging down moves the model down");
    }

    @Test
    void orbitMouseRightDecreasesYawSoTheFrontFollowsTheCursor() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        camera.syncContext("thirdperson_righthand");
        float start = camera.yaw();
        camera.orbit(20.0, 0.0);
        assertTrue(camera.yaw() < start, "Blockbench rotateLeft on mouse-right");
    }

    @Test
    void pitchIsClampedSoTheCameraCannotFlipUpsideDown() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        camera.syncContext("thirdperson_righthand");
        camera.orbit(0.0, 10_000.0);
        assertEquals(DisplayPreviewCamera.MAX_PITCH_DEGREES, camera.pitch(), 0.01F);
        camera.orbit(0.0, -20_000.0);
        assertEquals(-DisplayPreviewCamera.MAX_PITCH_DEGREES, camera.pitch(), 0.01F);
    }

    @Test
    void firstPersonLocksOrbitAndPanAndUsesBlockbenchEyeCamera() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        camera.syncContext("firstperson_righthand");
        assertTrue(camera.firstPerson());
        assertEquals(DisplayPreviewCamera.FIRST_PERSON.yaw(), camera.yaw(), 0.01F);
        assertEquals(DisplayPreviewCamera.FIRST_PERSON.pitch(), camera.pitch(), 0.01F);
        float yaw = camera.yaw();
        float panX = camera.panX();
        camera.orbit(40.0, 20.0);
        camera.pan(20.0, 20.0, 1.0);
        assertEquals(yaw, camera.yaw(), 0.01F);
        assertEquals(panX, camera.panX(), 0.01F);
    }

    @Test
    void thirdPersonUsesBlockbenchLoadThirdRightAngle() {
        DisplayPreviewCamera.Look look = DisplayPreviewCamera.preset("thirdperson_righthand");
        assertEquals(DisplayPreviewCamera.THIRDPERSON.yaw(), look.yaw(), 0.01F);
        assertEquals(DisplayPreviewCamera.THIRDPERSON.atY(), look.atY(), 0.01F);
        assertFalse(look.firstPerson());
    }

    @Test
    void resetViewRestoresTheContextPreset() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        camera.syncContext("ground");
        camera.orbit(40.0, 20.0);
        camera.reset();
        assertEquals(DisplayPreviewCamera.GROUND.yaw(), camera.yaw(), 0.01F);
        assertEquals(DisplayPreviewCamera.GROUND.pitch(), camera.pitch(), 0.5F);
    }
}
