package com.arg_studios.arg_weaponry.client.display.editor.preview;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Vanilla third-person held-item placement, copied from {@code ItemInHandLayer} and the
 * standing {@code HumanoidModel} ITEM pose.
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

    /** {@code HumanoidModel} right-arm X offset, in blocks (left is the negation). */
    public static final float ARM_PIVOT_X = 5.0F / 16.0F;

    /** {@code HumanoidModel} arm Y offset, in blocks. */
    public static final float ARM_PIVOT_Y = 2.0F / 16.0F;

    /**
     * Standing {@code ArmPose.ITEM} X rotation: {@code xRot * 0.5 - PI/10} with walk xRot 0,
     * in degrees.
     */
    public static final float ITEM_POSE_X_DEGREES = (float) Math.toDegrees(-Math.PI / 10.0);

    /** {@code AvatarRenderer#scale}: 15/16. */
    public static final float AVATAR_SCALE = 0.9375F;

    /** {@code LivingEntityRenderer} model-space Y after the Y-flip. */
    public static final float MODEL_Y = -1.501F;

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

    /**
     * Entity-renderer chain from a standing player (bodyRot 0) to the item origin, before
     * {@code display_views}.
     *
     * <p>{@code LivingEntityRenderer.submit} does {@code Ry(180 - bodyRot)}, {@code S(-1,-1,1)},
     * {@code AvatarRenderer} {@code S(0.9375)}, {@code T(0, -1.501, 0)}, then the ITEM-posed arm
     * and {@link #itemPlacement}.</p>
     *
     * @param leftHand whether this is the left hand
     * @return the matrix
     */
    public static Matrix4f entityItemPlacement(boolean leftHand) {
        float armX = leftHand ? ARM_PIVOT_X : -ARM_PIVOT_X;
        Matrix4f m = new Matrix4f();
        m.rotateY((float) Math.toRadians(180.0F));
        m.scale(-1.0F, -1.0F, 1.0F);
        m.scale(AVATAR_SCALE);
        m.translate(0.0F, MODEL_Y, 0.0F);
        m.translate(armX, ARM_PIVOT_Y, 0.0F);
        m.rotateX((float) Math.toRadians(ITEM_POSE_X_DEGREES));
        m.mul(itemPlacement(leftHand));
        return m;
    }
}
