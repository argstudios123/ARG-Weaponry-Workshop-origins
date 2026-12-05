package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.muzzle.MuzzleFlashQuad;
import com.arg_studios.arg_weaponry.weapon.muzzle.MuzzleFlashSpriteSheet;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * One resolved muzzle-flash quad: which bone carries it, which sprite frame it shows, and the pipeline to draw it with.
 *
 * <h2>Why the quad is not drawn by the weapon renderer</h2>
 * <p>The flash belongs to a <em>bone</em>, and two different walks can stand on that bone: the weapon's own hierarchy (the
 * configured {@code muzzle_flash} bone of the weapon model) and an installed attachment's hierarchy (a bone the attachment
 * declares with {@code use_muzzle_flash_bone}/{@code bones}, drawn at the weapon's connector). Both walks build the same
 * pose - mount, alignment, authored transforms, animation, recoil - so the quad geometry and its writer must live in one
 * place that either walk can call. That place is this record: {@link #submit(ModelBone, PoseStack, SubmitNodeCollector)}
 * writes the corners in the bone's own frame, exactly as the weapon side always did.</p>
 *
 * <p>{@link #path()} says which walk owns the draw: the empty string is the weapon, anything else is the slot path of the
 * installed attachment whose model declares the bone. A walk only draws the draws that belong to it, which is what keeps an
 * attachment flash and the weapon flash from appearing at the same time.</p>
 *
 * @param path       the slot path of the attachment that owns the bone, or the empty string for the weapon itself
 * @param bone       the bone the quad is written in
 * @param frame      the sprite-sheet frame of this moment
 * @param renderType the additive emissive pipeline of the sheet
 * @param size       the edge length in blocks
 */
public record MuzzleFlashDraw(String path, String bone, MuzzleFlashSpriteSheet.Frame frame, RenderType renderType,
                              float size) {

    /** Packed light for a fully lit vertex: a flash is light, not lit geometry. */
    private static final int FULL_BRIGHT = 0xF000F0;

    public MuzzleFlashDraw {
        path = path == null ? "" : path;
        if (bone == null) {
            throw new IllegalArgumentException("A muzzle-flash draw needs a bone");
        }
    }

    /** @return whether the weapon's own hierarchy owns this draw. */
    public boolean belongsToWeapon() {
        return path.isEmpty();
    }

    /**
     * @param walkPath the slot path the current walk is drawing, empty for the weapon
     * @param boneName the bone the walk stands on
     * @return whether this draw must be submitted by that walk on that bone
     */
    public boolean matches(String walkPath, String boneName) {
        String walk = walkPath == null ? "" : walkPath;
        return walk.equals(path) && bone.equals(boneName);
    }

    /**
     * Submits the quad of this draw, in the frame of the bone the caller stands on.
     *
     * <p>The corners come from {@link MuzzleFlashQuad}, which centres them on the bone's pivot and lays them in the bone's
     * own {@code X/Y} plane, so the flash inherits the whole transform chain instead of facing the camera. The edge length
     * is authored in blocks while bone space is model units, so the accumulated uniform scale is read from the pose matrix
     * itself - correct for the first-person placement, the aiming blend and an item transform alike.</p>
     *
     * @param bone      the bone the pose stack is positioned at
     * @param poseStack the pose stack, positioned at that bone
     * @param collector the submit node collector of the pass
     */
    public void submit(ModelBone bone, PoseStack poseStack, SubmitNodeCollector collector) {
        Matrix4f pose = poseStack.last().pose();
        Vector3f xAxis = pose.getColumn(0, new Vector3f());
        float blocksPerUnit = MuzzleFlashQuad.blocksPerUnit(xAxis.x, xAxis.y, xAxis.z);
        MuzzleFlashQuad.Corner[] corners = MuzzleFlashQuad.corners(bone.pivot(), size, blocksPerUnit, frame);
        collector.submitCustomGeometry(poseStack, renderType,
                (captured, buffer) -> write(corners, captured, buffer));
    }

    /**
     * Writes one muzzle-flash quad.
     *
     * <p>The flash is not weapon geometry: it is one additive emissive quad submitted in the attachment bone's frame, so it
     * keeps its own writer and full-bright light instead of going through {@code MeshVertexWriter} with the weapon's
     * pipeline. The frame is selected through the UVs, so one uploaded sheet serves every frame.</p>
     *
     * @param corners the quad's corners, in primitive order
     * @param pose    the pose the collector captured
     * @param buffer  the buffer of the custom geometry node
     */
    private static void write(MuzzleFlashQuad.Corner[] corners, PoseStack.Pose pose, VertexConsumer buffer) {
        for (MuzzleFlashQuad.Corner corner : corners) {
            buffer.addVertex(pose, corner.x(), corner.y(), corner.z())
                    .setColor(255, 255, 255, 255)
                    .setUv(corner.u(), corner.v())
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(FULL_BRIGHT)
                    .setNormal(pose, 0.0F, 0.0F, 1.0F);
        }
    }
}
