package com.arg_studios.arg_weaponry.weapon.bulletholes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/** The exact-position decal index used for immediate block invalidation. */
class BulletHolePositionIndexTest {

    @Test
    void multipleDecalsOnTheSameBlockAreRemovedTogether() {
        BulletHolePositionIndex<String> index = new BulletHolePositionIndex<>();
        index.add(100L, "old hole");
        index.add(100L, "new hole");
        index.add(200L, "neighbour");

        List<String> removed = index.removeIf(100L, value -> true);

        assertEquals(List.of("old hole", "new hole"), removed);
        assertEquals(List.of(), index.valuesAt(100L));
        assertEquals(List.of("neighbour"), index.valuesAt(200L),
                "a decal on a neighbouring block must remain");
    }

    @Test
    void removingOneDecalLeavesItsSiblingOnTheSameBlock() {
        BulletHolePositionIndex<String> index = new BulletHolePositionIndex<>();
        index.add(100L, "first");
        index.add(100L, "second");

        index.remove(100L, "first");

        assertEquals(List.of("second"), index.valuesAt(100L));
    }

    @Test
    void theIndexDropsEmptyPositionBuckets() {
        BulletHolePositionIndex<String> index = new BulletHolePositionIndex<>();
        index.add(100L, "only");
        index.remove(100L, "only");

        assertTrue(index.isEmpty());
        assertEquals(0, index.positionCount());
    }

    @Test
    void clearingDropsEveryPositionAndValue() {
        BulletHolePositionIndex<String> index = new BulletHolePositionIndex<>();
        index.add(100L, "first");
        index.add(200L, "second");

        index.clear();

        assertTrue(index.isEmpty());
        assertEquals(List.of(), index.valuesAt(100L));
        assertEquals(List.of(), index.valuesAt(200L));
    }
}
