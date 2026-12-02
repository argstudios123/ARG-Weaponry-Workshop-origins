package com.arg_studios.arg_weaponry.client.hud;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The geometry and colour of a glyph outline.
 *
 * <h2>Technique</h2>
 * <p>Minecraft's GUI text pipeline draws glyphs from a font atlas and offers no per-glyph clipping or mask, so the
 * outline is drawn the same way the glyphs are: the <em>same</em> text, in the stroke colour, at a ring of offsets
 * around the glyph, which makes the outline follow the letter shapes instead of the element's rectangle. Offsets are
 * cached per (radius, quality) because a HUD may draw several outlined runs every frame.</p>
 *
 * <ul>
 *   <li>{@code outer}: the ring sits at the full thickness and is drawn <em>behind</em> the fill, so the outline is
 *   entirely outside the glyph.</li>
 *   <li>{@code centered}: half the ring is drawn behind and half after the fill, so the stroke straddles the glyph
 *   edge.</li>
 *   <li>{@code inner}: the ring is drawn <em>after</em> the fill, so the stroke reads against the glyph's own edge.
 *   Without a glyph mask the small outer lip cannot be clipped away, which is the one approximation of this
 *   pipeline.</li>
 * </ul>
 *
 * <p>{@code crisp_edges} uses whole-pixel offsets only; {@code smooth_edges} adds half-pixel offsets at reduced
 * coverage, which softens the edge through normal alpha blending.</p>
 */
public final class WeaponHudTextStroke {

    /**
     * One draw of the text, relative to the fill.
     *
     * @param x        the horizontal offset in text units
     * @param y        the vertical offset in text units
     * @param coverage the alpha multiplier, {@code 1.0} for whole-pixel samples and below {@code 1.0} for the softened edge
     */
    public record Offset(double x, double y, double coverage) {
    }

    /**
     * One stage of a text run, in the order it must be drawn.
     *
     * <p>The drop shadow comes first so neither the outline nor the fill can ever paint over it, then the part of the
     * outline that sits behind the glyphs, then the fill, then the part of an inner/centered outline that overlaps the
     * glyph edge.</p>
     */
    public enum Pass {
        SHADOW, STROKE_BEHIND, FILL, STROKE_OVER
    }

    /**
     * @param shadow whether the text asks for a drop shadow
     * @param stroke the outline, may be {@code null}
     * @return the passes to draw, in order; the shadow is drawn exactly once and never depends on the stroke
     */
    public static List<Pass> passes(boolean shadow, WeaponHudConfig.TextOutlineStroke stroke) {
        List<Pass> passes = new ArrayList<>(4);
        if (shadow) {
            passes.add(Pass.SHADOW);
        }
        boolean outlined = stroke != null && stroke.draws();
        if (outlined && !behind(stroke).isEmpty()) {
            passes.add(Pass.STROKE_BEHIND);
        }
        passes.add(Pass.FILL);
        if (outlined && !over(stroke).isEmpty()) {
            passes.add(Pass.STROKE_OVER);
        }
        return List.copyOf(passes);
    }

    /**
     * @param color the fill colour
     * @return the colour the drop shadow is drawn in, matching the font renderer: the same hue at a quarter brightness
     *         with the alpha kept
     */
    public static int shadowColor(int color) {
        int alpha = color & 0xFF000000;
        int red = (color >>> 16 & 0xFF) / 4;
        int green = (color >>> 8 & 0xFF) / 4;
        int blue = (color & 0xFF) / 4;
        return alpha | red << 16 | green << 8 | blue;
    }

    private static final Map<String, List<Offset>> CACHE = new ConcurrentHashMap<>();

    private WeaponHudTextStroke() {
    }

    /**
     * @param stroke the outline
     * @return the offsets drawn before the fill; empty when the position draws nothing behind it
     */
    public static List<Offset> behind(WeaponHudConfig.TextOutlineStroke stroke) {
        if (stroke == null || !stroke.draws()) {
            return List.of();
        }
        if (stroke.position() == WeaponHudConfig.StrokePosition.OUTER) {
            return offsets(stroke.thickness(), smooth(stroke));
        }
        if (stroke.position() == WeaponHudConfig.StrokePosition.CENTERED) {
            return offsets(stroke.thickness() / 2.0, smooth(stroke));
        }
        return List.of();
    }

    /**
     * @param stroke the outline
     * @return the offsets drawn after the fill; empty when the position draws nothing on top of it
     */
    public static List<Offset> over(WeaponHudConfig.TextOutlineStroke stroke) {
        if (stroke == null || !stroke.draws()) {
            return List.of();
        }
        if (stroke.position() == WeaponHudConfig.StrokePosition.INNER
                || stroke.position() == WeaponHudConfig.StrokePosition.CENTERED) {
            return offsets(stroke.thickness() / 2.0, smooth(stroke));
        }
        return List.of();
    }

    /**
     * The ring used for solid glyph shapes, such as the seven-segment counter.
     *
     * @param stroke the outline
     * @return a ring that is always drawn behind the shape
     */
    public static List<Offset> ring(WeaponHudConfig.TextOutlineStroke stroke) {
        if (stroke == null || !stroke.draws()) {
            return List.of();
        }
        double radius = stroke.position() == WeaponHudConfig.StrokePosition.OUTER
                ? stroke.thickness() : stroke.thickness() / 2.0;
        return offsets(radius, smooth(stroke));
    }


    /**
     * @param stroke    the outline
     * @param textColor the fill colour, whose alpha already carries the element's opacity, animation and ADS fading
     * @return the colour to draw the outline in; the stroke's alpha is multiplied by its opacity and the fill's alpha
     */
    public static int color(WeaponHudConfig.TextOutlineStroke stroke, int textColor) {
        if (stroke == null) {
            return 0;
        }
        double opacity = Math.min(1.0, Math.max(0.0, stroke.opacity() / 100.0));
        double inherited = ((textColor >>> 24) & 0xFF) / 255.0;
        int alpha = (int) Math.round(((stroke.color() >>> 24) & 0xFF) * opacity * inherited);
        return Math.max(0, Math.min(255, alpha)) << 24 | (stroke.color() & 0x00FFFFFF);
    }

    /**
     * @param color    a packed ARGB colour
     * @param coverage the alpha multiplier, {@code 0..1}
     * @return the same colour with its alpha scaled, used for the softened edge samples
     */
    public static int withCoverage(int color, double coverage) {
        double factor = Math.min(1.0, Math.max(0.0, coverage));
        int alpha = (int) Math.round(((color >>> 24) & 0xFF) * factor);
        return Math.max(0, Math.min(255, alpha)) << 24 | (color & 0x00FFFFFF);
    }

    /**
     * @param radius the ring radius in text units
     * @param smooth whether half-pixel samples should soften the edge
     * @return the cached offsets of that ring
     */
    public static List<Offset> offsets(double radius, boolean smooth) {
        if (!(radius > 0.0) || !Double.isFinite(radius)) {
            return List.of();
        }
        String key = String.format(Locale.ROOT, "%.3f|%s", radius, smooth);
        return CACHE.computeIfAbsent(key, ignored -> build(radius, smooth));
    }

    private static List<Offset> build(double radius, boolean smooth) {
        List<Offset> offsets = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        double step = smooth ? 0.5 : 1.0;
        double tolerance = smooth ? 0.75 : 0.5;
        int steps = (int) Math.ceil((radius + 1.0) / step);
        for (int iy = -steps; iy <= steps; iy++) {
            for (int ix = -steps; ix <= steps; ix++) {
                double x = ix * step;
                double y = iy * step;
                if (x == 0.0 && y == 0.0) {
                    continue;
                }
                if (Math.abs(Math.hypot(x, y) - radius) > tolerance) {
                    continue;
                }
                long key = Math.round(x * 4.0) * 100_000L + Math.round(y * 4.0);
                if (!seen.add(key)) {
                    continue;
                }
                boolean halfPixel = Math.abs(x - Math.rint(x)) > 1.0E-6 || Math.abs(y - Math.rint(y)) > 1.0E-6;
                offsets.add(new Offset(x, y, halfPixel ? 0.55 : 1.0));
            }
        }
        return List.copyOf(offsets);
    }

    private static boolean smooth(WeaponHudConfig.TextOutlineStroke stroke) {
        return stroke.quality() == WeaponHudConfig.StrokeQuality.SMOOTH;
    }
}
