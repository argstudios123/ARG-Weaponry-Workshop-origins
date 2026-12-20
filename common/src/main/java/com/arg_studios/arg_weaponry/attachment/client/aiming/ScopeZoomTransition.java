package com.arg_studios.arg_weaponry.attachment.client.aiming;

import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.weapon.aiming.AimZoom;
import com.arg_studios.arg_weaponry.weapon.aiming.ScopeZoomEasing;

/**
 * The level-to-level zoom transition and the aiming-sensitivity composition.
 *
 * <p>This class owns only the transition between two magnification levels while the player is already aiming. The
 * ADS-in/out ramp belongs to {@code WeaponAiming}; the two are composed by {@link #composeAimMultiplier(double, double)}
 * using the same curve-eased ADS progress the FOV path consumes.</p>
 *
 * <p>Pure state, no Minecraft types and no clock: every method that needs time takes {@code nowNanos} as a parameter,
 * so the continuity tests can drive it with synthetic timestamps.</p>
 */
public final class ScopeZoomTransition {

    /** The smallest difference treated as a real change; below it a retarget keeps the transition inactive. */
    private static final double EPSILON = 1.0E-9D;

    private boolean active;
    private double startZoom = 1.0D;
    private double targetZoom = 1.0D;
    private double startMultiplier = 1.0D;
    private double targetMultiplier = 1.0D;
    private double steadyMultiplier = 1.0D;
    private ScopeZoomEasing easing = ScopeZoomEasing.LINEAR;
    private long startNanos;
    private long durationNanos;
    private boolean interpolateSensitivity = true;
    private boolean frozenByDisable;

    /**
     * Composes the ADS ramp with the current level multiplier.
     *
     * <p>This is the single formula behind the four state-machine branches: at no ADS it returns {@code 1.0}; at full
     * ADS it returns the level multiplier; in between it interpolates linearly. During release the level multiplier is
     * frozen and the decreasing ADS value eases the result back to {@code 1.0}.</p>
     *
     * @param adsAmount       the curve-eased ADS progress, {@code 0} for hip and {@code 1} for full aim
     * @param levelMultiplier the current level multiplier
     * @return the aiming sensitivity multiplier, always within {@code [0.05, 2.0]}
     */
    public static double composeAimMultiplier(double adsAmount, double levelMultiplier) {
        double a = Double.isFinite(adsAmount) ? Math.max(0.0D, Math.min(1.0D, adsAmount)) : 0.0D;
        double m = sanitiseMultiplier(levelMultiplier);
        if (a <= 0.0D) {
            return 1.0D;
        }
        return sanitiseMultiplier(1.0D + (m - 1.0D) * a);
    }

    /**
     * Initialises the transition at the selected level for an ADS-in. No level-to-level transition runs; the ADS ramp
     * is the only visible motion.
     *
     * @param feature      the optic's feature
     * @param index        the selected level index
     * @param selectedZoom the selected level's magnification
     * @param nowNanos     the current time
     */
    public void begin(AimingFeature feature, int index, double selectedZoom, long nowNanos) {
        double zoom = sanitiseZoom(selectedZoom);
        double multiplier = sanitiseMultiplier(feature.sensitivityAt(index));
        startZoom = zoom;
        targetZoom = zoom;
        startMultiplier = multiplier;
        targetMultiplier = multiplier;
        steadyMultiplier = multiplier;
        interpolateSensitivity = feature.interpolateSensitivity();
        easing = feature.easingIn();
        startNanos = nowNanos;
        durationNanos = feature.transitionDurationMs() * 1_000_000L;
        active = false;
        frozenByDisable = false;
    }

    /**
     * Starts or retargets a level-to-level transition from the <em>current</em> interpolated values.
     *
     * <p>Mid-transition retargeting is the whole point: a rapid scroll must continue from where the view is now instead
     * of jumping back to the previous start value. A retarget whose target equals the current value does not start a
     * transition.</p>
     *
     * @param feature      the optic's feature
     * @param index        the new selected level index
     * @param requestedZoom the new level's magnification
     * @param nowNanos     the current time
     */
    public void retarget(AimingFeature feature, int index, double requestedZoom, long nowNanos) {
        double currentZoom = currentZoom(nowNanos);
        double currentMultiplier = currentMultiplier(nowNanos);
        double newZoom = sanitiseZoom(requestedZoom);
        double newMultiplier = sanitiseMultiplier(feature.sensitivityAt(index));

        startZoom = currentZoom;
        startMultiplier = currentMultiplier;
        this.targetZoom = newZoom;
        targetMultiplier = newMultiplier;
        steadyMultiplier = newMultiplier;
        interpolateSensitivity = feature.interpolateSensitivity();
        easing = newZoom >= currentZoom ? feature.easingIn() : feature.easingOut();
        startNanos = nowNanos;
        durationNanos = feature.transitionDurationMs() * 1_000_000L;
        boolean zoomChanges = Math.abs(newZoom - currentZoom) > EPSILON;
        active = zoomChanges;
        frozenByDisable = false;
        if (!zoomChanges) {
            this.targetZoom = currentZoom;
        }
    }

    /**
     * Freezes the transition at its current interpolated values for a clean ADS-out release.
     *
     * <p>The current values are read <strong>before</strong> {@code active} is cleared; reading them after would return
     * the target instead of the interpolation. The method is idempotent.</p>
     *
     * @param nowNanos the current time
     */
    public void disable(long nowNanos) {
        double currentZoom = currentZoom(nowNanos);
        double currentMultiplier = currentMultiplier(nowNanos);
        startZoom = currentZoom;
        targetZoom = currentZoom;
        startMultiplier = currentMultiplier;
        targetMultiplier = currentMultiplier;
        steadyMultiplier = currentMultiplier;
        active = false;
        frozenByDisable = true;
    }
    /**
     * Resumes from a frozen release without a jump.
     *
     * <p>At the resume instant the current values are unchanged; when the ADS amount is positive and either value
     * differs from the selection, a transition from the frozen values to the selection runs so the increasing ADS ramp
     * remains continuous. A fully released scope ({@code adsAmount <= 0}) may snap, because the ADS composition is
     * already {@code 1.0}.</p>
     *
     * @param feature            the optic's feature
     * @param index              the selected level index
     * @param selectedMultiplier the selected level's sensitivity multiplier
     * @param adsAmount          the current curve-eased ADS progress
     * @param nowNanos           the current time
     */
    public void resume(AimingFeature feature, int index, double selectedMultiplier, float adsAmount, long nowNanos) {
        double currentZoom = currentZoom(nowNanos);
        double currentMultiplier = currentMultiplier(nowNanos);
        double selectedZoom = sanitiseZoom(feature.zoomAt(index));
        double wantedMultiplier = sanitiseMultiplier(selectedMultiplier);

        boolean zoomChanges = Math.abs(selectedZoom - currentZoom) > EPSILON;
        boolean multiplierChanges = Math.abs(wantedMultiplier - currentMultiplier) > EPSILON;
        boolean resume = adsAmount > 0.0F && (zoomChanges || multiplierChanges);
        frozenByDisable = false;
        if (!resume) {
            startZoom = selectedZoom;
            targetZoom = selectedZoom;
            startMultiplier = wantedMultiplier;
            targetMultiplier = wantedMultiplier;
            steadyMultiplier = wantedMultiplier;
            active = false;
            return;
        }

        startZoom = currentZoom;
        targetZoom = zoomChanges ? selectedZoom : currentZoom;
        startMultiplier = currentMultiplier;
        targetMultiplier = multiplierChanges ? wantedMultiplier : currentMultiplier;
        steadyMultiplier = targetMultiplier;
        interpolateSensitivity = feature.interpolateSensitivity();
        easing = targetZoom >= currentZoom ? feature.easingIn() : feature.easingOut();
        startNanos = nowNanos;
        durationNanos = feature.transitionDurationMs() * 1_000_000L;
        active = true;
    }

    /**
     * @param nowNanos the current time
     * @return the current level magnification, clamped to the travel segment so {@code back_out} cannot overshoot the
     *         adjacent level
     */
    public double currentZoom(long nowNanos) {
        if (!active) {
            return targetZoom;
        }
        double t = progress(nowNanos);
        if (t >= 1.0D) {
            active = false;
            return targetZoom;
        }
        double eased = easing.evaluate(t);
        double value = startZoom + (targetZoom - startZoom) * eased;
        double low = Math.min(startZoom, targetZoom);
        double high = Math.max(startZoom, targetZoom);
        return Math.max(low, Math.min(high, value));
    }

    /**
     * @param nowNanos the current time
     * @return the current level sensitivity multiplier
     */
    public double currentMultiplier(long nowNanos) {
        if (!active) {
            return sanitiseMultiplier(steadyMultiplier);
        }
        double t = progress(nowNanos);
        if (t >= 1.0D) {
            active = false;
            return sanitiseMultiplier(steadyMultiplier);
        }
        double eased = easing.evaluate(t);
        double value = interpolateSensitivity
                ? startMultiplier + (targetMultiplier - startMultiplier) * eased
                : targetMultiplier;
        // Multiplier is clamped globally, not to the travel segment. This means back_out easing
        // overshoots sensitivity slightly while zoom clamps at the target. Intentional for now;
        // see Amendment 10 in the Phase 2 plan.
        return sanitiseMultiplier(value);
    }

    /** @return whether a level-to-level transition is currently running. */
    public boolean isTransitioning() {
        return active;
    }

    /**
     * <p><strong>Internal:</strong> composition detail for {@code WeaponAiming}; not part of the public transition
     * API.</p>
     *
     * @return whether {@link #disable(long)} froze the transition and no begin/retarget/resume/reset has run since
     */
    public boolean wasFrozenByDisable() {
        return frozenByDisable;
    }

    /** Clears every value to the neutral state. */
    public void reset() {
        active = false;
        startZoom = 1.0D;
        targetZoom = 1.0D;
        startMultiplier = 1.0D;
        targetMultiplier = 1.0D;
        steadyMultiplier = 1.0D;
        easing = ScopeZoomEasing.LINEAR;
        startNanos = 0L;
        durationNanos = 0L;
        interpolateSensitivity = true;
        frozenByDisable = false;
    }

    private double progress(long nowNanos) {
        if (durationNanos <= 0L) {
            return 1.0D;
        }
        long elapsed = nowNanos - startNanos;
        if (elapsed <= 0L) {
            return 0.0D;
        }
        return Math.min(1.0D, (double) elapsed / (double) durationNanos);
    }

    private static double sanitiseZoom(double zoom) {
        return AimZoom.sanitise(zoom);
    }

    private static double sanitiseMultiplier(double value) {
        if (!Double.isFinite(value)) {
            return 1.0D;
        }
        return Math.max(AimingFeature.MIN_SENSITIVITY_MULTIPLIER,
                Math.min(AimingFeature.MAX_SENSITIVITY_MULTIPLIER, value));
    }

}
