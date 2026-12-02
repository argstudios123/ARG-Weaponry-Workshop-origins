package com.arg_studios.arg_weaponry.weapon.bulletholes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Spatial overlap in the face plane, which is what gates extra depth layers. */
class BulletHoleOverlapTest {

    private static final double[] FULL_CUBE = {0.0, 0.0, 0.0, 1.0, 1.0, 1.0};

    @Test
    void coincidentQuadsOverlapOnAllSixFaces() {
        for (BulletHolePlacement.Face face : BulletHolePlacement.Face.values()) {
            double[] hit = centerHit(face);
            double[] first = quad(face, hit, 0.0);
            double[] second = quad(face, hit, 0.0);

            assertTrue(BulletHoleOverlap.overlaps(first, second, face), face + " must report overlap");
        }
    }

    @Test
    void spatiallySeparatedQuadsOnTheSameFaceDoNotOverlap() {
        for (BulletHolePlacement.Face face : BulletHolePlacement.Face.values()) {
            double[] first = quad(face, shiftedHit(face, -0.30), 0.0);
            double[] second = quad(face, shiftedHit(face, 0.30), 0.0);

            assertFalse(BulletHoleOverlap.overlaps(first, second, face),
                    face + ": decals far apart must not be treated as overlapping");
        }
    }

    @Test
    void nearbyQuadsDoOverlap() {
        for (BulletHolePlacement.Face face : BulletHolePlacement.Face.values()) {
            double[] first = quad(face, centerHit(face), 0.0);
            double[] second = quad(face, shiftedHit(face, 0.04), 0.0);

            assertTrue(BulletHoleOverlap.overlaps(first, second, face));
        }
    }

    @Test
    void rotatedQuadsAreTestedByTheirRealShape() {
        BulletHolePlacement.Face face = BulletHolePlacement.Face.SOUTH;
        double[] hit = centerHit(face);

        double[] straight = quad(face, hit, 0.0);
        double[] rotated = quad(face, hit, Math.PI / 4.0);

        assertTrue(BulletHoleOverlap.overlaps(straight, rotated, face));
    }

    @Test
    void quadsThatOnlyTouchAtAnEdgeAreNotOverlapping() {
        BulletHolePlacement.Face face = BulletHolePlacement.Face.SOUTH;
        double[] first = quad(face, shiftedHit(face, -0.06), 0.0);
        double[] second = quad(face, shiftedHit(face, 0.06), 0.0);

        assertFalse(BulletHoleOverlap.overlaps(first, second, face),
                "touching decals do not need separate depth layers");
    }

    @Test
    void farApartDecalsBothStayAtLayerZero() {
        BulletHolePlacement.Face face = BulletHolePlacement.Face.UP;
        double[] first = quad(face, shiftedHit(face, -0.30), 0.0);
        double[] second = quad(face, shiftedHit(face, 0.30), 0.0);

        boolean[] firstUsed = new boolean[BulletHoleDepthLayers.MAX_LAYERS];
        int firstLayer = BulletHoleDepthLayers.firstFree(firstUsed);
        boolean[] secondUsed = new boolean[BulletHoleDepthLayers.MAX_LAYERS];
        if (BulletHoleOverlap.overlaps(second, first, face)) {
            secondUsed[firstLayer] = true;
        }
        int secondLayer = BulletHoleDepthLayers.firstFree(secondUsed);

        assertEquals(0, firstLayer);
        assertEquals(0, secondLayer, "a spatially separate decal must not be pushed onto another layer");
        assertEquals(BulletHoleDepthLayers.offsetFor(firstLayer),
                BulletHoleDepthLayers.offsetFor(secondLayer),
                "separate decals keep exactly the same surface position");
    }

    private static double[] centerHit(BulletHolePlacement.Face face) {
        return shiftedHit(face, 0.0);
    }

    private static double[] shiftedHit(BulletHolePlacement.Face face, double shift) {
        double[] hit = {0.5, 0.5, 0.5};
        hit[face.normalAxis().ordinal()] = face.normalStep() > 0 ? 1.0 : 0.0;
        hit[face.uAxis().ordinal()] += shift;
        return hit;
    }

    private static double[] quad(BulletHolePlacement.Face face, double[] hit, double angle) {
        BulletHolePlacement.Placement placement = BulletHolePlacement.place(FULL_CUBE, face,
                hit[0], hit[1], hit[2], 0.12F, angle, BulletHolePlacement.SURFACE_OFFSET);
        assertNotNull(placement);
        return placement.corners();
    }
}
