package com.arg_studios.arg_weaponry.mixin.client;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudGlyphGeometryAccess;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Exposes a baked glyph's quad bounds and UVs to the single-pass HUD bold/italic renderer.
 *
 * <p>Read-only: no vanilla glyph is modified here.</p>
 */
@Mixin(BakedSheetGlyph.class)
public abstract class BakedSheetGlyphGeometryMixin implements WeaponHudGlyphGeometryAccess {

    @Shadow
    @Final
    private float left;

    @Shadow
    @Final
    private float right;

    @Shadow
    @Final
    private float up;

    @Shadow
    @Final
    private float down;

    @Shadow
    @Final
    private float u0;

    @Shadow
    @Final
    private float u1;

    @Shadow
    @Final
    private float v0;

    @Shadow
    @Final
    private float v1;

    @Override
    public float argWeaponry$left() {
        return left;
    }

    @Override
    public float argWeaponry$right() {
        return right;
    }

    @Override
    public float argWeaponry$up() {
        return up;
    }

    @Override
    public float argWeaponry$down() {
        return down;
    }

    @Override
    public float argWeaponry$u0() {
        return u0;
    }

    @Override
    public float argWeaponry$u1() {
        return u1;
    }

    @Override
    public float argWeaponry$v0() {
        return v0;
    }

    @Override
    public float argWeaponry$v1() {
        return v1;
    }
}
