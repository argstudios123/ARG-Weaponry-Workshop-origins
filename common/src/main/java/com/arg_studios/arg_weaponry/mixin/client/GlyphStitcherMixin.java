package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.hud.HudFontRasterization;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudHdFonts;
import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.font.GlyphInfo;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphStitcher;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Enforces the HD font atlas budget.
 *
 * <p>Minecraft's stitcher creates a fresh 256x256 page whenever a glyph does not fit the existing ones. For an HD variant that
 * could grow without bound, so an oversized glyph or a page-limit hit is refused here. {@code FontSet} then substitutes its
 * missing glyph instead of allocating another texture; vanilla font stitchers are never touched.</p>
 */
@Mixin(GlyphStitcher.class)
public abstract class GlyphStitcherMixin {

    @Shadow
    @Final
    private Identifier texturePrefix;

    @Shadow
    @Final
    private List<FontTexture> textures;

    @Inject(method = "stitch", at = @At("HEAD"), cancellable = true)
    private void argWeaponry$limitHdAtlas(GlyphInfo info, GlyphBitmap bitmap,
                                          CallbackInfoReturnable<BakedSheetGlyph> cir) {
        if (!WeaponHudHdFonts.owns(texturePrefix)) {
            return;
        }
        if (bitmap.getPixelWidth() > HudFontRasterization.ATLAS_GLYPH_LIMIT
                || bitmap.getPixelHeight() > HudFontRasterization.ATLAS_GLYPH_LIMIT) {
            WeaponHudHdFonts.reportAtlasLimit(texturePrefix);
            cir.setReturnValue(null);
            return;
        }
        if (textures.size() >= WeaponHudHdFonts.maxAtlasPages()) {
            WeaponHudHdFonts.reportAtlasLimit(texturePrefix);
            cir.setReturnValue(null);
        }
    }
}
