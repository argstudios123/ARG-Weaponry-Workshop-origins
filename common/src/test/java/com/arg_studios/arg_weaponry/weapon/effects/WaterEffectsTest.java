package com.arg_studios.arg_weaponry.weapon.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The water trail budget arithmetic. */
class WaterEffectsTest {

    private static ParticleSpec bubble(int count) {
        return new ParticleSpec(true, "arg_pack:underwater_bubble", count, 0.1D, 0.02D, 1.0D, 0, -0.02D, 0.98D,
                ParticleSpec.Animation.AGE);
    }

    @Test
    void theSpawnPointLimitFollowsTheDistanceInterval() {
        WaterEffects.UnderwaterTrail trail = new WaterEffects.UnderwaterTrail(true, bubble(2), 64, 32.0D, 2.0D);

        assertEquals(16, trail.spawnPointLimit(32.0D));
    }

    @Test
    void theTrailLengthIsClampedToTheConfiguredMaximum() {
        WaterEffects.UnderwaterTrail trail = new WaterEffects.UnderwaterTrail(true, bubble(1), 64, 32.0D, 2.0D);

        assertEquals(16, trail.spawnPointLimit(10_000.0D), "the sample must stop at max_trail_length");
    }

    @Test
    void theParticleBudgetCapsTheSpawnPoints() {
        WaterEffects.UnderwaterTrail trail = new WaterEffects.UnderwaterTrail(true, bubble(4), 8, 32.0D, 1.0D);

        assertEquals(2, trail.spawnPointLimit(32.0D), "two points of four particles fit an eight-particle budget");
    }

    @Test
    void aDisabledTrailProducesNoPoints() {
        WaterEffects.UnderwaterTrail trail = new WaterEffects.UnderwaterTrail(false, bubble(2), 64, 32.0D, 2.0D);

        assertEquals(0, trail.spawnPointLimit(32.0D));
    }

    @Test
    void anOutOfRangeIntervalFallsBackToTheDefault() {
        WaterEffects.UnderwaterTrail trail = new WaterEffects.UnderwaterTrail(true, bubble(1), 64, 32.0D, 0.0D);

        assertEquals(WaterEffects.DEFAULT_SPAWN_INTERVAL, trail.spawnInterval());
    }

    @Test
    void theDefaultsMatchTheShippedDocument() {
        WaterEffects defaults = WaterEffects.defaults();

        assertTrue(defaults.enabled());
        assertEquals("arg_pack:water_foam", defaults.surfaceImpact().foam().particle());
        assertEquals("arg_pack:water_splash", defaults.surfaceImpact().splash().particle());
        assertEquals("arg_pack:water_droplet", defaults.surfaceImpact().droplets().particle());
        assertEquals("arg_pack:underwater_bubble", defaults.underwaterTrail().bubble().particle());
        assertEquals(32, defaults.underwaterTrail().maxParticlesPerShot());
        assertEquals(24.0D, defaults.underwaterTrail().maxTrailLength());
        assertEquals(1.5D, defaults.underwaterTrail().spawnInterval());
    }

    @Test
    void aDocumentCanDisableTheSurfaceImpactIndependentlyOfTheTrail() {
        WaterEffects water = new WaterEffects(true,
                new WaterEffects.SurfaceImpact(false, ParticleSpec.NONE, ParticleSpec.NONE, ParticleSpec.NONE),
                new WaterEffects.UnderwaterTrail(true, bubble(1), 64, 32.0D, 2.0D));

        assertFalse(water.surfaceImpact().enabled());
        assertTrue(water.underwaterTrail().enabled());
    }
}
