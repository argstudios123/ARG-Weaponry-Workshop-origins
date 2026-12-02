package com.arg_studios.arg_weaponry.client.hud;

import net.minecraft.network.chat.Style;

/**
 * Read access to the chat style a baked glyph instance was prepared with.
 *
 * <p>Implemented by {@code BakedSheetGlyph$GlyphInstance} through a mixin. The style carries the {@code FontDescription} the HUD
 * renderer applied, which is how the glyph render state knows whether a glyph belongs to a custom font configured for linear
 * sampling.</p>
 */
public interface WeaponHudGlyphStyleAccess {

    /** @return the style, including the font, the glyph is drawn with */
    Style argWeaponry$style();
}
