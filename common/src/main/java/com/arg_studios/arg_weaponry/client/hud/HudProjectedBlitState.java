package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.client.display.editor.preview.GuiGraphicsExtractorAccess;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

/**
 * A textured rectangle submitted as a projected HUD quad.
 *
 * <p>The background and alpha overlay are the only large HUD textures. A GPU cannot perspective-correct a quad whose vertices
 * have already been divided through a custom projection, because the GUI vertex format carries no projective coordinate. The
 * rectangle is therefore tessellated into a small grid before projection; each cell keeps linear UV interpolation nearly
 * perspective-correct, while 2D (or unrotated) content stays a single quad.</p>
 */
final class HudProjectedBlitState implements GuiElementRenderState {

    private static final int MAX_DIVISIONS = 48;

    private final RenderPipeline pipeline;
    private final TextureSetup textureSetup;
    private final Matrix4f matrix;
    private final float x0;
    private final float y0;
    private final float x1;
    private final float y1;
    private final float u0;
    private final float u1;
    private final float v0;
    private final float v1;
    private final int color;
    private final int divisions;
    private final ScreenRectangle scissor;
    private final ScreenRectangle bounds;

    private HudProjectedBlitState(RenderPipeline pipeline, TextureSetup textureSetup, Matrix4f matrix, float x0,
                                   float y0, float x1, float y1, float u0, float u1, float v0, float v1, int color,
                                   int divisions, ScreenRectangle scissor) {
        this.pipeline = pipeline;
        this.textureSetup = textureSetup;
        this.matrix = matrix;
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        this.u0 = u0;
        this.u1 = u1;
        this.v0 = v0;
        this.v1 = v1;
        this.color = color;
        this.divisions = divisions;
        this.scissor = scissor;
        this.bounds = bounds(matrix, x0, y0, x1, y1, scissor);
    }

    /**
     * Queues a projected texture.
     *
     * @param perspective whether the matrix contains perspective; affine 2D blits stay one quad
     * @return whether the texture had visible bounds and was queued
     */
    static boolean submit(GuiGraphicsExtractor graphics, Matrix4f matrix, Identifier texture, float x0, float y0,
                          float x1, float y1, float u0, float u1, float v0, float v1, int color,
                          boolean perspective, ScreenRectangle scissor) {
        if (graphics == null || matrix == null || texture == null || x1 <= x0 || y1 <= y0
                || (color >>> 24) == 0 || !(graphics instanceof GuiGraphicsExtractorAccess access)) {
            return false;
        }
        AbstractTexture abstractTexture = Minecraft.getInstance().getTextureManager().getTexture(texture);
        if (abstractTexture == null || abstractTexture.getTextureView() == null) {
            return false;
        }
        HudRotationGeometry.Quad projected = HudRotationGeometry.quad(matrix, x0, y0, x1 - x0, y1 - y0);
        int divisions = perspective
                ? Math.max(1, Math.min(MAX_DIVISIONS, (int) Math.ceil(Math.max(projected.width(),
                        projected.height()) / 18.0F)))
                : 1;
        HudProjectedBlitState state = new HudProjectedBlitState(RenderPipelines.GUI_TEXTURED,
                TextureSetup.singleTexture(abstractTexture.getTextureView(), abstractTexture.getSampler()), matrix,
                x0, y0, x1, y1, u0, u1, v0, v1, color, divisions, scissor);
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
        for (int row = 0; row < divisions; row++) {
            float va = (float) row / divisions;
            float vb = (float) (row + 1) / divisions;
            float ya = y0 + (y1 - y0) * va;
            float yb = y0 + (y1 - y0) * vb;
            float vva = v0 + (v1 - v0) * va;
            float vvb = v0 + (v1 - v0) * vb;
            for (int column = 0; column < divisions; column++) {
                float ua = (float) column / divisions;
                float ub = (float) (column + 1) / divisions;
                float xa = x0 + (x1 - x0) * ua;
                float xb = x0 + (x1 - x0) * ub;
                float uua = u0 + (u1 - u0) * ua;
                float uub = u0 + (u1 - u0) * ub;
                add(buffer, xa, ya, uua, vva);
                add(buffer, xa, yb, uua, vvb);
                add(buffer, xb, yb, uub, vvb);
                add(buffer, xb, ya, uub, vva);
            }
        }
    }

    private void add(VertexConsumer buffer, float x, float y, float u, float v) {
        HudRotationGeometry.Point point = HudRotationGeometry.project(matrix, x, y);
        buffer.addVertex(point.x(), point.y(), 0.0F).setUv(u, v).setColor(color);
    }

    @Override
    public RenderPipeline pipeline() {
        return pipeline;
    }

    @Override
    public TextureSetup textureSetup() {
        return textureSetup;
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
