package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.client.display.editor.preview.GuiGraphicsExtractorAccess;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import org.joml.Matrix4f;

/**
 * One glyph of HUD text, projected through the HUD transformation.
 *
 * <p>This mirrors vanilla's {@code GlyphRenderState} but adds a 4x4 model matrix and keeps the HUD's custom-font sampler
 * choice. It is used only for 2.5D/3D HUD content; 2D text stays on Minecraft's normal text pipeline. The glyph renderer
 * itself is unchanged, so bold/italic single-pass styling and HD variants keep working.</p>
 */
final class HudProjectedTextState implements GuiElementRenderState {

    private static final int LIGHT = 15728880;

    private final TextRenderable renderable;
    private final Matrix4f matrix;
    private final TextureSetup textureSetup;
    private final ScreenRectangle scissor;

    private HudProjectedTextState(TextRenderable renderable, Matrix4f matrix, TextureSetup textureSetup,
                                  ScreenRectangle scissor) {
        this.renderable = renderable;
        this.matrix = matrix;
        this.textureSetup = textureSetup;
        this.scissor = scissor;
    }

    /**
     * Prepares and queues every glyph of one text run.
     *
     * @param graphics  the extractor
     * @param font      the font; the custom variant travels in the component's style
     * @param component the styled text
     * @param x         the unscaled anchor x
     * @param y         the unscaled anchor y
     * @param color     the ARGB colour
     * @param matrix    the complete HUD projection matrix, including the caller's GUI pose
     * @param scissor   the clip rectangle, may be {@code null}
     */
    static void submit(GuiGraphicsExtractor graphics, Font font, Component component, float x, float y, int color,
                       Matrix4f matrix, ScreenRectangle scissor) {
        if (graphics == null || font == null || component == null || matrix == null || (color >>> 24) == 0
                || !(graphics instanceof GuiGraphicsExtractorAccess access)) {
            return;
        }
        Font.PreparedText prepared = font.prepareText(component.getVisualOrderText(), x, y, color, false, false, 0);
        prepared.visit(new Font.GlyphVisitor() {
            @Override
            public void acceptGlyph(TextRenderable.Styled glyph) {
                add(access, glyph, matrix, scissor);
            }

            @Override
            public void acceptEffect(TextRenderable effect) {
                add(access, effect, matrix, scissor);
            }

            @Override
            public void acceptRenderable(TextRenderable renderable) {
                add(access, renderable, matrix, scissor);
            }

        });
    }

    private static void add(GuiGraphicsExtractorAccess access, TextRenderable renderable, Matrix4f matrix,
                            ScreenRectangle scissor) {
        if (renderable == null) {
            return;
        }
        TextureSetup setup = TextureSetup.singleTextureWithLightmap(renderable.textureView(), sampler(renderable));
        access.argWeaponry$guiRenderState().addGlyphToCurrentLayer(
                new HudProjectedTextState(renderable, matrix, setup, scissor));
    }

    private static com.mojang.renderpearl.api.textures.GpuSampler sampler(TextRenderable renderable) {
        if (renderable instanceof WeaponHudGlyphStyleAccess styled) {
            FontDescription font = styled.argWeaponry$style().getFont();
            if (font instanceof FontDescription.Resource resource && WeaponHudHdFonts.isVariant(resource.id())
                    && WeaponHudFontFilters.linear(resource.id())) {
                return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            }
        }
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
    }

    @Override
    public void buildVertices(VertexConsumer buffer) {
        renderable.render(new Matrix4f(), new HudProjectingVertexConsumer(buffer, matrix), LIGHT, true);
    }

    @Override
    public RenderPipeline pipeline() {
        return renderable.guiPipeline();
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
        return null;
    }
}
