package com.arg_studios.arg_weaponry.attachment.client.input;

import com.arg_studios.arg_weaponry.attachment.client.aiming.ScopeZoomSelection;
import com.arg_studios.arg_weaponry.client.aiming.WeaponAiming;
import com.arg_studios.arg_weaponry.client.input.WeaponKeyCategory;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * The scope zoom-cycle keybinding.
 *
 * <p>Default key: <strong>Z</strong>. It is the one letter mnemonic that neither vanilla nor this mod binds: vanilla uses
 * {@code WASD}, {@code space}, {@code shift}, {@code ctrl}, {@code 1-9}, {@code E}, {@code Q}, {@code F}, {@code T},
 * {@code /}, {@code Tab}, {@code Esc}, {@code L}, {@code P} and the {@code F1-F12} row, and ARG uses {@code R} (reload),
 * {@code B} (fire mode), {@code I} (inspect), {@code G} (attachment screen), {@code C} (a screen-only close key) and the
 * {@code Ctrl + Alt} developer shortcuts. Firing and aiming stay on the mouse buttons, so cycling zoom cannot collide with
 * them, with reloading, or with any in-screen control.</p>
 *
 * <p>Press, not hold: {@code consumeClick()} yields one value per discrete press, so holding Z cannot step through the
 * levels every tick - the same pattern as the reload, fire-mode and inspect bindings. The key is inert unless the main
 * hand holds a weapon whose installed optic declares an {@code Aiming} feature with more than one level, which is decided
 * by {@link ScopeZoomSelection#cycle}.</p>
 *
 * <p>Registered by both loaders in the mod's own key category and drained once per client tick next to the attachment
 * screen's own binding, so rebinding it in the vanilla Controls screen works without either loader knowing a key code.</p>
 */
public final class ScopeZoomKey {

    /** The default key: Z. */
    public static final int DEFAULT_KEY = InputConstants.KEY_Z;

    /** Translation key of the binding, resolved from the mod's own language file. */
    public static final String TRANSLATION_KEY = "key.arg_weaponry.scope_zoom";

    /** The binding itself; the loaders register this instance. */
    public static final KeyMapping KEY = new KeyMapping(TRANSLATION_KEY, DEFAULT_KEY, WeaponKeyCategory.CATEGORY);

    private ScopeZoomKey() {
    }

    /**
     * Turns queued presses of the zoom key into level changes.
     *
     * <p>Called once per client tick by both loaders' client entry points.</p>
     */
    public static void handleQueuedPresses() {
        while (KEY.consumeClick()) {
            cycleOnce(Minecraft.getInstance().player);
        }
    }

    /**
     * Advances the held weapon's magnification by one level, if it has an optic with more than one level.
     *
     * @param player the local player, may be {@code null}
     * @return the new selection, or {@code null} when the press changed nothing
     */
    public static ScopeZoomSelection.CycleResult cycleOnce(LocalPlayer player) {
        if (player == null) {
            return null;
        }
        ItemStack stack = player.getMainHandItem();
        ScopeZoomSelection.CycleResult result = ScopeZoomSelection.cycle(player, stack);
        if (result == null) {
            return null;
        }
        WeaponAiming.onScopeStep(player, stack);
        // The action bar is the project's existing weapon-feedback channel (the fire-mode key uses it too), so the chosen
        // magnification is visible without touching the HUD.
        player.sendOverlayMessage(Component.translatable("arg_weaponry.scope_zoom.changed", result.label())
                .withStyle(ChatFormatting.GRAY));
        return result;
    }
}
