package com.arg_studios.arg_weaponry.optimization.vbo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * [shader pack] A bake for a shader pack carries the weapon's orientation in its normals. These tests check that the normals
 * it writes are the ones the normal path writes, that the reuse rule keeps the error small, and that a spinning weapon needs
 * no more bakes than the limit.
 */
class ShaderPackOrientationTest {

    private static float[] orientationOf(Matrix4f pose) {
        // What PoseStack.Pose#normal holds: the inverse transpose of the pose's 3x3 part.
        Matrix3f normal = new Matrix3f().set(pose).invert().transpose();
        return StaticWeaponState.orientation(normal.get(new float[9]));
    }

    @Test
    void scaleIsPartOfTheOrientation() {
        float[] base = orientationOf(new Matrix4f().rotateY(0.5F));
        float[] uniform = orientationOf(new Matrix4f().rotateY(0.5F).scale(0.375F));
        float[] stretched = orientationOf(new Matrix4f().rotateY(0.5F).scale(1.0F, 1.5F, 1.0F));
        // A uniform scale changes the normal matrix by a factor only, a non-uniform one changes the shading.
        assertTrue(StaticWeaponState.closeOrientation(normalised(base), normalised(uniform)));
        assertFalse(StaticWeaponState.closeOrientation(base, stretched));
    }

    private static float[] normalised(float[] m) {
        float[] out = m.clone();
        for (int c = 0; c < 3; c++) {
            float l = (float) Math.sqrt(m[c * 3] * m[c * 3] + m[c * 3 + 1] * m[c * 3 + 1] + m[c * 3 + 2] * m[c * 3 + 2]);
            for (int k = 0; k < 3; k++) {
                out[c * 3 + k] = m[c * 3 + k] / l;
            }
        }
        return out;
    }

    @Test
    void irisVersionsAreRead() {
        assertTrue(StaticWeaponState.irisNormalsFromDrawMatrix("1.12.3+mc26.3"));
        assertTrue(StaticWeaponState.irisNormalsFromDrawMatrix("1.13.0"));
        assertTrue(StaticWeaponState.irisNormalsFromDrawMatrix("2.0.0-beta.1"));
        assertFalse(StaticWeaponState.irisNormalsFromDrawMatrix("1.11.7+mc26.3"));
        assertFalse(StaticWeaponState.irisNormalsFromDrawMatrix("1.8.0"));
        // Anything unreadable counts as a newer Iris.
        assertTrue(StaticWeaponState.irisNormalsFromDrawMatrix(""));
        assertTrue(StaticWeaponState.irisNormalsFromDrawMatrix("Version info unknown!"));
        assertTrue(StaticWeaponState.irisNormalsFromDrawMatrix(null));
    }

    @Test
    void aDegenerateOrInvalidMatrixHasNoOrientation() {
        assertNull(StaticWeaponState.orientation(new float[9]));
        float[] nan = new Matrix3f().get(new float[9]);
        nan[4] = Float.NaN;
        assertNull(StaticWeaponState.orientation(nan));
    }

    @Test
    void closenessFollowsTheAngle() {
        float[] base = new Matrix3f().rotateY(0.9F).get(new float[9]);
        float[] near = new Matrix3f().rotateY(0.9F + (float) Math.toRadians(5.0)).get(new float[9]);
        float[] far = new Matrix3f().rotateY(0.9F + (float) Math.toRadians(12.0)).get(new float[9]);
        float[] tilted = new Matrix3f().rotateY(0.9F).rotateX((float) Math.toRadians(10.0)).get(new float[9]);
        assertTrue(StaticWeaponState.closeOrientation(base, base));
        assertTrue(StaticWeaponState.closeOrientation(base, near));
        assertFalse(StaticWeaponState.closeOrientation(base, far));
        assertFalse(StaticWeaponState.closeOrientation(base, tilted));
    }

    /**
     * The normal a shader-pack bake writes (orientation x part-relative normal transform) is the normal the normal path
     * writes (the part's own normal transform), for any weapon pose - non-uniform scale included - and part placement.
     */
    @Test
    void bakedNormalsMatchTheNormalPath() {
        Random random = new Random(11);
        for (int i = 0; i < 2_000; i++) {
            Matrix4f root = new Matrix4f()
                    .translation(random.nextFloat() * 40 - 20, random.nextFloat() * 10, random.nextFloat() * 40 - 20)
                    .rotateXYZ(random.nextFloat() * 6.3F, random.nextFloat() * 6.3F, random.nextFloat() * 6.3F)
                    .scale(0.25F + random.nextFloat(), 0.25F + random.nextFloat(), 0.25F + random.nextFloat());
            Matrix4f part = new Matrix4f().translation(random.nextFloat(), random.nextFloat(), random.nextFloat())
                    .rotateXYZ(random.nextFloat() * 6.3F, random.nextFloat() * 6.3F, random.nextFloat() * 6.3F)
                    .scale(1.0F / 16.0F);
            Matrix4f absolute = new Matrix4f(root).mul(part);
            Matrix4f relative = new Matrix4f(root).invert().mul(absolute);

            Vector3f n = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F)
                    .normalize();
            Vector3f expected = new Matrix3f().set(absolute).invert().transpose().transform(new Vector3f(n)).normalize();

            Matrix3f rotation = new Matrix3f().set(orientationOf(root));
            Vector3f baked = new Matrix3f(rotation).mul(new Matrix3f().set(relative).invert().transpose())
                    .transform(new Vector3f(n)).normalize();
            assertEquals(1.0F, expected.dot(baked), 1.0E-4F, "pose " + i);
        }
    }

    @Test
    void snappingStaysWithinTheToleranceForAnyOrientation() {
        Random random = new Random(5);
        for (int i = 0; i < 20_000; i++) {
            float[] orientation = new Matrix3f()
                    .rotateXYZ(random.nextFloat() * 6.3F, random.nextFloat() * 6.3F, random.nextFloat() * 6.3F)
                    .get(new float[9]);
            float[] snapped = StaticWeaponState.snapHeading(orientation);
            assertTrue(StaticWeaponState.closeOrientation(snapped, orientation), "orientation " + i);
            // Still a rotation: unit columns.
            for (int c = 0; c < 3; c++) {
                float x = snapped[c * 3];
                float y = snapped[c * 3 + 1];
                float z = snapped[c * 3 + 2];
                assertEquals(1.0F, x * x + y * y + z * z, 1.0E-4F);
            }
        }
    }

    /** A weapon spinning on the ground goes round once; the reuse rule must cover it within the bake limit. */
    @Test
    void aSpinningWeaponNeedsNoMoreThanTheLimit() {
        List<float[]> bakes = new ArrayList<>();
        float worst = 1.0F;
        for (int step = 0; step < 3_600; step++) {
            float[] now = new Matrix3f().rotateY((float) Math.toRadians(step / 10.0)).rotateX(0.2F).get(new float[9]);
            float[] best = null;
            float bestCos = -2.0F;
            for (float[] bake : bakes) {
                float cos = StaticWeaponState.similarity(bake, now);
                if (cos > bestCos) {
                    bestCos = cos;
                    best = bake;
                }
            }
            if (best == null || !StaticWeaponState.closeOrientation(best, now)) {
                float[] bake = StaticWeaponState.snapHeading(now);
                bakes.add(bake);
                bestCos = StaticWeaponState.similarity(bake, now);
            }
            worst = Math.min(worst, bestCos);
        }
        assertTrue(bakes.size() <= 24, "bakes: " + bakes.size());
        assertTrue(bakes.size() <= StaticWeaponBatch.MAX_SHADER_PACK_VARIANTS, "bakes: " + bakes.size());
        double worstDegrees = Math.toDegrees(Math.acos(Math.min(1.0, worst)));
        assertTrue(worstDegrees <= StaticWeaponState.ORIENTATION_TOLERANCE_DEGREES + 0.01, "worst: " + worstDegrees);
    }
}
