package com.arg_studios.arg_weaponry.client.display.editor.preview;

import com.arg_studios.arg_weaponry.client.display.StaticWeaponPlacement;
import com.arg_studios.arg_weaponry.client.display.editor.DisplayEditor;
import com.arg_studios.arg_weaponry.client.render.AttachmentStaticRenderer;
import com.arg_studios.arg_weaponry.client.render.FirstPersonProjection;
import com.arg_studios.arg_weaponry.client.render.WeaponStaticRenderer;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.OptionalDouble;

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
 *   <li>the ground, item-frame and shelf references are vanilla block models submitted through
 *       {@link BlockModelResolver} (stone, white concrete + {@code minecraft:block/item_frame},
 *       {@code minecraft:block/oak_shelf}), placed with the same parent matrices
 *       {@code ItemFrameRenderer} and {@code ShelfRenderer} use;</li>
 *   <li>first-person overrides {@link #prepare} and draws with {@code GameRenderer}'s hand
 *       projection plus {@code applyItemArmTransform} / {@code ItemStackRenderState.submit},
 *       the same path in-game first-person items use.</li>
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

    private @Nullable GpuTexture firstPersonTexture;
    private @Nullable GpuTextureView firstPersonTextureView;
    private @Nullable GpuTexture firstPersonDepth;
    private @Nullable GpuTextureView firstPersonDepthView;
    private final Projection firstPersonProjection = new Projection();
    private @Nullable ProjectionMatrixBuffer firstPersonProjectionBuffer;
    private final SubmitNodeStorage firstPersonNodes = new SubmitNodeStorage();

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
    public void prepare(DisplayPreviewState state, GuiRenderState guiRenderState,
                        FeatureRenderDispatcher featureRenderDispatcher, int guiScale) {
        if (state.firstPerson()) {
            prepareFirstPerson(state, guiRenderState, featureRenderDispatcher, guiScale);
            return;
        }
        super.prepare(state, guiRenderState, featureRenderDispatcher, guiScale);
    }

    @Override
    public void close() {
        closeFirstPerson();
        super.close();
    }

    /**
     * Vanilla first-person hand pass into an offscreen target whose aspect matches the
     * letterboxed game window, then blit that target into the frame.
     */
    private void prepareFirstPerson(DisplayPreviewState state, GuiRenderState guiRenderState,
                                    FeatureRenderDispatcher featureRenderDispatcher, int guiScale) {
        int width = Math.max(1, (state.x1() - state.x0()) * guiScale);
        int height = Math.max(1, (state.y1() - state.y0()) * guiScale);
        boolean resize = firstPersonTexture == null
                || firstPersonTexture.getWidth(0) != width
                || firstPersonTexture.getHeight(0) != height;
        ensureFirstPersonTarget(resize, width, height);
        firstPersonProjection.setupPerspective(FirstPersonProjection.NEAR_PLANE, DisplayPreviewFirstPerson.FAR,
                DisplayPreviewFirstPerson.FOV_DEGREES, width, height);
        if (firstPersonProjectionBuffer == null) {
            firstPersonProjectionBuffer = new ProjectionMatrixBuffer("ARG display preview first-person");
        }
        RenderSystem.setProjectionMatrix(firstPersonProjectionBuffer.getBuffer(firstPersonProjection),
                ProjectionType.PERSPECTIVE);

        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        PoseStack poseStack = new PoseStack();
        try {
            submitFirstPersonScene(state, poseStack, firstPersonNodes);
            try (FeatureRenderDispatcher.PreparedFrame frame = featureRenderDispatcher.prepareFrame(firstPersonNodes);
                 RenderPass renderPass = RenderSystem.getDevice()
                         .createCommandEncoder()
                         .createRenderPass(() -> "ARG display preview first-person", firstPersonTextureView,
                                 Optional.empty(), firstPersonDepthView, OptionalDouble.empty())) {
                RenderSystem.bindDefaultUniforms(renderPass);
                FeatureRenderDispatcher.renderAllFeatures(renderPass, frame);
            }
        } catch (RuntimeException exception) {
            com.arg_studios.arg_weaponry.Constants.LOG.warn("[ARG] Display editor first-person preview failed: {}",
                    exception.getMessage());
        } finally {
            modelViewStack.popMatrix();
        }
        blitFirstPerson(state, guiRenderState);
    }

    private void ensureFirstPersonTarget(boolean resize, int width, int height) {
        if (firstPersonTexture != null && resize) {
            closeFirstPersonTextures();
        }
        GpuDevice device = RenderSystem.getDevice();
        if (firstPersonTexture == null) {
            firstPersonTexture = device.createTexture(() -> "UI ARG first-person preview texture", 13,
                    GpuFormat.RGBA8_UNORM, width, height, 1, 1);
            firstPersonTextureView = device.createTextureView(firstPersonTexture);
            firstPersonDepth = device.createTexture(() -> "UI ARG first-person preview depth texture", 9,
                    GpuFormat.D32_FLOAT, width, height, 1, 1);
            firstPersonDepthView = device.createTextureView(firstPersonDepth);
        }
        device.createCommandEncoder().clearColorAndDepthTextures(firstPersonTexture, GuiRenderer.CLEAR_COLOR,
                firstPersonDepth, 0.0);
    }

    private void blitFirstPerson(DisplayPreviewState state, GuiRenderState guiRenderState) {
        if (firstPersonTextureView == null) {
            return;
        }
        guiRenderState.addBlitToCurrentLayer(new BlitRenderState(
                RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
                TextureSetup.singleTexture(firstPersonTextureView,
                        RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)),
                state.pose(),
                state.x0(),
                state.y0(),
                state.x1(),
                state.y1(),
                0.0F,
                1.0F,
                DisplayPreviewFirstPerson.BLIT_V0,
                DisplayPreviewFirstPerson.BLIT_V1,
                -1,
                state.scissorArea(),
                null
        ));
    }

    private void closeFirstPerson() {
        closeFirstPersonTextures();
        if (firstPersonProjectionBuffer != null) {
            firstPersonProjectionBuffer.close();
            firstPersonProjectionBuffer = null;
        }
    }

    private void closeFirstPersonTextures() {
        if (firstPersonTexture != null) {
            firstPersonTexture.close();
            firstPersonTexture = null;
        }
        if (firstPersonTextureView != null) {
            firstPersonTextureView.close();
            firstPersonTextureView = null;
        }
        if (firstPersonDepth != null) {
            firstPersonDepth.close();
            firstPersonDepth = null;
        }
        if (firstPersonDepthView != null) {
            firstPersonDepthView.close();
            firstPersonDepthView = null;
        }
    }

    /**
     * Frozen vanilla hand pass: identity camera (no view bob), fully equipped
     * {@code applyItemArmTransform}, live {@code display_views}, optional vanilla arm.
     */
    private void submitFirstPersonScene(DisplayPreviewState state, PoseStack poseStack,
                                        SubmitNodeCollector collector) {
        DisplayEditor editor = DisplayEditor.instance();
        String context = editor.context();
        boolean left = "firstperson_lefthand".equals(context);
        if (state.showArm()) {
            DisplayPreviewArms.submitArm(poseStack, collector, LIGHT, left);
        }
        submitFirstPersonItem(poseStack, collector, editor, context, left);
        submitGizmo(poseStack, collector, state);
    }

    /**
     * {@code applyItemArmTransform} then {@code ItemStackRenderState.submit}, the idle
     * {@code submitArmWithItem} path with swing/equip/attack frozen.
     */
    private void submitFirstPersonItem(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor,
                                       String context, boolean left) {
        poseStack.pushPose();
        poseStack.mulPose(DisplayPreviewVanilla.firstPersonItem(left));
        ItemStackRenderState itemState = new ItemStackRenderState();
        if (fillSubject(itemState, editor, context, left)) {
            itemState.submit(poseStack, collector, LIGHT, OverlayTexture.NO_OVERLAY, 0);
        } else {
            poseStack.mulPose(StaticWeaponPlacement.localTransform(editor.liveTransform(context), left));
            if (!submitPreviewModel(poseStack, collector, editor)) {
                ItemStack stack = editor.stack();
                if (!stack.isEmpty()) {
                    submitItem(stack, left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                            : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, poseStack, collector);
                }
            }
        }
        poseStack.popPose();
    }

    @Override
    protected void renderToTexture(DisplayPreviewState state, PoseStack poseStack, SubmitNodeCollector collector) {
        // The PIP base already flipped Z; this yields +Y up and +Z toward the viewer, like the GUI item atlas.
        poseStack.scale(1.0F, -1.0F, -1.0F);
        poseStack.pushPose();
        poseStack.mulPose(DisplayPreviewProjection.viewMatrix(cameraOf(state)));
        try {
            submitScene(poseStack, collector);
            submitGizmo(poseStack, collector, state);
        } catch (RuntimeException exception) {
            // A preview must never take the game down: log once per failure and leave the rectangle empty.
            com.arg_studios.arg_weaponry.Constants.LOG.warn("[ARG] Display editor preview failed: {}",
                    exception.getMessage());
        } finally {
            poseStack.popPose();
        }
    }

    private static DisplayPreviewProjection.Camera cameraOf(DisplayPreviewState state) {
        return new DisplayPreviewProjection.Camera(state.panX(), state.panY(), state.zoom(), state.yaw(),
                state.pitch(), state.atX(), state.atY(), state.atZ(), state.firstPerson(),
                state.x0(), state.y0(), state.x1(), state.y1());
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
            default -> submitSubject(poseStack, collector, editor, context, new Matrix4f());
        }
    }

    /** Floor grid plus RGB axis gnomon through the scene origin, Blockbench Display-mode style. */
    private void submitGridAndAxes(PoseStack poseStack, SubmitNodeCollector collector) {
        DisplayPreviewGizmoDraw.submitGrid(poseStack, collector);
        DisplayPreviewGizmoDraw.submitWorldAxes(poseStack, collector);
    }

    /**
     * Value-space gizmo at the transformed item origin, constant on-screen size.
     */
    private void submitGizmo(PoseStack poseStack, SubmitNodeCollector collector, DisplayPreviewState state) {
        if (state.gizmoMode() == null) {
            return;
        }
        DisplayEditor editor = DisplayEditor.instance();
        if (!editor.hasSubject()) {
            return;
        }
        String context = editor.context();
        boolean left = context != null && context.endsWith("_lefthand");
        boolean rotate = state.gizmoMode() == DisplayPreviewGizmo.Mode.ROTATE;
        float[] box = editor.geometryBounds();
        Vector3f pivot = editor.geometryCenter();
        Matrix4f parent = "on_shelf".equals(context)
                ? DisplayPreviewVanilla.shelfItem(box[1], box[4])
                : DisplayPreviewProjection.itemAnchor(context);
        Matrix4f item = DisplayPreviewProjection.itemMatrix(context, editor.liveTransform(context), box[1], box[4]);
        poseStack.pushPose();
        poseStack.mulPose(DisplayPreviewProjection.gizmoPose(item, parent, left, rotate, cameraOf(state), pivot));
        DisplayPreviewGizmoDraw.submitGizmo(poseStack, collector, state.gizmoMode(), state.gizmoHover(),
                state.gizmoOpacity());
        poseStack.popPose();
    }

    /** Inventory slot frame behind the item, using the gui display transform. */
    private void submitGui(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        submitBlock(Items.DARK_OAK_PLANKS, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.0F, 0.0F, -0.12F).scale(1.05F, 1.05F, 0.06F));
        submitBlock(Items.OAK_PLANKS, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.0F, 0.0F, -0.08F).scale(0.86F, 0.86F, 0.04F));
        submitSubject(poseStack, collector, editor, "gui", DisplayPreviewProjection.itemAnchor("gui"));
    }

    /** Player-head reference for the head context. */
    private void submitHead(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        submitBlock(Items.PLAYER_HEAD, ItemDisplayContext.NONE, poseStack, collector,
                new Matrix4f().translate(0.0F, -0.15F, 0.0F).scale(1.1F, 1.1F, 1.1F));
        submitSubject(poseStack, collector, editor, "head", DisplayPreviewProjection.itemAnchor("head"));
    }

    // --- contexts ---

    /** Ground reference: one block, item on the top face (Blockbench's ground display area). */
    private void submitGround(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        submitBlock(Items.STONE, poseStack, collector, 0.0F, -0.5F, 0.0F);
        submitSubject(poseStack, collector, editor, "ground", DisplayPreviewProjection.itemAnchor("ground"));
    }

    /**
     * Fixed reference: white support block, placed {@code minecraft:block/item_frame} on its
     * north face, and the item via {@code ItemFrameRenderer}.
     */
    private void submitFrame(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        submitBlockState(Blocks.CONCRETE.white().defaultBlockState(), poseStack, collector,
                DisplayPreviewVanilla.blockOnGrid());
        submitItemFrameBlock(poseStack, collector, DisplayPreviewVanilla.itemFrameModel());
        submitSubject(poseStack, collector, editor, "fixed", DisplayPreviewVanilla.itemFrameItem());
    }

    /**
     * Shelf reference: placed {@code minecraft:block/oak_shelf} sitting on the grid, with the
     * item in all three {@code ShelfRenderer} slots. The gizmo uses the centre slot.
     */
    private void submitShelf(PoseStack poseStack, SubmitNodeCollector collector, DisplayEditor editor) {
        submitBlockState(Blocks.OAK_SHELF.defaultBlockState(), poseStack, collector,
                DisplayPreviewVanilla.shelfBlock());
        float[] box = editor.geometryBounds();
        for (int slot = 0; slot < 3; slot++) {
            submitSubject(poseStack, collector, editor, "on_shelf",
                    DisplayPreviewVanilla.shelfItem(slot, box[1], box[4]));
        }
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
        stabilizeStandingPose(avatar);

        boolean leftHand = "thirdperson_lefthand".equals(context);
        poseHoldingArms(avatar, false, leftHand);

        poseStack.pushPose();
        poseStack.mulPose(DisplayPreviewVanilla.mannequin());
        render(renderer, avatar, poseStack, collector);
        poseStack.popPose();
        submitSubject(poseStack, collector, editor, context, DisplayPreviewVanilla.thirdPersonItem(leftHand));
    }

    /**
     * Canonical standing pose so the preview does not inherit the local player's walk yaw.
     */
    private static void stabilizeStandingPose(AvatarRenderState avatar) {
        avatar.bodyRot = 0.0F;
        avatar.yRot = 0.0F;
        avatar.xRot = 0.0F;
        avatar.walkAnimationPos = 0.0F;
        avatar.walkAnimationSpeed = 0.0F;
        avatar.ageInTicks = 0.0F;
        avatar.scale = 1.0F;
        avatar.isCrouching = false;
        avatar.isFallFlying = false;
        avatar.isPassenger = false;
        avatar.isUsingItem = false;
        avatar.swimAmount = 0.0F;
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
    private static boolean fillSubject(ItemStackRenderState target, DisplayEditor editor, String context,
                                       boolean leftHand) {
        target.clear();
        ItemStackRenderState.LayerRenderState layer = target.newLayer();
        // displayContext stays NONE, so ItemTransform.apply does not apply the left-hand
        // X negation. RIGHT_HAND_CENTRING cancels T(-0.5); localTransform carries the
        // left-hand axis mirror the way in-game AttachmentStaticItemModel does.
        layer.setItemTransform(RIGHT_HAND_CENTRING);
        layer.setLocalTransform(StaticWeaponPlacement.localTransform(editor.liveTransform(context), leftHand));
        if (!bindPreviewLayer(layer, editor)) {
            target.clear();
            return false;
        }
        return true;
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

    /**
     * Submits a placed block model through {@link BlockModelResolver}, using the block atlas
     * ({@code Sheets.cutoutBlockItemSheet}) so the reference looks like in-game.
     */
    private static void submitBlockState(BlockState state, PoseStack poseStack, SubmitNodeCollector collector,
                                         Matrix4f placement) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockModelResolver resolver = new BlockModelResolver(minecraft.getModelManager());
        BlockModelRenderState renderState = new BlockModelRenderState();
        resolver.update(renderState, state, BlockDisplayContext.create());
        poseStack.pushPose();
        poseStack.mulPose(placement);
        renderState.submit(poseStack, collector, LIGHT, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }

    /**
     * Submits {@code minecraft:block/item_frame} the way {@code ItemFrameRenderer} does:
     * {@link BlockModelResolver#updateForItemFrame} then {@code submitWithZOffset}.
     */
    private static void submitItemFrameBlock(PoseStack poseStack, SubmitNodeCollector collector, Matrix4f placement) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockModelResolver resolver = new BlockModelResolver(minecraft.getModelManager());
        BlockModelRenderState renderState = new BlockModelRenderState();
        resolver.updateForItemFrame(renderState, false, false);
        poseStack.pushPose();
        poseStack.mulPose(placement);
        renderState.submitWithZOffset(poseStack, collector, LIGHT, OverlayTexture.NO_OVERLAY, 0);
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
