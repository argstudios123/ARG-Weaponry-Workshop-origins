package com.arg_studios.arg_weaponry.optimization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Only the shadow pass, and only what the settings allow, may ever be left out.
 */
class ShadowPassDetailPolicyTest {

    private static final RenderOptimizationSettings DEFAULTS = RenderOptimizationSettings.DEFAULTS;

    @Test
    void theVisiblePassIsNeverAffected() {
        assertFalse(ShadowPassDetailPolicy.skip(DEFAULTS, false, 0.001F, 1.0F));
        RenderOptimizationSettings everything = new RenderOptimizationSettings(true, true, true, 0.5, true, false, 64, false);
        assertFalse(ShadowPassDetailPolicy.skip(everything, false, 0.001F, 1.0F));
    }

    @Test
    void aDisabledFeatureSkipsNothing() {
        assertFalse(ShadowPassDetailPolicy.skip(RenderOptimizationSettings.DISABLED, true, 0.001F, 1.0F));
        assertFalse(ShadowPassDetailPolicy.skip(null, true, 0.001F, 1.0F));
    }

    @Test
    void aPartSmallerThanTheThresholdCastsNoShadow() {
        assertTrue(ShadowPassDetailPolicy.skip(DEFAULTS, true, 0.05F, 1.0F));
        assertFalse(ShadowPassDetailPolicy.skip(DEFAULTS, true, 0.07F, 1.0F));
    }

    @Test
    void theDrawnSizeCountsNotTheModelUnits() {
        // 1 model unit drawn at 1/16 scale is 0.0625 blocks: just above the 0.06 default.
        assertFalse(ShadowPassDetailPolicy.skip(DEFAULTS, true, 1.0F, 1.0F / 16.0F));
        // Half of that is below it.
        assertTrue(ShadowPassDetailPolicy.skip(DEFAULTS, true, 0.5F, 1.0F / 16.0F));
    }

    @Test
    void anUnknownSizeIsKept() {
        assertFalse(ShadowPassDetailPolicy.skip(DEFAULTS, true, 0.0F, 1.0F));
        assertFalse(ShadowPassDetailPolicy.skip(DEFAULTS, true, Float.NaN, 1.0F));
        assertFalse(ShadowPassDetailPolicy.skip(DEFAULTS, true, 0.01F, 0.0F));
        assertFalse(ShadowPassDetailPolicy.skip(DEFAULTS, true, 0.01F, Float.POSITIVE_INFINITY));
    }

    @Test
    void smallPartsCanBeKeptWhileTheRestIsOn() {
        RenderOptimizationSettings keepParts = new RenderOptimizationSettings(true, true, false, 0.06, false, false, 64, false);
        assertFalse(ShadowPassDetailPolicy.skip(keepParts, true, 0.001F, 1.0F));
    }

    @Test
    void weaponsCanBeLeftOutOfTheShadowEntirely() {
        RenderOptimizationSettings noShadows = new RenderOptimizationSettings(true, true, false, 0.06, true, false, 64, false);
        assertTrue(ShadowPassDetailPolicy.skip(noShadows, true, 10.0F, 1.0F));
        assertFalse(ShadowPassDetailPolicy.skip(noShadows, false, 10.0F, 1.0F));
    }

    @Test
    void theLargestAxisScaleIsUsed() {
        assertEquals(1.0F, ShadowPassDetailPolicy.maxAxisScale(1, 0, 0, 0, 1, 0, 0, 0, 1), 1.0E-6F);
        assertEquals(3.0F, ShadowPassDetailPolicy.maxAxisScale(1, 0, 0, 0, 3, 0, 0, 0, 2), 1.0E-6F);
        // A rotation keeps the scale: a 45 degree turn about Z.
        float c = (float) Math.cos(Math.PI / 4.0);
        assertEquals(0.5F, ShadowPassDetailPolicy.maxAxisScale(0.5F * c, 0.5F * c, 0, -0.5F * c, 0.5F * c, 0, 0, 0, 0.5F),
                1.0E-6F);
    }
}
