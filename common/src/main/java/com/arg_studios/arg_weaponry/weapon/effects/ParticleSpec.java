package com.arg_studios.arg_weaponry.weapon.effects;

/**
 * One completely resolved particle spawn recipe.
 *
 * <p>This is the value the effect resolver returns and the value the client eventually spawns. It is immutable and
 * free of Minecraft types, so the whole resolution chain can be verified headlessly. Every numeric value is clamped by
 * the compact constructor instead of being rejected: a content pack that writes a slightly out-of-range value still gets
 * a usable effect, and the parser reports the finding.</p>
 *
 * <p>{@link #particle()} is a <em>particle identifier</em>, never a registered Java type. The client resolves it against
 * its own registries, which is what lets a gunpack name one of its own particle types without the server having to hold
 * a reference to it.</p>
 *
 * @param enabled   whether this recipe may spawn anything
 * @param particle  the particle identifier, for example {@code arg_pack:bullet_impact} or {@code minecraft:block}
 * @param count     how many particles one spawn point produces
 * @param spread    positional jitter in blocks, applied on all three axes
 * @param velocity  initial speed along the surface normal, in blocks per tick
 * @param scale     the quad size multiplier
 * @param lifetime  the particle lifetime in ticks; {@code 0} means "the provider's default"
 * @param gravity   downward acceleration per tick; a negative value rises (vanilla water-drop convention)
 * @param friction  per-tick velocity damping factor
 * @param animation how the sprite is selected over the particle's life
 */
public record ParticleSpec(boolean enabled, String particle, int count, double spread, double velocity, double scale,
                           int lifetime, double gravity, double friction, Animation animation) {

    /** The largest number of particles a single spawn point may produce. */
    public static final int MAX_COUNT = 64;

    /** The largest positional jitter, in blocks. */
    public static final double MAX_SPREAD = 8.0D;

    /** The largest initial speed, in blocks per tick. */
    public static final double MAX_VELOCITY = 8.0D;

    /** The smallest accepted scale; matches {@code ScalableParticleOptionsBase}. */
    public static final double MIN_SCALE = 0.01D;

    /** The largest accepted scale; matches {@code ScalableParticleOptionsBase}. */
    public static final double MAX_SCALE = 4.0D;

    /** The longest configurable lifetime, in ticks. */
    public static final int MAX_LIFETIME = 200;

    /** The largest accepted magnitude of the gravity factor; a negative value makes a particle rise. */
    public static final double MAX_GRAVITY = 4.0D;

    /** The documented default lifetime, in ticks, when the provider decides. */
    public static final int DEFAULT_LIFETIME = 12;

    /** The documented default spread, in blocks. */
    public static final double DEFAULT_SPREAD = 0.1D;

    /** The documented default velocity, in blocks per tick. */
    public static final double DEFAULT_VELOCITY = 0.1D;

    /** The documented default scale. */
    public static final double DEFAULT_SCALE = 1.0D;

    /** The documented default gravity: a recipe that omits it falls like a vanilla water drop. */
    public static final double DEFAULT_GRAVITY = 0.06D;

    /** The documented default friction. */
    public static final double DEFAULT_FRICTION = 0.98D;

    /** A recipe that spawns nothing. */
    public static final ParticleSpec NONE = new ParticleSpec(false, null, 0, 0.0D, 0.0D, 1.0D, 0, 0.0D,
            DEFAULT_FRICTION, Animation.AGE);

    public ParticleSpec {
        particle = particle == null || particle.isBlank() ? null : particle;
        count = clamp(count, 0, MAX_COUNT);
        spread = clamp(spread, 0.0D, MAX_SPREAD, DEFAULT_SPREAD);
        velocity = clamp(velocity, 0.0D, MAX_VELOCITY, DEFAULT_VELOCITY);
        scale = clamp(scale, MIN_SCALE, MAX_SCALE, DEFAULT_SCALE);
        lifetime = clamp(lifetime, 0, MAX_LIFETIME);
        gravity = clamp(gravity, -MAX_GRAVITY, MAX_GRAVITY, DEFAULT_GRAVITY);
        friction = clamp(friction, 0.0D, 1.0D, DEFAULT_FRICTION);
        animation = animation == null ? Animation.AGE : animation;
    }

    /**
     * @return whether this recipe can actually produce a particle today: it is enabled, it names a particle and it asks
     *         for at least one particle
     */
    public boolean isUsable() {
        return enabled && particle != null && count > 0;
    }

    /**
     * @param enabled the new enabled flag
     * @return the same recipe with a different {@link #enabled()} flag
     */
    public ParticleSpec withEnabled(boolean enabled) {
        return new ParticleSpec(enabled, particle, count, spread, velocity, scale, lifetime, gravity, friction, animation);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max, double fallback) {
        if (!Double.isFinite(value)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    /** How a sprite-based particle selects its frame. */
    public enum Animation {

        /** Advance through the sprite list with the particle's age; the classic animated look. */
        AGE,

        /** Pick one sprite at spawn and keep it; the closest analogue of vanilla's {@code SingleQuadParticle}. */
        RANDOM,

        /** Always use the first sprite. */
        FIRST;

        /**
         * @param key the JSON value
         * @return the matching mode, or {@code null} when the key is unknown
         */
        public static Animation fromJson(String key) {
            if (key == null) {
                return null;
            }
            for (Animation animation : values()) {
                if (animation.name().toLowerCase(java.util.Locale.ROOT).equals(key)) {
                    return animation;
                }
            }
            return null;
        }
    }
}
