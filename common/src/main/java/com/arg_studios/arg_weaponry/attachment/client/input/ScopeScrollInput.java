package com.arg_studios.arg_weaponry.attachment.client.input;

import com.arg_studios.arg_weaponry.attachment.client.aiming.ScopeZoomSelection;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.client.aiming.WeaponAiming;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * Scroll-wheel stepping between an optic's magnification levels.
 *
 * <p>Called from {@code EquipScrollMixin} before the draw/holster handler. While the player is actively aiming through
 * a scope whose {@code input_mode} is {@code scroll}, the event is consumed so vanilla cannot switch the hotbar; outside
 * that state the method returns {@code false} and every existing hotbar/draw-holster rule runs unchanged.</p>
 *
 * <p>The debounce is checked only after the aiming gates: a hip-fire scroll must not start the debounce window and eat
 * the player's next, intentional hotbar scroll. The timestamp is updated only when a step actually changes the
 * selection; a scroll clamped at either end is consumed but does not reset the window.</p>
 */
public final class ScopeScrollInput {

    /** Minimum time between accepted steps. */
    private static final long DEBOUNCE_MS = 100L;

    /** The time of the last accepted step, in milliseconds. */
    private static long lastStepMs;

    private ScopeScrollInput() {
    }

    /**
     * Handles one mouse-wheel notch.
     *
     * @param yOffset the vertical scroll delta vanilla reports; positive is scroll up
     * @return whether the scroll was consumed and vanilla must not switch the hotbar
     */
    public static boolean onScroll(double yOffset) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.player == null || minecraft.level == null) {
            return false;
        }
        if (minecraft.gui.screen() != null || !minecraft.mouseHandler.isMouseGrabbed()) {
            return false;
        }
        if (!minecraft.player.isAlive() || minecraft.player.isSpectator()) {
            return false;
        }
        if (!WeaponAiming.isActivelyAimingThroughScope()) {
            return false;
        }
        AimingFeature feature = WeaponAiming.activeScopeFeature();
        if (feature == null || !feature.usesScrollInput()) {
            return false;
        }

        long now = System.currentTimeMillis();
        if (now - lastStepMs < DEBOUNCE_MS) {
            return true;
        }

        // Positive yOffset is scroll up; the positive direction zooms in.
        int direction = (int) Math.signum(yOffset);
        if (direction == 0) {
            return true;
        }

        ScopeZoomSelection.CycleResult result = ScopeZoomSelection.step(minecraft.player, direction);
        if (result != null) {
            lastStepMs = now;
            ItemStack held = minecraft.player.getMainHandItem();
            WeaponAiming.onScopeStep(minecraft.player, held);
        }
        return true;
    }

    /** Forgets the debounce window; called when the world unloads. */
    public static void reset() {
        lastStepMs = 0L;
    }
}
