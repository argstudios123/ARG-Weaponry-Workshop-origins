package com.arg_studios.arg_weaponry.weapon.animation;

import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


public final class BoneInfluence {

    /** No clip moves anything: every additive offset is zero, so every arm keeps its dynamic grip base. */
    public static final BoneInfluence NONE = new BoneInfluence(Map.of());

    /**
     * The window over which an authored track blends its additive offset in and out, in seconds.
     *
     * <p>It is the pre-existing keyframe edge of this class, and it is applied to the offset - not to the hand. Before the
     * first keyframe of a track the offset is zero and it reaches full strength at that keyframe; the release window is
     * described by {@link Track#holdsToClipEnd()}.</p>
     */
    public static final double EDGE_SECONDS = 0.12D;

    /**
     * One clip sampled at one time, with the weight it contributes to the visible pose.
     *
     * @param animation       the clip being sampled
     * @param timeSeconds     the clip time the frame sampled
     * @param weight          the clip's own cross-fade weight
     * @param holdsToClipEnd  whether a track that stops keying before the clip ends is authored to <em>hold</em> its last
     *                        pose until the clip ends (a one-shot clip, and the attachment screen's start/end clips), rather
     *                        than being released at its last keyframe (a looping clip, where the pose has to return to the
     *                        first frame before the wrap). The controller owns the effective loop mode, so callers pass it;
     *                        the three-argument form keeps the historic release-at-the-last-keyframe behaviour.
     */
    public record Track(BedrockAnimation animation, double timeSeconds, float weight, boolean holdsToClipEnd) {

        public Track {
            weight = Float.isFinite(weight) ? Math.max(0.0F, Math.min(1.0F, weight)) : 0.0F;
        }

        /**
         * A track that releases its offset over the edge window after its last keyframe.
         *
         * <p>This is the pre-existing behaviour and the correct one for a looping clip whose gesture ends mid-loop. A caller
         * that knows the clip is played once should use the four-argument form with {@code holdsToClipEnd = true}, so an
         * authored hold of the last pose is not pulled back to the grip before the clip has finished.</p>
         *
         * @param animation   the clip being sampled
         * @param timeSeconds the clip time the frame sampled
         * @param weight      the clip's own cross-fade weight
         */
        public Track(BedrockAnimation animation, double timeSeconds, float weight) {
            this(animation, timeSeconds, weight, false);
        }
    }

    /** bone name -> channel -> additive influence in {@code [0, 1]}. */
    private final Map<String, Map<ChannelKind, Float>> coverage;

    private BoneInfluence(Map<String, Map<ChannelKind, Float>> coverage) {
        this.coverage = coverage;
    }

    /**
     * Resolves how much of every bone and channel the given clips move at their times.
     *
     * <p>The result is the weight of the <em>additive</em> layer: {@code 1} while a channel's authored track spans the
     * sampled time, eased to {@code 0} over {@link #EDGE_SECONDS} outside it, and {@code 0} for a bone the clip does not
     * animate at all. A constant channel, and a channel with a single keyframe, are held for the whole clip by the sampler,
     * so they take the whole clip as their span; the authored value is then compared with the reference pose at composition
     * time, which is what makes a constant rest-pose channel contribute exactly nothing.</p>
     *
     * <p>A keyframed track that stops before the clip ends is treated according to
     * {@link Track#holdsToClipEnd()}: a hold (one-shot clip) keeps the authored offset until the clip ends, while a release
     * (looping clip) eases it back to the base at the last keyframe so the wrap is continuous.</p>
     *
     * @param tracks the active clips, may be {@code null} or empty
     * @return the additive influence, never {@code null}
     */
    public static BoneInfluence of(List<Track> tracks) {
        if (tracks == null || tracks.isEmpty()) {
            return NONE;
        }
        Map<String, Map<ChannelKind, Float>> coverage = new LinkedHashMap<>();
        for (Track track : tracks) {
            if (track == null || track.animation() == null || track.weight() <= 0.0F) {
                continue;
            }
            double clipLength = track.animation().lengthSeconds();
            for (Map.Entry<String, BoneAnimation> entry : track.animation().bones().entrySet()) {
                BoneAnimation bone = entry.getValue();
                if (bone == null) {
                    continue;
                }
                for (ChannelKind kind : ChannelKind.values()) {
                    float span = spanCoverage(bone.channel(kind), track.timeSeconds(), clipLength,
                            track.holdsToClipEnd());
                    if (span <= 0.0F) {
                        continue;
                    }
                    float value = span * track.weight();
                    coverage.computeIfAbsent(entry.getKey(), key -> new LinkedHashMap<>())
                            .merge(kind, value, Math::max);
                }
            }
        }
        return coverage.isEmpty() ? NONE : new BoneInfluence(coverage);
    }

    /**
     * @param channel         an authored channel, may be {@code null}
     * @param time            the clip time in seconds
     * @param clipLength      the clip's own declared length in seconds
     * @param holdsToClipEnd  whether a track that ends before the clip does holds its last pose until the clip ends
     * @return {@code 1} inside the channel's authored span, a ramp of at most {@link #EDGE_SECONDS} at its ends, else
     *         {@code 0}
     */
    private static float spanCoverage(AnimationChannel channel, double time, double clipLength,
                                      boolean holdsToClipEnd) {
        if (channel == null || !Double.isFinite(time)) {
            return 0.0F;
        }
        double length = Double.isFinite(clipLength) && clipLength > 0.0 ? clipLength : 0.0;
        double firstTime;
        double lastTime;
        if (channel instanceof AnimationChannel.Keyframed keyframed
                && keyframed.last().timeSeconds() > keyframed.first().timeSeconds()) {
            firstTime = keyframed.first().timeSeconds();
            lastTime = keyframed.last().timeSeconds();
            // A one-shot clip holds the last authored pose after its final keyframe (the sampler clamps the time). The
            // offset must hold with it: releasing at the last keyframe would pull the hand back to the grip while the clip
            // is still drawing that pose, and the next clip would then snap it out again.
            if (holdsToClipEnd && lastTime < length) {
                lastTime = length;
            }
        } else {
            // A constant channel or a single keyframe is not "no track": the sampler holds that value for the whole clip, so
            // the additive layer must hold its offset for the whole clip too. It is compared with the reference pose at
            // composition time, so a rest-pose constant evaluates to a zero offset regardless.
            firstTime = 0.0;
            lastTime = length;
        }
        if (!(lastTime > firstTime)) {
            // A zero-length clip can only be sampled at its single instant; its pose is fully in effect there.
            return 1.0F;
        }
        double edge = Math.min(EDGE_SECONDS, (lastTime - firstTime) * 0.5D);
        if (!(edge > 0.0)) {
            return time >= firstTime && time <= lastTime ? 1.0F : 0.0F;
        }
        if (time < firstTime - edge || time > lastTime + edge) {
            return 0.0F;
        }
        if (time < firstTime) {
            // Approaching the first keyframe: the additive offset blends in over the whole window, not at the instant.
            return (float) ((time - (firstTime - edge)) / edge);
        }
        if (time > lastTime) {
            // Past the last keyframe: the authored offset blends back towards the dynamic grip base.
            return (float) (((lastTime + edge) - time) / edge);
        }
        return 1.0F;
    }

    /**
     * @param bone    a bone name
     * @param channel a channel
     * @return how much of that channel the animations own, {@code 0..1}
     */
    public float weight(String bone, ChannelKind channel) {
        Map<ChannelKind, Float> channels = bone == null ? null : coverage.get(bone);
        Float value = channels == null || channel == null ? null : channels.get(channel);
        return value == null ? 0.0F : value;
    }

    /**
     * @param bone a bone name
     * @return the largest ownership over that bone's channels, {@code 0..1}
     */
    public float weight(String bone) {
        Map<ChannelKind, Float> channels = bone == null ? null : coverage.get(bone);
        if (channels == null) {
            return 0.0F;
        }
        float max = 0.0F;
        for (float value : channels.values()) {
            max = Math.max(max, value);
        }
        return max;
    }

    /**
     * Combines two ownerships, keeping the larger coverage of every bone and channel.
     *
     * <p>This is how a cross-fade is honoured: while the outgoing clip is still fading out its bones must stay owned, even
     * though the clip is no longer the one being sampled, so the layer cannot steal a bone the transition is still holding.</p>
     *
     * @param other another ownership, may be {@code null}
     * @return the union, never {@code null}
     */
    public BoneInfluence union(BoneInfluence other) {
        if (other == null || other.isEmpty()) {
            return this;
        }
        if (isEmpty()) {
            return other;
        }
        Map<String, Map<ChannelKind, Float>> merged = new LinkedHashMap<>();
        coverage.forEach((bone, channels) -> merged.put(bone, new LinkedHashMap<>(channels)));
        other.coverage.forEach((bone, channels) -> {
            Map<ChannelKind, Float> target = merged.computeIfAbsent(bone, key -> new LinkedHashMap<>());
            channels.forEach((kind, value) -> target.merge(kind, value, Math::max));
        });
        return new BoneInfluence(merged);
    }

    /** @return whether any bone is owned at all. */
    public boolean isEmpty() {
        return coverage.isEmpty();
    }

    /** @return the owned bones and their channel weights, for diagnostics. */
    public Map<String, Map<ChannelKind, Float>> coverage() {
        Map<String, Map<ChannelKind, Float>> copy = new LinkedHashMap<>();
        coverage.forEach((bone, channels) -> copy.put(bone, Map.copyOf(channels)));
        return Map.copyOf(copy);
    }

    /**
     * Restricts this ownership to the player's arm bones.
     *
     * <p>The identification is {@link ModelBoneNames#armSideOf(String)} - the same rule the renderer uses to decide which
     * bone the skin arm is drawn at - so no bone name is assumed here. Bones that are ordinary weapon geometry (magazine,
     * bolt, trigger, sights, the weapon root) are dropped: a procedural layer writing one of those keeps full control, which
     * is what limits this system to the arms it was built for.</p>
     *
     * @return the ownership of the arm bones only, or {@link #NONE} when nothing arm-shaped is owned
     */
    public BoneInfluence armsOnly() {
        if (coverage.isEmpty()) {
            return NONE;
        }
        Map<String, Map<ChannelKind, Float>> arms = new LinkedHashMap<>();
        coverage.forEach((bone, channels) -> {
            if (ModelBoneNames.isArmBone(bone)) {
                arms.put(bone, channels);
            }
        });
        return arms.isEmpty() ? NONE : new BoneInfluence(Map.copyOf(arms));
    }
}
