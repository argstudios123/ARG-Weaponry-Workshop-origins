package com.arg_studios.arg_weaponry.weapon.blockdestruction;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Dimension/position/weapon isolation, block replacement reset and bounded cleanup of hit counters. */
class BlockDestructionCountersTest {

    private static final String OVERWORLD = "minecraft:overworld";
    private static final String NETHER = "minecraft:the_nether";
    private static final long POSITION_A = 1L;
    private static final long POSITION_B = 2L;
    private static final String WEAPON = "arg_weaponry:rifle";
    private static final String OTHER_WEAPON = "arg_weaponry:pistol";
    private static final String STONE = "minecraft:stone";
    private static final String DIRT = "minecraft:dirt";

    @Test
    void countersAreIndependentByPosition() {
        BlockDestructionCounters counters = new BlockDestructionCounters(16);

        assertEquals(1, counters.increment(OVERWORLD, POSITION_A, WEAPON, STONE, 0L));
        assertEquals(1, counters.increment(OVERWORLD, POSITION_B, WEAPON, STONE, 0L));
        assertEquals(2, counters.increment(OVERWORLD, POSITION_A, WEAPON, STONE, 1L));
        assertEquals(2, counters.increment(OVERWORLD, POSITION_B, WEAPON, STONE, 1L));
    }

    @Test
    void countersAreIndependentByDimensionAndWeapon() {
        BlockDestructionCounters counters = new BlockDestructionCounters(16);

        assertEquals(1, counters.increment(OVERWORLD, POSITION_A, WEAPON, STONE, 0L));
        assertEquals(1, counters.increment(NETHER, POSITION_A, WEAPON, STONE, 0L));
        assertEquals(1, counters.increment(OVERWORLD, POSITION_A, OTHER_WEAPON, STONE, 0L));
        assertEquals(2, counters.increment(OVERWORLD, POSITION_A, WEAPON, STONE, 1L));
        assertEquals(1, counters.hits(NETHER, POSITION_A, WEAPON));
        assertEquals(1, counters.hits(OVERWORLD, POSITION_A, OTHER_WEAPON));
    }

    @Test
    void replacingTheBlockResetsTheCounterEvenWithoutAnUpdateHook() {
        BlockDestructionCounters counters = new BlockDestructionCounters(16);

        assertEquals(1, counters.increment(OVERWORLD, POSITION_A, WEAPON, STONE, 0L));
        assertEquals(2, counters.increment(OVERWORLD, POSITION_A, WEAPON, STONE, 1L));
        assertEquals(1, counters.increment(OVERWORLD, POSITION_A, WEAPON, DIRT, 2L),
                "a different block at the same position must not inherit the old count");
        assertEquals(2, counters.increment(OVERWORLD, POSITION_A, WEAPON, DIRT, 3L));
    }


    @Test
    void clearingOnePositionLeavesOtherPositionsDimensionsAndWeaponsUntouched() {
        BlockDestructionCounters counters = new BlockDestructionCounters(16);
        counters.increment(OVERWORLD, POSITION_A, WEAPON, STONE, 0L);
        counters.increment(OVERWORLD, POSITION_A, OTHER_WEAPON, STONE, 0L);
        counters.increment(OVERWORLD, POSITION_B, WEAPON, STONE, 0L);
        counters.increment(NETHER, POSITION_A, WEAPON, STONE, 0L);

        assertTrue(counters.clearPosition(OVERWORLD, POSITION_A));
        assertFalse(counters.clearPosition(OVERWORLD, POSITION_A));

        assertEquals(0, counters.hits(OVERWORLD, POSITION_A, WEAPON));
        assertEquals(0, counters.hits(OVERWORLD, POSITION_A, OTHER_WEAPON));
        assertEquals(1, counters.hits(OVERWORLD, POSITION_B, WEAPON));
        assertEquals(1, counters.hits(NETHER, POSITION_A, WEAPON));
        assertEquals(2, counters.positionCount());
    }

    @Test
    void cleanupDropsOnlyStaleCounters() {
        BlockDestructionCounters counters = new BlockDestructionCounters(16);
        counters.increment(OVERWORLD, POSITION_A, WEAPON, STONE, 0L);
        counters.increment(OVERWORLD, POSITION_B, WEAPON, STONE, 100L);

        counters.cleanup(200L, 150L);

        assertEquals(0, counters.hits(OVERWORLD, POSITION_A, WEAPON));
        assertEquals(1, counters.hits(OVERWORLD, POSITION_B, WEAPON));
        assertEquals(1, counters.positionCount());
    }

    @Test
    void thePositionMapIsBoundedAndEvictsTheLeastRecentlyUsedEntry() {
        BlockDestructionCounters counters = new BlockDestructionCounters(2);
        counters.increment(OVERWORLD, POSITION_A, WEAPON, STONE, 0L);
        counters.increment(OVERWORLD, POSITION_B, WEAPON, STONE, 0L);

        assertEquals(2, counters.positionCount());
        counters.increment(OVERWORLD, 3L, WEAPON, STONE, 0L);

        assertEquals(2, counters.positionCount());
        assertEquals(0, counters.hits(OVERWORLD, POSITION_A, WEAPON), "the oldest position was evicted");
        assertEquals(1, counters.hits(OVERWORLD, POSITION_B, WEAPON));
        assertEquals(1, counters.hits(OVERWORLD, 3L, WEAPON));
    }

    @Test
    void nullDimensionWeaponOrBlockDoesNotCreateACounter() {
        BlockDestructionCounters counters = new BlockDestructionCounters(16);

        assertEquals(0, counters.increment(null, POSITION_A, WEAPON, STONE, 0L));
        assertEquals(0, counters.increment(OVERWORLD, POSITION_A, null, STONE, 0L));
        assertEquals(0, counters.increment(OVERWORLD, POSITION_A, WEAPON, null, 0L));
        assertEquals(0, counters.positionCount());
    }

    @Test
    void clearAllRemovesEveryPosition() {
        BlockDestructionCounters counters = new BlockDestructionCounters(16);
        counters.increment(OVERWORLD, POSITION_A, WEAPON, STONE, 0L);
        counters.increment(NETHER, POSITION_B, OTHER_WEAPON, DIRT, 0L);

        counters.clearAll();

        assertEquals(0, counters.positionCount());
        assertEquals(0, counters.hits(OVERWORLD, POSITION_A, WEAPON));
        assertEquals(0, counters.hits(NETHER, POSITION_B, OTHER_WEAPON));
    }
}
