package com.arg_studios.arg_weaponry.weapon.effects;

/**
 * The lava surface impact configuration.
 *
 * <p>Lava has no underwater-trail equivalent: a projectile that enters lava is destroyed by the game long before a trail
 * would be visible, and adding one would spawn particles that no player can see. Only the foam disk, the animated splash,
 * its individual droplets and the optional smoke are modelled.</p>
 *
 * @param enabled       whether lava effects are enabled at all
 * @param surfaceImpact the surface impact configuration
 */
public record LavaEffects(boolean enabled, SurfaceImpact surfaceImpact) {

    public LavaEffects {
        surfaceImpact = surfaceImpact == null ? SurfaceImpact.DISABLED : surfaceImpact;
    }

    /** @return the documented default configuration. */
    public static LavaEffects defaults() {
        return new LavaEffects(true,
                new SurfaceImpact(true,
                        new ParticleSpec(true, "arg_pack:lava_foam", 1, 0.0D, 0.0D, 1.6D, 22, 0.0D,
                                1.0D, ParticleSpec.Animation.FIRST),
                        new ParticleSpec(true, "arg_pack:lava_splash", 1, 0.02D, 0.0D, 2.7D, 16, 0.0D,
                                1.0D, ParticleSpec.Animation.AGE),
                        new ParticleSpec(true, "arg_pack:lava_droplet", 8, 0.20D, 0.24D, 0.72D, 18, 0.075D,
                                0.985D, ParticleSpec.Animation.RANDOM),
                        ParticleSpec.NONE));
    }

    /**
     * @param enabled  whether the surface impact is enabled
     * @param foam     the flat foam disk left on the surface; one particle per impact
     * @param splash   the animated molten splash recipe
     * @param droplets the individual droplets thrown out by the splash
     * @param smoke    the optional smoke recipe
     */
    public record SurfaceImpact(boolean enabled, ParticleSpec foam, ParticleSpec splash, ParticleSpec droplets,
                                ParticleSpec smoke) {

        /** A surface impact that spawns nothing. */
        public static final SurfaceImpact DISABLED =
                new SurfaceImpact(false, ParticleSpec.NONE, ParticleSpec.NONE, ParticleSpec.NONE, ParticleSpec.NONE);

        public SurfaceImpact {
            foam = foam == null ? ParticleSpec.NONE : foam;
            splash = splash == null ? ParticleSpec.NONE : splash;
            droplets = droplets == null ? ParticleSpec.NONE : droplets;
            smoke = smoke == null ? ParticleSpec.NONE : smoke;
        }
    }
}
