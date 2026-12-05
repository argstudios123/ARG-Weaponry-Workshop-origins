package com.arg_studios.arg_weaponry.weapon.animation;

/**
 * The first-person locomotion state machine, a port of Vic's Point Blank's
 * {@code FirstPersonWalkingAnimationHandler#createFirstPersonAnimationStateMachine()} (26.1.2 / 2.2.0).
 *
 * <h2>What was ported, and how it was read</h2>
 * <p>The reference builds its machine from twenty-four {@code withTransition(from, to, guard)} registrations whose guards
 * are lambdas over a {@code PlayerWalkingStateContext}. The guards below are that table, in the same order, with the same
 * meaning; the grace windows, the direction keys, the sprint-intent semantics and the draw gates are taken from it rather
 * than invented. The important, non-obvious properties are:</p>
 * <ul>
 *   <li><strong>One-shots own the state until they finish.</strong> Every transition that leaves {@code COMPLETE_RUNNING}
 *   carries {@code !isPlayingAnimation(complete_running)}, and the transition into {@code RUNNING} carries
 *   {@code !isPlayingAnimation(prepare_running)}. Here that is {@code completeFinished} / {@code prepareFinished}: the
 *   terminal clip plays out, and only then does the machine move on. This is what makes a sprint read as one movement
 *   instead of a stack of interruptions.</li>
 *   <li><strong>Sprint intent outranks the walking states.</strong> All four walking states require
 *   {@code !sprintIntent || slow}, so holding the sprint key can never flicker between walk and run.</li>
 *   <li><strong>Landing goes straight to a movement state.</strong> {@code OFF_GROUND} transitions to
 *   {@code WALKING}/{@code WALKING_*}/{@code STANDING}/{@code PREPARE_RUNNING} directly - never through a "landing" state
 *   that would restart a cycle.</li>
 *   <li><strong>Airborne sprinting is its own state</strong> ({@code OFF_GROUND_SPRINTING}) and returns to
 *   {@code RUNNING} on contact, so a sprint-jump continues the running cycle instead of ending it.</li>
 *   <li><strong>A draw suppresses walking for a moment</strong> ({@code postDrawGrace}, 90 ms in the reference), which keeps
 *   the weapon from bobbing before it is in the hands.</li>
 * </ul>
 *
 * <p>Pure and clock-free: the caller passes the facts and receives the state, so the whole table is unit tested without a
 * game.</p>
 */
public final class LocomotionStateMachine {

    /**
     * The facts one evaluation needs.
     *
     * @param applicable       whether a first-person locomotion layer may exist at all (a held weapon in first person);
     *                         {@code false} forces {@link LocomotionState#NONE}
     * @param movementIntent   movement intent with the grace period, see {@link LocomotionIntent}
     * @param sprintIntent     sprint intent with the grace period, see {@link LocomotionIntent}
     * @param forward          whether the forward key is held
     * @param backward         whether the backward key is held
     * @param left             whether the left key is held
     * @param right            whether the right key is held
     * @param moving           whether the analog move vector is non-zero
     * @param onGround         whether the player is on the ground
     * @param sprinting        whether the player is sprinting (the stabilised flag, not the raw key)
     * @param slow             whether the player is moving slowly in vanilla's sense
     * @param aiming           whether the weapon is aiming
     * @param firing           whether a shot clip is playing
     * @param offGroundAllowed whether an airborne state may be entered, see {@link LocomotionIntent#offGroundAllowed()}
     * @param postDrawGrace    whether the post-draw locomotion grace is still running
     * @param sprintReprime    whether a draw released a running sequence that has not been re-primed yet (see rule 9b)
     * @param prepareFinished  whether the prepare-running clip has finished (or does not exist)
     * @param completeFinished whether the complete-running clip has finished (or does not exist)
     */
    public record Facts(boolean applicable, boolean movementIntent, boolean sprintIntent, boolean forward,
                        boolean backward, boolean left, boolean right, boolean moving, boolean onGround,
                        boolean sprinting, boolean slow, boolean aiming, boolean firing, boolean offGroundAllowed,
                        boolean postDrawGrace, boolean drawGrace, boolean holdJustEnded, boolean sprintReprime,
                        boolean prepareFinished, boolean completeFinished) {
    }

    private LocomotionState state = LocomotionState.NONE;

    /**
     * Whether the recovery ({@code run_end}) of the current <em>airborne</em> sprint interlude has already played.
     *
     * <p>An airborne sprint interlude has exactly one recovery. It is opened when the machine enters {@link
     * LocomotionState#COMPLETE_RUNNING} while the feet are off the ground - either from the manual "stop sprinting" release
     * (rule 10a) or from an action's exit (rule 1e) - and it is closed by the next touch-down, which is the only thing that
     * starts a genuinely new sprint cycle. While it is open, a release can no longer request the recovery a second time:
     * rule 1f parks the machine back in {@link LocomotionState#OFF_GROUND_SPRINTING} after the action's recovery, and
     * without this flag the ordinary release rule would immediately replay the very clip that has just finished - the
     * reported "RUN_END plays twice" after an airborne inspection or reload. That is the airborne counterpart of rule 1d,
     * which keeps a release straight after an action from re-playing a ground recovery.</p>
     */
    private boolean airborneRecoveryPlayed;

    /** @return the current state, never {@code null}. */
    public LocomotionState state() {
        return state;
    }

    /**
     * Evaluates one tick and advances the machine if a transition fires.
     *
     * @param facts the facts of this tick
     * @return the state after this tick, never {@code null}
     */
    public LocomotionState update(Facts facts) {
        LocomotionState previous = state;
        // The episode is read before this tick resolves, so the correction below can tell "the recovery this tick is
        // starting" apart from "the recovery this interlude has already played".
        boolean recoveryAlreadyPlayed = airborneRecoveryPlayed;
        LocomotionState resolved = next(facts, previous);
        // [Recovery episodes] One recovery per airborne sprint interlude. Rule 1f parks the machine back in the sprint-jump
        // pose when an action's recovery has finished; if the player let go of the sprint while the action was ending, the
        // ordinary release rule (10a) would fire on the very next tick and replay the clip that has just finished - the
        // reported "RUN_END plays twice" out of an airborne inspection or reload. The release has already been answered, so
        // the pose settles onto the plain airborne hold instead. This only ever rewrites a *second* request for the same
        // interlude: the first release, the first action exit and every grounded hand-over reach the same states they always
        // did, because the episode only opens when a recovery actually starts in the air.
        if (resolved == LocomotionState.COMPLETE_RUNNING && recoveryAlreadyPlayed
                && previous == LocomotionState.OFF_GROUND_SPRINTING && !facts.onGround()) {
            resolved = LocomotionState.OFF_GROUND;
        }
        // Entering the recovery with the feet off the ground opens this interlude's episode; touching down closes it, so the
        // next sprint - which has to be re-entered through run_start or the run loop - gets a recovery of its own again.
        if (resolved == LocomotionState.COMPLETE_RUNNING) {
            airborneRecoveryPlayed = !facts.onGround();
        } else if (!resolved.isOffGround()) {
            airborneRecoveryPlayed = false;
        }
        state = resolved;
        return state;
    }

    /** Forgets the current state, so the next update starts from {@link LocomotionState#NONE}. */
    public void reset() {
        state = LocomotionState.NONE;
        airborneRecoveryPlayed = false;
    }

    /**
     * Adopts a state without evaluating a tick.
     *
     * <p>Used when a locomotion track is carried from one weapon to another: the incoming weapon's machine has to continue
     * from the state the outgoing one ended in, so the transition table sees the same {@code from} as before and cannot fire
     * a spurious entry (or skip the guard that keeps a one-shot clip owned).</p>
     *
     * @param adopted the state to continue from, {@code null} means {@link LocomotionState#NONE}
     */
    public void seed(LocomotionState adopted) {
        state = adopted == null ? LocomotionState.NONE : adopted;
    }

    /**
     * The transition table, in the reference's registration order.
     *
     * @param facts the facts of this tick
     * @param from  the current state
     * @return the state this tick ends in
     */
    static LocomotionState next(Facts facts, LocomotionState from) {
        if (!facts.applicable()) {
            return LocomotionState.NONE;
        }
        // 1. First entry: the idle pose. The machine only exists inside first person with a weapon in hand.
        if (from == LocomotionState.NONE) {
            return LocomotionState.STANDING;
        }
        // 1a. Aiming cancels the running branch immediately. Waiting for a run-end recovery would leave sprint animation on
        // screen after ADS started; the aiming walk (or the idle pose when standing) is the only valid destination. This
        // also covers a sprint that was cancelled on the same tick by the player-side restriction.
        if (facts.aiming() && (from.isRunningSequence() || from == LocomotionState.OFF_GROUND_SPRINTING)) {
            if (!facts.onGround()) {
                return LocomotionState.OFF_GROUND;
            }
            return facts.moving() && !facts.postDrawGrace() ? LocomotionState.WALKING_AIMING : LocomotionState.STANDING;
        }
        // 1b. A weapon draw owns the pose for its whole duration (drawGrace). A running sequence must not survive it unseen,
        // or run_start is consumed under the suppressed draw overlay and the player pops straight into the run loop when the
        // draw ends. Release it to the idle stand here so the machine re-primes through PREPARE_RUNNING (run_start) after the
        // draw. Keyed on the draw flag, not the generic post-action grace, so a shot or a reload never interrupts this way.
        if (facts.drawGrace() && facts.onGround() && from.isRunningSequence()) {
            return LocomotionState.STANDING;
        }
        // 1c. A reload or an inspection holds the running sequence suppressed for its whole duration (the *_WITH_SPRINTING
        // permission forbids the run from composing under it) WITHOUT releasing it to idle - so the moment the action ends the
        // machine must re-prime the sprint through PREPARE_RUNNING (run_start) instead of snapping the still-running state
        // straight back into the run loop. Only fires on the touch edge (holdJustEnded) and only from the run loop, so it
        // plays run_start once; if the player released the sprint, rule 1d below hands the pose straight back to the walk or
        // the idle instead.
        if (facts.holdJustEnded() && from == LocomotionState.RUNNING && facts.sprintIntent() && !facts.aiming()) {
            return LocomotionState.PREPARE_RUNNING;
        }
        // 1d. The mirror image of 1c: the action has just ended and the player is *not* sprinting any more. The run never
        // composed under the action (the *_WITH_SPRINTING permission forbids it), so there is no visible sprint to wind
        // down - playing run_end here would drop the weapon into a sprint pose the player has not seen for the whole action
        // and then pick it up again (the reported "run-end recovery under a reload"). Release the run straight to the walk
        // or the idle the player is actually inputting; the direction is the same dominant-weight fact the walking rules
        // use, and a player with no movement intent lands on the idle stand. A later sprint request then enters through
        // rule 9 (PREPARE_RUNNING), which is the fresh sprint entry the action's end is supposed to give.
        if (facts.holdJustEnded() && from == LocomotionState.RUNNING && !facts.sprintIntent() && !facts.aiming()
                && facts.onGround()) {
            if (facts.movementIntent()) {
                if (facts.forward()) {
                    return LocomotionState.WALKING;
                }
                if (facts.backward()) {
                    return LocomotionState.WALKING_BACKWARD;
                }
                if (facts.left()) {
                    return LocomotionState.WALKING_LEFT;
                }
                if (facts.right()) {
                    return LocomotionState.WALKING_RIGHT;
                }
            }
            return LocomotionState.STANDING;
        }
        // 1e. The airborne mirror of 1c: a reload or an inspection just ended while the player is still sprinting through
        // the air. The sprint-jump pose must not snap straight back on - the run was suppressed for the action's whole
        // duration, so there is nothing on screen to continue - and it must not be replaced by a jump or an idle pose
        // either: the authored run_end recovery plays in full, exactly as it does when the sprint is released in the air
        // (rule 10a), and rule 1f is what picks the sprint-jump pose back up once that clip has finished. Three narrowings
        // keep every other airborne hand-over out of it: the hold edge is the only trigger (a manual "stop sprinting"
        // release keeps going through rule 10a), the sprint must still be held, and a *draw* is excluded by
        // {@code sprintReprime} - a draw has its own airborne contract (rule 1b holds the sprint-jump pose and rule 9b
        // re-primes the sprint on the touch-down), so it must never be turned into a recovery.
        if (facts.holdJustEnded() && from == LocomotionState.OFF_GROUND_SPRINTING && facts.sprintIntent()
                && !facts.aiming() && !facts.onGround() && !facts.sprintReprime()) {
            return LocomotionState.COMPLETE_RUNNING;
        }
        // 1f. The end of that recovery while the feet are still off the ground and the sprint is still held: the
        // sprint-jump pose resumes directly. Without this the machine reached the ordinary "recovery finished" rules, whose
        // airborne destination is the *plain* off-ground pose (rule 12) or the prepare phase (rule 9's recovery branch) -
        // one drops a sprinting player out of the sprint pose, the other plays run_start in mid-air even though the sprint
        // never stopped. Rule 1f only matches the held-sprint case, so releasing the sprint in the air still settles onto
        // the plain airborne hold through rule 12.
        if (from == LocomotionState.COMPLETE_RUNNING && !facts.onGround() && facts.completeFinished()
                && facts.sprintIntent() && !facts.aiming() && shouldKeepRunning(facts)) {
            return LocomotionState.OFF_GROUND_SPRINTING;
        }

        boolean grounded = from == LocomotionState.STANDING || from.isWalking();
        boolean airborneSource = grounded || from == LocomotionState.OFF_GROUND;

        // 2. Left the ground while standing or walking, and the sprint does not own this jump.
        if (grounded && !facts.onGround() && !facts.sprinting() && facts.offGroundAllowed()) {
            return LocomotionState.OFF_GROUND;
        }
        // 3. The last running step took the player off the ground forward.
        if (from == LocomotionState.COMPLETE_RUNNING && facts.moving() && !facts.onGround()
                && (!facts.sprinting() || facts.slow()) && facts.forward() && !facts.aiming()
                && facts.offGroundAllowed() && facts.completeFinished()) {
            return LocomotionState.OFF_GROUND;
        }
        // 4. A sprint-jump keeps the sprinting branch.
        if ((from == LocomotionState.RUNNING || from == LocomotionState.OFF_GROUND_SPRINTING)
                && !facts.onGround() && facts.sprinting() && !facts.aiming() && facts.offGroundAllowed()) {
            return LocomotionState.OFF_GROUND_SPRINTING;
        }
        // 5. Jumping out of the prepare phase: the run has not started, so the airborne sprint pose takes over.
        if (from == LocomotionState.PREPARE_RUNNING && facts.sprintIntent() && !facts.aiming() && !facts.onGround()
                && !facts.slow() && facts.offGroundAllowed() && facts.prepareFinished()) {
            return LocomotionState.OFF_GROUND_SPRINTING;
        }
        // 6. Walking while aiming has its own pose.
        // <p>The airborne state is a source here as well, and it must be: every ordinary walking rule below refuses an
        // aiming player, so the aim walk is the <em>only</em> ground destination an aiming player has. Without the
        // airborne source, a player who lands while still aiming and moving matches no rule at all, the machine stays in
        // {@code OFF_GROUND} with the player already on the ground - the jump pose keeps playing (its airtime clock keeps
        // running, so the loop never ends), the landing reaction can never start because no touch-down edge is crossed,
        // and the aim walk only resumes once the aim or the movement stops. That is the jump glitch that was reported as
        // "worse while aiming". The reference's directional from-lists contain {@code off_ground} for exactly this reason;
        // this is the aiming branch of the same rule.</p>
        if ((grounded || from == LocomotionState.OFF_GROUND) && facts.moving() && facts.onGround()
                && !facts.sprintIntent() && !facts.postDrawGrace() && facts.aiming()) {
            return LocomotionState.WALKING_AIMING;
        }
        if (from == LocomotionState.COMPLETE_RUNNING && facts.moving() && facts.onGround() && !facts.sprintIntent()
                && facts.aiming() && facts.completeFinished()) {
            return LocomotionState.WALKING_AIMING;
        }
        // 7. Directional walking, in the reference's priority order: forward, backward, left, right.
        if (walkingFrom(from, LocomotionState.WALKING) && facts.moving() && facts.onGround()
                && (!facts.sprintIntent() || facts.slow()) && !facts.postDrawGrace() && facts.forward()
                && !facts.aiming()) {
            return LocomotionState.WALKING;
        }
        if (from == LocomotionState.COMPLETE_RUNNING && facts.moving() && facts.onGround()
                && (!facts.sprintIntent() || facts.slow()) && facts.forward() && !facts.aiming()
                && facts.completeFinished()) {
            return LocomotionState.WALKING;
        }
        if (walkingFrom(from, LocomotionState.WALKING_BACKWARD) && facts.moving() && facts.onGround()
                && (!facts.sprinting() || facts.slow()) && !facts.postDrawGrace() && facts.backward()
                && !facts.aiming()) {
            return LocomotionState.WALKING_BACKWARD;
        }
        if (from == LocomotionState.COMPLETE_RUNNING && facts.moving() && facts.onGround()
                && (!facts.sprinting() || facts.slow()) && facts.backward() && !facts.aiming()
                && facts.completeFinished()) {
            return LocomotionState.WALKING_BACKWARD;
        }
        if (walkingFrom(from, LocomotionState.WALKING_LEFT) && facts.moving() && facts.onGround()
                && (!facts.sprinting() || facts.slow()) && !facts.postDrawGrace() && facts.left() && !facts.aiming()) {
            return LocomotionState.WALKING_LEFT;
        }
        if (from == LocomotionState.COMPLETE_RUNNING && facts.moving() && facts.onGround()
                && (!facts.sprinting() || facts.slow()) && facts.left() && !facts.aiming()
                && facts.completeFinished()) {
            return LocomotionState.WALKING_LEFT;
        }
        if (walkingFrom(from, LocomotionState.WALKING_RIGHT) && facts.moving() && facts.onGround()
                && (!facts.sprinting() || facts.slow()) && !facts.postDrawGrace() && facts.right() && !facts.aiming()) {
            return LocomotionState.WALKING_RIGHT;
        }
        if (from == LocomotionState.COMPLETE_RUNNING && facts.moving() && facts.onGround()
                && (!facts.sprinting() || facts.slow()) && facts.right() && !facts.aiming()
                && facts.completeFinished()) {
            return LocomotionState.WALKING_RIGHT;
        }
        // 8. Nothing held any more: the idle pose.
        if (grounded && from != LocomotionState.STANDING && facts.onGround() && !facts.movementIntent()) {
            return LocomotionState.STANDING;
        }
        if (from == LocomotionState.OFF_GROUND && facts.onGround() && !facts.movementIntent()) {
            return LocomotionState.STANDING;
        }
        if (from == LocomotionState.COMPLETE_RUNNING && facts.onGround() && !facts.movementIntent()
                && facts.completeFinished()) {
            return LocomotionState.STANDING;
        }
        // 9. Sprinting forward: the prepare phase, from the ground or from the air.
        if (airborneSource && facts.sprintIntent() && !facts.aiming() && facts.moving() && !facts.postDrawGrace()
                && facts.forward() && !facts.slow() && !facts.firing()) {
            return LocomotionState.PREPARE_RUNNING;
        }
        if (from == LocomotionState.COMPLETE_RUNNING && facts.sprintIntent() && !facts.aiming() && facts.moving()
                && !facts.postDrawGrace() && facts.forward() && !facts.slow() && !facts.firing()
                && facts.completeFinished()) {
            return LocomotionState.PREPARE_RUNNING;
        }
        // 9b. Touch-down of a sprint-jump that a weapon draw interrupted. Rule 1b releases a running sequence when a draw
        // owns the pose, but its destination (STANDING) is a ground state, so it cannot fire while the player is airborne:
        // the sprint-jump pose is the correct pose there and the state machine must keep it. The release is therefore
        // remembered (sprintReprime) and applied here, on the touch-down, so the sprint resumes through run_start exactly
        // as it does from the ground (rule 1b -> rule 9) instead of taking rule 10 straight into the run loop. Without
        // this, whether run_start played at all depended only on whether the switch, the jump and the landing happened to
        // overlap. A sprint that was released during the draw is not re-primed: the touch-down goes to the idle stand and
        // the ordinary ground rules pick the walk up on the next tick, so no sprint pose is forced.
        if (from == LocomotionState.OFF_GROUND_SPRINTING && facts.onGround() && facts.sprintReprime()
                && !facts.aiming()) {
            return facts.sprintIntent() ? LocomotionState.PREPARE_RUNNING : LocomotionState.STANDING;
        }
        // 10. The running sequence itself.
        if (from == LocomotionState.OFF_GROUND_SPRINTING && facts.onGround() && !facts.aiming()) {
            return LocomotionState.RUNNING;
        }
        // 10a. A sprint released while still airborne plays the running-end recovery, then settles onto the off-ground idle.
        // <p>Releasing the sprint key in the air is a deliberate "stop sprinting" gesture, so the authored {@code run_end}
        // lowering of the weapon plays and the pose then settles onto the plain airborne hold rather than snapping straight
        // from the sprint-jump pose to the idle one. Because {@code run_end} is a ground-authored clip, the movement layer
        // only fires a landing reaction on a genuine touch-down (see {@code MovementLayer#enter}); playing the recovery while
        // airborne therefore never plays the landing clip.</p>
        if (from == LocomotionState.OFF_GROUND_SPRINTING && !facts.onGround() && !shouldKeepRunning(facts)) {
            return LocomotionState.COMPLETE_RUNNING;
        }
        if (from == LocomotionState.PREPARE_RUNNING && facts.sprintIntent() && facts.movementIntent() && facts.onGround()
                && facts.forward() && !facts.slow() && facts.prepareFinished()) {
            return LocomotionState.RUNNING;
        }
        if (from == LocomotionState.PREPARE_RUNNING && !shouldKeepRunning(facts)) {
            return LocomotionState.COMPLETE_RUNNING;
        }
        if ((from == LocomotionState.RUNNING || from == LocomotionState.OFF_GROUND_SPRINTING)
                && !shouldKeepRunning(facts)) {
            return LocomotionState.COMPLETE_RUNNING;
        }
        // 11. Touch-down safety net: an airborne state may never survive the tick the player is back on the ground.
        // <p>The rules above encode the reference's guards, and a guard combination with no match used to leave the
        // machine in {@code OFF_GROUND} while the player stood on the ground - a sprint intent held with only a strafe
        // input is one such combination, because every walking rule refuses a sprint intent and the prepare-run rule
        // requires a forward input. In that stale state {@code airTime} kept advancing, so the jump loop kept playing and
        // the weapon stayed lifted above the crosshair although no jump was happening. The pose must return to a ground
        // state on the same tick the feet do; the landing reaction and the next tick's normal state selection still run.</p>
        if (from.isOffGround() && facts.onGround()) {
            if (facts.moving() && !facts.postDrawGrace()) {
                if (facts.aiming()) {
                    return LocomotionState.WALKING_AIMING;
                }
                if (facts.forward()) {
                    return LocomotionState.WALKING;
                }
                if (facts.backward()) {
                    return LocomotionState.WALKING_BACKWARD;
                }
                if (facts.left()) {
                    return LocomotionState.WALKING_LEFT;
                }
                if (facts.right()) {
                    return LocomotionState.WALKING_RIGHT;
                }
            }
            return LocomotionState.STANDING;
        }
        // 12. An airborne running-end recovery settles onto the off-ground idle once its clip has played out. The feet are
        // still in the air, so the destination is the plain airborne state and never a walking state; the ground rules above
        // only apply once the player has actually landed. A re-pressed sprint is caught earlier (rule 9), so holding the
        // sprint key again still restarts the sprint from the air.
        if (from == LocomotionState.COMPLETE_RUNNING && !facts.onGround() && facts.completeFinished()) {
            return LocomotionState.OFF_GROUND;
        }
        return from;
    }

    /**
     * @param facts the facts of this tick
     * @return whether the sprint goes on: the reference's
     *         {@code hasSprintIntent && !isMovingSlowly && hasMovementIntent && isMovingForward}
     */
    static boolean shouldKeepRunning(Facts facts) {
        return facts.sprintIntent() && !facts.slow() && facts.movementIntent() && facts.forward();
    }

    /**
     * @param from    the current state
     * @param exclude the one walking state that must not transition to the caller's target
     * @return whether {@code from} may enter a directional walking state
     */
    private static boolean walkingFrom(LocomotionState from, LocomotionState exclude) {
        if (from == exclude) {
            return false;
        }
        // The reference's from-lists for the directional transitions are {off_ground, standing, every other walking state}.
        return from == LocomotionState.OFF_GROUND || from == LocomotionState.STANDING || from.isWalking();
    }
}


