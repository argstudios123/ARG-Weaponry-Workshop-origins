package com.arg_studios.arg_weaponry.weapon.bulletholes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The pure placement geometry: every face, every corner on the face plane, clamping near an edge and z-fighting offset.
 */
class BulletHolePlacementTest {

    private static final double OFFSET = BulletHolePlacement.SURFACE_OFFSET;
    private static final double[] FULL_CUBE = {0.0, 0.0, 0.0, 1.0, 1.0, 1.0};

    @Test
    void everyFacePlacesTheQuadOnThatFacesPlane() {
        record Case(BulletHolePlacement.Face face, double hitX, double hitY, double hitZ) {
        }
        List<Case> cases = List.of(
                new Case(BulletHolePlacement.Face.DOWN, 0.5, 0.0, 0.5),
                new Case(BulletHolePlacement.Face.UP, 0.5, 1.0, 0.5),
                new Case(BulletHolePlacement.Face.NORTH, 0.5, 0.5, 0.0),
                new Case(BulletHolePlacement.Face.SOUTH, 0.5, 0.5, 1.0),
                new Case(BulletHolePlacement.Face.WEST, 0.0, 0.5, 0.5),
                new Case(BulletHolePlacement.Face.EAST, 1.0, 0.5, 0.5));

        for (Case testCase : cases) {
            BulletHolePlacement.Placement placement = BulletHolePlacement.place(FULL_CUBE, testCase.face(),
                    testCase.hitX(), testCase.hitY(), testCase.hitZ(), 0.12F, 0.0, OFFSET);

            assertNotNull(placement, "the centre of " + testCase.face() + " must carry a decal");
            double plane = testCase.face().normalStep() > 0 ? 1.0 + OFFSET : -OFFSET;
            int normalIndex = testCase.face().normalAxis().ordinal();
            double[] corners = placement.corners();
            assertEquals(12, corners.length);
            for (int index = 0; index < 12; index += 3) {
                assertEquals(plane, corners[index + normalIndex], 1.0E-6,
                        "corner " + index + " must lie on the " + testCase.face() + " plane");
                for (BulletHolePlacement.Axis axis : BulletHolePlacement.Axis.values()) {
                    if (axis != testCase.face().normalAxis()) {
                        double value = corners[index + axis.ordinal()];
                        assertTrue(value >= -1.0E-6 && value <= 1.0 + 1.0E-6,
                                "corner " + index + " must stay on the block face but " + axis + "=" + value);
                    }
                }
            }
            assertEquals(0.12F, placement.size(), 1.0E-5F, "the requested size fits on a full cube");
        }
    }

    @Test
    void theQuadNormalFollowsTheFaceDirection() {
        for (BulletHolePlacement.Face face : BulletHolePlacement.Face.values()) {
            double[] hit = faceHit(face);
            BulletHolePlacement.Placement placement = BulletHolePlacement.place(FULL_CUBE, face,
                    hit[0], hit[1], hit[2], 0.12F, 0.0, OFFSET);

            assertNotNull(placement);
            double expected = face.normalStep() > 0 ? 1.0 + OFFSET : -OFFSET;
            double[] corners = placement.corners();
            assertEquals(expected, corners[face.normalAxis().ordinal()], 1.0E-6);
        }
    }

    @Test
    void aHitNearAnEdgeIsClampedInsteadOfLeavingTheFace() {
        BulletHolePlacement.Placement placement = BulletHolePlacement.place(FULL_CUBE,
                BulletHolePlacement.Face.SOUTH, 0.02, 0.02, 1.0, 0.12F, Math.PI / 4.0, OFFSET);

        assertNotNull(placement, "a small visible decal is still placed at the edge");
        double[] corners = placement.corners();
        for (int index = 0; index < 12; index += 3) {
            assertTrue(corners[index] >= -1.0E-6 && corners[index] <= 1.0 + 1.0E-6);
            assertTrue(corners[index + 1] >= -1.0E-6 && corners[index + 1] <= 1.0 + 1.0E-6);
        }
    }

    @Test
    void aHitOutsideTheFaceBoxIsRejected() {
        assertNull(BulletHolePlacement.place(FULL_CUBE, BulletHolePlacement.Face.UP,
                1.5, 1.0, 0.5, 0.12F, 0.0, OFFSET));
        assertNull(BulletHolePlacement.place(FULL_CUBE, BulletHolePlacement.Face.UP,
                0.5, 1.0, 0.5, 0.0F, 0.0, OFFSET));
    }

    @Test
    void theFaceBoxSelectionPrefersTheBoxTheHitActuallyBelongsTo() {
        double[] slab = {0.4, 0.4, 0.4, 0.6, 0.5, 0.6};
        double[] selected = BulletHolePlacement.selectFaceBox(List.of(FULL_CUBE, slab),
                BulletHolePlacement.Face.UP, 0.5, 0.5, 0.5);

        assertNotNull(selected);
        assertEquals(0.5, selected[4], 1.0E-9, "the slab top, not the full cube top, is the hit face");
    }

    @Test
    void theSurfaceOffsetIsSmallEnoughToRemainFlush() {
        assertTrue(BulletHolePlacement.SURFACE_OFFSET >= 0.001,
                "the base offset must still keep the decal outside the block depth");
        assertTrue(BulletHolePlacement.SURFACE_OFFSET <= 0.003,
                "the base offset must be visually flush against the surface");
    }

    @Test
    void everyCornerOnEveryFaceReceivesTheNormalOffsetAtAnyRotation() {
        double[] angles = {0.0, Math.PI / 4.0, Math.PI / 2.0};
        for (BulletHolePlacement.Face face : BulletHolePlacement.Face.values()) {
            double[] hit = faceHit(face);
            double plane = face.normalStep() > 0 ? 1.0 : 0.0;
            double expected = plane + face.normalStep() * OFFSET;
            int normalIndex = face.normalAxis().ordinal();
            for (double angle : angles) {
                BulletHolePlacement.Placement placement = BulletHolePlacement.place(FULL_CUBE, face,
                        hit[0], hit[1], hit[2], 0.12F, angle, OFFSET);

                assertNotNull(placement, face + " at angle " + angle + " must place");
                double[] corners = placement.corners();
                for (int index = 0; index < 12; index += 3) {
                    assertEquals(expected, corners[index + normalIndex], 1.0E-6,
                            "corner " + index + " on " + face + " at angle " + angle
                                    + " must be lifted by exactly the surface offset");
                }
            }
        }
    }

    @Test
    void everyFaceAppliesTheStoredDepthLayerOffsetAlongItsNormal() {
        int depthLayer = 5;
        double layerOffset = BulletHoleDepthLayers.offsetFor(depthLayer);
        double totalOffset = BulletHolePlacement.SURFACE_OFFSET + layerOffset;

        for (BulletHolePlacement.Face face : BulletHolePlacement.Face.values()) {
            double[] hit = faceHit(face);
            BulletHolePlacement.Placement placement = BulletHolePlacement.place(FULL_CUBE, face,
                    hit[0], hit[1], hit[2], 0.12F, 0.0, totalOffset);

            assertNotNull(placement);
            double expected = (face.normalStep() > 0 ? 1.0 : 0.0)
                    + face.normalStep() * totalOffset;
            int normalIndex = face.normalAxis().ordinal();
            double[] corners = placement.corners();
            for (int index = 0; index < 12; index += 3) {
                assertEquals(expected, corners[index + normalIndex], 1.0E-6,
                        "the stored depth layer must be independent of the face orientation");
            }
        }
    }

    private static double[] faceHit(BulletHolePlacement.Face face) {
        return switch (face) {
            case DOWN -> new double[]{0.5, 0.0, 0.5};
            case UP -> new double[]{0.5, 1.0, 0.5};
            case NORTH -> new double[]{0.5, 0.5, 0.0};
            case SOUTH -> new double[]{0.5, 0.5, 1.0};
            case WEST -> new double[]{0.0, 0.5, 0.5};
            case EAST -> new double[]{1.0, 0.5, 0.5};
        };
    }
}
