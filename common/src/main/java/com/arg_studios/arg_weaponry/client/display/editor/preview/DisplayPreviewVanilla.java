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

    /** {@code FirstPersonHandsAndItemsRenderer#applyItemArmTransform} at rest, camera space. */
    public static final float FIRST_PERSON_X = 0.56F;
    public static final float FIRST_PERSON_Y = -0.52F;
    public static final float FIRST_PERSON_Z = -0.72F;

    /**
     * Blockbench {@code setDisplayArea(±9.039, -8.318+24, 20.8)} in blocks: the first-person
     * item/arm origin in world space when the camera is at {@link DisplayPreviewCamera#FIRST_PERSON}.
     */
    public static final float FIRST_PERSON_AREA_X = 9.039F / 16.0F;
    public static final float FIRST_PERSON_AREA_Y = 15.682F / 16.0F;
    public static final float FIRST_PERSON_AREA_Z = 20.8F / 16.0F;

    /**
     * Sit a 0..1 block model on the preview grid: xz-centred, bottom at y=0.
     *
     * <p>A vanilla block occupies {@code [0, 1]} in each axis. This translation maps that cube
     * onto {@code [-0.5, 0.5] × [0, 1] × [-0.5, 0.5]} so the scene sits on the grid at the
     * preview origin, matching Blockbench's Frame/Shelf cameras.</p>
     */
    public static final float SIT_ON_GRID = -0.5F;

    /**
     * {@code ItemFrameRenderer} offset along the facing, in blocks
     * ({@code direction.step * 0.46875}).
     */
    public static final float ITEM_FRAME_ENTITY_OFFSET = 0.46875F;

    /** {@code ItemFrameRenderer} item Z after the frame rotation, in blocks. */
    public static final float ITEM_FRAME_ITEM_Z = 0.4375F;

    /** {@code ItemFrameRenderer} item scale. */
    public static final float ITEM_FRAME_ITEM_SCALE = 0.5F;

    /**
     * {@code template_item_frame} opening in 0..1 model space (the 10×10 hole at z=15.5..16).
     */
    public static final float ITEM_FRAME_OPENING_MIN = 3.0F / 16.0F;
    public static final float ITEM_FRAME_OPENING_MAX = 13.0F / 16.0F;
    public static final float ITEM_FRAME_OPENING_Z0 = 15.5F / 16.0F;

    /** Extra depth in front of the backing so the half-scale item plane is inside the slot. */
    public static final float ITEM_FRAME_SLOT_FRONT = 0.12F;

    /** {@code ShelfRenderer} item scale. */
    public static final float SHELF_ITEM_SCALE = 0.25F;

    /**
     * {@code ShelfRenderer} slot Z in the facing-local frame ({@code translate(..., -0.25)}).
     */
    public static final float SHELF_ITEM_Z = -0.25F;

    /** {@code ShelfRenderer} X spacing: {@code (slot - 1) * 0.3125}. */
    public static final float SHELF_SLOT_SPACING = 0.3125F;

    /** Centre slot index in a 3-wide shelf. */
    public static final int SHELF_CENTRE_SLOT = 1;

    /** Shelf interior Y in 0..1 block space (between the top and bottom lips). */
    public static final float SHELF_SLOT_MIN_Y = 4.0F / 16.0F;
    public static final float SHELF_SLOT_MAX_Y = 12.0F / 16.0F;

    private DisplayPreviewVanilla() {
    }

    /**
     * First-person item placement matching Blockbench's monitor {@code setDisplayArea}, in the
     * same world frame as {@link DisplayPreviewCamera#FIRST_PERSON}.
     *
     * @param leftHand whether this is the left hand
     * @return the matrix
     */
    public static Matrix4f firstPersonItem(boolean leftHand) {
        float invert = leftHand ? -1.0F : 1.0F;
        return new Matrix4f().translate(invert * FIRST_PERSON_AREA_X, FIRST_PERSON_AREA_Y, FIRST_PERSON_AREA_Z);
    }

    /**
     * Maps a vanilla 0..1 block onto the preview grid (xz-centred, sitting on y=0).
     *
     * @return the matrix
     */
    public static Matrix4f sitOnGrid() {
        return new Matrix4f().translate(SIT_ON_GRID, 0.0F, SIT_ON_GRID);
    }

    /**
     * White support block and oak shelf 0..1 model sitting on the grid.
     *
     * @return the matrix
     */
    public static Matrix4f blockOnGrid() {
        return sitOnGrid();
    }

    /**
     * {@code ItemFrameRenderer} pose after the entity is placed on the north face of the
     * sit-on-grid support block, before the frame model or the item.
     *
     * <p>Wall block at block-space origin, air block {@code (0, 0, -1)}, facing NORTH:
     * entity at {@code atCenterOf(0,0,-1).relative(NORTH, -0.46875)}, then
     * {@code T(direction * 0.46875)} with {@code yRot = 0}. Combined that is
     * {@code T(0.5, 0.5, -0.5)} in block space, then {@link #sitOnGrid()}.</p>
     *
     * @return the matrix
     */
    public static Matrix4f itemFrameEntity() {
        // atCenterOf(0,0,-1).relative(NORTH, -0.46875) then T(dir * 0.46875) nets to
        // the centre of the wall's north face: (0.5, 0.5, -0.5) in block space.
        return sitOnGrid().translate(0.5F, 0.5F, -0.5F);
    }

    /**
     * North-facing item-frame item placement from {@code ItemFrameRenderer#submit}.
     *
     * <p>{@code T(0, 0, 0.4375) * S(0.5)} after {@link #itemFrameEntity()}, then
     * {@code ItemDisplayContext.FIXED}.</p>
     *
     * @return the matrix
     */
    public static Matrix4f itemFrameItem() {
        return itemFrameEntity()
                .translate(0.0F, 0.0F, ITEM_FRAME_ITEM_Z)
                .scale(ITEM_FRAME_ITEM_SCALE);
    }

    /**
     * North-facing item-frame block model ({@code T(-0.5, -0.5, -0.5)} after
     * {@link #itemFrameEntity()}), the pose {@code ItemFrameRenderer} uses for
     * {@code minecraft:block/item_frame}.
     *
     * @return the matrix
     */
    public static Matrix4f itemFrameModel() {
        return itemFrameEntity().translate(-0.5F, -0.5F, -0.5F);
    }

    /**
     * Oak shelf block sitting on the grid, default {@code FACING=NORTH} so the opening
     * faces the camera (Blockbench Shelf).
     *
     * @return the matrix
     */
    public static Matrix4f shelfBlock() {
        return sitOnGrid();
    }

    /**
     * Centre-slot shelf item placement from {@code ShelfRenderer#submitItem}.
     *
     * @param minY model bounding-box min Y in item space
     * @param maxY model bounding-box max Y in item space
     * @return the matrix
     */
    public static Matrix4f shelfItem(float minY, float maxY) {
        return shelfItem(SHELF_CENTRE_SLOT, minY, maxY);
    }

    /**
     * One shelf-slot item placement from {@code ShelfRenderer#submitItem} for a
     * NORTH-facing shelf sitting on the grid.
     *
     * <p>{@code T(0.5, 0.5, 0.5) * Ry(-facing.toYRot()) * T((slot-1)*0.3125, 0, -0.25)
     * * S(0.25) * T(0, bboxY, 0)}, then {@code ItemDisplayContext.ON_SHELF}.
     * {@code facing=NORTH} → {@code yRot = -180}.</p>
     *
     * @param slot 0=left, 1=centre, 2=right as {@code ShelfRenderer} indexes them
     * @param minY model bounding-box min Y in item space
     * @param maxY model bounding-box max Y in item space
     * @return the matrix
     */
    public static Matrix4f shelfItem(int slot, float minY, float maxY) {
        float offsetY = -minY - (maxY - minY) * 0.5F;
        float slotX = (slot - 1) * SHELF_SLOT_SPACING;
        return sitOnGrid()
                .translate(0.5F, 0.5F, 0.5F)
                .rotateY((float) Math.PI)
                .translate(slotX, 0.0F, SHELF_ITEM_Z)
                .scale(SHELF_ITEM_SCALE)
                .translate(0.0F, offsetY, 0.0F);
    }

    /**
     * Axis-aligned bounds of the item-frame opening in preview space, expanded slightly
     * toward the camera so the half-scale item plane is inside.
     *
     * @return {minX, minY, minZ, maxX, maxY, maxZ}
     */
    public static float[] itemFrameSlotBounds() {
        Matrix4f model = itemFrameModel();
        return transformedBox(model,
                ITEM_FRAME_OPENING_MIN, ITEM_FRAME_OPENING_MIN, ITEM_FRAME_OPENING_Z0 - ITEM_FRAME_SLOT_FRONT,
                ITEM_FRAME_OPENING_MAX, ITEM_FRAME_OPENING_MAX, 1.0F);
    }

    /**
     * Axis-aligned bounds of the centre shelf slot in preview space (the opening in
     * front of the back panel, between the lips).
     *
     * @return {minX, minY, minZ, maxX, maxY, maxZ}
     */
    public static float[] shelfSlotBounds() {
        float half = SHELF_SLOT_SPACING * 0.5F;
        Vector3f origin = shelfItem(0.0F, 0.0F).transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        return new float[] {
                origin.x - half, SHELF_SLOT_MIN_Y, origin.z - 0.15F,
                origin.x + half, SHELF_SLOT_MAX_Y, origin.z + 0.15F
        };
    }

    /**
     * @param point a world-space point
     * @param box   {minX, minY, minZ, maxX, maxY, maxZ}
     * @return whether the point is inside the box
     */
    public static boolean contains(Vector3f point, float[] box) {
        return point.x >= box[0] && point.x <= box[3]
                && point.y >= box[1] && point.y <= box[4]
                && point.z >= box[2] && point.z <= box[5];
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

    private static float[] transformedBox(Matrix4f matrix, float minX, float minY, float minZ,
                                          float maxX, float maxY, float maxZ) {
        float[] box = {
                Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY
        };
        Vector3f corner = new Vector3f();
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? minX : maxX;
            float y = (i & 2) == 0 ? minY : maxY;
            float z = (i & 4) == 0 ? minZ : maxZ;
            matrix.transformPosition(x, y, z, corner);
            box[0] = Math.min(box[0], corner.x);
            box[1] = Math.min(box[1], corner.y);
            box[2] = Math.min(box[2], corner.z);
            box[3] = Math.max(box[3], corner.x);
            box[4] = Math.max(box[4], corner.y);
            box[5] = Math.max(box[5], corner.z);
        }
        return box;
    }
}
