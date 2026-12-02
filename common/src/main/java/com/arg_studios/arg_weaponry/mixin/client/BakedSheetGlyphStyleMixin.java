package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.hud.HudFontRasterization;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudGlyphGeometryAccess;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudGlyphStyleAccess;
import com.arg_studios.arg_weaponry.client.hud.WeaponHudHdFonts;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Exposes a baked glyph's chat style, and renders bold/italic HUD font variants in one pass.
 *
 * <p>Minecraft 26.3 simulates bold by drawing every glyph twice at an offset and simulates italic by shifting both quad edges
 * sideways. For the private HUD font variants that looks like stacked glyphs and does not actually slant the text. This mixin
 * replaces only those variant glyphs with a single quad: bold expands the quad symmetrically, italic shears it about the
 * baseline. Vanilla text - including the default font, menus and other mods - keeps the original path untouched.</p>
 */
@Mixin(targets = "net.minecraft.client.gui.font.glyphs.BakedSheetGlyph$GlyphInstance")
public abstract class BakedSheetGlyphStyleMixin implements WeaponHudGlyphStyleAccess {

    @Shadow
    public abstract Style style();

    @Shadow
    public abstract BakedSheetGlyph glyph();

    @Shadow
    public abstract float x();

    @Shadow
    public abstract float y();

    @Shadow
    public abstract int color();

    @Shadow
    public abstract int shadowColor();

    @Shadow
    public abstract float shadowOffset();

    @Override
    public Style argWeaponry$style() {
        return style();
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void argWeaponry$renderVariantStyle(Matrix4fc pose, VertexConsumer buffer, int light, boolean flat,
                                                 CallbackInfo ci) {
        Style style = style();
        if (!(style.getFont() instanceof FontDescription.Resource resource)
                || !WeaponHudHdFonts.isVariant(resource.id())
                || (!style.isBold() && !style.isItalic())) {
            return;
        }
        BakedSheetGlyph glyph = glyph();
        if (!(glyph instanceof WeaponHudGlyphGeometryAccess geometry)) {
            return;
        }
        boolean bold = style.isBold();
        boolean italic = style.isItalic();
        float x = x();
        float y = y();
        float depth = 0.0F;
        int shadowColor = shadowColor();
        if (shadowColor != 0) {
            float offset = shadowOffset();
            draw(geometry, pose, buffer, light, bold, italic, x + offset, y + offset, 0.0F, shadowColor);
            depth = flat ? 0.0F : 0.03F;
        }
        draw(geometry, pose, buffer, light, bold, italic, x, y, depth, color());
        ci.cancel();
    }

    private static void draw(WeaponHudGlyphGeometryAccess geometry, Matrix4fc pose, VertexConsumer buffer, int light,
                             boolean bold, boolean italic, float x, float y, float z, int color) {
        HudFontRasterization.GlyphQuad quad = HudFontRasterization.glyphQuad(x, y,
                geometry.argWeaponry$left(), geometry.argWeaponry$right(), geometry.argWeaponry$up(),
                geometry.argWeaponry$down(), bold, italic);
        float u0 = geometry.argWeaponry$u0();
        float u1 = geometry.argWeaponry$u1();
        float v0 = geometry.argWeaponry$v0();
        float v1 = geometry.argWeaponry$v1();
        buffer.addVertex(pose, quad.topLeftX(), quad.topY(), z).setColor(color).setUv(u0, v0).setLight(light);
        buffer.addVertex(pose, quad.bottomLeftX(), quad.bottomY(), z).setColor(color).setUv(u0, v1)
                .setLight(light);
        buffer.addVertex(pose, quad.bottomRightX(), quad.bottomY(), z).setColor(color).setUv(u1, v1)
                .setLight(light);
        buffer.addVertex(pose, quad.topRightX(), quad.topY(), z).setColor(color).setUv(u1, v0).setLight(light);
    }
}

