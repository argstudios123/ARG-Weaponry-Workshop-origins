package com.arg_studios.arg_weaponry.weapon.bulletholes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Stable depth-layer allocation and per-decal offset values. */
class BulletHoleDepthLayersTest {

    @Test
    void theFirstDecalOnAFaceUsesLayerZero() {
        assertEquals(0, BulletHoleDepthLayers.firstFree(null));
        assertEquals(0, BulletHoleDepthLayers.firstFree(new boolean[BulletHoleDepthLayers.MAX_LAYERS]));
    }

    @Test
    void overlappingDecalsOnTheSameFaceReceiveDifferentLayers() {
        boolean[] used = new boolean[BulletHoleDepthLayers.MAX_LAYERS];

        int first = BulletHoleDepthLayers.firstFree(used);
        used[first] = true;
        int second = BulletHoleDepthLayers.firstFree(used);
        used[second] = true;
        int third = BulletHoleDepthLayers.firstFree(used);

        assertEquals(0, first);
        assertEquals(1, second);
        assertEquals(2, third);
        assertTrue(first != second && second != third && first != third);
    }

    @Test
    void aFreedLayerIsReusedSoDisplacementDoesNotAccumulate() {
        boolean[] used = new boolean[BulletHoleDepthLayers.MAX_LAYERS];
        used[0] = true;
        used[1] = true;
        used[2] = true;

        used[1] = false;

        assertEquals(1, BulletHoleDepthLayers.firstFree(used),
                "the freed middle layer is reused instead of allocating a new high layer");
    }

    @Test
    void aFullyOccupiedFaceStopsAtTheHighestBoundedLayer() {
        boolean[] used = new boolean[BulletHoleDepthLayers.MAX_LAYERS];
        java.util.Arrays.fill(used, true);

        assertEquals(BulletHoleDepthLayers.MAX_LAYERS - 1, BulletHoleDepthLayers.firstFree(used));
    }

    @Test
    void thePerDecalOffsetsAreTinyUniqueAndStable() {
        assertEquals(0.0, BulletHoleDepthLayers.offsetFor(0));
        assertEquals(BulletHoleDepthLayers.LAYER_OFFSET, BulletHoleDepthLayers.offsetFor(1));
        assertEquals(2.0 * BulletHoleDepthLayers.LAYER_OFFSET, BulletHoleDepthLayers.offsetFor(2));
        assertEquals(BulletHoleDepthLayers.offsetFor(7), BulletHoleDepthLayers.offsetFor(7),
                "a layer always resolves to the same offset, so the decal's stored offset never changes");
        assertTrue(BulletHoleDepthLayers.offsetFor(2) > BulletHoleDepthLayers.offsetFor(1));
    }

    @Test
    void theTotalDisplacementRemainsVisuallyImperceptible() {
        double worstCase = BulletHolePlacement.SURFACE_OFFSET + BulletHoleDepthLayers.MAX_LAYER_OFFSET;
        assertTrue(worstCase <= 0.005,
                "the base surface offset plus every overlap layer must stay below five millimetres, but was "
                        + worstCase);
    }

    @Test
    void eachLayerGetsItsOwnIncreasingViewBias() {
        assertEquals(1.0F, BulletHoleDepthLayers.biasFor(0), 1.0E-6F);
        assertTrue(BulletHoleDepthLayers.biasFor(1) > BulletHoleDepthLayers.biasFor(0));
        assertTrue(BulletHoleDepthLayers.biasFor(2) > BulletHoleDepthLayers.biasFor(1));
        assertTrue(Float.isFinite(BulletHoleDepthLayers.biasFor(BulletHoleDepthLayers.MAX_LAYERS - 1)));
    }
}
