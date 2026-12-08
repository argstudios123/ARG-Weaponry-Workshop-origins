package com.arg_studios.arg_weaponry.weapon.animation;

import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The global ADS offset: the optional {@code all_ads_offset} clip, a <em>fallback</em> for whatever pose the weapon is
 * playing while the player aims down sights.
 *
 * <h2>Why a separate layer</h2>
 * <p>The clip is not a weapon animation. It is a global correction for the animations that do not author the {@code ads_offset}
 * bone themselves, so it is composed over their pose instead of being played as one of them. That is also why it is detected
 * from the weapon's own animation document by name: a weapon that authors {@code all_ads_offset} (or
 * {@code anim.model.all_ads_offset}) gets the layer, and one that does not is untouched. No per-weapon registration exists or
 * is needed.</p>
 *
 * <h2>Exclusive per-clip ownership</h2>
 * <p>{@code ads_offset} is <em>owned</em> by any animation clip whose own authored data contains the bone (idle, walking,
 * running, reload, inspect, fire, draw, ... - whichever clips author the keyframes). While such a clip is the active
 * animation the global clip contributes <strong>nothing</strong> to the bone: the clip's position, rotation and scale are
 * preserved exactly, and the global is not added, not substituted and not blended in. The global offset only fills in for a
 * clip that authors no {@code ads_offset} at all. Ownership is read from the clip's bone list, never from whether the sampled
 * pose happens to hold a non-neutral transform, so an authored zero still owns the bone.</p>
 *
 * <h2>Composition, only for a clip that does not own the bone</h2>
 * <p>When the global offset does apply, only the {@code ads_offset} bone is written and any local channels present are kept,
 * with the global composed <em>after</em> them:</p>
 * <pre>
 *   rotation = q(local) * q(global * weight)          // quaternion product, never an Euler sum
 *   position = local + global * weight                // additive offset
 *   scale    = local * neutral(global, weight)        // multiplicative, relative to the neutral (1, 1, 1)
 * </pre>
 * <p>Rotations go through {@link WeaponPoseBlend#compose} and are scaled along the shortest arc by
 * {@link WeaponPoseBlend#scaleDelta}, the same reference-relative algebra the rest of the animation system uses. Scale is
 * multiplied relative to the neutral scale, never added. A local channel that is absent contributes the identity offset. The
 * function is pure over the pose it is given and never stores the result, so nothing accumulates across ticks.</p>
 *
 * <h2>Playback</h2>
 * <p>The clip has its own clock, advanced once per client tick and independent of every weapon controller: switching between
 * local animations never restarts it, and only a different weapon (a different clip object) does.</p>
 */
public final class GlobalAdsOffsetLayer {


    /** The reserved clip name, matched as a suffix so {@code anim.model.all_ads_offset} resolves too. */
    public static final String CLIP_SUFFIX = "all_ads_offset";

    /** The only bone the layer writes. */
    public static final String BONE = ModelBoneNames.ADS_OFFSET;

    /** Longest delta one tick may apply, the same clamp the animation controllers use. */
    private static final double MAX_DELTA_SECONDS = 0.25D;

    /** The bound clip, or {@code null} when the weapon authors none. */
    private static BedrockAnimation clip;

    /**
     * The animation document the bound clip came from (the weapon's own, merged with its reusable libraries), or
     * {@code null}. It is kept only so {@link #apply} can tell, per clip, whether the <em>active animation</em> authors the
     * {@code ads_offset} bone itself - ownership is a property of the clip's authored data, not of the sampled pose.
     */
    private static AnimationFile file;

    private static double clock;
    private static double previousClock;
    private static double tickSeconds = 0.05D;

    private GlobalAdsOffsetLayer() {
    }

    /**
     * @param file the weapon's animation document (its own, merged with its reusable libraries), may be {@code null}
     * @return the authored {@code all_ads_offset} clip, or {@code null} when the weapon authors none
     */
    public static BedrockAnimation resolve(AnimationFile file) {
        if (file == null || file.animations() == null) {
            return null;
        }
        Map<String, BedrockAnimation> animations = file.animations();
        BedrockAnimation exact = animations.get(CLIP_SUFFIX);
        if (exact != null) {
            return exact;
        }
        BedrockAnimation best = null;
        String bestName = null;
        for (Map.Entry<String, BedrockAnimation> entry : animations.entrySet()) {
            String name = entry.getKey();
            if (name == null || !name.endsWith("." + CLIP_SUFFIX)) {
                continue;
            }
            if (bestName == null || name.length() < bestName.length()) {
                best = entry.getValue();
                bestName = name;
            }
        }
        return best;
    }

    /**
     * Binds the clip and the weapon's animation document, then advances the clock by one client tick.
     *
     * @param animation     the weapon's {@code all_ads_offset} clip, may be {@code null}
     * @param animationFile the document the clip was resolved from (the weapon's own, merged with its libraries), may be
     *                      {@code null}; kept so {@link #apply} can resolve per-clip {@code ads_offset} ownership
     * @param deltaSeconds  the tick length in seconds
     */
    public static void tick(BedrockAnimation animation, AnimationFile animationFile, double deltaSeconds) {
        previousClock = clock;
        if (animation != clip) {
            // A different clip means a different weapon: its own authored track starts at its own frame zero. The same clip
            // keeps its phase, so switching local animations never restarts the global offset.
            clip = animation;
            clock = 0.0;
            previousClock = 0.0;
        }
        // The document tracks the clip even when the clip object is reused, so ownership is always resolved against the
        // weapon actually being drawn.
        file = animationFile;
        double delta = Double.isFinite(deltaSeconds) ? Math.max(0.0, Math.min(MAX_DELTA_SECONDS, deltaSeconds)) : 0.0;
        if (delta > 0.0) {
            tickSeconds = delta;
        }
        if (clip != null) {
            clock = wrap(clock + delta, clip.lengthSeconds());
        }
    }

    /**
     * Binds the clip without a document, so per-clip ownership cannot be resolved and the global offset applies to every
     * animation. Kept for callers (and tests) that only exercise the weight and timing.
     *
     * @param animation    the weapon's {@code all_ads_offset} clip, may be {@code null}
     * @param deltaSeconds the tick length in seconds
     */
    public static void tick(BedrockAnimation animation, double deltaSeconds) {
        tick(animation, null, deltaSeconds);
    }

    /** Forgets the bound clip, the document and the phase; used when the weapon or the world changes. */
    public static void reset() {
        clip = null;
        file = null;
        clock = 0.0;
        previousClock = 0.0;
    }

    /** @return the bound clip, or {@code null}; for diagnostics and tests. */
    public static BedrockAnimation clip() {
        return clip;
    }

    /** @return the animation document bound with the clip, or {@code null}; for diagnostics and tests. */
    public static AnimationFile file() {
        return file;
    }

    /**
     * @param document the weapon's animation document, may be {@code null}
     * @param clipName the name of the animation the displayed pose came from, may be {@code null}
     * @return {@code true} when that clip's authored data contains the {@code ads_offset} bone, so the clip owns the bone
     *         and the global offset must not touch it
     */
    public static boolean authorsAdsOffset(AnimationFile document, String clipName) {
        if (document == null || document.animations() == null || clipName == null || clipName.isBlank()) {
            return false;
        }
        BedrockAnimation animation = document.animations().get(clipName);
        return animation != null && animation.bone(BONE) != null;
    }

    /**
     * @param clipName the name of the animation the displayed pose came from, may be {@code null}
     * @return {@code true} when the active clip authors the {@code ads_offset} bone in the bound document
     */
    public static boolean authorsAdsOffset(String clipName) {
        return authorsAdsOffset(file, clipName);
    }

    /**
     * Composes the global ADS offset into a pose.
     *
     * <p><strong>Exclusive ownership.</strong> The global offset is a <em>fallback</em>. If the active animation - the clip
     * the pose was evaluated from, resolved from clip data - authors its own {@code ads_offset} keyframes, it owns the bone
     * and the global contributes <em>nothing</em>: the pose is returned untouched (the clip's position, rotation and scale
     * are preserved exactly - no add, no replace, no blend). Only an animation that authors no {@code ads_offset} at all
     * (idle, walking, running, any clip without the keyframes) receives the global offset, composed over its pose normally.
     * When no animation document is bound the ownership cannot be resolved and the global applies to every clip.</p>
     *
     * @param pose        the pose every local animation produced this frame, may be {@code null}
     * @param config      the weapon's {@code ads_constraint} block, may be {@code null} (the modifier then defaults to 1)
     * @param progress    the eased ADS progress in {@code [0, 1]}
     * @param partialTick the frame's sub-tick fraction, used to sample the clip between ticks
     * @return the pose with the global offset composed onto {@code ads_offset}, or {@code pose} when nothing applies or the
     *         active clip owns the bone
     */
    public static WeaponPose apply(WeaponPose pose, WeaponDefinition.AdsConstraint config, double progress,
                                   float partialTick) {
        if (pose == null || pose.isEmpty() || clip == null) {
            return pose;
        }
        float weight = weight(config, progress);
        if (weight <= 0.0F) {
            return pose;
        }
        // [Exclusive ownership] An animation that authors its own ads_offset owns that bone for as long as it is the active
        // clip: the global offset contributes NOTHING to it. Ownership comes from the clip's authored data (its bone list),
        // not from whether the sampled pose happens to carry a non-neutral value, so an authored zero still owns the bone.
        if (authorsAdsOffset(pose.animationName())) {
            return pose;
        }
        WeaponPose sampled = WeaponPose.fromSampledAnimation(AnimationSampler.sample(clip, timeAt(partialTick)));
        SampledBone global = sampled.bone(BONE);
        if (global == null) {
            return pose;
        }
        SampledBone local = pose.bone(BONE);
        Vec3 rotation = composeRotation(local == null ? null : local.rotation(), global.rotation(), weight);
        Vec3 position = composePosition(local == null ? null : local.position(), global.position(), weight);
        Vec3 scale = composeScale(local == null ? null : local.scale(), global.scale(), weight);
        if (rotation == null && position == null && scale == null) {
            return pose;
        }
        Map<String, SampledBone> bones = new LinkedHashMap<>(pose.bones());
        bones.put(BONE, new SampledBone(BONE, rotation, position, scale));
        return new WeaponPose(pose.animationName(), pose.timeSeconds(), bones, pose.issues());
    }

    /**
     * @param config   the {@code ads_constraint} block, may be {@code null}
     * @param progress the eased ADS progress
     * @return how much of the global offset contributes: {@code progress * all_ads_offset_modifier}
     */
    public static float weight(WeaponDefinition.AdsConstraint config, double progress) {
        double eased = Double.isFinite(progress) ? Math.max(0.0, Math.min(1.0, progress)) : 0.0;
        double modifier = config == null ? WeaponDefinition.AdsConstraint.DEFAULT_ALL_ADS_OFFSET_MODIFIER
                : config.allAdsOffsetModifier();
        if (!Double.isFinite(modifier) || modifier <= 0.0 || eased <= 0.0) {
            return 0.0F;
        }
        return (float) (eased * modifier);
    }

    /**
     * @param localRotation  the pose's own {@code ads_offset} rotation, may be {@code null} (identity)
     * @param globalRotation the clip's authored rotation, may be {@code null} (identity)
     * @param weight         the layer weight
     * @return the local rotation with the scaled global rotation composed after it
     */
    private static Vec3 composeRotation(Vec3 localRotation, Vec3 globalRotation, float weight) {
        if (globalRotation == null || globalRotation.isZero()) {
            return localRotation;
        }
        // A rotation is periodic: more than one turn of an authored offset is meaningless, so the rotation is capped at the
        // full authored value while a modifier above 1 keeps scaling the translation.
        Vec3 delta = WeaponPoseBlend.scaleDelta(globalRotation, Math.min(1.0F, weight));
        if (localRotation == null) {
            return delta.isZero() ? null : delta;
        }
        return WeaponPoseBlend.compose(localRotation, delta);
    }

    /**
     * @param localPosition  the pose's own {@code ads_offset} position, may be {@code null} (identity)
     * @param globalPosition the clip's authored position, may be {@code null} (identity)
     * @param weight         the layer weight, which may exceed one
     * @return the local position with the scaled global position added
     */
    private static Vec3 composePosition(Vec3 localPosition, Vec3 globalPosition, float weight) {
        if (globalPosition == null || globalPosition.isZero()) {
            return localPosition;
        }
        Vec3 scaled = new Vec3(globalPosition.x() * weight, globalPosition.y() * weight, globalPosition.z() * weight);
        if (localPosition == null) {
            return scaled;
        }
        return new Vec3(localPosition.x() + scaled.x(), localPosition.y() + scaled.y(),
                localPosition.z() + scaled.z());
    }

    /**
     * Combines the local and global {@code ads_offset} scales relative to the neutral scale {@code (1, 1, 1)}.
     *
     * <p>Scale is multiplicative, never additive: an authored {@code 1.2} on one side and {@code 0.5} on the other compose to
     * {@code 0.6}, and a global scale of {@code (1, 1, 1)} leaves the local scale untouched. The weight eases the global scale
     * in from the neutral scale, capped at one so it never overshoots the authored value.</p>
     *
     * @param localScale  the pose's own {@code ads_offset} scale, may be {@code null} (neutral)
     * @param globalScale the clip's authored scale, may be {@code null} (neutral)
     * @param weight      the layer weight
     * @return the combined scale, or {@code null} when neither side authors one
     */
    private static Vec3 composeScale(Vec3 localScale, Vec3 globalScale, float weight) {
        if (globalScale == null) {
            return localScale;
        }
        float eased = Math.min(1.0F, weight);
        Vec3 delta = new Vec3(1.0F + (globalScale.x() - 1.0F) * eased,
                1.0F + (globalScale.y() - 1.0F) * eased,
                1.0F + (globalScale.z() - 1.0F) * eased);
        if (localScale == null) {
            boolean neutral = delta.x() == 1.0F && delta.y() == 1.0F && delta.z() == 1.0F;
            return neutral ? null : delta;
        }
        return new Vec3(localScale.x() * delta.x(), localScale.y() * delta.y(), localScale.z() * delta.z());
    }

    /**
     * @param partialTick the frame's sub-tick fraction
     * @return the clip time this frame samples, interpolated across the tick so the track is a ramp and not a staircase
     */
    private static double timeAt(float partialTick) {
        if (clip == null || !(tickSeconds > 0.0)) {
            return clock;
        }
        float fraction = Float.isFinite(partialTick) ? Math.max(0.0F, Math.min(1.0F, partialTick)) : 0.0F;
        double sample = previousClock + (clock - previousClock) * fraction;
        return wrap(sample, clip.lengthSeconds());
    }

    /**
     * @param seconds the time to wrap
     * @param length  the loop length, {@code 0} for a clip without one
     * @return the time inside the loop
     */
    private static double wrap(double seconds, double length) {
        if (!(length > 0.0) || !Double.isFinite(seconds)) {
            return 0.0;
        }
        double wrapped = seconds % length;
        return wrapped < 0.0 ? wrapped + length : wrapped;
    }
}
