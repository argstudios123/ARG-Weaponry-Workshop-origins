package com.arg_studios.arg_weaponry.weapon.animation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * The pure clock side of the Blockbench effect keyframes: which cues an animation has just reached, and the single
 * place a playing clip reports them to.
 *
 * <h2>Why a sink</h2>
 * <p>Every playback path - the gameplay animation controller, the attachment screen timeline, the locomotion layer and
 * the aiming layer - advances a clip's clock once per tick. Each of them calls {@link #advance(BedrockAnimation, double,
 * double, boolean)} with the clip it is playing and the clock before and after the tick, so a cue is reached whichever
 * animation carries it. No animation name appears here, and none appears at the sink: a new animation with keyframes
 * works the moment it is played.</p>
 *
 * <h2>Timing rules (identical for sounds, particles and instructions)</h2>
 * <ul>
 *     <li>A cue fires when the clock crosses its time: {@code from < time <= to}.</li>
 *     <li>The first tick of a clip is reported with {@code from = }{@value #BEFORE_START}, so a keyframe authored at
 *     {@code 0.0} fires when the clip starts.</li>
 *     <li>A looping clip fires its cues again on every loop: when the clock wraps, the cues after the previous time
 *     and the cues up to the new time both fire, once each.</li>
 *     <li>A one-shot clip fires a keyframe on its last frame once, and never again: the clip stops at its length and
 *     reports nothing further.</li>
 *     <li>A clip that is not advancing - paused, faded out, replaced, interrupted - reports nothing, so its remaining
 *     cues never fire. Starting any clip again starts from {@value #BEFORE_START}.</li>
 *     <li>An advance longer than a whole loop fires every cue exactly once rather than several times.</li>
 * </ul>
 *
 * <p>This class knows nothing about Minecraft: the listener is installed by the client, and with no listener installed
 * (as in a headless test or on a dedicated server) the cues are computed and dropped, never played.</p>
 */
public final class AnimationKeyframes {

    /**
     * The clock value reported for the tick a clip starts: before its first frame, so keyframes at {@code 0.0} are
     * reached. A real clock never goes below zero, so this cannot collide with one.
     */
    public static final double BEFORE_START = -1.0;

    /** Receives the cues of a playing animation, in time order, as the animation reaches them. */
    public interface Listener {

        /**
         * @param animation the animation that was playing
         * @param cue       the sound keyframe that was reached
         */
        void onSound(BedrockAnimation animation, AnimationKeyframe.Sound cue);

        /**
         * @param animation the animation that was playing
         * @param cue       the particle keyframe that was reached
         */
        void onParticle(BedrockAnimation animation, AnimationKeyframe.Particle cue);

        /**
         * @param animation the animation that was playing
         * @param cue       the instruction keyframe that was reached
         */
        void onInstruction(BedrockAnimation animation, AnimationKeyframe.Instruction cue);
    }

    private static volatile Listener listener;

    private AnimationKeyframes() {
    }

    /**
     * Installs the listener that plays keyframes. Called by the client once it can play sounds and spawn particles.
     *
     * @param next the listener, or {@code null} to forget the current one
     */
    public static void listen(Listener next) {
        listener = next;
    }

    /** @return the installed listener, or {@code null} when nothing is installed. */
    public static Listener listener() {
        return listener;
    }

    /**
     * Reports the cues one tick of a playing clip has just reached.
     *
     * @param animation   the clip being played, or {@code null} when nothing is playing
     * @param fromSeconds the clip's clock before the tick, or {@link #BEFORE_START} when the clip just started
     * @param toSeconds   the clip's clock after the tick
     * @param looped      whether the clip loops; its last frame then leads back to its first
     */
    public static void advance(BedrockAnimation animation, double fromSeconds, double toSeconds, boolean looped) {
        if (animation == null || !animation.hasKeyframes()) {
            return;
        }
        Listener target = listener;
        if (target == null) {
            return;
        }
        double to = Double.isFinite(toSeconds) ? Math.max(0.0, toSeconds) : 0.0;
        double from = Double.isFinite(fromSeconds) ? Math.max(BEFORE_START, fromSeconds) : BEFORE_START;
        for (AnimationKeyframe.Sound cue : crossedSounds(animation, from, to, looped)) {
            target.onSound(animation, cue);
        }
        for (AnimationKeyframe.Particle cue : crossedParticles(animation, from, to, looped)) {
            target.onParticle(animation, cue);
        }
        for (AnimationKeyframe.Instruction cue : crossedInstructions(animation, from, to, looped)) {
            target.onInstruction(animation, cue);
        }
    }

    /**
     * @param animation the clip
     * @param from      the clock before the tick, or {@link #BEFORE_START}
     * @param to        the clock after the tick
     * @param looped    whether the clip loops
     * @return the sound keyframes reached during the tick, in time order
     */
    public static List<AnimationKeyframe.Sound> crossedSounds(BedrockAnimation animation, double from, double to,
                                                              boolean looped) {
        if (animation == null) {
            return List.of();
        }
        return crossed(animation.soundCues(), AnimationKeyframe.Sound::timeSeconds, from, to, looped,
                animation.lengthSeconds());
    }

    /**
     * @param animation the clip
     * @param from      the clock before the tick, or {@link #BEFORE_START}
     * @param to        the clock after the tick
     * @param looped    whether the clip loops
     * @return the particle keyframes reached during the tick, in time order
     */
    public static List<AnimationKeyframe.Particle> crossedParticles(BedrockAnimation animation, double from, double to,
                                                                    boolean looped) {
        if (animation == null) {
            return List.of();
        }
        return crossed(animation.particleCues(), AnimationKeyframe.Particle::timeSeconds, from, to, looped,
                animation.lengthSeconds());
    }

    /**
     * @param animation the clip
     * @param from      the clock before the tick, or {@link #BEFORE_START}
     * @param to        the clock after the tick
     * @param looped    whether the clip loops
     * @return the instruction keyframes reached during the tick, in time order
     */
    public static List<AnimationKeyframe.Instruction> crossedInstructions(BedrockAnimation animation, double from,
                                                                         double to, boolean looped) {
        if (animation == null) {
            return List.of();
        }
        return crossed(animation.instructionCues(), AnimationKeyframe.Instruction::timeSeconds, from, to, looped,
                animation.lengthSeconds());
    }

    private static <T> List<T> crossed(List<T> cues, ToDoubleFunction<T> time, double from, double to, boolean looped,
                                       double length) {
        List<T> reached = new ArrayList<>();
        if (cues.isEmpty()) {
            return reached;
        }

        // A whole loop (or more) in one advance: every cue is reached once, never twice. The first tick of a clip is not
        // such an advance - its clock starts at BEFORE_START rather than at a real time - so it is judged by the
        // ordinary rule and fires only the cues up to where the clip has actually reached.
        if (looped && from >= 0.0 && length > 0.0 && to - from >= length) {
            for (T cue : cues) {
                if (time.applyAsDouble(cue) <= length) {
                    reached.add(cue);
                }
            }
            return reached;
        }

        boolean wrapped = looped && to < from;
        for (T cue : cues) {
            double at = time.applyAsDouble(cue);
            if (!looped && at > length) {
                // A one-shot clip never reaches past its last frame.
                continue;
            }
            if (wrapped) {
                if (at > from || at <= to) {
                    reached.add(cue);
                }
            } else if (at > from && at <= to) {
                reached.add(cue);
            }
        }
        return reached;
    }
}
