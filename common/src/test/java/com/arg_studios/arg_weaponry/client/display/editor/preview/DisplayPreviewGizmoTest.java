package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DisplayPreviewGizmoTest {

    @Test
    void firstPersonXAxisPointsRightOnScreen() {
        float[] axis = DisplayPreviewGizmo.screenAxis(0.0F, 0.0F, DisplayPreviewGizmo.Axis.X, true);
        assertTrue(axis[0] > 0.0F);
        assertEquals(0.0F, axis[1], 0.01F);
    }

    @Test
    void hitSelectsTheNearestAxis() {
        float[][] axes = {
                {40.0F, 0.0F},
                {0.0F, -40.0F},
                {0.0F, 0.0F}
        };
        assertEquals(DisplayPreviewGizmo.Axis.X, DisplayPreviewGizmo.hit(20.0F, 1.0F, 0.0F, 0.0F, axes));
        assertEquals(DisplayPreviewGizmo.Axis.Y, DisplayPreviewGizmo.hit(1.0F, -20.0F, 0.0F, 0.0F, axes));
    }

    @Test
    void moveDeltaFollowsTheAxis() {
        float delta = DisplayPreviewGizmo.moveDelta(40.0F, 0.0F, new float[] {40.0F, 0.0F});
        assertTrue(delta > 0.0F);
    }
}
