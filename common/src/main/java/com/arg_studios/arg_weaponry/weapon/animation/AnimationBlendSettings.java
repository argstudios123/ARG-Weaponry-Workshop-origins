package com.arg_studios.arg_weaponry.weapon.animation;

/**
 * Java switches for the animation categories every weapon action may blend with.
 *
 * <p>These are compile-time constants: after editing one, rebuild the {@code common} module so
 * {@link AnimationActionPriority}, the class that reads them, is recompiled too. Replacing only this class file in an
 * existing build output leaves the old values inlined in its consumers and the change has no effect in game.</p>
 */
// here Control the ANimation blending settings by Java Default this is what I like
public final class AnimationBlendSettings {

    private AnimationBlendSettings() {
    }


    // Default locomotion blending (the locomotion layer itself, not a weapon action)
    public static final boolean IDLE_WITH_WALKING = true;
    public static final boolean IDLE_WITH_JUMPING = true;
    public static final boolean WALKING_WITH_JUMPING = true;

    // Firing animations
    public static final boolean FIRING_WITH_WALKING = true;
    public static final boolean FIRING_WITH_IDLE = true;
    public static final boolean FIRING_WITH_JUMPING = true;

    // Inspect animations
    public static final boolean INSPECT_WITH_WALKING = true;
    public static final boolean INSPECT_WITH_IDLE = true;
    public static final boolean INSPECT_WITH_JUMPING = false;
    public static final boolean INSPECT_WITH_SPRINTING = false;

    // Reloading animations
    public static final boolean RELOADING_WITH_WALKING = true;
    public static final boolean RELOADING_WITH_WALK_AIMING = true;
    public static final boolean RELOADING_WITH_JUMPING = false;
    public static final boolean RELOADING_WITH_SPRINTING = false;
    public static final boolean RELOADING_WITH_IDLE = true;

    // Drawing animations
    public static final boolean DRAW_WITH_WALKING = true;
    public static final boolean DRAW_WITH_IDLE = true;
    public static final boolean DRAW_WITH_RUNNING = false;
    public static final boolean DRAW_WITH_JUMPING = true;

    // Holstering animations
    public static final boolean HOLSTER_WITH_WALKING = true;
    public static final boolean HOLSTER_WITH_IDLE = true;
    public static final boolean HOLSTER_WITH_RUNNING = true;
    public static final boolean HOLSTER_WITH_JUMPING = true;

}

