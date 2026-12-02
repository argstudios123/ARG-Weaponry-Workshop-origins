package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.client.recoil.RecoilProfile;
import com.arg_studios.arg_weaponry.client.recoil.SustainedRecoilController;
import com.arg_studios.arg_weaponry.client.recoil.SustainedRecoilStrength;
import com.arg_studios.arg_weaponry.weapon.aiming.ZoomCurve;

/**
 * One isolated sustained-recoil preview: the real controller, the real strength boundary and nothing else.
 *
 * <p>The class is deliberately free of Minecraft types so the complete simulation can be verified headlessly. It owns
 * its own {@link SustainedRecoilController}; it never reads or writes {@code WeaponRecoil}, {@code WeaponAiming}, the
 * player's angles or the selected weapon's definition. The values it displays are produced by exactly the calls the
 * gameplay path makes:</p>
 * <ol>
 *   <li>one accepted shot adds one increment through {@link SustainedRecoilController#shot(RecoilProfile.Sustained,
 *   boolean)};</li>
 *   <li>the controller is ticked once per client tick, which is where recovery and decay happen;</li>
 *   <li>the frame sample is scaled once by {@link SustainedRecoilStrength}, using the preview's own eased ADS progress,
 *   {@code aiming_modifier} and {@code sustained_recoil_global_strength}.</li>
 * </ol>
 *
 * <p>The ADS transition is simulated here as well, with the same 0.18 s duration and the selected weapon's authored
 * curve and speed as {@code WeaponAiming}. Only the progress value is local; the placement blend, the pose constraint and
 * the strength scaling are the existing implementations.</p>
 */
public final class RecoilPreviewSession {

    /** Mirrors {@code WeaponAiming.TRANSITION_SECONDS} without making this pure class depend on the client. */
    public static final double AIM_TRANSITION_SECONDS = 0.18;

    /** The slowest accepted aim-transition speed, matching {@code WeaponDefinition.Aiming.MIN_SPEED}. */
    public static final double MIN_AIM_SPEED = 0.05;

    /** The fastest accepted aim-transition speed, matching {@code WeaponDefinition.Aiming.MAX_SPEED}. */
    public static final double MAX_AIM_SPEED = 20.0;

    /** One preview tick is at least one client tick long, so a fast cadence can never fire twice in one tick. */
    public static final double MIN_SHOT_INTERVAL_SECONDS = 0.05;

    /** Longest step one advance may consume, matching the recoil controller's own safety bound. */
    private static final double MAX_STEP_SECONDS = 0.25;

    private final RecoilProfile.Sustained baseline;
    private final SustainedRecoilController controller = new SustainedRecoilController();

    private RecoilProfile.Sustained config;
    private ZoomCurve aimCurve = ZoomCurve.LINEAR;
    private double aimSpeed = 1.0;
    private double shotIntervalSeconds = 0.1;
    private double aimProgress;
    private double previousAimProgress;
    private boolean adsMode;
    private boolean firing;
    private double shotTimer;
    private int shotsFired;

    /**
     * @param baseline the selected weapon's resolved {@code sustained_firing_recoil} block; the preview starts from it
     *                 and {@link #resetConfig()} returns to it
     */
    public RecoilPreviewSession(RecoilProfile.Sustained baseline) {
        this.baseline = baseline == null ? RecoilProfile.Sustained.NONE : baseline;
        this.config = this.baseline;
    }

    // --- configuration ---

    /** @return the baseline this preview was created from; never changed. */
    public RecoilProfile.Sustained baseline() {
        return baseline;
    }

    /** @return the live, already sanitised block the preview is using. */
    public RecoilProfile.Sustained config() {
        return config;
    }

    /**
     * Changes one property independently. The write goes through {@link RecoilPreviewProperty#write}, which delegates
     * every clamp to {@link RecoilProfile.Sustained}'s constructor.
     *
     * @param property the property to change
     * @param value    the requested value
     */
    public void set(RecoilPreviewProperty property, double value) {
        if (property == null) {
            return;
        }
        config = property.write(config, value);
    }

    /**
     * Restores the selected weapon's original resolved block and clears the accumulated pose.
     *
     * <p>The aim mode is intentionally kept: resetting the numbers should let the tester continue in the stance they
     * were observing. Use {@link #resetAll()} to return the complete session to its first frame.</p>
     */
    public void resetConfig() {
        config = baseline;
        controller.reset();
        firing = false;
        shotTimer = 0.0;
        shotsFired = 0;
    }

    /** Restores the configuration and the stance, and clears the accumulated pose and the shot counter. */
    public void resetAll() {
        resetConfig();
        adsMode = false;
        aimProgress = 0.0;
        previousAimProgress = 0.0;
        aimCurve = ZoomCurve.LINEAR;
        aimSpeed = 1.0;
    }

    // --- aiming ---

    /**
     * @param curve the selected weapon's authored placement curve, may be {@code null}
     * @param speed the selected weapon's authored transition speed
     */
    public void setAimConfiguration(ZoomCurve curve, double speed) {
        aimCurve = curve == null ? ZoomCurve.LINEAR : curve;
        aimSpeed = Double.isFinite(speed) ? Math.max(MIN_AIM_SPEED, Math.min(MAX_AIM_SPEED, speed)) : 1.0;
    }

    /** @return whether the preview is in its ADS stance. */
    public boolean adsMode() {
        return adsMode;
    }

    /**
     * @param ads whether the preview should be in the ADS stance; the transition eases towards it, it never snaps
     */
    public void setAdsMode(boolean ads) {
        adsMode = ads;
    }

    /** @return whether the stance is ADS <em>or</em> the transition out of it has not finished, like {@code WeaponAiming} */
    public boolean isAiming() {
        return adsMode || aimProgress > 0.0;
    }

    /** @return the raw linear ADS progress of the last completed tick. */
    public double aimProgress() {
        return aimProgress;
    }

    /**
     * @param partialTick the frame's partial tick
     * @return the interpolated, curve-eased progress: {@code 0} hip fire, {@code 1} full ADS
     */
    public double easedAimProgress(float partialTick) {
        double t = Float.isFinite(partialTick) ? Math.max(0.0, Math.min(1.0, partialTick)) : 0.0;
        double linear = previousAimProgress + (aimProgress - previousAimProgress) * t;
        return aimCurve.evaluate(linear);
    }

    // --- firing simulation ---

    /**
     * @param seconds the interval between two accepted shots, as derived from the weapon's cadence by the caller
     */
    public void setShotIntervalSeconds(double seconds) {
        shotIntervalSeconds = Double.isFinite(seconds) ? Math.max(MIN_SHOT_INTERVAL_SECONDS, seconds)
                : MIN_SHOT_INTERVAL_SECONDS;
    }

    /** @return the interval currently used between two simulated shots. */
    public double shotIntervalSeconds() {
        return shotIntervalSeconds;
    }

    /** Starts the sustained test burst. The first shot is produced by the next {@link #advance(double)}. */
    public void startFiring() {
        firing = true;
        shotTimer = shotIntervalSeconds;
    }

    /** Stops the burst; recovery starts once the controller's hold time has elapsed. */
    public void stopFiring() {
        firing = false;
        shotTimer = 0.0;
    }

    /** @return whether the simulated trigger is currently held. */
    public boolean isFiring() {
        return firing;
    }

    /** Toggles the simulated trigger. */
    public void toggleFiring() {
        if (firing) {
            stopFiring();
        } else {
            startFiring();
        }
    }

    /** Fires one simulated shot without starting a sustained burst. */
    public void fireSingleShot() {
        fireShot();
        shotTimer = 0.0;
    }

    /** @return how many simulated shots this session has produced. */
    public int shotsFired() {
        return shotsFired;
    }

    private void fireShot() {
        controller.shot(config, isAiming());
        shotsFired++;
    }


    // --- simulation ---

    /**
     * Advances the preview by one client tick.
     *
     * <p>Order is the gameplay order: aim progress is advanced first, then the simulated shots of this tick are accepted,
     * then the controller advances its clock. A shot therefore interpolates from the last completed tick exactly as a
     * server-confirmed shot does between two client ticks.</p>
     *
     * @param deltaSeconds the elapsed time; non-finite and non-positive values are ignored, and the step is clamped like
     *                     the gameplay controllers clamp theirs
     */
    public void advance(double deltaSeconds) {
        double step = Double.isFinite(deltaSeconds) ? Math.max(0.0, Math.min(MAX_STEP_SECONDS, deltaSeconds)) : 0.0;
        previousAimProgress = aimProgress;
        advanceAim(step);
        if (step > 0.0 && firing) {
            shotTimer += step;
            // The guard is a safety net against a malformed cadence, not a second rate limit: a normal step produces at
            // most one or two shots with the fastest shipped cadence.
            int guard = 0;
            while (shotTimer >= shotIntervalSeconds && guard++ < 64) {
                shotTimer -= shotIntervalSeconds;
                fireShot();
            }
        }
        controller.tick(step);
    }

    private void advanceAim(double seconds) {
        double step = seconds * aimSpeed / AIM_TRANSITION_SECONDS;
        double value = adsMode ? aimProgress + step : aimProgress - step;
        aimProgress = Math.max(0.0, Math.min(1.0, value));
    }

    // --- samples ---

    /**
     * @param partialTick the frame's partial tick
     * @return the controller's full-strength accumulation, useful for the numeric readout
     */
    public SustainedRecoilController.Offsets rawSample(float partialTick) {
        return controller.sample(partialTick);
    }

    /**
     * The frame's final weapon pose: the controller's accumulation scaled once by the existing global/ADS strength
     * boundary. This is exactly what the gameplay render pass receives.
     *
     * @param partialTick the frame's partial tick
     * @return the scaled offsets, never {@code null}
     */
    public SustainedRecoilController.Offsets sample(float partialTick) {
        return SustainedRecoilStrength.scale(rawSample(partialTick), easedAimProgress(partialTick),
                config.aimingModifier(), config.sustainedRecoilGlobalStrength());
    }

    /**
     * @param partialTick the frame's partial tick
     * @return the single effective multiplier the sample is using, for the readout
     */
    public double effectiveStrength(float partialTick) {
        return SustainedRecoilStrength.factor(easedAimProgress(partialTick), config.aimingModifier(),
                config.sustainedRecoilGlobalStrength());
    }

    /** @return the accumulated backward displacement of the last completed tick, before strength scaling. */
    public double rawBackwardBlocks() {
        return controller.backwardBlocks();
    }

    /** @return the accumulated vertical displacement of the last completed tick, before strength scaling. */
    public double rawVerticalModelUnits() {
        return controller.verticalModelUnits();
    }

    /** @return the accumulated pitch of the last completed tick, before strength scaling. */
    public double rawPitchDegrees() {
        return controller.pitchDegrees();
    }

    /** @return whether any channel still has a value to show or to recover. */
    public boolean isControllerActive() {
        return controller.isActive();
    }

    /** @return whether the burst has stopped and the accumulated pose is decaying. */
    public boolean isRecovering() {
        return !firing && controller.isActive();
    }

    /** @return whether the backward channel has reached its authored cap. */
    public boolean backwardAtCap() {
        double cap = config.positionZCap();
        return cap > 0.0 && Math.abs(controller.backwardBlocks()) >= cap - 1.0E-7;
    }

    /** @return whether the vertical channel has reached the reference four-increment cap. */
    public boolean verticalAtCap() {
        double cap = config.positionYCap();
        return cap > 0.0 && Math.abs(controller.verticalModelUnits()) >= cap - 1.0E-7;
    }

    /** @return whether the pitch channel has reached the reference four-increment cap. */
    public boolean pitchAtCap() {
        double cap = config.pitchCapDegrees();
        return cap > 0.0 && Math.abs(controller.pitchDegrees()) >= cap - 1.0E-7;
    }
}

