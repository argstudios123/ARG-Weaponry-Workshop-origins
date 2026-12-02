package com.arg_studios.arg_weaponry.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.DisplayTransformMatrix;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * The static display path must reproduce Blockbench's item space and must not inherit the first-person view scale or anchor.
 *
 * <p>{@code display_views} are authored against the <em>item origin</em>: the centre of the model's {@code 16} unit block, which
 * is {@code (0, 8, 0)} in Bedrock geometry coordinates. Blockbench's Display mode reproduces that by placing the model group at
 * {@code (0, -8, 0)} inside {@code display_base}, so a static weapon needs exactly one model-unit conversion ({@code 1/16}),
 * the Bedrock-to-Minecraft X handedness conversion and that one origin alignment. The first-person
 * {@link ViewBoneTransform#SCALE} and {@code default_view} inverse belong only to the camera-space pass.</p>
 */
class ViewBoneTransformStaticPlacementTest {

    @Test
    void sixteenModelUnitsBecomeOneBlockWithoutTheFirstPersonScale() {
        Matrix4f placement = ViewBoneTransform.staticItemPlacement();
        Vector3f mapped = placement.transformPosition(new Vector3f(16.0F, 8.0F, -4.0F));

        assertEquals(-1.0F, mapped.x, 1.0E-6F, "X is mirrored once into Minecraft space");
        assertEquals(0.0F, mapped.y, 1.0E-6F, "the block centre is the item origin, and 16 model units are one block");
        assertEquals(-0.25F, mapped.z, 1.0E-6F);
    }

    @Test
    void theBlockCentreIsAlignedOntoTheItemOrigin() {
        Matrix4f placement = ViewBoneTransform.staticItemPlacement();

        // Blockbench: display_base * T(0, -8, 0) * model. The point it calls the origin is the centre of the 16-unit block.
        assertVector(placement.transformPosition(new Vector3f(0.0F, 8.0F, 0.0F)), 0.0F, 0.0F, 0.0F,
                "the block centre is the item origin");
        assertVector(placement.transformPosition(new Vector3f(0.0F, 16.0F, 0.0F)), 0.0F, 0.5F, 0.0F,
                "one block above the origin stays one block above it");
        assertVector(placement.transformPosition(new Vector3f()), 0.0F, -0.5F, 0.0F,
                "the Bedrock pivot sits half a block below the item origin, exactly like Blockbench's model group");
    }

    @Test
    void theAuthoredScaleIsAppliedOnceOnTopOfTheStaticNormalisation() {
        Matrix4f display = DisplayTransformMatrix.of(new DisplayTransform(
                new Vec3(0.0F, 0.0F, 0.0F), Vec3.ZERO, new Vec3(0.6F, 0.6F, 0.6F)));
        Matrix4f combined = new Matrix4f(display).mul(ViewBoneTransform.staticItemPlacement());

        Vector3f mapped = combined.transformPosition(new Vector3f(16.0F, 8.0F, 0.0F));
        assertEquals(-0.6F, mapped.x, 1.0E-6F, "16 model units * 1/16 * 0.6 is 0.6 block; no 0.42 factor");
        assertEquals(0.0F, mapped.y, 1.0E-6F, "the origin alignment is inside the scale, so it does not move the origin");
    }

    @Test
    void theOriginAlignmentIsScaledByTheAuthoredTransformJustLikeBlockbench() {
        // Blockbench: T * R * S * T(0, -8, 0). The model group is *inside* display_base, so the -8 is scaled and rotated.
        Matrix4f display = DisplayTransformMatrix.of(new DisplayTransform(
                new Vec3(0.0F, 0.0F, 0.0F), Vec3.ZERO, new Vec3(0.5F, 0.5F, 0.5F)));
        Matrix4f combined = new Matrix4f(display).mul(ViewBoneTransform.staticItemPlacement());

        assertVector(combined.transformPosition(new Vector3f()), 0.0F, -0.25F, 0.0F,
                "the Bedrock pivot is 0.5 block below the origin, halved by the authored scale");
    }

    @Test
    void theModelOriginIsNotMovedByTheDefaultViewAnchor() {
        // The first-person anchor is part of buildPlacement only; the static normalisation must never look at it.
        assertVector(ViewBoneTransform.staticItemPlacement().transformPosition(new Vector3f(0.0F, 8.0F, 0.0F)),
                0.0F, 0.0F, 0.0F, "the item origin stays at the origin");
    }

    private static void assertVector(Vector3f value, float x, float y, float z, String message) {
        assertEquals(x, value.x, 1.0E-6F, message + " (x)");
        assertEquals(y, value.y, 1.0E-6F, message + " (y)");
        assertEquals(z, value.z, 1.0E-6F, message + " (z)");
    }
}
