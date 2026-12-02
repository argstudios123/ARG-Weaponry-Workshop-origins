package com.arg_studios.arg_weaponry.client.hud.editor;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * The editor's own artwork: dark panels with purple accents, drawn as nine-slice pieces.
 *
 * <p>Every texture lives in the mod's namespace ({@code arg_weaponry:textures/gui/hud_editor/...}), not in a content pack's,
 * so a pack can never replace the editor's interface. The pieces are 128x128 nine-slices with an eight-pixel frame for large
 * panels and a six-pixel frame for controls, which keeps borders and bevels crisp at any size without ever stretching a
 * corner. The sheets ship {@code .png.mcmeta} metadata that disables texture blurring, so nearest-neighbour sampling keeps
 * the pixel art sharp at every GUI scale.</p>
 */
final class WeaponHudEditorTextures {

    /** Tiling backdrop. */
    static final Identifier BACKGROUND = id("background");

    /** Panel fill for the properties column. */
    static final Identifier PANEL = id("panel");

    /** Darker fill for the preview viewport. */
    static final Identifier PREVIEW = id("preview");

    /** Resting button. */
    static final Identifier BUTTON = id("button");

    /** Hovered or active button. */
    static final Identifier BUTTON_HOVER = id("button_hover");

    /** Disabled button. */
    static final Identifier BUTTON_DISABLED = id("button_disabled");

    /** Selection row in the elements list. */
    static final Identifier SLOT = id("slot");

    /** Selection row, selected. */
    static final Identifier SLOT_SELECTED = id("slot_selected");

    /** Purple accent strip used for headers and the anchor marker. */
    static final Identifier ACCENT = id("accent");

    /** Edge handle artwork: light purple double arrows, normal and hovered. */
    static final Identifier HANDLE_HEIGHT = id("handle_height");
    static final Identifier HANDLE_HEIGHT_HOVER = id("handle_height_hover");
    static final Identifier HANDLE_WIDTH = id("handle_width");
    static final Identifier HANDLE_WIDTH_HOVER = id("handle_width_hover");
    static final Identifier HANDLE_PADDING_X = id("handle_padding_x");
    static final Identifier HANDLE_PADDING_X_HOVER = id("handle_padding_x_hover");
    static final Identifier HANDLE_PADDING_Y = id("handle_padding_y");
    static final Identifier HANDLE_PADDING_Y_HOVER = id("handle_padding_y_hover");

    /** Corner handle artwork: one dedicated sheet per corner, drawn upright in that corner. */
    static final Identifier HANDLE_TOP_LEFT_CORNER = id("handle_top_left_corner");
    static final Identifier HANDLE_TOP_RIGHT_CORNER = id("handle_top_right_corner");
    static final Identifier HANDLE_BOTTOM_LEFT_CORNER = id("handle_bottom_left_corner");
    static final Identifier HANDLE_BOTTOM_RIGHT_CORNER = id("handle_bottom_right_corner");

    /** Every source sheet is 128x128. */
    private static final int TEXTURE_SIZE = 128;

    /** Frame thickness of the large surfaces (panels, viewport, backdrop) in the source artwork, in texels. */
    private static final int PANEL_SOURCE_BORDER = 8;

    /** Frame thickness of the controls (buttons, rows) in the source artwork, in texels. */
    private static final int CONTROL_SOURCE_BORDER = 6;

    /**
     * Rendered frame thickness of panels, in GUI pixels. This is deliberately independent of the source sheet: the art
     * may be 8 texels wide, but the nine-slice only reserves two screen pixels for it.
     */
    private static final int PANEL_DESTINATION_BORDER = 2;

    /** Rendered frame thickness of buttons and list rows, in GUI pixels: a single hairline. */
    private static final int CONTROL_DESTINATION_BORDER = 1;

    private WeaponHudEditorTextures() {
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("arg_weaponry", "textures/gui/hud_editor/" + name + ".png");
    }

    /**
     * Draws a bordered panel: the four corners kept square, the four edges stretched and the centre tiled.
     *
     * @param graphics the extractor
     * @param texture  one of this class's textures
     * @param x        the left edge
     * @param y        the top edge
     * @param width    the width, at least six pixels so the border fits
     * @param height   the height, at least six pixels so the border fits
     */
    static void panel(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        int destination = Math.min(destinationBorder(texture), Math.max(0, Math.min(width, height) / 2));
        if (destination <= 0) {
            // Too small for a frame: draw the surface without one rather than compressing the artwork into nothing.
            blit(graphics, texture, x, y, x + width, y + height, 0.0F, 1.0F, 0.0F, 1.0F);
            return;
        }
        pieces(graphics, texture, x, y, width, height, sourceBorder(texture), destination);
    }

    /**
     * @param texture one of this class's textures
     * @return how many texels of the source artwork the frame occupies, used for the UV insets
     */
    private static int sourceBorder(Identifier texture) {
        if (PANEL.equals(texture) || PREVIEW.equals(texture) || BACKGROUND.equals(texture)) {
            return PANEL_SOURCE_BORDER;
        }
        return CONTROL_SOURCE_BORDER;
    }

    /**
     * @param texture one of this class's textures
     * @return how many GUI pixels the rendered frame occupies; independent of the source resolution
     */
    private static int destinationBorder(Identifier texture) {
        if (PANEL.equals(texture) || PREVIEW.equals(texture) || BACKGROUND.equals(texture)) {
            return PANEL_DESTINATION_BORDER;
        }
        return CONTROL_DESTINATION_BORDER;
    }

    /**
     * @param graphics the extractor
     * @param texture  the texture to tile
     * @param x        the left edge
     * @param y        the top edge
     * @param width    the width
     * @param height   the height
     * @param tile     the tile size in GUI pixels, at least one
     */
    static void tiled(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height, int tile) {
        int step = Math.max(1, tile);
        int right = x + Math.max(0, width);
        int bottom = y + Math.max(0, height);
        for (int py = y; py < bottom; py += step) {
            for (int px = x; px < right; px += step) {
                blit(graphics, texture, px, py, Math.min(px + step, right), Math.min(py + step, bottom),
                        0.0F, 1.0F, 0.0F, 1.0F);
            }
        }
    }

    /**
     * Draws one texture stretched over a whole rectangle, without slicing it. Used for the accent strip, whose artwork is a
     * plain vertical gradient and therefore survives any stretch.
     *
     * @param graphics the extractor
     * @param texture  one of this class's textures
     * @param x        the left edge
     * @param y        the top edge
     * @param width    the width
     * @param height   the height
     */
    static void stretch(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height) {
        blit(graphics, texture, x, y, x + Math.max(0, width), y + Math.max(0, height), 0.0F, 1.0F, 0.0F, 1.0F);
    }

    /**
     * @param graphics          the extractor
     * @param texture           the texture
     * @param x                 the left edge
     * @param y                 the top edge
     * @param width             the width
     * @param height            the height
     * @param sourceBorder      the frame width inside the source sheet, in texels, used for the UV insets
     * @param destinationBorder the frame width on screen, in GUI pixels, used for the destination insets
     */
    private static void pieces(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height,
                               int sourceBorder, int destinationBorder) {
        if (sourceBorder <= 0 || destinationBorder <= 0) {
            blit(graphics, texture, x, y, x + width, y + height, 0.0F, 1.0F, 0.0F, 1.0F);
            return;
        }
        float u0 = 0.0F;
        float u1 = sourceBorder / (float) TEXTURE_SIZE;
        float u2 = 1.0F - sourceBorder / (float) TEXTURE_SIZE;
        float u3 = 1.0F;

        int left = x + destinationBorder;
        int right = x + width - destinationBorder;
        int top = y + destinationBorder;
        int bottom = y + height - destinationBorder;

        // Corners keep their pixels, edges stretch, the middle stretches too.
        blit(graphics, texture, x, y, left, top, u0, u1, u0, u1);
        blit(graphics, texture, right, y, x + width, top, u2, u3, u0, u1);
        blit(graphics, texture, x, bottom, left, y + height, u0, u1, u2, u3);
        blit(graphics, texture, right, bottom, x + width, y + height, u2, u3, u2, u3);
        blit(graphics, texture, left, y, right, top, u1, u2, u0, u1);
        blit(graphics, texture, left, bottom, right, y + height, u1, u2, u2, u3);
        blit(graphics, texture, x, top, left, bottom, u0, u1, u1, u2);
        blit(graphics, texture, right, top, x + width, bottom, u2, u3, u1, u2);
        blit(graphics, texture, left, top, right, bottom, u1, u2, u1, u2);
    }

    /**
     * The extractor takes the rectangle as edges and the UVs as {@code (u0, u1, v0, v1)}; this wrapper keeps every call site
     * above readable and skips empty pieces.
     */
    private static void blit(GuiGraphicsExtractor graphics, Identifier texture, int x0, int y0, int x1, int y1,
                             float u0, float u1, float v0, float v1) {
        if (x1 > x0 && y1 > y0) {
            graphics.blit(texture, x0, y0, x1, y1, u0, u1, v0, v1);
        }
    }
}
