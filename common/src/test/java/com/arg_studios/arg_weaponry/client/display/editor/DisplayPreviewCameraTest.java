package com.arg_studios.arg_weaponry.client.display.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.display.editor.preview.DisplayPreviewCamera;
import org.junit.jupiter.api.Test;

/**
 * Blockbench-style preview camera: turntable orbit, pan matching the mouse, pitch clamp.
 */
class DisplayPreviewCameraTest {

    @Test
    void panMovesTheModelInTheSameDirectionAsTheMouse() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        camera.pan(20.0, 0.0, 1.0);
        assertTrue(camera.panX() > 0.0F, "dragging right moves the model right");
        camera.pan(0.0, 20.0, 1.0);
        assertTrue(camera.panY() > 0.0F, "dragging down moves the model down");
    }

    @Test
    void pitchIsClampedSoTheCameraCannotFlipUpsideDown() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        camera.orbit(0.0, 10_000.0);
        assertEquals(DisplayPreviewCamera.MAX_PITCH_DEGREES, camera.pitch(), 0.01F);
        camera.orbit(0.0, -20_000.0);
        assertEquals(-DisplayPreviewCamera.MAX_PITCH_DEGREES, camera.pitch(), 0.01F);
    }

    @Test
    void resetViewForFirstPersonIsFaceOn() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        camera.syncContext("thirdperson_righthand");
        camera.orbit(40.0, 20.0);
        camera.syncContext("firstperson_righthand");
        assertEquals(0.0F, camera.yaw(), 0.01F);
        assertEquals(0.0F, camera.pitch(), 0.01F);
        assertEquals(1.0F, camera.zoom(), 0.01F);
    }
}
