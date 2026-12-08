package com.arg_studios.arg_weaponry.attachment.client.gui;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets.Patch;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentGuiAssets.Slice;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Draws the attachment screen's textured surfaces.
 *
 * <p>A thin layer over {@code GuiGraphicsExtractor#blit}: it owns the nine-slice loop and turns a {@link Slice} into
 * normalised UVs, so the screen says "panel from here to there" and never repeats source coordinates. Nothing here touches
 * render state - every call is the vanilla GUI texture pipeline, which is what keeps the screen compatible with shader
 * packs that hook it.</p>
 *
 * <h2>Normalised UVs</h2>
 * <p>The blit this class uses takes {@code (u0, u1, v0, v1)} in the range 0-1 instead of texel coordinates, so the same
 * call works for a small item icon and a 256-pixel panel without any of them declaring their own size. The nine-slice
 * only has to convert its texel caps into that range once per patch.</p>
 */
public final class AttachmentGuiRenderer {

    /**
     * The opacity every piece of artwork is drawn at this frame, {@code 0}-{@code 1}.
     *
     * <p>It exists for the screen's open and close transition: the whole interface fades as one composition, so the factor
     * has to apply to the panels, the icons and the borders alike. It is set once per frame by the screen and never by a
     * widget, which is what keeps it a compositor effect rather than a per-panel style.</p>
     */
    private static float fade = 1.0F;

    /**
     * The opacity of the interface's <em>elements</em> this frame: cards, keycaps, icons, badges, rules and highlights.
     *
     * <p>Set once per frame from {@code attachments_ui.element_opacity}. It is kept apart from {@link #fade} - which is the
     * open/close transition and must affect everything - and from the per-surface opacity the panels pass, so a player can
     * quieten the furniture without fading the panels, the material behind them or a single glyph of text.</p>
     */
    private static float elementFade = 1.0F;

    private AttachmentGuiRenderer() {
    }

    /**
     * Sets the opacity of the interface's elements for this frame.
     *
     * @param opacity {@code 0} to draw the elements invisibly, {@code 1} for the authored artwork
     */
    public static void setElementFade(float opacity) {
        elementFade = Float.isFinite(opacity) ? Math.max(0.0F, Math.min(1.0F, opacity)) : 1.0F;
    }

    /** @return the opacity this frame's elements are drawn at. */
    public static float elementFade() {
        return elementFade;
    }

    /**
     * Sets the opacity every subsequent draw uses.
     *
     * @param opacity {@code 0} to draw nothing, {@code 1} for the authored artwork
     */
    public static void setFade(float opacity) {
        fade = Float.isFinite(opacity) ? Math.max(0.0F, Math.min(1.0F, opacity)) : 1.0F;
    }

    /** @return the opacity this frame's artwork is drawn at. */
    public static float fade() {
        return fade;
    }

    /**
     * @param opacity a further opacity for one surface, {@code 0}-{@code 1}
     * @return the ARGB tint that combines it with the frame's fade
     */
    public static int tint(float opacity) {
        float combined = Math.max(0.0F, Math.min(1.0F, opacity)) * fade;
        return (Math.round(combined * 255.0F) << 24) | 0x00FFFFFF;
    }

    /**
     * @param category a connector or category name
     * @return the icon to draw for it
     */
    public static Identifier icon(String category) {
        return AttachmentGuiTextures.iconFor(category);
    }

    /**
     * Draws a nine-sliced surface: corners at their authored proportions, edges and centre stretched.
     *
     * @param graphics the extractor of the frame
     * @param texture  the texture, whose frame matches {@code slice}
     * @param slice    the frame geometry of that texture
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     */
    public static void sliced(GuiGraphicsExtractor graphics, Identifier texture, Slice slice, int x, int y,
                              int width, int height) {
        sliced(graphics, texture, slice, x, y, width, height, 1.0F);
    }

    /**
     * Which edges of a nine-slice carry the sheet's frame.
     *
     * <p>Two adjoining surfaces must not both draw the boundary they share: that is what turns one hairline into a
     * double-width divider, and it is why a panel that merely sits inside another panel used to add a second line just
     * inside the first. The rule in this interface is that the outermost surface of a region owns the frame, and an inner
     * surface draws only the edges that actually separate it from a neighbour. The fill (the middle patches) is always
     * drawn, so a mask only ever removes lines, never the surface itself.</p>
     */
    public enum Edge {

        /** The left cap column. */
        LEFT,

        /** The top cap row. */
        TOP,

        /** The right cap column. */
        RIGHT,

        /** The bottom cap row. */
        BOTTOM;

        /** Every edge: the frame of a surface that owns its whole boundary. */
        public static final java.util.Set<Edge> ALL =
                java.util.EnumSet.allOf(Edge.class);

        /** No edge: a fill with no outline at all. */
        public static final java.util.Set<Edge> NONE =
                java.util.Collections.emptySet();

        /**
         * @param edges the edges that should carry an outline
         * @return the set, for use with {@link AttachmentGuiRenderer#sliced(GuiGraphicsExtractor, Identifier, Slice,
         *         int, int, int, int, float, java.util.Set)}
         */
        public static java.util.Set<Edge> of(Edge... edges) {
            java.util.Set<Edge> set = java.util.EnumSet.noneOf(Edge.class);
            java.util.Collections.addAll(set, edges);
            return set;
        }
    }

    /**
     * Draws a nine-sliced surface at a further opacity, on top of the frame's fade.
     *
     * <p>The interface's own surfaces - the panel, the header, the footer and the inner cards - take a share here, which is
     * what {@code attachments_ui.background_opacity} controls. Everything drawn on top of them (labels, icons, borders,
     * selection highlights) keeps its own opacity, so fading the surfaces never fades the content.</p>
     *
     * @param graphics the extractor of the frame
     * @param texture  the texture, whose frame matches {@code slice}
     * @param slice    the frame geometry of that texture
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     * @param opacity  how much of this surface reaches the screen, {@code 0}-{@code 1}
     */
    public static void sliced(GuiGraphicsExtractor graphics, Identifier texture, Slice slice, int x, int y,
                              int width, int height, float opacity) {
        sliced(graphics, texture, slice, x, y, width, height, opacity, Edge.ALL);
    }

    /**
     * Draws a nine-sliced surface with only the named edges outlined.
     *
     * <p>Cap patches that belong to an edge which is not named are skipped; the middle patches are always drawn, so the
     * surface's fill is never lost. This is the mechanism behind the interface's boundary ownership rule: the panel owns
     * its outer frame, the header owns only its lower divider, the configuration column owns only the separator between it
     * and the sidebar, and the details box owns only the line above it.</p>
     *
     * @param graphics the extractor of the frame
     * @param texture  the texture, whose frame matches {@code slice}
     * @param slice    the frame geometry of that texture
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     * @param opacity  how much of this surface reaches the screen, {@code 0}-{@code 1}
     * @param edges    the edges that carry the sheet's frame
     */
    public static void sliced(GuiGraphicsExtractor graphics, Identifier texture, Slice slice, int x, int y,
                              int width, int height, float opacity, java.util.Set<Edge> edges) {
        if (graphics == null || texture == null || slice == null || opacity <= 0.002F || fade <= 0.002F) {
            return;
        }
        java.util.Set<Edge> drawn = edges == null ? Edge.ALL : edges;
        int tint = tint(opacity);
        for (Patch patch : AttachmentGuiAssets.slices(x, y, width, height, slice)) {
            if (!edgeDrawn(patch, slice, drawn)) {
                continue;
            }
            // The tinted blit's argument order is (x, y, u, v, width, height, uWidth, vHeight, textureWidth,
            // textureHeight, color): the *source region* comes before the sheet size. Passing them the other way round
            // divides every UV by the source cap instead of the sheet size, which paints the sheet's frame texels across
            // the middle of the surface - the stray lines that used to cross every panel and card.
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, patch.x(), patch.y(), patch.u(), patch.v(),
                    patch.width(), patch.height(), patch.sourceWidth(), patch.sourceHeight(),
                    slice.textureWidth(), slice.textureHeight(), tint);
        }
    }

    /**
     * Draws one of the shared row states of the slot list and the attachment list.
     *
     * @param graphics the extractor of the frame
     * @param texture  {@code SLOT_NORMAL}, {@code SLOT_HOVER} or {@code SLOT_SELECTED}
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     */
    public static void row(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height) {
        sliced(graphics, texture, AttachmentGuiTextures.ROW_SLICE, x, y, width, height, elementFade);
    }

    /**
     * Draws the "equipped" pill.
     *
     * @param graphics the extractor of the frame
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     */
    public static void badge(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        sliced(graphics, AttachmentGuiTextures.BADGE, AttachmentGuiTextures.BADGE_SLICE, x, y, width, height,
                elementFade);
    }

    /**
     * Draws a keycap.
     *
     * @param graphics the extractor of the frame
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     */
    public static void keyChip(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        sliced(graphics, AttachmentGuiTextures.KEY_CHIP, AttachmentGuiTextures.KEY_CHIP_SLICE, x, y, width, height,
                elementFade);
    }

    /**
     * Draws a procedural footer keycap: a dark rounded rectangle with a thin violet border.
     *
     * <p>The weapon selector keeps {@link #keyChip}; only the attachment screen's hint bar uses this, so a hover or press
     * highlight cannot change any other control.</p>
     *
     * @param graphics the extractor of the frame
     * @param x        left edge
     * @param y        top edge
     * @param width    width; taller labels grow this, never the height
     * @param height   height, shared by every keycap on the bar
     * @param hovered  whether the pointer is on this hint
     * @param pressed  whether the bound key is held
     */
    public static void footerKeycap(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                                    boolean hovered, boolean pressed) {
        footerKeycap(graphics, x, y, width, height, hovered, pressed, true);
    }

    /**
     * Draws a footer keycap, dimmed when the action is unavailable.
     *
     * @param graphics the extractor of the frame
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     * @param hovered  whether the pointer is on this hint
     * @param pressed  whether the bound key or the mouse is held
     * @param enabled  whether the action can run
     */
    public static void footerKeycap(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                                    boolean hovered, boolean pressed, boolean enabled) {
        if (graphics == null || width <= 0 || height <= 0) {
            return;
        }
        int fill;
        int border;
        if (!enabled) {
            fill = 0x9912101C;
            border = 0x66584A70;
        } else if (pressed) {
            fill = 0xF2322850;
            border = 0xFFE6CBFF;
        } else if (hovered) {
            fill = 0xF2241C38;
            border = 0xFFE6CBFF;
        } else {
            fill = 0xE612101C;
            border = 0xE6B06CF0;
        }
        int radius = Math.max(2, Math.min(4, height / 4));
        roundedRect(graphics, x, y, width, height, radius, fill, border);
    }

    /**
     * Draws a square icon at a further opacity, on top of the frame's fade and element opacity.
     *
     * @param graphics the extractor of the frame
     * @param texture  the icon
     * @param x        left edge
     * @param y        top edge
     * @param size     the drawn edge length
     * @param opacity  {@code 0}-{@code 1}
     */
    public static void icon(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int size, float opacity) {
        if (graphics == null || texture == null || size <= 0) {
            return;
        }
        float previous = elementFade;
        elementFade = previous * Math.max(0.0F, Math.min(1.0F, opacity));
        stretch(graphics, texture, x, y, size, size);
        elementFade = previous;
    }

    /**
     * Fills a rounded rectangle and strokes a one-pixel border, with the frame's fade and element opacity applied.
     *
     * @param graphics the extractor of the frame
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     * @param radius   corner radius in pixels
     * @param fill     interior ARGB
     * @param border   stroke ARGB
     */
    public static void roundedRect(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius,
                                   int fill, int border) {
        if (graphics == null || width <= 0 || height <= 0) {
            return;
        }
        int r = Math.max(1, Math.min(radius, Math.min(width, height) / 2));
        int right = x + width;
        int bottom = y + height;
        fillRaw(graphics, x + r, y, right - r, bottom, fill);
        fillRaw(graphics, x, y + r, right, bottom - r, fill);
        fillRaw(graphics, x + 1, y + 1, x + r, y + r, fill);
        fillRaw(graphics, right - r, y + 1, right - 1, y + r, fill);
        fillRaw(graphics, x + 1, bottom - r, x + r, bottom - 1, fill);
        fillRaw(graphics, right - r, bottom - r, right - 1, bottom - 1, fill);
        fillRaw(graphics, x + r, y, right - r, y + 1, border);
        fillRaw(graphics, x + r, bottom - 1, right - r, bottom, border);
        fillRaw(graphics, x, y + r, x + 1, bottom - r, border);
        fillRaw(graphics, right - 1, y + r, right, bottom - r, border);
        fillRaw(graphics, x + 1, y + 1, x + 2, y + 2, border);
        fillRaw(graphics, right - 2, y + 1, right - 1, y + 2, border);
        fillRaw(graphics, x + 1, bottom - 2, x + 2, bottom - 1, border);
        fillRaw(graphics, right - 2, bottom - 2, right - 1, bottom - 1, border);
    }

    private static void fillRaw(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int argb) {
        if (x1 <= x0 || y1 <= y0 || fade <= 0.002F) {
            return;
        }
        int alpha = Math.round(((argb >>> 24) & 0xFF) * fade * elementFade);
        graphics.fill(x0, y0, x1, y1, (Math.max(0, Math.min(255, alpha)) << 24) | (argb & 0x00FFFFFF));
    }


    /**
     * Draws a whole texture stretched over a rectangle: used for the artwork that survives any stretch (the wordmark,
     * the diagonal marks, the accent bar, the preview frame and every icon).
     *
     * @param graphics the extractor of the frame
     * @param texture  the texture
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     */
    public static void stretch(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width,
                               int height) {
        whole(graphics, texture, x, y, width, height, false);
    }

    /**
     * Draws one square icon at the requested edge length.
     *
     * @param graphics the extractor of the frame
     * @param texture  the icon, from {@link #icon(String)} or the attachment's own icon
     * @param x        left edge
     * @param y        top edge
     * @param size     the drawn edge length in pixels
     */
    public static void icon(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int size) {
        stretch(graphics, texture, x, y, size, size);
    }


    /**
     * Draws a square icon mirrored horizontally: the same sheet serves the right-pointing chevron and the left-pointing
     * one, so the two arrows can never drift apart.
     *
     * @param graphics the extractor of the frame
     * @param texture  the icon
     * @param x        left edge
     * @param y        top edge
     * @param size     the drawn edge length in pixels
     */
    public static void mirroredIcon(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int size) {
        if (graphics == null || texture == null || size <= 0) {
            return;
        }
        // Mirroring through the pose keeps a single whole-texture blit (and one tint) for both arrows, so the pair can never
        // drift apart or fade differently.
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + size, y);
        graphics.pose().scale(-1.0F, 1.0F);
        whole(graphics, texture, 0, 0, size, size, false);
        graphics.pose().popMatrix();
    }

    /**
     * Draws the purple underline of the header title.
     *
     * @param graphics the extractor of the frame
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height, one or two pixels
     */
    public static void accent(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        stretch(graphics, AttachmentGuiTextures.ACCENT, x, y, width, height);
    }

    /**
     * Draws a hairline that fades out at both ends.
     *
     * @param graphics the extractor of the frame
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     */
    public static void divider(GuiGraphicsExtractor graphics, int x, int y, int width) {
        stretch(graphics, AttachmentGuiTextures.DIVIDER, x, y, width, 1);
    }

    /**
     * Draws the preview frame around the selected attachment's model.
     *
     * @param graphics the extractor of the frame
     * @param x        left edge
     * @param y        top edge
     * @param size     the frame's edge length
     */
    public static void previewFrame(GuiGraphicsExtractor graphics, int x, int y, int size) {
        stretch(graphics, AttachmentGuiTextures.PREVIEW_FRAME, x, y, size, size);
    }

    /**
     * Repeats the backdrop tile inside a rectangle at a configurable opacity.
     *
     * <h4>Why the scissor is converted here</h4>
     * <p>The screen draws its whole interface under a pose scale, but {@code enableScissor} takes GUI pixels and applies
     * the game's own GUI scale to them - it does not follow the pose. The clip therefore needs the caller's scale applied
     * by hand; passing the virtual coordinates straight through would clip at the wrong place and let the last row of
     * tiles spill over the panel edge.</p>
     *
     * <h4>Why the colour is per draw</h4>
     * <p>This renderer has no global shader colour: a blit carries its own ARGB tint. The opacity is therefore attached to
     * the tiles alone, so a slider drag can never fade the labels drawn afterwards.</p>
     *
     * @param graphics the extractor of the frame
     * @param texture  the tile, drawn at its authored size
     * @param x        left edge, in the screen's virtual pixels
     * @param y        top edge, in the screen's virtual pixels
     * @param width    width, in virtual pixels
     * @param height   height, in virtual pixels
     * @param tile     the tile's edge length, in virtual pixels
     * @param scale    the pose scale the interface is being drawn with
     * @param opacity  how much of the tile reaches the screen, {@code 0}-{@code 1}
     */
    public static void tiled(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height,
                             int tile, float scale, float opacity) {
        tiled(graphics, texture, x, y, width, height, tile, scale, opacity, x, y);
    }

    /**
     * Repeats the backdrop tile inside a rectangle on a shared grid.
     *
     * <p>The tile origin is passed separately from the rectangle so several rectangles can share one grid: the body and the
     * control bar are two surfaces with a gap between them, and repeating each from its own corner would make the pattern
     * restart at the gap - a visible discontinuity in an otherwise continuous material. With one origin both rectangles are
     * cut out of the same field.</p>
     *
     * <p>The first tile is placed at or before the rectangle's edge and the loop overshoots by one tile, so the pattern
     * reaches the edge exactly and the scissor (which is converted into window pixels here, because {@code enableScissor}
     * does not follow the pose) trims the overhang. Every tile is drawn at the tile's authored size, so the material is never
     * stretched and never resampled at a fractional scale.</p>
     *
     * @param graphics the extractor of the frame
     * @param texture  the tile, drawn at its authored size
     * @param x        left edge, in the screen's virtual pixels
     * @param y        top edge, in the screen's virtual pixels
     * @param width    width, in virtual pixels
     * @param height   height, in virtual pixels
     * @param tile     the tile's edge length, in virtual pixels
     * @param scale    the pose scale the interface is being drawn with
     * @param opacity  how much of the tile reaches the screen, {@code 0}-{@code 1}
     * @param originX  the grid's origin x, in virtual pixels
     * @param originY  the grid's origin y, in virtual pixels
     */
    public static void tiled(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height,
                             int tile, float scale, float opacity, int originX, int originY) {
        if (graphics == null || texture == null || width <= 0 || height <= 0 || tile <= 0 || opacity <= 0.002F) {
            return;
        }
        // The backdrop material answers to texture opacity alone: element opacity is about the controls, and letting it
        // fade the material as well would make two sliders fight over the same pixels.
        int tint = tint(opacity);
        int right = x + width;
        int bottom = y + height;
        int startX = x - Math.floorMod(x - originX, tile);
        int startY = y - Math.floorMod(y - originY, tile);
        graphics.enableScissor(Math.round(x * scale), Math.round(y * scale), Math.round(right * scale),
                Math.round(bottom * scale));
        for (int py = startY; py < bottom; py += tile) {
            for (int px = startX; px < right; px += tile) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, texture, px, py, 0.0F, 0.0F, tile, tile, tile, tile,
                        tile, tile, tint);
            }
        }
        graphics.disableScissor();
    }

    /**
     * @param patch a nine-slice patch
     * @param slice the slice it was cut from
     * @param edges the edges that may be drawn
     * @return whether the patch is a middle patch, or belongs to an edge that is being drawn
     */
    private static boolean edgeDrawn(Patch patch, Slice slice, java.util.Set<Edge> edges) {
        int capX = Math.min(slice.sourceCapX(), slice.textureWidth() / 2);
        int capY = Math.min(slice.sourceCapY(), slice.textureHeight() / 2);
        // A patch's source origin identifies its column and row exactly: the caps sit at the sheet's extremes.
        if (patch.sourceWidth() > 0 && patch.u() <= 0 && capX > 0 && !edges.contains(Edge.LEFT)) {
            return false;
        }
        if (patch.v() <= 0 && capY > 0 && !edges.contains(Edge.TOP)) {
            return false;
        }
        if (capX > 0 && patch.u() + patch.sourceWidth() >= slice.textureWidth()
                && !edges.contains(Edge.RIGHT)) {
            return false;
        }
        if (capY > 0 && patch.v() + patch.sourceHeight() >= slice.textureHeight()
                && !edges.contains(Edge.BOTTOM)) {
            return false;
        }
        return true;
    }

    /**
     * Draws one whole texture over a rectangle, at the frame's fade.
     *
     * <p>The tinted blit the extractor offers takes its UVs in texels of a declared sheet size. Declaring a one-texel sheet
     * makes those coordinates {@code 0}-{@code 1}, which is exactly what a whole-texture draw needs and keeps this helper
     * free of any knowledge of the sheet's real dimensions.</p>
     *
     * @param graphics the extractor of the frame
     * @param texture  the texture
     * @param x        left edge
     * @param y        top edge
     * @param width    width
     * @param height   height
     * @param unused   reserved, so the signature can grow without touching every call site
     */
    private static void whole(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height,
                              boolean unused) {
        if (graphics == null || texture == null || width <= 0 || height <= 0 || fade <= 0.002F) {
            return;
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, width, height, 1, 1, 1, 1,
                tint(elementFade));
    }
}
