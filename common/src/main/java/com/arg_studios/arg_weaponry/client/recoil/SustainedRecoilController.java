package com.arg_studios.arg_weaponry.client.recoil;

/**
 * The sustained-fire layer, modelled on Point Blank's {@code GunRecoilAnimationController}.
 *
 * <h2>What Point Blank does, and what is reused here</h2>
 * <p>Point Blank keeps sustained recoil inside the weapon's recoil animation controller. Every accepted shot adds one
 * increment to a backward translation, a vertical translation and a pitch rotation; the accumulated values are clamped
 * against a cap for each channel, are shown only on the weapon, and decay after firing stops. Its
 * {@code GunRecoilAnimationController} applies the results with {@code poseStack.translate(...)} followed by a
 * {@code Quaternionf}, so the values are part of the <em>weapon pose</em>, never of the player's view angles.</p>
 *
 * <p>That separation is the architectural point this class keeps. Sustained recoil is a fourth, independent contribution
 * to the weapon pose. It is not added to the player's pitch/yaw, it does not pass through
 * {@link PlayerRecoilController}, and it never changes or rescales the per-shot kickback in
 * {@link WeaponKickbackController}.</p>
 *
 * <h2>Units</h2>
 * <p>The JSON channels do not share a unit, and treating them as if they did is what made the previous build lift the
 * weapon out of the screen:</p>
 * <ul>
 *   <li>{@code positionZIncrement} / {@code positionZCap} are <strong>blocks</strong>, exactly like Point Blank's
 *   {@code posZIncrement} / {@code posZCap}, because they are a translation on the camera-space pose stack. The renderer
 *   turns {@code positionZIncrement} into a direction with {@link WeaponKickbackAxis}, so it follows the weapon's own
 *   barrel instead of a hard-coded world axis.</li>
 *   <li>{@code positionYIncrement} is a <strong>model-space</strong> offset. ARG models are authored in sixteen units per
 *   block and are drawn through
 *   {@link com.arg_studios.arg_weaponry.client.render.ViewBoneTransform#SCALE}; a value of {@code 0.3} is 0.3 model units,
 *   not 0.3 blocks. The renderer applies the scale once. This is why the shipped {@code 0.3} no longer moves the weapon
 *   thirty centimetres per shot.</li>
 *   <li>{@code pitchIncrement} is the <strong>signed quaternion X component</strong> Point Blank feeds to
 *   {@code new Quaternionf(pitch, yaw, roll, 1.0)}. A quaternion component is {@code sin(angle / 2)}, not a degree, so
 *   {@link RecoilProfile.Sustained#pitchDegrees()} converts it with {@code 2 * asin(component)} once. ARG's convention
 *   (negative means muzzle up) is preserved by flipping the sign after that conversion. A raw {@code -0.04} therefore
 *   means about 4.58 degrees of muzzle rise per shot, not 0.04 degrees and not 0.04 radians.</li>
 * </ul>
 *
 * <h2>Caps and firing intervals</h2>
 * <p>The schema supplies a cap for the backward channel only. The other two caps are not invented: Point Blank's own
 * defaults are four increments for pitch and vertical travel and eight increments for the backward travel, so the same
 * proportions are used when a content pack does not declare a per-channel cap. The backward cap remains exactly the
 * authored {@code positionZCap}.</p>
 *
 * <p>Every accepted shot adds its increment once. A faster weapon therefore accumulates faster because it accepts more
 * shots per second - the controller does not add a second, synthetic "rapid fire" multiplier on top. Strength is
 * applied once at the final pose boundary by {@link SustainedRecoilStrength}; the only suppression here is that a
 * weapon with a zero base strength or a zero ADS modifier does not accumulate invisible recoil.</p>
 *
 * <h2>Recovery</h2>
 * <p>No shot for {@link #HOLD_SECONDS} starts a recovery of exactly {@link #RECOVERY_SECONDS}, matching the 100 ms hold
 * and 400 ms default decay time of the reference. The accumulated values follow {@code 1 - smoothstep(t / T)} from the
 * value they had when recovery began: the first derivative is zero at both ends, the values never cross zero and the
 * channels reach <em>exactly</em> zero. The rendered sample interpolates between client ticks, so releasing the trigger
 * cannot snap the weapon back.</p>
 *
 * <p>The controller contains no Minecraft types and no view mutation: its entire output is the weapon-pose
 * {@link Offsets} sampled by the render pass.</p>
 */
public final class SustainedRecoilController {

    /** Time after the last accepted shot before recovery starts, in seconds; Point Blank uses 100 ms. */
    public static final double HOLD_SECONDS = 0.10;

    /** Duration of the recovery once it starts, in seconds; Point Blank's default sustained decay time is 400 ms. */
    public static final double RECOVERY_SECONDS = 0.40;

    /** Largest client-tick step the recovery may consume, so a stalled game cannot skip it. */
    public static final double MAX_STEP_SECONDS = 0.25;

    /** Values below this magnitude are reported as exactly zero. */
    private static final double EPSILON = 1.0E-7;

    /** Accumulated backward displacement, in blocks. */
    private double backward;
    /** Accumulated vertical displacement, in model units; the renderer converts it to blocks. */
    private double vertical;
    /** Accumulated muzzle-up rotation, in degrees. */
    private double pitch;

    private double previousBackward;
    private double previousVertical;
    private double previousPitch;

    /** Values captured when the hold expired, so recovery always starts from a stable sample. */
    private double recoveryBackward;
    private double recoveryVertical;
    private double recoveryPitch;

    private double sinceShot;
    private double recoveryElapsed;
    private boolean recovering;
    private boolean shotSinceTick;

    /**
     * Adds one accepted shot.
     *
     * @param config the weapon's sustained block, may be {@code null}
     * @param aiming whether the shot was accepted while aiming; used only to suppress accumulation when the weapon's
     *               {@code aiming_modifier} is exactly zero
     */
    public void shot(RecoilProfile.Sustained config, boolean aiming) {
        if (config == null || !config.isActive()) {
            return;
        }
        if ((aiming && config.aimingModifier() <= 0.0) || config.sustainedRecoilGlobalStrength() <= 0.0) {
            // There is no point accumulating a pose that the final strength will multiply by exactly zero. This is
            // not a second strength multiplier: every nonzero value is applied once, in SustainedRecoilStrength.
            return;
        }

        // The first accepted shot after a tick captures the pose that was visible between ticks. The rendered sample
        // therefore starts exactly where the last frame left it, even when a burst begins during recovery, and several
        // shots in the same tick still add their whole accumulation to the interpolation.
        if (!shotSinceTick) {
            previousBackward = backward;
            previousVertical = vertical;
            previousPitch = pitch;
            shotSinceTick = true;
        }

        // A new shot ends an in-flight recovery and builds on the transform that is visible at that instant.
        recovering = false;
        sinceShot = 0.0;

        backward = clampSigned(backward + config.positionZIncrement(), config.positionZCap(), false);
        vertical = clampSigned(vertical + config.positionYIncrement(), config.positionYCap(), true);
        pitch = clampSigned(pitch + config.pitchDegrees(), config.pitchCapDegrees(), true);
        settle();
    }

    /**
     * Advances recovery by one client tick.
     *
     * @param deltaSeconds elapsed time, in seconds
     */
    public void tick(double deltaSeconds) {
        previousBackward = backward;
        previousVertical = vertical;
        previousPitch = pitch;
        shotSinceTick = false;

        double step = finite(deltaSeconds);
        if (step <= 0.0) {
            return;
        }
        step = Math.min(step, MAX_STEP_SECONDS);
        sinceShot += step;

        if (sinceShot <= HOLD_SECONDS || !hasOutstanding()) {
            return;
        }
        if (!recovering) {
            recovering = true;
            recoveryElapsed = 0.0;
            recoveryBackward = backward;
            recoveryVertical = vertical;
            recoveryPitch = pitch;
        }
        recoveryElapsed += step;
        double progress = Math.min(1.0, recoveryElapsed / RECOVERY_SECONDS);
        double remaining = 1.0 - smoothstep(progress);
        backward = recoveryBackward * remaining;
        vertical = recoveryVertical * remaining;
        pitch = recoveryPitch * remaining;
        if (progress >= 1.0) {
            clearRecovery();
        }
        settle();
        if (!hasOutstanding()) {
            // The smoothstep value can become smaller than EPSILON one tick before floating-point progress reaches
            // exactly 1.0. Clear the recovery state here as well, so the layer reports neutral on that tick instead of
            // staying "active" with three exact zeros.
            clearRecovery();
        }
    }


    /**
     * Samples the weapon pose of one rendered frame.
     *
     * @param partialTick the frame's partial tick, clamped to {@code [0, 1]}
     * @return the interpolation between the previous tick and this one
     */
    public Offsets sample(float partialTick) {
        float fraction = Float.isFinite(partialTick) ? Math.max(0.0F, Math.min(1.0F, partialTick)) : 0.0F;
        double back = previousBackward + (backward - previousBackward) * fraction;
        double up = previousVertical + (vertical - previousVertical) * fraction;
        double rotation = previousPitch + (pitch - previousPitch) * fraction;
        return new Offsets((float) back, (float) up, (float) rotation);
    }

    /** @return the accumulated backward displacement of the last completed tick, in blocks. */
    public double backwardBlocks() {
        return backward;
    }

    /** @return the accumulated vertical displacement of the last completed tick, in model units. */
    public double verticalModelUnits() {
        return vertical;
    }

    /** @return the accumulated muzzle-up rotation of the last completed tick, in degrees. */
    public double pitchDegrees() {
        return pitch;
    }

    /** @return whether any channel still has a value to show or to recover. */
    public boolean isActive() {
        return hasOutstanding() || recovering;
    }

    /** Drops every accumulated value and every recovery sample. */
    public void reset() {
        backward = 0.0;
        vertical = 0.0;
        pitch = 0.0;
        previousBackward = 0.0;
        previousVertical = 0.0;
        previousPitch = 0.0;
        recoveryBackward = 0.0;
        recoveryVertical = 0.0;
        recoveryPitch = 0.0;
        sinceShot = 0.0;
        recoveryElapsed = 0.0;
        recovering = false;
        shotSinceTick = false;
    }

    private boolean hasOutstanding() {
        return backward != 0.0 || vertical != 0.0 || pitch != 0.0;
    }

    private void clearRecovery() {
        backward = 0.0;
        vertical = 0.0;
        pitch = 0.0;
        recovering = false;
        recoveryBackward = 0.0;
        recoveryVertical = 0.0;
        recoveryPitch = 0.0;
    }

    private void settle() {
        if (Math.abs(backward) < EPSILON) {
            backward = 0.0;
        }
        if (Math.abs(vertical) < EPSILON) {
            vertical = 0.0;
        }
        if (Math.abs(pitch) < EPSILON) {
            pitch = 0.0;
        }
    }

    /**
     * Clamps an accumulated channel in the direction its increment points.
     *
     * @param value  the value after adding the increment
     * @param cap    the positive magnitude of the cap
     * @param signed whether the channel may be negative
     * @return the clamped value
     */
    private static double clampSigned(double value, double cap, boolean signed) {
        double limit = Math.max(0.0, cap);
        if (!signed) {
            return Math.max(0.0, Math.min(limit, value));
        }
        return Math.max(-limit, Math.min(limit, value));
    }

    private static double smoothstep(double progress) {
        double x = Math.max(0.0, Math.min(1.0, progress));
        return x * x * (3.0 - 2.0 * x);
    }

    private static double finite(double value) {
        return Double.isFinite(value) ? Math.max(0.0, value) : 0.0;
    }

    /**
     * One frame's sustained weapon pose.
     *
     * @param backwardBlocks     how far the weapon moves backwards along its own axis, in blocks
     * @param verticalModelUnits how far the weapon moves up, in model units; the renderer converts it with the
     *                           same model-to-view scale it uses for the geometry
     * @param pitchDegrees       muzzle-up rotation, in degrees
     */
    public record Offsets(float backwardBlocks, float verticalModelUnits, float pitchDegrees) {

        /** No displacement or rotation. */
        public static final Offsets NONE = new Offsets(0.0F, 0.0F, 0.0F);

        /** @return whether this sample would change the weapon pose at all. */
        public boolean isZero() {
            return backwardBlocks == 0.0F && verticalModelUnits == 0.0F && pitchDegrees == 0.0F;
        }
    }
}

