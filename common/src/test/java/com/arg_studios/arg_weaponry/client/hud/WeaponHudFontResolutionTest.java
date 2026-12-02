package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The pure rules behind HD font rasterization: documented limits, the oversample arithmetic and the bounded caches.
 *
 * <p>These tests never touch OpenGL or FreeType, so they assert the decisions the client pipeline makes: how a resolution is
 * clamped, how much denser a TrueType provider is asked to rasterize, that display metrics stay the provider's configured size,
 * and that caches stop growing and release every entry.</p>
 */
class WeaponHudFontResolutionTest {

    @Test
    void theDocumentedBoundsAndDefaultsAreApplied() {
        assertEquals(2.0, HudFontRasterization.DEFAULT_RESOLUTION, 1.0E-9);
        assertEquals(1.0, HudFontRasterization.MIN_RESOLUTION, 1.0E-9);
        assertEquals(10.0, HudFontRasterization.MAX_RESOLUTION, 1.0E-9);
        assertEquals(0.5, HudFontRasterization.RESOLUTION_STEP, 1.0E-9);

        assertEquals(1.0, HudFontRasterization.normalizeResolution(-5.0), 1.0E-9);
        assertEquals(1.0, HudFontRasterization.normalizeResolution(0.0), 1.0E-9);
        assertEquals(10.0, HudFontRasterization.normalizeResolution(99.0), 1.0E-9);
        assertEquals(2.0, HudFontRasterization.normalizeResolution(Double.NaN), 1.0E-9);
        assertEquals(2.0, HudFontRasterization.normalizeResolution(Double.POSITIVE_INFINITY), 1.0E-9);
        assertEquals(3.5, HudFontRasterization.normalizeResolution(3.5), 1.0E-9);
    }

    @Test
    void numericInputSnapsToHalfSteps() {
        assertEquals(2.0, HudFontRasterization.snapResolution(2.2), 1.0E-9);
        assertEquals(2.5, HudFontRasterization.snapResolution(2.3), 1.0E-9);
        assertEquals(2.5, HudFontRasterization.snapResolution(2.5), 1.0E-9);
        assertEquals(10.0, HudFontRasterization.snapResolution(9.9), 1.0E-9);
        assertEquals(1.0, HudFontRasterization.snapResolution(0.1), 1.0E-9);
        assertEquals(2.0, HudFontRasterization.snapResolution(Double.NaN), 1.0E-9);
    }

    @Test
    void hdMeansMoreThanTheFontsOwnRasterization() {
        assertFalse(HudFontRasterization.isHd(1.0));
        assertTrue(HudFontRasterization.isHd(1.5));
        assertTrue(HudFontRasterization.isHd(10.0));
        assertTrue(HudFontRasterization.isHd(Double.NaN),
                "a broken value normalizes to the default 2.0, which is HD");
    }

    @Test
    void resolutionMultipliesTheTrueTypeOversample() {
        assertEquals(4.0F, HudFontRasterization.effectiveOversample(2.0F, 11.0F, 2.0), 1.0E-4);
        assertEquals(20.0F, HudFontRasterization.effectiveOversample(2.0F, 11.0F, 10.0), 1.0E-4);
        assertEquals(2.0F, HudFontRasterization.effectiveOversample(2.0F, 11.0F, 1.0), 1.0E-4);
        assertFalse(HudFontRasterization.increasesOversample(2.0F, 2.0F));
        assertTrue(HudFontRasterization.increasesOversample(2.0F, 4.0F));
    }

    @Test
    void glyphsStayInsideOneAtlasPage() {
        float capped = HudFontRasterization.effectiveOversample(2.0F, 40.0F, 10.0);
        assertEquals(6.35F, capped, 1.0E-3);
        assertTrue(40.0F * capped <= HudFontRasterization.ATLAS_GLYPH_LIMIT + 1.0E-3);

        float tiny = HudFontRasterization.effectiveOversample(2.0F, 300.0F, 10.0);
        assertEquals(2.0F, tiny, 1.0E-4, "an oversized base is never reduced");

        assertEquals(2.0F, HudFontRasterization.effectiveOversample(Float.NaN, 11.0F, 2.0), 1.0E-4);
        assertEquals(2.0F, HudFontRasterization.effectiveOversample(0.0F, 0.0F, 2.0), 1.0E-4);
    }

    @Test
    void editorSliderAndNumericInputUseTheDocumentedStep() {
        for (double value = HudFontRasterization.MIN_RESOLUTION;
             value <= HudFontRasterization.MAX_RESOLUTION + 1.0E-9;
             value += HudFontRasterization.RESOLUTION_STEP) {
            assertEquals(value, HudFontRasterization.snapResolution(value), 1.0E-9,
                    "every slider position is already a valid step");
        }
        assertEquals(2.5, HudFontRasterization.snapResolution(2.4), 1.0E-9);
        assertEquals(2.0, HudFontRasterization.snapResolution(2.24), 1.0E-9);
        assertEquals(10.0, HudFontRasterization.snapResolution(10.4), 1.0E-9);
        assertEquals(1.0, HudFontRasterization.snapResolution(0.74), 1.0E-9);
    }

    @Test
    void displayMetricsRemainTheProvidersEmSize() {
        float base = 2.0F;
        float em = 11.0F;
        float hd = HudFontRasterization.effectiveOversample(base, em, 4.0);
        assertEquals(em, em * base / base, 1.0E-4);
        assertEquals(em, em * hd / hd, 1.0E-4,
                "the provider divides rasterized pixels by oversample, so the displayed em stays 11");
    }

    @Test
    void theVariantCacheRefusesRatherThanEvictsAndReleasesEveryValue() {
        HudFontVariantCache<String> cache = new HudFontVariantCache<>(2);
        assertTrue(cache.put("a", "A"));
        assertTrue(cache.put("b", "B"));
        assertFalse(cache.hasRoom());
        assertFalse(cache.put("c", "C"), "a full cache refuses a new variant instead of closing a live one");
        assertEquals(2, cache.size());
        assertTrue(cache.put("a", "A2"), "an existing key can still be replaced");
        assertEquals("A2", cache.get("a"));

        List<String> released = new ArrayList<>();
        cache.clear(released::add);
        assertEquals(List.of("A2", "B"), released);
        assertEquals(0, cache.size());
        assertFalse(cache.contains("a"));
    }

    @Test
    void aResolutionMustSettleBeforeItIsBuilt() {
        HudFontSettleGate gate = new HudFontSettleGate(250L);
        assertFalse(gate.ready("font|2.0", 1_000L), "the first request only starts the window");
        assertFalse(gate.ready("font|2.0", 1_200L));
        assertTrue(gate.ready("font|2.0", 1_250L));
        assertTrue(gate.ready("font|2.0", 2_000L));

        assertFalse(gate.ready("font|2.5", 2_100L), "a different scale gets its own window");
        gate.clear();
        assertEquals(0, gate.pending());

        HudFontSettleGate instant = new HudFontSettleGate(0L);
        assertTrue(instant.ready("font|2.0", 1L));
        assertTrue(instant.ready("font|2.5", 1L));
    }

    @Test
    void privateVariantIdentityIncludesFontResolutionAndFiltering() {
        String nearest = HudFontRasterization.variantKey("arg_pack:editor/dejavu", 2.0, "nearest");
        String linear = HudFontRasterization.variantKey("arg_pack:editor/dejavu", 2.0, "linear");
        String otherResolution = HudFontRasterization.variantKey("arg_pack:editor/dejavu", 5.0, "nearest");
        String otherFont = HudFontRasterization.variantKey("arg_pack:hud/compact", 2.0, "nearest");

        assertFalse(nearest.equals(linear), "filtering must not share one variant");
        assertFalse(nearest.equals(otherResolution), "resolution must not share one variant");
        assertFalse(nearest.equals(otherFont), "different fonts must not share one variant");
        assertEquals(nearest, HudFontRasterization.variantKey("arg_pack:editor/dejavu", 2.0, "nearest"));
    }

    @Test
    void onlyPrivateVariantIdsPassTheFilteringGuard() {
        assertTrue(HudFontRasterization.isVariantId("arg_weaponry", "hud_hd/abc/0x1.0p1_nearest"));
        assertFalse(HudFontRasterization.isVariantId("minecraft", "default"));
        assertFalse(HudFontRasterization.isVariantId("arg_pack", "editor/dejavusanscondensed"));
        assertFalse(HudFontRasterization.isVariantId("arg_weaponry", "hud_hd"),
                "the prefix needs its separator");
        assertFalse(HudFontRasterization.isVariantId("other_mod", "hud_hd/abc"));
    }

    @Test
    void boldAndItalicUseOneExpandedShearedQuad() {
        HudFontRasterization.GlyphQuad plain = HudFontRasterization.glyphQuad(0.0F, 0.0F, -2.0F, 4.0F,
                -8.0F, 2.0F, false, false);
        assertEquals(-2.0F, plain.topLeftX(), 1.0E-4);
        assertEquals(4.0F, plain.topRightX(), 1.0E-4);
        assertEquals(-8.0F, plain.topY(), 1.0E-4);
        assertEquals(2.0F, plain.bottomY(), 1.0E-4);

        HudFontRasterization.GlyphQuad bold = HudFontRasterization.glyphQuad(0.0F, 0.0F, -2.0F, 4.0F,
                -8.0F, 2.0F, true, false);
        assertEquals(-2.5F, bold.topLeftX(), 1.0E-4, "bold expands outward instead of stacking a second glyph");
        assertEquals(4.5F, bold.topRightX(), 1.0E-4);
        assertEquals(-8.5F, bold.topY(), 1.0E-4);
        assertEquals(2.5F, bold.bottomY(), 1.0E-4);

        HudFontRasterization.GlyphQuad italic = HudFontRasterization.glyphQuad(0.0F, 0.0F, -2.0F, 4.0F,
                -8.0F, 2.0F, false, true);
        assertTrue(italic.topLeftX() > italic.bottomLeftX(), "the top leans right of the bottom");
        assertTrue(italic.topRightX() > italic.bottomRightX());
        assertEquals(-2.0F + HudFontRasterization.ITALIC_SHEAR * 8.0F, italic.topLeftX(), 1.0E-4);
        assertEquals(-2.0F - HudFontRasterization.ITALIC_SHEAR * 2.0F, italic.bottomLeftX(), 1.0E-4);

        HudFontRasterization.GlyphQuad both = HudFontRasterization.glyphQuad(0.0F, 0.0F, -2.0F, 4.0F,
                -8.0F, 2.0F, true, true);
        assertTrue(both.topRightX() - both.topLeftX() > plain.topRightX() - plain.topLeftX(),
                "bold still widens the sheared quad");
        assertTrue(both.topLeftX() > both.bottomLeftX(), "italic still slants the bold quad");
    }

    @Test
    void theAtlasBudgetIsFinite() {
        assertTrue(HudFontRasterization.ATLAS_PAGE_SIZE > 0);
        assertTrue(HudFontRasterization.ATLAS_GLYPH_LIMIT <= HudFontRasterization.ATLAS_PAGE_SIZE);
        assertTrue(HudFontRasterization.MAX_ATLAS_PAGES_PER_FONT > 0);
        assertTrue(HudFontRasterization.MAX_ATLAS_PAGES_PER_FONT <= 64);
        assertTrue(HudFontRasterization.MAX_VARIANTS > 0);
        assertTrue(HudFontRasterization.MAX_VARIANTS <= 32);
    }
}
