package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.scope.ScopeParallax;
import com.arg_studios.arg_weaponry.attachment.client.scope.ScopeParallaxController;
import org.joml.Matrix4f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The parallax controller: one smoothed, bounded displacement per overlay.
 *
 * <p>What is asserted here is the state machine rather than the optics - the optics live in {@code ScopeParallaxTest}. A
 * parallax-enabled overlay keeps a state and converges on it without overshooting, an overlay without parallax keeps none,
 * the aim gates the effect, a reset forgets everything, and two overlays never share a value. The controller is pure, so all
 * of it runs headlessly.</p>
 */
class ScopeParallaxControllerTest {

    private static final float HALF = 1.0F;

    private ScopeParallaxController controller;

    @BeforeEach
    void freshController() {
        // A test-local instance, not the shared one: cases must not be able to see each other's state.
        controller = ScopeParallaxController.instance();
        controller.reset();
    }

    @Test
    void anOpticOnTheAxisKeepsAZeroOffset() {
        float[] offset = controller.offsetFor("scope", onAxis(), 0.0F, 0.0F, 0.0F, HALF, HALF, true, 1.0F);

        assertEquals(0.0F, offset[0], 1.0E-6F);
        assertEquals(0.0F, offset[1], 1.0E-6F);
        assertEquals(1, controller.trackedOverlays(), "a parallax overlay keeps its state even when centred");
    }

    @Test
    void theOffsetConvergesOnTheBoundedTargetWithoutOvershooting() {
        Matrix4f pose = new Matrix4f().translate(0.2F, 0.0F, -0.5F);
        float[] offset = null;
        for (int frame = 0; frame < 60; frame++) {
            offset = controller.offsetFor("scope", pose, 0.0F, 0.0F, 0.0F, HALF, HALF, true, 1.0F);
            assertTrue(offset[0] >= -0.2F - 1.0E-4F, "the smoothing never overshoots its target");
            assertTrue(Math.abs(offset[0]) <= HALF * ScopeParallax.LENS_MARGIN);
        }
        assertEquals(-0.2F, offset[0], 1.0E-3F, "it reaches the displacement the optic's offset implies");
    }

    @Test
    void releasingTheAimReturnsTheReticleToItsBone() {
        Matrix4f pose = new Matrix4f().translate(0.2F, 0.0F, -0.5F);
        for (int frame = 0; frame < 60; frame++) {
            controller.offsetFor("scope", pose, 0.0F, 0.0F, 0.0F, HALF, HALF, true, 1.0F);
        }

        float[] offset = null;
        for (int frame = 0; frame < 60; frame++) {
            offset = controller.offsetFor("scope", pose, 0.0F, 0.0F, 0.0F, HALF, HALF, true, 0.0F);
        }

        assertEquals(0.0F, offset[0], 1.0E-6F, "the target goes to zero and the smoothing follows it");
        assertEquals(0.0F, offset[1], 1.0E-6F);
    }

    @Test
    void anOverlayWithoutParallaxKeepsNoStateAndNoOffset() {
        controller.offsetFor("scope", new Matrix4f().translate(0.2F, 0.0F, -0.5F), 0.0F, 0.0F, 0.0F, HALF, HALF,
                true, 1.0F);

        float[] offset = controller.offsetFor("scope", new Matrix4f().translate(0.2F, 0.0F, -0.5F), 0.0F, 0.0F, 0.0F,
                HALF, HALF, false, 1.0F);

        assertSame(ScopeParallax.NONE, offset, "a feature without parallax is pinned to its bone");
        assertEquals(0, controller.trackedOverlays(), "and its state is dropped, not kept for later");
    }

    @Test
    void twoOverlaysAreIndependent() {
        Matrix4f right = new Matrix4f().translate(0.2F, 0.0F, -0.5F);
        Matrix4f left = new Matrix4f().translate(-0.2F, 0.0F, -0.5F);

        float[] first = null;
        for (int frame = 0; frame < 60; frame++) {
            first = controller.offsetFor("scope", right, 0.0F, 0.0F, 0.0F, HALF, HALF, true, 1.0F);
        }
        float[] second = null;
        for (int frame = 0; frame < 60; frame++) {
            second = controller.offsetFor("reticle", left, 0.0F, 0.0F, 0.0F, HALF, HALF, true, 1.0F);
        }

        assertEquals(2, controller.trackedOverlays());
        assertNotSame(first, second);
        assertEquals(-0.2F, first[0], 1.0E-3F);
        assertEquals(0.2F, second[0], 1.0E-3F, "the opposite offset produces the opposite displacement");
    }

    @Test
    void aResetForgetsEverything() {
        controller.offsetFor("scope", new Matrix4f().translate(0.2F, 0.0F, -0.5F), 0.0F, 0.0F, 0.0F, HALF, HALF,
                true, 1.0F);

        controller.reset();

        assertEquals(0, controller.trackedOverlays());
        float[] offset = controller.offsetFor("scope", onAxis(), 0.0F, 0.0F, 0.0F, HALF, HALF, true, 1.0F);
        assertEquals(0.0F, offset[0], 1.0E-6F, "a new world starts from a centred reticle");
    }

    @Test
    void aSingularPoseAndMissingInputsAreSilent() {
        Matrix4f singular = new Matrix4f().zero();
        float[] offset = controller.offsetFor("scope", singular, 0.0F, 0.0F, 0.0F, HALF, HALF, true, 1.0F);
        assertEquals(0.0F, offset[0], 0.0F, "an uninvertible pose produces no effect rather than NaNs");
        assertFalse(Float.isNaN(offset[1]));

        assertSame(ScopeParallax.NONE, controller.offsetFor(null, onAxis(), 0.0F, 0.0F, 0.0F, HALF, HALF, true, 1.0F));
        assertSame(ScopeParallax.NONE, controller.offsetFor("scope", null, 0.0F, 0.0F, 0.0F, HALF, HALF, true, 1.0F));
    }

    private static Matrix4f onAxis() {
        return new Matrix4f().translate(0.0F, 0.0F, -0.5F);
    }
}
