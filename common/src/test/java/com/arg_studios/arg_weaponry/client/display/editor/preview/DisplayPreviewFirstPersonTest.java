package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * First-person preview matches Blockbench's first-person display slot.
 */
class DisplayPreviewFirstPersonTest {

    @Test
    void blockbenchFirstPersonValuesLandInTheLowerRightQuarterOfTheFrame() {
        DisplayPreviewProjection.Camera camera = letterboxedFirstPerson();
        DisplayTransform transform = new DisplayTransform(new Vec3(4.25F, -3.5F, -11.5F), Vec3.ZERO,
                new Vec3(1.0F, 1.0F, 1.0F));
        Matrix4f item = DisplayPreviewProjection.itemMatrix("firstperson_righthand", transform);
        float[] origin = DisplayPreviewProjection.projectItemOrigin(camera, item);
        assertTrue(camera.contains(origin[0], origin[1]),
                "item centre (" + origin[0] + ", " + origin[1] + ") inside the frame "
                        + camera.x0() + "," + camera.y0() + " -> " + camera.x1() + "," + camera.y1());
        float midX = camera.x0() + camera.width() / 2.0F;
        float midY = camera.y0() + camera.height() / 2.0F;
        assertTrue(origin[0] > midX, "lower-right quarter: x=" + origin[0] + " mid=" + midX);
        assertTrue(origin[1] > midY, "lower-right quarter: y=" + origin[1] + " mid=" + midY);
        DisplayPreviewProjection.Projected gizmo = DisplayPreviewProjection.project(camera,
                "firstperson_righthand", transform, false, new Vector3f(), 0.0F, 0.0F);
        assertEquals(origin[0], gizmo.x(), 0.05F);
        assertEquals(origin[1], gizmo.y(), 0.05F);
        float[] zAxis = gizmo.axes()[2];
        float zLength = (float) Math.sqrt(zAxis[0] * zAxis[0] + zAxis[1] * zAxis[1]);
        assertTrue(zLength > 8.0F, "Z arrow is visible on screen, length=" + zLength);
    }

    @Test
    void firstPersonZDragMovesAlongTheForeshortenedAxis() {
        DisplayPreviewProjection.Camera camera = letterboxedFirstPerson();
        DisplayPreviewProjection.Projected gizmo = DisplayPreviewProjection.project(camera,
                "firstperson_righthand", DisplayTransform.IDENTITY, false);
        float[] screen = gizmo.axes()[2];
        float delta = DisplayPreviewGizmo.moveDelta(screen[0], screen[1], screen);
        assertTrue(delta > 0.0F, "dragging along +Z increases TZ, delta=" + delta);
    }

    private static DisplayPreviewProjection.Camera letterboxedFirstPerson() {
        DisplayPreviewCamera live = new DisplayPreviewCamera();
        live.syncContext("firstperson_righthand");
        DisplayPreviewProjection.Camera full = DisplayPreviewProjection.of(live, 8, 8, 900, 700);
        int[] frame = DisplayPreviewProjection.gameViewport(full, 16.0F / 9.0F);
        return new DisplayPreviewProjection.Camera(full.panX(), full.panY(), 1.0F, full.yaw(), full.pitch(),
                full.atX(), full.atY(), full.atZ(), true,
                frame[0], frame[1], frame[0] + frame[2], frame[1] + frame[3]);
    }
}
