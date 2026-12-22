package com.arg_studios.arg_weaponry.attachment.client.animation;

import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneInfluence;
import com.arg_studios.arg_weaponry.weapon.animation.LoopMode;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponAnimationController;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponTransition;

import java.util.List;

/**
 * The lifecycle of the attachment screen's reserved clips: Start plays once, hands over to Loop, Loop keeps looping, End
 * plays once and hands the arm back to the gameplay pose.
 *
 * <h2>Why this is a separate, pure object</h2>
 * <p>{@link AttachmentScreenVisuals} is the Minecraft-facing side: it resolves the clips of the held weapon, reports missing
 * ones and reads the partial tick. Everything that decides <em>which</em> clip plays and <em>how</em> one clip becomes the
 * next lives here, with no Minecraft type in sight, so the whole sequence - every transition boundary, an interrupted
 * transition and a missing clip - is asserted headlessly against the shipped clips instead of being trusted.</p>
 *
 * <h2>The sequence</h2>
 * <ol>
 *   <li><strong>Start</strong> - played once. The first drawn frame fades in from the gameplay pose, so opening the screen
 *   cannot step the weapon either.</li>
 *   <li><strong>Loop</strong> - starts with a short cross-fade from Start's final frame and then loops; nothing restarts it
 *   while the screen stays open.</li>
 *   <li><strong>Slot</strong> - an optional authored pose for the selected slot, played once and followed by Loop. Asking for
 *   the clip that is already playing is a no-op, so an ordinary GUI update cannot restart it.</li>
 *   <li><strong>End</strong> - played once, entered with a cross-fade from whatever was on screen, including a close during
 *   Start, Loop or a slot pose.</li>
 *   <li><strong>Hand-off</strong> - the last screen pose fades into the <em>current</em> gameplay pose, which the caller
 *   supplies on every frame, so a snapshot cannot go stale; the screen owns the pose only until the fade ends.</li>
 * </ol>
 *
 * <h2>Cross-fades</h2>
 * <p>Every clip change goes through {@link WeaponTransition} - the project's existing cross-fade - which blends from the pose
 * that was actually on screen. The outgoing clip is remembered for the length of the fade so the additive coverage of both
 * clips is reported, and a channel the outgoing clip keys cannot be dropped for the fade's duration. Position, rotation and
 * scale are blended by {@link com.arg_studios.arg_weaponry.weapon.animation.WeaponPoseBlend}, which slerps rotations and
 * interpolates scale per axis, so an authored stretch is preserved through every transition.</p>
 *
 * <p>Pure: no clock, no renderer, no Minecraft type. Time in, pose out.</p>
 */
public final class AttachmentScreenTimeline {

    /** The default length of a clip cross-fade: longer than a tick, short enough not to delay the sequence. */
    public static final double DEFAULT_FADE_SECONDS = 0.12D;

    /** The most a single tick may contribute to the hand ramp, the same clamp the animation controller applies. */
    private static final double MAX_TICK_SECONDS = 0.25D;

    /** What the timeline is doing. */
    public enum State {
        /** Nothing is drawn; the ordinary gameplay pose owns the weapon. */
        INACTIVE,
        /** The opening clip is playing once. */
        START,
        /** The customization pose is looping. */
        LOOP,
        /** The selected slot's authored pose is playing once. */
        SLOT,
        /** The closing clip is playing once. */
        END,
        /** The closing clip is over and the gameplay pose is taking the arm back. */
        HANDOFF,
        /** A clip is finished and no successor exists; its final pose is held so the screen still has a pose. */
        HOLD
    }

    private final WeaponAnimationController controller = new WeaponAnimationController();
    private final WeaponTransition fade = new WeaponTransition();

    /**
     * The ramp of the screen's authored hand placement.
     *
     * <p>While one of the screen's own clips owns the pose the hands are the frames that clip authors, and the ramp is at
     * one. It rises from zero over the opening cross-fade - so the arm leaves the pose it was drawn with and lands on the
     * clip's first keyframe instead of jumping to it - and falls back to zero over the closing hand-off, where the
     * gameplay pose, and with it the grip's own placement, takes the arm back.</p>
     */
    private final com.arg_studios.arg_weaponry.weapon.grip.GripPoseBlend handsRamp =
            new com.arg_studios.arg_weaponry.weapon.grip.GripPoseBlend();

    /** The previous tick's hand weight, so the ramp is continuous inside a tick and not a staircase. */
    private float previousHandsWeight;

    /** The last tick length, the base of the sub-tick interpolation of the hand ramp. */
    private double tickSeconds = 0.05D;

    private State state = State.INACTIVE;
    private BedrockAnimation startClip;
    private BedrockAnimation loopClip;
    private BedrockAnimation endClip;
    private BedrockAnimation current;
    private BedrockAnimation outgoing;
    private double outgoingTime;
    private boolean outgoingHolds;
    private boolean opening;
    private double fadeSeconds = DEFAULT_FADE_SECONDS;
    private WeaponPose lastScreenPose;
    /**
     * Starts the sequence for one weapon.
     *
     * <p>A weapon that authors no Start clip begins on Loop, and one that authors neither is simply inactive: the screen then
     * draws the ordinary gameplay pose and nothing here can break.</p>
     *
     * @param start the opening clip, may be {@code null}
     * @param loop  the looping customization clip, may be {@code null}
     * @param end   the closing clip, may be {@code null}
     * @return {@code true} when the screen owns the pose afterwards
     */
    public boolean open(BedrockAnimation start, BedrockAnimation loop, BedrockAnimation end) {
        stop();
        startClip = start;
        loopClip = loop;
        endClip = end;
        if (play(start, State.START)) {
            opening = true;
            return true;
        }
        if (play(loop, State.LOOP)) {
            opening = true;
            return true;
        }
        return false;
    }

    /**
     * Plays the optional authored pose of one slot; it is followed by Loop when it ends.
     *
     * <p>Asking for the clip that is already playing is deliberately a no-op: a GUI that re-sends its selection on an
     * ordinary update must not restart the animation.</p>
     *
     * @param slot the slot clip, may be {@code null} when the weapon authors none
     * @return {@code true} when the slot pose is playing afterwards
     */
    public boolean playSlot(BedrockAnimation slot) {
        if (slot == null || state == State.END || state == State.HANDOFF) {
            return false;
        }
        if (slot == current && controller.isPlaying()) {
            // The clip is already playing: keep its phase. A GUI that re-sends its selection, or a slot pose that happens to
            // name the clip that owns the pose, must never restart it.
            return true;
        }
        return play(slot, State.SLOT);
    }

    /**
     * Starts the closing clip, or the hand-off when the weapon authors none.
     *
     * <p>Closing during Start, Loop or a slot pose is the same operation: whatever is on screen is the pose the closing clip
     * fades from, so the same code covers every interruption.</p>
     */
    public void close() {
        opening = false;
        if (state == State.INACTIVE || state == State.END || state == State.HANDOFF) {
            return;
        }
        if (!play(endClip, State.END)) {
            beginHandOff();
        }
    }

    /**
     * Advances playback and the cross-fade by one client tick.
     *
     * @param deltaSeconds the tick length in seconds; non-finite and non-positive values do nothing
     */
    public void tick(double deltaSeconds) {
        if (state == State.INACTIVE) {
            return;
        }
        double delta = Double.isFinite(deltaSeconds) ? Math.max(0.0D, Math.min(MAX_TICK_SECONDS, deltaSeconds)) : 0.0D;
        if (delta > 0.0D) {
            tickSeconds = delta;
        }
        advanceHandsRamp(delta);
        fade.advance(deltaSeconds);
        if (state == State.HANDOFF) {
            if (!fade.isActive()) {
                stop();
            }
            return;
        }
        if (state == State.HOLD) {
            return;
        }
        controller.tick(deltaSeconds);
        if (!controller.isFinished()) {
            return;
        }
        switch (state) {
            case START, SLOT -> {
                if (!play(loopClip, State.LOOP)) {
                    // No loop clip to hand over to: hold the final pose rather than dropping the screen's ownership.
                    state = State.HOLD;
                }
            }
            case END -> beginHandOff();
            default -> {
                // Loop never finishes.
            }
        }

    }

    /**
     * The pose the screen draws this frame, or {@code null} when the screen no longer owns the weapon.
     *
     * @param fallback      the current gameplay pose, used as the fade source on the first frame of the sequence and as the
     *                      fade target of the final hand-off; may be {@code null} when the caller has none
     * @param offsetSeconds the frame's sub-tick offset in seconds, the same unit {@code WeaponAnimationController} samples in
     * @return the pose to draw, or {@code null} when the screen is inactive
     */
    public WeaponPose pose(WeaponPose fallback, double offsetSeconds) {
        if (state == State.INACTIVE) {
            return null;
        }
        if (state == State.HANDOFF) {
            WeaponPose target = fallback != null ? fallback : lastScreenPose;
            return target == null ? null : fade.apply(target, offsetSeconds);
        }
        if (opening && !fade.isActive() && fallback != null) {
            // The first frame of the sequence fades in from the pose the player was already looking at. The gameplay clip is
            // not this timeline's clip, so only the screen clip contributes coverage for this one fade.
            startFade(fallback, null, 0.0, false);
            opening = false;
        }
        WeaponPose sampled = controller.poseAt(offsetSeconds);
        if (sampled == null) {
            return null;
        }
        WeaponPose blended = fade.apply(sampled, offsetSeconds);
        WeaponPose result = blended == null ? sampled : blended;
        lastScreenPose = result;
        return result;
    }

    /**
     * The authored coverage of this frame, including the clip a running fade is leaving.
     *
     * <p>The additive grip composition needs to know which channels a clip actually moves. During a cross-fade two clips are
     * on screen, so both have to be reported: a channel only the outgoing clip keys would otherwise lose its coverage for the
     * fade and be pulled back to the grip base - a pop in the middle of a transition that is otherwise smooth.</p>
     *
     * @param offsetSeconds the frame's sub-tick offset in seconds
     * @return the coverage, {@link BoneInfluence#NONE} when nothing is drawn
     */
    public BoneInfluence influence(double offsetSeconds) {
        if (state == State.INACTIVE) {
            return BoneInfluence.NONE;
        }
        BoneInfluence coverage = state == State.HANDOFF ? BoneInfluence.NONE
                : coverageOf(current, controller.sampledTime(offsetSeconds), holdsToClipEnd(state));
        if (fade.isActive() && outgoing != null && outgoing != current) {
            coverage = coverage.union(coverageOf(outgoing, outgoingTime, outgoingHolds));
        }
        return coverage.armsOnly();
    }

    /** @return whether the screen currently owns the main-hand pose. */
    public boolean isActive() {
        return state != State.INACTIVE;
    }

    /**
     * How much of the screen's authored hand placement the drawn pose must carry this frame.
     *
     * <p>One while one of the screen's own clips owns the pose - the hands are then exactly the frames that clip keys -
     * and zero once the screen hands the arm back to the gameplay pose, so the grip's own placement takes the arm over
     * again. Between the two it is a ramp, so entering the opening clip and leaving the closing one both blend instead of
     * jumping, and the ramp is interpolated across the tick so it is a slope and not a staircase.</p>
     *
     * @param offsetSeconds the frame's sub-tick offset in seconds
     * @return the weight in {@code [0, 1]}
     */
    public float handsWeight(double offsetSeconds) {
        if (state == State.INACTIVE) {
            return 0.0F;
        }
        float current = handsRamp.weight();
        if (!(tickSeconds > 0.0D) || !Double.isFinite(offsetSeconds)) {
            return current;
        }
        double fraction = Math.max(0.0D, Math.min(1.0D, offsetSeconds / tickSeconds));
        return (float) (previousHandsWeight + (current - previousHandsWeight) * fraction);
    }

    /**
     * Moves the hand ramp one tick towards the state it belongs to: one while a screen clip owns the pose, zero while the
     * screen is handing the arm back.
     *
     * @param deltaSeconds the tick length, already clamped
     */
    private void advanceHandsRamp(double deltaSeconds) {
        previousHandsWeight = handsRamp.weight();
        boolean wanted = state != State.INACTIVE && state != State.HANDOFF;
        handsRamp.advance(deltaSeconds, wanted, fadeSeconds, fadeSeconds);
    }

    /** @return what the timeline is doing, for diagnostics and tests. */
    public State state() {
        return state;
    }

    /** @return the clip the controller is playing, or {@code null}; for diagnostics. */
    public String clipName() {
        return current == null ? null : current.name();
    }

    /** @return whether a cross-fade is running right now; for diagnostics and tests. */
    public boolean isFading() {
        return fade.isActive();
    }

    /** @return the last screen pose handed out, or {@code null}; for diagnostics and tests. */
    public WeaponPose lastScreenPose() {
        return lastScreenPose;
    }

    /** Overrides the cross-fade length; a non-positive or non-finite value restores the default. */
    public void setFadeSeconds(double seconds) {
        fadeSeconds = Double.isFinite(seconds) && seconds > 0.0 ? seconds : DEFAULT_FADE_SECONDS;
    }

    /** Drops the sequence, the fade and the remembered pose. */
    public void stop() {
        controller.stop();
        fade.clear();
        // Nothing of the screen's hand placement survives a stop: a weapon switch, leaving the world or a screen that closed
        // early must not leave the hands on a frame of a clip that is no longer playing.
        handsRamp.reset();
        previousHandsWeight = 0.0F;
        state = State.INACTIVE;
        startClip = null;
        loopClip = null;
        endClip = null;
        current = null;
        outgoing = null;
        outgoingTime = 0.0;
        outgoingHolds = false;
        opening = false;
        lastScreenPose = null;
    }

    /**
     * Starts one clip, cross-fading from the pose that is on screen.
     *
     * @return {@code true} when the clip exists and is playing afterwards
     */
    private boolean play(BedrockAnimation animation, State next) {
        if (animation == null) {
            return false;
        }
        double time = 0.0;
        boolean holds = next != State.LOOP;
        if (lastScreenPose != null) {
            // The outgoing clip is remembered for the fade's whole length: its coverage has to be part of this frame's
            // ownership or a channel only it keys would drop to the grip base mid-fade.
            if (current != null) {
                time = controller.sampledTime(0.0);
            }
            startFade(lastScreenPose, current, time, holdsToClipEnd(state));
        }
        controller.play(animation, holds ? LoopMode.ONCE : LoopMode.LOOP);
        current = animation;
        state = next;
        return true;
    }

    /** Records the pose a fade starts from and the clip it belongs to, then starts the fade. */
    private void startFade(WeaponPose from, BedrockAnimation outgoingClip, double outgoingTimeSeconds,
                           boolean outgoingHoldsToClipEnd) {
        fade.start(from, fadeSeconds);
        outgoing = outgoingClip;
        outgoingTime = outgoingTimeSeconds;
        outgoingHolds = outgoingHoldsToClipEnd;
    }

    /**
     * Ends the closing clip: its final pose is held and faded into the gameplay pose the caller supplies on every frame.
     */
    private void beginHandOff() {
        WeaponPose from = lastScreenPose != null ? lastScreenPose : controller.poseAt(0.0);
        BedrockAnimation finished = current;
        double time = controller.sampledTime(0.0);
        startFade(from, finished, time, true);
        state = State.HANDOFF;
        current = finished;
        controller.stop();
    }

    /** @return the coverage of one clip at one time, before the arm restriction. */
    private static BoneInfluence coverageOf(BedrockAnimation animation, double timeSeconds, boolean holds) {
        if (animation == null) {
            return BoneInfluence.NONE;
        }
        return BoneInfluence.of(List.of(new BoneInfluence.Track(animation, timeSeconds, 1.0F, holds)));
    }

    /** @return whether a track that stops keying before the clip ends is authored to hold its last pose */
    private static boolean holdsToClipEnd(State state) {
        return state != State.LOOP;
    }
}
