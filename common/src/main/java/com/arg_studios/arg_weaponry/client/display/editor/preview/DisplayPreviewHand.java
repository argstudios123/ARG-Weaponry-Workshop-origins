package com.arg_studios.arg_weaponry.client.display.editor.preview;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Vanilla third-person held-item placement, copied from {@code ItemInHandLayer}.
 *
 * <p>After the arm's {@code translateAndRotate}, vanilla does {@code rotateX(-90)}, {@code rotateY(180)},
 * then {@code translate(±1/16, 0.125, -0.625)}. The display_views transform is applied on top of that,
 * which is what the in-game third-person layer does for ARG items.</p>
 */
public final class DisplayPreviewHand {

    /** Vanilla {@code ItemInHandLayer} X offset for the right hand, in blocks. */
    public static final float HAND_X = 1.0F / 16.0F;

    /** Vanilla {@code ItemInHandLayer} Y offset after the -90° X rotation, in blocks. */
    public static final float HAND_Y = 0.125F;

    /** Vanilla {@code ItemInHandLayer} Z offset, in blocks. */
    public static final float HAND_Z = -0.625F;

    private DisplayPreviewHand() {
    }

    /**
     * The translation vanilla applies after posing the arm, before the item's display transform.
     *
     * @param leftHand whether this is the left hand
     * @return (x, y, z) in blocks
     */
    public static Vector3f itemOffset(boolean leftHand) {
        return new Vector3f(leftHand ? -HAND_X : HAND_X, HAND_Y, HAND_Z);
    }

    /**
     * The rotation vanilla applies after posing the arm ({@code Rx(-90) * Ry(180)}).
     *
     * @return the matrix
     */
    public static Matrix4f itemRotation() {
        return new Matrix4f()
                .rotateX((float) Math.toRadians(-90.0F))
                .rotateY((float) Math.toRadians(180.0F));
    }

    /**
     * The full vanilla hand-to-item matrix: rotation then translation.
     *
     * @param leftHand whether this is the left hand
     * @return the matrix
     */
    public static Matrix4f itemPlacement(boolean leftHand) {
        Vector3f offset = itemOffset(leftHand);
        return itemRotation().translate(offset.x, offset.y, offset.z);
    }
}
