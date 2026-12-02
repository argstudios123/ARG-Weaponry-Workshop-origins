package com.arg_studios.arg_weaponry.client.hud;

/**
 * Read access to the baked quad geometry of a glyph.
 *
 * <p>Implemented by {@code BakedSheetGlyph} through a mixin. The single-pass bold/italic renderer needs the same bounds and UVs
 * vanilla uses, without changing vanilla's own glyph rendering.</p>
 */
public interface WeaponHudGlyphGeometryAccess {

    /** @return the left edge of the glyph quad, relative to the glyph origin */
    float argWeaponry$left();

    /** @return the right edge of the glyph quad */
    float argWeaponry$right();

    /** @return the top edge of the glyph quad, relative to the baseline */
    float argWeaponry$up();

    /** @return the bottom edge of the glyph quad, relative to the baseline */
    float argWeaponry$down();

    /** @return the left texture coordinate */
    float argWeaponry$u0();

    /** @return the right texture coordinate */
    float argWeaponry$u1();

    /** @return the top texture coordinate */
    float argWeaponry$v0();

    /** @return the bottom texture coordinate */
    float argWeaponry$v1();
}
