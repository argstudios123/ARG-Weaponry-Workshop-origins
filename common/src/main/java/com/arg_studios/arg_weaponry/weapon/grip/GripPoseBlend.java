package com.arg_studios.arg_weaponry.weapon.grip;

/**
 * The grip influence of one weapon over time: a weight in {@code [0, 1]} that ramps in and out instead of snapping.
 *
 * <h2>Why a ramp and not a switch</h2>
 * <p>A support hand that jumps from the weapon's authored pose to a grip locator (or back) in one frame reads as a
 * teleport. This class owns that ramp: {@link #advance(double, boolean, double, double)} moves the weight towards the
 * wanted state at the authored speed, so the pose is always a blend of "what the animation says" and "where the grip is".
 * Because the weight is a single number, it composes with the animation system's own blends instead of fighting them.</p>
 *
 * <h2>Zero and broken durations</h2>
 * <p>A duration of {@code 0} (or a non-finite one) snaps, which is what "no blend" has to mean; anything else is seconds.
 * The weight never leaves {@code [0, 1]} and a negative elapsed time never moves it backwards.</p>
 *
 * <p>Pure: no Minecraft type, no clock, so the ramp is asserted headlessly.</p>
 */
public final class GripPoseBlend {

    /** The weight of a pose that is fully applied. */
    public static final float FULL = 1.0F;

    /** The weight of a pose that is not applied at all. */
    public static final float NONE = 0.0F;

    private float weight;

    /** @return the current weight, {@code 0..1}. */
    public float weight() {
        return weight;
    }

    /** @return whether the pose contributes nothing at all this frame. */
    public boolean isIdle() {
        return weight <= 0.0F;
    }

    /** @return whether the pose is fully applied, so no blending is needed. */
    public boolean isFull() {
        return weight >= FULL;
    }

    /**
     * Moves the weight one frame towards the wanted state.
     *
     * @param elapsedSeconds the time since the previous frame, in seconds
     * @param wanted         whether the pose should be applied
     * @param blendInSeconds how long a full ramp-in takes, {@code 0} to snap
     * @param blendOutSeconds how long a full ramp-out takes, {@code 0} to snap
     * @return the new weight, {@code 0..1}
     */
    public float advance(double elapsedSeconds, boolean wanted, double blendInSeconds, double blendOutSeconds) {
        float target = wanted ? FULL : NONE;
        double duration = wanted ? blendInSeconds : blendOutSeconds;
        if (!Double.isFinite(elapsedSeconds) || elapsedSeconds <= 0.0) {
            return weight;
        }
        if (!Double.isFinite(duration) || duration <= 0.0) {
            weight = target;
            return weight;
        }
        float step = (float) Math.min(1.0, elapsedSeconds / duration);
        if (weight < target) {
            weight = Math.min(target, weight + step);
        } else if (weight > target) {
            weight = Math.max(target, weight - step);
        }
        return weight;
    }

    /**
     * @param weight the weight to force, clamped into {@code [0, 1]}
     * @return that weight
     */
    public float set(float weight) {
        this.weight = Float.isFinite(weight) ? Math.max(NONE, Math.min(FULL, weight)) : NONE;
        return this.weight;
    }

    /** Forgets the ramp, so the next pose starts from nothing. */
    public void reset() {
        weight = NONE;
    }
}
