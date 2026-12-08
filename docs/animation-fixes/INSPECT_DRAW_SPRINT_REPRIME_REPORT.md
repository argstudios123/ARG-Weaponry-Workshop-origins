# Inspect / Reload ownership, sprinting Inspect walk rate, and Draw -> run_start

Session date: 2026-12-07 (third animation-fix session). Scope: the two reported issues only. No new animation
architecture, no re-tuning of unrelated priorities, no weapon JSON changes.

## Baseline (established before any edit)

`:common:test --offline` -> **2412 tests, 35 failures, 0 errors**. 32 of those are the shipped-content pins recorded in
the two earlier sessions (m100_dmr animation/display, spas12 display/definition, scope models, HUD config, translations,
cube geometry, `ak74m.json` path, `jump_loop` channel set). The other 3 were already broken in the working tree by the
in-flight `DRAW_WITH_JUMPING = false` edit: `AnimationActionPriorityTest` x2 and
`WeaponViewControllerActionPriorityTest#aDrawBlendsWithAllFourPermittedMovementStates`, which still pinned
`DRAW_WITH_JUMPING = true`.

## 1. Inspect release while sprinting: `run_start` must play

### Root cause

`MovementLayer#update` suppressed the hold edge for exactly one case:

```java
boolean gaitHeldThroughAction = inspectWalkJustEnded;
holdJustEnded = previousHoldsPose && !holdsPose && !(gaitHeldThroughAction && sprintLive);
```

The intent was "a grounded inspection *rendered* the gait, so the run never stopped and there is nothing to re-prime".
The effect was that the release cross-faded the frozen walk straight into the **run loop**, skipping `run_start`: the
reported "unwanted blend between the running animation and the weapon pose". Measured with the existing harness
(walk `5`, `run_start` `0 -> 3`, run `3`): the release went `5 -> 3` and never entered `PREPARE_RUNNING`.

### Fix

The edge is now reported for every pose-owning hold action (`holdJustEnded = previousHoldsPose && !holdsPose`), so
rule 1c fires and the sequence is `Inspect -> Run Start -> Running`. The frozen walk (`inspectWalkReleasePose`) is still
the cross-fade source, so the first frame of the hand-over is the pose that was on screen; `run_start` owns the pose from
the next tick and the loop only follows it once `prepareFinished`. `inspectWalkJustEnded` (the flag that existed only for
the suppression) is gone. A sprint released during the inspection still takes rule 1d to the walk/idle, unchanged.

## 2. Special case: the sprinting inspection's walk playback rate

**New class** `common/src/main/java/com/arg_studios/arg_weaponry/weapon/animation/InspectAnimationConfig.java`:

```java
public static final float SPRINT_MOVEMENT_ANIMATION_SPEED = 1.10F;
```

`MovementLayer#clockRate` now returns `speedScale * WALK_PLAYBACK_RATE * InspectAnimationConfig.sprintMovementRate()`
for `RUNNING` while `inspectGroundedWalk` is set - i.e. the ordinary walking rate, ten percent faster - and its previous
`switch` for every other state is untouched. Before this, the inspection's walk advanced at `speedScale` only, which is
*slower* than a normal walk (`WALK_PLAYBACK_RATE` = 1.15 was not applied). Only the walk's animation clock moves: the
player's movement speed, the inspect clip, the run loop and every other action keep their existing rates (pinned by
`MovementLayerInspectSprintSpeedTest`).

## 3. Draw during a sprint-jump: `run_start` was skipped

### Root cause

Rule 1b releases the running sequence when a draw owns the pose:

```java
if (facts.drawGrace() && facts.onGround() && from.isRunningSequence()) {
    return LocomotionState.STANDING;
}
```

Its destination is a **ground** state, so it cannot fire while the player is airborne. A draw that overlapped a
sprint-jump therefore left `OFF_GROUND_SPRINTING` alive, and the touch-down took rule 10
(`OFF_GROUND_SPRINTING -> RUNNING`) - straight into the run loop, with `run_start` never played. Whether that happened
depended only on whether the switch, the jump and the landing overlapped, which is exactly the reported
"sometimes the running start is skipped".

### Fix (state machine + layer, two small pieces)

- `MovementLayer` remembers the release while it cannot express it as a state change: `sprintReprimePending` is set on a
  tick where a draw owns the pose and the state plays a sprint clip (`isRunningSequence()` or
  `OFF_GROUND_SPRINTING`), and cleared as soon as the player is grounded or a run sequence is entered again - so it can
  never leak into a later, unrelated landing.
- New rule **9b** in `LocomotionStateMachine`, immediately before rule 10: a touch-down from `OFF_GROUND_SPRINTING`
  with `sprintReprime` enters `PREPARE_RUNNING` when the sprint intent is live, and `STANDING` when it is not (the
  ordinary ground rules then pick the walk up next tick, so no sprint pose is forced). Rule 10 itself is unchanged, so a
  sprint-jump that no draw interrupted still continues the loop.

`Facts` gained one component (`sprintReprime`); `factsFor` feeds it, `LocomotionStateMachineTest.F` builds it.

## 4. Draw / jump / run composition (no code change needed, now pinned)

`DRAW_WITH_JUMPING = false` (the in-flight edit) is the behaviour the report asks for: the draw owns the pose in the air
and the jump is not composed into it. The two tests that still pinned `true` were updated with the reason, and the
controller-level sequence is now pinned end to end by `WeaponViewControllerDrawSprintTest`.

## Files modified

Main:
- `weapon/animation/InspectAnimationConfig.java` (**new**)
- `weapon/animation/MovementLayer.java` - `clockRate`, the hold edge, `sprintReprimePending` (+ field reset), `factsFor`;
  removed the dead `previousInspectGroundedWalk` field and the `inspectWalkJustEnded` flag
- `weapon/animation/LocomotionStateMachine.java` - `Facts.sprintReprime`, rule 9b
- `weapon/animation/AnimationBlendSettings.java` - comment only (points at `InspectAnimationConfig`)

Tests:
- new `weapon/animation/MovementLayerDrawSprintReprimeTest` (4)
- new `weapon/animation/MovementLayerInspectSprintSpeedTest` (3)
- new `client/animation/WeaponViewControllerDrawSprintTest` (1)
- `weapon/animation/LocomotionStateMachineTest` (+3 rule-9b cases, builder updated)
- `weapon/animation/MovementLayerInspectReleaseTest` (2 release tests re-pinned to `run_start`, javadoc)
- `weapon/animation/MovementLayerInspectReloadExitTest` (inspection release re-pinned)
- `client/animation/WeaponViewControllerInspectReleaseTest` (release re-pinned, +1 interrupted-inspection test)
- `weapon/animation/AnimationActionPriorityTest`, `client/animation/WeaponViewControllerActionPriorityTest`
  (the two `DRAW_WITH_JUMPING` pins the in-flight edit broke)

## Verification

- `:common:test --offline`: **2424 tests, 32 failures, 0 errors**. The 32 are the shipped-content pin set from the
  baseline, unchanged; no animation/state-machine behaviour test fails. Test count grew by exactly the 12 added cases
  (2412 + 12 = 2424) and the 3 baseline-broken cases now pass.
- `:fabric:classes` and `:neoforge:classes`: BUILD SUCCESSFUL.
- Every new test was written first and failed on the unfixed code
  (`aDrawDuringASprintJumpKeepsTheAirbornePoseAndReprimesOnLanding` -> `expected PREPARE_RUNNING but was RUNNING`; the
  once-only test -> 0 `run_start` entries; `MovementLayerInspectSprintSpeedTest` -> ratio 1.0 instead of 1.10).
- One Fabric client launch (`:fabric:runClient -PargQuickPlay="ARGDevTest"`, ~2m50s, then stopped): the game started,
  loaded the bundled content pack, joined the integrated-server world (`Player862 joined the game`), drew the weapon in
  first person (`anim.model.inspect` sampled by the arm rig) and logged **no mod exception or error**. Interactive key
  input cannot be scripted from this environment, so that launch proves the build runs with the new code, not the visual
  behaviour of the scenarios.

- Manual in-game verification of the recorded scenarios was **not** possible from this environment (the recording is not
  in the workspace and scripted input is unavailable), so the visual claims rest on the headless frame-by-frame traces
  only. See "Remaining problems".

## Remaining problems

- The 32 shipped-content test failures were failing before this session and are unrelated to animation blending
  (`ak74m.json` moved to `assault_rifles/`, `m100_dmr` `jump_loop` channel set, scope/display models, HUD config,
  translations, cube geometry). They were not touched.
- Not verified in game: the visual timing of `Inspect -> Run Start -> Running` and of the sprint-jump draw hand-over with
  the shipped m100_dmr clips. The state transitions and the composed root values are asserted headlessly, but the
  final visual pass on the recording's exact scenarios is still manual.

