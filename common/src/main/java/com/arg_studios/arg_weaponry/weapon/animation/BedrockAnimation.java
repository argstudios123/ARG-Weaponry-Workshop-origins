package com.arg_studios.arg_weaponry.weapon.animation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One named animation of a Bedrock animation document.
 *
 * <p>The name is preserved exactly as written, including its prefix (for example
 * {@code anim.model.idle}): no prefix stripping, normalisation or aliasing happens anywhere.</p>
 *
 * <h2>Effect keyframes</h2>
 * <p>Besides its bone animation an animation may carry Blockbench effect keyframes: {@code sound_effects}
 * ({@link #soundCues()}), {@code particle_effects} ({@link #particleCues()}) and {@code timeline} instructions
 * ({@link #instructionCues()}). All three are optional, all three work in any animation - including animations
 * added later - and none of them affects the pose: they are timed events only. They are kept as immutable lists
 * ordered by the time at which the animation reaches them.</p>
 *
 * @param name             the animation name as written in the file
 * @param lengthSeconds    the declared {@code animation_length} in seconds
 * @param loopMode         the declared looping configuration, or {@code null} when the file omits
 *                         {@code loop} (an absent property is not the same as {@code "loop": false})
 * @param bones            the animated bones, keyed by bone name, in file order
 * @param soundCues        the {@code sound_effects} keyframes, ordered by time
 * @param particleCues     the {@code particle_effects} keyframes, ordered by time
 * @param instructionCues  the {@code timeline} keyframes, ordered by time
 */
public record BedrockAnimation(String name, double lengthSeconds, LoopMode loopMode,
                               Map<String, BoneAnimation> bones, List<AnimationKeyframe.Sound> soundCues,
                               List<AnimationKeyframe.Particle> particleCues,
                               List<AnimationKeyframe.Instruction> instructionCues) {

    public BedrockAnimation {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("An animation must have a name");
        }
        if (!Double.isFinite(lengthSeconds) || lengthSeconds < 0.0) {
            throw new IllegalArgumentException("Invalid animation length for '" + name + "': " + lengthSeconds);
        }
        if (bones == null) {
            throw new IllegalArgumentException("Animation '" + name + "' has no bone map");
        }
        bones = Collections.unmodifiableMap(new LinkedHashMap<>(bones));
        soundCues = copy(soundCues);
        particleCues = copy(particleCues);
        instructionCues = copy(instructionCues);
    }

    /**
     * Creates an animation without effect keyframes: the form every animation that declares no
     * {@code sound_effects}, {@code particle_effects} or {@code timeline} has, and the form the pose code and
     * existing callers construct.
     *
     * @param name          the animation name as written in the file
     * @param lengthSeconds the declared {@code animation_length} in seconds
     * @param loopMode      the declared looping configuration, or {@code null} when absent
     * @param bones         the animated bones, keyed by bone name, in file order
     */
    public BedrockAnimation(String name, double lengthSeconds, LoopMode loopMode, Map<String, BoneAnimation> bones) {
        this(name, lengthSeconds, loopMode, bones, List.of(), List.of(), List.of());
    }

    private static <T> List<T> copy(List<T> cues) {
        return cues == null || cues.isEmpty() ? List.of() : List.copyOf(cues);
    }

    /** @return {@code true} when this animation declares at least one effect keyframe of any kind. */
    public boolean hasKeyframes() {
        return !soundCues.isEmpty() || !particleCues.isEmpty() || !instructionCues.isEmpty();
    }

    /**
     * @param boneName the bone name as written in the animation file
     * @return the bone animation, or {@code null} when this animation does not animate that bone
     */
    public BoneAnimation bone(String boneName) {
        return bones.get(boneName);
    }

    /** @return {@code true} when the file declared {@code "loop": true}. */
    public boolean isLooping() {
        return loopMode == LoopMode.LOOP;
    }

    /** @return {@code true} when the file declared a {@code loop} property at all. */
    public boolean hasLoopSetting() {
        return loopMode != null;
    }

    /** @return the number of animated bones. */
    public int boneCount() {
        return bones.size();
    }
}
