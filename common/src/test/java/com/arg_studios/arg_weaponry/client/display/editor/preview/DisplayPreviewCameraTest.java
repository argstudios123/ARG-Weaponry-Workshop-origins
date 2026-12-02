package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The display editor's interactive camera has documented limits and a single configurable default. */
class DisplayPreviewCameraTest {

    @Test
    void startsAtTheDocumentedCloserDefault() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        assertEquals(DisplayPreviewCamera.DEFAULT_ZOOM, camera.zoom(), 0.0F);
        assertTrue(camera.zoom() > 1.0F, "the preview starts closer than the old neutral scale");
        assertEquals(0.0F, camera.yaw(), 0.0F);
        assertEquals(0.0F, camera.pitch(), 0.0F);
    }

    @Test
    void wheelZoomIsClampedToSensibleLimits() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        for (int i = 0; i < 100; i++) camera.zoom(10.0);
        assertEquals(DisplayPreviewCamera.MAX_ZOOM, camera.zoom(), 1.0E-6F);
        for (int i = 0; i < 100; i++) camera.zoom(-10.0);
        assertEquals(DisplayPreviewCamera.MIN_ZOOM, camera.zoom(), 1.0E-6F);
    }

    @Test
    void orbitCannotFlipPastTheVerticalLimit() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        for (int i = 0; i < 100; i++) camera.orbit(0.0, 100.0);
        assertEquals(-DisplayPreviewCamera.MAX_PITCH_DEGREES, camera.pitch(), 1.0E-4F);
        for (int i = 0; i < 200; i++) camera.orbit(0.0, -100.0);
        assertEquals(DisplayPreviewCamera.MAX_PITCH_DEGREES, camera.pitch(), 1.0E-4F);
    }

    @Test
    void panUsesGuiScaleAndResetRestoresTheDefaultView() {
        DisplayPreviewCamera camera = new DisplayPreviewCamera();
        camera.pan(20.0, 10.0, 2.0);
        assertEquals(0.5F, camera.panX(), 1.0E-5F);
        assertEquals(-0.25F, camera.panY(), 1.0E-5F);
        camera.orbit(20.0, 10.0);
        camera.zoom(2.0);
        camera.reset();
        assertEquals(DisplayPreviewCamera.DEFAULT_ZOOM, camera.zoom(), 0.0F);
        assertEquals(0.0F, camera.panX(), 0.0F);
        assertEquals(0.0F, camera.yaw(), 0.0F);
        assertEquals(0.0F, camera.pitch(), 0.0F);
    }
}
