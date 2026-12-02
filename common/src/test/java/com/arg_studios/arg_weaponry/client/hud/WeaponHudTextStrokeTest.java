package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.StrokePosition;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.StrokeQuality;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.TextOutlineStroke;

/**
 * The glyph outline's configuration normalisation, colour stacking and offset rings.
 *
 * <p>The offsets are the whole outline: they must be whole-pixel rings for {@code crisp_edges}, softened with half-pixel
 * samples for {@code smooth_edges}, and each position must draw on the correct side of the fill.</p>
 */
class WeaponHudTextStrokeTest {

    @Test
    void aStrokeNormalisesItsValues() {
        TextOutlineStroke stroke = new TextOutlineStroke(true, 99.0, 250, 0xFF112233, null, null);
        assertEquals(TextOutlineStroke.MAX_THICKNESS, stroke.thickness(), 1.0E-9);
        assertEquals(100, stroke.opacity());
        assertEquals(StrokePosition.OUTER, stroke.position());
        assertEquals(StrokeQuality.CRISP, stroke.quality());
        assertEquals(TextOutlineStroke.MIN_THICKNESS,
                new TextOutlineStroke(true, -4.0, -20, 0, null, null).thickness(), 1.0E-9);
        assertEquals(0, new TextOutlineStroke(true, 2.0, -20, 0, null, null).opacity());
    }

    @Test
    void aStrokeOnlyDrawsWhenItCanBeSeen() {
        assertFalse(TextOutlineStroke.DISABLED.draws());
        assertFalse(new TextOutlineStroke(true, 0.0, 100, 0xFFFFFFFF, StrokePosition.OUTER,
                StrokeQuality.CRISP).draws());
        assertFalse(new TextOutlineStroke(true, 2.0, 0, 0xFFFFFFFF, StrokePosition.OUTER,
                StrokeQuality.CRISP).draws());
        assertTrue(new TextOutlineStroke(true, 1.0, 1, 0xFFFFFFFF, StrokePosition.OUTER,
                StrokeQuality.CRISP).draws());
    }

    @Test
    void theOutlineColourStacksOpacityAndTheFillAlpha() {
        TextOutlineStroke stroke = new TextOutlineStroke(true, 2.0, 50, 0x80FF0000, StrokePosition.OUTER,
                StrokeQuality.CRISP);
        // 0x80 stroke alpha x 50% opacity x 0x80 fill alpha = 32.
        int colour = WeaponHudTextStroke.color(stroke, 0x80FFFFFF);
        assertEquals(32, colour >>> 24);
        assertEquals(0xFF0000, colour & 0x00FFFFFF, "the stroke keeps its own hue");

        assertEquals(0, WeaponHudTextStroke.color(stroke, 0x00FFFFFF) >>> 24,
                "a fully faded fill draws no outline");
        assertEquals(255, WeaponHudTextStroke.color(
                new TextOutlineStroke(true, 2.0, 100, 0xFFFFFFFF, StrokePosition.OUTER, StrokeQuality.CRISP),
                0xFFFFFFFF) >>> 24);
        assertEquals(128, WeaponHudTextStroke.withCoverage(0xFFFFFFFF, 0.5) >>> 24);
        assertEquals(0, WeaponHudTextStroke.withCoverage(0xFFFFFFFF, 0.0) >>> 24);
    }

    @Test
    void everyPositionDrawsOnItsOwnSideOfTheFill() {
        TextOutlineStroke outer = stroke(StrokePosition.OUTER, StrokeQuality.CRISP);
        assertFalse(WeaponHudTextStroke.behind(outer).isEmpty(), "an outer stroke is drawn behind the fill");
        assertTrue(WeaponHudTextStroke.over(outer).isEmpty());

        TextOutlineStroke centered = stroke(StrokePosition.CENTERED, StrokeQuality.CRISP);
        assertFalse(WeaponHudTextStroke.behind(centered).isEmpty(), "a centered stroke straddles the edge");
        assertFalse(WeaponHudTextStroke.over(centered).isEmpty());

        TextOutlineStroke inner = stroke(StrokePosition.INNER, StrokeQuality.CRISP);
        assertTrue(WeaponHudTextStroke.behind(inner).isEmpty());
        assertFalse(WeaponHudTextStroke.over(inner).isEmpty(), "an inner stroke is drawn over the fill");
    }

    @Test
    void crispEdgesUseWholePixelsAndSmoothEdgesAddSoftSamples() {
        for (WeaponHudTextStroke.Offset offset : WeaponHudTextStroke.offsets(2.0, false)) {
            assertEquals(Math.rint(offset.x()), offset.x(), 1.0E-9);
            assertEquals(Math.rint(offset.y()), offset.y(), 1.0E-9);
            assertEquals(1.0, offset.coverage(), 1.0E-9, "whole-pixel samples are fully opaque");
        }
        boolean softSample = false;
        for (WeaponHudTextStroke.Offset offset : WeaponHudTextStroke.offsets(2.0, true)) {
            if (Math.abs(offset.x() - Math.rint(offset.x())) > 1.0E-6
                    || Math.abs(offset.y() - Math.rint(offset.y())) > 1.0E-6) {
                softSample = true;
                assertTrue(offset.coverage() < 1.0, "half-pixel samples are blended");
            }
        }
        assertTrue(softSample, "smooth_edges adds half-pixel offsets");
    }

    @Test
    void offsetsAreCachedAndEmptyWithoutThickness() {
        List<WeaponHudTextStroke.Offset> first = WeaponHudTextStroke.offsets(1.0, false);
        assertSame(first, WeaponHudTextStroke.offsets(1.0, false));
        assertTrue(WeaponHudTextStroke.offsets(0.0, false).isEmpty());
        assertTrue(WeaponHudTextStroke.offsets(-1.0, true).isEmpty());
        assertFalse(first.isEmpty(), "a one pixel ring has samples");
    }

    @Test
    void theDigitalRingAlwaysDrawsBehindTheSegments() {
        assertFalse(WeaponHudTextStroke.ring(stroke(StrokePosition.OUTER, StrokeQuality.CRISP)).isEmpty());
        assertFalse(WeaponHudTextStroke.ring(stroke(StrokePosition.INNER, StrokeQuality.CRISP)).isEmpty());
        assertTrue(WeaponHudTextStroke.ring(TextOutlineStroke.DISABLED).isEmpty());
    }

    private static TextOutlineStroke stroke(StrokePosition position, StrokeQuality quality) {
        return new TextOutlineStroke(true, 2.0, 100, 0xFF000000, position, quality);
    }


    @Test
    void theShadowIsDrawnOnceBeforeTheStrokeAndTheFill() {
        assertEquals(List.of(WeaponHudTextStroke.Pass.SHADOW, WeaponHudTextStroke.Pass.FILL),
                WeaponHudTextStroke.passes(true, TextOutlineStroke.DISABLED),
                "without an outline the shadow still comes first");
        assertEquals(List.of(WeaponHudTextStroke.Pass.FILL),
                WeaponHudTextStroke.passes(false, TextOutlineStroke.DISABLED));

        assertEquals(List.of(WeaponHudTextStroke.Pass.SHADOW, WeaponHudTextStroke.Pass.STROKE_BEHIND,
                        WeaponHudTextStroke.Pass.FILL),
                WeaponHudTextStroke.passes(true, stroke(StrokePosition.OUTER, StrokeQuality.CRISP)),
                "an outer outline sits between the shadow and the fill");
        assertEquals(List.of(WeaponHudTextStroke.Pass.SHADOW, WeaponHudTextStroke.Pass.STROKE_BEHIND,
                        WeaponHudTextStroke.Pass.FILL, WeaponHudTextStroke.Pass.STROKE_OVER),
                WeaponHudTextStroke.passes(true, stroke(StrokePosition.CENTERED, StrokeQuality.CRISP)));
        assertEquals(List.of(WeaponHudTextStroke.Pass.SHADOW, WeaponHudTextStroke.Pass.FILL,
                        WeaponHudTextStroke.Pass.STROKE_OVER),
                WeaponHudTextStroke.passes(true, stroke(StrokePosition.INNER, StrokeQuality.CRISP)));
    }

    @Test
    void theShadowIsIndependentOfTheStroke() {
        List<WeaponHudTextStroke.Pass> thin = WeaponHudTextStroke.passes(true,
                new TextOutlineStroke(true, 1.0, 20, 0xFF000000, StrokePosition.OUTER, StrokeQuality.CRISP));
        List<WeaponHudTextStroke.Pass> thick = WeaponHudTextStroke.passes(true,
                new TextOutlineStroke(true, 8.0, 100, 0xFFFF0000, StrokePosition.OUTER, StrokeQuality.SMOOTH));
        assertEquals(thin, thick, "thickness, opacity and colour never change the pass order");
        assertEquals(1, thick.stream().filter(pass -> pass == WeaponHudTextStroke.Pass.SHADOW).count(),
                "exactly one shadow pass");
        assertEquals(0, WeaponHudTextStroke.passes(false, stroke(StrokePosition.OUTER, StrokeQuality.CRISP)).stream()
                .filter(pass -> pass == WeaponHudTextStroke.Pass.SHADOW).count());
    }

    @Test
    void theShadowColourIsAQuarterBrightnessWithTheSameAlpha() {
        assertEquals(0xFF201008, WeaponHudTextStroke.shadowColor(0xFF804020));
        assertEquals(0x80201008, WeaponHudTextStroke.shadowColor(0x80804020));
        assertEquals(0xFF000000, WeaponHudTextStroke.shadowColor(0xFF000000));
        assertEquals(0xFF3F3F3F, WeaponHudTextStroke.shadowColor(0xFFFFFFFF));
    }
}
