package com.arg_studios.arg_weaponry.client.render;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.render.AttachmentViewAnchors;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.client.animation.VisualWeapons;
import com.arg_studios.arg_weaponry.client.animation.WeaponHandoffManager;
import com.arg_studios.arg_weaponry.client.camera.FirstPersonCamera;
import com.arg_studios.arg_weaponry.client.animation.FirstPersonVisualWeapons;
import com.arg_studios.arg_weaponry.client.aiming.WeaponAiming;
import com.arg_studios.arg_weaponry.client.input.WeaponReloadInput;
import com.arg_studios.arg_weaponry.features.model_part_visibility.GunLiveState;
import com.arg_studios.arg_weaponry.weapon.state.WeaponState;
import com.arg_studios.arg_weaponry.client.recoil.SustainedRecoilController;
import com.arg_studios.arg_weaponry.client.recoil.WeaponKickbackController;
import com.arg_studios.arg_weaponry.client.recoil.WeaponRecoil;
import com.arg_studios.arg_weaponry.client.recoil.WeaponRecoilPose;
import com.arg_studios.arg_weaponry.client.recoil.preview.RecoilPreviewRenderer;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;


public final class FirstPersonWeaponPass {

    private FirstPersonWeaponPass() {
    }

    /**
     * Submits both selected hands' weapons into the first-person pass.
     *
     * @param playerState the player render state of this frame
     * @param cameraState the camera render state, the source of camera space
     * @param collector   the hand-and-screen submit node collector
     */
    public static void submit(PlayerRenderState playerState, CameraRenderState cameraState,
                              SubmitNodeCollector collector) {
        if (playerState == null || cameraState == null || collector == null) {
            return;
        }
        FirstPersonHandsAndItemsRenderState hands = playerState.firstPersonHandsAndItems;
        if (hands == null || hands.isScoping) {
            return;
        }
        // The sustained-recoil previewer owns the first-person pass while its screen is open. It draws the selected weapon
        // with its own isolated controller and returns before any gameplay hand, recoil or handoff state is read or
        // written, which is what keeps tuning completely separate from the equipped weapon.
        if (RecoilPreviewRenderer.render(playerState, cameraState, collector)) {
            return;
        }
        if (com.arg_studios.arg_weaponry.client.display.editor.DisplayEditor.instance().isActive()) {
            // The display editor owns the screen: the first-person held item would sit on top of the preview.
            return;
        }
        // The hand selection is what keeps F1, the "hide hand" paths and the off-hand swap behaving the
        // way vanilla does; without it there would be no statement about which hands to draw at all.
        FirstPersonHandsAndItemsRenderState.HandRenderSelection selection = hands.handRenderSelection;
        if (selection == null || playerState.avatarRenderState == null) {
            return;
        }

        int lightCoords = playerState.avatarRenderState.lightCoords;
        PoseStack poseStack = cameraSpace(cameraState);

        // Before anything is sampled for this frame, let the handoff observe the selection: a scroll applies a slot change
        // between two ticks, and the frame that follows it must already draw the weapon that became held.
        WeaponHandoffManager.instance().beforeFirstPersonFrame();

        // The arm rig is resolved once per frame from the same render state vanilla's own first-person pass uses,
        // so the skin, the skin model type (classic or slim) and the sleeve settings are the live ones.
        PlayerArmRig.Rig armRig = PlayerArmRig.Rig.of(playerState.avatarRenderState);

        // Render locking, the way GWO's GunDrawHolsterHandler drives its ItemInHandRenderer: the stacks vanilla's own pass
        // is about to draw are replaced with the stacks the hands really hold - the visual weapon while a handoff runs, the
        // live stack otherwise, and nothing at all for a weapon the offhand may not hold. This version renders from a render
        // state rather than from renderer fields, so the lock is written there. Without it, vanilla keeps displaying the
        // *previous* item for the few ticks of its equip-lowering animation, which is what made a holstered gun come back for
        // two frames after the handoff had already released it.
        ItemStack main = FirstPersonVisualWeapons.renderStack(InteractionHand.MAIN_HAND);
        ItemStack off = FirstPersonVisualWeapons.renderStack(InteractionHand.OFF_HAND);
        // What vanilla baked this frame's item render state from, before the lock below overwrites it.
        ItemStack bakedMain = hands.mainHandItem;
        ItemStack bakedOff = hands.offHandItem;
        // [Vanilla transition] This mod only takes a hand over when it is involved in what that hand shows: either vanilla's
        // visible stack or the stack this frame really draws is an ARG weapon. A swap between two ordinary items (and the
        // empty hand on either side of it) is left entirely to vanilla, whose own equip animation lowers the outgoing item
        // and raises the incoming one. Rewriting such a frame made the incoming item pop in at the outgoing item's height -
        // the reported snap of empty hand -> slimeball, slimeball -> empty hand and item -> item.
        if (takesOverHand(bakedMain, main)) {
            hands.mainHandItem = main;
            // [Vanilla transition] A rewritten stack alone is not enough: vanilla draws the *baked* item render state and the
            // equip height it extracted, not the stack field this pass just replaced. Switching from a weapon to an empty slot
            // or to a vanilla item therefore drew the weapon's own item model for the few ticks of the equip-lowering animation
            // - the two-frame snap at the end of a holster. Rebuilding the baked state from the stack that is really held makes
            // the frame self-consistent, and itemUsed drops vanilla's equip animation immediately so the next tick extracts the
            // new item as well.
            reconcileHand(InteractionHand.MAIN_HAND, bakedMain, main, hands);
        }
        if (takesOverHand(bakedOff, off)) {
            hands.offHandItem = off;
            reconcileHand(InteractionHand.OFF_HAND, bakedOff, off, hands);
        }
        // [Vanilla transition] While a hand displays something other than what it holds - a handoff in progress, or a weapon
        // the offhand may not show - vanilla's equip animation must not keep claiming the weapon is fully raised.
        holdVanillaEquipHeight(hands, InteractionHand.MAIN_HAND, main);
        holdVanillaEquipHeight(hands, InteractionHand.OFF_HAND, off);

        // From here to the end of the method the first-person weapon is really being walked, so this is where an optic may
        // lift its aperture ring out of its own pass and into the foreground one. The sink is closed in a finally: a walk
        // that throws must not leave it open for the next frame.
        com.arg_studios.arg_weaponry.attachment.client.render.ForegroundRingPass.begin();
        try {
            if (selection.renderMainHand) {
                // The weapon is really being drawn now, so an armed draw clip starts on this frame - the main hand is the one
                // the handoff owns.
                if (main.getItem() instanceof WeaponItem) {
                    WeaponHandoffManager.instance().onWeaponRendered(
                            VisualWeapons.instance().drawnIdentity(InteractionHand.MAIN_HAND));
                }
                submitHand(InteractionHand.MAIN_HAND, main, poseStack, collector, lightCoords, armRig, cameraState);
            }
            if (selection.renderOffHand) {
                submitHand(InteractionHand.OFF_HAND, off, poseStack, collector, lightCoords, armRig, cameraState);
            }
        } finally {
            com.arg_studios.arg_weaponry.attachment.client.render.ForegroundRingPass.end();
        }
    }

    /**
     * Keeps vanilla's equipment height at the lowered end while a hand shows something other than what it holds.
     *
     * <h2>The bug this closes</h2>
     * <p>Vanilla's {@code FirstPersonHandsAndItems} tracks one visible stack and one equipment height. A slot change makes it
     * lower the old stack and raise the new one, but this mod draws its own transition and swaps nothing in vanilla's holder:
     * the holder therefore keeps its height at {@code 1} for the whole holster, believing the weapon it started with is still
     * fully raised. When the handoff ends, the incoming item or the empty hand is substituted at that same height and simply
     * <em>appears</em> - the two-frame pop after a holster into an empty slot or into a vanilla item.</p>
     *
     * <p>Dropping the height to zero for as long as the drawn stack is not the held stack makes the substituted item rise from
     * the lowered position instead, which is exactly how vanilla raises any item it swaps in. The call is
     * {@code FirstPersonHandsAndItems#itemUsed}, the public operation vanilla itself uses when an item is used, and it is
     * repeated per frame because vanilla's own tick raises the height again while the handoff runs.</p>
     *
     * @param hands the first-person render state of this frame
     * @param hand  the hand to keep lowered
     * @param drawn the stack this frame actually draws
     */
    private static final boolean[] HEIGHT_HELD = new boolean[2];

    /** Last render-state transition reported per hand, so the diagnostic prints once per transition, not once per frame. */
    private static final String[] RECONCILED = new String[2];

    private static void holdVanillaEquipHeight(FirstPersonHandsAndItemsRenderState hands, InteractionHand hand,
                                               ItemStack drawn) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        int slot = hand == InteractionHand.MAIN_HAND ? 0 : 1;
        ItemStack live = player.getItemInHand(hand);
        if (drawn != null && live != null && ItemStack.isSameItem(drawn, live)) {
            // The drawn stack is the held stack: vanilla's equip height already describes it correctly.
            if (HEIGHT_HELD[slot]) {
                HEIGHT_HELD[slot] = false;
                Constants.LOG.debug("[ARG] Vanilla equip height released in {}: '{}' is drawn and held again", hand,
                        describe(live));
            }
            return;
        }
        if (!HEIGHT_HELD[slot]) {
            HEIGHT_HELD[slot] = true;
            Constants.LOG.debug("[ARG] Vanilla equip height held at 0 in {}: drawing '{}' while holding '{}'", hand,
                    describe(drawn), describe(live));
        }
        player.firstPersonHandsAndItems().itemUsed(hand);
        if (hand == InteractionHand.MAIN_HAND) {
            hands.mainHandHeight = 0.0F;
            hands.oldMainHandHeight = 0.0F;
        } else {
            hands.offHandHeight = 0.0F;
            hands.oldOffHandHeight = 0.0F;
        }
    }

    /**
     * Makes this frame's vanilla hand render state describe the stack the hand really draws.
     *
     * <p>Vanilla extracts a first-person frame once per tick: it bakes the held stack's item model
     * ({@code mainHandRenderState} / {@code offHandRenderState}) and the equip height that goes with it, and the hand pass
     * later draws exactly that baked state. This mod has to replace the visible stack (the visual weapon outlives the slot
     * change during a handoff, and a weapon the offhand may not hold must draw nothing), which leaves the baked state
     * describing the previous item. Two consequences are visible without this method:</p>
     * <ul>
     *   <li>a weapon that was just holstered into an empty slot or into a vanilla item kept its <em>item model</em> on screen
     *   while the equip height was still lowering - the reported two-frame snap;</li>
     *   <li>the equip height and the swap scale belonged to that previous stack, so the incoming item appeared at the wrong
     *   point of its raise.</li>
     * </ul>
     *
     * <p>So the baked state is rebuilt from the stack that is really drawn, and {@code itemUsed} is called when a weapon
     * leaves the hand: it drops the equip height to zero in vanilla's own holder, which makes the very next tick extract the
     * new item, exactly the way vanilla reacts to using an item. Nothing is rebuilt when the two stacks already match, so the
     * ordinary frames - the ones this mod does not rewrite - keep vanilla's state untouched.</p>
     *
     * @param hand    the hand being reconciled
     * @param baked   the stack vanilla extracted this frame
     * @param live    the stack this frame will really draw
     * @param hands   the first-person render state to repair
     */
    private static void reconcileHand(InteractionHand hand, ItemStack baked, ItemStack live,
                                      FirstPersonHandsAndItemsRenderState hands) {
        if (baked == live || (baked != null && baked.is(live.getItem()) && baked.getCount() == live.getCount())) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        boolean mainHand = hand == InteractionHand.MAIN_HAND;
        int handIndex = mainHand ? 0 : 1;
        String transition = describe(baked) + " -> " + describe(live);
        if (!transition.equals(RECONCILED[handIndex])) {
            RECONCILED[handIndex] = transition;
            Constants.LOG.debug("[ARG] First-person render state reconciled in {}: {} (baked={})", hand, transition,
                    baked != null && baked.getItem() instanceof WeaponItem ? "weapon" : "item");
        }
        boolean mainIsRight = player.getMainArm() == HumanoidArm.RIGHT;
        ItemDisplayContext context = mainHand == mainIsRight
                ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        minecraft.getItemModelResolver().updateForTopItem(
                mainHand ? hands.mainHandRenderState : hands.offHandRenderState,
                live, context, player.level(), player, player.getId() + context.ordinal());

        float swapScale = minecraft.getItemModelResolver().swapAnimationScale(live);
        if (mainHand) {
            hands.mainHandSwapScale = swapScale;
            hands.mainHandUseDuration = live.getUseDuration(player);
            hands.mainHandChargeDuration = CrossbowItem.getChargeDuration(live, player);
        } else {
            hands.offHandSwapScale = swapScale;
            hands.offHandUseDuration = live.getUseDuration(player);
            hands.offHandChargeDuration = CrossbowItem.getChargeDuration(live, player);
        }

        boolean wasWeapon = baked != null && baked.getItem() instanceof WeaponItem;
        boolean isWeapon = live != null && live.getItem() instanceof WeaponItem;
        if (!wasWeapon || isWeapon) {
            return;
        }
        // A weapon just left this hand: end vanilla's equip animation for it now instead of letting it lower the old stack for
        // another two or three ticks.
        player.firstPersonHandsAndItems().itemUsed(hand);
        if (mainHand) {
            hands.mainHandHeight = 0.0F;
            hands.oldMainHandHeight = 0.0F;
        } else {
            hands.offHandHeight = 0.0F;
            hands.oldOffHandHeight = 0.0F;
        }
    }

    /**
     * @param stack a stack, may be {@code null}
     * @return a short name for diagnostics
     */
    private static String describe(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "empty";
        }
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + " x" + stack.getCount();
    }

    /**
     * Whether this mod has to take one hand's vanilla render state over this frame.
     *
     * <p>The first-person pass rewrites vanilla's visible stack, its baked item render state and its equip height only for
     * a hand this mod is involved in. That is exactly the case when vanilla's visible stack is an ARG weapon (it is being
     * lowered after a holster, or it is still shown while the mod draws the incoming item) or when the stack this frame
     * really draws is one (a weapon is held, drawn, or is outliving its slot change during a handoff).</p>
     *
     * <p>Every other combination is an ordinary Minecraft swap - empty hand to item, item to empty hand, item to item -
     * and vanilla's own equip animation already lowers the outgoing item and raises the incoming one. Taking such a frame
     * over is what made the incoming item appear at the outgoing item's height, so it is deliberately left alone.</p>
     *
     * @param baked the stack vanilla extracted as its visible stack this frame, may be {@code null}
     * @param drawn the stack this frame really draws, may be {@code null}
     * @return {@code true} when the mod owns the hand this frame
     */
    private static boolean takesOverHand(ItemStack baked, ItemStack drawn) {
        return isWeapon(baked) || isWeapon(drawn);
    }

    /**
     * @param stack a stack, may be {@code null}
     * @return whether it is an ARG weapon stack
     */
    private static boolean isWeapon(ItemStack stack) {
        return stack != null && stack.getItem() instanceof WeaponItem;
    }

    /**
     * Builds the pose vanilla holds right after its inverse view rotation.
     *
     * <p>{@link CameraRenderState#viewRotationMatrix} is the inverse of the camera's world rotation, so
     * inverting it yields camera space. This is the same matrix multiplication
     * {@code renderItemInHand} performs, minus everything that follows it.</p>
     *
     * @param cameraState the camera render state of this frame
     * @return a fresh pose stack in camera space
     */
    private static PoseStack cameraSpace(CameraRenderState cameraState) {
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(new Matrix4f(cameraState.viewRotationMatrix).invert());
        return poseStack;
    }

    /**
     * Evaluates the pose of one hand and submits its weapon.
     *
     * @param hand        the hand being rendered
     * @param stack       the exact stack held in that hand
     * @param poseStack   the camera-space pose stack, which the renderer pushes and pops
     * @param collector   the hand-and-screen submit node collector
     * @param lightCoords the packed light of the player
     * @param armRig      the frame's player-skin arm rig, passed through to the renderer for arm rig bones
     */
    private static void submitHand(InteractionHand hand, ItemStack stack, PoseStack poseStack,
                                   SubmitNodeCollector collector, int lightCoords, PlayerArmRig.Rig armRig,
                                   CameraRenderState cameraState) {
        if (!(stack.getItem() instanceof WeaponItem weaponItem)) {
            return;
        }

        // Development-only playback: advances one controller once per frame and hands the evaluated pose
        // to the renderer. It is a no-op unless -Darg_weaponry.dev_weapon_playback=true.
        DevelopmentAnimationPlayback.beginFrame(weaponItem.pack(), weaponItem.definition());

        // Gameplay path: the held weapon's own view controller owns idle playback. It is updated exactly
        // once per hand per frame, before the development poses are preferred below, so its clock stays
        // current and closing a development pose does not jump.
        WeaponPose gameplayPose = FirstPersonVisualWeapons.poseFor(hand, cameraState.cameraEntityPartialTicks);

        // [Attachment hook] While the attachment screen is open it owns this hand's pose: the screen's start/loop/end
        // clips are authored content, and preferring their pose here is the whole integration. The gameplay controller
        // above keeps advancing, so closing the screen returns to a current pose instead of a stale one.
        // The authored gameplay pose is passed as the fade target: when the closing screen clip finishes, the arm is eased back
        // into the pose the gameplay controller is drawing instead of being cut to it. It is the authored pose, not the
        // composed one, because the blend happens before the single grip composition below.
        WeaponPose attachmentScreenPose = com.arg_studios.arg_weaponry.attachment.client.animation
                .AttachmentScreenVisuals.poseFor(hand, weaponItem, cameraState.cameraEntityPartialTicks,
                        FirstPersonVisualWeapons.rawPoseFor(hand, cameraState.cameraEntityPartialTicks));
        WeaponPose pose;
        if (attachmentScreenPose != null) {
            // The screen clip animates the gun and its own left_hand / right_hand keyframes, and the grip pose IK keeps
            // working through them: the base is solved against the pose that is drawn and the screen clip's arm coverage is
            // what lets the authored hand frames blend with that base - the hand is on the grip wherever the clip holds the
            // rest pose, and follows the authored frame where the clip moves it.
            pose = FirstPersonVisualWeapons.composeScreenPose(hand, attachmentScreenPose,
                    com.arg_studios.arg_weaponry.attachment.client.animation.AttachmentScreenVisuals
                            .influence(cameraState.cameraEntityPartialTicks));
            if (pose == null) {
                pose = attachmentScreenPose;
            }
        } else {
            pose = DevelopmentAnimationPlayback.currentPose();
            if (pose == null) {
                pose = gameplayPose;
            }
        }
        // ADS constraint: only the gameplay pose of the aiming main hand, and only when the weapon declares the feature.
        // Development playback deliberately stays raw.
        if (pose == gameplayPose && hand == InteractionHand.MAIN_HAND) {
            pose = WeaponAiming.constrainPose(pose, WeaponAiming.modelFor(weaponItem), weaponItem.definition(),
                    cameraState.cameraEntityPartialTicks);
        }

        // The camera-bone animation is evaluated on the client tick (WeaponViewControllers#tickHeldWeapons) from the same
        // pose this frame draws, so it is already current here: pressing F5 cannot freeze it, and the level camera no
        // longer applies the previous frame's value.

        // The weapon is drawn in camera space built from the camera's *base* rotation, so the camera animation has to be
        // applied to this pose stack as well - once, before the anchor transform, and with the translation negated. The
        // level camera receives the same rotation, which is what keeps the weapon locked to the world while the view
        // moves.
        poseStack.pushPose();
        try {
            FirstPersonCamera.applyToViewModel(poseStack, cameraState.cameraEntityPartialTicks);

            // The placement this frame will use. It is resolved once and shared by the kickback axis and the submission,
            // so the direction the weapon recoils along is by construction the direction the weapon is actually drawn
            // with - including the ADS blend.
            org.joml.Matrix4f placement =
                    aimingPlacement(hand, weaponItem, stack, cameraState.cameraEntityPartialTicks);
            if (placement == null) {
                WeaponModel model = WeaponAiming.modelFor(weaponItem);
                placement = model == null ? null
                        : ViewPlacement.placement(model, ModelBoneNames.DEFAULT_VIEW);
            }

            // Recoil kickback: a displacement backwards along the weapon's own longitudinal axis, composed on top of the
            // camera-bone rotation above and before the placement below, so it composes with ADS instead of replacing it
            // and recovers into whatever pose is current. It is sampled from elapsed time (never accumulated), so a
            // repeated sample of the same instant returns the same transform. The exact same helper is used by the
            // sustained-recoil previewer, so gameplay and preview cannot apply a different transform.
            WeaponKickbackController.Kickback kickback = WeaponRecoil.kickback(cameraState.cameraEntityPartialTicks);
            SustainedRecoilController.Offsets sustained = WeaponRecoil.sustained(cameraState.cameraEntityPartialTicks);
            WeaponRecoilPose.apply(poseStack, placement, kickback.backwardBlocks() + sustained.backwardBlocks(),
                    sustained.verticalModelUnits(), sustained.pitchDegrees());

            // Weapon sway: an additive view transform that follows the camera's mouse movement, applied after the kickback
            // and before the placement, so it composes with every pose, with ADS (through its own multiplier) and with the
            // recoil instead of replacing any of them.
            WeaponSway.apply(poseStack, hand, weaponItem, cameraState.cameraEntityPartialTicks);

            // Aim-down-sights: the ordinary placement and the aiming placement, blended by the eased transition progress.
            // The aiming placement is resolved by aimingPlacement(...) - an installed optic's 'scope_view' when one exists,
            // the weapon's own 'aiming_view' otherwise - so both come from model geometry, no sight offset is invented
            // here, and the blended matrix replaces the single placement the renderer would apply.
            // The same eased progress is what fades a scope mask in and drives its optical parallax: the mask belongs to
            // the moment the eye is behind the optic, so it must not hang on the lens while the weapon is at the hip.
            // Only the main hand can aim, so the other hand is always reported as not aiming.
            float scopeAimProgress = hand == InteractionHand.MAIN_HAND
                    ? WeaponAiming.easedProgress(cameraState.cameraEntityPartialTicks) : 0.0F;
            // The exact stack is drawn here, so the ammunition count a visibility rule sees is this stack's own - the same
            // value the idle and firing animation conditions are selected with. The live gun state (fire mode, held
            // context, reload and aiming) is resolved here for the same reason: this is where the hand and the stack are
            // known, so the renderer still never has to inspect the player.
            int ammoCount = weaponItem.animationAmmoCount(stack);
            boolean reloading = WeaponReloadInput.isReloading(hand);
            WeaponState weaponState = weaponItem.state(stack);
            String fireMode = weaponState == null ? null : weaponState.fireMode().serializedName();
            boolean aiming = hand == InteractionHand.MAIN_HAND
                    && (WeaponAiming.isAiming() || scopeAimProgress > 0.0F);
            GunLiveState liveState = new GunLiveState(fireMode, Boolean.TRUE, reloading,
                    reloading && ammoCount <= 0, aiming);
            // The muzzle flash of this hand, if a shot was accepted a few milliseconds ago: it is resolved here because
            // this is where the hand is known, so the renderer never has to inspect the player.
            // Where this frame's locators are in the world: the pose stack the renderer is about to draw with, times the
            // placement it applies (its own default anchor when the aiming blend returned none). A particle keyframe
            // that names a locator is spawned with exactly this matrix, so it appears where the locator is drawn.
            captureLocators(poseStack, weaponItem, pose, placement, cameraState.cameraEntityPartialTicks);
            WeaponRenderer.submitFirstPerson(weaponItem, poseStack, collector, lightCoords, pose, armRig, placement,
                    MuzzleFlash.activeFor(hand, weaponItem), AttachmentStorage.tree(stack), scopeAimProgress,
                    ammoCount, liveState);
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * Resolves the placement of one hand: the ordinary anchor, or the blend towards the aiming anchor while aiming.
     *
     * <p>Only the main hand can aim, and only when the weapon offers an aiming anchor. That anchor is resolved
     * dynamically: an installed attachment whose model declares {@code scope_view} supplies its own placement, and
     * otherwise the weapon's author {@code aiming_view} is used, exactly as before. Both are placements of the same kind,
     * so the blend below cannot tell them apart and the iron-sight transform is never applied while an optic's view is
     * active. Every other case returns {@code null}, which makes the renderer use the weapon's own {@code default_view}
     * anchor.</p>
     *
     * @param hand        the hand being rendered
     * @param weaponItem  the weapon held there
     * @param stack       the exact stack held there, the source of the installed attachment tree
     * @param partialTick the fraction of a client tick elapsed
     * @return the placement to apply, or {@code null} for the ordinary anchor
     */
    private static void captureLocators(PoseStack poseStack, WeaponItem weaponItem,
                                        com.arg_studios.arg_weaponry.weapon.animation.WeaponPose pose,
                                        org.joml.Matrix4f placement, float partialTick) {
        com.arg_studios.arg_weaponry.weapon.model.WeaponModel model = WeaponAiming.modelFor(weaponItem);
        LocalPlayer player = Minecraft.getInstance().player;
        if (model == null || player == null) {
            return;
        }
        org.joml.Matrix4f modelToCamera = new org.joml.Matrix4f(poseStack.last().pose());
        modelToCamera.mul(placement != null ? placement
                : ViewPlacement.placement(model, com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames.DEFAULT_VIEW));
        // The first-person camera sits at the player's eye; the pose stack above already carries the camera's own
        // offset on top of it, so the eye position is the world origin of the matrix.
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition(partialTick);
        WeaponLocatorPositions.captureFirstPerson(model, pose, modelToCamera,
                new com.arg_studios.arg_weaponry.weapon.model.Vec3((float) eye.x, (float) eye.y, (float) eye.z));
    }

    private static org.joml.Matrix4f aimingPlacement(InteractionHand hand, WeaponItem weaponItem, ItemStack stack,
                                                     float partialTick) {
        if (hand != InteractionHand.MAIN_HAND) {
            return null;
        }
        float progress = WeaponAiming.easedProgress(partialTick);
        if (progress <= 0.0F) {
            return null;
        }
        WeaponModel model = WeaponAiming.modelFor(weaponItem);
        if (model == null) {
            return null;
        }
        AttachmentTree tree = AttachmentStorage.tree(stack);
        org.joml.Matrix4f aiming = AttachmentViewAnchors.scopeViewPlacement(weaponItem, model, tree);
        if (aiming == null) {
            if (!WeaponAiming.hasAimingBone(model)) {
                return null;
            }
            aiming = ViewPlacement.placement(model, ModelBoneNames.AIMING_VIEW);
        }
        // The aiming anchor alone places the eye on the sight line. The ads_offset bone is retention data for the ADS
        // constraint, never a placement transform: the eye sits only a fraction of a unit behind the sight, so even a
        // sub-unit data value would shove the weapon (and its optic) off the crosshair in ADS.
        return ViewPlacement.blend(ViewPlacement.placement(model, ModelBoneNames.DEFAULT_VIEW), aiming, progress);
    }
}
