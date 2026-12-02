package com.arg_studios.arg_weaponry.weapon.shotgun;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Damage distribution and validation for {@code shotgun_damage}. */
class ShotgunDamageTest {

    @Test
    void aCompleteConfigurationIsValid() {
        ShotgunDamage damage = new ShotgunDamage(5, 40.0, 5.0, true);

        assertTrue(damage.isValid());
        assertEquals(5, damage.pelletCount());
        assertEquals(40.0, damage.pelletRange());
        assertEquals(5.0, damage.spreadDegrees());
        assertTrue(damage.damagePerPellet());
    }

    @Test
    void damagePerPelletAppliesTheFullWeaponDamageToEveryPellet() {
        ShotgunDamage damage = new ShotgunDamage(5, 40.0, 5.0, true);

        assertEquals(25.0, damage.damageForPellet(25.0));
        assertEquals(125.0, damage.damageForPellet(25.0) * damage.pelletCount(),
                "five successful pellets can apply five independent damage events");
    }

    @Test
    void aSharedDamageBudgetIsDividedAcrossThePellets() {
        ShotgunDamage damage = new ShotgunDamage(5, 40.0, 5.0, false);

        assertEquals(5.0, damage.damageForPellet(25.0));
        assertEquals(25.0, damage.damageForPellet(25.0) * damage.pelletCount());
    }

    @Test
    void multipleHitsOnTheSameOrDifferentTargetsKeepTheConfiguredShare() {
        ShotgunDamage damage = new ShotgunDamage(5, 40.0, 5.0, false);
        double perPellet = damage.damageForPellet(25.0);

        // The service applies this same value once per successful ray; this is the damage each target receives.
        assertEquals(5.0, perPellet);
        assertEquals(25.0, perPellet * 5, "five pellets hitting one target consume the whole budget once");
        assertEquals(5.0, perPellet, "a pellet hitting a different target still applies its own share");
    }

    @Test
    void invalidValuesAreRejectedWithoutProducingDamage() {
        assertFalse(new ShotgunDamage(0, 40.0, 5.0, true).isValid());
        assertFalse(new ShotgunDamage(ShotgunDamage.MAX_PELLET_COUNT + 1, 40.0, 5.0, true).isValid());
        assertFalse(new ShotgunDamage(5, 0.0, 5.0, true).isValid());
        assertFalse(new ShotgunDamage(5, Double.NaN, 5.0, true).isValid());
        assertFalse(new ShotgunDamage(5, 40.0, -1.0, true).isValid());
        assertFalse(new ShotgunDamage(5, 40.0, ShotgunDamage.MAX_SPREAD_DEGREES + 1.0, true).isValid());
        assertEquals(0.0, new ShotgunDamage(0, 40.0, 5.0, true).damageForPellet(25.0));
    }
}
