package com.arg_studios.arg_weaponry.weapon.bulletholes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Lifetime, fade and per-chunk capacity arithmetic of the decal store. */
class BulletHoleBudgetTest {

    @Test
    void aDecalExpiresAtItsConfiguredLifetime() {
        assertFalse(BulletHoleBudget.isExpired(1199L, 1200L));
        assertTrue(BulletHoleBudget.isExpired(1200L, 1200L));
        assertTrue(BulletHoleBudget.isExpired(1201L, 1200L));
    }

    @Test
    void aDecalFadesOutOnlyAtTheEndOfItsLife() {
        assertEquals(255, BulletHoleBudget.alpha(1000L, 1200L, 40));
        assertEquals(0, BulletHoleBudget.alpha(1200L, 1200L, 40));
        int midFade = BulletHoleBudget.alpha(1180L, 1200L, 40);
        assertTrue(midFade > 0 && midFade < 255, "halfway through the fade must be partially transparent");
        assertEquals(20, BulletHoleBudget.fadeTicks(40), "the fade never becomes shorter than one second");
        assertEquals(240, BulletHoleBudget.fadeTicks(1200));
    }

    @Test
    void thePerChunkCapEvictsExactlyTheOldestEntries() {
        assertEquals(0, BulletHoleBudget.evictionsNeeded(0, 128));
        assertEquals(0, BulletHoleBudget.evictionsNeeded(127, 128));
        assertEquals(1, BulletHoleBudget.evictionsNeeded(128, 128));
        assertEquals(2, BulletHoleBudget.evictionsNeeded(129, 128));
        assertEquals(3, BulletHoleBudget.evictionsNeeded(3, 1));
    }

    @Test
    void anImpossibleCapNeverLeavesAStaleEntryBehind() {
        assertEquals(5, BulletHoleBudget.evictionsNeeded(5, 0));
        assertEquals(0, BulletHoleBudget.evictionsNeeded(0, 0));
    }

    @Test
    void theConfiguredRenderDistanceIsRespected() {
        assertTrue(BulletHoleBudget.isWithinDistance(0.0, 0.0, 15.9, 16.0));
        assertTrue(BulletHoleBudget.isWithinDistance(0.0, 0.0, 16.0, 16.0));
        assertFalse(BulletHoleBudget.isWithinDistance(0.0, 0.0, 16.1, 16.0));
        assertFalse(BulletHoleBudget.isWithinDistance(0.0, 0.0, 0.0, Double.NaN));
        assertFalse(BulletHoleBudget.isWithinDistance(0.0, 0.0, 0.0, 0.0));
    }
}
