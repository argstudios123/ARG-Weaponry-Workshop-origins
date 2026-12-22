package com.arg_studios.arg_weaponry.features.conditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The shared {@code when} keyword helper every feature reads.
 *
 * <p>It lives in {@code features.conditions} because the animation and reload selectors, the {@code sound} feature, the
 * {@code model_part_visibility} feature and the HUD notification all use the same keyword, and it must stay free of
 * Minecraft and client-only types so each of them can.</p>
 */
class WhenConditionsTest {

    @Test
    void theRandomKeywordIsFoundAsTheWholeConditionOrAsAConjunctionPart() {
        assertTrue(WhenConditions.isRandom("random"));
        assertTrue(WhenConditions.isRandom("  random  "));
        assertTrue(WhenConditions.isRandom("ammoCount > 0 && random"));
        assertTrue(WhenConditions.isRandom("random && ammoCount == 0"));
        assertTrue(WhenConditions.isRandomToken(" random "));
        assertFalse(WhenConditions.isRandom("ammoCount > 0"));
        assertFalse(WhenConditions.isRandom("randomly"));
        assertFalse(WhenConditions.isRandom(null));
    }

    @Test
    void thePartsOfAConjunctionAreTrimmedAndEmptyPartsDropped() {
        assertEquals(List.of("ammoCount > 0", "random"), WhenConditions.parts("ammoCount > 0&&random"));
        assertEquals(List.of("ammo_count == 0"), WhenConditions.parts(" ammo_count == 0 && "));
        assertEquals(List.of(), WhenConditions.parts("   "));
        assertEquals(List.of(), WhenConditions.parts(null));
        assertTrue(WhenConditions.isUnconditional(null));
        assertTrue(WhenConditions.isUnconditional("*"));
        assertFalse(WhenConditions.isUnconditional("random"));
    }

    @Test
    void aPickIsOneOfThePoolAndAnEmptyPoolHasNone() {
        List<String> pool = List.of("a", "b", "c");
        for (int pick = 0; pick < 100; pick++) {
            assertTrue(pool.contains(WhenConditions.pick(pool)));
        }
        assertEquals("only", WhenConditions.pick(List.of("only")));
        assertNull(WhenConditions.pick(List.of()));
        assertNull(WhenConditions.pick(null));
        assertEquals("fixed", WhenConditions.choose("fixed", pool), "a deterministic match keeps its priority");
        assertTrue(pool.contains(WhenConditions.choose(null, pool)),
                "only without a deterministic match is the pool consulted");
        assertNull(WhenConditions.choose(null, List.of()));
    }

    @Test
    void theCoinFlipAndTheIndexStayInsideTheirBounds() {
        for (int roll = 0; roll < 50; roll++) {
            int index = WhenConditions.randomIndex(3);
            assertTrue(index >= 0 && index < 3, "index out of bounds: " + index);
        }
        assertEquals(0, WhenConditions.randomIndex(0), "an empty bound still answers zero rather than throwing");
        boolean sawTrue = false;
        boolean sawFalse = false;
        for (int roll = 0; roll < 200; roll++) {
            if (WhenConditions.nextBoolean()) {
                sawTrue = true;
            } else {
                sawFalse = true;
            }
        }
        assertTrue(sawTrue && sawFalse, "a fair coin flip answers both ways over many rolls");
    }
}
