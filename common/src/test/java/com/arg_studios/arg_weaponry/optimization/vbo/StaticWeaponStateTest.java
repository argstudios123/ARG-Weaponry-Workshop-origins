package com.arg_studios.arg_weaponry.optimization.vbo;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    /** The part's transform relative to a weapon drawn at {@code root}, worked out the way the bake cache now does it. */
    private static float[] relativeInDouble(Matrix4f root) {
        float[] rootInverse = new Matrix4f(root).invert().get(new float[16]);
        float[] absolute = new Matrix4f(root).mul(PART).get(new float[16]);
        float[] out = new float[16];
        StaticWeaponState.relative(rootInverse, absolute, out, 0);
        return out;
    }

    /**
     * The state key the bake cache now builds - the double-precision helper - must recognise one weapon state over the
     * whole range a weapon is drawn in: camera-relative positions a render distance away, any orientation, any
     * item-display scale. Missing a state here is what makes a bake, and its GPU buffer, be rebuilt every frame.
     *
     * <p>The limit is the input, not the arithmetic: a pose comes from a {@code PoseStack} in {@code float}, so at a few
     * thousand blocks the position itself is quantised coarser than {@link StaticWeaponState#TOLERANCE}. That is why the
     * helper narrows the cancellation error of the matrix product but cannot extend the range beyond it.</p>
     */
    @Test
    void theBakeStateKeyHoldsOverARenderDistance() {
        float[] here = relativeInDouble(new Matrix4f());
        Random random = new Random(11);
        for (int i = 0; i < 5_000; i++) {
            Matrix4f root = new Matrix4f()
                    .translation((random.nextFloat() - 0.5F) * 512.0F, (random.nextFloat() - 0.5F) * 256.0F,
                            (random.nextFloat() - 0.5F) * 512.0F)
                    .rotateXYZ(random.nextFloat() * 6.3F, random.nextFloat() * 6.3F, random.nextFloat() * 6.3F)
                    .scale(0.25F + random.nextFloat() * 1.5F);
            assertTrue(StaticWeaponState.same(here, relativeInDouble(root)),
                    "copy " + i + " at a far position was seen as a new state");
        }
    }

    /** The double-precision helper must agree with the plain matrix product where plain floats are accurate enough. */
    @Test
    void theRelativeTransformAgreesWithTheMatrixProductNearTheOrigin() {
        Matrix4f root = new Matrix4f().translation(3.0F, -2.0F, 5.0F).rotateXYZ(0.4F, -0.9F, 1.3F).scale(0.5F);
        float[] expected = relativeAt(root);
        float[] actual = relativeInDouble(root);
        for (int i = 0; i < 16; i++) {
            assertEquals(expected[i], actual[i], 1.0E-5F, "element " + i);
        }
    }

    /**
     * The replacement policy of the bake cache: only a bake nobody has drawn for long enough may be dropped, and the
     * oldest such bake goes first. Replacing nothing is always allowed and means "keep what you have".
     */
    @Test
    void onlyAnIdleBakeMayBeReplacedAndTheOldestGoesFirst() {
        long now = 100_000_000_000L;
        long idle = 1_000_000_000L;

        assertEquals(1, StaticWeaponState.leastRecentReplaceable(new long[]{now - 5 * idle, now - 9 * idle, now - 2 * idle},
                now, idle), "the least recently used idle bake is the one to replace");
        assertEquals(-1, StaticWeaponState.leastRecentReplaceable(new long[]{now - idle, now - 1L}, now, idle),
                "a bake drawn too recently - or in this very frame - must not be closed");
        assertEquals(-1, StaticWeaponState.leastRecentReplaceable(new long[0], now, idle));
        assertEquals(0, StaticWeaponState.leastRecentReplaceable(new long[]{0L}, now, idle),
                "a bake from the far past is always replaceable");
    }
}
