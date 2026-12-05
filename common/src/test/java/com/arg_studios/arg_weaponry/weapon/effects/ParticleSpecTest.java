package com.arg_studios.arg_weaponry.weapon.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The resolved particle recipe and its overlay behaviour. */
class ParticleSpecTest {

    @Test
    void aRecipeWithoutAParticleIsNotUsable() {
        ParticleSpec spec = new ParticleSpec(true, null, 4, 0.1D, 0.1D, 1.0D, 0, 0.0D, 0.98D,
                ParticleSpec.Animation.AGE);

        assertFalse(spec.isUsable());
    }

    @Test
    void aDisabledRecipeIsNotUsable() {
        assertFalse(new ParticleSpec(false, "arg_pack:bullet_impact", 4, 0.1D, 0.1D, 1.0D, 0, 0.0D, 0.98D,
                ParticleSpec.Animation.AGE).isUsable());
    }

    @Test
    void outOfRangeValuesAreClampedInsteadOfRejected() {
        ParticleSpec spec = new ParticleSpec(true, "arg_pack:x", 10_000, 100.0D, 100.0D, 100.0D, 10_000, 100.0D,
                4.0D, ParticleSpec.Animation.AGE);

        assertEquals(ParticleSpec.MAX_COUNT, spec.count());
        assertEquals(ParticleSpec.MAX_SPREAD, spec.spread());
        assertEquals(ParticleSpec.MAX_VELOCITY, spec.velocity());
        assertEquals(ParticleSpec.MAX_SCALE, spec.scale());
        assertEquals(ParticleSpec.MAX_LIFETIME, spec.lifetime());
        assertEquals(ParticleSpec.MAX_GRAVITY, spec.gravity());
        assertEquals(1.0D, spec.friction());
    }

    @Test
    void nonFiniteValuesFallBackToTheDocumentedDefaults() {
        ParticleSpec spec = new ParticleSpec(true, "arg_pack:x", 1, Double.NaN, Double.POSITIVE_INFINITY,
                Double.NaN, 0, Double.NaN, Double.NaN, null);

        assertEquals(ParticleSpec.DEFAULT_SPREAD, spec.spread());
        assertEquals(ParticleSpec.DEFAULT_VELOCITY, spec.velocity());
        assertEquals(ParticleSpec.DEFAULT_SCALE, spec.scale());
        assertEquals(ParticleSpec.DEFAULT_GRAVITY, spec.gravity());
        assertEquals(ParticleSpec.DEFAULT_FRICTION, spec.friction());
        assertEquals(ParticleSpec.Animation.AGE, spec.animation());
    }

    @Test
    void anOverlayOnlyReplacesThePropertiesItWrites() {
        ParticleSpec base = new ParticleSpec(true, "arg_pack:base", 2, 0.4D, 0.2D, 1.5D, 10, -0.1D, 0.9D,
                ParticleSpec.Animation.FIRST);
        ParticleSpecOverride overlay = new ParticleSpecOverride(null, "my_pack:sparks", 8, null, null, null, null,
                null, null, null);

        ParticleSpec resolved = overlay.applyTo(base);

        assertEquals("my_pack:sparks", resolved.particle());
        assertEquals(8, resolved.count());
        assertEquals(0.4D, resolved.spread());
        assertEquals(1.5D, resolved.scale());
        assertEquals(10, resolved.lifetime());
        assertEquals(-0.1D, resolved.gravity());
        assertEquals(ParticleSpec.Animation.FIRST, resolved.animation());
    }

    @Test
    void anOverlayCanDisableTheEffect() {
        ParticleSpec base = new ParticleSpec(true, "arg_pack:base", 2, 0.4D, 0.2D, 1.0D, 0, 0.0D, 0.98D,
                ParticleSpec.Animation.AGE);
        ParticleSpecOverride overlay = new ParticleSpecOverride(false, null, null, null, null, null, null, null, null,
                null);

        assertTrue(overlay.disables());
        assertFalse(overlay.applyTo(base).isUsable());
    }

    @Test
    void anEmptyOverlayChangesNothing() {
        ParticleSpec base = EnvironmentalEffectsData.DefaultEffects.defaults().effects().defaultImpact();

        assertEquals(base, ParticleSpecOverride.EMPTY.applyTo(base));
        assertTrue(ParticleSpecOverride.EMPTY.isEmpty());
    }

    @Test
    void negativeGravityIsPreservedSoBubblesCanRise() {
        ParticleSpec spec = new ParticleSpec(true, "arg_pack:bubble", 1, 0.1D, 0.02D, 1.0D, 0, -0.02D, 0.98D,
                ParticleSpec.Animation.AGE);

        assertEquals(-0.02D, spec.gravity());
    }
}
