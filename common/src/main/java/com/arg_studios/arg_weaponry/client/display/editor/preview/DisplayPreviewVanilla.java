package com.arg_studios.arg_weaponry.client.display.editor.preview;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Parent matrices copied from vanilla 26.3 renderers, applied before {@code display_views}.
 *
 * <p>Each method is the transform that renderer applies around the item, so the preview can
 * multiply {@link com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement#localTransform}
 * on top and match in-game.</p>
 */
public final class DisplayPreviewVanilla {

    /** {@code FirstPersonHandsAndItemsRenderer#applyItemArmTransform} at rest. */
    public static final float FIRST_PERSON_X = 0.56F;
    public static final float FIRST_PERSON_Y = -0.52F;
    public static final float FIRST_PERSON_Z = -0.72F;

    /** {@code ItemFrameRenderer} item Z after the frame, in blocks. */
    public static final float ITEM_FRAME_ITEM_Z = 0.4375F;

    /** {@code ItemFrameRenderer} item scale. */
    public static final float ITEM_FRAME_ITEM_SCALE = 0.5F;

    /** {@code ShelfRenderer} item scale. */
    public static final float SHELF_ITEM_SCALE = 0.25F;

    /** {@code ShelfRenderer} front-face Z of the centre slot, in blocks. */
    public static final float SHELF_ITEM_Z = -0.25F;

    /** Centre slot index in a 3-wide shelf. */
    public static final int SHELF_CENTRE_SLOT = 1;

    private DisplayPreviewVanilla() {
    }

    /**
     * Resting first-person held-item offset ({@code applyItemArmTransform}, no swing).
     *
     * @param leftHand whether this is the left hand
     * @return the matrix
     */
    public static Matrix4f firstPersonItem(boolean leftHand) {
        float invert = leftHand ? -1.0F : 1.0F;
        return new Matrix4f().translate(invert * FIRST_PERSON_X, FIRST_PERSON_Y, FIRST_PERSON_Z);
    }

    /**
     * South-facing item-frame item placement after the frame has been rotated to face the camera.
     *
     * <p>{@code ItemFrameRenderer}: {@code Ry(180)} (south), {@code T(0, 0, 0.4375)}, {@code S(0.5)},
     * then {@code ItemDisplayContext.FIXED}.</p>
     *
     * @return the matrix
     */
    public static Matrix4f itemFrameItem() {
        return new Matrix4f()
                .rotateY((float) Math.PI)
                .translate(0.0F, 0.0F, ITEM_FRAME_ITEM_Z)
                .scale(ITEM_FRAME_ITEM_SCALE);
    }

    /**
     * South-facing item-frame block model ({@code T(-0.5, -0.5, -0.5)} after the same {@code Ry(180)}).
     *
     * @return the matrix
     */
    public static Matrix4f itemFrameModel() {
        return new Matrix4f()
                .rotateY((float) Math.PI)
                .translate(-0.5F, -0.5F, -0.5F);
    }

    /**
     * Oak shelf block placed so its 0..1 model is centred on the scene origin.
     *
     * @return the matrix
     */
    public static Matrix4f shelfBlock() {
        return new Matrix4f().translate(-0.5F, -0.5F, -0.5F);
    }

    /**
     * Centre-slot shelf item placement from {@code ShelfRenderer#submitItem}.
     *
     * <p>{@code T(0.5, 0.5, 0.5) * Ry(180) * T(0, 0, -0.25) * S(0.25) * T(0, bboxY, 0)}, then
     * {@code ItemDisplayContext.ON_SHELF}.</p>
     *
     * @param minY model bounding-box min Y in item space
     * @param maxY model bounding-box max Y in item space
     * @return the matrix
     */
    public static Matrix4f shelfItem(float minY, float maxY) {
        float offsetY = -minY - (maxY - minY) * 0.5F;
        return new Matrix4f()
                .translate(0.5F, 0.5F, 0.5F)
                .rotateY((float) Math.PI)
                .translate(0.0F, 0.0F, SHELF_ITEM_Z)
                .scale(SHELF_ITEM_SCALE)
                .translate(0.0F, offsetY, 0.0F);
    }

    /**
     * Mannequin framing used by the preview around the player renderer.
     *
     * @return the matrix
     */
    public static Matrix4f mannequin() {
        return new Matrix4f()
                .translate(0.0F, -0.95F, 0.0F)
                .rotateY((float) Math.PI)
                .scale(1.6F);
    }

    /**
     * Third-person held-item parent: mannequin framing times vanilla entity + ITEM arm +
     * {@code ItemInHandLayer}.
     *
     * @param leftHand whether this is the left hand
     * @return the matrix
     */
    public static Matrix4f thirdPersonItem(boolean leftHand) {
        return mannequin().mul(DisplayPreviewHand.entityItemPlacement(leftHand));
    }

    /**
     * Centre of an axis-aligned box.
     *
     * @param min minimum corner
     * @param max maximum corner
     * @return the centre
     */
    public static Vector3f boxCentre(Vector3f min, Vector3f max) {
        return new Vector3f((min.x + max.x) * 0.5F, (min.y + max.y) * 0.5F, (min.z + max.z) * 0.5F);
    }
}
