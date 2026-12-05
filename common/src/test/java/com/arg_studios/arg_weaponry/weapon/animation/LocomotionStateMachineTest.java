package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

/**
 * The locomotion state machine: the transition table ported from Vic's Point Blank.
 *
 * <p>Each case is one row of that table, driven through the public entry point so the ordering of the guards is exercised as
 * well: two transitions that both match must resolve to the earlier one, exactly as in the reference.</p>
 */
class LocomotionStateMachineTest {

    /** A tiny mutable builder, so each test states only the facts it is about. */
    private static final class F {
        private boolean applicable = true;
        private boolean movementIntent;
        private boolean sprintIntent;
        private boolean forward;
        private boolean backward;
        private boolean left;
        private boolean right;
        private boolean moving;
        private boolean onGround = true;
        private boolean sprinting;
        private boolean slow;
        private boolean aiming;
        private boolean firing;
        private boolean offGroundAllowed = true;
        private boolean postDrawGrace;
        private boolean drawGrace;
        private boolean holdJustEnded;
        private boolean sprintReprime;
        private boolean prepareFinished = true;
        private boolean completeFinished = true;

        F move() {
            moving = true;
            movementIntent = true;
            return this;
        }

        F forward() {
            forward = true;
            return this;
        }

        F backward() {
            backward = true;
            return this;
        }

        F left() {
            left = true;
            return this;
        }

        F right() {
            right = true;
            return this;
        }

        F sprint() {
            sprintIntent = true;
            sprinting = true;
            return this;
        }

        F sprintIntentOnly() {
            sprintIntent = true;
            return this;
        }

        F airborne() {
            onGround = false;
            return this;
        }

        F aiming() {
            aiming = true;
            return this;
        }

        F firing() {
            firing = true;
            return this;
        }

        F postDrawGrace() {
            postDrawGrace = true;
            return this;
        }

        F drawGrace() {
            drawGrace = true;
            return this;
        }

        F holdJustEnded() {
            holdJustEnded = true;
            return this;
        }

        F sprintReprime() {
            sprintReprime = true;
            return this;
        }

        F prepareRunning() {
            prepareFinished = false;
            return this;
        }

        F completeRunning() {
            completeFinished = false;
            return this;
        }

        F applicable(boolean value) {
            applicable = value;
            return this;
        }

        LocomotionStateMachine.Facts build() {
            return new LocomotionStateMachine.Facts(applicable, movementIntent, sprintIntent, forward, backward, left,
                    right, moving, onGround, sprinting, slow, aiming, firing, offGroundAllowed, postDrawGrace,
                    drawGrace, holdJustEnded, sprintReprime, prepareFinished, completeFinished);
        }
    }

    private static LocomotionState step(LocomotionStateMachine machine, F facts) {
        return machine.update(facts.build());
    }

    private static LocomotionStateMachine walkingForward() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F());
        step(machine, new F().move().forward());
        return machine;
    }

    private static LocomotionStateMachine runningForward() {
        LocomotionStateMachine machine = walkingForward();
        step(machine, new F().move().forward().sprint());
        step(machine, new F().move().forward().sprint());
        return machine;
    }

    @Test
    void aSprintReleasedInTheAirPlaysTheRunEndThenThePlainAirbornePose() {
        LocomotionStateMachine machine = runningForward();
        assertEquals(LocomotionState.RUNNING, machine.state(), "the sprint is running on the ground");

        // The player jumps: the sprinting airborne branch takes over.
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING,
                step(machine, new F().move().forward().sprint().airborne()));

        // The sprint is released while still falling: the running-end recovery plays, still in the air, instead of snapping
        // straight to the idle airborne pose (and never a landing clip - that is the movement layer's touch-down job).
        assertEquals(LocomotionState.COMPLETE_RUNNING,
                step(machine, new F().move().forward().airborne()),
                "releasing the sprint in the air plays the running-end recovery");

        // While run_end is still playing the state is held, so the recovery is not cut short.
        assertEquals(LocomotionState.COMPLETE_RUNNING,
                step(machine, new F().move().forward().airborne().completeRunning()),
                "run_end owns the state until its clip has finished");

        // Once it has played out the pose settles onto the plain airborne hold, never a walking state (the feet are in the air).
        assertEquals(LocomotionState.OFF_GROUND,
                step(machine, new F().move().forward().airborne()),
                "the airborne recovery ends on the off-ground idle");

        // And the touch-down then goes to the ground state as usual.
        assertEquals(LocomotionState.WALKING, step(machine, new F().move().forward()));
    }

    @Test
    void aSprintKeptInTheAirStaysInTheSprintingBranch() {
        LocomotionStateMachine machine = runningForward();
        step(machine, new F().move().forward().sprint().airborne());

        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, step(machine, new F().move().forward().sprint().airborne()),
                "holding the sprint keeps the sprinting airborne pose");
        assertEquals(LocomotionState.RUNNING, step(machine, new F().move().forward().sprint()),
                "and landing continues the run");
    }

    @Test
    void theFirstEntryIsStanding() {
        LocomotionStateMachine machine = new LocomotionStateMachine();

        assertEquals(LocomotionState.NONE, machine.state(), "nothing plays before the first update");
        assertEquals(LocomotionState.STANDING, step(machine, new F()));
    }

    @Test
    void standingWalksForwardAndReturnsToStanding() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F());

        assertEquals(LocomotionState.WALKING, step(machine, new F().move().forward()));
        assertEquals(LocomotionState.STANDING, step(machine, new F()),
                "no movement intent means the idle pose, which is what removes the walk/idle flicker");
    }

    @Test
    void theOtherDirectionsHaveTheirOwnStates() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F());

        assertEquals(LocomotionState.WALKING_BACKWARD, step(machine, new F().move().backward()));
        assertEquals(LocomotionState.WALKING_LEFT, step(machine, new F().move().left()));
        assertEquals(LocomotionState.WALKING_RIGHT, step(machine, new F().move().right()));
    }

    @Test
    void forwardWinsOverTheOtherDirections() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F());

        assertEquals(LocomotionState.WALKING, step(machine, new F().move().forward().backward().left().right()),
                "the reference's transition order puts forward first");
    }

    @Test
    void walkingWhileAimingUsesTheAimingState() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F());

        assertEquals(LocomotionState.WALKING_AIMING, step(machine, new F().move().forward().aiming()));
    }

    @Test
    void sprintingGoesThroughPrepareRunningThenRunning() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F().move().forward());

        assertEquals(LocomotionState.PREPARE_RUNNING, step(machine, new F().move().forward().sprint()));
        assertEquals(LocomotionState.PREPARE_RUNNING, step(machine,
                new F().move().forward().sprint().prepareRunning()),
                "the prepare clip has not finished, so the run must not start");
        assertEquals(LocomotionState.RUNNING, step(machine, new F().move().forward().sprint()));
    }

    @Test
    void releasingSprintDuringPrepareGoesToCompleteRunning() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F().move().forward());
        step(machine, new F().move().forward().sprint());

        assertEquals(LocomotionState.COMPLETE_RUNNING, step(machine, new F().move().forward()),
                "the prepare phase is cut short through the run-end clip, which carries the phase over");
    }

    @Test
    void completeRunningOwnsTheStateUntilItsClipFinished() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F().move().forward());
        step(machine, new F().move().forward().sprint());
        step(machine, new F().move().forward());

        assertEquals(LocomotionState.COMPLETE_RUNNING, step(machine, new F().move().forward().completeRunning()),
                "no ground state is entered while run_end is still playing");
        assertEquals(LocomotionState.WALKING, step(machine, new F().move().forward()),
                "and once it finished the player continues walking, in one step");
    }

    @Test
    void walkingOffALedgeEntersTheAirborneStateAndLandingReturnsToWalking() {
        LocomotionStateMachine machine = walkingForward();

        assertEquals(LocomotionState.OFF_GROUND, step(machine, new F().move().forward().airborne()));
        assertEquals(LocomotionState.WALKING, step(machine, new F().move().forward()),
                "landing goes straight to the movement state, never through a landing clip");
    }

    @Test
    void anAirbornePlayerWithoutMovementIntentStandsOnLanding() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F());
        step(machine, new F().move().forward().airborne());

        assertEquals(LocomotionState.STANDING, step(machine, new F()));
    }

    @Test
    void touchingDownAlwaysLeavesTheAirborneState() {
        LocomotionStateMachine machine = walkingForward();
        assertEquals(LocomotionState.OFF_GROUND, step(machine, new F().move().forward().airborne()),
                "the player leaves the ground");

        // Sprint intent with only a lateral input: every walking rule refuses a sprint intent
        // (!sprintIntent || slow) and the prepare-run rule needs a forward input, so no reference guard
        // matches. Before the touch-down safety net the machine stayed in OFF_GROUND while the player stood
        // on the ground: airTime kept advancing, the jump loop kept playing and the weapon kept floating.
        assertEquals(LocomotionState.WALKING_RIGHT, step(machine, new F().move().right().sprint()),
                "the feet are on the ground, so the pose must be a ground pose on the same tick");
    }

    @Test
    void touchingDownWhileAimingAndMovingBackwardsReturnsToTheAimWalk() {
        LocomotionStateMachine machine = walkingForward();
        assertEquals(LocomotionState.OFF_GROUND, step(machine, new F().move().forward().aiming().airborne()));

        assertEquals(LocomotionState.WALKING_AIMING, step(machine, new F().move().backward().aiming()),
                "the aim walk is the only ground destination an aiming player has");
    }

    @Test
    void aSprintJumpUsesTheSprintingAirborneStateAndResumesRunning() {
        LocomotionStateMachine machine = runningForward();
        assertEquals(LocomotionState.RUNNING, machine.state());

        assertEquals(LocomotionState.OFF_GROUND_SPRINTING,
                step(machine, new F().move().forward().sprint().airborne()));
        assertEquals(LocomotionState.RUNNING, step(machine, new F().move().forward().sprint()),
                "landing continues the sprint instead of ending it");
    }

    @Test
    void aFiringWeaponDoesNotStartASprint() {
        LocomotionStateMachine machine = walkingForward();

        assertEquals(LocomotionState.WALKING, step(machine, new F().move().forward().sprint().firing()),
                "the reference refuses the prepare phase while the gun is firing");
    }

    @Test
    void sprintingWithoutMovementIntentEndsTheRun() {
        LocomotionStateMachine machine = runningForward();

        assertEquals(LocomotionState.COMPLETE_RUNNING, step(machine, new F().sprintIntentOnly()));
    }

    @Test
    void thePostDrawGraceSuppressesWalkingButNotStanding() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F());

        assertEquals(LocomotionState.STANDING, step(machine, new F().move().forward().postDrawGrace()),
                "a weapon that was just drawn does not start bobbing immediately");
    }

    @Test
    void aimingCancelsARunningSprintStraightToTheAimingWalk() {
        LocomotionStateMachine machine = runningForward();

        assertEquals(LocomotionState.WALKING_AIMING,
                step(machine, new F().move().forward().sprint().aiming()),
                "the run_end recovery must not play after ADS starts");
    }

    @Test
    void aimingFromASprintJumpUsesThePlainAirborneState() {
        LocomotionStateMachine machine = runningForward();
        step(machine, new F().move().forward().sprint().airborne());

        assertEquals(LocomotionState.OFF_GROUND,
                step(machine, new F().move().forward().sprint().aiming().airborne()),
                "an aimed airborne player never keeps the sprint-jump pose");
    }

    @Test
    void aSprintFactCannotStartARunWhileAiming() {
        LocomotionStateMachine machine = walkingForward();

        LocomotionState next = step(machine, new F().move().forward().sprint().aiming());

        assertEquals(LocomotionState.WALKING, next,
                "an inconsistent sprint fact still cannot enter a sprint state while aiming");
        assertFalse(next.isRunningSequence());
    }

    @Test
    void releasingAimAllowsTheSprintAgain() {
        LocomotionStateMachine machine = walkingForward();
        step(machine, new F().move().forward().aiming());

        assertEquals(LocomotionState.PREPARE_RUNNING, step(machine, new F().move().forward().sprint()),
                "the restriction is not permanent");
    }

    @Test
    void notApplicableForcesNone() {
        LocomotionStateMachine machine = walkingForward();

        assertEquals(LocomotionState.NONE, step(machine, new F().move().forward().applicable(false)));
        assertEquals(LocomotionState.STANDING, step(machine, new F()),
                "and the machine starts over when first person returns");
    }

    @Test
    void landingWhileAimingAndMovingReturnsToTheAimingWalk() {
        LocomotionStateMachine machine = walkingForward();
        assertEquals(LocomotionState.WALKING_AIMING, step(machine, new F().move().forward().aiming()));

        assertEquals(LocomotionState.OFF_GROUND,
                step(machine, new F().move().forward().aiming().airborne()), "the aiming walk can still jump");

        assertEquals(LocomotionState.WALKING_AIMING, step(machine, new F().move().forward().aiming()),
                "landing while aiming must continue in the aiming walk: every ordinary walking rule refuses an "
                        + "aiming player, so without an airborne source the weapon stays in the jump pose");
    }

    @Test
    void landingWhileAimingAtAStandstillReturnsToStanding() {
        LocomotionStateMachine machine = new LocomotionStateMachine();
        step(machine, new F());
        assertEquals(LocomotionState.OFF_GROUND, step(machine, new F().aiming().airborne()));

        assertEquals(LocomotionState.STANDING, step(machine, new F().aiming()),
                "a jump from a standstill lands back into the idle pose, aiming or not");
    }

    @Test
    void aSprintSuppressedUnderAReloadReprimesThroughRunningStartWhenItEnds() {
        LocomotionStateMachine machine = runningForward();
        // The reload held the run suppressed for its whole duration (the machine never left RUNNING). The tick the hold
        // ends, the run re-primes through run_start instead of snapping straight back into the run loop.
        assertEquals(LocomotionState.PREPARE_RUNNING,
                step(machine, new F().move().forward().sprint().holdJustEnded()),
                "the held run re-primes through PREPARE_RUNNING (run_start) when the reload/inspection ends");
    }

    @Test
    void aReleasedSprintEndsAReloadIntoAWalkNotARunReprime() {
        LocomotionStateMachine machine = runningForward();
        // The player let go of sprint while the reload ran: the hold ends with sprint intent gone, so the walk the player is
        // actually inputting is chosen instead of replaying run_start - and instead of the run_end recovery, which was never
        // on screen under the reload (RELOADING_WITH_SPRINTING = false) and would be a sprint pose appearing out of nowhere.
        LocomotionState next = step(machine, new F().move().forward().holdJustEnded());
        assertEquals(LocomotionState.WALKING, next,
                "no sprint intent on the hold edge releases the run straight to the walk, with no run_end recovery");
    }

    @Test
    void theHoldEdgeNeverTouchesAWalk() {
        LocomotionStateMachine machine = walkingForward();
        assertEquals(LocomotionState.WALKING,
                step(machine, new F().move().forward().holdJustEnded()),
                "a walking player keeps walking through a reload/inspection end - only a run re-primes");
    }

    @Test
    void aSprintJumpInterruptedByADrawReprimesOnLanding() {
        LocomotionStateMachine machine = runningForward();
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, step(machine, new F().move().forward().sprint().airborne()));

        // The draw owns the pose for its whole duration. In the air the sprint-jump pose is the correct pose, so the machine
        // stays on the airborne sprint branch; the release is remembered instead (sprintReprime).
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING,
                step(machine, new F().move().forward().sprint().airborne().drawGrace().sprintReprime()),
                "a draw must not force a ground state while the player is still airborne");

        // The touch-down applies it: run_start first, exactly like the ground release (rule 1b -> rule 9).
        assertEquals(LocomotionState.PREPARE_RUNNING,
                step(machine, new F().move().forward().sprint().sprintReprime()),
                "the touch-down after an interrupted sprint enters through run_start, not the run loop");
    }

    @Test
    void aSprintReleasedDuringADrawIsNotReprimedOnLanding() {
        LocomotionStateMachine machine = runningForward();
        assertEquals(LocomotionState.OFF_GROUND_SPRINTING, step(machine, new F().move().forward().sprint().airborne()));
        step(machine, new F().move().forward().sprint().airborne().drawGrace().sprintReprime());

        assertEquals(LocomotionState.STANDING,
                step(machine, new F().move().forward().sprintReprime()),
                "no sprint intent at the touch-down means no forced sprint: the release lands on the idle stand, and the "
                        + "ordinary ground rules pick the walk up next tick");
    }

    @Test
    void aSprintJumpThatNoDrawInterruptedStillContinuesTheRunLoop() {
        LocomotionStateMachine machine = runningForward();
        step(machine, new F().move().forward().sprint().airborne());
        assertEquals(LocomotionState.RUNNING, step(machine, new F().move().forward().sprint()),
                "the sprint-jump continuation (rule 10) is unchanged when nothing released the sequence");
    }
}
