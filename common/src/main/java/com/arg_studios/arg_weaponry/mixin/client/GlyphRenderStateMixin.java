package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudFontFilters;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudHdFonts;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudGlyphStyleAccess;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies a custom HUD font's configured sampling to the glyphs it draws.
 *
 * <p>Minecraft 26.3's glyph render state always binds a nearest, clamp-to-edge sampler. That is correct for the game's own
 * pixel font, but a custom font configured with {@code "filtering": "linear"} needs a bilinear sampler on the very texture the
 * glyphs live in. This injection replaces the sampler only for glyphs whose style names a font the HUD renderer registered as
 * linear; every other glyph - including all text in the game's own font - keeps the vanilla sampler untouched.</p>
 */
@Mixin(GlyphRenderState.class)
public abstract class GlyphRenderStateMixin {

    @Shadow
    public abstract TextRenderable renderable();

    @Inject(method = "textureSetup", at = @At("RETURN"), cancellable = true)
    private void argWeaponry$applyCustomFontFiltering(CallbackInfoReturnable<TextureSetup> cir) {
        TextRenderable renderable = renderable();
        if (!(renderable instanceof WeaponHudGlyphStyleAccess styled)) {
            return;
        }
        FontDescription font = styled.argWeaponry$style().getFont();
        if (!(font instanceof FontDescription.Resource resource) || !WeaponHudHdFonts.isVariant(resource.id())
                || !WeaponHudFontFilters.linear(resource.id())) {
            return;
        }
        cir.setReturnValue(TextureSetup.singleTextureWithLightmap(renderable.textureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
    }
}
