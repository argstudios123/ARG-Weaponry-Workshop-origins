package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.scope.ScopeRenderer;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ReticleOverlayFeature;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ReticleVisibility;
import com.arg_studios.arg_weaponry.attachment.definition.feature.ScopeViewFeature;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

/**
 * When an optic's overlays are drawn, and how strongly.
 *
 * <p>The scope mask and the sight-picture reticle belong to the moment the eye is behind the optic, so they follow the aim
 * transition and are invisible at the hip; a reticle that asks to {@code "always"} be drawn keeps the pre-existing behaviour
 * and is drawn at full strength at every progress. All three rules are pure, which is what lets them be asserted without a
 * renderer.</p>
 */
class ScopeRendererTest {

    private static final ScopeViewFeature MASK =
            new ScopeViewFeature("textures/gui/mask.png", "scope_overlay", true, 0.0, new JsonObject());

    /** No {@code reticle_visibility} key: the reticle default, i.e. aiming only. */
    private static final ReticleOverlayFeature RETICLE =
            new ReticleOverlayFeature("textures/gui/reticle.png", "reticle", false, 0.0, new JsonObject());

    private static final ReticleOverlayFeature ALWAYS_VISIBLE =
            new ReticleOverlayFeature("textures/gui/reticle.png", "reticle", false, 0.0, false,
                    ReticleVisibility.ALWAYS, new JsonObject());

    @Test
    void theLensMaskIsTheScopeViewOverlay() {
        assertTrue(ScopeRenderer.isScopeMask(MASK));
        assertFalse(ScopeRenderer.isScopeMask(RETICLE), "a reticle is not a mask");
        assertFalse(ScopeRenderer.isScopeMask(null));
    }

    @Test
    void theMaskFadesInWithTheAim() {
        assertEquals(0.0F, ScopeRenderer.alphaFor(MASK, 0.0F), 1.0E-6F, "at the hip the mask would hang on the lens");
        assertEquals(0.5F, ScopeRenderer.alphaFor(MASK, 0.5F), 1.0E-6F);
        assertEquals(1.0F, ScopeRenderer.alphaFor(MASK, 1.0F), 1.0E-6F);
        assertEquals(1.0F, ScopeRenderer.alphaFor(MASK, 4.0F), 1.0E-6F, "a broken progress cannot over-brighten it");
        assertEquals(0.0F, ScopeRenderer.alphaFor(MASK, Float.NaN), 0.0F);
    }

    @Test
    void aReticleFadesInWithTheAimByDefault() {
        assertTrue(RETICLE.aimingOnly(), "no key means the documented default");
        assertEquals(0.0F, ScopeRenderer.alphaFor(RETICLE, 0.0F), 1.0E-6F,
                "at the hip a dot on the glass is a decal, not a sight picture");
        assertEquals(0.5F, ScopeRenderer.alphaFor(RETICLE, 0.5F), 1.0E-6F, "it fades with the ADS animation");
        assertEquals(1.0F, ScopeRenderer.alphaFor(RETICLE, 1.0F), 1.0E-6F);
        assertEquals(1.0F, ScopeRenderer.alphaFor(RETICLE, 4.0F), 1.0E-6F, "a broken progress cannot over-brighten it");
        assertEquals(0.0F, ScopeRenderer.alphaFor(RETICLE, Float.NaN), 0.0F);
    }

    @Test
    void aReticleThatAsksToAlwaysBeDrawnIgnoresTheAim() {
        assertFalse(ALWAYS_VISIBLE.aimingOnly());
        assertEquals(1.0F, ScopeRenderer.alphaFor(ALWAYS_VISIBLE, 0.0F), 0.0F);
        assertEquals(1.0F, ScopeRenderer.alphaFor(ALWAYS_VISIBLE, 0.35F), 0.0F);
        assertTrue(ScopeRenderer.draws(ALWAYS_VISIBLE, 0.0F), "the old behaviour is still reachable");
    }

    @Test
    void theVisibilityThresholdIsTheOnlyReasonNotToSubmit() {
        assertFalse(ScopeRenderer.draws(MASK, 0.0F));
        assertFalse(ScopeRenderer.draws(MASK, ScopeRenderer.MIN_VISIBLE_ALPHA * 0.5F));
        assertTrue(ScopeRenderer.draws(MASK, ScopeRenderer.MIN_VISIBLE_ALPHA));
        assertTrue(ScopeRenderer.draws(MASK, 1.0F));
        assertFalse(ScopeRenderer.draws(RETICLE, 0.0F), "an aiming-only reticle is never submitted at the hip");
        assertTrue(ScopeRenderer.draws(RETICLE, 0.5F));
        assertFalse(ScopeRenderer.draws(null, 1.0F));
    }

    @Test
    void aMissingFeatureDrawsNothing() {
        assertEquals(0.0F, ScopeRenderer.alphaFor(null, 1.0F), 0.0F);
    }
}
