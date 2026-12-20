package com.arg_studios.arg_weaponry.features.magazine_override;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The clamp rule that keeps a magazine inside the capacity of the magazine actually fitted.
 *
 * <p>This is the arithmetic behind removing or swapping an extended magazine while the gun holds more rounds than the
 * new magazine takes: the rounds that no longer fit have to leave the magazine and be handed back, never disappear.
 * Only the pure split is asserted here; the inventory transfer needs a live server and is exercised in game.</p>
 */
class MagazineAmmoClampTest {

    @Test
    void aSmallerMagazineKeepsItsCapacityAndReturnsTheRest() {
        MagazineAmmoClamp.Clamp clamp = MagazineAmmoClamp.clamp(25, 20);

        assertEquals(20, clamp.kept(), "the magazine keeps exactly what the new magazine takes");
        assertEquals(5, clamp.returned(), "the rest is returned to the player");
        assertTrue(clamp.overflows());
    }

    @Test
    void aMagazineThatStillFitsIsLeftAlone() {
        MagazineAmmoClamp.Clamp clamp = MagazineAmmoClamp.clamp(20, 25);

        assertEquals(20, clamp.kept());
        assertEquals(0, clamp.returned());
        assertFalse(clamp.overflows());
    }

    @Test
    void aFullMagazineOfTheNewSizeIsAlreadyAtItsBound() {
        MagazineAmmoClamp.Clamp clamp = MagazineAmmoClamp.clamp(20, 20);

        assertEquals(20, clamp.kept(), "exactly full is not an overflow");
        assertEquals(0, clamp.returned());
    }

    @Test
    void anUnlimitedOrAbsentCapacityClampsNothing() {
        assertEquals(25, MagazineAmmoClamp.clamp(25, null).kept(),
                "a weapon with no finite magazine keeps every round");
        assertEquals(0, MagazineAmmoClamp.clamp(25, null).returned());
        assertEquals(25, MagazineAmmoClamp.clamp(25, 0).kept(),
                "a zero bound means 'no magazine', not 'empty magazine'");
        assertEquals(0, MagazineAmmoClamp.clamp(25, 0).returned());
    }

    @Test
    void anEmptyMagazineReturnsNothing() {
        MagazineAmmoClamp.Clamp clamp = MagazineAmmoClamp.clamp(0, 20);

        assertEquals(0, clamp.kept());
        assertEquals(0, clamp.returned());
        assertFalse(clamp.overflows());
    }

    @Test
    void roundsTheCreativeFallbackSuppliedAreClampedAndDiscarded() {
        MagazineAmmoClamp.Resolution creative = MagazineAmmoClamp.resolve(25, 20, true);

        assertEquals(20, creative.kept());
        assertEquals(5, creative.returned());
        assertTrue(creative.overflows());
        assertFalse(creative.returnedAsItems(), "creative rounds are discarded, never handed back as items");

        MagazineAmmoClamp.Resolution real = MagazineAmmoClamp.resolve(25, 20, false);
        assertEquals(20, real.kept());
        assertEquals(5, real.returned());
        assertTrue(real.returnedAsItems(), "rounds taken from an inventory are returned as real ammunition");

        assertFalse(MagazineAmmoClamp.resolve(20, 25, true).overflows(),
                "a magazine inside its capacity discards nothing");
    }

    @Test
    void theSplitAlwaysAccountsForEveryRound() {
        int[] loadedCounts = {0, 1, 19, 20, 21, 25, 64, 200};
        int[] capacities = {1, 5, 20, 25, 60};
        for (int loaded : loadedCounts) {
            for (int capacity : capacities) {
                MagazineAmmoClamp.Clamp clamp = MagazineAmmoClamp.clamp(loaded, capacity);
                assertEquals(loaded, clamp.kept() + clamp.returned(),
                        "no round may be lost or invented for " + loaded + " in a " + capacity + "-round magazine");
                assertTrue(clamp.kept() <= Math.max(capacity, loaded));
            }
        }
    }
}
