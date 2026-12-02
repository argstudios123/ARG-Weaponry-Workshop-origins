package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

import java.util.function.Consumer;

/**
 * Which alpha-layer texture a HUD draws: the weapon's own override, or the HUD document's default.
 *
 * <h2>Priority</h2>
 * <ol>
 *   <li>the held weapon's {@code alpha_layer_texture}, when it declares a usable one;</li>
 *   <li>otherwise the {@code alpha_layer_texture} of the HUD document the weapon selected;</li>
 *   <li>otherwise nothing: the HUD draws its background and its elements without an overlay.</li>
 * </ol>
 *
 * <p>The background texture is never affected - it is always the HUD document's. A weapon overrides the decoration drawn on
 * top of its HUD, not the HUD itself, which is why this rule only ever answers the overlay question.</p>
 *
 * <h2>Why it is its own class</h2>
 * <p>It answers that question with nothing but the two documents, so a pack's priority can be asserted without a game, a
 * pack directory or a texture - which is also why {@link WeaponHudRenderer} delegates to it instead of inlining the choice.
 * A value that cannot be used is reported through the caller's consumer (once per value, in the renderer's log) and then
 * treated as absent, so a typo in one weapon can never take the overlay away from a HUD that has a perfectly good one.</p>
 */
final class WeaponHudOverlay {

    private WeaponHudOverlay() {
    }

    /**
     * @param config            the HUD document, may be {@code null}
     * @param definition        the held weapon's definition, may be {@code null}
     * @param onUnusableWeapon  receives one message when the weapon's value cannot be used as a texture identifier
     * @return the texture declaration to draw, or {@code null} when neither document provides one
     */
    static WeaponHudConfig.Texture alphaLayer(WeaponHudConfig config, WeaponDefinition definition,
                                              Consumer<String> onUnusableWeapon) {
        String authored = definition == null ? null : definition.alphaLayerTexture();
        if (authored != null && !authored.isBlank()) {
            ResourceId.Result parsed = ResourceId.tryParse(authored);
            if (parsed.isValid()) {
                return new WeaponHudConfig.Texture(parsed.id(), authored);
            }
            if (onUnusableWeapon != null) {
                onUnusableWeapon.accept("[ARG] The weapon HUD overlay '" + authored + "' is not a usable texture "
                        + "identifier (" + parsed.error() + "); the HUD's own alpha layer is drawn instead");
            }
        }
        return config == null ? null : config.alphaLayer();
    }
}
