package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/**
 * First-person preview uses vanilla's hand projection and {@code applyItemArmTransform}.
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
    void increasingTzEnlargesTheItemAndDoesNotSlideItLinearlyOffScreen() {
        DisplayPreviewProjection.Camera camera = letterboxedFirstPerson();
        DisplayTransform far = pose(4.25F, -3.5F, -16.0F);
        DisplayTransform mid = pose(4.25F, -3.5F, -11.5F);
        DisplayTransform near = pose(4.25F, -3.5F, -6.0F);
        float sizeFar = projectedHeight(camera, far);
        float sizeMid = projectedHeight(camera, mid);
        float sizeNear = projectedHeight(camera, near);
        assertTrue(sizeNear > sizeMid, "TZ toward the camera enlarges the item, near="
                + sizeNear + " mid=" + sizeMid);
        assertTrue(sizeMid > sizeFar, "TZ away from the camera shrinks the item, mid="
                + sizeMid + " far=" + sizeFar);
        float[] a = center(camera, far);
        float[] b = center(camera, mid);
        float[] c = center(camera, near);
        assertTrue(camera.contains(a[0], a[1]), "TZ=-16 stays in the frame");
        assertTrue(camera.contains(b[0], b[1]), "TZ=-11.5 stays in the frame");
        assertTrue(camera.contains(c[0], c[1]), "TZ=-6 stays in the frame");
        float step0 = Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]);
        float step1 = Math.abs(c[0] - b[0]) + Math.abs(c[1] - b[1]);
        assertTrue(Math.abs(step1 - step0) > 0.5F,
                "perspective motion is not a linear 2D slide, step0=" + step0 + " step1=" + step1);
    }

    @Test
    void gizmoOriginMatchesTheItemCentreAtSeveralTzValues() {
        DisplayPreviewProjection.Camera camera = letterboxedFirstPerson();
        Vector3f pivot = new Vector3f(0.1F, -0.2F, 0.05F);
        for (float tz : new float[] {-16.0F, -11.5F, -6.0F}) {
            DisplayTransform transform = pose(4.25F, -3.5F, tz);
            Matrix4f item = DisplayPreviewProjection.itemMatrix("firstperson_righthand", transform);
            DisplayPreviewProjection.Projected expected = DisplayPreviewProjection.project(camera, item, item,
                    false, false, pivot);
            DisplayPreviewProjection.Projected gizmo = DisplayPreviewProjection.project(camera,
                    "firstperson_righthand", transform, false, pivot, 0.0F, 0.0F);
            assertEquals(expected.x(), gizmo.x(), 0.05F, "TZ=" + tz);
            assertEquals(expected.y(), gizmo.y(), 0.05F, "TZ=" + tz);
        }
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

    @Test
    void defaultFirstPersonSitsInTheLowerHalfWithYArrowUpAndXHit() {
        DisplayPreviewProjection.Camera camera = letterboxedFirstPerson();
        DisplayPreviewProjection.Projected gizmo = DisplayPreviewProjection.project(camera,
                "firstperson_righthand", DisplayTransform.IDENTITY, false);
        float midY = camera.y0() + camera.height() / 2.0F;
        assertTrue(gizmo.y() > midY, "default 1st Right centre is in the lower half, y="
                + gizmo.y() + " mid=" + midY);
        assertTrue(gizmo.axes()[1][1] < 0.0F, "Y arrow tip is above the origin in GUI Y-down, dy="
                + gizmo.axes()[1][1]);
        DisplayPreviewGizmo.Axis hit = DisplayPreviewGizmo.hit(
                gizmo.x() + gizmo.axes()[0][0], gizmo.y() + gizmo.axes()[0][1],
                gizmo.x(), gizmo.y(), gizmo.axes());
        assertSame(DisplayPreviewGizmo.Axis.X, hit, "hit-test at the projected X-arrow tip");
        assertEquals(1.0F, DisplayPreviewFirstPerson.BLIT_V0, 0.0F);
        assertEquals(0.0F, DisplayPreviewFirstPerson.BLIT_V1, 0.0F);
    }

    @Test
    void editorFirstPersonItemMatrixEqualsVanillaHandTimesDisplayViews() {
        DisplayTransform transform = new DisplayTransform(new Vec3(0.02F, 6.78F, -3.33F),
                new Vec3(-12.64F, 18.51F, 0.0F), new Vec3(1.0F, 1.0F, 1.0F));
        for (boolean left : new boolean[] {false, true}) {
            Matrix4f editor = DisplayPreviewFirstPerson.itemMatrix(left, transform);
            Matrix4f vanilla = DisplayPreviewVanilla.firstPersonItem(left)
                    .mul(StaticWeaponPlacement.localTransform(transform, left));
            assertMatrixEquals(vanilla, editor, left ? "left" : "right");
            Vector4f w = editor.transform(new Vector4f(0.0F, 0.0F, 0.0F, 1.0F));
            assertEquals(1.0F, w.w, 1.0E-5F, "item pose is affine, not a projection");
        }
    }

    @Test
    void gizmoOriginThroughCapturedHandProjectionLandsOnTheGeometryCentre() {
        DisplayPreviewProjection.Camera camera = letterboxedFirstPerson();
        Vector3f pivot = new Vector3f(0.12F, -0.08F, 0.04F);
        DisplayTransform transform = pose(4.25F, -3.5F, -11.5F);
        Matrix4f item = DisplayPreviewFirstPerson.itemMatrix(false, transform);
        Matrix4f projection = DisplayPreviewFirstPerson.handProjection(camera);
        float[] expected = DisplayPreviewFirstPerson.toScreen(projection, item, pivot.x, pivot.y, pivot.z,
                camera);
        DisplayPreviewProjection.Projected gizmo = DisplayPreviewProjection.project(camera,
                "firstperson_righthand", transform, false, pivot, 0.0F, 0.0F);
        assertEquals(expected[0], gizmo.x(), 0.05F);
        assertEquals(expected[1], gizmo.y(), 0.05F);
        float[] origin = DisplayPreviewProjection.projectItemOrigin(camera, item);
        float[] reconstructed = DisplayPreviewFirstPerson.toScreen(projection, item, 0.0F, 0.0F, 0.0F, camera);
        assertEquals(reconstructed[0], origin[0], 0.05F);
        assertEquals(reconstructed[1], origin[1], 0.05F);
    }

    private static void assertMatrixEquals(Matrix4f expected, Matrix4f actual, String label) {
        assertTrue(expected.equals(actual, 1.0E-4F), label);
    }

    private static DisplayTransform pose(float tx, float ty, float tz) {
        return new DisplayTransform(new Vec3(tx, ty, tz), Vec3.ZERO, new Vec3(1.0F, 1.0F, 1.0F));
    }

    private static float[] center(DisplayPreviewProjection.Camera camera, DisplayTransform transform) {
        return DisplayPreviewProjection.projectItemOrigin(camera,
                DisplayPreviewProjection.itemMatrix("firstperson_righthand", transform));
    }

    private static float projectedHeight(DisplayPreviewProjection.Camera camera, DisplayTransform transform) {
        Matrix4f item = DisplayPreviewProjection.itemMatrix("firstperson_righthand", transform);
        float[] a = DisplayPreviewProjection.projectItemOrigin(camera, item);
        float[] b = DisplayPreviewProjection.projectItemOrigin(camera, new Matrix4f(item).translate(0.0F, 0.25F, 0.0F));
        float dx = b[0] - a[0];
        float dy = b[1] - a[1];
        return (float) Math.sqrt(dx * dx + dy * dy);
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
