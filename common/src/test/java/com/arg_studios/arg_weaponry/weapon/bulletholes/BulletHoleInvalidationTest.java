package com.arg_studios.arg_weaponry.weapon.bulletholes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The immediate support-invalidation rules used by the client block-update hook.
 */
class BulletHoleInvalidationTest {

    private static final double[] FULL_BOX = {0.0, 0.0, 0.0, 1.0, 1.0, 1.0};
    private static final double[] HALF_BOX = {0.0, 0.0, 0.0, 1.0, 0.5, 1.0};

    @Test
    void aDecalDisappearsWhenItsSupportBecomesAir() {
        assertTrue(BulletHoleInvalidation.shouldRemove(false, true, FULL_BOX, List.of(FULL_BOX)),
                "air must invalidate the decal immediately, not after its lifetime");
    }

    @Test
    void aDecalDisappearsWhenItsSupportIsReplacedByAnotherBlock() {
        assertTrue(BulletHoleInvalidation.shouldRemove(true, false, FULL_BOX, List.of(FULL_BOX)),
                "a replacement block invalidates the decal even when its shape is identical");
    }

    @Test
    void aDecalDisappearsWhenTheSameBlockLosesTheSupportingBox() {
        assertTrue(BulletHoleInvalidation.shouldRemove(true, true, FULL_BOX, List.of(HALF_BOX)),
                "a changed collision shape invalidates a decal that was placed on the old face");
    }

    @Test
    void aDecalSurvivesWhenItsExactSupportBoxIsStillPresent() {
        assertFalse(BulletHoleInvalidation.shouldRemove(true, true, FULL_BOX, List.of(HALF_BOX, FULL_BOX)),
                "an unrelated property change must not erase a still-supported decal");
    }

    @Test
    void aNeighbouringDecalWithItsOwnSupportBoxIsUnaffected() {
        double[] neighbourBox = {0.0, 0.0, 0.0, 1.0, 0.5, 1.0};
        assertFalse(BulletHoleInvalidation.shouldRemove(true, true, neighbourBox, List.of(neighbourBox)),
                "the neighbour's own support box is what keeps it valid");
    }

    @Test
    void anAirReplacementRemovesEveryDecalOnThatBlockAndLeavesTheNeighbour() {
        BulletHolePositionIndex<String> index = new BulletHolePositionIndex<>();
        index.add(10L, "hole one");
        index.add(10L, "hole two");
        index.add(11L, "neighbour");

        List<String> removed = index.removeIf(10L, value ->
                BulletHoleInvalidation.shouldRemove(false, true, FULL_BOX, List.of()));

        assertEquals(List.of("hole one", "hole two"), removed);
        assertEquals(List.of(), index.valuesAt(10L));
        assertEquals(List.of("neighbour"), index.valuesAt(11L));
    }

    @Test
    void aBlockReplacementRemovesEveryDecalOnThatBlockImmediately() {
        BulletHolePositionIndex<String> index = new BulletHolePositionIndex<>();
        index.add(10L, "hole one");
        index.add(10L, "hole two");

        List<String> removed = index.removeIf(10L, value ->
                BulletHoleInvalidation.shouldRemove(true, false, FULL_BOX, List.of(FULL_BOX)));

        assertEquals(List.of("hole one", "hole two"), removed);
        assertTrue(index.valuesAt(10L).isEmpty());
    }
}
