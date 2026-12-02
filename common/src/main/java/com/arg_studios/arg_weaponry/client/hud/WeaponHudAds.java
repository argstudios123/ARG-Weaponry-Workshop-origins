package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.client.hud.WeaponHudConfig.AdsVisibility;

/**
 * One notification's ADS visibility: a {@code 0..1} amount that follows the player's accepted aim state.
 *
 * <h2>What it is for</h2>
 * <p>{@code ads_visibility} says what should happen to a notification while the player aims: nothing ({@code show}), fade to
 * nothing ({@code hide}) or fade down to a configured opacity ({@code fade}). The renderer feeds this class the accepted aim
 * state and the frame time once per frame, and multiplies the factor it returns into the notification's colour - on top of,
 * never instead of, the configured {@code transparency} and the animation's own opacity.</p>
 *
 * <h2>Timing</h2>
 * <p>{@code transition_speed} is a duration in seconds, so the amount moves by {@code frameSeconds / transition_speed} per frame:
 * a full transition takes exactly the configured time in either direction, it is identical at 30 and at 240 fps, it reaches
 * {@code 0} and {@code 1} exactly (a {@code hide} notification is therefore truly invisible, not almost), and reversing the
 * aim half-way simply walks back from wherever it is instead of jumping.</p>
 *
 * <p>Each notification owns its own instance, so a {@code hide} reload notice and a {@code fade} low-ammo warning transition
 * independently, and the state is dropped when the notification disappears (see {@link WeaponHudRenderer}).</p>
 */
final class WeaponHudAds {

    /** {@code 0} while the player is not aiming, {@code 1} once a full transition towards the current aim state is complete. */
    private double amount;

    /**
     * Advances the amount by one frame towards the current aim state.
     *
     * @param aiming            the accepted aim state, i.e. {@code WeaponAiming.isAiming()}
     * @param transitionSeconds the configured {@code transition_speed}, in seconds
     * @param frameSeconds      the frame time in seconds
     * @return the new amount, {@code 0..1}
     */
    double advance(boolean aiming, double transitionSeconds, double frameSeconds) {
        double duration = Double.isFinite(transitionSeconds) && transitionSeconds > 0.0
                ? transitionSeconds : AdsVisibility.DEFAULT_TRANSITION_SECONDS;
        double frame = Double.isFinite(frameSeconds) ? Math.max(0.0, frameSeconds) : 0.0;
        double step = frame / duration;
        amount = aiming ? Math.min(1.0, amount + step) : Math.max(0.0, amount - step);
        return amount;
    }

    /** @return the current amount, {@code 0..1}. */
    double amount() {
        return amount;
    }

    /** Forgets the transition, so the next frame starts from "not aiming". */
    void reset() {
        amount = 0.0;
    }

    /**
     * The opacity factor a notification keeps at a given aim amount.
     *
     * @param visibility the notification's {@code ads_visibility}, may be {@code null}
     * @param amount     the current {@code 0..1} aim amount
     * @return {@code 1.0} for {@code show}, {@code 1 - amount} for {@code hide}, and
     *         {@code 1 - amount * (1 - transparency/100)} for {@code fade}
     */
    static double opacityFactor(AdsVisibility visibility, double amount) {
        if (visibility == null || !visibility.affectsAiming()) {
            return 1.0;
        }
        double progress = Double.isFinite(amount) ? Math.min(1.0, Math.max(0.0, amount)) : 0.0;
        return switch (visibility.mode()) {
            case SHOW -> 1.0;
            case HIDE -> 1.0 - progress;
            case FADE -> 1.0 - progress * (1.0 - visibility.transparency() / 100.0);
        };
    }
}
