package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

/**
 * Places the four arms and the centre dot of the dynamic crosshair on the screen, in GUI-scaled pixels.
 *
 * <p>The dot never moves: its rectangle is derived from the screen centre alone. Each arm sits on one side of the dot and its
 * distance from the dot is the animated expansion, so the arms are placed independently while the dot stays fixed. The layout
 * has no Minecraft types, which is what makes the positions testable: the arms are rectangles of whole GUI pixels, and
 * {@link #gapExact} additionally exposes the unrounded gap so the renderer can offset them by the sub-pixel remainder.</p>
 */
public final class DynamicCrosshairLayout {

    /**
     * One rectangle on the screen, in GUI pixels.
     *
     * @param x0 the left edge
     * @param y0 the top edge
     * @param x1 the right edge, exclusive
     * @param y1 the bottom edge, exclusive
     */
    public record Rect(int x0, int y0, int x1, int y1) {

        /** @return the width, in GUI pixels */
        public int width() {
            return x1 - x0;
        }

        /** @return the height, in GUI pixels */
        public int height() {
            return y1 - y0;
        }
    }

    private DynamicCrosshairLayout() {
    }

    /**
     * @param centreX the screen centre, in GUI pixels
     * @param centreY the screen centre, in GUI pixels
     * @return the fixed centre-dot rectangle; it does not depend on the expansion
     */
    public static Rect dot(int centreX, int centreY) {
        int size = Math.max(1, Math.round(DynamicCrosshairDefaults.CENTRE_DOT_SIZE));
        int half = size / 2;
        return new Rect(centreX - half, centreY - half, centreX - half + size, centreY - half + size);
    }

    /**
     * @param expansion the current expansion, in GUI pixels
     * @return the distance between the dot and an arm's inner edge, in GUI pixels, before rounding; the renderer uses the
     * fractional part to shift the arms sub-pixel, so the animation does not step from one whole pixel to the next
     */
    public static double gapExact(double expansion) {
        double animated = Double.isFinite(expansion) ? Math.max(0.0D, expansion) : 0.0D;
        return Math.max(0.0D, DynamicCrosshairDefaults.IDLE_GAP + animated);
    }

    /**
     * @param expansion the current expansion, in GUI pixels
     * @return the distance between the dot and an arm's inner edge, rounded to whole GUI pixels
     */
    public static int gap(double expansion) {
        return Math.max(0, (int) Math.round(gapExact(expansion)));
    }

    /**
     * @param region    which arm to place
     * @param centreX   the screen centre, in GUI pixels
     * @param centreY   the screen centre, in GUI pixels
     * @param expansion the current expansion, in GUI pixels
     * @return that arm's rectangle, at the rounded gap
     */
    public static Rect arm(DynamicCrosshairAtlas.Region region, int centreX, int centreY, double expansion) {
        return armAtGap(region, centreX, centreY, gap(expansion));
    }

    /**
     * @param region  which arm to place
     * @param centreX the screen centre, in GUI pixels
     * @param centreY the screen centre, in GUI pixels
     * @param gap     the already rounded distance between the dot and the arm's inner edge, in GUI pixels
     * @return that arm's rectangle
     */
    public static Rect armAtGap(DynamicCrosshairAtlas.Region region, int centreX, int centreY, int gap) {
        int thickness = Math.max(1, Math.round(DynamicCrosshairDefaults.ARM_THICKNESS));
        int length = Math.max(1, Math.round(DynamicCrosshairDefaults.ARM_LENGTH));
        int half = thickness / 2;
        return switch (region) {
            case TOP -> new Rect(centreX - half, centreY - gap - length, centreX - half + thickness, centreY - gap);
            case BOTTOM -> new Rect(centreX - half, centreY + gap, centreX - half + thickness, centreY + gap + length);
            case LEFT -> new Rect(centreX - gap - length, centreY - half, centreX - gap, centreY - half + thickness);
            case RIGHT -> new Rect(centreX + gap, centreY - half, centreX + gap + length, centreY - half + thickness);
            case DOT -> dot(centreX, centreY);
        };
    }
}
