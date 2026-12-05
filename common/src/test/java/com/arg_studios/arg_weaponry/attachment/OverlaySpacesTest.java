package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.render.OverlaySpaces;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ReticleOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

/**
 * Optic space against reticle space.
 *
 * <p>The reported defect was an installed scope whose overlay drifted over its own lens while the camera moved. The cause was
 * not a matrix: the {@code scope_view} mask - the vignette and the lens artwork - was being displaced by the reticle's
 * parallax, so the picture slid relative to the tube it is painted on. These cases pin the rule that fixes it: lens artwork
 * never parallaxes, whatever the definition asks for, and only a reticle may.</p>
 */
class OverlaySpacesTest {

    @Test
    void lensArtworkAlwaysFollowsTheOpticEvenWhenItAsksForParallax() {
        ScopeViewFeature mask =
                new ScopeViewFeature("textures/gui/mask.png", "scope_overlay", true, 0.0, new JsonObject());

        assertTrue(OverlaySpaces.followsOptic(mask), "the mask is painted on the lens itself");
        assertFalse(OverlaySpaces.parallaxes(mask),
                "'parallax': true on a scope_view must not move the lens artwork any more");
    }

    @Test
    void lensArtworkWithoutParallaxStaysWhereItIs() {
        ScopeViewFeature mask =
                new ScopeViewFeature("textures/gui/mask.png", "scope_overlay", false, 0.0, new JsonObject());

        assertFalse(OverlaySpaces.parallaxes(mask));
    }

    @Test
    void aReticleKeepsItsParallax() {
        ReticleOverlayFeature moving =
                new ReticleOverlayFeature("textures/gui/reticle.png", "reticle", true, 0.0, new JsonObject());

        assertFalse(OverlaySpaces.followsOptic(moving), "a reticle is allowed to move inside the opening");
        assertTrue(OverlaySpaces.parallaxes(moving));
    }

    @Test
    void aReticleWithoutParallaxIsPinnedToTheLens() {
        ReticleOverlayFeature pinned =
                new ReticleOverlayFeature("textures/gui/reticle.png", "reticle", false, 0.0, new JsonObject());

        assertFalse(OverlaySpaces.parallaxes(pinned));
    }

    @Test
    void aMissingFeatureNeverParallaxes() {
        assertFalse(OverlaySpaces.parallaxes(null));
        assertFalse(OverlaySpaces.followsOptic(null));
    }
}
