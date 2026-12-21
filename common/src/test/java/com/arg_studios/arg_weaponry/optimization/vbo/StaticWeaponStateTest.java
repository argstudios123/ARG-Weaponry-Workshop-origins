package com.arg_studios.arg_weaponry.optimization.vbo;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/**
 * One weapon state must be recognised wherever the weapon is in the world, and two different states must never be confused.
 */
class StaticWeaponStateTest {

    /** A part's authored placement inside the weapon. */
    private static final Matrix4f PART = new Matrix4f().translation(0.12F, -0.03F, 0.4F).rotateXYZ(0.3F, -1.1F, 0.7F)
            .scale(1.0F / 16.0F);

    /** The part's transform relative to the weapon, recovered from a weapon drawn at {@code root}. */
    private static float[] relativeAt(Matrix4f root) {
        Matrix4f absolute = new Matrix4f(root).mul(PART);
        Matrix4f relative = new Matrix4f(root).invert().mul(absolute);
        return relative.get(new float[16]);
    }

    @Test
    void theSameStateIsRecognisedEverywhereInTheWorld() {
        float[] first = relativeAt(new Matrix4f());
        Random random = new Random(7);
        for (int i = 0; i < 10_000; i++) {
            // Camera-relative positions up to a render distance away, any orientation, item-display scales.
            Matrix4f root = new Matrix4f()
                    .translation((random.nextFloat() - 0.5F) * 512, (random.nextFloat() - 0.5F) * 256,
                            (random.nextFloat() - 0.5F) * 512)
                    .rotateXYZ(random.nextFloat() * 6.3F, random.nextFloat() * 6.3F, random.nextFloat() * 6.3F)
                    .scale(0.25F + random.nextFloat() * 1.5F);
            assertTrue(StaticWeaponState.same(first, relativeAt(root)), "copy " + i + " was seen as a new state");
        }
    }

    @Test
    void aPartMovedByAMillimetreIsADifferentState() {
        float[] here = relativeAt(new Matrix4f());
        float[] moved = here.clone();
        moved[12] += 0.002F;
        assertFalse(StaticWeaponState.same(here, moved));
    }

    @Test
    void aDifferentNumberOfPartsIsADifferentState() {
        assertFalse(StaticWeaponState.same(new float[16], new float[32]));
    }
}
