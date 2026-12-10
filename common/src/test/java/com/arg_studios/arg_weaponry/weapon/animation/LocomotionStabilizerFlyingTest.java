package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Flight and sustained airtime must win over the startup reset gate.
 *
 * <p>The bug this pins down (BUG C): a hovering creative flier has ~zero vertical velocity and never lands. Starting a
 * reload/inspect/fire resets the locomotion track ({@code secondsSinceReset = 0}), which used to close the startup airborne
 * gate for 450 ms. The stabiliser then reported the flier as <em>on the ground</em>; the state machine dropped to a grounded
 * WALKING state and composited the walking clip at the flier's (high) {@code speedScale} - the "accelerated walking while
 * flying + reloading" report.</p>
 */
class LocomotionStabilizerFlyingTest {

    private static final double TICK = 0.05;

    private static LocomotionSample sample(boolean onGround, double verticalVelocity, boolean flying,
                                           boolean moving, double secondsSinceReset) {
        return new LocomotionSample(moving ? 1.0 : 0.0, 0.0, moving, false, false, false, false, false,
                onGround, verticalVelocity, false, 0.13, 0.13, secondsSinceReset, flying);
    }

    @Test
    void aHoveringFlierIsAirborneEvenTheInstantAnActionResetsTheGate() {
        LocomotionStabilizer stabilizer = new LocomotionStabilizer();
        // vv = 0 (hovering), reset = 0 (an action just started), moving - the exact BUG C inputs.
        MovementState state = stabilizer.update(sample(false, 0.0, true, true, 0.0), TICK);

        assertTrue(state.flying(), "the flight flag reaches the movement state");
        assertTrue(state.airborne(), "a hovering flier is airborne regardless of the startup gate");
        assertTrue(state.intent().offGroundAllowed(), "and the airborne transition is allowed, so the state machine can "
                + "reach the airborne pose instead of a grounded walk");
    }

    @Test
    void aFlyingPlayerStaysAirborneAcrossManyActionTicks() {
        LocomotionStabilizer stabilizer = new LocomotionStabilizer();
        // A reload/inspect keeps actionOwned true, so secondsSinceReset is 0 on every tick of the action.
        for (int tick = 0; tick < 20; tick++) {
            MovementState state = stabilizer.update(sample(false, 0.0, true, true, 0.0), TICK);
            assertTrue(state.airborne(), "tick " + tick + ": flying must never be reclassified as grounded during an action");
        }
    }

    @Test
    void togglingFlightWhileStandingDoesNotForceTheAirbornePose() {
        LocomotionStabilizer stabilizer = new LocomotionStabilizer();
        MovementState state = stabilizer.update(sample(true, 0.0, true, false, 99.0), TICK);

        assertFalse(state.airborne(), "a flier whose feet are on the ground is still grounded until they lift off");
    }

    @Test
    void aSustainedAirbornePlayerAtTheApexStaysAirborneWhenAnActionStarts() {
        LocomotionStabilizer stabilizer = new LocomotionStabilizer();
        // A genuine jump: off the ground with a real upward velocity first, so it is unambiguously airborne for a while.
        for (int tick = 0; tick < 8; tick++) {
            stabilizer.update(sample(false, 0.42, false, true, 99.0), TICK);
        }
        // Now at the apex (vv ~ 0) the player starts a reload: reset = 0 on every tick. It must stay airborne.
        for (int tick = 0; tick < 10; tick++) {
            MovementState state = stabilizer.update(sample(false, 0.0, false, true, 0.0), TICK);
            assertTrue(state.airborne(),
                    "tick " + tick + ": a player who has been in the air for seconds stays airborne through an action reset");
        }
    }

    @Test
    void aFreshDrawWhileMovingOffALedgeIsStillNotAirborne() {
        LocomotionStabilizer stabilizer = new LocomotionStabilizer();
        // The reference startup-gate protection must survive: a fresh reset while just leaving the ground (short window).
        MovementState state = null;
        for (int tick = 0; tick < 5; tick++) {
            state = stabilizer.update(sample(false, 0.0, false, true, 0.0), TICK);
        }
        assertFalse(state.airborne(),
                "within the short startup window a moving player who just left the ground is not treated as airborne");
    }
}
