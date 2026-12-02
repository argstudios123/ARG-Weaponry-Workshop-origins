package com.arg_studios.arg_weaponry.client.hud;

/**
 * The documented rules for HD custom-font rasterization.
 *
 * <p>Minecraft's TrueType provider rasterizes every glyph at {@code size * oversample} pixels and divides all glyph metrics
 * (advance, bearings and quad size) by that same {@code oversample}. Multiplying {@code oversample} therefore adds real
 * rasterized detail without changing the displayed glyph size, text width or HUD layout.</p>
 *
 * <p>This class is deliberately free of Minecraft types so the limits and arithmetic can be asserted headlessly. The client-only
 * {@code WeaponHudHdFonts} applies them to the real font pipeline.</p>
 */
public final class HudFontRasterization {

    /** The resolution a document that omits {@code resolution_scale} gets. */
    public static final double DEFAULT_RESOLUTION = 2.0;

    /** The smallest accepted resolution multiplier. */
    public static final double MIN_RESOLUTION = 1.0;

    /** The largest accepted resolution multiplier. */
    public static final double MAX_RESOLUTION = 10.0;

    /** The editor slider and numeric input step. */
    public static final double RESOLUTION_STEP = 0.5;

    /** The namespace of every private HUD font variant id. Must match {@code Constants.MOD_ID}. */
    public static final String VARIANT_NAMESPACE = "arg_weaponry";

    /** The path prefix of every private HUD font variant id. */
    public static final String VARIANT_PATH_PREFIX = "hud_hd/";

    /** Outward expansion of the single bold glyph quad, in displayed font units. */
    public static final float BOLD_EXPANSION = 0.5F;

    /** Horizontal displacement per vertical pixel of the single-pass italic shear. */
    public static final float ITALIC_SHEAR = 0.28F;

    /** Minecraft's font atlas page edge, in pixels. */
    public static final int ATLAS_PAGE_SIZE = 256;

    /** The largest glyph edge that fits a page; one texel of padding is kept on each side. */
    public static final int ATLAS_GLYPH_LIMIT = ATLAS_PAGE_SIZE - 2;

    /** How many atlas pages one HD font variant may allocate. */
    public static final int MAX_ATLAS_PAGES_PER_FONT = 24;

    /** How many distinct private HUD font variants may stay cached at once. */
    public static final int MAX_VARIANTS = 12;

    /** How long a requested resolution must stay unchanged before a variant is built. */
    public static final long SETTLE_NANOS = 250_000_000L;

    private HudFontRasterization() {
    }

    /**
     * The four corners of one single-pass glyph quad.
     *
     * @param topLeftX     the x of the top-left vertex
     * @param bottomLeftX  the x of the bottom-left vertex
     * @param bottomRightX the x of the bottom-right vertex
     * @param topRightX    the x of the top-right vertex
     * @param topY         the y shared by the top vertices
     * @param bottomY      the y shared by the bottom vertices
     */
    public record GlyphQuad(float topLeftX, float bottomLeftX, float bottomRightX, float topRightX,
                            float topY, float bottomY) {
    }

    /**
     * Builds the single quad used for a private HUD variant's bold/italic glyph.
     *
     * <p>Bold expands the quad symmetrically; italic shears its top to the right and its bottom to the left about the baseline.
     * The glyph is still one quad, so no stacked copy is produced.</p>
     *
     * @param x      the glyph origin x
     * @param y      the baseline y
     * @param left   the glyph's left bound relative to the origin
     * @param right  the glyph's right bound
     * @param up     the glyph's top bound relative to the baseline
     * @param down   the glyph's bottom bound
     * @param bold   whether the single quad is expanded for bold
     * @param italic whether the quad is sheared for italic
     * @return the quad's corners
     */
    public static GlyphQuad glyphQuad(float x, float y, float left, float right, float up, float down,
                                      boolean bold, boolean italic) {
        float x0 = x + left;
        float x1 = x + right;
        float y0 = y + up;
        float y1 = y + down;
        float thickness = bold ? BOLD_EXPANSION : 0.0F;
        x0 -= thickness;
        x1 += thickness;
        y0 -= thickness;
        y1 += thickness;
        float topShift = italic ? ITALIC_SHEAR * (y - y0) : 0.0F;
        float bottomShift = italic ? ITALIC_SHEAR * (y - y1) : 0.0F;
        return new GlyphQuad(x0 + topShift, x0 + bottomShift, x1 + bottomShift, x1 + topShift, y0, y1);
    }

    /**
     * @param namespace a font id namespace
     * @param path      a font id path
     * @return whether the id can belong to a private HUD variant, never a shared/base font
     */
    public static boolean isVariantId(String namespace, String path) {
        return VARIANT_NAMESPACE.equals(namespace) && path != null && path.startsWith(VARIANT_PATH_PREFIX);
    }

    /**
     * @param font            the base font id or spelling
     * @param resolutionScale the configured resolution
     * @param filtering       the filtering key
     * @return a key that distinguishes every (font, resolution, filtering) variant
     */
    public static String variantKey(String font, double resolutionScale, String filtering) {
        return font + "|" + normalizeResolution(resolutionScale) + "|" + filtering;
    }

    /**
     * @param value a configured resolution multiplier
     * @return the finite value clamped to {@value #MIN_RESOLUTION}..{@value #MAX_RESOLUTION}, or the default
     */
    public static double normalizeResolution(double value) {
        return Double.isFinite(value)
                ? Math.min(MAX_RESOLUTION, Math.max(MIN_RESOLUTION, value))
                : DEFAULT_RESOLUTION;
    }

    /**
     * @param value a slider or typed value
     * @return the value clamped to the documented range and snapped to the {@value #RESOLUTION_STEP} step
     */
    public static double snapResolution(double value) {
        double normalized = normalizeResolution(value);
        double snapped = Math.round(normalized / RESOLUTION_STEP) * RESOLUTION_STEP;
        return Math.min(MAX_RESOLUTION, Math.max(MIN_RESOLUTION, snapped));
    }

    /**
     * Computes the oversample a TrueType provider must use for one HD variant.
     *
     * <p>The configured base oversample is never reduced. The result is capped so that
     * {@code size * oversample <= 254} px, which is the largest glyph Minecraft's 256-pixel atlas page can hold. A glyph that
     * cannot fit would silently disappear, so capping is the safe behaviour.</p>
     *
     * @param baseOversample the provider's configured oversample
     * @param emSize         the provider's configured pixel size
     * @param resolutionScale the HUD element's resolution multiplier
     * @return the oversample to rasterize with
     */
    public static float effectiveOversample(float baseOversample, float emSize, double resolutionScale) {
        float base = Float.isFinite(baseOversample) && baseOversample > 0.0F ? baseOversample : 1.0F;
        float size = Float.isFinite(emSize) && emSize > 0.0F ? emSize : 1.0F;
        double scaled = base * normalizeResolution(resolutionScale);
        if (!Double.isFinite(scaled)) {
            return base;
        }
        float largest = Math.max(base, ATLAS_GLYPH_LIMIT / size);
        return (float) Math.min(scaled, largest);
    }

    /**
     * @param baseOversample      the provider's configured oversample
     * @param effectiveOversample the computed HD oversample
     * @return whether the computation actually increases raster detail
     */
    public static boolean increasesOversample(float baseOversample, float effectiveOversample) {
        return Float.isFinite(effectiveOversample) && effectiveOversample > baseOversample + 1.0E-4F;
    }

    /**
     * @param resolutionScale a resolution multiplier
     * @return whether the multiplier asks for more than the font's own rasterization
     */
    public static boolean isHd(double resolutionScale) {
        return normalizeResolution(resolutionScale) > MIN_RESOLUTION + 1.0E-4;
    }
}
