package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

/**
 * The texture layout the dynamic crosshair mode expects: four arms and a centre dot on one square sheet.
 *
 * <p>The shipped sheet is 256 by 256 with the crosshair centred, and every cell below is expressed in that sheet's pixels.
 * The renderer blits one cell per arm, at its own position, which is what lets the arms open and close independently while the
 * centre dot stays where it is. Packs that override {@code dynamic_crosshair_texture} author their texture to this same
 * layout; {@code static_image} mode is the mode for an arbitrary single image.</p>
 *
 * <p>The class is pure geometry: no Minecraft types, so the layout is testable and the renderer only has to turn a cell into
 * UV coordinates.</p>
 */
public final class DynamicCrosshairAtlas {

    /** The edge length of the shipped sheet, in texture pixels. */
    public static final int SIZE = 256;

    /** One region of the sheet, in texture pixels. */
    public enum Region {
        /** The upper arm. */
        TOP,
        /** The lower arm. */
        BOTTOM,
        /** The left arm. */
        LEFT,
        /** The right arm. */
        RIGHT,
        /** The centre dot. */
        DOT
    }

    /**
     * One cell of the sheet, in texture pixels.
     *
     * @param x0 the left edge
     * @param y0 the top edge
     * @param x1 the right edge, exclusive
     * @param y1 the bottom edge, exclusive
     */
    public record Cell(int x0, int y0, int x1, int y1) {

        public Cell {
            if (x0 < 0 || y0 < 0 || x1 > SIZE || y1 > SIZE || x1 <= x0 || y1 <= y0) {
                throw new IllegalArgumentException("A crosshair cell must lie inside the " + SIZE + " pixel sheet");
            }
        }

        /** @return the width, in texture pixels */
        public int width() {
            return x1 - x0;
        }

        /** @return the height, in texture pixels */
        public int height() {
            return y1 - y0;
        }

        /** @return the left texture coordinate, in {@code 0..1} */
        public float u0() {
            return (float) x0 / SIZE;
        }

        /** @return the right texture coordinate, in {@code 0..1} */
        public float u1() {
            return (float) x1 / SIZE;
        }

        /** @return the top texture coordinate, in {@code 0..1} */
        public float v0() {
            return (float) y0 / SIZE;
        }

        /** @return the bottom texture coordinate, in {@code 0..1} */
        public float v1() {
            return (float) y1 / SIZE;
        }
    }

    private static final Cell TOP = new Cell(112, 32, 144, 96);
    private static final Cell BOTTOM = new Cell(112, 160, 144, 224);
    private static final Cell LEFT = new Cell(32, 112, 96, 144);
    private static final Cell RIGHT = new Cell(160, 112, 224, 144);
    private static final Cell DOT = new Cell(112, 112, 144, 144);

    private DynamicCrosshairAtlas() {
    }

    /**
     * @param region the region to look up
     * @return the cell that holds it
     */
    public static Cell cell(Region region) {
        return switch (region) {
            case TOP -> TOP;
            case BOTTOM -> BOTTOM;
            case LEFT -> LEFT;
            case RIGHT -> RIGHT;
            case DOT -> DOT;
        };
    }
}
