package com.arg_studios.arg_weaponry.client.display.editor.preview;

import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import com.arg_studios.arg_weaponry.client.display.editor.DisplayEditor;
import com.arg_studios.arg_weaponry.client.render.AttachmentStaticRenderer;
import com.arg_studios.arg_weaponry.client.render.WeaponStaticRenderer;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Renders the display editor's isolated preview scene into a picture-in-picture texture.
 *
 * <p>Nothing here touches the world, the camera or the player: the scene is built from scratch every frame from the editor's
 * live values. It uses the game's own pipelines rather than an approximation:</p>
 * <ul>
 *   <li>the weapon is submitted through {@link WeaponStaticRenderer}, the same special model renderer every world context
 *       uses, after exactly the authored {@link StaticWeaponPlacement#localTransform} matrix the item model applies;</li>
 *   <li>the third-person and head contexts draw the real {@link net.minecraft.client.renderer.entity.player.AvatarRenderer} with a freshly extracted
 *       {@link AvatarRenderState}, so the mannequin is the actual player model with the player's skin and pose; the held-item /
 *       head-slot render states of that temporary state are replaced by the preview weapon, which is why vanilla's own
 *       {@code ItemInHandLayer} and {@code CustomHeadLayer} place it exactly where the game would;</li>
 *   <li>the ground, item-frame and shelf references are vanilla item/block models (stone, item frame, oak shelf),
 *       placed around the weapon;</li>
 * </ul>
 *
 * <p>The pose stack handed in is in GUI pixels with the origin at the top-centre of the preview rectangle; the renderer flips it
 * into item space so {@code scale} pixels are one block. The interactive orbit/zoom/pan is applied to this isolated scene only;
 * it never changes the world camera.</p>
 */
public final class DisplayPreviewRenderer extends PictureInPictureRenderer<DisplayPreviewState> {

    /**
     * Creates a renderer owned by one {@code GuiRenderer}. A new instance is created with each GUI
     * renderer because vanilla closes all PIP renderers when its owner closes; reusing a singleton
     * after that would reuse closed GPU textures.
     */
    public DisplayPreviewRenderer() {
    }

    /** Full-bright light, so the reference scene is readable in any world light level. */
    private static final int LIGHT = 0x00F000F0;

    private static final ItemTransform RIGHT_HAND_CENTRING = centring(false);
    private static final ItemTransform LEFT_HAND_CENTRING = centring(true);

    @Override
    public Class<DisplayPreviewState> getRenderStateClass() {
        return DisplayPreviewState.class;
    }

    @Override
    protected String getTextureLabel() {
        return "ARG weapon display preview";
    }

    @Override
    protected boolean textureIsReadyToBlit(DisplayPreviewState state) {
        // The scene is live (values, held weapon and player pose all change), so it is re-rendered every frame.
        return false;
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0F;
    }

    @Override
    protected void renderToTexture(DisplayPreviewState state, PoseStack poseStack, SubmitNodeCollector collector) {
        // The PIP base already flipped Z; this yields +Y up and +Z toward the viewer, like the GUI item atlas.
        poseStack.scale(1.0F, -1.0F, -1.0F);
        poseStack.pushPose();
        if (state.firstPerson()) {
            applyFirstPersonCamera(poseStack, state);
        } else {
            applyOrbitCamera(poseStack, state);
        }
        try {
            submitScene(poseStack, collector);
        } catch (RuntimeException exception) {
            // A preview must never take the game down: log once per failure and leave the rectangle empty.
            com.arg_studios.arg_weaponry.Constants.LOG.warn("[ARG] Display editor preview failed: {}",
                    exception.getMessage());
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * First-person PIP camera: the eye stays at the origin (PIP already looks there). Translating by
     * Blockbench's 2-block camera offset after a 70° pixel scale pushed the arm behind the near plane
     * and left a black panel. The arm and item are placed in camera space by {@link DisplayPreviewArms}.
     */
    private static void applyFirstPersonCamera(PoseStack poseStack, DisplayPreviewState state) {
        int height = Math.max(1, state.y1() - state.y0());
        float halfFov = (float) Math.tan(Math.toRadians(35.0));
        float scale = ((height / 2.0F) / Math.max(0.1F, halfFov)) * Math.max(0.15F, state.zoom());
        poseStack.scale(scale, scale, scale);
    }

    /**
     * Blockbench orbit: yaw around world up, pitch clamped, look-at from the slot preset.
     */
    private static void applyOrbitCamera(PoseStack poseStack, DisplayPreviewState state) {
        poseStack.translate(state.panX(), -state.panY(), 0.0F);
        float scale = state.zoom() * 1.35F;
        poseStack.scale(scale, scale, scale);
        poseStack.mulPose(new Matrix4f().rotateX((float) Math.toRadians(state.pitch())));
        poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(-state.yaw())));
        poseStack.translate(-state.atX(), -state.atY(), -state.atZ());
    }

    private void submitScene(PoseStack poseStack, SubmitNodeCollector collector) {
        DisplayEditor editor = DisplayEditor.instance();
        String context = editor.context();
        if (!"gui".equals(context) && !isFirstPerson(context)) {
            submitGridAndAxes(poseStack, collector);
        }
        if (isThirdPerson(context)) {
            submitMannequin(poseStack, collector, editor, context);
            return;
        }
        switch (context) {
            case "head" -> submitHead(poseStack, collector, editor);
            case "ground" -> submitGround(poseStack, collector, editor);
            case "fixed" -> submitFrame(poseStack, collector, editor);
            case "on_shelf" -> submitShelf(poseStack, collector, editor);
            case "gui" -> submitGui(poseStack, collector, editor);
            case "firstperson_righthand" -> submitFirstPerson(poseStack, collector, editor, false);
            case "firstperson_lefthand" -> submitFirstPerson(poseStack, collector, editor, true);
            default -> submitSubject(poseStack, collector, editor, context, new Matrix4f());
        }
    }

    /** Floor grid plus RGB axis gnomon, Blockbench Display-mode style. */
    private void submitGridAndAxes(PoseStack poseStack, SubmitNodeCollector collector) {
        float extent = 1.5F;
        float step = 0.5F;
        for (float x = -extent; x <= extent + 0.01F; x += step) {
            submitBar(Items.DARK_OAK_PLANKS, poseStack, collector, x, -0.001F, 0.0F, 0.012F, 0.004F, extent * 2.0F);
        }
        for (float z = -extent; z <= extent + 0.01F; z += step) {
            submitBar(Items.DARK_OAK_PLANKS, poseStack, collector, 0.0F, -0.001F, z, extent * 2.0F, 0.004F, 0.012F);
        }
        submitBar(Items.REDSTONE_BLOCK, poseStack, collector, 0.55F, 0.0F, 0.0F, 1.1F, 0.02F, 0.02F);
        submitBar(Items.EMERALD_BLOCK, poseStack, collector, 0.0F, 0.55F, 0.0F, 0.02F, 1.1F, 0.02F);
        submitBar(Items.LAPIS_BLOCK, poseStack, collector, 0.0F, 0.0F, 0.55F, 0.02F, 0.02F, 1.1F);
    }

    private void submitBar(net.minecraft.world.item.Item item, PoseStack poseStack, SubmitNodeCollector collector,
                           float x, float y, float z, float sx, float sy, float sz) {
        submitBlock(item, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(x, y, z).scale(sx, sy, sz));
    }

    /** Inventory slot frame behind the item, using the gui display transform. */
    private void submitGui(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        submitBlock(Items.DARK_OAK_PLANKS, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.0F, 0.0F, -0.12F).scale(1.05F, 1.05F, 0.06F));
        submitBlock(Items.OAK_PLANKS, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.0F, 0.0F, -0.08F).scale(0.86F, 0.86F, 0.04F));
        submitSubject(poseStack, collector, editor, "gui",
                new Matrix4f().translate(0.0F, 0.0F, 0.06F).scale(0.72F, 0.72F, 0.72F));
    }

    /** Player-head reference for the head context. */
    private void submitHead(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        submitBlock(Items.PLAYER_HEAD, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.0F, -0.15F, 0.0F).scale(1.1F, 1.1F, 1.1F));
        submitSubject(poseStack, collector, editor, "head",
                new Matrix4f().translate(0.0F, 0.35F, 0.0F).scale(0.55F, 0.55F, 0.55F));
    }

    /**
     * First-person camera view: a private arm copy in the vanilla hand slot, item using the live transform.
     *
     * <p>Gameplay {@link com.arg_studios.arg_weaponry.client.render.PlayerArmModels} are never posed here.</p>
     */
    private void submitFirstPerson(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor,
                                   boolean left) {
        String context = left ? "firstperson_lefthand" : "firstperson_righthand";
        DisplayPreviewArms.submitFirstPerson(poseStack, collector, LIGHT, left,
                () -> submitSubject(poseStack, collector, editor, context, new Matrix4f()));
    }

    // --- contexts ---

    /** Ground reference: four blocks under the weapon. */
    private void submitGround(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        for (int x = 0; x < 2; x++) {
            for (int z = 0; z < 2; z++) {
                submitBlock(Items.STONE, poseStack, collector, x - 0.5F, -0.5F, z - 0.5F);
            }
        }
        submitSubject(poseStack, collector, editor, "ground", new Matrix4f().translate(0.0F, 0.05F, 0.0F));
    }

    /** Fixed reference: a vanilla item-frame-style border and backing around the weapon. */
    private void submitFrame(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        // A backing panel plus four border bars reads as an item frame from every orbit angle. The vanilla
        // item-frame item model is a flat generated icon, so it cannot be used as a 3D reference on its own.
        submitBlock(Items.OAK_PLANKS, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.0F, 0.0F, -0.12F).scale(0.9F, 0.9F, 0.08F));
        submitBlock(Items.DARK_OAK_PLANKS, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.0F, 0.46F, -0.01F).scale(0.98F, 0.1F, 0.1F));
        submitBlock(Items.DARK_OAK_PLANKS, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.0F, -0.46F, -0.01F).scale(0.98F, 0.1F, 0.1F));
        submitBlock(Items.DARK_OAK_PLANKS, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(-0.44F, 0.0F, -0.01F).scale(0.1F, 0.9F, 0.1F));
        submitBlock(Items.DARK_OAK_PLANKS, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.44F, 0.0F, -0.01F).scale(0.1F, 0.9F, 0.1F));
        submitSubject(poseStack, collector, editor, "fixed",
                new Matrix4f().translate(0.0F, 0.0F, 0.08F).scale(0.5F, 0.5F, 0.5F));
    }

    /** Shelf reference: a front-facing oak shelf with the weapon resting in front of its back panel. */
    private void submitShelf(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        submitBlock(Items.OAK_SHELF, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.0F, 0.15F, -1.0F).rotateY((float) Math.PI).scale(0.8F, 0.8F, 0.8F));
        // Keep the weapon in front of the shelf's back panel and above its lower lip. The shelf is
        // deliberately behind the authored transform so it cannot occlude the weapon.
        submitSubject(poseStack, collector, editor, "on_shelf",
                new Matrix4f().translate(0.0F, 0.05F, 0.8F).scale(0.75F, 0.75F, 0.75F));
    }

    // --- the real player mannequin ---

    /**
     * Draws the actual player model with the preview weapon in the requested slot.
     *
     * <p>The render state is freshly extracted from the real player and used only for this draw; the held-item and head-slot
     * render states are cleared and replaced by the preview weapon, so vanilla's hand/head layers place it with the real game
     * transforms and nothing is drawn twice. The real player, its inventory and its equipment are never modified.</p>
     */
    private void submitMannequin(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor, String context) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || !editor.hasSubject()) {
            submitSubject(poseStack, collector, editor, context, new Matrix4f());
            return;
        }
        EntityRenderer<?, ?> renderer = minecraft.getEntityRenderDispatcher().getRenderer(player);
        if (renderer == null) {
            submitSubject(poseStack, collector, editor, context, new Matrix4f());
            return;
        }
        AvatarRenderState avatar;
        try {
            avatar = (AvatarRenderState) renderer.createRenderState();
            extract(renderer, player, avatar);
        } catch (RuntimeException exception) {
            // A modded player renderer with a different state type must not break the preview.
            submitSubject(poseStack, collector, editor, context, new Matrix4f());
            return;
        }
        avatar.nameTag = null;
        avatar.rightHandItemState.clear();
        avatar.leftHandItemState.clear();
        avatar.headItem.clear();
        avatar.heldOnHead.clear();
        avatar.rightHandItemStack = ItemStack.EMPTY;
        avatar.leftHandItemStack = ItemStack.EMPTY;

        boolean head = "head".equals(context);
        boolean leftHand = "thirdperson_lefthand".equals(context);
        poseHoldingArms(avatar, head, leftHand);
        if (head) {
            fillSubject(avatar.headItem, editor, context, false);
        } else if (leftHand) {
            avatar.leftHandItemStack = editor.stack().copy();
            fillSubject(avatar.leftHandItemState, editor, context, true);
        } else {
            avatar.rightHandItemStack = editor.stack().copy();
            fillSubject(avatar.rightHandItemState, editor, context, false);
        }

        poseStack.pushPose();
        poseStack.translate(0.0F, -0.95F, 0.0F);
        poseStack.mulPose(new Matrix4f().rotateY((float) Math.PI));
        poseStack.scale(1.6F, 1.6F, 1.6F);
        render(renderer, avatar, poseStack, collector);
        poseStack.popPose();
    }

    /**
     * Local-player extract uses first-person arm poses (arms at the sides in the world pass). The
     * third-person held-item layer then places the item at the hanging hand, which is the floating
     * "beside the player" preview. Force vanilla's item-holding pose on the arm that should carry it.
     */
    private static void poseHoldingArms(AvatarRenderState avatar, boolean head, boolean leftHand) {
        if (head) {
            avatar.rightArmPose = HumanoidModel.ArmPose.EMPTY;
            avatar.leftArmPose = HumanoidModel.ArmPose.EMPTY;
            return;
        }
        if (leftHand) {
            avatar.leftArmPose = HumanoidModel.ArmPose.ITEM;
            avatar.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        } else {
            avatar.rightArmPose = HumanoidModel.ArmPose.ITEM;
            avatar.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void extract(EntityRenderer renderer, LocalPlayer player, AvatarRenderState avatar) {
        renderer.extractRenderState(player, avatar, 1.0F);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void render(EntityRenderer renderer, AvatarRenderState avatar, PoseStack poseStack,
                               SubmitNodeCollector collector) {
        renderer.submit(avatar, poseStack, collector, new CameraRenderState());
    }

    /** @return whether that context is one of the two third-person hand contexts. */
    private static boolean isThirdPerson(String context) {
        return "thirdperson_righthand".equals(context) || "thirdperson_lefthand".equals(context);
    }

    /** @return whether that context is one of the two first-person hand contexts. */
    private static boolean isFirstPerson(String context) {
        return "firstperson_righthand".equals(context) || "firstperson_lefthand".equals(context);
    }

    // --- weapon submission ---

    /**
     * Places the weapon in a render state layer, so vanilla's own layer code positions it.
     *
     * @param target   the render state to fill
     * @param editor   the editor
     * @param context  the serialized context
     * @param leftHand whether the left hand is used
     */
    private static void fillSubject(ItemStackRenderState target, DisplayEditor editor, String context,
                                    boolean leftHand) {
        target.clear();
        ItemStackRenderState.LayerRenderState layer = target.newLayer();
        layer.setItemTransform(leftHand ? LEFT_HAND_CENTRING : RIGHT_HAND_CENTRING);
        layer.setLocalTransform(StaticWeaponPlacement.localTransform(editor.liveTransform(context), leftHand));
        if (!bindPreviewLayer(layer, editor)) {
            target.clear();
        }
    }

    /**
     * Draws the held ARG item alone, at an optional anchor, with the context's live transform.
     */
    private static void submitSubject(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor,
                                      String context, Matrix4f anchor) {
        poseStack.pushPose();
        poseStack.mulPose(anchor);
        boolean leftHand = context != null && context.endsWith("_lefthand");
        poseStack.mulPose(StaticWeaponPlacement.localTransform(editor.liveTransform(context), leftHand));
        if (!submitPreviewModel(poseStack, collector, editor)) {
            ItemStack stack = editor.stack();
            if (!stack.isEmpty()) {
                submitItem(stack, ItemDisplayContext.NONE, poseStack, collector);
            }
        }
        poseStack.popPose();
    }

    private static boolean bindPreviewLayer(ItemStackRenderState.LayerRenderState layer, DisplayEditor editor) {
        WeaponStaticRenderer.Target weapon = editor.previewWeaponTarget();
        if (weapon != null) {
            layer.setupSpecialModel(WeaponStaticRenderer.INSTANCE, weapon);
            layer.setExtents(WeaponStaticRenderer.extents(weapon.model()));
            return true;
        }
        AttachmentStaticRenderer.Target attachment = editor.previewAttachmentTarget();
        if (attachment != null) {
            layer.setupSpecialModel(AttachmentStaticRenderer.INSTANCE, attachment);
            layer.setExtents(WeaponStaticRenderer.extents(attachment.model()));
            return true;
        }
        return false;
    }

    private static boolean submitPreviewModel(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        WeaponStaticRenderer.Target weapon = editor.previewWeaponTarget();
        if (weapon != null) {
            WeaponStaticRenderer.INSTANCE.submit(weapon, poseStack, collector, LIGHT, OverlayTexture.NO_OVERLAY,
                    false, 0);
            return true;
        }
        AttachmentStaticRenderer.Target attachment = editor.previewAttachmentTarget();
        if (attachment != null) {
            AttachmentStaticRenderer.INSTANCE.submit(attachment, poseStack, collector, LIGHT,
                    OverlayTexture.NO_OVERLAY, false, 0);
            return true;
        }
        return false;
    }

    private static void submitBlock(net.minecraft.world.item.Item item, PoseStack poseStack,
                                    SubmitNodeCollector collector, float x, float y, float z) {
        submitBlock(item, ItemDisplayContext.NONE, poseStack, collector, x, y, z);
    }

    private static void submitBlock(net.minecraft.world.item.Item item, ItemDisplayContext context,
                                    PoseStack poseStack, SubmitNodeCollector collector, float x, float y, float z) {
        submitBlock(item, context, poseStack, collector, new Matrix4f().translate(x, y, z));
    }

    private static void submitBlock(net.minecraft.world.item.Item item, ItemDisplayContext context,
                                    PoseStack poseStack, SubmitNodeCollector collector, Matrix4f placement) {
        poseStack.pushPose();
        poseStack.mulPose(placement);
        submitItem(new ItemStack(item), context, poseStack, collector);
        poseStack.popPose();
    }

    private static void submitItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
                                   SubmitNodeCollector collector) {
        ItemStackRenderState state = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver()
                .updateForTopItem(state, stack, context, Minecraft.getInstance().level, null, 0);
        state.submit(poseStack, collector, LIGHT, OverlayTexture.NO_OVERLAY, 0);
    }

    private static ItemTransform centring(boolean leftHand) {
        Vec3 translation = StaticWeaponPlacement.centringCancellation(leftHand);
        return new ItemTransform(new Vector3f(),
                new Vector3f(translation.x(), translation.y(), translation.z()),
                new Vector3f(1.0F, 1.0F, 1.0F));
    }
}
