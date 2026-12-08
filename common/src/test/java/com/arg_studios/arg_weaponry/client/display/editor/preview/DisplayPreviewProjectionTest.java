package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/**
 * The gizmo origin is the projection of the item origin through the same matrices the preview uses.
 */
class DisplayPreviewProjectionTest {

    @Test
    void gizmoOriginMatchesTheProjectedItemOrigin() {
        DisplayPreviewProjection.Camera camera = new DisplayPreviewProjection.Camera(
                0.0F, 0.0F, 1.0F, 35.0F, -20.0F, 0.0F, 0.1875F, 0.0F, false, 400, 300);
        DisplayTransform transform = new DisplayTransform(new Vec3(0.0F, 5.16F, 0.0F), Vec3.ZERO,
                new Vec3(1.25F, 1.25F, 1.25F));
        Matrix4f item = DisplayPreviewProjection.itemMatrix("ground", transform);
        DisplayPreviewProjection.Projected gizmo = DisplayPreviewProjection.project(camera, item, 10, 20);
        Matrix4f pip = new Matrix4f().scale(1.0F, -1.0F, -1.0F)
                .mul(DisplayPreviewProjection.viewMatrix(camera)).mul(item);
        org.joml.Vector4f origin = pip.transform(new org.joml.Vector4f(0.0F, 0.0F, 0.0F, 1.0F));
        float unit = 300 / 4.0F;
        float expectedX = 10 + 400 / 2.0F + origin.x * unit;
        float expectedY = 20 + 300 / 2.0F + origin.y * unit;
        assertEquals(expectedX, gizmo.x(), 0.01F);
        assertEquals(expectedY, gizmo.y(), 0.01F);
    }

    @Test
    void groundAnchorSitsOnTopOfTheReferenceBlock() {
        Matrix4f anchor = DisplayPreviewProjection.itemAnchor("ground");
        org.joml.Vector4f origin = anchor.transform(new org.joml.Vector4f(0.0F, 0.0F, 0.0F, 1.0F));
        assertEquals(0.0F, origin.x, 1.0E-4F);
        assertEquals(0.51F, origin.y, 1.0E-4F);
        assertEquals(0.0F, origin.z, 1.0E-4F);
    }
}
