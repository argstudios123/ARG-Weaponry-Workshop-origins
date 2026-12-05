package com.arg_studios.arg_weaponry.weapon.effects;

/**
 * A hard particle budget for one shot or one client tick.
 *
 * <p>Automatic weapons can request many impacts per second, and a shotgun can request several rays per trigger pull. The
 * budget turns "as many as the configuration asks for" into "at most this many", which is the only reliable way to keep
 * a high fire rate from filling the particle engine. The class is intentionally trivial and allocation-free on the hot
 * path; it is not thread-safe because it is only ever used on one game thread.</p>
 */
public final class EffectBudget {

    /** The default number of particles one client tick may spawn for this feature. */
    public static final int DEFAULT_MAX_PARTICLES_PER_TICK = 256;

    private final int maximum;
    private int used;

    /**
     * @param maximum the number of particles this budget allows; negative values are treated as zero
     */
    public EffectBudget(int maximum) {
        this.maximum = Math.max(0, maximum);
    }

    /** @return the number of particles still available. */
    public int remaining() {
        return Math.max(0, maximum - used);
    }

    /** @return how many particles have been consumed. */
    public int used() {
        return used;
    }

    /** @return whether the budget is exhausted. */
    public boolean exhausted() {
        return remaining() <= 0;
    }

    /**
     * Consumes up to {@code requested} particles.
     *
     * @param requested how many the caller would like to spawn
     * @return how many it may actually spawn, never more than {@link #remaining()}
     */
    public int consumeUpTo(int requested) {
        if (requested <= 0) {
            return 0;
        }
        int granted = Math.min(requested, remaining());
        used += granted;
        return granted;
    }

    /**
     * Consumes the whole request or nothing.
     *
     * @param requested the number of particles an effect needs as a unit
     * @return {@code true} when the whole request fitted and was consumed
     */
    public boolean tryConsume(int requested) {
        if (requested <= 0) {
            return true;
        }
        if (requested > remaining()) {
            return false;
        }
        used += requested;
        return true;
    }

    /** Restores the full budget; called when the tick or the shot it belongs to ends. */
    public void reset() {
        used = 0;
    }
}
