package com.arg_studios.arg_weaponry.attachment.client.gui.preview;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

import java.util.List;

/**
 * Where the attachment preview sits in the panel and how the model is framed inside it.
 *
 * <p>Pure: it walks the parsed geometry and returns numbers, so the framing can be asserted without a framebuffer. The preview
 * renderer only turns {@link Framing} into matrix calls.</p>
 *
 * <h2>Framing</h2>
 * <p>An attachment is small - the shipped scope is about two model units, i.e. an eighth of a block - so a naive "same scale as
 * a weapon" preview shows a speck. The framing therefore measures the model's real bounds from its meshes (not from the bone
 * pivots, which routinely sit far outside the geometry) and scales those bounds to {@link #FILL} of the shorter edge of the
 * preview square. The centre of those bounds is translated to the origin, so the model turns about itself instead of orbiting
 * off-screen.</p>
 *
 * <h2>Rotation</h2>
 * <p>A fixed three-quarter view - {@link #YAW} and {@link #PITCH} - because a preview that changes angle whenever the selection
 * changes is harder to compare between attachments. The attachment's {@code display_views} are not used here: they describe how
 * the item is held, dropped or shelved, which is a different question from how it should be presented in this panel.</p>
 */
public final class AttachmentPreviewLayout {

    /** The preview square's edge length in GUI pixels. */
    public static final int SIZE = 46;

    /** The margin between the preview square and the information panel's right edge. */
    public static final int MARGIN = 4;

    /** How much of the preview's shorter edge the model may occupy. */
    public static final float FILL = 0.74F;

    /** The preview's orbit yaw, in degrees. */
    public static final float YAW = 32.0F;

    /** The preview's orbit pitch, in degrees. */
    public static final float PITCH = 14.0F;

    /** The scale used when the model has no measurable geometry, in pixels per model unit. */
    public static final float FALLBACK_SCALE = 2.0F;

    private AttachmentPreviewLayout() {
    }

    /**
     * The model-space bounds of a preview model.
     *
     * @param minX the smallest x
     * @param minY the smallest y
     * @param minZ the smallest z
     * @param maxX the largest x
     * @param maxY the largest y
     * @param maxZ the largest z
     * @param empty whether the model carries no drawable geometry
     */
    public record Bounds(float minX, float minY, float minZ, float maxX, float maxY, float maxZ, boolean empty) {

        /** @return the centre x, {@code 0} when the bounds are empty. */
        public float centreX() {
            return empty ? 0.0F : (minX + maxX) * 0.5F;
        }

        /** @return the centre y, {@code 0} when the bounds are empty. */
        public float centreY() {
            return empty ? 0.0F : (minY + maxY) * 0.5F;
        }

        /** @return the centre z, {@code 0} when the bounds are empty. */
        public float centreZ() {
            return empty ? 0.0F : (minZ + maxZ) * 0.5F;
        }

        /** @return the largest edge length, {@code 0} when the bounds are empty. */
        public float largestExtent() {
            if (empty) {
                return 0.0F;
            }
            return Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));
        }
    }

    /**
     * How to draw one preview.
     *
     * @param scale       pixels per model unit
     * @param centreX     the model-space x the view is centred on
     * @param centreY     the model-space y the view is centred on
     * @param centreZ     the model-space z the view is centred on
     * @param yaw         the orbit yaw in degrees
     * @param pitch       the orbit pitch in degrees
     * @param drawable    whether the model has any geometry to draw
     */
    public record Framing(float scale, float centreX, float centreY, float centreZ, float yaw, float pitch,
                          boolean drawable) {
    }

    /**
     * @param model the parsed preview model, may be {@code null}
     * @return its model-space bounds, empty when there is nothing to draw
     */
    public static Bounds bounds(WeaponModel model) {
        if (model == null) {
            return empty();
        }
        return bounds(model.bonesInOrder());
    }

    /**
     * @param bones the model's bones, may be {@code null}
     * @return the bounds of every vertex they carry
     */
    public static Bounds bounds(List<ModelBone> bones) {
        if (bones == null || bones.isEmpty()) {
            return empty();
        }
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        float maxZ = -Float.MAX_VALUE;
        boolean seen = false;
        for (ModelBone bone : bones) {
            if (bone == null) {
                continue;
            }
            for (BoneMesh mesh : bone.meshes()) {
                float[] positions = mesh.positionsUnsafe();
                for (int index = 0; index + 2 < positions.length; index += 3) {
                    minX = Math.min(minX, positions[index]);
                    minY = Math.min(minY, positions[index + 1]);
                    minZ = Math.min(minZ, positions[index + 2]);
                    maxX = Math.max(maxX, positions[index]);
                    maxY = Math.max(maxY, positions[index + 1]);
                    maxZ = Math.max(maxZ, positions[index + 2]);
                    seen = true;
                }
            }
        }
        return seen ? new Bounds(minX, minY, minZ, maxX, maxY, maxZ, false) : empty();
    }

    /**
     * @param bounds  the model's bounds
     * @param rectWidth  the preview square's width in pixels
     * @param rectHeight the preview square's height in pixels
     * @return how to draw it, never {@code null}
     */
    public static Framing framing(Bounds bounds, int rectWidth, int rectHeight) {
        Bounds effective = bounds == null ? empty() : bounds;
        int edge = Math.max(1, Math.min(rectWidth, rectHeight));
        float extent = effective.largestExtent();
        float scale = extent > 0.0001F ? (edge * FILL) / extent : FALLBACK_SCALE;
        return new Framing(scale, effective.centreX(), effective.centreY(), effective.centreZ(), YAW, PITCH,
                !effective.empty());
    }

    /**
     * @param panelX      the information panel's left edge
     * @param panelWidth  the information panel's width
     * @return the preview square's left edge
     */
    public static int rectX(int panelX, int panelWidth) {
        return panelX + Math.max(0, panelWidth - SIZE - MARGIN);
    }

    /**
     * @param panelY      the information panel's top edge
     * @param panelHeight the information panel's height
     * @return the preview square's top edge
     */
    public static int rectY(int panelY, int panelHeight) {
        return panelY + Math.max(0, (panelHeight - SIZE) / 2);
    }

    private static Bounds empty() {
        return new Bounds(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, true);
    }
}
