package com.arg_studios.arg_weaponry.client.recoil;

import java.util.Random;

import com.arg_studios.arg_weaponry.client.aiming.WeaponAiming;
import com.arg_studios.arg_weaponry.client.diagnostics.TransformDiagnostics;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * The client's recoil: three layers with three owners, driven by one accepted shot.
 *
 * <h2>The layers</h2>
 * <ol>
 *   <li><strong>weapon kickback</strong> ({@link WeaponKickbackController}) - a displacement of the weapon model
 *   backwards along its own longitudinal axis, applied to the first-person pose stack only, and only when the weapon
 *   explicitly configures {@code kickback_recoil_amplitude}. It keeps its own curve, its own recovery and its own
 *   sampling, and neither of the camera layers below can influence it.</li>
 *   <li><strong>player/view recoil</strong> ({@link PlayerRecoilController}) - an accumulated aim offset that each
 *   accepted shot raises and that normalises back to exactly zero over the weapon's recovery interval.</li>
 *   <li><strong>sustained fire</strong> ({@link SustainedRecoilController}) - an accumulating backward/vertical weapon
 *   displacement plus a muzzle-up weapon rotation, driven by {@code sustained_firing_Recoil}. It only exists when the
 *   weapon declares that block, builds one increment per accepted shot and recovers after the burst.</li>
 * </ol>
 * <p>The layers are composed, never merged: the camera hook applies the per-shot view offset, and the render pass
 * applies the kickback plus the sustained displacement and rotation after the camera-bone compensation and before the
 * ADS placement. Sustained recoil is accumulated at its authored strength and scaled once by
 * {@link SustainedRecoilStrength} (the weapon's configured base strength, then the live eased ADS factor); normal
 * multiplier. Sustained pitch is deliberately part of the weapon pose, as it is in Point Blank's
 * {@code GunRecoilAnimationController}; it never changes the player's view angles. The weapon-displacement layers do not
 * touch the aim.</p>
 *
 * <h2>No screen shake</h2>
 * <p>The per-shot screen-shake layer is gone - not disabled, removed. There is no shake state, no shake sampler, no
 * camera-roll oscillator and no fallback that could resurrect one: firing changes the player's aim, and that is the whole
 * camera response. A content pack that still carries the retired {@code screen_shake_Recoil_value} /
 * {@code screen_shake_recoil_speed} properties keeps loading, and those values are ignored.</p>
 *
 * <h2>Exactly once per accepted shot</h2>
 * <p>{@link #onAcceptedShot(InteractionHand)} is called from the single place that already knows the server accepted a
 * shot - the result handler of the 10Q trigger protocol, behind its "is this shot newer than the last one I handled?"
 * test ({@link com.arg_studios.arg_weaponry.client.input.AcceptedShotIds}). A rejected request never reaches it, a client
 * prediction never reaches it and a render pass never reaches it, so a shot produces one impulse and only one, for
 * semi-automatic, automatic and burst fire alike, with finite or unlimited ammunition.</p>
 *
 * <h2>Server authority</h2>
 * <p>The view layer changes the player's own pitch and yaw through deltas applied to the live angles. Those rotations
 * are what the client already reports to the server in its movement packets, and the server's hitscan reads them from
 * the player entity, so the next shot really does travel along the raised aim direction without any new protocol, and
 * without the client ever supplying a raycast result, a damage value or a recoil value.</p>
 *
 * <h2>Cleanup</h2>
 * <p>Switching weapon, changing perspective, dying or leaving the world clears every layer, so a stale kickback or a
 * pending view offset can never be applied to the next weapon.</p>
 */
public final class WeaponRecoil {

    private static final WeaponKickbackController KICKBACK = new WeaponKickbackController();
    private static final PlayerRecoilController VIEW = new PlayerRecoilController();
    private static final SustainedRecoilController SUSTAINED = new SustainedRecoilController();

    /**
     * The client's shot randomness, used for one thing only: which side of an asymmetric horizontal recoil this shot
     * takes.
     *
     * <p>Advanced once per accepted shot, never per frame, so a shot's response is fixed the moment it is created.</p>
     */
    private static final Random RANDOM = new Random();

    private static String ownerItemId;

    /**
     * The per-weapon base strength and aiming modifier of the sustained block that last produced recoil. The final
     * strength uses these values and the live eased ADS progress, so changing stance after a shot scales the existing
     * pose smoothly instead of applying a multiplier twice.
     */
    private static double sustainedGlobalStrength = RecoilProfile.Sustained.DEFAULT_GLOBAL_STRENGTH;
    private static double sustainedAimingModifier = RecoilProfile.Sustained.DEFAULT_AIMING_MODIFIER;

    private WeaponRecoil() {
    }

    /**
     * Applies the recoil of one accepted shot.
     *
     * <p>The camera impulse is scaled by the stance the player is actually in when the shot is accepted:
     * {@code aim_multiplier} while aiming (the client's aim transition is active, i.e. {@link WeaponAiming#isAiming()})
     * and {@code crouch_multiplier} while crouching ({@link LocalPlayer#isCrouching()}). The two multiply when both
     * hold. The weapon-model kickback is scaled only by {@code kickback_aiming_modifier} while aiming, through
     * {@link RecoilProfile#kickbackBlocks(boolean)}, and never by either camera multiplier.</p>
     *
     * @param hand the hand that fired
     */
    public static void onAcceptedShot(InteractionHand hand) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            return;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof WeaponItem item)) {
            return;
        }
        // A weapon that configures only sustained recoil must still reach this point, so the neutrality check includes it.
        RecoilProfile profile = RecoilProfile.of(item.definition())
                // A fitted muzzle device scales the recoil of this shot once, before any controller sees it. A weapon the
                // device does not modify keeps the profile exactly as authored.
                .scaled(com.arg_studios.arg_weaponry.attachment.muzzle.MuzzleProfiles.of(stack).recoilMultiplier()
                        // ... and the generic weapon_modifiers of every fitted attachment, so a grip or a stock reduces
                        // recoil exactly like a muzzle device does.
                        * com.arg_studios.arg_weaponry.attachment.modifier.WeaponModifiers.of(stack).recoil())
                // The sideways channels have their own multiplier, applied to them alone so the two never multiply into
                // each other.
                .scaledHorizontal(
                        com.arg_studios.arg_weaponry.attachment.modifier.WeaponModifiers.of(stack).horizontalRecoil());
        if (profile.isNeutral()) {
            return;
        }
        ownerItemId = String.valueOf(BuiltInRegistries.ITEM.getKey(item));

        // The stance the shot was accepted in is read once and drives both per-shot layers. The camera impulse uses
        // aim/crouch multipliers; the weapon-model kickback uses only `kickback_aiming_modifier`, so the two never
        // multiply into each other and a weapon can tune one without changing the other.
        boolean aiming = WeaponAiming.isAiming();
        boolean crouching = player.isCrouching();

        // Layer A: the weapon's own kickback. Only registered when the weapon explicitly configures it, so a weapon that
        // omits `kickback_recoil_amplitude` (or sets it to 0) is exactly as if this layer did not exist. The profile
        // applies `kickback_aiming_modifier` once, inside `kickbackBlocks(aiming)`.
        KICKBACK.shot(profile, aiming);

        // Layer B: the player's aim. The direction of the horizontal part is chosen here, once per shot, so the impulse
        // is a fixed value from this moment on; aim_multiplier / crouch_multiplier scale that impulse now, from the stance
        // the player is actually in, and nothing else about the shot is affected.
        VIEW.onShot(profile.viewRecoilImpulse(RANDOM, aiming, crouching));

        // Layer C: sustained fire. It only has an effect when the weapon explicitly declares the block; the controller
        // accumulates one increment per accepted shot and recovers once the burst stops. It never replaces the per-shot
        // kickback or the per-shot view impulse - all three are composed. Its pitch rotates the weapon model in the
        // render pass, never the player's view: Point Blank treats sustained pitch as part of the gun pose. The final
        // global/ADS strength is applied once in `sustained(...)`, not here.
        sustainedGlobalStrength = profile.sustained().sustainedRecoilGlobalStrength();
        sustainedAimingModifier = profile.sustained().aimingModifier();
        SUSTAINED.shot(profile.sustained(), aiming);
    }

    /**
     * Advances every layer by one client tick and applies this tick's view delta to the player.
     *
     * @param minecraft    the client
     * @param deltaSeconds the time elapsed since the previous tick, in seconds
     */
    public static void clientTick(Minecraft minecraft, double deltaSeconds) {
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            reset();
            return;
        }
        WeaponItem item = player.getMainHandItem().getItem() instanceof WeaponItem weapon ? weapon : null;
        String itemId = item == null ? null : String.valueOf(BuiltInRegistries.ITEM.getKey(item));
        if (ownerItemId != null && !ownerItemId.equals(itemId)) {
            // The weapon that recoiled is no longer held: none of its layers may follow the new one.
            reset();
            ownerItemId = itemId;
            return;
        }
        KICKBACK.tick(deltaSeconds);
        SUSTAINED.tick(deltaSeconds);

        float pitchBefore = player.getXRot();
        float yawBefore = player.getYRot();
        PlayerRecoilController.Delta viewDelta = VIEW.tick(deltaSeconds);
        if (!viewDelta.isZero()) {
            applyViewDelta(player, viewDelta);
        }
        TransformDiagnostics.recoil(pitchBefore, player.getXRot(), yawBefore, player.getYRot(),
                viewDelta.pitchDegrees(), viewDelta.yawDegrees(),
                KICKBACK.backwardBlocks() + sustained(1.0F).backwardBlocks());
    }

    /**
     * Adds one tick's view delta to the player's live angles.
     *
     * <p>{@link ViewAngles#plus(PlayerRecoilController.Delta)} is the whole implementation: it reads the angles the
     * player has <em>right now</em> and returns them with the delta added, clamped to vanilla's pitch range and wrapped
     * like {@code Mth.wrapDegrees} wraps the yaw. Whatever the player did with the mouse since the last tick is already
     * in {@code getXRot()} / {@code getYRot()} and is therefore preserved; no absolute angle is ever stored or
     * restored.</p>
     *
     * @param player the local player
     * @param delta  the delta to apply
     */
    private static void applyViewDelta(LocalPlayer player, PlayerRecoilController.Delta delta) {
        ViewAngles next = new ViewAngles(player.getXRot(), player.getYRot()).plus(delta);
        player.setXRot(next.pitchDegrees());
        player.setYRot(next.yawDegrees());
    }

    /**
     * @param partialTick the frame's partial tick
     * @return the weapon kickback to draw this frame; {@link WeaponKickbackController.Kickback#NONE} when none is active
     */
    public static WeaponKickbackController.Kickback kickback(float partialTick) {
        return KICKBACK.sample(partialTick);
    }

    /**
     * Samples the sustained weapon pose at the frame's ADS progress and applies the single global/ADS strength.
     *
     * @param partialTick the frame's partial tick
     * @return the sustained-fire weapon-pose offsets to compose with the per-shot kickback this frame
     */
    public static SustainedRecoilController.Offsets sustained(float partialTick) {
        SustainedRecoilController.Offsets raw = SUSTAINED.sample(partialTick);
        return SustainedRecoilStrength.scale(raw, WeaponAiming.easedProgress(partialTick),
                sustainedAimingModifier, sustainedGlobalStrength);
    }

    /** Clears every layer and forgets the owner; used on death, disconnect, perspective change and resource reload. */
    public static void reset() {
        KICKBACK.reset();
        VIEW.reset();
        SUSTAINED.reset();
        sustainedGlobalStrength = RecoilProfile.Sustained.DEFAULT_GLOBAL_STRENGTH;
        sustainedAimingModifier = RecoilProfile.Sustained.DEFAULT_AIMING_MODIFIER;
        ownerItemId = null;
    }
}
