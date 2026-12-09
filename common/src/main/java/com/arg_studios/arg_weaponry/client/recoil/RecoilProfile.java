package com.arg_studios.arg_weaponry.client.recoil;

import java.util.Random;

import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;

/**
 * The sanitised recoil values of one weapon, resolved once per accepted shot.
 *
 * <p>This is the only place that reads the JSON, so the two controllers below it never have to know whether a value
 * came from the nested {@code recoil} object or from a legacy top-level property.</p>
 *
 * <h2>Units</h2>
 * <table border="1">
 *   <caption>Recoil properties and their units</caption>
 *   <tr><th>Property</th><th>Unit</th><th>Owner</th><th>Meaning</th></tr>
 *   <tr><td>{@code kickback_recoil_amplitude}</td><td>blocks</td><td>{@link WeaponKickbackController}</td>
 *       <td>Backward displacement of the weapon and arms along the view axis for one accepted shot.
 *       <em>Optional</em>: when the weapon does not declare it the weapon does not move at all.</td></tr>
 *   <tr><td>{@code kickback_aiming_modifier}</td><td>factor</td><td>{@link #kickbackBlocks(boolean)}</td>
 *       <td>Multiplier on the weapon-model kickback while aiming. Optional, default {@code 1.0}, which preserves the
 *       previous behaviour; {@code 0.0} removes the kickback while aiming. It never touches vertical or horizontal
 *       recoil.</td></tr>
 *   <tr><td>{@code vertical_recoil}</td><td>degrees of pitch</td><td>{@link PlayerRecoilController}</td>
 *       <td>Upward aim offset one accepted shot adds to the player's accumulated recoil offset. It is an
 *       <em>impulse</em>, not the height of a bump: successive shots add, and the accumulated offset recovers over the
 *       weapon's {@link #recoverySeconds() recovery interval}.</td></tr>
 *   <tr><td>{@code horizontal_recoil_left} / {@code horizontal_recoil_right}</td><td>degrees of yaw</td>
 *       <td>{@link PlayerRecoilController}</td>
 *       <td>Sideways aim offset of one accepted shot, one magnitude per direction, chosen once per shot by
 *       {@link #horizontalDirection(Random)}. They stay independent so a weapon can be configured to walk
 *       asymmetrically.</td></tr>
 *   <tr><td>{@code smoothing}</td><td>share of the remaining difference per 50 ms</td>
 *       <td>{@link PlayerRecoilController}</td>
 *       <td>How gradually the target offset is handed to the player. Optional, default
 *       {@link PlayerRecoilController#DEFAULT_SMOOTHING} ({@code 1.0}), which applies the whole difference at once and
 *       therefore reproduces the behaviour of a weapon that does not declare the property.</td></tr>
 *   <tr><td>{@code recovery_speed}</td><td>multiple of the baseline rate</td><td>{@link PlayerRecoilController}</td>
 *       <td>Rate at which the accumulated offset normalises, {@code 1.0} being the existing baseline of
 *       {@link PlayerRecoilController#RECOVERY_SECONDS}. Optional; the interval is
 *       {@code RECOVERY_SECONDS / recovery_speed}, so smaller values are slower and larger values are faster.</td></tr>
 *   <tr><td>{@code aim_multiplier}</td><td>factor</td><td>{@link #impulseScale(boolean, boolean)}</td>
 *       <td>Multiplier on the per-shot <em>camera</em> impulse while aiming. Optional, default {@code 1.0}. It never
 *       touches the weapon kickback.</td></tr>
 *   <tr><td>{@code crouch_multiplier}</td><td>factor</td><td>{@link #impulseScale(boolean, boolean)}</td>
 *       <td>Multiplier on the per-shot <em>camera</em> impulse while crouching. Optional, default {@code 1.0}. Applied
 *       multiplicatively with {@code aim_multiplier} when both apply, and it never touches the weapon kickback.</td></tr>
 * </table>
 *
 * <h2>Defaults and limits</h2>
 * <p>Every optional property resolves to a value that preserves the behaviour the weapon had before the property existed:
 * {@code smoothing = 1.0}, {@code recovery_speed = 1.0}, {@code aim_multiplier = 1.0}, {@code crouch_multiplier = 1.0}.
 * The values are sanitised here, once, following the conventions of the existing ones: a non-numeric or non-finite value
 * falls back to its default, and an out-of-range value is clamped to the documented range instead of being rejected, so a
 * single odd number can never make a weapon unusable.</p>
 *
 * <h2>Retired properties</h2>
 * <p>{@code screen_shake_Recoil_value} and {@code screen_shake_recoil_speed} are retired. They are not part of this
 * profile any more, no controller consumes them and no code path can turn them into a camera effect; a content pack that
 * still carries them keeps loading, and the values are simply ignored (see
 * {@link com.arg_studios.arg_weaponry.weapon.WeaponDefinitionParser}).</p>
 *
 * <h2>Sustained fire</h2>
 * <p>{@code sustained_firing_Recoil} keeps its authored camelCase keys and is parsed into {@link Sustained}. It is consumed
 * by the separate {@link SustainedRecoilController}, which accumulates one increment per accepted shot and contributes a
 * weapon-only backward/vertical displacement and muzzle rotation. The rotation is part of the weapon pose, never a
 * player-view offset. This mirrors Point Blank's {@code GunRecoilAnimationController}; the old instantaneous per-shot
 * step that this block used to apply from the kickback controller stays removed, so the per-shot kick and the sustained
 * build never become two sources of the same jump. The controller accumulates the authored full-strength channels;
 * {@link SustainedRecoilStrength} applies the weapon's per-weapon {@code sustained_recoil_global_strength} and
 * {@code aiming_modifier} once
 * when the renderer samples the pose.</p>
 *
 * @param kickbackBlocks         backward weapon displacement of one shot, in blocks; only meaningful when
 *                               {@code kickbackEnabled} is true
 * @param kickbackEnabled        whether the weapon <em>configured</em> {@code kickback_recoil_amplitude} at all; this is
 *                               the enable switch, and it exists so a missing property can never be confused with a
 *                               configured zero
 * @param kickbackAimingModifier {@code kickback_aiming_modifier}: factor on the weapon kickback while aiming, in
 *                               {@code [0, 1]}; {@code 1.0} is the legacy behaviour and {@code 0.0} removes the
 *                               weapon-model kickback at full ADS without touching the camera recoil
 * @param verticalDegrees        upward aim offset of one shot, in degrees of pitch
 * @param horizontalLeftDegrees  leftward aim offset of one shot, in degrees of yaw
 * @param horizontalRightDegrees rightward aim offset of one shot, in degrees of yaw
 * @param smoothing              share of the remaining camera offset applied per reference interval, in {@code (0, 1]}
 * @param recoverySpeed          multiple of the baseline recovery rate, in
 *                               {@code [MIN_RECOVERY_SPEED, MAX_RECOVERY_SPEED]}
 * @param aimMultiplier          factor applied to the camera impulse while aiming, in {@code [0, 1]}
 * @param crouchMultiplier       factor applied to the camera impulse while crouching, in {@code [0, 1]}
 * @param sustained              the {@code sustained_firing_Recoil} block, never {@code null}
 */
public record RecoilProfile(double kickbackBlocks, boolean kickbackEnabled, double kickbackAimingModifier,
                            double verticalDegrees, double horizontalLeftDegrees, double horizontalRightDegrees,
                            double smoothing, double recoverySpeed, double aimMultiplier, double crouchMultiplier,
                            Sustained sustained) {

    /** The largest displacement one shot may request, in blocks. */
    public static final double MAX_KICKBACK_AMPLITUDE_BLOCKS = 2.0;

    /** The upper bound of one view impulse, in degrees, so a typo cannot spin the player around. */
    public static final double MAX_VIEW_IMPULSE_DEGREES = 45.0;

    /**
     * Default {@code recovery_speed}: the existing baseline, i.e. the accumulated offset recovers over
     * {@link PlayerRecoilController#RECOVERY_SECONDS}.
     */
    public static final double DEFAULT_RECOVERY_SPEED = 1.0;

    /** Slowest accepted {@code recovery_speed}, i.e. the longest recovery interval. */
    public static final double MIN_RECOVERY_SPEED = PlayerRecoilController.RECOVERY_SECONDS
            / PlayerRecoilController.MAX_RECOVERY_SECONDS;

    /** Fastest accepted {@code recovery_speed}, i.e. the shortest recovery interval. */
    public static final double MAX_RECOVERY_SPEED = PlayerRecoilController.RECOVERY_SECONDS
            / PlayerRecoilController.MIN_RECOVERY_SECONDS;

    /** Default {@code aim_multiplier}: aiming keeps the configured camera impulse. */
    public static final double DEFAULT_AIM_MULTIPLIER = 1.0;

    /** Default {@code crouch_multiplier}: crouching keeps the configured camera impulse. */
    public static final double DEFAULT_CROUCH_MULTIPLIER = 1.0;

    /**
     * Default {@code kickback_aiming_modifier}: aiming keeps the configured weapon kickback, which is exactly the
     * behaviour every existing pack had before the property existed.
     */
    public static final double DEFAULT_KICKBACK_AIMING_MODIFIER = 1.0;

    /** The neutral profile: no recoil at all, and kickback explicitly not configured. */
    public static final RecoilProfile NONE = new RecoilProfile(0.0, false, DEFAULT_KICKBACK_AIMING_MODIFIER,
            0.0, 0.0, 0.0, PlayerRecoilController.DEFAULT_SMOOTHING, DEFAULT_RECOVERY_SPEED,
            DEFAULT_AIM_MULTIPLIER, DEFAULT_CROUCH_MULTIPLIER, Sustained.NONE);

    public RecoilProfile {
        kickbackBlocks = clamp(kickbackBlocks, 0.0, MAX_KICKBACK_AMPLITUDE_BLOCKS);
        kickbackAimingModifier = clamp(kickbackAimingModifier, 0.0, 1.0);
        verticalDegrees = clamp(verticalDegrees, -MAX_VIEW_IMPULSE_DEGREES, MAX_VIEW_IMPULSE_DEGREES);
        horizontalLeftDegrees = clamp(horizontalLeftDegrees, 0.0, MAX_VIEW_IMPULSE_DEGREES);
        horizontalRightDegrees = clamp(horizontalRightDegrees, 0.0, MAX_VIEW_IMPULSE_DEGREES);
        smoothing = clamp(smoothing, PlayerRecoilController.MIN_SMOOTHING, PlayerRecoilController.MAX_SMOOTHING);
        recoverySpeed = clamp(recoverySpeed, MIN_RECOVERY_SPEED, MAX_RECOVERY_SPEED);
        aimMultiplier = clamp(aimMultiplier, 0.0, 1.0);
        crouchMultiplier = clamp(crouchMultiplier, 0.0, 1.0);
        sustained = sustained == null ? Sustained.NONE : sustained;
    }

    /**
     * Backwards-compatible construction for a configuration that declares a kickback amplitude (the pre-enable-flag
     * shape) and no tuning properties. The flag is derived from the amplitude, so this constructor can never claim
     * "configured" with no value.
     */
    public RecoilProfile(double kickbackBlocks, double verticalDegrees, double horizontalLeftDegrees,
                         double horizontalRightDegrees, Sustained sustained) {
        this(kickbackBlocks, true, DEFAULT_KICKBACK_AIMING_MODIFIER, verticalDegrees, horizontalLeftDegrees,
                horizontalRightDegrees, PlayerRecoilController.DEFAULT_SMOOTHING, DEFAULT_RECOVERY_SPEED,
                DEFAULT_AIM_MULTIPLIER, DEFAULT_CROUCH_MULTIPLIER, sustained);
    }

    /**
     * Backwards-compatible construction of a profile without the four tuning properties; every one of them takes its
     * documented default, which is exactly the behaviour such a profile had before the properties existed.
     */
    public RecoilProfile(double kickbackBlocks, boolean kickbackEnabled, double verticalDegrees,
                         double horizontalLeftDegrees, double horizontalRightDegrees, Sustained sustained) {
        this(kickbackBlocks, kickbackEnabled, DEFAULT_KICKBACK_AIMING_MODIFIER, verticalDegrees, horizontalLeftDegrees,
                horizontalRightDegrees, PlayerRecoilController.DEFAULT_SMOOTHING, DEFAULT_RECOVERY_SPEED,
                DEFAULT_AIM_MULTIPLIER, DEFAULT_CROUCH_MULTIPLIER, sustained);
    }

    /**
     * Backwards-compatible construction of a profile with the four original tuning properties but without
     * {@code kickback_aiming_modifier}; the new property takes its legacy-compatible default of {@code 1.0}.
     */
    public RecoilProfile(double kickbackBlocks, boolean kickbackEnabled, double verticalDegrees,
                         double horizontalLeftDegrees, double horizontalRightDegrees, double smoothing,
                         double recoverySpeed, double aimMultiplier, double crouchMultiplier, Sustained sustained) {
        this(kickbackBlocks, kickbackEnabled, DEFAULT_KICKBACK_AIMING_MODIFIER, verticalDegrees, horizontalLeftDegrees,
                horizontalRightDegrees, smoothing, recoverySpeed, aimMultiplier, crouchMultiplier, sustained);
    }

    /**
     * Resolves the profile of a weapon, applying the documented precedence: nested values first, legacy top-level
     * values second, and the legacy symmetrical {@code horizontal_recoil} only when neither direction is configured.
     *
     * @param definition the weapon definition, may be {@code null}
     * @return the profile, never {@code null}
     */
    public static RecoilProfile of(WeaponDefinition definition) {
        if (definition == null) {
            return NONE;
        }
        return of(definition.recoil(), definition.sustainedFiringRecoil());
    }

    /**
     * Resolves the profile from the two parsed JSON blocks.
     *
     * <p>Separated from {@link #of(WeaponDefinition)} so the resolution rules - absent versus configured zero and the
     * horizontal precedence - can be exercised without a whole weapon definition.</p>
     *
     * @param recoil           the {@code recoil} block, may be {@code null} when the weapon declares none
     * @param sustainedRecoil  the {@code sustained_firing_Recoil} block, may be {@code null}
     * @return the profile, never {@code null}
     */
    public static RecoilProfile of(WeaponDefinition.Recoil recoil, WeaponDefinition.SustainedRecoil sustainedRecoil) {
        Sustained sustained = Sustained.of(sustainedRecoil);
        if (recoil == null) {
            // No recoil object at all: nothing is configured, so kickback stays disabled even if a sustained block
            // happens to be present.
            return new RecoilProfile(0.0, false, 0.0, 0.0, 0.0, sustained);
        }
        // The parser keeps an absent property as null, which is the only place the difference between "absent" and
        // "configured zero" exists. It is carried into the profile explicitly instead of being flattened to 0.0.
        boolean kickbackConfigured = recoil.kickbackAmplitude() != null;
        return new RecoilProfile(
                value(recoil.kickbackAmplitude()),
                kickbackConfigured,
                tuning(recoil.kickbackAimingModifier(), DEFAULT_KICKBACK_AIMING_MODIFIER),
                value(recoil.vertical()),
                recoil.horizontalMagnitude(true),
                recoil.horizontalMagnitude(false),
                tuning(recoil.smoothing(), PlayerRecoilController.DEFAULT_SMOOTHING),
                tuning(recoil.recoverySpeed(), DEFAULT_RECOVERY_SPEED),
                tuning(recoil.aimMultiplier(), DEFAULT_AIM_MULTIPLIER),
                tuning(recoil.crouchMultiplier(), DEFAULT_CROUCH_MULTIPLIER),
                sustained);
    }

    private static double value(Double configured) {
        return configured == null || !Double.isFinite(configured) ? 0.0 : configured;
    }

    /**
     * @param configured the parsed value, may be {@code null} when the weapon does not declare the property
     * @param fallback   the documented default, used instead of a missing or non-numeric value
     * @return the value to hand to the canonical constructor, which applies the range limits
     */
    private static double tuning(Double configured, double fallback) {
        return configured == null || !Double.isFinite(configured) ? fallback : configured;
    }

    /**
     * This profile with all three recoil magnitudes scaled by one factor.
     *
     * <p>Used by a fitted muzzle device (see {@code MuzzleProfile.recoilMultiplier()}): the impulse of one shot is scaled
     * before it reaches any controller, so the factor is applied exactly once and no controller has to know that
     * attachments exist. The tuning values - smoothing, recovery speed, the aim and crouch multipliers - are deliberately
     * left alone: they describe <em>how</em> recoil behaves, not how strong it is.</p>
     */
    /**
     * Scales <em>only</em> the left and right aim offsets, which is what {@code horizontal_recoil_multiplier} means.
     *
     * <p>{@link #scaled(double)} keeps its meaning - every channel at once, as a muzzle device applies it - so the two can be
     * stacked without either one surprising the other: a device that reduces recoil overall and a grip that reduces only the
     * sideways kick apply their own factor to their own channels exactly once.</p>
     *
     * @param factor the multiplier of the horizontal channels; {@code 1.0} or a nonsensical value keeps this profile
     * @return this profile with its horizontal offsets scaled
     */
    public RecoilProfile scaledHorizontal(double factor) {
        if (!Double.isFinite(factor) || factor < 0.0 || factor == 1.0) {
            return this;
        }
        return new RecoilProfile(
                kickbackBlocks,
                kickbackEnabled,
                kickbackAimingModifier,
                verticalDegrees,
                horizontalLeftDegrees * factor,
                horizontalRightDegrees * factor,
                smoothing,
                recoverySpeed,
                aimMultiplier,
                crouchMultiplier,
                sustained);
    }

    /**
     * @param factor the multiplier, {@code 1.0} for no change; non-finite values and values below zero are ignored
     * @return the scaled profile, or this profile when the factor is neutral or unusable
     */
    public RecoilProfile scaled(double factor) {
        if (!Double.isFinite(factor) || factor < 0.0 || factor == 1.0) {
            return this;
        }
        return new RecoilProfile(
                kickbackBlocks * factor,
                kickbackEnabled,
                kickbackAimingModifier,
                verticalDegrees * factor,
                horizontalLeftDegrees * factor,
                horizontalRightDegrees * factor,
                smoothing,
                recoverySpeed,
                aimMultiplier,
                crouchMultiplier,
                sustained);
    }

    static double clamp(double value, double minimum, double maximum) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(minimum, Math.min(maximum, value));
    }

    /**
     * @return whether the weapon-model kickback is active: the property was <em>configured</em> and its amplitude is
     *         greater than zero. A missing property is {@code false}, a configured {@code 0.0} is {@code false}, and no
     *         other recoil setting can turn it on.
     */
    public boolean hasKickback() {
        return kickbackEnabled && kickbackBlocks > 0.0;
    }

    /**
     * The weapon-model displacement of one shot for the player's current stance.
     *
     * <p>This is the <strong>only</strong> place {@code kickback_aiming_modifier} is applied. It scales the backward
     * displacement and nothing else: the camera's vertical and horizontal recoil are produced by
     * {@link #viewRecoilImpulse(Random, boolean, boolean)} and never observe this value. While hip-firing the amplitude is
     * returned unchanged, so a weapon that does not declare the property keeps exactly the kick it had before.</p>
     *
     * @param aiming whether the player is aiming down the sights when the shot is accepted
     * @return the displacement in blocks, {@code 0} when the weapon has no kickback
     */
    public double kickbackBlocks(boolean aiming) {
        if (!hasKickback()) {
            return 0.0;
        }
        return aiming ? kickbackBlocks * kickbackAimingModifier : kickbackBlocks;
    }

    /** @return whether the weapon asks for any player/view angle change. */
    public boolean hasViewRecoil() {
        return verticalDegrees != 0.0 || horizontalLeftDegrees > 0.0 || horizontalRightDegrees > 0.0;
    }

    /** @return whether the weapon declares a sustained firing term that would move it. */
    public boolean hasSustained() {
        return sustained.isActive();
    }

    /** @return whether this profile would do anything at all. */
    public boolean isNeutral() {
        return !hasKickback() && !hasViewRecoil() && !hasSustained();
    }

    /**
     * The factor the per-shot camera impulse is scaled by, for the player's current stance.
     *
     * <p>Aiming applies {@code aim_multiplier}, crouching applies {@code crouch_multiplier}, and when both hold the two
     * are multiplied together - so {@code aim_multiplier 0.6} with {@code crouch_multiplier 0.8} yields {@code 0.48}.
     * Neither multiplier is applied to the weapon-model kickback: that layer uses
     * {@link #kickbackBlocks(boolean)}, where only {@code kickback_aiming_modifier} applies.</p>
     *
     * @param aiming    whether the player is currently aiming down the sights
     * @param crouching whether the player is currently crouching
     * @return the factor in {@code [0, 1]}, {@code 1.0} when neither applies
     */
    public double impulseScale(boolean aiming, boolean crouching) {
        double scale = 1.0;
        if (aiming) {
            scale *= aimMultiplier;
        }
        if (crouching) {
            scale *= crouchMultiplier;
        }
        return scale;
    }

    /**
     * Builds one accepted shot's camera impulse.
     *
     * <p>The magnitude is the existing per-shot value - {@code vertical_recoil} on the pitch channel and the selected
     * horizontal direction on the yaw channel - scaled by {@link #impulseScale(boolean, boolean)}. The direction is drawn
     * once, here, so the impulse is a fixed value from this moment on. The response also carries this weapon's
     * {@code smoothing} and {@link #recoverySeconds() recovery interval}, which is how the tuning properties reach
     * {@link PlayerRecoilController} without that controller having to know anything about profiles.</p>
     *
     * @param random    the client's shot randomness, advanced once per accepted shot
     * @param aiming    whether the player is aiming down the sights at the moment of the shot
     * @param crouching whether the player is crouching at the moment of the shot
     * @return the impulse to apply, never {@code null}
     */
    public ViewRecoilResponse viewRecoilImpulse(Random random, boolean aiming, boolean crouching) {
        double scale = impulseScale(aiming, crouching);
        return new ViewRecoilResponse(verticalDegrees * scale, horizontalDirection(random) * scale, smoothing,
                recoverySeconds());
    }

    /**
     * @return the seconds the accumulated offset of this weapon takes to normalise back to neutral, i.e.
     *         {@link PlayerRecoilController#RECOVERY_SECONDS} divided by {@code recovery_speed}. {@code 1.0} therefore
     *         keeps the baseline {@code 0.8 s}, {@code 0.5} takes {@code 1.6 s} and {@code 2.0} takes {@code 0.4 s}.
     */
    public double recoverySeconds() {
        return PlayerRecoilController.RECOVERY_SECONDS / recoverySpeed;
    }

    /**
     * Picks the signed horizontal offset of one accepted shot.
     *
     * <p>Both directions configured: the side is drawn at random, so sustained fire can walk either way, and the two
     * configured magnitudes stay independent - a weapon whose right value is larger really does recoil harder to the
     * right. Only one configured: that side is always used, so a one-sided configuration always recoils instead of
     * sometimes doing nothing. Neither: no sideways offset. A legacy symmetrical {@code horizontal_recoil} resolves to
     * the same magnitude for both directions before this method is reached.</p>
     *
     * <p>The decision lives here, next to the values it selects between, so the JSON semantics can be tested without a
     * client; {@link WeaponRecoil} only supplies the shot randomness.</p>
     *
     * @param random the client's shot randomness, advanced once per accepted shot; {@code null} selects the rightward
     *               direction when both are configured
     * @return the yaw offset in degrees of one shot, positive to the right and negative to the left
     */
    public double horizontalDirection(Random random) {
        if (horizontalLeftDegrees <= 0.0 && horizontalRightDegrees <= 0.0) {
            return 0.0;
        }
        if (horizontalLeftDegrees <= 0.0) {
            return horizontalRightDegrees;
        }
        if (horizontalRightDegrees <= 0.0) {
            return -horizontalLeftDegrees;
        }
        boolean right = random == null || random.nextBoolean();
        return right ? horizontalRightDegrees : -horizontalLeftDegrees;
    }

    /**
     * The {@code sustained_firing_Recoil} block, resolved for {@link SustainedRecoilController}.
     *
     * <p>Each accepted shot adds one increment to an accumulated weapon displacement and muzzle-up rotation. The
     * channels use the units Point Blank's own {@code GunRecoilAnimationController} consumes, because that is where the
     * schema comes from and where these values were authored:</p>
     * <ul>
     *   <li>the backward channel is a translation on the camera-space pose stack, so it is in <strong>blocks</strong>;</li>
     *   <li>the vertical channel is a translation inside the weapon model's authored space, so it is in
     *   <strong>model units</strong>; the renderer applies the same {@code SCALE / 16} it applies to the geometry;</li>
     *   <li>the pitch channel is Point Blank's <strong>quaternion X component</strong>; it is converted to degrees once,
     *   with {@code 2 * asin(value)}, and then to ARG's muzzle-up convention.</li>
     * </ul>
     *
     * @param positionZIncrement backward weapon displacement per accepted shot, in blocks
     * @param positionZCap       ceiling of the accumulated backward displacement, in blocks
     * @param positionYIncrement vertical weapon displacement per accepted shot, in model units; positive is up
     * @param pitchIncrement     signed quaternion X component per accepted shot; negative raises the muzzle
     * @param aimingModifier     multiplier on sustained recoil at full ADS, in {@code [0, 1]}; missing defaults to
     *                           {@value #DEFAULT_AIMING_MODIFIER}, the previous fixed ADS strength
     * @param sustainedRecoilGlobalStrength per-weapon base strength, in {@code [0, 1]}; missing defaults to
     *                           {@value #DEFAULT_GLOBAL_STRENGTH}
     */
    public record Sustained(double positionZIncrement, double positionZCap, double positionYIncrement,
                            double pitchIncrement, double aimingModifier,
                            double sustainedRecoilGlobalStrength) {

        /**
         * Default {@code aiming_modifier}: the 0.5 sustained multiplier the implementation used before the property
         * existed. A pack that does not declare it therefore keeps its previous ADS relationship.
         */
        public static final double DEFAULT_AIMING_MODIFIER = 0.5;

        /** The strongest accepted ADS modifier. */
        public static final double MAX_AIMING_MODIFIER = 1.0;

        /** The weakest accepted ADS modifier; zero removes sustained recoil at full ADS. */
        public static final double MIN_AIMING_MODIFIER = 0.0;

        /**
         * Default per-weapon sustained strength. This is a fallback for definitions that omit
         * {@code sustained_recoil_global_strength}; it is not a shared runtime value.
         */
        public static final double DEFAULT_GLOBAL_STRENGTH = 0.20;

        /** The strongest accepted per-weapon sustained strength. */
        public static final double MAX_GLOBAL_STRENGTH = 1.0;

        /** The weakest accepted per-weapon sustained strength. */
        public static final double MIN_GLOBAL_STRENGTH = 0.0;

        /** No sustained term, which is what a weapon without the block gets. */
        public static final Sustained NONE = new Sustained(0.0, 0.0, 0.0, 0.0,
                DEFAULT_AIMING_MODIFIER, DEFAULT_GLOBAL_STRENGTH);

        /**
         * Point Blank's default backward cap is eight increments ({@code 0.08 / 0.01}). The same proportion is used when
         * a content pack declares an increment without a cap.
         */
        public static final double BACKWARD_CAP_INCREMENTS = 8.0;

        /**
         * Point Blank's default vertical and pitch caps are four increments ({@code -0.05 / -0.0125} and
         * {@code 0.01 / 0.0025}). The schema has no per-channel cap for these, so the reference proportion is used.
         */
        public static final double SIDE_CAP_INCREMENTS = 4.0;

        /** The largest accumulated backward displacement any configuration may reach, in blocks. */
        public static final double MAX_POSITION_Z_CAP = 1.0;

        /** Safety bound on the vertical channel: one block-equivalent of model units. */
        public static final double MAX_POSITION_Y_MODEL_UNITS = 16.0;

        /** A quaternion component must stay inside {@code [-1, 1]} for {@code 2 * asin(value)} to be real. */
        public static final double MAX_QUATERNION_COMPONENT = 1.0;

        public Sustained {
            positionZIncrement = clampValue(positionZIncrement, 0.0, MAX_POSITION_Z_CAP);
            positionZCap = clampValue(positionZCap, 0.0, MAX_POSITION_Z_CAP);
            positionYIncrement = clampValue(positionYIncrement, -MAX_POSITION_Y_MODEL_UNITS,
                    MAX_POSITION_Y_MODEL_UNITS);
            pitchIncrement = clampValue(pitchIncrement, -MAX_QUATERNION_COMPONENT, MAX_QUATERNION_COMPONENT);
            aimingModifier = clampValue(aimingModifier, MIN_AIMING_MODIFIER, MAX_AIMING_MODIFIER);
            sustainedRecoilGlobalStrength = clampValue(sustainedRecoilGlobalStrength,
                    MIN_GLOBAL_STRENGTH, MAX_GLOBAL_STRENGTH);
        }

        public Sustained(double positionZIncrement, double positionZCap, double positionYIncrement,
                         double pitchIncrement) {
            this(positionZIncrement, positionZCap, positionYIncrement, pitchIncrement,
                    DEFAULT_AIMING_MODIFIER, DEFAULT_GLOBAL_STRENGTH);
        }

        public Sustained(double positionZIncrement, double positionZCap, double positionYIncrement,
                         double pitchIncrement, double aimingModifier) {
            this(positionZIncrement, positionZCap, positionYIncrement, pitchIncrement, aimingModifier,
                    DEFAULT_GLOBAL_STRENGTH);
        }

        /**
         * Local clamp for the nested record's own construction.
         *
         * <p>Deliberately not the outer {@link RecoilProfile#clamp(double, double, double)}: calling an outer static method
         * from this constructor would make loading {@code Sustained} initialize its enclosing record, whose
         * {@link RecoilProfile#NONE} reads {@code Sustained.NONE} while that field is still being assigned. The resulting
         * circular initialisation yields a neutral profile whose sustained term is {@code null}. Keeping this helper inside
         * the nested record removes that cycle.</p>
         */
        private static double clampValue(double value, double minimum, double maximum) {
            if (!Double.isFinite(value)) {
                return 0.0;
            }
            return Math.max(minimum, Math.min(maximum, value));
        }

        /**
         * @param configured the parsed block, may be {@code null}
         * @return the sanitised block, never {@code null}
         */
        public static Sustained of(WeaponDefinition.SustainedRecoil configured) {
            if (configured == null) {
                return NONE;
            }
            double zIncrement = finite(configured.positionZIncrement());
            double zCap = finite(configured.positionZCap());
            if (zIncrement > 0.0 && configured.positionZCap() == null) {
                // An increment without a cap keeps a bounded value instead of climbing forever. An explicitly configured
                // zero remains zero: it is a deliberate disable, not a missing property.
                zCap = Math.min(MAX_POSITION_Z_CAP, zIncrement * BACKWARD_CAP_INCREMENTS);
            }
            return new Sustained(zIncrement, zCap, finite(configured.positionYIncrement()),
                    finite(configured.pitchIncrement()), aimingModifier(configured.aimingModifier()),
                    globalStrength(configured.sustainedRecoilGlobalStrength()));
        }

        /**
         * @param configured the parsed {@code aiming_modifier}, may be {@code null}
         * @return the sanitised value: the legacy 0.5 default when absent/non-numeric, otherwise clamped to [0, 1]
         */
        private static double aimingModifier(Double configured) {
            if (configured == null || !Double.isFinite(configured)) {
                return DEFAULT_AIMING_MODIFIER;
            }
            return clampValue(configured, MIN_AIMING_MODIFIER, MAX_AIMING_MODIFIER);
        }

        /**
         * @param configured the parsed {@code sustained_recoil_global_strength}, may be {@code null}
         * @return the sanitised per-weapon strength: 0.20 when absent/invalid, otherwise clamped to [0, 1]
         */
        private static double globalStrength(Double configured) {
            if (configured == null || !Double.isFinite(configured)) {
                return DEFAULT_GLOBAL_STRENGTH;
            }
            return clampValue(configured, MIN_GLOBAL_STRENGTH, MAX_GLOBAL_STRENGTH);
        }

        private static double finite(Double configured) {
            return configured == null || !Double.isFinite(configured) ? 0.0 : configured;
        }

        /** @return whether this block would move the weapon at all. */
        public boolean isActive() {
            return positionZIncrement != 0.0 || positionYIncrement != 0.0 || pitchIncrement != 0.0;
        }

        /**
         * @return the ceiling of the accumulated vertical offset, in model units; never negative
         */
        public double positionYCap() {
            return Math.abs(positionYIncrement) * SIDE_CAP_INCREMENTS;
        }

        /**
         * Converts the authored quaternion component to the muzzle-up rotation of one accepted shot.
         *
         * <p>Point Blank passes the configured value directly as the X component of
         * {@code new Quaternionf(pitch, yaw, roll, 1.0)}. A quaternion component is {@code sin(angle / 2)}, so the
         * equivalent ARG rotation is {@code 2 * asin(value)}. The result is then negated because ARG content writes a
         * negative {@code pitchIncrement} for muzzle rise, while a positive quaternion X is a clockwise rotation around
         * the camera X axis.</p>
         *
         * @return muzzle-up rotation per accepted shot, in degrees; negative means muzzle down
         */
        public double pitchDegrees() {
            double component = Math.max(-MAX_QUATERNION_COMPONENT,
                    Math.min(MAX_QUATERNION_COMPONENT, pitchIncrement));
            return -Math.toDegrees(2.0 * Math.asin(component));
        }

        /**
         * @return the ceiling of the accumulated muzzle-up rotation, in degrees; never negative
         */
        public double pitchCapDegrees() {
            return Math.abs(pitchDegrees()) * SIDE_CAP_INCREMENTS;
        }
    }
}
