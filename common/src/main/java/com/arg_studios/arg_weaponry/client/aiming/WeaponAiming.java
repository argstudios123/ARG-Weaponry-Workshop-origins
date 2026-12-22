package com.arg_studios.arg_weaponry.client.aiming;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.client.aiming.ScopeZoomTransition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.client.input.WeaponAimKey;
import com.arg_studios.arg_weaponry.client.input.WeaponInspectInput;
import com.arg_studios.arg_weaponry.client.input.WeaponReloadInput;
import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.client.render.WeaponModelCache;
import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.aiming.AimZoom;
import com.arg_studios.arg_weaponry.weapon.aiming.AdsReloadZoomControl;
import com.arg_studios.arg_weaponry.weapon.aiming.ZoomCurve;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.GlobalAdsOffsetLayer;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


public final class WeaponAiming {

    /** Seconds a full hip-to-aim transition takes at speed {@code 1.0}; the curve shapes the motion inside this duration. */
    public static final float TRANSITION_SECONDS = 0.18F;

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private static final AimInput INPUT = new AimInput();

    private static float aimProgress;
    private static float previousAimProgress;
    private static float zoomProgress;
    private static float previousZoomProgress;
    private static float zoom = 1.0F;
    private static ZoomCurve animationCurve = ZoomCurve.LINEAR;
    private static ZoomCurve zoomCurve = ZoomCurve.LINEAR;
    private static double animationSpeed = WeaponDefinition.Aiming.DEFAULT_SPEED;
    private static double zoomSpeed = WeaponDefinition.Aiming.DEFAULT_SPEED;
    private static boolean holdingAim;
    private static boolean aimRequested;

    /**
     * Whether the aim button was down on the previous client tick, so the press <em>edge</em> can be detected.
     *
     * <p>Only an edge interrupts an inspection (see {@link #clientTick}): a button that is merely held must not cancel an
     * inspection the player started while already aiming, which is the behaviour this project has always had.</p>
     */
    private static boolean aimKeyWasDown;
    private static String ownerItemId;
    private static AimBlockReason reason = AimBlockReason.NO_WEAPON;
    private static WeaponDefinition.AdsReloadZoom reloadZoomConfig = WeaponDefinition.AdsReloadZoom.DISABLED;
    private static final AdsReloadZoomControl RELOAD_ZOOM = new AdsReloadZoomControl();

    /** The level-to-level scope transition. Client-only state, like the rest of this class. */
    private static final ScopeZoomTransition SCOPE_ZOOM = new ScopeZoomTransition();
    /** The feature currently driving the scope, or {@code null} when the held weapon has no optic. */
    private static AimingFeature scopeFeature;
    /** The selected level index, or {@code -1} when there is no optic. */
    private static int scopeIndex = -1;
    /** The feature/index the transition was last synchronized with. */
    private static AimingFeature scopeSyncedFeature;
    private static int scopeSyncedIndex = -1;
    /** The hotbar slot the scope state belongs to, so a slot change resets it. */
    private static int ownerSlot = -1;
    /** Whether aim was held on the previous tick, for the release and re-aim edges. */
    private static boolean wasHoldingAim;

    private WeaponAiming() {
    }

    /**
     * Advances the aim transition by one client tick.
     *
     * @param minecraft    the client
     * @param deltaSeconds the time elapsed since the previous tick, in seconds
     */
    public static void clientTick(Minecraft minecraft, double deltaSeconds) {
        previousAimProgress = aimProgress;
        previousZoomProgress = zoomProgress;
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            reset();
            return;
        }
        WeaponItem item = heldWeapon(player);
        WeaponDefinition.Aiming aiming = item == null || item.definition() == null ? null : item.definition().aiming();
        WeaponModel model = item == null ? null : modelFor(item);
        String itemId = item == null ? null : String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(item));
        if (itemId == null || !itemId.equals(ownerItemId)) {
            // A different weapon is held: the previous weapon's zoom, speeds and curves must not survive the switch. A
            // latched toggle request is dropped as well, by the hard refusal the new weapon produces on this same tick.
            ownerItemId = itemId;
            RELOAD_ZOOM.reset();
            // The scope transition belongs to the old weapon too. A normal hotbar swap also hits the slot-change reset
            // in syncScopeZoom; this covers an item replaced in the same slot without a slot change.
            SCOPE_ZOOM.reset();
            scopeFeature = null;
            scopeIndex = -1;
            scopeSyncedFeature = null;
            scopeSyncedIndex = -1;
        }
        ScopeResolution scope = applyConfiguration(aiming, player.getItemInHand(InteractionHand.MAIN_HAND), player);

        // [Aim interrupts inspection] The aim button is an explicit request, and a sight alignment outranks looking at the
        // weapon: on the tick the button goes *down* an inspection is ended (clip, audio, client session and the server's
        // authoritative session) and the aim continues on that same tick. Only the press edge interrupts - a held button
        // must not cancel an inspection the player started while already aiming - and nothing else is affected: a reload,
        // a draw or a shot keep their own interruption rules.
        boolean aimKeyDown = WeaponAimKey.isDown();
        boolean aimPressed = aimKeyDown && !aimKeyWasDown;
        aimKeyWasDown = aimKeyDown;
        if (aimPressed && WeaponInspectInput.interruptForAiming(InteractionHand.MAIN_HAND)) {
            // The press is a new intent, so the "aiming stays cancelled" latch the inspection installed is dropped.
            INPUT.clearInspectionSuppression();
        }

        reason = evaluate(player, minecraft, item, player.getItemInHand(InteractionHand.MAIN_HAND), aiming, model);
        boolean wanted = INPUT.update(WeaponAimKey.isDown(), ArgConfig.toggleAiming(), reason);
        // Aiming and inspection are mutually exclusive, and the exclusion is a cancellation, not a suspension: an
        // inspection clears the aim state (so the sight alignment blends out like any other aim release) and the aim
        // input is suppressed until the button is released, so the aim can never come back on its own when the
        // inspection ends. PB keeps aiming in its own state machine and refuses aim requests while an action owns the
        // weapon, which is the same rule expressed once instead of per action.
        holdingAim = wanted && !reason.blocks();
        // The raw intent, not the accepted aim: a reload that refuses normal aiming must still be able to run its own
        // reload zoom, and the sprint guard must still cover a held aim during that refusal.
        aimRequested = wanted && item != null && aiming != null && aiming.enabled();
        boolean reloading = WeaponReloadInput.isReloading(InteractionHand.MAIN_HAND);
        double reloadElapsed = Double.isFinite(deltaSeconds) && deltaSeconds > 0.0
                ? Math.min(deltaSeconds, 0.25) : 0.05;
        RELOAD_ZOOM.update(reloadZoomConfig.enabled(), reloading, aimRequested, reloadElapsed);

        // Progress is time based, not frame based: a stalled client catches up and a fast client does not speed up.
        double elapsed = Double.isFinite(deltaSeconds) && deltaSeconds > 0.0 ? Math.min(deltaSeconds, 0.25) : 0.05;
        aimProgress = advance(aimProgress, holdingAim, elapsed * animationSpeed);
        zoomProgress = advance(zoomProgress, holdingAim, elapsed * zoomSpeed);
        syncScopeZoom(scope.feature(), scope.index(), player);

        // [Global ADS offset] The weapon's own 'all_ads_offset' clip runs on its own clock, bound once per weapon and advanced
        // here so it can never be restarted by a local animation change. It is composed into the pose in constrainPose, and
        // only for an animation that does not author the ads_offset bone itself (exclusive per-clip ownership).
        GlobalAdsOffsetLayer.tick(globalAdsOffsetClip(item), adsOffsetFile, elapsed);

        // Stop an already running sprint cleanly. The sprint guards in the client mixins keep vanilla from starting a new
        // one on the next tick while the reason still applies, and this call is driven by exactly the same rule, so a
        // latched aim request, an accepted aim and a running reload all behave identically.
        enforceSprintRestriction(player);
    }

    /**
     * Applies a weapon's aiming configuration, or the neutral defaults when the weapon declares none.
     *
     * @param aiming the weapon's {@code aiming} block, may be {@code null}
     * @param stack  the held stack; the installed scope's magnification, if any, overrides the weapon's own factor
     * @param player the local player, used to identify the stack whose zoom level was selected
     * @return the resolved optic feature and selected level for this tick
     */
    private static ScopeResolution applyConfiguration(WeaponDefinition.Aiming aiming,
                                                      net.minecraft.world.item.ItemStack stack,
                                                      net.minecraft.client.player.LocalPlayer player) {
        if (aiming == null) {
            zoom = 1.0F;
            animationCurve = ZoomCurve.LINEAR;
            zoomCurve = ZoomCurve.LINEAR;
            animationSpeed = WeaponDefinition.Aiming.DEFAULT_SPEED;
            zoomSpeed = WeaponDefinition.Aiming.DEFAULT_SPEED;
            reloadZoomConfig = WeaponDefinition.AdsReloadZoom.DISABLED;
            return ScopeResolution.NONE;
        }
        zoom = (float) aiming.zoom();
        // [Attachment hook] An installed scope with an 'Aiming' feature supplies the magnification. It is the same zoom
        // value the weapon's own 'aiming_zoom' would set, so every existing rule - easing, speed, FOV, sprint guards -
        // applies unchanged; nothing here starts a second aim transition. The level is the one the player cycled to for
        // this stack, clamped into the levels the fitted optic actually declares, so the factor is assigned exactly once.
        AimingFeature attachmentAiming = resolveScopeFeature(player, stack);
        int attachmentIndex = resolveScopeIndex(player, stack, attachmentAiming);
        if (attachmentAiming != null) {
            double attachmentZoom = attachmentAiming.zoomAt(attachmentIndex);
            if (attachmentZoom > 0.0D) {
                zoom = (float) AimZoom.sanitise(attachmentZoom);
            }
        }
        animationCurve = aiming.animationCurve();
        zoomCurve = aiming.zoomCurve();
        // A fitted attachment may make the weapon come up faster or slower; the definition stays as authored.
        animationSpeed = aiming.animationSpeed()
                * com.arg_studios.arg_weaponry.attachment.modifier.WeaponModifiers.of(stack).aimSpeed();
        zoomSpeed = aiming.zoomSpeed();
        reloadZoomConfig = aiming.adsReloadZoom();
        return new ScopeResolution(attachmentAiming, attachmentIndex);
    }

    /**
     * @param player the local player, may be {@code null}
     * @param stack  the held stack, may be {@code null}
     * @return the installed optic's {@code Aiming} feature, or {@code null}
     */
    private static AimingFeature resolveScopeFeature(LocalPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) {
            return null;
        }
        return com.arg_studios.arg_weaponry.attachment.client.aiming.AttachmentAimZoom.aimingFor(
                com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage.tree(stack),
                com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository.registry());
    }

    /**
     * @param player  the local player
     * @param stack   the held stack
     * @param feature the resolved optic feature, may be {@code null}
     * @return the selected level index, or {@code -1} when there is no optic
     */
    private static int resolveScopeIndex(LocalPlayer player, ItemStack stack, AimingFeature feature) {
        return feature == null ? -1
                : com.arg_studios.arg_weaponry.attachment.client.aiming.ScopeZoomSelection.indexFor(player, stack,
                        feature);
    }

    /** The optic feature and selected level resolved for one held stack in one tick. */
    private record ScopeResolution(AimingFeature feature, int index) {

        private static final ScopeResolution NONE = new ScopeResolution(null, -1);
    }

    /**
     * @param progress the current progress
     * @param wanted   whether the aim state is wanted this tick
     * @param seconds  the time to advance, already multiplied by the transition's speed
     * @return the new progress, clamped into {@code [0, 1]}
     */
    private static float advance(float progress, boolean wanted, double seconds) {
        double step = Double.isFinite(seconds) ? Math.max(0.0, seconds) / TRANSITION_SECONDS : 0.0;
        double value = wanted ? progress + step : progress - step;
        return (float) Math.max(0.0, Math.min(1.0, value));
    }

    /**
     * Advances the level transition and keeps the per-player scope state aligned with the current aim.
     *
     * <p>Called once per client tick after {@code holdingAim} and {@code zoomProgress} have been updated. The order is
     * deliberate: slot change first, optic removal second, release edge third, re-aim edge fourth, and a mid-aim
     * selection change fifth.</p>
     *
     * @param feature the just-resolved optic feature, may be {@code null}
     * @param index   the just-resolved selected level, {@code -1} when there is no optic
     * @param player  the local player
     */
    private static void syncScopeZoom(AimingFeature feature, int index, LocalPlayer player) {
        long now = System.nanoTime();
        int selectedSlot = player != null && player.getInventory() != null
                ? player.getInventory().getSelectedSlot() : -1;

        if (selectedSlot != ownerSlot) {
            SCOPE_ZOOM.reset();
            scopeSyncedFeature = null;
            scopeSyncedIndex = -1;
            scopeFeature = feature;
            scopeIndex = index;
            ownerSlot = selectedSlot;
            wasHoldingAim = holdingAim;
            return;
        }

        if (feature == null) {
            if (scopeFeature != null) {
                SCOPE_ZOOM.reset();
            }
            scopeFeature = null;
            scopeIndex = -1;
            scopeSyncedFeature = null;
            scopeSyncedIndex = -1;
            wasHoldingAim = holdingAim;
            return;
        }

        boolean featureChanged = feature != scopeSyncedFeature || index != scopeSyncedIndex;

        if (wasHoldingAim && !holdingAim) {
            SCOPE_ZOOM.disable(now);
        }

        if (!wasHoldingAim && holdingAim) {
            float a = zoomEasedProgress(currentTickPartialTick());
            if (a > 0.0F && SCOPE_ZOOM.wasFrozenByDisable()) {
                SCOPE_ZOOM.resume(feature, index, feature.sensitivityAt(index), a, now);
                SCOPE_ZOOM.retarget(feature, index, feature.zoomAt(index), now);
            } else {
                SCOPE_ZOOM.begin(feature, index, feature.zoomAt(index), now);
            }
        } else if (featureChanged && holdingAim) {
            SCOPE_ZOOM.retarget(feature, index, feature.zoomAt(index), now);
        }

        scopeFeature = feature;
        scopeIndex = index;
        scopeSyncedFeature = feature;
        scopeSyncedIndex = index;
        wasHoldingAim = holdingAim;
    }

    /**
     * Applies a selection change made by scroll or the Z key.
     *
     * <p>The caller persists the selection first. This method then retargets the transition immediately so a scroll
     * during aim does not wait for the next tick, and records the feature/index as synchronized so the tick does not
     * retarget a second time.</p>
     *
     * @param player the local player
     * @param stack  the held stack
     */
    public static void onScopeStep(LocalPlayer player, ItemStack stack) {
        AimingFeature feature = resolveScopeFeature(player, stack);
        int index = resolveScopeIndex(player, stack, feature);

        scopeFeature = feature;
        scopeIndex = index;
        scopeSyncedFeature = feature;
        scopeSyncedIndex = index;

        if (feature != null && holdingAim) {
            SCOPE_ZOOM.retarget(feature, index, feature.zoomAt(index), System.nanoTime());
        }
    }

    /**
     * The composed aiming sensitivity multiplier for this frame.
     *
     * <p>The ADS ramp is the curve-eased progress the FOV path already consumes. The level multiplier comes from the
     * transition; {@link ScopeZoomTransition#composeAimMultiplier(double, double)} combines them, so the mouse slowdown
     * follows the visible zoom instead of snapping when an aim begins or ends.</p>
     *
     * @param partialTick the frame's partial tick, or {@code 1.0} at the tick boundary
     * @return the multiplier to apply to the mouse look delta, {@code 1.0} when nothing applies
     */
    public static double scopeSensitivityMultiplier(float partialTick) {
        if (scopeFeature == null) {
            return 1.0D;
        }
        double a = zoomEasedProgress(partialTick);
        if (a <= 0.0D) {
            return 1.0D;
        }
        double m = SCOPE_ZOOM.currentMultiplier(System.nanoTime());
        return ScopeZoomTransition.composeAimMultiplier(a, m);
    }

    /**
     * @return whether the player is currently aiming through an installed scope; {@code false} during release, even
     *         while the FOV is still blending out
     */
    public static boolean isActivelyAimingThroughScope() {
        return holdingAim && scopeFeature != null && zoomEasedProgress(currentTickPartialTick()) > 0.0F;
    }

    /**
     * @return the optic feature currently driving the scope, or {@code null} when no optic is installed
     */
    public static AimingFeature activeScopeFeature() {
        return scopeFeature;
    }

    /**
     * The ADS progress at the client-tick boundary.
     *
     * <p>Inside {@code clientTick} there is no interpolated frame progress. {@code 1.0} makes
     * {@link #zoomEasedProgress(float)} evaluate the current tick's finished state, which is the correct value for the
     * release/re-aim edges. The mouse mixin uses the real render partial tick instead.</p>
     *
     * @return {@code 1.0}
     */
    private static float currentTickPartialTick() {
        return 1.0F;
    }


    /**
     * Reads the facts the pure rule needs from the running client and applies it.
     *
     * @param player    the local player
     * @param minecraft the client
     * @param item      the held weapon, may be {@code null}
     * @param stack     the exact stack in the main hand, the source of the installed attachment tree
     * @param aiming    the weapon's aiming block, may be {@code null}
     * @param model     the weapon's model, may be {@code null}
     * @return the reason aiming is currently impossible, or {@link AimBlockReason#NONE}
     */
    private static AimBlockReason evaluate(LocalPlayer player, Minecraft minecraft, WeaponItem item, ItemStack stack,
                                           WeaponDefinition.Aiming aiming, WeaponModel model) {
        boolean weaponHeld = item != null;
        boolean focused = minecraft.gui.screen() == null && minecraft.mouseHandler.isMouseGrabbed();
        // An installed optic that modelled 'scope_view' is a valid aiming anchor on its own, so a weapon whose own
        // geometry has no 'aiming_view' can still be aimed through that optic. The anchor itself is resolved by the
        // render pass; this flag only decides whether aiming is allowed at all.
        boolean scopeView = item != null && model != null
                && com.arg_studios.arg_weaponry.attachment.client.render.AttachmentViewAnchors.hasScopeView(item, model,
                        com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage.tree(stack));
        boolean hasBone = hasAimingBone(model) || scopeView;
        // [Attachments screen hook] While the Attachments screen is the current screen it owns the held weapon, so the aim
        // transition must not start or continue: the refusal blocks the request and clears the aim intent, so an aim the
        // player had latched is left cleanly (the transition blends out) and cannot come back on its own when the screen
        // closes. The screen is read from the live state on every tick and never latched, so the refusal ends on the very
        // tick the screen is gone and aiming works normally again.
        boolean attachmentScreen = com.arg_studios.arg_weaponry.attachment.client.AttachmentScreenGuard
                .isScreenOpen(minecraft);
        AimBlockReason reason = AimAllowance.evaluate(player.isAlive(), weaponHeld, focused, aiming, model != null,
                hasBone,
                WeaponInspectInput.isInspecting(InteractionHand.MAIN_HAND),
                WeaponReloadInput.isReloading(InteractionHand.MAIN_HAND),
                // [DrawHolster hook] The draw/holster window blocks aiming like a reload or an inspection does.
                com.arg_studios.arg_weaponry.weapon.equip.DrawHolsterManager.isEquipBusy(player),
                attachmentScreen);
        if (reason == AimBlockReason.NO_AIMING_BONE && item != null) {
            reportOnce(item, "[ARG] The weapon '{}' has no '{}' bone and no installed attachment supplies a '{}' bone;"
                            + " aim-down-sights is refused instead of applying an invented sight offset",
                    item.definition().name(), ModelBoneNames.AIMING_VIEW, ModelBoneNames.SCOPE_VIEW);
        }
        if (reason == AimBlockReason.NO_MODEL && item != null) {
            reportOnce(item, "[ARG] The weapon '{}' enables aiming but its model could not be resolved; aim-down-sights"
                    + " stays off", item.definition().name());
        }
        return reason;
    }

    /**
     * Applies the weapon's ADS constraint to a sampled pose.
     *
     * <p>The constraint is driven by the <em>actual</em> eased ADS progress, so a partial aim applies a partial correction
     * and releasing ADS restores the animation smoothly instead of snapping. The function is pure and returns the same
     * pose object when the weapon has no constraint or no {@code ads_offset} bone, which keeps every existing weapon
     * untouched.</p>
     *
     * @param pose        the sampled pose, may be {@code null}
     * @param model       the weapon's model, may be {@code null}
     * @param definition  the weapon definition, may be {@code null}
     * @param partialTick the frame's partial tick, used to ease the progress exactly like the placement
     * @return the corrected pose, or {@code pose} when nothing applies
     */
    public static WeaponPose constrainPose(WeaponPose pose, WeaponModel model, WeaponDefinition definition,
                                           float partialTick) {
        if (pose == null || definition == null || definition.aiming() == null) {
            return pose;
        }
        float progress = easedProgress(partialTick);
        // [Global ADS offset] Composed onto the pose *before* the constraint, because ads_offset is the constraint's input: the
        // global clip animates the retention, which is the only thing that bone means in this rig. It is never applied as a
        // placement transform - the ADS anchor already places the eye on the sight line and any extra model-space offset would
        // shove the weapon (and its optic) off the crosshair.
        WeaponPose offset = GlobalAdsOffsetLayer.apply(pose, definition.aiming().adsConstraint(), progress, partialTick);
        return com.arg_studios.arg_weaponry.weapon.aiming.AdsConstraint.apply(offset, model,
                definition.aiming().adsConstraint(), progress);
    }

    /**
     * Resolves the held weapon's global {@code all_ads_offset} clip, caching it per weapon so the binding (which merges the
     * weapon's reusable animation libraries) never runs per frame.
     *
     * @param item the held weapon, may be {@code null}
     * @return the authored clip, or {@code null} when the weapon authors none
     */
    private static com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation globalAdsOffsetClip(WeaponItem item) {
        if (item == null) {
            adsOffsetOwner = null;
            adsOffsetClip = null;
            adsOffsetFile = null;
            return null;
        }
        if (item == adsOffsetOwner) {
            return adsOffsetClip;
        }
        WeaponDisplay display = WeaponDisplayCache.instance().get(item.pack(), item.definition()).orElse(null);
        com.arg_studios.arg_weaponry.weapon.ResourceId primary = display == null ? null : display.animations();
        com.arg_studios.arg_weaponry.weapon.animation.AnimationFile file =
                com.arg_studios.arg_weaponry.weapon.animation.ReusableAnimations
                        .resolve(item.pack(), item.definition(), primary).orElse(null);
        adsOffsetClip = GlobalAdsOffsetLayer.resolve(file);
        // The document is kept so GlobalAdsOffsetLayer can tell which individual clips author ads_offset and therefore own
        // the bone (and must not receive the global offset). Only a loaded document is remembered, so a weapon held while its
        // resources are still resolving does not latch a "no clip" answer.
        adsOffsetFile = file;
        if (file != null) {
            adsOffsetOwner = item;
        }
        return adsOffsetClip;
    }

    /**
     * @param model the model to inspect
     * @return whether the model declares an {@code aiming_view} bone
     */
    public static boolean hasAimingBone(WeaponModel model) {
        if (model == null) {
            return false;
        }
        for (ModelBone bone : model.bonesInOrder()) {
            if (ModelBoneNames.AIMING_VIEW.equals(bone.name())) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param item the weapon
     * @return its model, or {@code null} when it cannot be resolved
     */
    public static WeaponModel modelFor(WeaponItem item) {
        if (item == null) {
            return null;
        }
        return WeaponModelCache.instance().get(item.pack(), WeaponDisplayCache.instance()
                .get(item.pack(), item.definition()).map(WeaponDisplay::model).orElse(null));
    }

    /**
     * @param player the local player
     * @return the weapon in the main hand, or {@code null}
     */
    private static WeaponItem heldWeapon(LocalPlayer player) {
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        return stack.getItem() instanceof WeaponItem weapon ? weapon : null;
    }

    /**
     * @param partialTick the fraction of a client tick elapsed
     * @return the eased progress of the aiming <em>animation</em> transition, {@code 0} for hip fire and {@code 1} for full
     *         aim; this is what the placement blend and the sway reduction consume
     */
    public static float easedProgress(float partialTick) {
        return (float) animationCurve.evaluate(interpolate(previousAimProgress, aimProgress, partialTick));
    }

    /**
     * @param partialTick the fraction of a client tick elapsed
     * @return the eased progress of the zoom transition, {@code 0} for hip fire and {@code 1} for full aim
     */
    public static float zoomEasedProgress(float partialTick) {
        return (float) zoomCurve.evaluate(interpolate(previousZoomProgress, zoomProgress, partialTick));
    }

    private static float interpolate(float previous, float current, float partialTick) {
        float t = Float.isFinite(partialTick) ? Math.max(0.0F, Math.min(1.0F, partialTick)) : 0.0F;
        return previous + (current - previous) * t;
    }

    /**
     * The world field of view for this frame, derived from the value the game itself computed.
     *
     * <p>This is the entry point the camera hook uses instead of scaling the field of view: the optic's selected
     * magnification goes through {@link AimZoom#interpolateMagnification(double, float)} so the aim transition eases
     * smoothly, and then through {@link AimZoom#magnifiedFov(double, double)}, the exact optical relation. {@code 1x}
     * therefore returns the game's own field of view untouched, which is what keeps hip fire, a refused aim and every
     * non-optic weapon pixel-identical to vanilla.</p>
     *
     * <p>The reload zoom is applied afterwards and separately, exactly as before: it is a deliberate widening of the
     * view that also runs while normal aiming is refused.</p>
     *
     * @param vanillaFov  the field of view the game computed for this frame, in degrees
     * @param partialTick the fraction of a client tick elapsed
     * @return the field of view to render the world with, in degrees
     */
    public static float fovFor(float vanillaFov, float partialTick) {
        if (!Float.isFinite(vanillaFov)) {
            return vanillaFov;
        }
        float eased = zoomEasedProgress(partialTick);
        // Gate only on the optic disappearing between frames; at hip the ADS ramp already takes the level back to 1.0.
        double levelZoom = scopeFeature != null
                ? SCOPE_ZOOM.currentZoom(System.nanoTime())
                : (Float.isFinite(zoom) ? zoom : AimZoom.DEFAULT_ZOOM);
        double magnification = AimZoom.interpolateMagnification(levelZoom, eased);
        double magnified = magnification <= 1.0D ? vanillaFov : AimZoom.magnifiedFov(vanillaFov, magnification);
        float reload = RELOAD_ZOOM.multiplier(partialTick, reloadZoomConfig);
        return (float) (magnified * reload);
    }

    /**
     * @return the magnification factor the aim currently applies at full effect, {@code 1.0} when nothing is magnified
     */
    public static float magnification() {
        return Float.isFinite(zoom) ? zoom : (float) AimZoom.DEFAULT_ZOOM;
    }

    public static boolean isAiming() {
        return holdingAim || aimProgress > 0.0F || zoomProgress > 0.0F;
    }

    /**
     * Whether the player is asking to aim right now, including while a temporarily refusing action (a reload or an
     * inspection) is running.
     *
     * <p>This is the flag the animation layers need. {@link #isAiming()} is the <em>accepted, visually active</em> state
     * and therefore drops while {@code no_aiming_on_reload} refuses the transition; the locomotion state machine still must
     * not start a run clip under a held aim during that window. It deliberately excludes "a reload is running": a reload is
     * not aiming, and feeding it as one made every hip reload select the aiming walk.</p>
     *
     * @return whether an aim is held, latched or requested this tick
     */
    public static boolean isAimIntent() {
        return holdingAim || aimRequested || INPUT.latched();
    }

    /** @return the reason aiming is currently refused, or {@link AimBlockReason#NONE}. */
    public static AimBlockReason reason() {
        return reason;
    }

    /**
     * Whether a sprint must not be started (and, when already running, must be stopped) right now.
     *
     * <p>This is the single rule the sprint guard uses. It reads the <em>intent</em> - a latched toggle request or an
     * accepted aim - and not the progress of the transition, which has two consequences:</p>
     * <ul>
     *   <li>it is already true on the tick the aim is requested, which is what closes the one-tick window in which
     *   vanilla's own input handling could otherwise start a sprint before the aim controller stops it;</li>
     *   <li>it becomes false on the tick the aim is released, so sprinting is available again immediately instead of after
     *   the blend-out.</li>
     * </ul>
     * <p>A running reload and a running inspection block a sprint as well. The inspection is checked on both hands because
     * either hand may be the one being inspected; it is timed by its authoritative session, so the block ends on the same
     * tick the inspection does.</p>
     *
     * @return whether sprinting is refused while aiming, reloading or inspecting
     */
    public static boolean blocksSprint() {
        // An inspection does not block a sprint: the player keeps the real sprint speed, and because the inspection owns the
        // pose the locomotion overlay is suppressed under it (INSPECT_WITH_SPRINTING = false), so the run never composes
        // underneath. Aiming and reloading still own both hands.
        return AimInput.blocksSprint(holdingAim, INPUT.latched(), aimRequested,
                WeaponReloadInput.isReloading(InteractionHand.MAIN_HAND), false);
    }

    /**
     * Stops a running sprint because the player is now aiming, reloading or inspecting.
     *
     * <p>Called from the client tick: the action state is authoritative on the client, so the ordinary vanilla stop command
     * is all that is needed and both sides agree. A sprint that is already running is ended cleanly; every <em>new</em>
     * sprint is refused by {@link #blocksSprint()} - both in {@code LocalPlayer#canStartSprinting} and in
     * {@code Entity#setSprinting}, which is the setter every other caller goes through.</p>
     *
     * @param player the local player, may be {@code null}
     */
    public static void enforceSprintRestriction(LocalPlayer player) {
        if (player != null && blocksSprint() && player.isSprinting()) {
            player.setSprinting(false);
        }
    }

    private static void reportOnce(WeaponItem item, String message, Object... arguments) {
        String key = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item));
        if (REPORTED.add(key)) {
            Constants.LOG.warn(message, arguments);
        }
    }

    /** The weapon whose global ADS offset clip is bound, and that clip, so the binding runs once per weapon. */
    private static WeaponItem adsOffsetOwner;
    private static BedrockAnimation adsOffsetClip;
    /** The animation document the clip was resolved from, used to resolve per-clip {@code ads_offset} ownership. */
    private static com.arg_studios.arg_weaponry.weapon.animation.AnimationFile adsOffsetFile;

    /** Clears the transition instantly; used when leaving the world or losing the weapon reference. */
    public static void reset() {
        SCOPE_ZOOM.reset();
        scopeFeature = null;
        scopeIndex = -1;
        scopeSyncedFeature = null;
        scopeSyncedIndex = -1;
        ownerSlot = -1;
        wasHoldingAim = false;
        aimProgress = 0.0F;
        previousAimProgress = 0.0F;
        zoomProgress = 0.0F;
        previousZoomProgress = 0.0F;
        zoom = 1.0F;
        animationCurve = ZoomCurve.LINEAR;
        zoomCurve = ZoomCurve.LINEAR;
        animationSpeed = WeaponDefinition.Aiming.DEFAULT_SPEED;
        zoomSpeed = WeaponDefinition.Aiming.DEFAULT_SPEED;
        holdingAim = false;
        aimRequested = false;
        aimKeyWasDown = false;
        ownerItemId = null;
        reason = AimBlockReason.NO_WEAPON;
        reloadZoomConfig = WeaponDefinition.AdsReloadZoom.DISABLED;
        adsOffsetOwner = null;
        adsOffsetClip = null;
        adsOffsetFile = null;
        GlobalAdsOffsetLayer.reset();
        RELOAD_ZOOM.reset();
        INPUT.reset();
        REPORTED.clear();
    }
}
