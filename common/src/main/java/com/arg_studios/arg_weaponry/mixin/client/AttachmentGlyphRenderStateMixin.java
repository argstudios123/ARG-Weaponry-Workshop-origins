package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.attachment.client.gui.font.AttachmentFonts;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Draws the attachment interface's bundled TrueType face with linear sampling.
 *
 * <p>Minecraft 26.3 always binds a nearest, clamp-to-edge sampler for glyphs. That is correct for the game's pixel font,
 * and it is what made ARG Sans look like a 10-pixel bitmap that had been scaled up: the face is rasterized with
 * oversampling, then nearest-neighbour sampling throws that extra detail away. This injection switches only the
 * attachment atlas to bilinear filtering. Vanilla text, menus and the HUD keep the original sampler.</p>
 */
@Mixin(GlyphRenderState.class)
public abstract class AttachmentGlyphRenderStateMixin {

    @Shadow
    public abstract TextRenderable renderable();

    @Inject(method = "textureSetup", at = @At("RETURN"), cancellable = true)
    private void argWeaponry$linearAttachmentFont(CallbackInfoReturnable<TextureSetup> cir) {
        TextRenderable renderable = renderable();
        if (renderable == null) {
            return;
        }
        GpuTextureView view = renderable.textureView();
        if (!AttachmentFonts.ownsTexture(view)) {
            return;
        }
        cir.setReturnValue(TextureSetup.singleTextureWithLightmap(view,
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
    }
}
