package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.editor.DisplayEditorLayout;
import com.arg_studios.arg_weaponry.client.display.editor.DisplayEditorValues;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/**
 * The gizmo origin is the projection of the item origin through the same matrices the preview uses,
 * including the PIP viewport offset inside the preview chrome.
 */
class DisplayPreviewProjectionTest {

    @Test
    void gizmoOriginMatchesTheProjectedItemOrigin() {
        DisplayPreviewProjection.Camera camera = orbitCamera(10, 20, 400, 300);
        DisplayTransform transform = new DisplayTransform(new Vec3(0.0F, 5.16F, 0.0F), Vec3.ZERO,
                new Vec3(1.25F, 1.25F, 1.25F));
        Matrix4f item = DisplayPreviewProjection.itemMatrix("ground", transform);
        DisplayPreviewProjection.Projected gizmo = DisplayPreviewProjection.project(camera, item);
        float[] expected = DisplayPreviewProjection.projectItemOrigin(camera, item);
        assertEquals(expected[0], gizmo.x(), 0.01F);
        assertEquals(expected[1], gizmo.y(), 0.01F);
    }

    @Test
    void gizmoOriginUsesThePipScaleAndViewportNotThePreviewChrome() {
        DisplayPreviewProjection.Camera camera = orbitCamera(10, 20, 400, 300);
        Matrix4f item = DisplayPreviewProjection.itemMatrix("ground", DisplayTransform.IDENTITY);
        float[] origin = DisplayPreviewProjection.projectItemOrigin(camera, item);
        Matrix4f pip = DisplayPreviewProjection.pipView(camera).mul(item);
        Vector4f p = pip.transform(new Vector4f(0.0F, 0.0F, 0.0F, 1.0F));
        float w = Math.abs(p.w) < 1.0E-5F ? 1.0E-5F : p.w;
        float expectedX = camera.x0() + camera.width() / 2.0F + (p.x / w) * DisplayPreviewProjection.PIP_SCALE;
        float expectedY = camera.y0() + camera.height() / 2.0F + (p.y / w) * DisplayPreviewProjection.PIP_SCALE;
        assertEquals(expectedX, origin[0], 0.01F);
        assertEquals(expectedY, origin[1], 0.01F);
        assertEquals(10 + DisplayPreviewProjection.SCENE_INSET, camera.x0());
        assertEquals(20 + DisplayPreviewProjection.SCENE_INSET, camera.y0());
        assertEquals(10 + 400 - DisplayPreviewProjection.SCENE_INSET, camera.x1());
        assertEquals(20 + 300 - DisplayPreviewProjection.SCENE_HINT, camera.y1());
    }

    @Test
    void gizmoOriginMovesWithThePreviewPanelOffset() {
        Matrix4f item = DisplayPreviewProjection.itemMatrix("fixed", DisplayTransform.IDENTITY);
        DisplayPreviewProjection.Projected a = DisplayPreviewProjection.project(orbitCamera(8, 8, 400, 300), item);
        DisplayPreviewProjection.Projected b = DisplayPreviewProjection.project(orbitCamera(328, 8, 400, 300), item);
        assertEquals(320.0F, b.x() - a.x(), 0.01F);
        assertEquals(0.0F, b.y() - a.y(), 0.01F);
    }

    @Test
    void gizmoOriginLandsOnTheItemPivotInsideThePreviewForEveryContext() {
        DisplayEditorLayout layout = DisplayEditorLayout.of(1280, 720, DisplayEditorValues.ITEM_CONTEXTS.size());
        int previewX = layout.preview().x();
        int previewY = layout.preview().y();
        int previewW = layout.preview().width();
        int previewH = layout.preview().height();
        DisplayTransform transform = DisplayTransform.IDENTITY;
        for (String context : DisplayEditorValues.ITEM_CONTEXTS) {
            DisplayPreviewCamera live = new DisplayPreviewCamera();
            live.syncContext(context);
            DisplayPreviewProjection.Camera camera = DisplayPreviewProjection.of(live, previewX, previewY, previewW,
                    previewH);
            Matrix4f item = DisplayPreviewProjection.itemMatrix(context, transform);
            DisplayPreviewProjection.Projected gizmo = DisplayPreviewProjection.project(camera, item);
            float[] pivot = DisplayPreviewProjection.projectItemOrigin(camera, item);
            assertEquals(pivot[0], gizmo.x(), 0.05F, context);
            assertEquals(pivot[1], gizmo.y(), 0.05F, context);
            if (context.startsWith("firstperson_")) {
                continue;
            }
            assertTrue(camera.contains(gizmo.x(), gizmo.y()),
                    () -> context + " gizmo origin (" + gizmo.x() + ", " + gizmo.y() + ") outside PIP "
                            + camera.x0() + "," + camera.y0() + " -> " + camera.x1() + "," + camera.y1());
        }
    }

    @Test
    void rotateRingsProjectAsEllipsesNotFlattenedCircles() {
        DisplayPreviewProjection.Camera camera = orbitCamera(328, 8, 900, 700);
        Matrix4f item = DisplayPreviewProjection.itemMatrix("thirdperson_lefthand", DisplayTransform.IDENTITY);
        DisplayPreviewProjection.Projected gizmo = DisplayPreviewProjection.project(camera, item);
        for (int axis = 0; axis < 3; axis++) {
            float min = Float.MAX_VALUE;
            float max = 0.0F;
            for (float[] point : gizmo.rings()[axis]) {
                float dx = point[0] - gizmo.x();
                float dy = point[1] - gizmo.y();
                float r = (float) Math.sqrt(dx * dx + dy * dy);
                min = Math.min(min, r);
                max = Math.max(max, r);
            }
            assertTrue(max - min > 4.0F, "axis " + axis + " ring should be an ellipse, min=" + min + " max=" + max);
        }
    }

    @Test
    void groundAnchorSitsOnTopOfTheReferenceBlock() {
        Matrix4f anchor = DisplayPreviewProjection.itemAnchor("ground");
        Vector4f origin = anchor.transform(new Vector4f(0.0F, 0.0F, 0.0F, 1.0F));
        assertEquals(0.0F, origin.x, 1.0E-4F);
        assertEquals(0.51F, origin.y, 1.0E-4F);
        assertEquals(0.0F, origin.z, 1.0E-4F);
    }

    @Test
    void aPositiveDragAlongEachAxisIncreasesTheMatchingValueForEveryContext() {
        DisplayTransform transform = new DisplayTransform(new Vec3(-1.93F, -2.80F, 2.75F),
                new Vec3(-85.0F, 12.0F, 8.0F), new Vec3(0.6F, 0.6F, 0.6F));
        DisplayPreviewProjection.Camera camera = orbitCamera(328, 8, 900, 700);
        for (String context : DisplayEditorValues.ITEM_CONTEXTS) {
            if ("gui".equals(context)) {
                continue;
            }
            DisplayPreviewProjection.Projected gizmo = DisplayPreviewProjection.project(camera, context, transform,
                    false);
            for (int axis = 0; axis < 3; axis++) {
                float[] screen = gizmo.axes()[axis];
                float delta = DisplayPreviewGizmo.moveDelta(screen[0], screen[1], screen);
                String message = context + " axis " + axis + " drag along the arrow must increase the value, delta="
                        + delta + " screen=" + screen[0] + "," + screen[1];
                assertTrue(delta > 0.0F, message);
            }
        }
    }

    @Test
    void leftHandTxAxisIsTheNegationOfParentX() {
        org.joml.Matrix4f parent = DisplayPreviewProjection.itemAnchor("thirdperson_lefthand");
        org.joml.Vector3f plusTx = DisplayPreviewProjection.valueAxis(parent, 0, true, false);
        org.joml.Vector3f parentX = parent.transformDirection(1.0F, 0.0F, 0.0F, new org.joml.Vector3f()).normalize();
        assertEquals(-parentX.x, plusTx.x, 1.0E-4F);
        assertEquals(-parentX.y, plusTx.y, 1.0E-4F);
        assertEquals(-parentX.z, plusTx.z, 1.0E-4F);
    }

    @Test
    void gizmoPoseOriginMatchesTheItemOrigin() {
        DisplayPreviewProjection.Camera camera = orbitCamera(328, 8, 900, 700);
        Matrix4f item = DisplayPreviewProjection.itemMatrix("thirdperson_righthand",
                new DisplayTransform(new Vec3(-1.93F, -2.80F, 2.75F), new Vec3(-90.0F, 0.0F, 0.0F),
                        new Vec3(1.0F, 1.0F, 1.0F)));
        Matrix4f gizmo = DisplayPreviewProjection.gizmoPose(item, camera);
        Vector4f itemOrigin = item.transform(new Vector4f(0.0F, 0.0F, 0.0F, 1.0F));
        Vector4f gizmoOrigin = gizmo.transform(new Vector4f(0.0F, 0.0F, 0.0F, 1.0F));
        assertEquals(itemOrigin.x, gizmoOrigin.x, 1.0E-4F);
        assertEquals(itemOrigin.y, gizmoOrigin.y, 1.0E-4F);
        assertEquals(itemOrigin.z, gizmoOrigin.z, 1.0E-4F);
    }

    private static DisplayPreviewProjection.Camera orbitCamera(int previewX, int previewY, int previewW, int previewH) {
        return DisplayPreviewProjection.viewport(0.0F, 0.0F, 1.0F, 35.0F, -20.0F, 0.0F, 0.1875F, 0.0F, false,
                previewX, previewY, previewW, previewH);
    }
}
