package com.arg_studios.arg_weaponry.weapon.animation;

import com.arg_studios.arg_weaponry.weapon.grip.GripPoseBlend;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The per-bone, per-channel influence of one procedural layer, ramped over time.
 *
 * <h2>What it does</h2>
 * <p>For every channel a procedural layer wants to write, the bank keeps its own ramp and moves it towards
 * {@code 1 - ownership}: full control while no authored animation touches that channel, nothing while one does, and a
 * smooth transition either way. Because the ramp is per bone and per channel, an animation that only moves the support hand
 * leaves a grip placement on the magazine, the bolt or the other hand untouched - the layer yields exactly what the
 * animation took.</p>
 *
 * <h2>Why the ramp lives here</h2>
 * <p>Ownership flips instantly (a clip's last keyframe is a single instant), so applying it directly would snap the hand back
 * into the animation. Ramping through the same {@link GripPoseBlend} the grip already uses means the layer's own authored
 * blend durations govern the hand-over, in both directions.</p>
 *
 * <p>Pure: no clock, no client type. The caller passes the frame's elapsed time.</p>
 */
public final class ProceduralBlendBank {

    /** bone -> channel -> ramp. */
    private final Map<String, Map<ChannelKind, GripPoseBlend>> ramps = new HashMap<>();

    /** The influence of one layer at one frame, queried per bone and channel. */
    public record Weights(Map<String, Map<ChannelKind, Float>> weights) {

        /** The weight of a layer that is not applied at all. */
        public static final Weights NONE = new Weights(Map.of());

        /**
         * @param bone    a bone name
         * @param channel a channel
         * @return the layer's influence on that channel, {@code 0..1}
         */
        public float weight(String bone, ChannelKind channel) {
            Map<ChannelKind, Float> channels = bone == null ? null : weights.get(bone);
            Float value = channels == null || channel == null ? null : channels.get(channel);
            return value == null ? 0.0F : value;
        }

        /**
         * @param bone a bone name
         * @return the layer's largest influence on that bone, {@code 0..1}
         */
        public float weight(String bone) {
            Map<ChannelKind, Float> channels = bone == null ? null : weights.get(bone);
            if (channels == null) {
                return 0.0F;
            }
            float max = 0.0F;
            for (float value : channels.values()) {
                max = Math.max(max, value);
            }
            return max;
        }

        /** @return whether the layer contributes nothing. */
        public boolean isEmpty() {
            return weights.isEmpty();
        }
    }

    /**
     * Advances every ramp of a layer by one frame.
     *
     * @param layer          the procedural pose, may be {@code null}
     * @param influence      what the animations own this frame, may be {@code null}
     * @param gate           the layer-wide multiplier, {@code 0} to yield everything
     * @param elapsedSeconds the frame time in seconds
     * @param blendInSeconds how long the layer takes to regain a channel
     * @param blendOutSeconds how long it takes to give one up
     * @return the weights to apply the layer with, never {@code null}
     */
    public Weights advance(WeaponPose layer, BoneInfluence influence, float gate, double elapsedSeconds,
                           double blendInSeconds, double blendOutSeconds) {
        return advance(layer, influence, gate, elapsedSeconds, blendInSeconds, blendOutSeconds, bone -> true);
    }

    /**
     * Advances the ramps of the bones the caller manages, leaving every other bone at full control.
     *
     * <p>The filter is what scopes the system to what it was built for. A bone the caller does not manage gets its full
     * weight, needs no ramp and is never handed back to an animation, so a procedural layer writing an ordinary weapon
     * bone keeps behaving exactly as it did before this system existed.</p>
     *
     * @param managed decides whether one bone takes part in the animation-aware blend
     * @return the weights to apply the layer with, never {@code null}
     */
    public Weights advance(WeaponPose layer, BoneInfluence influence, float gate, double elapsedSeconds,
                           double blendInSeconds, double blendOutSeconds, Predicate<String> managed) {
        if (layer == null || layer.isEmpty()) {
            reset();
            return Weights.NONE;
        }
        BoneInfluence source = influence == null ? BoneInfluence.NONE : influence;
        Map<String, Map<ChannelKind, Float>> weights = new LinkedHashMap<>();
        for (Map.Entry<String, SampledBone> entry : layer.bones().entrySet()) {
            SampledBone bone = entry.getValue();
            for (ChannelKind kind : ChannelKind.values()) {
                if (!hasChannel(bone, kind)) {
                    continue;
                }
                float ceiling = Math.max(0.0F, Math.min(1.0F, gate));
                boolean managedBone = managed == null || managed.test(entry.getKey());
                float wanted = managedBone ? ceiling * (1.0F - source.weight(entry.getKey(), kind)) : ceiling;
                GripPoseBlend ramp = managedBone ? ramp(entry.getKey(), kind) : null;
                // The target is fractional, not on/off: the ownership itself ramps over the keyframe boundaries, and the
                // ramp has to follow that value or the hand-over degenerates into a step at the first and last keyframe.
                float weight;
                if (ramp == null) {
                    weight = wanted;
                } else {
                    double duration = wanted > ramp.weight() ? blendInSeconds : blendOutSeconds;
                    // A zero duration means "no blend": it snaps, whatever the frame's length - including a frame that
                    // covered no time at all, which is the case a paused frame produces.
                    float step = !Double.isFinite(duration) || duration <= 0.0
                            ? 1.0F
                            : (float) Math.min(1.0, elapsedSeconds / duration);
                    float current = ramp.weight();
                    weight = current < wanted ? Math.min(wanted, current + step)
                            : Math.max(wanted, current - step);
                    weight = ramp.set(weight);
                }
                if (wanted <= 0.0F) {
                    weight = 0.0F;
                }
                weights.computeIfAbsent(entry.getKey(), key -> new LinkedHashMap<>()).put(kind, weight);
            }
        }
        // Bones the layer no longer writes forget their ramps, so a weapon switch cannot leak a half-faded channel.
        ramps.keySet().retainAll(weights.keySet());
        return new Weights(weights);
    }

    private static float rampWeight(GripPoseBlend ramp) {
        return ramp == null ? 0.0F : ramp.weight();
    }

    private static boolean hasChannel(SampledBone bone, ChannelKind kind) {
        return switch (kind) {
            case POSITION -> bone.position() != null;
            case ROTATION -> bone.rotation() != null;
            case SCALE -> bone.scale() != null;
        };
    }

    private GripPoseBlend ramp(String bone, ChannelKind kind) {
        return ramps.computeIfAbsent(bone, key -> new HashMap<>()).computeIfAbsent(kind, key -> new GripPoseBlend());
    }

    /** Forgets every ramp, so the next frame starts at no influence. */
    public void reset() {
        ramps.clear();
    }
}
