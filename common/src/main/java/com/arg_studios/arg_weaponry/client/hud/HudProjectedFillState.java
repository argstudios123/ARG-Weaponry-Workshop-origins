package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.client.display.editor.preview.GuiGraphicsExtractorAccess;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix4f;

/**
 * A rectangle submitted as a projected HUD quad.
 *
 * <p>Used for seven-segment digits and text borders when the HUD is in 2.5D/3D. The pipeline and vertex order are the same
 * as vanilla's GUI fill; only the four corners go through {@link HudRotationGeometry}, so a rotated HUD's rectangles follow the
 * same perspective as its text and textures.</p>
 */
final class HudProjectedFillState implements GuiElementRenderState {

    private final Matrix4f matrix;
    private final float x0;
    private final float y0;
    private final float x1;
    private final float y1;
    private final int color;
    private final ScreenRectangle scissor;
    private final ScreenRectangle bounds;

    private HudProjectedFillState(Matrix4f matrix, float x0, float y0, float x1, float y1, int color,
                                  ScreenRectangle scissor) {
        this.matrix = matrix;
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        this.color = color;
        this.scissor = scissor;
        this.bounds = bounds(matrix, x0, y0, x1, y1, scissor);
    }

    /**
     * Queues one projected fill.
     *
     * @return whether the fill had visible bounds and was queued
     */
    static boolean submit(GuiGraphicsExtractor graphics, Matrix4f matrix, float x0, float y0, float x1, float y1,
                          int color, ScreenRectangle scissor) {
        if (graphics == null || matrix == null || x1 <= x0 || y1 <= y0 || (color >>> 24) == 0
                || !(graphics instanceof GuiGraphicsExtractorAccess access)) {
            return false;
        }
        HudProjectedFillState state = new HudProjectedFillState(matrix, x0, y0, x1, y1, color, scissor);
        if (state.bounds == null || state.bounds.width() <= 0 || state.bounds.height() <= 0) {
            return false;
        }
        access.argWeaponry$guiRenderState().addGuiElement(state);
        return true;
    }

    private static ScreenRectangle bounds(Matrix4f matrix, float x0, float y0, float x1, float y1,
                                          ScreenRectangle scissor) {
        HudRotationGeometry.Quad quad = HudRotationGeometry.quad(matrix, x0, y0, x1 - x0, y1 - y0);
        int left = (int) Math.floor(quad.minX());
        int top = (int) Math.floor(quad.minY());
        int right = (int) Math.ceil(quad.maxX());
        int bottom = (int) Math.ceil(quad.maxY());
        if (right <= left || bottom <= top) {
            return null;
        }
        ScreenRectangle bounds = new ScreenRectangle(left, top, right - left, bottom - top);
        return scissor == null ? bounds : scissor.intersection(bounds);
    }

    @Override
    public void buildVertices(VertexConsumer buffer) {
        add(buffer, x0, y0);
        add(buffer, x0, y1);
        add(buffer, x1, y1);
        add(buffer, x1, y0);
    }

    private void add(VertexConsumer buffer, float x, float y) {
        HudRotationGeometry.Point point = HudRotationGeometry.project(matrix, x, y);
        buffer.addVertex(point.x(), point.y(), 0.0F).setColor(color);
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    @Override
    public ScreenRectangle scissorArea() {
        return scissor;
    }

    @Override
    public ScreenRectangle bounds() {
        return bounds;
    }
}
