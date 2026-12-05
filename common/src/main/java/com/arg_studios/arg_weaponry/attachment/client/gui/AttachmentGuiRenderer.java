package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets.Patch;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Draws the attachment screen's textured surfaces.
 *
 * <p>A thin layer over {@code GuiGraphicsExtractor#blit}: it owns the nine-slice loop and the texture sizes, so the screen
 * says "panel from here to there" and never repeats source coordinates. Nothing here touches render state - every call is the
 * vanilla {@code GUI_TEXTURED} pipeline, which is what keeps the GUI compatible with shader packs that hook it.</p>
 */
public final class AttachmentGuiRenderer {

    /** The panel texture's source size, matching {@code panel.png}. */
    public static final int PANEL_TEXTURE = 48;

    /** The header texture's source size, matching {@code header.png}. */
    public static final int HEADER_TEXTURE = 24;

    /** The row texture's source width, matching the {@code row_*.png} files. */
    public static final int ROW_TEXTURE_WIDTH = 24;

    /** The row texture's source height, matching the {@code row_*.png} files. */
    public static final int ROW_TEXTURE_HEIGHT = 16;

    /** The accent texture's source size, matching {@code accent.png}. */
    public static final int ACCENT_TEXTURE = 8;

    /** The icon texture size, matching every file in {@code icons/}. */
    public static final int ICON_TEXTURE = 16;

    private AttachmentGuiRenderer() {
    }

    /**
     * @param category a connector or category name
     * @return the icon to draw for it
     */
    public static Identifier icon(String category) {
        return AttachmentGuiTextures.iconFor(category);
    }

    /**
     * Draws a texturable panel from its nine slices.
     *
     * @param graphics the extractor of the frame
     * @param texture  the texture, whose border matches {@code border}
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     * @param border   the texture's border in pixels
     * @param textureSize the texture's square source size
     */
    public static void panel(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height,
                             int border, int textureSize) {
        if (graphics == null || texture == null) {
            return;
        }
        for (Patch patch : AttachmentGuiAssets.slices(x, y, width, height, border, textureSize)) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, patch.x(), patch.y(), patch.u(), patch.v(),
                    patch.width(), patch.height(), patch.sourceWidth(), patch.sourceHeight(), textureSize, textureSize);
        }
    }

    /**
     * Draws a row surface from its nine slices.
     *
     * @param graphics the extractor of the frame
     * @param texture  one of the {@code row_*} textures
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     */
    public static void row(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height) {
        if (graphics == null || texture == null) {
            return;
        }
        for (Patch patch : AttachmentGuiAssets.slices(x, y, width, height, AttachmentGuiTextures.ROW_BORDER_X,
                AttachmentGuiTextures.ROW_BORDER_Y, ROW_TEXTURE_WIDTH, ROW_TEXTURE_HEIGHT)) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, patch.x(), patch.y(), patch.u(), patch.v(),
                    patch.width(), patch.height(), patch.sourceWidth(), patch.sourceHeight(), ROW_TEXTURE_WIDTH,
                    ROW_TEXTURE_HEIGHT);
        }
    }

    /**
     * Draws one icon at its authored 16x16 size.
     *
     * @param graphics the extractor of the frame
     * @param icon     the icon, from {@link #icon(String)}
     * @param x        left edge
     * @param y        top edge
     * @param size     the drawn edge length in pixels
     */
    public static void icon(GuiGraphicsExtractor graphics, Identifier icon, int x, int y, int size) {
        if (graphics == null || icon == null || size <= 0) {
            return;
        }
        // Destination size and source size are independent: passing the drawn size as the source width would crop the icon
        // to its top-left corner instead of scaling it.
        graphics.blit(RenderPipelines.GUI_TEXTURED, icon, x, y, 0.0F, 0.0F, size, size, ICON_TEXTURE, ICON_TEXTURE,
                ICON_TEXTURE, ICON_TEXTURE);
    }

    /**
     * Draws the purple accent stripe.
     *
     * @param graphics the extractor of the frame
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     */
    public static void accent(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        if (graphics == null || width <= 0 || height <= 0) {
            return;
        }
        // The stripe is authored once and stretched: the source stays the full 8x8 texture, the destination is the line.
        graphics.blit(RenderPipelines.GUI_TEXTURED, AttachmentGuiTextures.ACCENT, x, y, 0.0F, 0.0F, width, height,
                ACCENT_TEXTURE, ACCENT_TEXTURE, ACCENT_TEXTURE, ACCENT_TEXTURE);
    }
}
