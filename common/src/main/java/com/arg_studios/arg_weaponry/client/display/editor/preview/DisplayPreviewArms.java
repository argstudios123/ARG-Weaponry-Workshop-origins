package com.arg_studios.arg_weaponry.client.display.editor.preview;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.render.PlayerArmModels;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Matrix4f;

/**
 * First-person reference arms for the display-editor preview.
 *
 * <p>These models are baked separately from {@link PlayerArmModels}. The pose is vanilla's first-person
 * empty-hand arm ({@code translate(0.64, -0.6, -0.72)} then the 45/120/200/-135 rotations), which is
 * what fills the bottom of the view in game. The item uses vanilla's held-item offset
 * ({@code 0.56, -0.52, -0.72}), matching Blockbench's monitor {@code setDisplayArea(9.039, 15.682, 20.8)}
 * relative to camera {@code (0, 24, 32.4)}.</p>
 */
public final class DisplayPreviewArms {

    /** Vanilla held-item first-person offset (right-hand X; left negates X). */
    public static final float HAND_X = 0.56F;
    public static final float HAND_Y = -0.52F;
    public static final float HAND_Z = -0.72F;

    /** Vanilla first-person arm shoulder offset. */
    public static final float ARM_X = 0.64F;
    public static final float ARM_Y = -0.6F;
    public static final float ARM_Z = -0.72F;

    private static PlayerModel classic;
    private static PlayerModel slim;

    private DisplayPreviewArms() {
    }

    /**
     * Drops the preview copies. Gameplay arms are invalidated too, so a leftover pose cannot survive
     * the next first-person frame.
     */
    public static synchronized void restoreGameplayArms() {
        classic = null;
        slim = null;
        PlayerArmModels.invalidate();
    }

    /**
     * Draws the frozen vanilla first-person arm ({@code renderPlayerArm} with equip=1, swing=0).
     *
     * @param poseStack the camera-space pose (eye at origin, looking forward)
     * @param collector the submit collector
     * @param light     packed light
     * @param left      whether this is the left hand
     */
    public static void submitArm(PoseStack poseStack, SubmitNodeCollector collector, int light, boolean left) {
        if (poseStack == null || collector == null) {
            return;
        }
        float sign = left ? -1.0F : 1.0F;
        poseStack.pushPose();
        poseArm(poseStack, sign);
        submitArmModel(poseStack, collector, light, left);
        poseStack.popPose();
    }

    /**
     * Draws the first-person arm in its in-game pose, then the item at the vanilla hand offset.
     *
     * @param poseStack the camera-space pose (eye at origin, looking forward)
     * @param collector the submit collector
     * @param light     packed light
     * @param left      whether this is the left hand
     * @param item      draws the edited item at the current pose
     */
    public static void submitFirstPerson(PoseStack poseStack, SubmitNodeCollector collector, int light, boolean left,
                                         Runnable item) {
        submitArm(poseStack, collector, light, left);
        if (poseStack == null) {
            return;
        }
        float sign = left ? -1.0F : 1.0F;
        poseStack.pushPose();
        poseStack.translate(sign * HAND_X, HAND_Y, HAND_Z);
        if (item != null) {
            item.run();
        }
        poseStack.popPose();
    }

    /**
     * Vanilla first-person arm pose with no swing and full equip (HeldItemRenderer.renderArm, swing=0).
     */
    public static void poseArm(PoseStack poseStack, float sign) {
        poseStack.translate(sign * ARM_X, ARM_Y, ARM_Z);
        poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(sign * 45.0F)));
        poseStack.translate(sign * -1.0F, 3.6F, 3.5F);
        poseStack.mulPose(new Matrix4f().rotateZ((float) Math.toRadians(sign * 120.0F)));
        poseStack.mulPose(new Matrix4f().rotateX((float) Math.toRadians(200.0F)));
        poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(sign * -135.0F)));
        poseStack.translate(sign * 5.6F, 0.0F, 0.0F);
    }

    private static void submitArmModel(PoseStack poseStack, SubmitNodeCollector collector, int light, boolean left) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        PlayerSkin skin = player.getSkin();
        if (skin == null || skin.body() == null || skin.body().texturePath() == null) {
            return;
        }
        PlayerModel model = model(skin.model());
        if (model == null) {
            return;
        }
        ModelPart arm = left ? model.leftArm : model.rightArm;
        ModelPart sleeve = left ? model.leftSleeve : model.rightSleeve;
        arm.resetPose();
        sleeve.resetPose();
        sleeve.visible = true;
        collector.submitModelPart(arm, poseStack, RenderTypes.entityCutout(skin.body().texturePath()), light,
                OverlayTexture.NO_OVERLAY, null);
        collector.submitModelPart(sleeve, poseStack, RenderTypes.entityCutout(skin.body().texturePath()), light,
                OverlayTexture.NO_OVERLAY, null);
    }

    private static synchronized PlayerModel model(PlayerModelType type) {
        boolean slimSkin = type == PlayerModelType.SLIM;
        PlayerModel cached = slimSkin ? slim : classic;
        if (cached != null) {
            return cached;
        }
        EntityModelSet models = Minecraft.getInstance().getEntityModels();
        if (models == null) {
            return null;
        }
        try {
            PlayerModel baked = new PlayerModel(
                    models.bakeLayer(slimSkin ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slimSkin);
            baked.resetPose();
            if (slimSkin) {
                slim = baked;
            } else {
                classic = baked;
            }
            return baked;
        } catch (RuntimeException exception) {
            Constants.LOG.warn("[ARG] Display editor preview arm model could not be baked: {}", exception.getMessage());
            return null;
        }
    }
}
