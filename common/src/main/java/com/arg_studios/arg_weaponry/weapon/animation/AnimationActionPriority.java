package com.arg_studios.arg_weaponry.weapon.animation;

/**
 * The priority and blend-permission rules between a weapon action and the other animation categories.
 *
 * <p>Locomotion is a persistent layer: its timeline keeps advancing while an action plays so a walk can resume where it
 * left off. This class decides whether that layer may also <em>compose</em> into the action, and whether the action may
 * cross-fade from the pose the player is looking at. Both decisions are per action and per locomotion category, and both
 * read {@link AnimationBlendSettings} - the settings live there and are read nowhere else.</p>
 *
 * <h2>What a permitted combination changes</h2>
 * <ul>
 *     <li><strong>Allowed</strong> - the movement layer contributes its root motion under the action's own pose (the
 *     overlay is composed at its normal weight), and the cross-fade into the action starts from the displayed pose, which
 *     contains that overlay.</li>
 *     <li><strong>Forbidden</strong> - the overlay is not composed at all and the cross-fade into the action is skipped, so
 *     the action switches without blending with that category. Firing keeps its cross-fade from the base clip, because a
 *     shot fades from the idle base and never from the gait (the gait is additive).</li>
 * </ul>
 *
 * <p>Walk aiming is the authored {@code walk_aiming} clip: {@code walkAimingClip} is only true when the movement layer is
 * in {@link LocomotionState#WALKING_AIMING} <em>and</em> its bound animation resource contains that clip. A pack that
 * authors none falls back to the directional walk blend and is governed by the ordinary walking permission.</p>
 *
 * <p>Sprinting is keyed on the layer's own sprint fact as well as on the state: {@code complete_running} is the run-end
 * recovery and keeps playing after the sprint is released, so it is ordinary running and belongs to the walking permission.
 * A sprint-jump is airborne and is classified as jumping, which is checked first.</p>
 *
 * <p>A draw and a holster are separate arguments because the equip clip knows which one it is; nothing here guesses from a
 * clip name. When no action owns playback nothing is suppressed, so ordinary locomotion is never affected.</p>
 *
 * <p>This class is pure and is the single place the controller and its regression tests read the rule from.</p>
 */
public final class AnimationActionPriority {

    private AnimationActionPriority() {
    }

    /**
     * @param firing         whether a shot clip owns playback
     * @param reloading      whether a reload clip owns playback
     * @param inspecting     whether an inspection clip owns playback
     * @param drawing        whether a draw clip owns playback
     * @param holstering     whether a holster clip owns playback
     * @param locomotion     the locomotion state that wants to contribute, may be {@code null}
     * @param walkAimingClip whether the movement layer is using an authored {@code walk_aiming} clip
     * @return whether the locomotion pose must not be composed at all
     */
    public static boolean suppressesLocomotion(boolean firing, boolean reloading, boolean inspecting,
                                                boolean drawing, boolean holstering, LocomotionState locomotion,
                                                boolean walkAimingClip) {
        // The equip clip outranks every other owner, then reload, then inspection, then a shot. Only one flag is ever true,
        // but the order keeps the answer stable if a caller reports a stale pair.
        if (holstering) {
            return !equippingAllowsLocomotion(locomotion,
                    AnimationBlendSettings.HOLSTER_WITH_WALKING,
                    AnimationBlendSettings.HOLSTER_WITH_IDLE,
                    AnimationBlendSettings.HOLSTER_WITH_RUNNING,
                    AnimationBlendSettings.HOLSTER_WITH_JUMPING);
        }
        if (drawing) {
            return !equippingAllowsLocomotion(locomotion,
                    AnimationBlendSettings.DRAW_WITH_WALKING,
                    AnimationBlendSettings.DRAW_WITH_IDLE,
                    AnimationBlendSettings.DRAW_WITH_RUNNING,
                    AnimationBlendSettings.DRAW_WITH_JUMPING);
        }
        if (reloading) {
            return !reloadingAllowsLocomotion(locomotion, walkAimingClip,
                    AnimationBlendSettings.RELOADING_WITH_WALKING,
                    AnimationBlendSettings.RELOADING_WITH_IDLE,
                    AnimationBlendSettings.RELOADING_WITH_JUMPING,
                    AnimationBlendSettings.RELOADING_WITH_SPRINTING,
                    AnimationBlendSettings.RELOADING_WITH_WALK_AIMING);
        }
        if (inspecting) {
            return !inspectingAllowsLocomotion(locomotion,
                    AnimationBlendSettings.INSPECT_WITH_WALKING,
                    AnimationBlendSettings.INSPECT_WITH_IDLE,
                    AnimationBlendSettings.INSPECT_WITH_JUMPING,
                    AnimationBlendSettings.INSPECT_WITH_SPRINTING);
        }
        return firing && !firingAllowsLocomotion(locomotion,
                AnimationBlendSettings.FIRING_WITH_WALKING,
                AnimationBlendSettings.FIRING_WITH_IDLE,
                AnimationBlendSettings.FIRING_WITH_JUMPING);
    }

    /**
     * @return the movement overlay's target weight: {@code 0} for a suppressed category, {@code 1} otherwise
     */
    public static double movementWeight(boolean firing, boolean reloading, boolean inspecting, boolean drawing,
                                        boolean holstering, LocomotionState locomotion, boolean walkAimingClip) {
        return suppressesLocomotion(firing, reloading, inspecting, drawing, holstering, locomotion, walkAimingClip)
                ? 0.0 : 1.0;
    }

    /**
     * Whether a new action should fade from the last pose the player actually saw, including the
     * locomotion/aim overlays, rather than from the base clip alone. This is what lets a hard
     * locomotion suppression start without a one-frame offset snap.
     */
    public static boolean usesDisplayedBlendSource(boolean firing, boolean reloading, boolean inspecting,
                                                   boolean equipping) {
        return reloading || inspecting || equipping;
    }

    // ------------------------------------------------------------------ entry cross-fades

    /**
     * The cross-fade a shot is allowed to use. A shot's fade source is the base clip, never the gait, so its idle
     * permission is the one that governs it.
     *
     * @param requestedSeconds the cross-fade the caller asked for
     * @param locomotion       the locomotion state the shot starts from, may be {@code null}
     * @return the cross-fade to use, {@code 0} when the replaced idle pose is not permitted
     */
    public static double firingEntryBlend(double requestedSeconds, LocomotionState locomotion) {
        return firingAllowsIdleEntry(locomotion, AnimationBlendSettings.FIRING_WITH_IDLE)
                ? seconds(requestedSeconds) : 0.0;
    }

    /**
     * The cross-fade an inspection is allowed to use. Its fade source is the displayed pose, so a walk, an idle pose or the
     * airborne pose it replaces is gated by the corresponding inspect permission.
     *
     * @param requestedSeconds the cross-fade the caller asked for
     * @param locomotion       the locomotion state the inspection starts from, may be {@code null}
     * @return the cross-fade to use, {@code 0} when the replaced category is not permitted
     */
    public static double inspectingEntryBlend(double requestedSeconds, LocomotionState locomotion) {
        return inspectingAllowsLocomotion(locomotion,
                AnimationBlendSettings.INSPECT_WITH_WALKING,
                AnimationBlendSettings.INSPECT_WITH_IDLE,
                AnimationBlendSettings.INSPECT_WITH_JUMPING,
                AnimationBlendSettings.INSPECT_WITH_SPRINTING) ? seconds(requestedSeconds) : 0.0;
    }

    /**
     * The cross-fade a reload is allowed to use. Its fade source is the displayed pose, so the walk, the actual
     * {@code walk_aiming} pose, the idle pose or the airborne pose it is started from is gated by the corresponding reload
     * permission.
     *
     * @param requestedSeconds the cross-fade the caller asked for
     * @param locomotion       the locomotion state the reload starts from, may be {@code null}
     * @param walkAimingClip   whether the movement layer is using an authored {@code walk_aiming} clip
     * @return the cross-fade to use, {@code 0} when the replaced category is not permitted
     */
    public static double reloadingEntryBlend(double requestedSeconds, LocomotionState locomotion,
                                             boolean walkAimingClip) {
        return reloadingAllowsLocomotion(locomotion, walkAimingClip,
                AnimationBlendSettings.RELOADING_WITH_WALKING,
                AnimationBlendSettings.RELOADING_WITH_IDLE,
                AnimationBlendSettings.RELOADING_WITH_JUMPING,
                AnimationBlendSettings.RELOADING_WITH_SPRINTING,
                AnimationBlendSettings.RELOADING_WITH_WALK_AIMING) ? seconds(requestedSeconds) : 0.0;
    }

    /**
     * The cross-fade a draw is allowed to use.
     *
     * @param requestedSeconds the cross-fade the caller asked for
     * @param locomotion       the locomotion state the draw starts from, may be {@code null}
     * @return the cross-fade to use, {@code 0} when the replaced category is not permitted
     */
    public static double drawingEntryBlend(double requestedSeconds, LocomotionState locomotion) {
        return equippingAllowsEntry(locomotion,
                AnimationBlendSettings.DRAW_WITH_WALKING,
                AnimationBlendSettings.DRAW_WITH_IDLE,
                AnimationBlendSettings.DRAW_WITH_RUNNING,
                AnimationBlendSettings.DRAW_WITH_JUMPING) ? seconds(requestedSeconds) : 0.0;
    }

    /**
     * The cross-fade a holster is allowed to use.
     *
     * @param requestedSeconds the cross-fade the caller asked for
     * @param locomotion       the locomotion state the holster starts from, may be {@code null}
     * @return the cross-fade to use, {@code 0} when the replaced category is not permitted
     */
    public static double holsteringEntryBlend(double requestedSeconds, LocomotionState locomotion) {
        return equippingAllowsEntry(locomotion,
                AnimationBlendSettings.HOLSTER_WITH_WALKING,
                AnimationBlendSettings.HOLSTER_WITH_IDLE,
                AnimationBlendSettings.HOLSTER_WITH_RUNNING,
                AnimationBlendSettings.HOLSTER_WITH_JUMPING) ? seconds(requestedSeconds) : 0.0;
    }

    // ------------------------------------------------------------------ pure decisions

    /**
     * @param locomotion the locomotion state, may be {@code null}
     * @param walking    the firing/walking permission
     * @param idle       the firing/idle permission
     * @param jumping    the firing/jumping permission
     * @return whether a shot may compose that locomotion pose
     */
    static boolean firingAllowsLocomotion(LocomotionState locomotion, boolean walking, boolean idle, boolean jumping) {
        if (jumping(locomotion)) {
            return jumping;
        }
        if (walkingMovement(locomotion)) {
            return walking;
        }
        return idle;
    }

    /**
     * @param locomotion the locomotion state, may be {@code null}
     * @param walking    the inspect/walking permission
     * @param idle       the inspect/idle permission
     * @param jumping    the inspect/jumping permission
     * @param sprint     the inspect/sprinting permission
     * @return whether an inspection may compose that locomotion pose
     */
    static boolean inspectingAllowsLocomotion(LocomotionState locomotion, boolean walking, boolean idle,
                                              boolean jumping, boolean sprint) {
        if (jumping(locomotion)) {
            return jumping;
        }
        if (sprinting(locomotion)) {
            return sprint;
        }
        if (walkingMovement(locomotion)) {
            return walking;
        }
        return idle;
    }

    /**
     * @param locomotion     the locomotion state, may be {@code null}
     * @param walkAimingClip whether the movement layer is using an authored {@code walk_aiming} clip
     * @param walking        the reload/walking permission
     * @param idle           the reload/idle permission
     * @param jumping        the reload/jumping permission
     * @param sprint         the reload/sprinting permission
     * @param walkAiming     the reload/walk-aiming permission
     * @return whether a reload may compose that locomotion pose
     */
    static boolean reloadingAllowsLocomotion(LocomotionState locomotion, boolean walkAimingClip, boolean walking,
                                             boolean idle, boolean jumping, boolean sprint, boolean walkAiming) {
        if (walkAimingClip && locomotion == LocomotionState.WALKING_AIMING) {
            return walkAiming;
        }
        if (jumping(locomotion)) {
            return jumping;
        }
        if (sprinting(locomotion)) {
            return sprint;
        }
        if (walkingMovement(locomotion)) {
            return walking;
        }
        return idle;
    }

    /**
     * @param locomotion the locomotion state, may be {@code null}
     * @param walking    the draw or holster walking permission
     * @param idle       the draw or holster idle permission
     * @param running    the draw or holster running permission
     * @param jumping    the draw or holster jumping permission
     * @return whether a draw or holster may compose that locomotion pose
     */
    static boolean equippingAllowsLocomotion(LocomotionState locomotion, boolean walking, boolean idle, boolean running,
                                             boolean jumping) {
        if (jumping(locomotion)) {
            return jumping;
        }
        if (running(locomotion)) {
            return running;
        }
        if (walkingState(locomotion)) {
            return walking;
        }
        return idle;
    }


    /**
     * @param locomotion  the locomotion state, may be {@code null}
     * @param idleAllowed the firing/idle permission
     * @return whether a shot may cross-fade from that pose
     */
    static boolean firingAllowsIdleEntry(LocomotionState locomotion, boolean idleAllowed) {
        return !idle(locomotion) || idleAllowed;
    }

    /**
     * @param locomotion     the locomotion state, may be {@code null}
     * @param walkingAllowed the draw or holster walking permission
     * @param idleAllowed    the draw or holster idle permission
     * @param runningAllowed the draw or holster running permission
     * @param jumpingAllowed the draw or holster jumping permission
     * @return whether a draw or holster may cross-fade from that pose
     */
    static boolean equippingAllowsEntry(LocomotionState locomotion, boolean walkingAllowed, boolean idleAllowed,
                                        boolean runningAllowed, boolean jumpingAllowed) {
        return equippingAllowsLocomotion(locomotion, walkingAllowed, idleAllowed, runningAllowed, jumpingAllowed);
    }

    /**
     * @param locomotion the locomotion state, may be {@code null}
     * @return whether the state is on the ground and moving, i.e. a walk or one of the running clips
     */
    private static boolean walkingMovement(LocomotionState locomotion) {
        return walkingState(locomotion) || running(locomotion);
    }

    /**
     * @param locomotion the locomotion state, may be {@code null}
     * @return whether the state walks on the ground (the four directions and the aiming walk)
     */
    private static boolean walkingState(LocomotionState locomotion) {
        return locomotion != null && locomotion.isWalking();
    }

    /**
     * @param locomotion the locomotion state, may be {@code null}
     * @return whether the state plays one of the running clips
     */
    private static boolean running(LocomotionState locomotion) {
        return locomotion != null && locomotion.isRunningSequence();
    }

    /**
     * Whether a state is one of the <em>sprint</em> animation states.
     *
     * <p>The shipped libraries author the sprint as three separate clips, and they are the identifiers this classification
     * is keyed on:</p>
     * <ul>
     *     <li>sprint start - {@code anim.model.run_start}, the one-shot {@link LocomotionState#PREPARE_RUNNING};</li>
     *     <li>sprint loop - {@code anim.model.run} (with {@code run_hold} as the authored hold),
     *     {@link LocomotionState#RUNNING};</li>
     *     <li>sprint end - {@code anim.model.run_end}, the recovery {@link LocomotionState#COMPLETE_RUNNING}. The recovery is
     *     the <em>release</em> of the sprint: it keeps playing after the sprint flag and the sprint intent are gone, so it is
     *     ordinary running and is governed by the walking permission, not by the sprinting one.</li>
     *     <li>the sprint-specific airborne clips {@code sprint_jump_start} / {@code sprint_jump_loop} /
     *     {@code off_ground_sprinting} belong to the airborne states, which the callers classify as jumping first.</li>
     * </ul>
     *
     * <p>Keying on the state - the animation that is actually playing - is what makes the permission reliable. The player's
     * {@code isSprinting()} flag is false in several situations in which the run clips still play (low hunger, a held sprint
     * key, the stabiliser's grace), so a flag-based test let the sprint pose blend into a reload or an inspection that had
     * forbidden it.</p>
     *
     * @param locomotion the locomotion state, may be {@code null}
     * @return whether that state plays one of the active sprint clips ({@code run_start} or {@code run})
     */
    private static boolean sprinting(LocomotionState locomotion) {
        return locomotion == LocomotionState.PREPARE_RUNNING || locomotion == LocomotionState.RUNNING;
    }

    /**
     * @param locomotion the locomotion state, may be {@code null}
     * @return whether the state is airborne
     */
    private static boolean jumping(LocomotionState locomotion) {
        return locomotion != null && locomotion.isOffGround();
    }

    /**
     * @param locomotion the locomotion state, may be {@code null}
     * @return whether the idle base clip owns the pose in that state
     */
    private static boolean idle(LocomotionState locomotion) {
        return !walkingMovement(locomotion) && !jumping(locomotion);
    }

    /**
     * @param requestedSeconds a requested cross-fade length
     * @return the length to use, never negative or non-finite
     */
    private static double seconds(double requestedSeconds) {
        return Double.isFinite(requestedSeconds) ? Math.max(0.0, requestedSeconds) : 0.0;
    }
}
