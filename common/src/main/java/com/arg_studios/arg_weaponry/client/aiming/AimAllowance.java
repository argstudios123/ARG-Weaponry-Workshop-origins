package com.arg_studios.arg_weaponry.client.aiming;

import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;


public final class AimAllowance {

    private AimAllowance() {
    }

    /**
     * Backwards-compatible form for a caller that does not know about the Attachments screen; it is exactly the rule
     * the game had before the screen gained its own refusal.
     */
    public static AimBlockReason evaluate(boolean alive, boolean weaponHeld, boolean inputFocused,
                                          WeaponDefinition.Aiming aiming, boolean modelResolved,
                                          boolean hasAimingBone,
                                          boolean inspecting, boolean reloading, boolean equipping) {
        return evaluate(alive, weaponHeld, inputFocused, aiming, modelResolved, hasAimingBone, inspecting, reloading,
                equipping, false);
    }

    /**
     * The whole rule, including the Attachments screen's own refusal.
     *
     * <p>The screen is checked right after the weapon is, so the refusal names the screen instead of the generic "no
     * world input focus" every screen produces: the two agree today, because an open screen always releases the mouse,
     * and keeping the screen's rule first means a future change to the focus rule cannot let aim leak in through this
     * screen. No other screen is affected - when the Attachments screen is not the current screen the parameter is
     * {@code false} and every other reason is produced exactly as before.</p>
     *
     * @param attachmentScreenOpen whether the Attachments screen is the current screen
     * @return the reason aiming is refused, or {@link AimBlockReason#NONE}
     */
    public static AimBlockReason evaluate(boolean alive, boolean weaponHeld, boolean inputFocused,
                                          WeaponDefinition.Aiming aiming, boolean modelResolved,
                                          boolean hasAimingBone,
                                          boolean inspecting, boolean reloading, boolean equipping,
                                          boolean attachmentScreenOpen) {
        if (!alive) {
            return AimBlockReason.NOT_ALIVE;
        }
        if (!weaponHeld) {
            return AimBlockReason.NO_WEAPON;
        }
        if (attachmentScreenOpen) {
            return AimBlockReason.ATTACHMENT_SCREEN;
        }
        if (!inputFocused) {
            return AimBlockReason.NO_INPUT_FOCUS;
        }
        if (aiming == null || !aiming.enabled()) {
            return AimBlockReason.DISABLED;
        }
        if (!modelResolved) {
            return AimBlockReason.NO_MODEL;
        }
        if (!hasAimingBone) {
            return AimBlockReason.NO_AIMING_BONE;
        }
        if (inspecting) {
            return AimBlockReason.INSPECTING;
        }
        if (aiming.noAimingOnReload() && reloading) {
            return AimBlockReason.RELOADING;
        }
        if (equipping) {
            // [DrawHolster hook] Aiming is blocked for the whole draw/holster window, unconditionally: the weapon is not in
            // the player's hands yet (or is leaving them), so there is no sight to align.
            return AimBlockReason.EQUIPPING;
        }
        return AimBlockReason.NONE;
    }
}
