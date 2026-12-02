package com.arg_studios.arg_weaponry.client.hud;

/**
 * A seven-segment presentation for {@code digitalStyle} elements.
 *
 * <h2>Why not a texture</h2>
 * <p>"Digital style" is what the schema's author asked for on the ammo counter, and it is a <em>style</em>, not a font: the
 * numbers have to stay readable at any {@code size} and in any colour a pack chooses. Drawing digits out of filled rectangles
 * gives exactly that, needs no texture, no font file and no extra pack asset, and stays crisp at every scale - a bitmap glyph
 * atlas would blur and a TTF would mean shipping a font with the mod.</p>
 *
 * <h2>What is supported</h2>
 * <p>The digits {@code 0-9} plus {@code .}, {@code /} and {@code -} - everything an ammunition counter can show. Anything
 * else (letters, {@code \u221E}, a translated label) is not supported and the element falls back to its normal font for the
 * whole run, so a pack can never end up with a half-drawn number.</p>
 *
 * <h2>Geometry</h2>
 * <p>One digit is {@value #DIGIT_WIDTH} by {@value #DIGIT_HEIGHT} design pixels with a one-pixel gap after it, so a run of
 * {@code n} characters is {@code n * (DIGIT_WIDTH + 1) - 1} wide. Everything is multiplied by the element's {@code size}.</p>
 */
public final class WeaponHudDigitalFont {

    /** Width of one digit, in design pixels. */
    public static final int DIGIT_WIDTH = 5;

    /** Height of one digit, in design pixels. */
    public static final int DIGIT_HEIGHT = 7;

    /** Blank columns between two digits, in design pixels. */
    public static final int GAP = 1;

    /** Segment bit for the horizontal segments, in the order top, upper left, upper right, middle, lower left, lower right. */
    private static final int A = 1;
    private static final int B = 1 << 1;
    private static final int C = 1 << 2;
    private static final int D = 1 << 3;
    private static final int E = 1 << 4;
    private static final int F = 1 << 5;
    private static final int G = 1 << 6;

    /** The segment mask of every supported character, indexed by the character itself. */
    private static final int[] MASKS = new int[128];

    static {
        MASKS['0'] = A | B | C | D | E | F;
        MASKS['1'] = B | C;
        MASKS['2'] = A | B | G | E | D;
        MASKS['3'] = A | B | C | D | G;
        MASKS['4'] = F | G | B | C;
        MASKS['5'] = A | F | G | C | D;
        MASKS['6'] = A | F | E | D | C | G;
        MASKS['7'] = A | B | C;
        MASKS['8'] = A | B | C | D | E | F | G;
        MASKS['9'] = A | B | C | D | F | G;
        MASKS['-'] = G;
    }

    private WeaponHudDigitalFont() {
    }

    /**
     * @param text the text to test, may be {@code null}
     * @return whether every character of the text can be drawn in the digital style
     */
    public static boolean supports(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character == '.' || character == '/') {
                continue;
            }
            if (character >= MASKS.length || MASKS[character] == 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * @param text   the text to measure
     * @param scale  the element scale
     * @return the width the text occupies, in GUI pixels
     */
    public static int width(String text, double scale) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int characters = text.length();
        return (int) Math.max(1, Math.round((characters * (DIGIT_WIDTH + GAP) - GAP) * Math.max(0.0, scale)));
    }

    /** One filled rectangle of the digital presentation, in GUI pixels relative to the text's origin. */
    public record Segment(int x, int y, int width, int height) {
    }

    /**
     * Builds the rectangles one digital run is made of.
     *
     * <p>Pure on purpose: the renderer only fills what this returns, so the geometry - not just the segment table - can be
     * asserted without a game.</p>
     *
     * @param text   the text to draw, expected to satisfy {@link #supports}
     * @param scale  the element scale
     * @param height the height of the text line the digits are centred in
     * @return the rectangles, in drawing order; empty for text this style cannot draw
     */
    public static java.util.List<Segment> segments(String text, double scale, int height) {
        if (!supports(text)) {
            return java.util.List.of();
        }
        double size = Math.max(0.0, scale);
        double top = (height - DIGIT_HEIGHT * size) / 2.0;
        java.util.List<Segment> out = new java.util.ArrayList<>();
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            double left = index * (DIGIT_WIDTH + GAP) * size;
            if (character == '.') {
                add(out, left + 2 * size, top + 6 * size, size, size);
                continue;
            }
            if (character == '/') {
                add(out, left + 3 * size, top, size, 2 * size);
                add(out, left + 2 * size, top + 2 * size, size, 3 * size);
                add(out, left + 1 * size, top + 5 * size, size, 2 * size);
                continue;
            }
            int mask = character < MASKS.length ? MASKS[character] : 0;
            if ((mask & A) != 0) {
                add(out, left + 1 * size, top, 3 * size, size);
            }
            if ((mask & B) != 0) {
                add(out, left + 4 * size, top + 1 * size, size, 2 * size);
            }
            if ((mask & C) != 0) {
                add(out, left + 4 * size, top + 4 * size, size, 2 * size);
            }
            if ((mask & D) != 0) {
                add(out, left + 1 * size, top + 6 * size, 3 * size, size);
            }
            if ((mask & E) != 0) {
                add(out, left, top + 4 * size, size, 2 * size);
            }
            if ((mask & F) != 0) {
                add(out, left, top + 1 * size, size, 2 * size);
            }
            if ((mask & G) != 0) {
                add(out, left + 1 * size, top + 3 * size, 3 * size, size);
            }
        }
        return out;
    }

    private static void add(java.util.List<Segment> out, double x, double y, double width, double height) {
        int left = (int) Math.round(x);
        int top = (int) Math.round(y);
        int right = (int) Math.round(x + width);
        int bottom = (int) Math.round(y + height);
        out.add(new Segment(left, top, Math.max(1, right - left), Math.max(1, bottom - top)));
    }
}
