package com.arg_studios.arg_weaponry.weapon.animation;

import com.arg_studios.arg_weaponry.weapon.ResourceId;

/**
 * One Blockbench effect keyframe of an animation: a sound, a particle or a timeline instruction.
 *
 * <h2>Optional content</h2>
 * <p>These are the {@code sound_effects}, {@code particle_effects} and {@code timeline} objects of a Bedrock animation
 * document. Nothing here is required: an animation that declares none behaves exactly as it always has, and the cues of
 * an animation are played the same way whichever animation carries them - no animation name is ever special-cased.</p>
 *
 * <h2>Times</h2>
 * <p>Every cue carries the time, in seconds, at which the animation reaches it. The cue fires when the clip's clock
 * crosses that time: once per loop on a looping clip, once in total for a keyframe on (or at) the last frame of a
 * one-shot clip. A clip that is not being played - faded out, replaced or stopped - fires nothing.</p>
 */
public final class AnimationKeyframe {

    /** The lowest pitch a sound cue plays at, Minecraft's own lower bound. */
    public static final float MIN_PITCH = 0.5F;

    /** The highest pitch a sound cue plays at, Minecraft's own upper bound. */
    public static final float MAX_PITCH = 2.0F;

    /** The loudest volume a sound cue plays at, the same bound the {@code sound} feature allows. */
    public static final float MAX_VOLUME = 2.0F;

    private AnimationKeyframe() {
    }

    /**
     * One sound keyframe: {@code "sound_effects": { "0.5": { "effect": "namespace:path" } }}.
     *
     * @param timeSeconds when the animation reaches it, in seconds
     * @param effect      the sound identifier exactly as written; resolved through the pack's {@code sounds.json} the
     *                    same way every other weapon sound id is
     * @param volume      the playback volume, {@code 0 .. }{@value #MAX_VOLUME}
     * @param pitch       the playback pitch, {@value #MIN_PITCH} .. {@value #MAX_PITCH}
     */
    public record Sound(double timeSeconds, ResourceId effect, float volume, float pitch) {

        public Sound {
            timeSeconds = finite(timeSeconds);
            volume = clamp(volume, 0.0F, MAX_VOLUME, 1.0F);
            pitch = clamp(pitch, MIN_PITCH, MAX_PITCH, 1.0F);
            if (effect == null) {
                throw new IllegalArgumentException("A sound keyframe needs an effect identifier");
            }
        }
    }

    /**
     * One particle keyframe: {@code "particle_effects": { "0.5": { "effect": "namespace:path" } }}.
     *
     * @param timeSeconds when the animation reaches it, in seconds
     * @param effect      the particle identifier exactly as written; registered like any resource-pack particle
     * @param locator     the authored {@code locator} bone name, an empty string when the keyframe names none
     * @param script      the authored {@code pre_effect_script} (the Molang "script" field), an empty string when none
     */
    public record Particle(double timeSeconds, ResourceId effect, String locator, String script) {

        public Particle {
            timeSeconds = finite(timeSeconds);
            locator = locator == null ? "" : locator.trim();
            script = script == null ? "" : script.trim();
            if (effect == null) {
                throw new IllegalArgumentException("A particle keyframe needs an effect identifier");
            }
        }
    }

    /**
     * One instruction keyframe: {@code "timeline": { "0.5": "sound namespace:path" }}.
     *
     * <p>The text is parsed by {@link AnimationInstructions}, which accepts a small, documented set of instructions and
     * never executes anything else: a timeline string from a pack file is data, never code.</p>
     *
     * @param timeSeconds when the animation reaches it, in seconds
     * @param text        the authored text, never {@code null}
     */
    public record Instruction(double timeSeconds, String text) {

        public Instruction {
            timeSeconds = finite(timeSeconds);
            text = text == null ? "" : text.trim();
        }
    }

    private static double finite(double seconds) {
        return Double.isFinite(seconds) ? Math.max(0.0, seconds) : 0.0;
    }

    /**
     * @param volume a declared volume
     * @return the volume clamped into {@code [0, }{@value #MAX_VOLUME}{@code ]}, 1.0 for a non-finite value
     */
    public static float volume(float volume) {
        return clamp(volume, 0.0F, MAX_VOLUME, 1.0F);
    }

    /**
     * @param pitch a declared pitch
     * @return the pitch clamped into {@code [}{@value #MIN_PITCH}{@code , }{@value #MAX_PITCH}{@code ]}, 1.0 for a
     *         non-finite value
     */
    public static float pitch(float pitch) {
        return clamp(pitch, MIN_PITCH, MAX_PITCH, 1.0F);
    }

    private static float clamp(float value, float minimum, float maximum, float fallback) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        return Math.max(minimum, Math.min(maximum, value));
    }
}
