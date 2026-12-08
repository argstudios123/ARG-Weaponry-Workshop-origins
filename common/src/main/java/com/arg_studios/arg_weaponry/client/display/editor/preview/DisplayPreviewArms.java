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

/**
 * First-person reference arms for the display-editor preview.
 *
 * <p>These models are baked separately from {@link PlayerArmModels}. The gameplay first-person pass
 * owns that cache; posing it here is what left the player's arms rotated after the editor closed.
 * Nothing in this class writes a file or mutates a weapon transform.</p>
 */
public final class DisplayPreviewArms {

    /** Vanilla first-person hand offset, right-hand X; left hand negates X. */
    public static final float HAND_X = 0.56F;
    public static final float HAND_Y = -0.52F;
    public static final float HAND_Z = -0.72F;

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
     * Draws a first-person arm from a private model copy, then runs {@code item} at the hand origin.
     *
     * @param poseStack the scene pose
     * @param collector the submit collector
     * @param light     packed light
     * @param left      whether this is the left hand
     * @param item      draws the edited item at the current pose
     */
    public static void submitFirstPerson(PoseStack poseStack, SubmitNodeCollector collector, int light, boolean left,
                                         Runnable item) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || poseStack == null || collector == null) {
            if (item != null) {
                item.run();
            }
            return;
        }
        PlayerSkin skin = player.getSkin();
        if (skin == null || skin.body() == null || skin.body().texturePath() == null) {
            if (item != null) {
                item.run();
            }
            return;
        }
        PlayerModel model = model(skin.model());
        if (model == null) {
            if (item != null) {
                item.run();
            }
            return;
        }
        ModelPart arm = left ? model.leftArm : model.rightArm;
        ModelPart sleeve = left ? model.leftSleeve : model.rightSleeve;
        arm.resetPose();
        sleeve.resetPose();
        arm.zRot = left ? -0.1F : 0.1F;
        sleeve.zRot = arm.zRot;
        sleeve.visible = true;
        int sign = left ? -1 : 1;
        poseStack.pushPose();
        poseStack.translate(sign * HAND_X, HAND_Y, HAND_Z);
        collector.submitModelPart(arm, poseStack, RenderTypes.entityCutout(skin.body().texturePath()), light,
                OverlayTexture.NO_OVERLAY, null);
        collector.submitModelPart(sleeve, poseStack, RenderTypes.entityCutout(skin.body().texturePath()), light,
                OverlayTexture.NO_OVERLAY, null);
        if (item != null) {
            item.run();
        }
        poseStack.popPose();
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
