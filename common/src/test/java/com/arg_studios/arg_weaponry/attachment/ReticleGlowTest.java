package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.ReticleGlow;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ReticleOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.arg_studios.arg_weaponry.client.render.BoneOverlayQuad;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

/**
 * The render-state contract of a glowing reticle: drawn after the optic, and in front of its reference plate.
 *
 * <p>These are the two properties that cannot be checked from a screenshot - "is it really submitted after the glass" and
 * "does it really sit in front of the cube it is painted on" - so they are pinned as values, the same way
 * {@code ScopeLensState} pins the punch's order and depth state.</p>
 */
class ReticleGlowTest {

    @Test
    void aGlowingReticleIsDrawnAfterTheOptic() {
        assertTrue(ReticleGlow.drawnAfterTheOptic(),
                "an order above the default is drained after the optic's own geometry and after its lens artwork");
        assertTrue(ReticleGlow.ORDER > 0, "a negative order would be drawn before the glass, not after it");
    }

    @Test
    void aGlowingReticleStandsInFrontOfItsPlate() {
        assertTrue(ReticleGlow.standsInFrontOfThePlate(),
                "the glow offset must clear the ordinary overlay quad, or it z-fights with the plate");
        assertTrue(ReticleGlow.DEPTH_OFFSET > BoneOverlayQuad.DEPTH_OFFSET);
        assertTrue(ReticleGlow.DEPTH_OFFSET < BoneOverlayQuad.DEFAULT_SIZE,
                "the offset stays small: the dot must remain inside the optic, not float in front of it");
    }

    @Test
    void onlyTheReticleFeatureCanAskForAGlow() {
        ReticleOverlayFeature lit =
                new ReticleOverlayFeature("textures/gui/dot.png", "reticle", false, 0.0, true, new JsonObject());
        ReticleOverlayFeature shaded =
                new ReticleOverlayFeature("textures/gui/dot.png", "reticle", false, 0.0, new JsonObject());

        assertTrue(lit.glow());
        assertFalse(shaded.glow(), "the pre-glow constructor keeps every existing definition shaded");
    }

    @Test
    void aGlowingReticleIsStillOnlyDrawnWhileAiming() {
        ReticleOverlayFeature lit =
                new ReticleOverlayFeature("textures/gui/dot.png", "reticle", false, 0.0, true, new JsonObject());

        assertTrue(lit.glow(), "the glow survives the visibility work");
        assertTrue(lit.aimingOnly(), "a lit dot is the sight picture: it is hidden at the hip like any other reticle");
    }

    @Test
    void aLensMaskNeverGlows() {
        ScopeViewFeature mask = new ScopeViewFeature("textures/gui/mask.png", "scope_overlay", false, 0.0,
                new JsonObject());

        assertFalse(mask.glow(), "the shared default keeps every other overlay as it was");
    }
}
