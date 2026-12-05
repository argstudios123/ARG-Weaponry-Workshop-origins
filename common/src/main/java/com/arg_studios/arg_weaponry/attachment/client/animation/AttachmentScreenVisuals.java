package com.arg_studios.arg_weaponry.attachment.client.animation;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.client.render.WeaponDisplayCache;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.LoopMode;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationCache;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationController;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponTransition;
import net.minecraft.world.InteractionHand;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plays the attachment screen's authored clips on the held weapon.
 *
 * <h2>Not a second animation engine</h2>
 * <p>It owns one {@link WeaponAnimationController} - the project's only playback object - and resolves its clips through
 * {@link WeaponAnimationCache}, exactly like the development playback fixture and the gameplay controller do. It does
 * not touch {@code WeaponViewController}: while the screen is open the first-person pass prefers this pose, and when it
 * closes the gameplay controller simply continues from where its own clock already is.</p>
 *
 * <h2>States</h2>
 * <ol>
 *   <li><strong>start</strong> - the screen just opened; the opening clip plays once.</li>
 *   <li><strong>loop</strong> - the idle customization pose, looping while the screen stays open.</li>
 *   <li><strong>slot</strong> - an optional authored pose for the selected slot; it plays once and returns to the
 *   loop.</li>
 *   <li><strong>end</strong> - the screen closed; the return clip plays once and the pose is dropped.</li>
 * </ol>
 *
 * <p>A weapon that authors none of these clips never activates: {@link #poseFor} returns {@code null} and the ordinary
 * gameplay pose is drawn, so a pack without screen animations loses nothing and cannot break.</p>
 */
public final class AttachmentScreenVisuals {

    private static final WeaponAnimationController CONTROLLER = new WeaponAnimationController();

    /**
     * The cross-fade between two screen clips, and between the last screen clip and the gameplay pose.
     *
     * <p>The three clips are authored so that Start's last frame is Loop's first and Loop's last is End's first, but the
     * hand-over still happens on a client tick: the frame drawn just before the switch is up to one tick short of the
     * authored endpoint, so cutting to the next clip steps the weapon by that tick's worth of motion. The fade covers exactly
     * that gap, with a zero-velocity curve at both ends so it cannot introduce a step of its own.</p>
     */
    private static final WeaponTransition FADE = new WeaponTransition();

    /** The length of a screen-clip cross-fade: short enough not to delay the sequence, long enough to cover one tick. */
    private static final double FADE_SECONDS = 0.12D;

    /** The state in which the closing clip has finished and the arm is being handed back to the gameplay pose. */
    private static final String HANDOFF = "handoff";

    /** The last raw screen pose handed out, which is what the next clip fades in from. */
    private static WeaponPose lastPose;

    /** Clips already reported as missing, so a weapon without them does not log every frame. */
    private static final Set<String> MISSING = ConcurrentHashMap.newKeySet();

    private static WeaponItem weapon;
    private static String state = "";
    private static boolean closing;

    private AttachmentScreenVisuals() {
    }

    /**
     * Starts the opening clip for a weapon.
     *
     * @param item the weapon that will be customized
     */
    public static synchronized void open(WeaponItem item) {
        weapon = item;
        closing = false;
        state = "";
        FADE.clear();
        lastPose = null;
        if (play(AttachmentScreenClips.START)) {
            state = "start";
        } else {
            activateLoop();
        }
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
        if (clip == null || closing) {
            return;
        }
        if (play(clip)) {
            state = "slot";
        }
    }

    /** Starts the closing clip; the pose is dropped when it finishes. */
    public static synchronized void close() {
        closing = true;
        if (play(AttachmentScreenClips.END)) {
            state = "end";
        } else {
            reset();
        }
    }

    /**
     * Advances playback by one client tick.
     *
     * @param deltaSeconds the elapsed time, in seconds
     */
    public static synchronized void clientTick(double deltaSeconds) {
        if (weapon == null || state.isEmpty()) {
            return;
        }
        if (!FADE.advance(deltaSeconds) && HANDOFF.equals(state)) {
            // The hand-off to the gameplay pose is over: the gameplay controller owns the arm again.
            reset();
            return;
        }
        CONTROLLER.tick(deltaSeconds);
        if (!CONTROLLER.isFinished()) {
            return;
        }
        switch (state) {
            case "start", "slot" -> {
                if (!activateLoop()) {
                    state = "";
                }
            }
            case "end" -> beginHandOff();
            default -> {
                // The loop never finishes; nothing to do.
            }
        }
    }

    /**
     * Finishes the closing clip: the pose it drew is held and faded into the gameplay pose the caller supplies, so closing the
     * screen cannot step the arm or the weapon.
     */
    private static void beginHandOff() {
        FADE.start(lastPose, FADE_SECONDS);
        state = HANDOFF;
        closing = false;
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
     * The pose the screen draws this frame, faded from the previous screen clip and - once the closing clip has finished -
     * towards the gameplay pose.
     *
     * @param hand        the hand being drawn
     * @param item        the weapon being drawn
     * @param partialTick the frame's partial tick
     * @param fallback    the gameplay pose the screen hands the arm back to at the end of the closing clip, or {@code null}
     *                    when the caller has none (the closing fade then simply ends the screen's ownership)
     * @return the screen pose, or {@code null} when the screen is not driving this hand
     */
    public static synchronized WeaponPose poseFor(InteractionHand hand, WeaponItem item, float partialTick,
                                                  WeaponPose fallback) {
        if (hand != InteractionHand.MAIN_HAND || weapon == null || state.isEmpty()) {
            return null;
        }
        if (item == null || !sameWeapon(weapon, item)) {
            return null;
        }
        double offset = partialTick * 0.05D;
        if (HANDOFF.equals(state)) {
            if (fallback == null || lastPose == null) {
                return null;
            }
            return FADE.apply(fallback, offset);
        }
        WeaponPose current = CONTROLLER.poseAt(offset);
        if (current == null) {
            return null;
        }
        WeaponPose blended = FADE.apply(current, offset);
        WeaponPose result = blended == null ? current : blended;
        lastPose = result;
        return result;
    }

    /**
     * Resolves how much of every arm channel the screen clip that is being drawn actually moves on this frame.
     *
     * <p>This is the screen controller's counterpart of {@code WeaponViewController#influence}: the additive grip composition
     * is applied to the screen pose with the tracks of the <em>screen</em> clip, not the gameplay clip that happens to be
     * playing underneath. The start and end clips are declared {@code loop: true} in the shipped data but are played once
     * here, so the effective mode is what decides whether a track that stops keying early holds its last pose (one-shot) or
     * is released before the wrap (loop).</p>
     *
     * @param partialTick the frame's partial tick
     * @return the additive influence of the screen clip, {@link BoneInfluence#NONE} when nothing is drawn
     */
    public static synchronized BoneInfluence influence(float partialTick) {
        BedrockAnimation clip = CONTROLLER.clip();
        if (clip == null) {
            return BoneInfluence.NONE;
        }
        boolean holdsToClipEnd = CONTROLLER.effectiveLoopMode() != LoopMode.LOOP;
        return BoneInfluence.of(List.of(new BoneInfluence.Track(clip,
                CONTROLLER.sampledTime(partialTick * 0.05D), 1.0F, holdsToClipEnd))).armsOnly();
    }

    /** @return whether the screen currently owns the main-hand pose. */
    public static synchronized boolean isActive() {
        return weapon != null && !state.isEmpty();
    }

    /** @return the clip currently being played, or {@code null}; for diagnostics. */
    public static synchronized String currentClip() {
        return state.isEmpty() ? null : CONTROLLER.animationName();
    }

    /** Drops the pose and forgets the weapon, e.g. when the world unloads or the held weapon changes. */
    public static synchronized void reset() {
        CONTROLLER.stop();
        FADE.clear();
        lastPose = null;
        weapon = null;
        state = "";
        closing = false;
    }

    private static boolean activateLoop() {
        if (!play(AttachmentScreenClips.LOOP)) {
            return false;
        }
        state = "loop";
        return true;
    }

    private static boolean play(String clip) {
        if (weapon == null || clip == null) {
            return false;
        }
        Optional<BedrockAnimation> animation = resolve(clip);
        if (animation.isEmpty()) {
            return false;
        }
        LoopMode mode = AttachmentScreenClips.LOOP.equals(clip) ? LoopMode.LOOP : LoopMode.ONCE;
        // A clip change is a cross-fade, not a cut: the frame on screen is up to one tick short of the outgoing clip's
        // authored endpoint, and this covers exactly that gap. The first clip of a session has no previous pose, so it starts
        // on its own first frame.
        if (lastPose != null) {
            FADE.start(lastPose, FADE_SECONDS);
        }
        return CONTROLLER.play(animation.get(), mode);
    }

    private static Optional<BedrockAnimation> resolve(String clip) {
        WeaponDisplay display = WeaponDisplayCache.instance()
                .get(weapon.pack(), weapon.definition()).orElse(null);
        if (display == null || display.animations() == null) {
            reportMissing("no animation resource", clip);
            return Optional.empty();
        }
        Optional<BedrockAnimation> animation =
                WeaponAnimationCache.instance().animation(weapon.pack(), display.animations(), clip);
        if (animation.isEmpty()) {
            reportMissing(display.animations().asString(), clip);
        }
        return animation;
    }

    private static boolean sameWeapon(WeaponItem first, WeaponItem second) {
        return first == second || (first.packId().equals(second.packId())
                && first.definition() == second.definition());
    }

    private static void reportMissing(String resource, String clip) {
        if (MISSING.add(resource + "#" + clip)) {
            Constants.LOG.info("[ARG] The weapon does not author the attachment screen clip '{}' in {}; the ordinary"
                    + " pose is drawn instead", clip, resource);
        }
    }

    /** Forgets the reported clips; called on a resource reload. */
    public static void invalidate() {
        MISSING.clear();
    }
}
