package com.arg_studios.arg_weaponry.client.hud;

import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The sampling mode each private HUD font variant asks for, so the client text pipeline can honour it.
 *
 * <p>Minecraft 26.3's GUI glyph render state chooses the sampler itself, rather than reading it from the font atlas. This
 * registry records a mode against a synthetic variant id only. The original shared font id is deliberately never accepted:
 * changing it would also change every menu, tooltip and other mod that uses that font. If a variant cannot be built, the HUD
 * falls back to the base font without registering any sampling override.</p>
 */
public final class WeaponHudFontFilters {

    /** The mode the most recent HUD style asked for, per private HUD font variant. */
    private static final Map<Identifier, FilterMode> MODES = new ConcurrentHashMap<>();

    private WeaponHudFontFilters() {
    }

    /**
     * Records the sampling one private HUD variant asks for.
     *
     * <p>Non-variant ids are ignored, so the original shared font resource can never be recoloured by the HUD editor.</p>
     *
     * @param font      the synthetic HUD variant id, may be {@code null}
     * @param filtering the configured mode, may be {@code null}
     */
    public static void remember(Identifier font, WeaponHudConfig.FontFiltering filtering) {
        if (font == null || filtering == null || !WeaponHudHdFonts.isVariant(font)) {
            return;
        }
        MODES.put(font, filtering == WeaponHudConfig.FontFiltering.LINEAR ? FilterMode.LINEAR : FilterMode.NEAREST);
    }

    /**
     * @param font the synthetic HUD variant id, may be {@code null}
     * @return the sampling the variant asked for, or {@code null} when it is not a variant or has not drawn yet
     */
    public static FilterMode mode(Identifier font) {
        return font == null || !WeaponHudHdFonts.isVariant(font) ? null : MODES.get(font);
    }

    /**
     * @param font the synthetic HUD variant id, may be {@code null}
     * @return whether the variant's glyph textures must be sampled bilinearly
     */
    public static boolean linear(Identifier font) {
        return mode(font) == FilterMode.LINEAR;
    }

    /** Forgets every variant's mode, used when the variants themselves are released. */
    public static void clear() {
        MODES.clear();
    }
}
