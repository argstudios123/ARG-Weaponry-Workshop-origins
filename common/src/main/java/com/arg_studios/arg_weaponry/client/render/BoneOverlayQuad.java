package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

import java.util.List;

/**
 * The four corners of a bone overlay quad, in the frame of the bone that positions it.
 *
 * <p>One implementation serves every overlay - a scope reticle, a reflex-sight dot, a lens glow - because all of them are
 * the same primitive: a textured quad placed on a bone of the model that declares the feature. Nothing here knows which
 * {@code feature_type} produced the request, and the bone name is whatever the creator configured.</p>
 *
 * <h2>Why a quad in bone space</h2>
 * <p>The overlay texture must be <em>geometry inside the model</em>, not a screen overlay: it has to follow the bone the
 * creator marked as its reference (which may be animated), sit in front of the cube that bone carries, and be hidden by
 * the body of the model wherever the body is in front of it. That is the technique the inspected reference implementation
 * uses (look the bone up, apply its transformation, submit textured quads in that space), and it is the same technique
 * this project already uses for the muzzle flash ({@code MuzzleFlashQuad}).</p>
 *
 * <h2>Where the quad goes</h2>
 * <ul>
 *   <li>its {@code X}/{@code Y} extent is the extent of the bone's own geometry, so the texture exactly covers the cube
 *   it belongs to - no guessed size, and an explicit {@code overlay_size} can override it. A reference bone that carries
 *   no geometry falls back to a centred square of {@link #DEFAULT_SIZE} (or the configured size), so a creator may use a
 *   pure transform-only bone;</li>
 *   <li>its {@code Z} is just <em>in front of</em> the cube face the player looks through ({@code maxZ + offset}), on
 *   the eye side of the model. The shipped {@code scope_overlay} bone carries an opaque 2x2x0.5 lens box: its whole
 *   atlas tile ({@code [0,0]-[256,256]} of {@code sassy_dmr_scope.png}) has an alpha of 255 everywhere, so a plane
 *   placed behind it would be hidden by the lens in every frame rather than read through it. Drawing on the eye-side
 *   face is correct for both authorings - an opaque lens shows the reticle on its surface, and a transparent one still
 *   shows the reticle behind the glass;</li>
 *   <li>the quad lies in the bone's {@code X}/{@code Y} plane and faces {@code +Z}, the side the optic is looked
 *   through, the same orientation convention as the muzzle flash, so it turns with the weapon instead of with the
 *   camera.</li>
 * </ul>
 *
 * <h2>Texture orientation</h2>
 * <p>{@code u} runs along the model's {@code +X} and {@code v = 0} is the image's top row, which belongs to the quad's
 * upper edge because the model's {@code +Y} is up. The placement applies the project's single X handedness conversion to
 * the whole assembly, exactly as it does for the weapon's own atlas, so the overlay is authored in the same space as the
 * model it belongs to. The shipped reticles are symmetric, so this orientation is not visible on them; an asymmetric
 * overlay should be checked in game (see the implementation report's verification notes).</p>
 *
 * <p>Pure: no Minecraft type, so the placement can be asserted headlessly.</p>
 */
public final class BoneOverlayQuad {

    /** Default edge length in model units when the bone carries no geometry and no size is configured. */
    public static final double DEFAULT_SIZE = 8.0D;

    /** How far in front of the cube's eye-side face the quad sits, in model units. */
    public static final float DEPTH_OFFSET = 0.02F;

    /**
     * One corner of the quad.
     *
     * @param x model-space x in the bone's frame
     * @param y model-space y in the bone's frame
     * @param z model-space z in the bone's frame
     * @param u horizontal texture coordinate
     * @param v vertical texture coordinate
     */
    public record Corner(float x, float y, float z, float u, float v) {
    }

    /**
     * The model-space bounds of a bone's geometry.
     *
     * @param minX  the smallest x
     * @param maxX  the largest x
     * @param minY  the smallest y
     * @param maxY  the largest y
     * @param minZ  the smallest z
     * @param maxZ  the largest z
     * @param empty whether the bone carries no geometry at all
     */
    public record Bounds(float minX, float maxX, float minY, float maxY, float minZ, float maxZ, boolean empty) {

        /** @return the width along x. */
        public float width() {
            return maxX - minX;
        }

        /** @return the height along y. */
        public float height() {
            return maxY - minY;
        }

        /** @return the centre along x. */
        public float centreX() {
            return (minX + maxX) * 0.5F;
        }

        /** @return the centre along y. */
        public float centreY() {
            return (minY + maxY) * 0.5F;
        }
    }

    private BoneOverlayQuad() {
    }

    /** The number of floats {@link #rectInto(ModelBone, double, float, float[])} writes. */
    public static final int RECT_FLOATS = 5;

    /**
     * The plane the overlay quad lies on, and its extent, in the bone's own space.
     *
     * <p>Written into a caller-owned array as {@code {left, right, bottom, top, z}} so the parallax controller and the
     * renderer can share one computation without allocating: a steady-state frame reuses the same five floats.</p>
     *
     * @param bone         the overlay bone, may be {@code null}
     * @param sizeOverride an explicit edge length in model units, or {@code 0} to take it from the geometry
     * @param depthOffset  how far in front of the cube's eye-side face to sit, in model units
     * @param out          receives the five values; must have at least {@link #RECT_FLOATS} slots
     */
    public static void rectInto(ModelBone bone, double sizeOverride, float depthOffset, float[] out) {
        if (out == null || out.length < RECT_FLOATS) {
            return;
        }
        Vec3 pivot = bone == null ? Vec3.ZERO : bone.pivot();
        Bounds bounds = bounds(bone);
        float offset = Float.isFinite(depthOffset) ? Math.max(0.0F, depthOffset) : DEPTH_OFFSET;

        float left;
        float right;
        float bottom;
        float top;
        float z;
        if (bounds.empty()) {
            float half = (float) (0.5D * (Double.isFinite(sizeOverride) && sizeOverride > 0.0
                    ? sizeOverride : DEFAULT_SIZE));
            left = pivot.x() - half;
            right = pivot.x() + half;
            bottom = pivot.y() - half;
            top = pivot.y() + half;
            z = pivot.z() + offset;
        } else if (Double.isFinite(sizeOverride) && sizeOverride > 0.0) {
            float half = (float) (0.5D * sizeOverride);
            left = bounds.centreX() - half;
            right = bounds.centreX() + half;
            bottom = bounds.centreY() - half;
            top = bounds.centreY() + half;
            z = bounds.maxZ() + offset;
        } else {
            left = bounds.minX();
            right = bounds.maxX();
            bottom = bounds.minY();
            top = bounds.maxY();
            z = bounds.maxZ() + offset;
        }
        out[0] = left;
        out[1] = right;
        out[2] = bottom;
        out[3] = top;
        out[4] = z;
    }

    /**
     * Computes the bounds of the geometry attached directly to a bone.
     *
     * @param bone the overlay bone, may be {@code null}
     * @return the bounds; {@link Bounds#empty()} when the bone carries no geometry
     */
    public static Bounds bounds(ModelBone bone) {
        if (bone == null || bone.meshes().isEmpty()) {
            return empty();
        }
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE;
        float maxZ = -Float.MAX_VALUE;
        boolean seen = false;
        List<BoneMesh> meshes = bone.meshes();
        for (BoneMesh mesh : meshes) {
            float[] positions = mesh.positionsUnsafe();
            for (int index = 0; index + 2 < positions.length; index += 3) {
                float x = positions[index];
                float y = positions[index + 1];
                float z = positions[index + 2];
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
                seen = true;
            }
        }
        return seen ? new Bounds(minX, maxX, minY, maxY, minZ, maxZ, false) : empty();
    }

    private static Bounds empty() {
        return new Bounds(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, true);
    }

    /**
     * Builds the corners of the overlay quad.
     *
     * @param bone         the overlay bone
     * @param sizeOverride an explicit edge length in model units, or {@code 0} to take it from the geometry
     * @param depthOffset  how far in front of the cube's eye-side face to sit, in model units; negative values
     *                     are clamped to zero
     * @return the corners in primitive order: bottom-left, bottom-right, top-right, top-left
     */
    public static Corner[] corners(ModelBone bone, double sizeOverride, float depthOffset) {
        return corners(bone, sizeOverride, depthOffset, 0.0F, 0.0F);
    }

    /**
     * Builds the corners of the overlay quad, displaced by the optional parallax offset.
     *
     * <p>The offset is a translation in the bone's own {@code X}/{@code Y} plane, produced by
     * {@code ScopeParallax}. It is bounded by that class - to the lens' own extent and to an absolute maximum - so the quad
     * can never leave the tube, and it is zero whenever the player's line of sight passes through the lens centre. It is
     * zero as well for every feature that does not ask for parallax.</p>
     *
     * @param bone         the overlay bone
     * @param sizeOverride an explicit edge length in model units, or {@code 0} to take it from the geometry
     * @param depthOffset  how far in front of the cube's eye-side face to sit, in model units
     * @param offsetX      the parallax displacement along the bone's {@code X}, in model units
     * @param offsetY      the parallax displacement along the bone's {@code Y}, in model units
     * @return the corners in primitive order: bottom-left, bottom-right, top-right, top-left
     */
    public static Corner[] corners(ModelBone bone, double sizeOverride, float depthOffset, float offsetX,
                                   float offsetY) {
        float[] rect = new float[RECT_FLOATS];
        rectInto(bone, sizeOverride, depthOffset, rect);
        float left = rect[0] + (Float.isFinite(offsetX) ? offsetX : 0.0F);
        float right = rect[1] + (Float.isFinite(offsetX) ? offsetX : 0.0F);
        float bottom = rect[2] + (Float.isFinite(offsetY) ? offsetY : 0.0F);
        float top = rect[3] + (Float.isFinite(offsetY) ? offsetY : 0.0F);
        float z = rect[4];

        // v = 0 is the top row of the image and therefore the quad's upper edge.
        return new Corner[] {
                new Corner(left, bottom, z, 0.0F, 1.0F),
                new Corner(right, bottom, z, 1.0F, 1.0F),
                new Corner(right, top, z, 1.0F, 0.0F),
                new Corner(left, top, z, 0.0F, 0.0F)
        };
    }
}
