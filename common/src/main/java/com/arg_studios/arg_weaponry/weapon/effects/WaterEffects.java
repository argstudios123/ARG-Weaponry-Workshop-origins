package com.arg_studios.arg_weaponry.weapon.effects;

/**
 * The water impact and underwater-trail configuration.
 *
 * <p>{@link UnderwaterTrail#spawnInterval()} is a <strong>distance</strong>: the number of blocks of travel between two
 * bubble spawn points. It is deliberately not a tick interval, because a tick interval would make a fast projectile skip
 * most of its underwater path while a slow one produced a dense cloud.</p>
 *
 * @param enabled       whether water effects are enabled at all
 * @param surfaceImpact the air-to-water surface impact configuration
 * @param underwaterTrail the underwater bubble trail configuration
 */
public record WaterEffects(boolean enabled, SurfaceImpact surfaceImpact, UnderwaterTrail underwaterTrail) {

    /** The documented default maximum particle budget of one trail. */
    public static final int DEFAULT_MAX_PARTICLES_PER_SHOT = 32;

    /** The documented default maximum sampled trail length, in blocks. */
    public static final double DEFAULT_MAX_TRAIL_LENGTH = 24.0D;

    /** The documented default distance between two bubble spawn points, in blocks. */
    public static final double DEFAULT_SPAWN_INTERVAL = 1.5D;

    /** The largest accepted particle budget of one trail. */
    public static final int MAX_PARTICLES_PER_SHOT = 256;

    /** The longest accepted trail length, in blocks. */
    public static final double MAX_TRAIL_LENGTH = 128.0D;

    /** The smallest accepted spawn interval, in blocks. */
    public static final double MIN_SPAWN_INTERVAL = 0.1D;

    /** The largest accepted spawn interval, in blocks. */
    public static final double MAX_SPAWN_INTERVAL = 32.0D;

    public WaterEffects {
        surfaceImpact = surfaceImpact == null ? SurfaceImpact.DISABLED : surfaceImpact;
        underwaterTrail = underwaterTrail == null ? UnderwaterTrail.DISABLED : underwaterTrail;
    }

    /** @return the documented default configuration. */
    public static WaterEffects defaults() {
        return new WaterEffects(true,
                new SurfaceImpact(true,
                        new ParticleSpec(true, "arg_pack:water_foam", 1, 0.0D, 0.0D, 1.6D, 22, 0.0D,
                                1.0D, ParticleSpec.Animation.FIRST),
                        new ParticleSpec(true, "arg_pack:water_splash", 1, 0.02D, 0.0D, 2.8D, 16, 0.0D,
                                1.0D, ParticleSpec.Animation.AGE),
                        new ParticleSpec(true, "arg_pack:water_droplet", 10, 0.22D, 0.30D, 0.65D, 16, 0.05D,
                                0.985D, ParticleSpec.Animation.RANDOM)),
                new UnderwaterTrail(true,
                        new ParticleSpec(true, "arg_pack:underwater_bubble", 1, 0.02D, 0.02D, 0.35D, 18, -0.002D,
                                0.9D, ParticleSpec.Animation.RANDOM),
                        DEFAULT_MAX_PARTICLES_PER_SHOT, DEFAULT_MAX_TRAIL_LENGTH, DEFAULT_SPAWN_INTERVAL));
    }

    /**
     * @param enabled          whether the surface impact is enabled
     * @param foam             the flat foam disk left on the surface; one particle per impact
     * @param splash           the animated splash recipe
     * @param droplets         the individual droplets thrown out by the splash
     */
    public record SurfaceImpact(boolean enabled, ParticleSpec foam, ParticleSpec splash, ParticleSpec droplets) {

        /** A surface impact that spawns nothing. */
        public static final SurfaceImpact DISABLED =
                new SurfaceImpact(false, ParticleSpec.NONE, ParticleSpec.NONE, ParticleSpec.NONE);

        public SurfaceImpact {
            foam = foam == null ? ParticleSpec.NONE : foam;
            splash = splash == null ? ParticleSpec.NONE : splash;
            droplets = droplets == null ? ParticleSpec.NONE : droplets;
        }
    }

    /**
     * @param enabled             whether the trail is enabled
     * @param bubble              the bubble recipe; its lifetime and gravity decide how the bubbles behave
     * @param maxParticlesPerShot the hard particle budget of one shot's trail
     * @param maxTrailLength      the maximum sampled trajectory length, in blocks
     * @param spawnInterval       the distance between two spawn points, in blocks
     */
    public record UnderwaterTrail(boolean enabled, ParticleSpec bubble, int maxParticlesPerShot,
                                  double maxTrailLength, double spawnInterval) {

        /** A trail that spawns nothing. */
        public static final UnderwaterTrail DISABLED =
                new UnderwaterTrail(false, ParticleSpec.NONE, 0, 0.0D, DEFAULT_SPAWN_INTERVAL);

        public UnderwaterTrail {
            bubble = bubble == null ? ParticleSpec.NONE : bubble;
            maxParticlesPerShot = Math.max(0, Math.min(MAX_PARTICLES_PER_SHOT, maxParticlesPerShot));
            maxTrailLength = Double.isFinite(maxTrailLength)
                    ? Math.max(0.0D, Math.min(MAX_TRAIL_LENGTH, maxTrailLength))
                    : DEFAULT_MAX_TRAIL_LENGTH;
            spawnInterval = Double.isFinite(spawnInterval) && spawnInterval >= MIN_SPAWN_INTERVAL
                    ? Math.min(MAX_SPAWN_INTERVAL, spawnInterval)
                    : DEFAULT_SPAWN_INTERVAL;
        }

        /**
         * @param trailLength the length of the underwater sub-segment, in blocks
         * @return the number of spawn points this segment may produce, never more than the particle budget allows
         */
        public int spawnPointLimit(double trailLength) {
            if (!enabled || !bubble.isUsable() || maxParticlesPerShot <= 0 || maxTrailLength <= 0.0D) {
                return 0;
            }
            double usableLength = Math.min(Math.max(0.0D, trailLength), maxTrailLength);
            int pointBudget = maxParticlesPerShot / Math.max(1, bubble.count());
            return Math.max(0, Math.min(pointBudget, (int) Math.floor(usableLength / spawnInterval)));
        }
    }
}
