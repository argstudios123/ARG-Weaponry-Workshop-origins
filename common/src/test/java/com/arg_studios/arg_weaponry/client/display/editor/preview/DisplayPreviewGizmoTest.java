package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void aForeshortenedAxisMapsVerticalMouseMovement() {
        float[] intoCamera = {0.5F, 0.2F};
        assertTrue(DisplayPreviewGizmo.moveDelta(0.0F, -10.0F, intoCamera) > 0.0F,
                "mouse up increases the foreshortened axis");
        assertTrue(DisplayPreviewGizmo.moveDelta(0.0F, 10.0F, intoCamera) < 0.0F);
    }

    @Test
    void aForeshortenedTipIsStillHittable() {
        float[][] axes = {
                {40.0F, 0.0F},
                {0.0F, -40.0F},
                {1.0F, 0.5F}
        };
        assertEquals(DisplayPreviewGizmo.Axis.Z, DisplayPreviewGizmo.hit(1.0F, 0.5F, 0.0F, 0.0F, axes));
    }

    @Test
    void xRingLiesInTheYzPlane() {
        float[][] ring = DisplayPreviewGizmo.ring(0, 8);
        for (float[] p : ring) {
            assertEquals(0.0F, p[0], 1.0E-5F);
            assertEquals(1.0F, p[1] * p[1] + p[2] * p[2], 1.0E-4F);
        }
    }

    @Test
    void hitRingSelectsTheProjectedEllipse() {
        float[][][] rings = new float[3][][];
        rings[0] = new float[][] {{10, 0}, {0, 5}, {-10, 0}, {0, -5}};
        rings[1] = new float[][] {{40, 40}, {50, 40}, {50, 50}, {40, 50}};
        rings[2] = new float[][] {{80, 0}, {90, 0}, {90, 10}, {80, 10}};
        assertEquals(DisplayPreviewGizmo.Axis.X, DisplayPreviewGizmo.hitRing(10.0F, 1.0F, rings));
    }
}
