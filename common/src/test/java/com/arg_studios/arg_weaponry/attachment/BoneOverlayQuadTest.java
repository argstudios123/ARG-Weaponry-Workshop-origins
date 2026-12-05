package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.render.BoneOverlayQuad;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The scope overlay geometry: where the quad sits relative to the {@code scope_overlay} cube, in which order the corners
 * come out, and how the texture is laid on it.
 */
class BoneOverlayQuadTest {

    @Test
    void theQuadTakesTheExtentOfTheOverlayCubeAndSitsOnItsEyeSideFace() {
        ModelBone overlay = overlayBone();
        BoneOverlayQuad.Corner[] corners =
                BoneOverlayQuad.corners(overlay, 0.0, BoneOverlayQuad.DEPTH_OFFSET);

        assertEquals(4, corners.length);
        // X/Y extent of the cube's front face: 2 units wide, 6 units tall, centred on x = 0, y = 1.875.
        assertEquals(-1.0F, corners[0].x(), 1.0E-4F);
        assertEquals(1.0F, corners[1].x(), 1.0E-4F);
        assertEquals(-1.125F, corners[0].y(), 1.0E-4F);
        assertEquals(4.875F, corners[2].y(), 1.0E-4F);
        // The eye side is the cube's largest Z (5.9 in this mesh): the quad has to stay visible, so it is not buried
        // inside an opaque lens.
        assertEquals(5.9F, BoneOverlayQuad.bounds(overlay).maxZ(), 1.0E-4F, "the fixture's eye-side face");
        assertTrue(corners[0].z() > 5.9F, "the quad must be on the eye side of the cube, not inside it");
        assertEquals(5.9F + BoneOverlayQuad.DEPTH_OFFSET, corners[0].z(), 1.0E-4F);
        assertEquals(corners[0].z(), corners[2].z(), 1.0E-4F, "the quad is planar");
    }

    @Test
    void theCornersComeOutInPrimitiveOrderWithTheImageUpright() {
        BoneOverlayQuad.Corner[] corners = BoneOverlayQuad.corners(overlayBone(), 0.0, 0.02F);

        // bottom-left, bottom-right, top-right, top-left
        assertTrue(corners[0].x() < corners[1].x());
        assertTrue(corners[0].y() < corners[2].y());
        assertEquals(0.0F, corners[0].u(), 0.0F);
        assertEquals(1.0F, corners[1].u(), 0.0F);
        assertEquals(0.0F, corners[3].u(), 0.0F);
        // v = 0 is the top row of the image, so the upper corners take it.
        assertEquals(1.0F, corners[0].v(), 0.0F);
        assertEquals(0.0F, corners[2].v(), 0.0F);
        assertEquals(0.0F, corners[3].v(), 0.0F);
    }

    @Test
    void anExplicitSizeOverridesTheGeometryAndStaysCentred() {
        BoneOverlayQuad.Corner[] corners = BoneOverlayQuad.corners(overlayBone(), 4.0, 0.02F);

        assertEquals(-2.0F, corners[0].x(), 1.0E-4F);
        assertEquals(2.0F, corners[1].x(), 1.0E-4F);
        assertEquals(1.875F - 2.0F, corners[0].y(), 1.0E-4F);
        assertEquals(1.875F + 2.0F, corners[2].y(), 1.0E-4F);
    }

    @Test
    void aBoneWithoutGeometryFallsBackToItsPivotAndTheDefaultSize() {
        ModelBone anchor = new ModelBone("scope_overlay", null, new Vec3(0, 2, 5), Vec3.ZERO, List.of(), List.of());

        assertTrue(BoneOverlayQuad.bounds(anchor).empty());
        BoneOverlayQuad.Corner[] corners = BoneOverlayQuad.corners(anchor, 0.0, 0.5F);

        float half = (float) (BoneOverlayQuad.DEFAULT_SIZE / 2.0);
        assertEquals(-half, corners[0].x(), 1.0E-4F);
        assertEquals(2.0F - half, corners[0].y(), 1.0E-4F);
        assertEquals(5.5F, corners[0].z(), 1.0E-4F, "pivot z 5 plus the offset, on the eye side");
    }

    @Test
    void aNegativeOffsetIsClampedInsteadOfPullingTheQuadIntoTheCube() {
        BoneOverlayQuad.Corner[] corners = BoneOverlayQuad.corners(overlayBone(), 0.0, -3.0F);

        assertEquals(5.9F, corners[0].z(), 1.0E-4F, "the quad stays on the face instead of sinking into it");
    }

    @Test
    void aBoneWithoutGeometryReportsEmptyBounds() {
        assertTrue(BoneOverlayQuad.bounds(null).empty());
        assertFalse(BoneOverlayQuad.bounds(overlayBone()).empty());
    }

    /**
     * @return the shipped scope's overlay bone: a 2x6x0.2 cube at the front of the tube
     */
    private static ModelBone overlayBone() {
        float[] positions = new float[] {
                -1.0F, -1.125F, 5.7F,
                1.0F, -1.125F, 5.7F,
                1.0F, 4.875F, 5.7F,
                -1.0F, 4.875F, 5.7F,
                -1.0F, -1.125F, 5.9F,
                1.0F, -1.125F, 5.9F,
                1.0F, 4.875F, 5.9F,
                -1.0F, 4.875F, 5.9F
        };
        int[] indices = new int[] {0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7};
        BoneMesh mesh = new BoneMesh(positions, new float[positions.length], new float[positions.length / 3 * 2],
                indices, 2, BoneMesh.Source.CUBE);
        return new ModelBone("scope_overlay", "sassy_scope", new Vec3(0.0F, 1.875F, 5.75F), Vec3.ZERO,
                List.of(mesh), List.of());
    }
}
