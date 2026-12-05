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

    // The directional walking blend *inside* the sprint family. Each switch decides whether the walk may be mixed into
    // that one sprint pose, so a strafing sprint leans the way the player moves and the walk <-> sprint hand-offs no longer
    // jump between two unrelated poses. They are independent: a pack or a preference can keep the walk out of the loop but
    // let it carry the recovery, or the other way round.
    public static final boolean WALKING_WITH_RUN_START = false;
    public static final boolean WALKING_WITH_RUN_END = false;
    public static final boolean WALKING_WITH_SPRINTING = false;

    // Firing animations
    public static final boolean FIRING_WITH_WALKING = true;
    public static final boolean FIRING_WITH_IDLE = true;
    public static final boolean FIRING_WITH_JUMPING = true;

    // Inspect animations
    public static final boolean INSPECT_WITH_WALKING = true;
    public static final boolean INSPECT_WITH_IDLE = true;
    // A jump must not cancel or replace an inspection: the airborne pose is composed over the clip instead, and the landing
    // returns through the normal locomotion states.
    public static final boolean INSPECT_WITH_JUMPING = false;
    // The run never composes under an inspection. A *grounded* inspection on a sprinting player renders the directional
    // walking blend instead of the run (MovementLayer#setInspectGroundedWalk), so the inspection keeps its action pose while
    // the walk still shows where the player is going; that walk's playback speed while sprinting is tuned in
    // InspectAnimationConfig#SPRINT_MOVEMENT_ANIMATION_SPEED (nothing else uses that value).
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
    public static final boolean DRAW_WITH_JUMPING = false;

    // Holstering animations
    public static final boolean HOLSTER_WITH_WALKING = true;
    public static final boolean HOLSTER_WITH_IDLE = true;
    public static final boolean HOLSTER_WITH_RUNNING = true;
    public static final boolean HOLSTER_WITH_JUMPING = true;

}

