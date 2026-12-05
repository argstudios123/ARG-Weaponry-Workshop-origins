package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.scope.ScopeParallax;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * The optical parallax maths: the eye's line of sight meeting the lens plane.
 *
 * <p>Every case is the behaviour a player sees, expressed as a matrix: an optic on the axis centres its reticle, an optic the
 * eye is not behind displaces it the other way, the displacement stays inside the glass, and an optic behind the camera does
 * nothing at all. The lens is a 2x2 plate on {@code z = 0} unless a case says otherwise, which is the DMR scope's authored
 * geometry.</p>
 */
class ScopeParallaxTest {

    private static final float STRENGTH = ScopeParallax.DEFAULT_STRENGTH;

    /** Half the 2x2 lens the cases use. */
    private static final float HALF = 1.0F;

    private final Vector3f eye = new Vector3f();
    private final Vector3f sight = new Vector3f();
    private final float[] out = new float[2];

    @Test
    void anEyeOnTheAxisSeesNoDisplacement() {
        float[] offset = offset(new Matrix4f().translate(0.0F, 0.0F, -0.5F), 1.0F);

        assertEquals(0.0F, offset[0], 1.0E-5F, "a centred view leaves the reticle in the middle of the lens");
        assertEquals(0.0F, offset[1], 1.0E-5F);
    }

    @Test
    void anOffAxisEyeGetsADisplacementOppositeToItsOffset() {
        // The optic sits 0.2 model units to the right of the eye, so the player looks through its left half.
        float[] right = offset(new Matrix4f().translate(0.2F, 0.0F, -0.5F), 1.0F);

        assertEquals(-0.2F, right[0], 1.0E-4F, "the reticle lags the eye instead of following it");
        assertEquals(0.0F, right[1], 1.0E-5F, "a purely lateral offset does not move the reticle vertically");

        float[] up = offset(new Matrix4f().translate(0.0F, 0.2F, -0.5F), 1.0F);
        assertEquals(-0.2F, up[1], 1.0E-4F);
    }

    @Test
    void theDisplacementGrowsWithTheOffsetButNeverLeavesTheLens() {
        float near = Math.abs(offset(new Matrix4f().translate(0.05F, 0.0F, -0.5F), 1.0F)[0]);
        float far = Math.abs(offset(new Matrix4f().translate(0.4F, 0.0F, -0.5F), 1.0F)[0]);
        float extreme = Math.abs(offset(new Matrix4f().translate(50.0F, 0.0F, -0.5F), 1.0F)[0]);

        assertTrue(far > near, "a larger off-axis offset displaces the reticle further");
        assertEquals(ScopeParallax.MAX_OFFSET_UNITS, extreme, 1.0E-4F,
                "the displacement is clamped to the absolute bound, so the reticle stays in the glass");
    }

    @Test
    void aSmallLensClampsHarderThanTheAbsoluteBound() {
        Matrix4f pose = new Matrix4f().translate(0.9F, 0.0F, -0.5F);

        float[] offset = new float[2];
        ScopeParallax.offsetInto(pose.invert(new Matrix4f()), eye, sight, 0.0F, 0.0F, 0.0F, 0.22F, 0.22F,
                STRENGTH, 1.0F, offset);

        assertEquals(0.22F * ScopeParallax.LENS_MARGIN, Math.abs(offset[0]), 1.0E-4F,
                "a 0.44-unit reflex reticle may not slide 0.6 units, it may only slide inside its own plate");
    }

    @Test
    void aLensBehindTheEyeProducesNothing() {
        assertEquals(0.0F, offset(new Matrix4f().translate(0.4F, 0.4F, 0.5F), 1.0F)[0], 1.0E-6F,
                "behind the camera the numbers have no optical meaning");
    }

    @Test
    void aWorldSpacePoseProducesNothing() {
        // A weapon lying on the ground is metres away from the camera and not in front of it; the crossing point would be
        // arbitrary, so the effect is disabled instead of random.
        assertFalse(ScopeParallax.offsetInto(new Matrix4f().translate(0.0F, 0.0F, 40.0F), eye, sight, 0.0F,
                0.0F, 0.0F, HALF, HALF, STRENGTH, 1.0F, out));
    }

    @Test
    void disabledParallaxBrokenInputAndNoAimAreSilent() {
        Matrix4f inverse = new Matrix4f().translate(0.3F, 0.3F, -0.5F).invert(new Matrix4f());

        assertFalse(ScopeParallax.offsetInto(inverse, eye, sight, 0.0F, 0.0F, 0.0F, HALF, HALF, 0.0F, 1.0F, out),
                "strength 0 disables the effect");
        assertFalse(ScopeParallax.offsetInto(inverse, eye, sight, 0.0F, 0.0F, 0.0F, HALF, HALF, -2.0F, 1.0F, out));
        assertFalse(ScopeParallax.offsetInto(inverse, eye, sight, 0.0F, 0.0F, 0.0F, HALF, HALF, STRENGTH, 0.0F, out),
                "at hip fire the reticle is pinned to its bone");
        assertFalse(ScopeParallax.offsetInto(null, eye, sight, 0.0F, 0.0F, 0.0F, HALF, HALF, STRENGTH, 1.0F, out));
        assertFalse(ScopeParallax.offsetInto(inverse, eye, sight, 0.0F, 0.0F, 0.0F, 0.0F, HALF, STRENGTH, 1.0F, out),
                "a lens with no extent cannot have an inside");
        assertFalse(ScopeParallax.offsetInto(inverse, eye, sight, Float.NaN, 0.0F, 0.0F, HALF, HALF, STRENGTH, 1.0F,
                out));
    }

    @Test
    void theAimProgressScalesTheDisplacement() {
        Matrix4f inverse = new Matrix4f().translate(0.2F, 0.0F, -0.5F).invert(new Matrix4f());

        float[] full = new float[2];
        ScopeParallax.offsetInto(inverse, eye, sight, 0.0F, 0.0F, 0.0F, HALF, HALF, STRENGTH, 1.0F, full);
        float[] half = new float[2];
        ScopeParallax.offsetInto(inverse, eye, sight, 0.0F, 0.0F, 0.0F, HALF, HALF, STRENGTH, 0.5F, half);

        assertEquals(full[0] * 0.5F, half[0], 1.0E-5F, "the effect fades in with the aim instead of snapping");
    }

    @Test
    void aTiltedLensIsReadThroughItsOwnPlane() {
        // The optic is yawed 20 degrees and offset to the right: an axis-aligned approximation would miss the lens.
        Matrix4f pose = new Matrix4f().translate(0.3F, 0.0F, -0.5F).rotateY((float) Math.toRadians(20.0));

        float[] offset = offset(pose, 1.0F);

        assertTrue(offset[0] < 0.0F, "the reticle still lags the eye");
        assertTrue(Math.abs(offset[0]) <= HALF * ScopeParallax.LENS_MARGIN, "and stays inside the glass");
        assertTrue(Math.abs(offset[0]) > 0.05F, "a real offset is produced, not a rounded-away one");
    }

    @Test
    void smoothingConvergesWithoutOvershooting() {
        float value = 0.0F;
        for (int frame = 0; frame < 40; frame++) {
            value = ScopeParallax.smooth(value, 0.5F, ScopeParallax.SMOOTHING);
            assertTrue(value <= 0.5F + 1.0E-6F, "the smoothed value never overshoots its target");
        }
        assertEquals(0.5F, value, 1.0E-3F, "it reaches the target");

        assertEquals(0.0F, ScopeParallax.smooth(Float.NaN, 0.5F, ScopeParallax.SMOOTHING), 0.0F);
        assertEquals(0.4F, ScopeParallax.smooth(0.0F, 0.4F, 1.0F), 1.0E-6F, "alpha 1 snaps to the target");
        assertEquals(0.0F, ScopeParallax.smooth(0.0F, 0.4F, 0.0F), 0.0F, "alpha 0 holds the old value");
        assertFalse(Float.isNaN(ScopeParallax.smooth(0.1F, 0.2F, Float.NaN)), "a broken alpha falls back, not NaNs");
    }

    private float[] offset(Matrix4f boneToView, float aimProgress) {
        Matrix4f viewToBone = boneToView.invert(new Matrix4f());
        ScopeParallax.offsetInto(viewToBone, eye, sight, 0.0F, 0.0F, 0.0F, HALF, HALF, STRENGTH, aimProgress, out);
        return out;
    }
}
