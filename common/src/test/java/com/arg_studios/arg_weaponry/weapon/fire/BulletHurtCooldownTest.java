package com.arg_studios.arg_weaponry.weapon.fire;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression tests for the hurt-cooldown gate that swallowed consecutive bullets.
 *
 * <p>Minecraft is deliberately not on this module's test classpath, so the tests drive a small model of
 * {@code LivingEntity.hurtServer}'s gate - the same three rules the server applies, quoted in
 * {@link BulletHurtCooldown#vanillaRejects} - through the very constants {@link BulletDamage} installs. That proves the
 * decision ARG makes, not a re-implementation of it: the numbers come from the production classes.</p>
 */
class BulletHurtCooldownTest {

    /** Vanilla's post-hit cooldown for an ordinary player attack, in ticks. */
    private static final int POST_HIT_COOLDOWN = 20;

    /** Ticks between two rounds of a 1200 RPM weapon; below the invulnerability window on purpose. */
    private static final int TICKS_BETWEEN_ROUNDS = 2;

    @Test
    void vanillaRejectsTheSecondRoundOfEqualDamage() {
        // The reported bug: the gate is still open from the first round and the damage does not exceed it.
        assertTrue(BulletHurtCooldown.vanillaRejects(POST_HIT_COOLDOWN, 5.0F, 5.0F, false));
        // Above the threshold but weaker or equal damage is the rejection case; stronger damage is reduced instead.
        assertFalse(BulletHurtCooldown.vanillaRejects(POST_HIT_COOLDOWN, 7.0F, 5.0F, false));
        // A source that bypasses cooldowns is never rejected, and neither is a target whose cooldown has expired.
        assertFalse(BulletHurtCooldown.vanillaRejects(POST_HIT_COOLDOWN, 5.0F, 5.0F, true));
        assertFalse(BulletHurtCooldown.vanillaRejects(0, 5.0F, 5.0F, false));
    }

    @Test
    void clearingTheCooldownAcceptsTheSameRoundInFull() {
        assertFalse(BulletHurtCooldown.vanillaRejects(BulletHurtCooldown.BULLET_COOLDOWN, 5.0F, 5.0F, false),
                "the cooldown ARG installs must never trigger the gate");
    }

    @Test
    void everyRoundOfARapidBurstAppliesItsFullDamage() {
        Target target = new Target();

        for (int round = 0; round < 10; round++) {
            target.tick(TICKS_BETWEEN_ROUNDS);
            assertTrue(target.shoot(5.0D), "round " + (round + 1) + " must land");
        }

        assertEquals(50.0F, target.damageTaken, 1.0E-6F);
        assertEquals(10, target.hits);
    }

    @Test
    void everyRoundOfAVariedBurstAppliesItsFullDamage() {
        Target target = new Target();

        // A weaker round after a stronger one used to be dropped outright, and a stronger one was reduced to the
        // difference; with the fix both apply in full.
        assertTrue(target.shoot(7.0D));
        target.tick(TICKS_BETWEEN_ROUNDS);
        assertTrue(target.shoot(3.0D));
        target.tick(TICKS_BETWEEN_ROUNDS);
        assertTrue(target.shoot(7.0D));

        assertEquals(17.0F, target.damageTaken, 1.0E-6F);
    }

    @Test
    void everyPelletOfOneShotgunBlastAppliesItsFullDamage() {
        Target target = new Target();

        for (int pellet = 0; pellet < 8; pellet++) {
            assertTrue(target.shoot(2.0D), "pellet " + (pellet + 1) + " must land");
        }

        assertEquals(16.0F, target.damageTaken, 1.0E-6F);
        assertEquals(8, target.hits);
    }

    @Test
    void withoutTheFixMostRoundsOfTheBurstWouldBeLost() {
        Target target = new Target();

        for (int round = 0; round < 10; round++) {
            target.tick(TICKS_BETWEEN_ROUNDS);
            target.shootWithoutCooldownReset(5.0D);
        }

        // A round opens a 20-tick cooldown and the gate only opens again once it is at or below the 10-tick threshold, so
        // at two ticks per round vanilla accepts roughly one round in six: two of ten here instead of all ten.
        assertEquals(2, target.hits, "this is the behaviour the fix removes");
        assertEquals(10.0F, target.damageTaken, 1.0E-6F);
    }

    @Test
    void theRuleNeverTouchesTheDamageItself() {
        // Armour, absorption and attribute modifiers are applied after the gate, so clearing the gate cannot change them:
        // the verdict depends only on the cooldown and the two damage values.
        assertFalse(BulletHurtCooldown.vanillaRejects(BulletHurtCooldown.BULLET_COOLDOWN, 100.0F, 100.0F, false));
        assertFalse(BulletHurtCooldown.vanillaRejects(BulletHurtCooldown.BULLET_COOLDOWN, 0.5F, 100.0F, false));
    }

    /**
     * A stand-in for one living entity, mirroring the gate and bookkeeping of {@code LivingEntity.hurtServer}.
     */
    private static final class Target {

        private int cooldown;
        private float lastHurt;
        private float damageTaken;
        private int hits;

        private void tick(int ticks) {
            this.cooldown = Math.max(0, this.cooldown - ticks);
        }

        /** Applies one bullet through the production rule. */
        private boolean shoot(double damage) {
            return hit((float) damage, BulletHurtCooldown.BULLET_COOLDOWN);
        }

        /** Applies one hit without clearing the cooldown, i.e. what vanilla alone would do. */
        private boolean shootWithoutCooldownReset(double damage) {
            return hit((float) damage, this.cooldown);
        }

        private boolean hit(float damage, int cooldownBeforeHit) {
            if (BulletHurtCooldown.vanillaRejects(cooldownBeforeHit, damage, this.lastHurt, false)) {
                return false;
            }
            this.damageTaken += damage;
            this.hits++;
            this.lastHurt = damage;
            this.cooldown = POST_HIT_COOLDOWN;
            return true;
        }
    }
}
