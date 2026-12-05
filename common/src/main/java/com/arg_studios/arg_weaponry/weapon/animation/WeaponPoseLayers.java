package com.arg_studios.arg_weaponry.weapon.animation;

import com.arg_studios.arg_weaponry.weapon.model.ModelBoneNames;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Merges a <em>layer</em> pose into a base pose without replacing the base.
 *
 * <h2>Why an overlay and not another blend</h2>
 * <p>{@link WeaponPoseBlend#blend(WeaponPose, WeaponPose, float)} combines two complete poses: it fills every channel of the
 * result, so a channel the incoming clip does not animate is silently pulled towards an identity value. That is exactly the
 * behaviour an equip cross-fade wants, and exactly the behaviour a movement layer must not have - the shipped walking clips
 * animate {@code base} only and must leave the weapon's hand and weapon-part poses untouched.</p>
 *
 * <p>This overlay therefore walks the <em>layer's</em> bones only, and for each of them copies the position and rotation
 * channels it actually animates, interpolated towards the base by the layer weight. Everything else - every other bone,
 * every channel the layer leaves {@code null} - stays exactly as the base pose produced it. Scale is deliberately never
 * taken from the layer: a movement clip that happens to carry a scale channel cannot rescale the weapon.</p>
 *
 * <h2>How a channel is blended</h2>
 * <ul>
 *   <li><strong>Rotation is interpolated on the shortest arc</strong> ({@link WeaponPoseBlend#blendRotation}). Euler
 *   triples blended component-wise swing through poses that are not between the two on the sphere and take the long way
 *   round across the {@code +-180} wrap; on an arm rig bone that reads as the hand flipping or mirroring. The authored
 *   hand rotations of the shipped rifle sit exactly in that range (about {@code -180} degrees of roll), so the blended
 *   frame has to be geodesic.</li>
 *   <li><strong>Position is interpolated component-wise</strong>, because it is an additive offset in parent space.</li>
 *   <li><strong>A channel the base pose does not animate is blended against the identity delta</strong>, not taken at full
 *   strength. The identity of both channels is {@code (0, 0, 0)}, i.e. "keep the authored transform". Without this, a
 *   layer that animates a channel the base clip leaves alone - the aiming layer on a weapon whose idle clip only animates
 *   hand positions, for instance - would apply its full value on the very first frame of its fade-in: a snap whose size
 *   is the size of the value.</li>
 * </ul>
 * <p>The rule is therefore the same one {@link WeaponPoseBlend} uses, applied per channel instead of per pose.</p>
 */
public final class WeaponPoseLayers {

    private WeaponPoseLayers() {
    }

    /**
     * Overlays one pose on another.
     *
     * @param base   the pose that owns every bone the layer does not animate, may be {@code null}
     * @param layer  the pose to merge in, may be {@code null}
     * @param weight how much of the layer to apply, clamped to {@code [0, 1]}
     * @return the merged pose; exactly {@code base} when nothing can be applied
     */
    public static WeaponPose overlay(WeaponPose base, WeaponPose layer, float weight) {
        float clamped = Float.isFinite(weight) ? Math.max(0.0F, Math.min(1.0F, weight)) : 0.0F;
        if (layer == null || layer.isEmpty() || clamped <= 0.0F) {
            return base;
        }
        WeaponPose source = base == null ? WeaponPose.NONE : base;
        Map<String, SampledBone> bones = new LinkedHashMap<>(source.bones());
        boolean applied = false;
        for (Map.Entry<String, SampledBone> entry : layer.bones().entrySet()) {
            SampledBone layerBone = entry.getValue();
            Vec3 rotation = layerBone.rotation();
            Vec3 position = layerBone.position();
            if (rotation == null && position == null) {
                // Scale-only (or empty) layer bone: nothing this overlay is allowed to apply.
                continue;
            }
            SampledBone baseBone = source.bone(entry.getKey());
            Vec3 baseRotation = baseBone == null ? null : baseBone.rotation();
            Vec3 basePosition = baseBone == null ? null : baseBone.position();
            // A channel the layer does not animate keeps the base value: the layer is an overlay, never a replacement.
            // A channel the base does not animate blends from the identity delta, so a fade-in still starts at the
            // authored transform instead of jumping straight to the layer's value.
            bones.put(entry.getKey(), new SampledBone(entry.getKey(),
                    rotation == null ? baseRotation : WeaponPoseBlend.blendRotation(baseRotation, rotation, clamped),
                    position == null ? basePosition : blendOffset(basePosition, position, clamped),
                    baseBone == null ? null : baseBone.scale()));
            applied = true;
        }
        if (!applied) {
            return source;
        }
        return new WeaponPose(source.animationName(), source.timeSeconds(), bones, source.issues());
    }

    /**
     * Adds one pose's <em>movement</em> on top of another, measured against that pose's own reference frame.
     *
     * <p>This is the underlying-layer composition: the layer is authored as absolute keyframes for the rig, so the motion it
     * contributes is the transform from its reference sample to the sample it evaluates to now. The rotation is the
     * reference-relative quaternion ({@link WeaponPoseBlend#relative}), scaled along the shortest arc and composed
     * <em>after</em> the base rotation ({@link WeaponPoseBlend#compose}), so the base keeps its authored transform and the
     * layer's motion rides on top without an Euler sum. Position is an additive offset in parent space.</p>
     *
     * <p>A channel the base pose does not animate is filled with the layer's own value blended from its reference, which is
     * what lets an underlying layer reach bones the active animation never keys. Scale is never taken from the layer where the
     * base has the bone, exactly like {@link #overlay}.</p>
     *
     * @param base      the pose the active animation produced, may be {@code null}
     * @param layer     the underlying pose to add, may be {@code null}
     * @param reference the layer's own reference sample (its rest frame), may be {@code null} for the identity
     * @param weight    how much of the layer's movement to add, clamped to {@code [0, 1]}
     * @return the composed pose; exactly {@code base} when nothing can be added
     */
    public static WeaponPose additively(WeaponPose base, WeaponPose layer, WeaponPose reference, float weight) {
        float clamped = Float.isFinite(weight) ? Math.max(0.0F, Math.min(1.0F, weight)) : 0.0F;
        if (layer == null || layer.isEmpty() || clamped <= 0.0F) {
            return base;
        }
        WeaponPose source = base == null ? WeaponPose.NONE : base;
        Map<String, SampledBone> bones = new LinkedHashMap<>(source.bones());
        boolean applied = false;
        for (Map.Entry<String, SampledBone> entry : layer.bones().entrySet()) {
            SampledBone layerBone = entry.getValue();
            Vec3 layerRotation = layerBone.rotation();
            Vec3 layerPosition = layerBone.position();
            if (layerRotation == null && layerPosition == null) {
                continue;
            }
            SampledBone referenceBone = reference == null ? null : reference.bone(entry.getKey());
            Vec3 referenceRotation = referenceBone == null ? null : referenceBone.rotation();
            Vec3 referencePosition = referenceBone == null ? null : referenceBone.position();
            SampledBone baseBone = source.bone(entry.getKey());
            Vec3 baseRotation = baseBone == null ? null : baseBone.rotation();
            Vec3 basePosition = baseBone == null ? null : baseBone.position();
            Vec3 rotation;
            if (layerRotation == null) {
                rotation = baseRotation;
            } else if (baseRotation == null) {
                // Nothing to ride on: the channel is filled from the layer's own reference.
                rotation = WeaponPoseBlend.blendRotation(referenceRotation, layerRotation, clamped);
            } else {
                Vec3 delta = WeaponPoseBlend.scaleDelta(
                        WeaponPoseBlend.relative(referenceRotation, layerRotation), clamped);
                rotation = WeaponPoseBlend.compose(baseRotation, delta);
            }
            Vec3 position;
            if (layerPosition == null) {
                position = basePosition;
            } else if (basePosition == null) {
                Vec3 referenceAt = referencePosition == null ? Vec3.ZERO : referencePosition;
                position = new Vec3(referenceAt.x() + (layerPosition.x() - referenceAt.x()) * clamped,
                        referenceAt.y() + (layerPosition.y() - referenceAt.y()) * clamped,
                        referenceAt.z() + (layerPosition.z() - referenceAt.z()) * clamped);
            } else {
                Vec3 delta = positionDelta(referencePosition, layerPosition);
                position = new Vec3(basePosition.x() + delta.x() * clamped,
                        basePosition.y() + delta.y() * clamped,
                        basePosition.z() + delta.z() * clamped);
            }
            bones.put(entry.getKey(), new SampledBone(entry.getKey(), rotation, position,
                    baseBone == null ? layerBone.scale() : baseBone.scale()));
            applied = true;
        }
        if (!applied) {
            return source;
        }
        return new WeaponPose(source.animationName(), source.timeSeconds(), bones, source.issues());
    }

    /**
     * @param reference the layer's reference position, may be {@code null} for the identity offset
     * @param animated  the layer's evaluated position, never {@code null}
     * @return the additive movement from the reference to the evaluated position
     */
    private static Vec3 positionDelta(Vec3 reference, Vec3 animated) {
        if (reference == null) {
            return animated;
        }
        return new Vec3(animated.x() - reference.x(), animated.y() - reference.y(), animated.z() - reference.z());
    }

    /**
     * Composes the walking movement into a firing pose.
     *
     * <p>The firing clip owns the pose, so its recoil, bolt, hands, camera and ADS transform stay as authored. The walking
     * layer's {@code base} is added to the firing {@code base}, which keeps the gait without destroying the recoil. When the
     * movement is the dedicated aiming walk, its {@code ads_offset} is preserved as well: that bone encodes the ADS camera
     * retention (see {@code AdsConstraint}), so the firing clip's static default must not replace the aiming walk's value
     * while the player is ADS. The firing camera bone itself is untouched, so recoil camera motion remains the firing
     * clip's.</p>
     *
     * @param base              the firing base pose
     * @param movement          the walking pose (the aim walk when ADS)
     * @param fireReference     the additive reference for {@code base}; the controller passes the visible base transition,
     *                          so the idle/ADS pose the shot fades from is preserved
     * @param preserveAdsOffset whether the movement layer's ADS-retention bone should win over the firing base
     * @param weight            the movement contribution, {@code 0..1}
     * @return the composed pose
     */
    public static WeaponPose composeWalkingFire(WeaponPose base, WeaponPose movement, WeaponPose fireReference,
                                                boolean preserveAdsOffset, float weight) {
        return composeActionMovement(base, movement, fireReference, preserveAdsOffset, weight);
    }

    /**
     * Composes the movement overlay into a pose a weapon action owns.
     *
     * <p>This is the general form of {@link #composeWalkingFire}: the same composition, documented for every action rather
     * than for a shot, and used for reloads, inspections, draws and holsters as well. A weapon action animates its own bones -
     * the magazine, the bolt, the hands, the camera, the weapon root - and it <em>owns</em> all of them. The movement layer
     * animates that root only (see {@link #rootBoneName}), because a locomotion clip is authored as a gait on top of whatever
     * the weapon is doing. Composing the two must therefore preserve the action's authored root motion instead of replacing it,
     * which is exactly what {@link #additively} does: the movement's root delta is <em>added</em> to the action's root, so a
     * reload that lowers the weapon still lowers it, and the gait rides along on top. A plain {@link #overlay} would overwrite
     * that authored root motion and make the action look broken - the weapon would stop descending on a holster, for example -
     * so it is deliberately not used here.</p>
     *
     * <p>Every other bone is left exactly as the action produced it: the movement layer cannot reach the bolt, the magazine,
     * the hands or the camera, so the action's timing and its intend look survive any amount of walking. The action's own
     * playback - its clip, its time and its cross-fade - is never touched by this method at all; it only reads poses.</p>
     *
     * <h4>The reference pose</h4>
     * <p>{@code reference} selects what the movement delta is added to. The controller passes the visible base transition for
     * every action, including a shot, so any cross-fade the action started from is preserved on the root instead of being
     * replaced by the raw incoming clip (see {@link #composeWalkingFire}).</p>
     *
     * @param base              the pose the action produced, may be {@code null}
     * @param movement          the movement pose to add, may be {@code null}
     * @param reference         the pose whose root the movement delta is added to; the base's own root when {@code null}
     * @param preserveAdsOffset whether the movement layer's ADS-retention bone should win over the action's base
     * @param weight            the movement contribution, {@code 0..1}
     * @return the composed pose; exactly {@code base} when the movement cannot contribute
     */
    public static WeaponPose composeActionMovement(WeaponPose base, WeaponPose movement, WeaponPose reference,
                                                  boolean preserveAdsOffset, float weight) {
        WeaponPose composed = additively(base, movement, reference, rootBoneName(movement), weight);
        return preserveAdsOffset ? overlayBone(composed, movement, "ads_offset", weight) : composed;
    }

    /**
     * The bone a pose uses as its root, i.e. the one bone a locomotion pose is allowed to animate.
     *
     * <p>Only one convention is supported: the weapon's master bone is named {@code base}, so the movement overlay and the
     * additive action composition target that bone. The overlay itself is bone-agnostic - it walks the layer's bones - but
     * the additive composition has to resolve the same bone the layer actually animates instead of assuming one. A clip that
     * still animates {@code main}, {@code root} or {@code weapon_base} is therefore not treated as root motion.</p>
     *
     * @param pose the pose the composition is about; the master bone is fixed, so its contents are not consulted
     * @return always {@link ModelBoneNames#BASE}
     */
    public static String rootBoneName(WeaponPose pose) {
        return ModelBoneNames.BASE;
    }

    /**
     * Overlays one bone from a layer onto a base pose, leaving every other base bone untouched.
     *
     * <p>This is the narrow form of {@link #overlay} used when a layer owns exactly one bone of a composed pose, such as
     * the {@code ads_offset} retention of the aiming walk. Missing channels keep the base value, exactly as in the full
     * overlay.</p>
     *
     * @param base     the pose that owns every other bone
     * @param layer    the pose that owns the selected bone
     * @param boneName the bone to take from {@code layer}
     * @param weight   how much of that bone to apply
     * @return the composed pose, or {@code base} when the layer does not animate that bone
     */
    public static WeaponPose overlayBone(WeaponPose base, WeaponPose layer, String boneName, float weight) {
        if (layer == null || layer.isEmpty() || boneName == null) {
            return base;
        }
        SampledBone bone = layer.bone(boneName);
        if (bone == null) {
            return base;
        }
        WeaponPose single = new WeaponPose(layer.animationName(), layer.timeSeconds(),
                Map.of(boneName, bone), layer.issues());
        return overlay(base, single, weight);
    }

    /**
     * Overlays one bone onto a base pose, leaving every other base bone untouched.
     *
     * <p>This is the single-bone form of {@link #overlayBone(WeaponPose, WeaponPose, String, float)}, used for values that
     * are carried outside a clip - the ADS retention of an aiming pose, for instance. Missing channels keep the base value,
     * exactly as in the full overlay.</p>
     *
     * @param base   the pose that owns every other bone, may be {@code null}
     * @param bone   the bone to apply, may be {@code null}
     * @param weight how much of that bone to apply
     * @return the composed pose, or {@code base} when there is no bone to apply
     */
    public static WeaponPose overlayBone(WeaponPose base, SampledBone bone, float weight) {
        if (bone == null) {
            return base;
        }
        WeaponPose layer = new WeaponPose("layer." + bone.boneName(), 0.0,
                Map.of(bone.boneName(), bone), List.of());
        return overlayBone(base, layer, bone.boneName(), weight);
    }

    /**
     * Adds one bone's animated channels from a layer onto a base pose, instead of replacing the base bone.
     *
     * <p>This is the movement-under-fire composition. The walking clips animate {@code base} only, and the firing clips
     * animate {@code base} (recoil) plus {@code bolt2}, the hands, {@code camera} and {@code ads_offset}. A normal
     * {@link #overlay} of the walk over the firing clip would replace the recoil with the walking bob; adding them keeps
     * both. The other firing bones are deliberately untouched: the firing clip keeps its authored bolt, hand and camera
     * motion, and the walking layer (which only has {@code base}) cannot overwrite them.</p>
     *
     * <h4>Why a reference pose</h4>
     * <p>The base pose is a cross-fade while a new firing clip starts: from the idle clip on the first shot, or from the
     * previous firing pose on a re-fire. Its {@code base} channel therefore contains the idle (or the old recoil) as well as
     * the new clip. {@code reference} selects what the walking delta is added to. The controller passes the base transition
     * itself in both cases, so the visible cross-fade - and therefore the ADS pose it fades from - is never replaced by the
     * raw incoming clip. The parameter remains explicit because a caller may legitimately want a different additive anchor;
     * it is not a first-shot/re-fire switch.</p>
     *
     * <p>Only the requested bone is additive; every other bone stays exactly as the base produced it. Rotation is added
     * component-wise because the movement delta is the small walking bob (well inside the {@code +-180} wrap) and the
     * firing delta is the authored recoil; position is an additive offset, so it is added component-wise as well.</p>
     *
     * @param base      the pose that owns every bone and the channels the layer does not animate, may be {@code null}
     * @param layer     the movement pose to add, may be {@code null}
     * @param reference the pose whose bone channels the additive delta is applied to; when {@code null}, the base's bone
     *                  is used
     * @param boneName  the only bone this operation adds; all other layer bones are ignored
     * @param weight    how much of the layer delta to add, clamped to {@code [0, 1]}
     * @return the composed pose; exactly {@code base} when nothing can be added
     */
    public static WeaponPose additively(WeaponPose base, WeaponPose layer, WeaponPose reference, String boneName,
                                        float weight) {
        float clamped = Float.isFinite(weight) ? Math.max(0.0F, Math.min(1.0F, weight)) : 0.0F;
        if (layer == null || layer.isEmpty() || boneName == null || clamped <= 0.0F) {
            return base;
        }
        SampledBone layerBone = layer.bone(boneName);
        if (layerBone == null || (layerBone.rotation() == null && layerBone.position() == null)) {
            return base;
        }
        WeaponPose source = base == null ? WeaponPose.NONE : base;
        SampledBone baseBone = source.bone(boneName);
        SampledBone referenceBone = reference == null ? null : reference.bone(boneName);
        Vec3 anchorRotation = referenceBone != null && referenceBone.rotation() != null
                ? referenceBone.rotation() : baseBone == null ? null : baseBone.rotation();
        Vec3 anchorPosition = referenceBone != null && referenceBone.position() != null
                ? referenceBone.position() : baseBone == null ? null : baseBone.position();
        Vec3 rotation = layerBone.rotation() == null ? anchorRotation
                : add(anchorRotation, layerBone.rotation(), clamped);
        Vec3 position = layerBone.position() == null ? anchorPosition
                : add(anchorPosition, layerBone.position(), clamped);
        Map<String, SampledBone> bones = new LinkedHashMap<>(source.bones());
        bones.put(boneName, new SampledBone(boneName, rotation, position,
                baseBone == null ? null : baseBone.scale()));
        return new WeaponPose(source.animationName(), source.timeSeconds(), bones, source.issues());
    }

    /**
     * @param anchor the starting value, or {@code null} for the identity offset
     * @param delta  the additive delta
     * @param weight the delta scale
     * @return the anchored, scaled sum
     */
    private static Vec3 add(Vec3 anchor, Vec3 delta, float weight) {
        if (anchor == null) {
            return new Vec3(delta.x() * weight, delta.y() * weight, delta.z() * weight);
        }
        return new Vec3(anchor.x() + delta.x() * weight,
                anchor.y() + delta.y() * weight,
                anchor.z() + delta.z() * weight);
    }

    /**
     * Interpolates one position channel from the base offset towards the layer offset.
     *
     * <p>A base that does not animate the channel contributes the identity offset {@code (0, 0, 0)}, so the same weight
     * that scales an animated channel also scales the appearance of a channel that was not animated before.</p>
     *
     * @param base   the base offset, or {@code null} when the base does not animate that channel
     * @param layer  the layer offset, never {@code null}
     * @param weight the layer weight
     * @return the interpolated offset
     */
    private static Vec3 blendOffset(Vec3 base, Vec3 layer, float weight) {
        if (base == null) {
            if (weight >= 1.0F) {
                return layer;
            }
            return new Vec3(layer.x() * weight, layer.y() * weight, layer.z() * weight);
        }
        return new Vec3(
                base.x() + (layer.x() - base.x()) * weight,
                base.y() + (layer.y() - base.y()) * weight,
                base.z() + (layer.z() - base.z()) * weight);
    }

    /**
     * Applies a procedural layer with one weight per bone and channel.
     *
     * <p>This is {@link #overlay(WeaponPose, WeaponPose, float)} with the single weight replaced by a lookup, which is what
     * lets a layer keep a bone an animation does not touch while yielding one it does - and what lets a channel the animation
     * keys keep the animation's value while the other channels of the same bone still take the layer's.</p>
     *
     * @param base    the pose the animation system produced, may be {@code null}
     * @param layer   the procedural pose, may be {@code null}
     * @param weights the weight of every bone and channel, may be {@code null}
     * @return the composed pose, exactly {@code base} when the layer contributes nothing
     */
    public static WeaponPose overlay(WeaponPose base, WeaponPose layer, ProceduralBlendBank.Weights weights) {
        if (layer == null || layer.isEmpty() || weights == null || weights.isEmpty()) {
            return base;
        }
        WeaponPose source = base == null ? WeaponPose.NONE : base;
        Map<String, SampledBone> bones = new LinkedHashMap<>(source.bones());
        boolean applied = false;
        for (Map.Entry<String, SampledBone> entry : layer.bones().entrySet()) {
            String name = entry.getKey();
            SampledBone layerBone = entry.getValue();
            SampledBone baseBone = source.bone(name);
            Vec3 baseRotation = baseBone == null ? null : baseBone.rotation();
            Vec3 basePosition = baseBone == null ? null : baseBone.position();
            Vec3 baseScale = baseBone == null ? null : baseBone.scale();
            float positionWeight = weights.weight(name, ChannelKind.POSITION);
            float rotationWeight = weights.weight(name, ChannelKind.ROTATION);
            float scaleWeight = weights.weight(name, ChannelKind.SCALE);
            if (positionWeight <= 0.0F && rotationWeight <= 0.0F && scaleWeight <= 0.0F) {
                continue;
            }
            bones.put(name, new SampledBone(name,
                    layerBone.rotation() == null || rotationWeight <= 0.0F ? baseRotation
                            : WeaponPoseBlend.blendRotation(baseRotation, layerBone.rotation(), rotationWeight),
                    layerBone.position() == null || positionWeight <= 0.0F ? basePosition
                            : blendOffset(basePosition, layerBone.position(), positionWeight),
                    layerBone.scale() == null || scaleWeight <= 0.0F ? baseScale
                            : blendPerAxis(baseScale, layerBone.scale(), scaleWeight)));
            applied = true;
        }
        if (!applied) {
            return source;
        }
        return new WeaponPose(source.animationName(), source.timeSeconds(), bones, source.issues());
    }

    /** Per-axis linear blend of a scale channel; a missing base scales from {@code 1}. */
    private static Vec3 blendPerAxis(Vec3 from, Vec3 to, float weight) {
        Vec3 source = from == null ? new Vec3(1.0F, 1.0F, 1.0F) : from;
        return new Vec3(source.x() + (to.x() - source.x()) * weight,
                source.y() + (to.y() - source.y()) * weight,
                source.z() + (to.z() - source.z()) * weight);
    }
}
