package com.arg_studios.arg_weaponry.attachment.client;

import com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenVisuals;
import com.arg_studios.arg_weaponry.attachment.client.gui.screen.AttachmentScreen;
import com.arg_studios.arg_weaponry.attachment.client.input.AttachmentKeys;
import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentRenderer;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The attachment subsystem's client entry points.
 *
 * <p>Two calls from the existing client tick and one from the key handling: that is the whole surface. Everything else
 * in the subsystem is reached from the screen, the renderer or the animation adapter.</p>
 */
public final class AttachmentClient {

    private static String lastWeaponKey = "";

    private AttachmentClient() {
    }

    /**
     * Drains queued presses of the open key and opens the screen once per press.
     *
     * <p>Called once per client tick by both loaders, like every other ARG input. Nothing happens when the main hand
     * holds no ARG weapon: the screen has nothing to customize.</p>
     */
    public static void handleQueuedPresses() {
        while (AttachmentKeys.OPEN.consumeClick()) {
            openIfHoldingWeapon(Minecraft.getInstance());
        }
        // The zoom key lives in this subsystem too, so it is drained from the same once-per-tick hook. One press yields one
        // level change; holding the key cannot step through the levels every tick.
        com.arg_studios.arg_weaponry.attachment.client.input.ScopeZoomKey.handleQueuedPresses();
    }

    /**
     * Opens the customization screen for the weapon in the main hand.
     *
     * @param minecraft the client, may be {@code null}
     */
    public static void openIfHoldingWeapon(Minecraft minecraft) {
        if (minecraft == null || minecraft.player == null) {
            return;
        }
        ItemStack stack = minecraft.player.getMainHandItem();
        if (!(stack.getItem() instanceof WeaponItem item)) {
            return;
        }
        AttachmentScreenVisuals.open(item);
        // The screen's gait continues the phase the drawn weapon's own controller is at, so opening the screen while walking
        // does not restart the step and closing it does not step the weapon root.
        com.arg_studios.arg_weaponry.client.animation.VisualWeapon drawn =
                com.arg_studios.arg_weaponry.client.animation.VisualWeapons.instance()
                        .active(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (drawn != null) {
            AttachmentScreenVisuals.carryLocomotionFrom(drawn.animator().locomotionTimeline());
        }
        minecraft.gui.setScreen(new AttachmentScreen(item));
    }

    /**
     * Advances the screen's animation and drops it when the customized weapon is no longer held.
     *
     * @param minecraft    the client, may be {@code null}
     * @param deltaSeconds the elapsed time since the previous tick
     */
    public static void clientTick(Minecraft minecraft, double deltaSeconds) {
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        // The screen's gait and jump read the very same stabilised movement sample the gameplay controllers consume, so both
        // hands can never disagree about the player's speed, phase or airborne state.
        AttachmentScreenVisuals.clientTick(deltaSeconds,
                com.arg_studios.arg_weaponry.client.animation.PlayerLocomotion.sample(player, deltaSeconds, false));
        if (player == null) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        String key = stack.getItem() instanceof WeaponItem item ? AttachmentRenderer.weaponKey(item) : "";
        if (!key.equals(lastWeaponKey)) {
            // A different weapon is held: the screen's pose and any preview belong to the previous one.
            lastWeaponKey = key;
            AttachmentScreenVisuals.reset();
            com.arg_studios.arg_weaponry.attachment.client.AttachmentPreview.clear();
        }
    }

    /** Drops every client-side attachment object; called when the world unloads or the player changes. */
    public static void reset() {
        lastWeaponKey = "";
        AttachmentScreenVisuals.reset();
        AttachmentScreenVisuals.invalidate();
        com.arg_studios.arg_weaponry.attachment.client.AttachmentPreview.clear();
        com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenSession.reset();
        com.arg_studios.arg_weaponry.attachment.client.aiming.ScopeZoomSelection.reset();
        com.arg_studios.arg_weaponry.attachment.client.input.AttachmentMovement.releaseAll();
        AttachmentRenderer.invalidate();
    }
}
