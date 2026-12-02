package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The {@link AnimationBlendSettings} permission matrix, action by action and category by category.
 *
 * <p>Each test drives the pure decision the controller and the movement layer read, with the permission arguments spelled
 * out, so the enabled and the disabled side of every setting is covered even though the shipped values are compile-time
 * constants. The public entry points are checked separately to confirm they pass the shipped values through.</p>
 */
class AnimationActionPriorityTest {

    @Test
    void theShippedDefaultsAreTheDocumentedOnes() {
        assertTrue(AnimationBlendSettings.FIRING_WITH_WALKING);
        assertTrue(AnimationBlendSettings.FIRING_WITH_IDLE);
        assertTrue(AnimationBlendSettings.FIRING_WITH_JUMPING);
        assertTrue(AnimationBlendSettings.INSPECT_WITH_WALKING);
        assertTrue(AnimationBlendSettings.INSPECT_WITH_IDLE);
        assertFalse(AnimationBlendSettings.INSPECT_WITH_JUMPING);
        assertFalse(AnimationBlendSettings.INSPECT_WITH_SPRINTING);
        assertTrue(AnimationBlendSettings.RELOADING_WITH_WALKING);
        assertTrue(AnimationBlendSettings.RELOADING_WITH_WALK_AIMING);
        assertFalse(AnimationBlendSettings.RELOADING_WITH_JUMPING);
        assertFalse(AnimationBlendSettings.RELOADING_WITH_SPRINTING);
        assertTrue(AnimationBlendSettings.RELOADING_WITH_IDLE);
        assertTrue(AnimationBlendSettings.DRAW_WITH_WALKING);
        assertTrue(AnimationBlendSettings.DRAW_WITH_IDLE);
        assertFalse(AnimationBlendSettings.DRAW_WITH_RUNNING);
        assertTrue(AnimationBlendSettings.DRAW_WITH_JUMPING);
        assertTrue(AnimationBlendSettings.HOLSTER_WITH_WALKING);
        assertTrue(AnimationBlendSettings.HOLSTER_WITH_IDLE);
        assertTrue(AnimationBlendSettings.HOLSTER_WITH_RUNNING);
        assertTrue(AnimationBlendSettings.HOLSTER_WITH_JUMPING);
        assertTrue(AnimationBlendSettings.IDLE_WITH_WALKING);
        assertTrue(AnimationBlendSettings.IDLE_WITH_JUMPING);
        assertTrue(AnimationBlendSettings.WALKING_WITH_JUMPING);
    }

    @Test
    void aPermittedCombinationIsComposedAndAForbiddenOneIsSuppressed() {
        // Walking: permitted for every action by the shipped defaults.
        for (LocomotionState locomotion : new LocomotionState[]{LocomotionState.WALKING, LocomotionState.WALKING_AIMING,
                LocomotionState.WALKING_BACKWARD, LocomotionState.WALKING_LEFT, LocomotionState.WALKING_RIGHT}) {
            assertFalse(AnimationActionPriority.suppressesLocomotion(true, false, false, false, false, locomotion,
                    false), "firing + " + locomotion);
            assertFalse(AnimationActionPriority.suppressesLocomotion(false, true, false, false, false, locomotion,
                    false), "reload + " + locomotion);
            assertFalse(AnimationActionPriority.suppressesLocomotion(false, false, true, false, false, locomotion,
                    false), "inspect + " + locomotion);
            assertFalse(AnimationActionPriority.suppressesLocomotion(false, false, false, true, false, locomotion,
                    false), "draw + " + locomotion);
            assertFalse(AnimationActionPriority.suppressesLocomotion(false, false, false, false, true, locomotion,
                    false), "holster + " + locomotion);
        }

        // Jumping: firing, draw and holster permit it; the shipped reload and inspect settings forbid it.
        assertFalse(AnimationActionPriority.suppressesLocomotion(true, false, false, false, false,
                LocomotionState.OFF_GROUND, false));
        assertFalse(AnimationActionPriority.suppressesLocomotion(false, false, false, true, false,
                LocomotionState.OFF_GROUND, false));
        assertFalse(AnimationActionPriority.suppressesLocomotion(false, false, false, false, true,
                LocomotionState.OFF_GROUND_SPRINTING, false));
        assertTrue(AnimationActionPriority.suppressesLocomotion(false, true, false, false, false,
                LocomotionState.OFF_GROUND, false), "RELOADING_WITH_JUMPING is off");
        assertTrue(AnimationActionPriority.suppressesLocomotion(false, false, true, false, false,
                LocomotionState.OFF_GROUND, false), "INSPECT_WITH_JUMPING is off");

        // Sprinting: both shipped settings forbid it.
        assertTrue(AnimationActionPriority.suppressesLocomotion(false, true, false, false, false,
                LocomotionState.RUNNING, false), "RELOADING_WITH_SPRINTING is off");
        assertTrue(AnimationActionPriority.suppressesLocomotion(false, false, true, false, false,
                LocomotionState.RUNNING, false), "INSPECT_WITH_SPRINTING is off");
        assertEquals(0.0, AnimationActionPriority.movementWeight(false, true, false, false, false,
                LocomotionState.PREPARE_RUNNING, false), 0.0, "the sprint-start clip is a sprint too");
    }

    @Test
    void ordinaryLocomotionIsNeverSuppressed() {
        assertFalse(AnimationActionPriority.suppressesLocomotion(false, false, false, false, false,
                LocomotionState.RUNNING, false));
        assertEquals(1.0, AnimationActionPriority.movementWeight(false, false, false, false, false,
                LocomotionState.OFF_GROUND, false), 0.0);
        assertEquals(1.0, AnimationActionPriority.movementWeight(false, false, false, false, false,
                LocomotionState.STANDING, false), 0.0);
    }

    @Test
    void staleActionFlagsStillFollowThePlaybackPrecedence() {
        // With no equip clip playing, a reload owns the answer: sprinting is refused by the shipped reload settings.
        assertTrue(AnimationActionPriority.suppressesLocomotion(true, true, true, false, false,
                LocomotionState.RUNNING, false), "the reload flag answers, not the stale firing/inspect ones");
        // An equip clip outranks the stale flags and uses its own permission set, which permits the walk by default.
        assertFalse(AnimationActionPriority.suppressesLocomotion(true, true, true, true, false,
                LocomotionState.WALKING, false), "a draw overrides the stale reload/inspect flags");
        assertFalse(AnimationActionPriority.suppressesLocomotion(true, true, true, false, true,
                LocomotionState.WALKING, false), "a holster overrides the stale reload/inspect flags");
    }

    // ---------------------------------------------------------------- firing

    @Test
    void everyFiringPermissionIsIndependent() {
        assertTrue(AnimationActionPriority.firingAllowsLocomotion(LocomotionState.WALKING, true, true, true));
        assertFalse(AnimationActionPriority.firingAllowsLocomotion(LocomotionState.WALKING, false, true, true));
        assertFalse(AnimationActionPriority.firingAllowsLocomotion(LocomotionState.RUNNING, false, true, true),
                "running is ground movement, so it is the walking permission");
        assertFalse(AnimationActionPriority.firingAllowsLocomotion(LocomotionState.STANDING, true, false, true));
        assertFalse(AnimationActionPriority.firingAllowsLocomotion(null, true, false, true));
        assertFalse(AnimationActionPriority.firingAllowsLocomotion(LocomotionState.OFF_GROUND, true, true, false));
        assertFalse(AnimationActionPriority.firingAllowsLocomotion(LocomotionState.OFF_GROUND_SPRINTING,
                true, true, false));

        // A veto only affects its own category.
        assertTrue(AnimationActionPriority.firingAllowsLocomotion(LocomotionState.STANDING, true, true, false));
        assertTrue(AnimationActionPriority.firingAllowsLocomotion(LocomotionState.OFF_GROUND, false, false, true));
        assertTrue(AnimationActionPriority.firingAllowsLocomotion(LocomotionState.WALKING, true, false, false));
    }

    // ---------------------------------------------------------------- inspecting

    @Test
    void everyInspectPermissionIsIndependent() {
        // enabled: walking / idle / jumping / sprinting
        assertTrue(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.WALKING, true, true, true, true));
        assertTrue(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.STANDING, true, true, true, true));
        assertTrue(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.OFF_GROUND, true, true, true, true));
        assertTrue(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.RUNNING, true, true, true, true));
        // disabled: one flag vetoes only its own category
        assertFalse(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.WALKING, false, true, true, true));
        assertFalse(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.STANDING, true, false, true, true));
        assertFalse(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.OFF_GROUND, true, true, false, true));
        assertFalse(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.RUNNING, true, true, true, false));
    }

    @Test
    void sprintingIsKeyedOnTheActualSprintClips() {
        // Sprint start (run_start) and sprint loop (run) are the sprint; the run-end recovery (run_end) is ordinary running.
        assertFalse(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.PREPARE_RUNNING,
                true, true, true, false), "run_start is the sprint start");
        assertFalse(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.RUNNING,
                true, true, true, false), "run is the sprint loop");
        assertTrue(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.COMPLETE_RUNNING,
                true, true, true, false), "run_end is the sprint release, so it is ordinary running");
        assertTrue(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.WALKING,
                true, true, true, false), "walking is not a sprint");
        // A sprint-jump is airborne and is classified as jumping first.
        assertTrue(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.OFF_GROUND_SPRINTING,
                true, true, true, false), "the airborne category owns a sprint-jump");
        assertFalse(AnimationActionPriority.inspectingAllowsLocomotion(LocomotionState.OFF_GROUND_SPRINTING,
                true, true, false, true), "and its jumping permission is the one that decides");
    }

    // ---------------------------------------------------------------- reloading

    @Test
    void theReloadWalkAimingPermissionFollowsTheActualWalkAimingClip() {
        // With the authored clip, WALKING_AIMING is the walk-aiming category, not the walking one.
        assertTrue(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.WALKING_AIMING, true,
                true, true, true, true, true));
        assertFalse(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.WALKING_AIMING, true,
                true, true, true, true, false));
        assertTrue(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.WALKING_AIMING, true,
                false, true, true, true, true),
                "the walk-aiming permission alone decides it, the walking one does not veto it");

        // Without the clip the layer falls back to the directional walk blend, which is the walking category.
        assertTrue(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.WALKING_AIMING, false,
                true, true, true, true, false));
        assertFalse(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.WALKING_AIMING, false,
                false, true, true, true, true),
                "the walk-aiming permission does not apply to the fallback blend");
    }

    @Test
    void everyReloadPermissionIsIndependent() {
        assertTrue(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.WALKING, false,
                true, true, true, true, true));
        assertTrue(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.STANDING, false,
                true, true, true, true, true));
        assertTrue(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.OFF_GROUND, false,
                true, true, true, true, true));
        assertTrue(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.RUNNING, false,
                true, true, true, true, true));

        assertFalse(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.WALKING, false,
                false, true, true, true, true));
        assertFalse(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.STANDING, false,
                true, false, true, true, true), "RELOADING_WITH_IDLE can veto the idle hand-off");
        assertFalse(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.OFF_GROUND, false,
                true, true, false, true, true), "RELOADING_WITH_JUMPING can veto the airborne overlay");
        assertFalse(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.RUNNING, false,
                true, true, true, false, true), "RELOADING_WITH_SPRINTING can veto an active sprint");
        // The run-end recovery is ordinary running, not a sprint.
        assertTrue(AnimationActionPriority.reloadingAllowsLocomotion(LocomotionState.COMPLETE_RUNNING, false,
                true, false, false, false, false), "run_end is not a sprint");
    }

    // ---------------------------------------------------------------- drawing / holstering

    @Test
    void everyDrawPermissionIsIndependent() {
        assertTrue(AnimationActionPriority.equippingAllowsLocomotion(LocomotionState.WALKING, true, true, true, true));
        assertTrue(AnimationActionPriority.equippingAllowsLocomotion(LocomotionState.STANDING, true, true, true, true));
        assertTrue(AnimationActionPriority.equippingAllowsLocomotion(LocomotionState.RUNNING, true, true, true, true));
        assertTrue(AnimationActionPriority.equippingAllowsLocomotion(LocomotionState.OFF_GROUND, true, true, true, true));

        assertFalse(AnimationActionPriority.equippingAllowsLocomotion(LocomotionState.WALKING, false, true, true, true));
        assertFalse(AnimationActionPriority.equippingAllowsLocomotion(LocomotionState.STANDING, true, false, true, true));
        assertFalse(AnimationActionPriority.equippingAllowsLocomotion(LocomotionState.RUNNING, true, true, false, true));
        assertFalse(AnimationActionPriority.equippingAllowsLocomotion(LocomotionState.OFF_GROUND, true, true, true,
                false));

        // Running is its own category: the walking flag cannot veto it, and vice versa.
        assertTrue(AnimationActionPriority.equippingAllowsLocomotion(LocomotionState.RUNNING, false, false, true, false));
        assertTrue(AnimationActionPriority.equippingAllowsLocomotion(LocomotionState.WALKING, true, false, false, false));
    }

    // ---------------------------------------------------------------- entry cross-fades

    @Test
    void theFiringIdlePermissionGatesOnlyTheIdleEntry() {
        assertTrue(AnimationActionPriority.firingAllowsIdleEntry(LocomotionState.STANDING, true));
        assertFalse(AnimationActionPriority.firingAllowsIdleEntry(LocomotionState.STANDING, false));
        assertFalse(AnimationActionPriority.firingAllowsIdleEntry(null, false));
        assertTrue(AnimationActionPriority.firingAllowsIdleEntry(LocomotionState.WALKING, false),
                "a walking entry is the walking permission's job");
        assertTrue(AnimationActionPriority.firingAllowsIdleEntry(LocomotionState.OFF_GROUND, false));

        assertEquals(0.08, AnimationActionPriority.firingEntryBlend(0.08, LocomotionState.STANDING), 0.0);
    }

    @Test
    void theEntryBlendsReadTheShippedPermissions() {
        assertEquals(0.16, AnimationActionPriority.inspectingEntryBlend(0.16, LocomotionState.WALKING), 0.0);
        assertEquals(0.16, AnimationActionPriority.inspectingEntryBlend(0.16, LocomotionState.STANDING), 0.0);
        assertEquals(0.0, AnimationActionPriority.inspectingEntryBlend(0.16, LocomotionState.OFF_GROUND), 0.0,
                "INSPECT_WITH_JUMPING = false cuts the airborne hand-off");
        assertEquals(0.0, AnimationActionPriority.inspectingEntryBlend(0.16, LocomotionState.RUNNING), 0.0,
                "INSPECT_WITH_SPRINTING = false cuts the sprint hand-off");

        assertEquals(0.15, AnimationActionPriority.reloadingEntryBlend(0.15,
                LocomotionState.WALKING_AIMING, true), 0.0, "RELOADING_WITH_WALK_AIMING keeps the aim-walk hand-off");
        assertEquals(0.0, AnimationActionPriority.reloadingEntryBlend(0.15,
                LocomotionState.RUNNING, false), 0.0, "RELOADING_WITH_SPRINTING = false cuts the sprint hand-off");
        assertEquals(0.0, AnimationActionPriority.reloadingEntryBlend(0.15,
                LocomotionState.OFF_GROUND, false), 0.0, "RELOADING_WITH_JUMPING = false cuts the airborne hand-off");
        assertEquals(0.15, AnimationActionPriority.reloadingEntryBlend(0.15,
                LocomotionState.STANDING, false), 0.0, "RELOADING_WITH_IDLE keeps the idle hand-off");

        assertEquals(0.1, AnimationActionPriority.drawingEntryBlend(0.1, LocomotionState.WALKING), 0.0);
        assertEquals(0.1, AnimationActionPriority.holsteringEntryBlend(0.1, LocomotionState.WALKING), 0.0);
    }

    @Test
    void onlyEquipReloadAndInspectFadeFromTheDisplayedPose() {
        assertTrue(AnimationActionPriority.usesDisplayedBlendSource(false, true, false, false));
        assertTrue(AnimationActionPriority.usesDisplayedBlendSource(false, false, true, false));
        assertTrue(AnimationActionPriority.usesDisplayedBlendSource(false, false, false, true));
        assertFalse(AnimationActionPriority.usesDisplayedBlendSource(true, false, false, false),
                "firing composes the gait additively and must not count it twice");
    }
}
