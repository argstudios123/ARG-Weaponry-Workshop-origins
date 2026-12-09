package com.arg_studios.arg_weaponry.client.display;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * The mapping from an authored {@code display_views} entry to the matrix a static render applies.
 *
 * <p>A display transform is content: a pack writes a translation in 1/16 block, a rotation in degrees and a scale, and expects
 * the same result the vanilla item model would produce. Each of those three conventions is pinned here, together with the zero
 * scale a pack uses to hide an item in a context.</p>
 */
class DisplayTransformMatrixTest {

    @Test
    void theTranslationIsAuthoredInSixteenthsOfABlock() {
        Matrix4f matrix = DisplayTransformMatrix.of(new DisplayTransform(
                new Vec3(16.0F, -8.0F, 4.0F), Vec3.ZERO, new Vec3(1.0F, 1.0F, 1.0F)));

        Vector3f origin = matrix.transformPosition(new Vector3f());
        assertEquals(1.0F, origin.x, 1.0E-6F, "16 authored units are one block");
        assertEquals(-0.5F, origin.y, 1.0E-6F);
        assertEquals(0.25F, origin.z, 1.0E-6F);
    }

    @Test
    void theScaleIsAppliedAboutTheModelOrigin() {
        Matrix4f matrix = DisplayTransformMatrix.of(new DisplayTransform(
                Vec3.ZERO, Vec3.ZERO, new Vec3(0.3F, 0.3F, 0.3F)));

        Vector3f point = matrix.transformPosition(new Vector3f(10.0F, 0.0F, 0.0F));
        assertEquals(3.0F, point.x, 1.0E-6F);
    }

    @Test
    void theRotationIsComposedZThenYThenX() {
        // A one-axis rotation cannot tell the orders apart, so this pins a rotation where all three axes matter.
        // Blockbench's display transform is T * Rz * Ry * Rx * S (the plugin pins display_base.rotation.order 'ZYX').
        Matrix4f matrix = DisplayTransformMatrix.of(new DisplayTransform(
                Vec3.ZERO, new Vec3(90.0F, 90.0F, 0.0F), new Vec3(1.0F, 1.0F, 1.0F)));

        // Rx(90) sends +Y to +Z, then Ry(90) sends +Z to +X. The other order would send it to -X.
        Vector3f point = matrix.transformPosition(new Vector3f(0.0F, 1.0F, 0.0F));
        assertEquals(1.0F, point.x, 1.0E-6F, "Rz * Ry * Rx, not Rx * Ry * Rz");
        assertEquals(0.0F, point.y, 1.0E-6F);
        assertEquals(0.0F, point.z, 1.0E-6F);
    }

    @Test
    void theRotationOrderMatchesTheBlockbenchPreviewOnAShippedContext() {
        // The M100 DMR's on_shelf rotation is a three-axis value; reinterpreting it with vanilla's XYZ order would move the
        // weapon substantially, and both matrices would still look plausible in isolation.
        DisplayTransform transform = new DisplayTransform(Vec3.ZERO,
                new Vec3(39.29F, -67.91F, 12.46F), new Vec3(1.0F, 1.0F, 1.0F));

        // transformPosition mutates its argument, so every call gets its own probe.
        Vector3f zyx = DisplayTransformMatrix.of(transform).transformPosition(new Vector3f(0.0F, 1.0F, 0.0F));

        Matrix4f xyz = new Matrix4f()
                .rotateX((float) Math.toRadians(39.29F))
                .rotateY((float) Math.toRadians(-67.91F))
                .rotateZ((float) Math.toRadians(12.46F));
        Vector3f other = xyz.transformPosition(new Vector3f(0.0F, 1.0F, 0.0F));

        assertEquals(-0.7399F, zyx.x, 1.0E-3F, "ZYX result X");
        assertEquals(0.6291F, zyx.y, 1.0E-3F, "ZYX result Y");
        assertEquals(0.2381F, zyx.z, 1.0E-3F, "ZYX result Z");
        assertTrue(distance(zyx, other) > 0.1F,
                "the two orders must actually differ on this value, otherwise the test proves nothing");
    }

    private static float distance(Vector3f left, Vector3f right) {
        float dx = left.x - right.x;
        float dy = left.y - right.y;
        float dz = left.z - right.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    @Test
    void equalScaleValuesProduceAUniformScaleMatrix() {
        for (float scale : new float[] {0.3F, 0.59F, 1.0F, 2.1F}) {
            Matrix4f matrix = DisplayTransformMatrix.of(new DisplayTransform(
                    Vec3.ZERO, Vec3.ZERO, new Vec3(scale, scale, scale)));
            Vector3f origin = matrix.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
            float x = matrix.transformPosition(1.0F, 0.0F, 0.0F, new Vector3f()).sub(origin).length();
            float y = matrix.transformPosition(0.0F, 1.0F, 0.0F, new Vector3f()).sub(origin).length();
            float z = matrix.transformPosition(0.0F, 0.0F, 1.0F, new Vector3f()).sub(origin).length();
            assertEquals(scale, x, 1.0E-5F, "scale " + scale);
            assertEquals(x, y, 1.0E-5F);
            assertEquals(y, z, 1.0E-5F);
        }
    }

    @Test
    void authoredScalesStayProportional() {
        for (float scale : new float[]{0.25F, 0.6F, 1.0F}) {
            Matrix4f matrix = DisplayTransformMatrix.of(new DisplayTransform(
                    Vec3.ZERO, Vec3.ZERO, new Vec3(scale, scale, scale)));
            Vector3f mapped = matrix.transformPosition(new Vector3f(16.0F, 0.0F, 0.0F));
            assertEquals(16.0F * scale, mapped.x, 1.0E-6F, "authored scale " + scale + " is applied exactly once");
        }
    }

    @Test
    void leftHandAppliesTheVanillaAxisNegation() {
        DisplayTransform transform = new DisplayTransform(
                new Vec3(4.0F, 8.0F, -4.0F), new Vec3(10.0F, 20.0F, 30.0F),
                new Vec3(0.5F, 0.5F, 0.5F));

        Vector3f rightOrigin = DisplayTransformMatrix.of(transform).transformPosition(new Vector3f());
        Vector3f leftOrigin = DisplayTransformMatrix.of(transform, true).transformPosition(new Vector3f());
        assertEquals(-rightOrigin.x, leftOrigin.x, 1.0E-6F, "left-hand translation X is negated");
        assertEquals(rightOrigin.y, leftOrigin.y, 1.0E-6F);
        assertEquals(rightOrigin.z, leftOrigin.z, 1.0E-6F);

        Matrix4f right = DisplayTransformMatrix.of(transform);
        Matrix4f left = DisplayTransformMatrix.of(transform, true);
        Vector3f rightPoint = right.transformPosition(new Vector3f(1.0F, 0.0F, 0.0F)).sub(rightOrigin, new Vector3f());
        Vector3f leftPoint = left.transformPosition(new Vector3f(1.0F, 0.0F, 0.0F)).sub(leftOrigin, new Vector3f());
        assertEquals(rightPoint.y, -leftPoint.y, 1.0E-6F, "left-hand Y rotation is negated");
        assertEquals(rightPoint.z, -leftPoint.z, 1.0E-6F, "left-hand Z rotation is negated");
    }

    @Test
    void anAbsentTransformIsTheIdentity() {
        assertIdentity(DisplayTransformMatrix.of(null), "a context the pack does not declare draws unmoved");
        assertIdentity(DisplayTransformMatrix.of(DisplayTransform.IDENTITY), "the identity transform draws unmoved");
        assertFalse(DisplayTransformMatrix.isCollapsed(DisplayTransformMatrix.of(DisplayTransform.IDENTITY)));
    }

    /**
     * @param matrix  the matrix to test
     * @param message the failure message
     */
    private static void assertIdentity(Matrix4f matrix, String message) {
        assertTrue(matrix.equals(new Matrix4f(), 1.0E-6F), message + " (" + matrix + ")");
    }

    @Test
    void aZeroScaleIsRecognisedAsHidden() {
        Matrix4f collapsed = DisplayTransformMatrix.of(new DisplayTransform(
                Vec3.ZERO, Vec3.ZERO, new Vec3(0.0F, 0.0F, 0.0F)));
        assertTrue(DisplayTransformMatrix.isCollapsed(collapsed),
                "a pack hides the weapon in a context by scaling it to nothing");
    }

    @Test
    void aTransformThatOnlyTranslatesIsNotHidden() {
        Matrix4f matrix = DisplayTransformMatrix.of(new DisplayTransform(
                new Vec3(0.0F, -2.75F, -2.5F), Vec3.ZERO, new Vec3(0.3F, 0.3F, 0.3F)));
        assertFalse(DisplayTransformMatrix.isCollapsed(matrix));
    }
}
