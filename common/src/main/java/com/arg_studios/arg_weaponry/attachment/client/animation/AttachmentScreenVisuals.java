package com.arg_studios.arg_weaponry.attachment.client.animation;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationFile;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.MovementLayer;
import com.arg_studios.arg_weaponry.weapon.animation.MovementState;
import com.arg_studios.arg_weaponry.weapon.animation.ReusableAnimations;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import net.minecraft.world.InteractionHand;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plays the attachment screen's authored clips on the held weapon.
 *
 * <h2>Not a second animation engine</h2>
 * <p>It owns one {@link AttachmentScreenTimeline}, which owns one {@code WeaponAnimationController} - the project's only
 * playback object - and resolves its clips through {@link WeaponAnimationCache}, exactly like the gameplay controller does.
 * It does not touch {@code WeaponViewController}: while the screen is open the first-person pass prefers this pose, and when
 * it closes the gameplay controller simply continues from where its own clock already is.</p>
 *
 * <h2>What this class is for</h2>
 * <p>Only the Minecraft-facing half of the screen animation: which weapon is being customized, resolving that weapon's
 * clips, reporting a missing one once, and converting the render partial tick into the seconds the timeline and the
 * controller sample in. The sequence itself - Start once, cross-fade into Loop, loop, cross-fade into End, hand the arm back
 * to the gameplay pose - lives in {@link AttachmentScreenTimeline}, where it is pure and asserted headlessly.</p>
 *
 * <h2>The reserved clips</h2>
 * <p>{@code anim.model.attachments_screen_position_start}, {@code _loop} and {@code _end} are recognised by name, with no
 * configuration of any kind: a weapon that authors them gets the sequence, and one that authors none simply keeps the
 * ordinary gameplay pose.</p>
 */
public final class AttachmentScreenVisuals {

    /** A partial tick is a fraction of a client tick, and the animation controller samples in seconds. */
    private static final double SECONDS_PER_TICK = 0.05D;

    private static final AttachmentScreenTimeline TIMELINE = new AttachmentScreenTimeline();

    /** The walking, sprinting and jump layer composed over the screen pose. */
    private static final AttachmentScreenLocomotion LOCOMOTION = new AttachmentScreenLocomotion();

    /** Clips already reported as missing, so a weapon without them does not log every frame. */
    private static final Set<String> MISSING = ConcurrentHashMap.newKeySet();

    private static WeaponItem weapon;

    private AttachmentScreenVisuals() {
    }

    /**
     * Starts the opening clip for a weapon.
     *
     * @param item the weapon that will be customized
     */
    public static synchronized void open(WeaponItem item) {
        weapon = item;
        TIMELINE.open(animation(AttachmentScreenClips.START), animation(AttachmentScreenClips.LOOP),
                animation(AttachmentScreenClips.END));
        // The locomotion layer binds the weapon's own locomotion clips - the same ones the gameplay layer uses - plus the
        // optional dedicated airborne clips: the jump ladder and the off-ground pose. Nothing here is configured per weapon: a
        // pack that authors them gets the sequence, and one that does not keeps its gait.
        AnimationFile movement = movementFile();
        LOCOMOTION.bind(movement, jumpClip(AttachmentScreenClips.JUMP_START),
                jumpClip(AttachmentScreenClips.JUMP_LOOP), jumpClip(AttachmentScreenClips.JUMP_END),
                jumpClip(AttachmentScreenClips.OFF_GROUND));
    }

    /**
     * Continues the locomotion phase the drawn weapon's own controller is at.
     *
     * <p>Call it right after {@link #open(WeaponItem)}: the screen's gait then starts in the same state and at the same phase
     * as the gameplay gait it replaces, so opening and closing the screen cannot step the weapon root.</p>
     *
     * @param timeline the held weapon's locomotion timeline, may be {@code null}
     */
    public static synchronized void carryLocomotionFrom(MovementLayer.Timeline timeline) {
        LOCOMOTION.syncLocomotion(timeline);
    }

    /**
     * Plays the optional inspection pose of one slot; it returns to the loop when it ends.
     *
     * @param item the weapon being customized
     * @param slot the selected connector's slot name
     */
    public static synchronized void playSlotPose(WeaponItem item, String slot) {
        weapon = item;
        String clip = AttachmentScreenClips.slot(slot);
        if (clip == null) {
            return;
        }
        TIMELINE.playSlot(animation(clip));
    }

    /** Starts the closing clip; the pose is handed back to gameplay when it finishes. */
    public static synchronized void close() {
        TIMELINE.close();
    }

    /**
     * Advances playback by one client tick.
     *
     * @param deltaSeconds the elapsed time, in seconds
     */
    public static synchronized void clientTick(double deltaSeconds) {
        clientTick(deltaSeconds, MovementState.STILL);
    }

    /**
     * Advances the screen's own clips and the locomotion layer by one client tick.
     *
     * <p>The movement is the same stabilised sample the gameplay controllers consume, so the gait cannot run at a different
     * speed, in a different phase or with a different airborne flag from the weapon in the other hand.</p>
     *
     * @param deltaSeconds the elapsed time, in seconds
     * @param movement     the local player's movement this tick, may be {@code null} for "not moving"
     */
    public static synchronized void clientTick(double deltaSeconds, MovementState movement) {
        TIMELINE.tick(deltaSeconds);
        LOCOMOTION.tick(movement, deltaSeconds);
    }

    /**
     * @param hand        the hand being drawn
     * @param item        the weapon being drawn
     * @param partialTick the frame's partial tick
     * @return the screen pose, or {@code null} when the screen is not driving this hand
     */
    public static synchronized WeaponPose poseFor(InteractionHand hand, WeaponItem item, float partialTick) {
        return poseFor(hand, item, partialTick, null);
    }

    /**
     * The pose the screen draws this frame.
     *
     * @param hand        the hand being drawn
     * @param item        the weapon being drawn
     * @param partialTick the frame's partial tick
     * @param fallback    the <em>current</em> gameplay pose: the fade source of the sequence's first frame and the fade target
     *                    of the closing hand-off. It is read every frame, never cached, so the hand-off can never ease into a
     *                    stale snapshot
     * @return the screen pose, or {@code null} when the screen is not driving this hand
     */
    public static synchronized WeaponPose poseFor(InteractionHand hand, WeaponItem item, float partialTick,
                                                  WeaponPose fallback) {
        if (hand != InteractionHand.MAIN_HAND || weapon == null || !TIMELINE.isActive()) {
            return null;
        }
        if (item == null || !sameWeapon(weapon, item)) {
            return null;
        }
        double offset = partialTick * SECONDS_PER_TICK;
        WeaponPose screenPose = TIMELINE.pose(fallback, offset);
        if (screenPose == null) {
            return null;
        }
        // The gait and the jump are composed over the screen pose, in authored space: the grip composition below still runs
        // once, on the composed pose, exactly like every gameplay clip.
        return LOCOMOTION.compose(screenPose, offset);
    }

    /**
     * Resolves how much of every arm channel the screen clips drawn this frame actually move.
     *
     * <p>While a cross-fade runs, both the outgoing and the incoming clip are reported, so a channel only one of them keys
     * keeps its coverage for the whole transition instead of being pulled back to the grip base for a few frames.</p>
     *
     * @param partialTick the frame's partial tick
     * @return the additive influence, {@link BoneInfluence#NONE} when nothing is drawn
     */
    public static synchronized BoneInfluence influence(float partialTick) {
        if (!TIMELINE.isActive()) {
            return BoneInfluence.NONE;
        }
        double offset = partialTick * SECONDS_PER_TICK;
        // Both layers are on screen: a channel the jump clip moves has to be reported, or the grip composition would treat the
        // jump's arm pose as "the clip does not animate this" and pull the arm back to the base.
        return TIMELINE.influence(offset).union(LOCOMOTION.influence(offset)).armsOnly();
    }

    /**
     * How much of the screen's authored hand placement the drawn pose must carry this frame.
     *
     * <p>One while the screen's own clips own the pose, zero once the arm has been handed back to the gameplay pose, and
     * a ramp between the two. The first-person pass overlays the authored arm channels over the composed pose with this
     * weight, which is what lets the hand keyframes the creator authored reach the drawn hands instead of the composition
     * falling back to the weapon's rest pose.</p>
     *
     * @param partialTick the frame's partial tick
     * @return the weight in {@code [0, 1]}, {@code 0} when the screen is not driving the hand
     */
    public static synchronized float handsWeight(float partialTick) {
        if (!TIMELINE.isActive()) {
            return 0.0F;
        }
        return TIMELINE.handsWeight(partialTick * SECONDS_PER_TICK);
    }

    /** @return whether the screen currently owns the main-hand pose. */
    public static synchronized boolean isActive() {
        return weapon != null && TIMELINE.isActive();
    }

    /** @return the clip currently being played, or {@code null}; for diagnostics. */
    public static synchronized String currentClip() {
        return TIMELINE.isActive() ? TIMELINE.clipName() : null;
    }

    /** Drops the pose and forgets the weapon, e.g. when the world unloads or the held weapon changes. */
    public static synchronized void reset() {
        TIMELINE.stop();
        LOCOMOTION.reset();
        weapon = null;
    }

    /**
     * Resolves one reserved clip of the customized weapon.
     *
     * @param clip the clip name
     * @return the clip, or {@code null} when the weapon does not author it (reported once)
     */
    private static BedrockAnimation animation(String clip) {
        if (weapon == null || clip == null) {
            return null;
        }
        WeaponDisplay display = WeaponDisplayCache.instance()
                .get(weapon.pack(), weapon.definition()).orElse(null);
        if (display == null || display.animations() == null) {
            reportMissing("no animation resource", clip);
            return null;
        }
        Optional<BedrockAnimation> animation =
                WeaponAnimationCache.instance().animation(weapon.pack(), display.animations(), clip);
        if (animation.isEmpty()) {
            reportMissing(display.animations().asString(), clip);
            return null;
        }
        return animation.get();
    }

    /**
     * @return the weapon's locomotion clips (its own animation document plus the reusable libraries), or {@code null}
     */
    private static AnimationFile movementFile() {
        if (weapon == null) {
            return null;
        }
        WeaponDisplay display = WeaponDisplayCache.instance()
                .get(weapon.pack(), weapon.definition()).orElse(null);
        com.arg_studios.arg_weaponry.weapon.ResourceId primary = display == null ? null : display.animations();
        return ReusableAnimations.resolve(weapon.pack(), weapon.definition(), primary).orElse(null);
    }

    /**
     * Resolves one of the reserved airborne clips by suffix, so a pack may author them under its own prefix.
     *
     * @param suffix one of {@link AttachmentScreenClips#AIRBORNE_CLIPS}
     * @return the clip, or {@code null} when the weapon authors none (the jump then keeps the locomotion pose)
     */
    private static BedrockAnimation jumpClip(String suffix) {
        AnimationFile file = movementFile();
        if (file == null) {
            return null;
        }
        // These are optional content, so a weapon that authors none of them is not reported: the jump simply keeps the
        // locomotion pose, which is the documented graceful degradation.
        return AttachmentScreenClips.jumpClip(file.animations(), suffix);
    }

    private static boolean sameWeapon(WeaponItem first, WeaponItem second) {
        return first == second || (first.packId().equals(second.packId())
                && first.definition() == second.definition());
    }

    private static void reportMissing(String resource, String clip) {
        if (MISSING.add(resource + "#" + clip)) {
            Constants.LOG.info("[ARG] The weapon does not author the attachment screen clip '{}' in {}; the sequence"
                    + " continues without it", clip, resource);
        }
    }

    /** Forgets the reported clips; called on a resource reload. */
    public static void invalidate() {
        MISSING.clear();
    }
}
