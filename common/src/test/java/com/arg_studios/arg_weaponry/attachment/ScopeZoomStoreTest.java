package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.arg_studios.arg_weaponry.attachment.client.aiming.ScopeZoomStore;
import com.arg_studios.arg_weaponry.attachment.client.aiming.ScopeZoomStore.StackKey;
import org.junit.jupiter.api.Test;

/**
 * The zoom-selection rules: cycling, wrapping, clamping and the per-stack independence the input relies on.
 *
 * <p>All of it is pure, so the behaviour a player gets with {@code [1, 4, 8]} is asserted without a client, a player or a
 * running game.</p>
 */
class ScopeZoomStoreTest {

    private static final StackKey DMR_MAIN = new StackKey(0, "arg_weaponry:m100_dmr");
    private static final StackKey DMR_SECOND = new StackKey(1, "arg_weaponry:m100_dmr");

    @Test
    void theFirstLevelIsTheDefaultEvenBeforeAnythingIsSelected() {
        ScopeZoomStore store = new ScopeZoomStore();

        assertEquals(0, store.index(DMR_MAIN, 3), "a fresh weapon aims at the first configured level");
        assertFalse(store.isStored(DMR_MAIN), "reading must not invent a selection");
    }

    @Test
    void cyclingWalksTheConfiguredLevelsAndWrapsAfterTheLast() {
        ScopeZoomStore store = new ScopeZoomStore();

        assertEquals(1, store.cycle(DMR_MAIN, 3));
        assertEquals(2, store.cycle(DMR_MAIN, 3));
        assertEquals(0, store.cycle(DMR_MAIN, 3), "the level after the last one is the first one");
        assertEquals(1, store.cycle(DMR_MAIN, 3));
    }

    @Test
    void aSingleLevelOpticStaysOnThatLevel() {
        ScopeZoomStore store = new ScopeZoomStore();

        assertEquals(0, store.cycle(DMR_MAIN, 1));
        assertEquals(0, store.cycle(DMR_MAIN, 1));
        assertEquals(0, store.index(DMR_MAIN, 1));
    }

    @Test
    void anOpticWithNoLevelCannotBeSelectedOrCycled() {
        ScopeZoomStore store = new ScopeZoomStore();

        assertEquals(0, store.cycle(DMR_MAIN, 0));
        assertEquals(0, store.index(DMR_MAIN, 0));
        assertEquals(0, store.cycle(DMR_MAIN, -4), "a malformed count must not throw or store anything");
        assertEquals(0, store.size());
    }

    @Test
    void anyNumberOfLevelsIsSupported() {
        for (int levels = 1; levels <= 7; levels++) {
            ScopeZoomStore store = new ScopeZoomStore();
            for (int step = 1; step <= levels; step++) {
                assertEquals(step % levels, store.cycle(DMR_MAIN, levels), levels + " levels, step " + step);
            }
            // A full round of presses returns to the first level: that is the wrap, for every configured size.
            assertEquals(0, store.index(DMR_MAIN, levels), levels + " levels wrap back to the first");
        }
    }

    @Test
    void twoStacksOfTheSameWeaponKeepIndependentSelections() {
        ScopeZoomStore store = new ScopeZoomStore();

        store.cycle(DMR_MAIN, 3);
        store.cycle(DMR_MAIN, 3);

        assertEquals(2, store.index(DMR_MAIN, 3));
        assertEquals(0, store.index(DMR_SECOND, 3), "the second stack did not inherit the first one's level");
    }

    @Test
    void returningToAStackRestoresItsSelection() {
        ScopeZoomStore store = new ScopeZoomStore();

        store.cycle(DMR_MAIN, 3);
        store.cycle(DMR_MAIN, 3);
        // The player switches to the other stack and cycles there, then comes back.
        store.cycle(DMR_SECOND, 3);

        assertEquals(2, store.index(DMR_MAIN, 3));
        assertEquals(1, store.index(DMR_SECOND, 3));

        // Switching to a weapon with no optic and back changes nothing either.
        assertEquals(0, store.index(new StackKey(2, "minecraft:dirt"), 0));
        assertEquals(2, store.index(DMR_MAIN, 3));
    }

    @Test
    void aWeakerScopeClampsTheSelectionInsteadOfAimingAtAMissingLevel() {
        ScopeZoomStore store = new ScopeZoomStore();
        store.cycle(DMR_MAIN, 3);
        store.cycle(DMR_MAIN, 3);
        assertEquals(2, store.index(DMR_MAIN, 3), "8x was selected on the three-level optic");

        assertEquals(1, store.index(DMR_MAIN, 2), "a two-level optic falls back to its last level");
        assertEquals(1, store.raw(DMR_MAIN), "the corrected index is written back, not recomputed forever");

        assertEquals(0, store.index(DMR_MAIN, 1), "a single-level optic falls back to that level");
        assertEquals(0, store.index(DMR_MAIN, 0), "no optic at all selects nothing");
    }

    @Test
    void aCorruptIndexIsTreatedAsTheDefault() {
        ScopeZoomStore store = new ScopeZoomStore();

        store.set(DMR_MAIN, -7);
        assertEquals(0, store.index(DMR_MAIN, 3));
        assertEquals(0, store.raw(DMR_MAIN));

        store.set(DMR_MAIN, 99);
        assertEquals(2, store.index(DMR_MAIN, 3), "an oversized index is clamped to the last level");

        store.set(DMR_MAIN, -1);
        assertEquals(0, store.index(DMR_MAIN, 0));
    }

    @Test
    void aNullKeyNeverThrows() {
        ScopeZoomStore store = new ScopeZoomStore();

        assertEquals(0, store.index(null, 3));
        assertEquals(0, store.cycle(null, 3));
        store.set(null, 2);
        assertNull(store.raw(null));
        assertEquals(0, store.size());
    }

    @Test
    void clearingForgetsEveryStack() {
        ScopeZoomStore store = new ScopeZoomStore();
        store.cycle(DMR_MAIN, 3);
        store.cycle(DMR_SECOND, 3);
        assertEquals(2, store.size());

        store.clear();

        assertEquals(0, store.size());
        assertEquals(0, store.index(DMR_MAIN, 3));
    }

    @Test
    void forgettingOneStackStartsItsNextOpticAtTheFirstLevel() {
        ScopeZoomStore store = new ScopeZoomStore();
        store.cycle(DMR_MAIN, 3);
        store.cycle(DMR_MAIN, 3);
        store.cycle(DMR_SECOND, 3);
        assertEquals(2, store.index(DMR_MAIN, 3));

        store.forget(DMR_MAIN);

        assertEquals(0, store.index(DMR_MAIN, 3), "a replaced optic starts at its own first level");
        assertEquals(1, store.index(DMR_SECOND, 3), "and no other stack is affected");
        store.forget(null);
    }

    @Test
    void theLabelReadsLikeAPlayerExpects() {
        assertEquals("1", ScopeZoomStore.label(1.0D));
        assertEquals("4", ScopeZoomStore.label(4.0D));
        assertEquals("8", ScopeZoomStore.label(8.0D));
        assertEquals("2.5", ScopeZoomStore.label(2.5D));
        assertEquals("1.25", ScopeZoomStore.label(1.25D));
        assertEquals("1", ScopeZoomStore.label(Double.NaN), "a broken value reads as no magnification");
        assertEquals("1", ScopeZoomStore.label(0.0D), "below the minimum magnification is clamped");
        assertEquals("50", ScopeZoomStore.label(1.0E9D), "the strongest magnification is clamped, not formatted oddly");
    }

    @Test
    void theKeyIsTheSlotAndTheItemSoItSurvivesAReplacedStackObject() {
        ScopeZoomStore store = new ScopeZoomStore();
        StackKey first = new StackKey(4, "arg_weaponry:m100_dmr");
        // The client replaces the ItemStack instance on every inventory synchronization; the key does not depend on it.
        StackKey afterSync = new StackKey(4, "arg_weaponry:m100_dmr");
        assertEquals(first, afterSync);

        store.cycle(first, 3);
        assertEquals(1, store.index(afterSync, 3));

        assertEquals(new StackKey(4, ""), new StackKey(4, null), "a null item id is normalised, not rejected");
    }

    @Test
    void aDifferentOpticOnTheSameWeaponStartsAtItsOwnFirstLevel() {
        ScopeZoomStore store = new ScopeZoomStore();
        // The weapon and the slot are identical; only the fitted optic differs, which must be enough to separate them.
        StackKey dmrScope = new StackKey(0, "arg_weaponry:m100_dmr", "arg_pack:dmr_default_scope_tooltip.json");
        StackKey reflex = new StackKey(0, "arg_weaponry:m100_dmr", "arg_pack:reflex_sight");

        store.cycle(dmrScope, 3);
        store.cycle(dmrScope, 3);
        assertEquals(2, store.index(dmrScope, 3), "the DMR scope keeps the level the player selected on it");

        assertEquals(0, store.index(reflex, 2), "a newly fitted optic starts at its own first level, not the old index");
        assertEquals(1, store.cycle(reflex, 2));
        assertEquals(2, store.index(dmrScope, 3), "and cycling the new optic does not disturb the old one");
        assertEquals(new StackKey(0, "arg_weaponry:m100_dmr"), new StackKey(0, "arg_weaponry:m100_dmr", null),
                "a missing optic id is normalised, so a weapon without an optic has one identity");
    }

    @Test
    void stepClampsAtTheBeginning() {
        assertEquals(0, ScopeZoomStore.step(0, 7, -1), "scroll down at the first level stays there");
    }

    @Test
    void stepClampsAtTheEnd() {
        assertEquals(6, ScopeZoomStore.step(6, 7, 1), "scroll up at the last level stays there");
    }

    @Test
    void stepMovesByOneInMidRange() {
        assertEquals(3, ScopeZoomStore.step(2, 7, 1));
    }

    @Test
    void stepMovesByOneDownwardMidRange() {
        assertEquals(3, ScopeZoomStore.step(4, 7, -1));
    }

    @Test
    void stepHandlesZeroOrNegativeLevels() {
        assertEquals(0, ScopeZoomStore.step(3, 0, 1));
        assertEquals(0, ScopeZoomStore.step(3, -4, -1));
    }

    @Test
    void cycleStillWrapsAtEnd() {
        ScopeZoomStore store = new ScopeZoomStore();
        store.set(DMR_MAIN, 6);

        assertEquals(0, store.cycle(DMR_MAIN, 7), "the level after the last one is still the first one");
    }

    @Test
    void cycleStillWrapsAtBeginning() {
        ScopeZoomStore store = new ScopeZoomStore();
        store.set(DMR_MAIN, 0);
        assertEquals(1, store.cycle(DMR_MAIN, 7), "the first level still advances forward");

        store.set(DMR_MAIN, 6);
        assertEquals(0, store.cycle(DMR_MAIN, 7), "and the last level still wraps back to the beginning");
    }

}
