package com.arg_studios.arg_weaponry.weapon.dynamiccrosshair;

public final class DynamicCrosshairSpread {

    private double movement;
    private double sprint;
    private double airborne;
    private double firing;
    private double firingTarget;
    private int pendingShots;

    /** Records one accepted shot; the impulse is applied by the next {@link #update}. */
    public void onShot() {
        if (this.pendingShots < Integer.MAX_VALUE) {
            this.pendingShots++;
        }
    }

    /**
     * Advances the animation with the Java defaults, i.e. the shipped feel.
     *
     * @param seconds         the frame time in seconds; negative or non-finite values advance nothing
     * @param sprinting       whether the player is sprinting
     * @param airborne        whether the player is jumping or falling
     * @param horizontalSpeed the player's horizontal speed, in blocks per tick
     * @param spreadScale     the weapon's spread scale, relative to {@link DynamicCrosshairDefaults#SPREAD_REFERENCE}
     */
    public void update(double seconds, boolean sprinting, boolean airborne, double horizontalSpeed,
                       double spreadScale) {
        update(seconds, sprinting, airborne, horizontalSpeed, spreadScale, DynamicCrosshairConfig.defaults());
    }

    /**
     * Advances the animation.
     *
     * <p>The distances come from the weapon's resolved configuration, so a pack that authors its own expansions opens the arms
     * by its own amounts while the shape of the motion stays the same. Inertia only scales the response times, never the
     * distances: a heavy crosshair reaches the same gap after the same movement, it just takes longer to get there.</p>
     *
     * @param seconds         the frame time in seconds; negative or non-finite values advance nothing
     * @param sprinting       whether the player is sprinting
     * @param airborne        whether the player is jumping or falling
     * @param horizontalSpeed the player's horizontal speed, in blocks per tick
     * @param spreadScale     the weapon's spread scale, relative to {@link DynamicCrosshairDefaults#SPREAD_REFERENCE}
     * @param config          the held weapon's resolved crosshair configuration
     */
    public void update(double seconds, boolean sprinting, boolean airborne, double horizontalSpeed,
                       double spreadScale, DynamicCrosshairConfig config) {
        DynamicCrosshairConfig tuning = config == null ? DynamicCrosshairConfig.defaults() : config;
        double step = Double.isFinite(seconds)
                ? Math.max(0.0D, Math.min(seconds, DynamicCrosshairDefaults.MAX_FRAME_SECONDS))
                : 0.0D;
        double scale = clamp(spreadScale, DynamicCrosshairDefaults.MIN_SPREAD_SCALE,
                DynamicCrosshairDefaults.MAX_SPREAD_SCALE);
        double speed = Double.isFinite(horizontalSpeed) ? Math.max(0.0D, horizontalSpeed) : 0.0D;
        double speedFactor = Math.min(DynamicCrosshairDefaults.MAX_SPEED_FACTOR,
                speed / DynamicCrosshairDefaults.WALK_SPEED);
        double inertia = inertiaFactor(tuning.dynamicInertia());
        double maxFiring = tuning.maxFiringExpansion();

        double movementTarget = tuning.movementExpansion() * speedFactor * scale;
        double sprintTarget = sprinting && speed > DynamicCrosshairDefaults.SPRINT_SPEED_THRESHOLD
                ? tuning.sprintExpansion() * scale
                : 0.0D;
        double airborneTarget = airborne ? tuning.airborneExpansion() : 0.0D;

        this.movement = respond(this.movement, movementTarget, step, inertia);
        this.sprint = respond(this.sprint, sprintTarget, step, inertia);
        this.airborne = respond(this.airborne, airborneTarget, step, inertia);

        // The recovery runs first and the impulses land after it, so the frame a shot happens on shows an undecayed kick.
        double recoveryTau = DynamicCrosshairDefaults.FIRING_RECOVERY_RESPONSE * inertia;
        this.firingTarget = approach(this.firingTarget, 0.0D, step, recoveryTau);
        if (this.pendingShots > 0) {
            double impulse = tuning.firingExpansion() * scale * Math.min(this.pendingShots, 4);
            this.firingTarget = Math.min(maxFiring, this.firingTarget + impulse);
            this.pendingShots = 0;
        }
        // The attack is deliberately not scaled by inertia: a round leaving the barrel must stay crisp feedback, while the fade
        // after it - the part a heavy crosshair should truly slow - follows the configured weight.
        this.firing = Math.min(maxFiring,
                follow(this.firing, this.firingTarget, step, DynamicCrosshairDefaults.FIRING_ATTACK_RESPONSE,
                        recoveryTau));
    }

    /** @return the total expansion, in GUI pixels */
    public double expansion() {
        return this.movement + this.sprint + this.airborne + this.firing;
    }

    /** @return the movement channel, in GUI pixels */
    public double movementExpansion() {
        return this.movement;
    }

    /** @return the sprint channel, in GUI pixels */
    public double sprintExpansion() {
        return this.sprint;
    }

    /** @return the airborne channel, in GUI pixels */
    public double airborneExpansion() {
        return this.airborne;
    }

    /** @return the firing channel, in GUI pixels */
    public double firingExpansion() {
        return this.firing;
    }

    /** @return where the firing channel is heading, in GUI pixels; always at least {@link #firingExpansion()} */
    public double firingTargetExpansion() {
        return this.firingTarget;
    }

    /** @return how many shots are waiting for the next update */
    public int pendingShots() {
        return this.pendingShots;
    }

    /** Returns every channel to rest, so the crosshair reappears at its tightest. */
    public void reset() {
        this.movement = 0.0D;
        this.sprint = 0.0D;
        this.airborne = 0.0D;
        this.firing = 0.0D;
        this.firingTarget = 0.0D;
        this.pendingShots = 0;
    }

    /**
     * Maps an inertia to the multiplier applied to every response time of the animation.
     *
     * <p>The mapping is deliberately linear and anchored, not a blanket stretch of every duration:
     * {@code factor = 1 + (inertia - NEUTRAL_INERTIA) * INERTIA_RESPONSE_STEP}. With the shipped constants that gives</p>
     * <table>
     *   <caption>Inertia to response factor</caption>
     *   <tr><td>inertia 0</td><td>0.5x</td><td>expansion 0.04 s, recovery 0.12 s</td><td>light and quick</td></tr>
     *   <tr><td>inertia 2</td><td>1.0x</td><td>expansion 0.08 s, recovery 0.24 s</td><td>the shipped feel</td></tr>
     *   <tr><td>inertia 5</td><td>1.75x</td><td>expansion 0.14 s, recovery 0.42 s</td><td>heavy and slow</td></tr>
     * </table>
     * <p>Only the speeds scale: the distances a weapon authors stay exactly as written, and because every response is still an
     * exponential approach the motion stays frame-rate independent and monotone at any inertia. Anisotropy is preserved too - the
     * expansion factor always stays below the recovery factor, so opening is still quicker than closing at every step. The one
     * response this mapping does not touch is the firing attack: the moment a round lands must stay crisp at every weight, so
     * only the kick's fade (and the arms' own motion) becomes heavier.</p>
     *
     * @param inertia the configured inertia, {@code 0..5}
     * @return the multiplier for the response times, bounded to the documented range
     */
    static double inertiaFactor(double inertia) {
        double requested = Double.isFinite(inertia) ? inertia : DynamicCrosshairDefaults.DYNAMIC_INERTIA;
        double clamped = Math.max(DynamicCrosshairConfig.MIN_INERTIA,
                Math.min(DynamicCrosshairConfig.MAX_INERTIA, requested));
        return 1.0D + (clamped - DynamicCrosshairDefaults.NEUTRAL_INERTIA)
                * DynamicCrosshairDefaults.INERTIA_RESPONSE_STEP;
    }

    /**
     * Moves one positional channel a fraction of the remaining distance, using the response speed that matches its direction.
     *
     * @param current the current value
     * @param target  the value to approach
     * @param seconds the frame time, in seconds
     * @param inertia the inertia multiplier of the response times
     * @return the new value, which lies between {@code current} and {@code target}
     */
    static double respond(double current, double target, double seconds, double inertia) {
        double smoothing = (target > current
                ? DynamicCrosshairDefaults.EXPANSION_RESPONSE
                : DynamicCrosshairDefaults.RECOVERY_RESPONSE) * inertia;
        return approach(current, target, seconds, smoothing);
    }

    /**
     * Moves a channel a fraction of the remaining distance.
     *
     * @param current   the current value
     * @param target    the value to approach
     * @param seconds   the frame time, in seconds
     * @param smoothing the time constant; a larger value is slower
     * @return the new value, which never passes the target
     */
    static double approach(double current, double target, double seconds, double smoothing) {
        if (seconds <= 0.0D || smoothing <= 0.0D) {
            return current;
        }
        double factor = 1.0D - Math.exp(-seconds / smoothing);
        return current + (target - current) * factor;
    }

    /**
     * Chases a target that is itself decaying, in closed form, so the result is independent of the frame time.
     *
     * <p>The target falls as {@code target * e^(-t / decay)} while the channel follows it with {@code dD/dt = (T - D) / attack}.
     * Solving that over one frame gives {@code D' = D * b + A * (a - b)} with {@code a = e^(-dt/decay)},
     * {@code b = e^(-dt/attack)} and {@code A = target * decay / (decay - attack)}; the expression is used directly instead of
     * being stepped, which is what keeps a burst identical at 20 and at 144 frames per second.</p>
     *
     * @param shown   the current channel value
     * @param target  the decaying value the channel follows
     * @param seconds the frame time, in seconds
     * @param attack  the time constant of the follow
     * @param decay   the time constant of the target's decay
     * @return the new channel value
     */
    static double follow(double shown, double target, double seconds, double attack, double decay) {
        if (seconds <= 0.0D) {
            return shown;
        }
        if (attack <= 0.0D) {
            return target;
        }
        if (decay <= 0.0D || Math.abs(decay - attack) < 1.0E-6D) {
            // The two rates coincide, so the closed form would divide by zero; a plain approach is the same curve here.
            return approach(shown, target, seconds, attack);
        }
        double decayed = Math.exp(-seconds / decay);
        double chased = Math.exp(-seconds / attack);
        double amplitude = target * decay / (decay - attack);
        return chased * shown + amplitude * (decayed - chased);
    }

    private static double clamp(double value, double min, double max) {
        double finite = Double.isFinite(value) ? value : 1.0D;
        return Math.max(min, Math.min(max, finite));
    }
}
