# Inspect release + airborne transition regressions

Session date: 2026-12-07 (continuation after the previous animation-fix session). Scope: the two reported regressions only.
No weapon JSON, no unrelated systems, no re-tuning of other priorities.

## Baseline (established before any edit)

`:common:test` -> **2402 tests, 32 failures, 0 errors**. The 32 are the same shipped-content pins recorded in the previous
session (m100_dmr animation/display, spas12 display/definition, scope models, HUD config, translations, cube geometry), e.g.
`ShippedWeaponDefinitionsTest`, `ShippedCubeGeometryTest`, `ScopeAttachmentRenderingTest`, `WeaponHudConfigTest`. They were
not touched and were not fixed.

## 1. Inspect release while sprinting or flying

### Root cause (three stacked defects, all measured)

Instrumented, per-frame trace of the composed root at the release (`9.0 = inspect 4 + walk 5 -> run 3`):

| tick | frame 0 | frame 6 | state |
|------|---------|---------|-------|
| 18 (inspect) | 9.0000 | 9.0000 | RUNNING |
| 19 (release) | **8.0723** | 6.2674 | RUNNING |
| 20 | **4.2656** | 1.8470 | PREPARE_RUNNING |
| 21 | 1.8449 | 0.8997 | PREPARE_RUNNING |
| 22 | 0.9000 | 1.1997 (rising) | PREPARE_RUNNING |

1. **The fade was advanced by the tick that created it.** `WeaponViewController.tick` calls `finishExpiredClips` (which calls
   `beginBlend`) and then `advanceBlend(delta)` in the same tick, so the first rendered frame of the release was already
   `delta/duration` (25% of 0.16 s) into the fade: the first frame left the displayed pose immediately (9.0000 -> 8.0723).
2. **The walk override was withdrawn before the transition source was sampled.** The transition machinery re-samples the
   outgoing state every frame. `setInspectGroundedWalk(false)` turned the outgoing `RUNNING` from the walk (5) into the run
   (3), so the fade source switched to the lowered sprint pose on tick 20 (6.2674 -> 4.2656).
3. **The sprint was re-primed from frame zero.** `holdJustEnded` fired rule 1c (`RUNNING -> PREPARE_RUNNING`) although a
   grounded inspection never suppresses the run - it *displays* the gait - so `run_start` replayed 0 -> 3 and the weapon
   visibly rose and lowered again (ticks 22+, rising).

### Fix

- `WeaponViewController`: new `blendStartedThisTick`, set by `beginBlend(fromAction = true)` and consumed by `advanceBlend`,
  so an action's release/entry fade starts at elapsed zero on its own frame. Scoped to action fades, so the shot, stage and
  equip cross-fades keep their timing exactly.
- `MovementLayer#setInspectGroundedWalk(false)` now freezes the walk it is still rendering (`inspectWalkReleasePose`) and
  reports `inspectWalkJustEnded`; `enter` hands that snapshot to `transitionFrozenPose`, and when the state does not change
  `startPoseTransition` cross-fades from it. The release therefore leaves the walk and cross-fades into the run loop.
- `MovementLayer#update` drops the hold edge for exactly this case (`gaitHeldThroughAction && sprintLive`), so the loop keeps
  its preserved phase instead of replaying `RUNNING_START`. The edge is kept when the sprint is gone, so rule 1d still hands
  the pose back to the walk.

After the fix the trace is 9.0000 -> 8.9686 -> ... -> 3.0000, monotone, no state change, no `run_start`:

| tick | frame 0 | frame 6 | state |
|------|---------|---------|-------|
| 19 (release) | **9.0000** | 8.0739 | RUNNING |
| 20 | 8.0723 | 5.2689 | RUNNING |
| 21 | 5.2656 | 3.0454 | RUNNING |
| 22 | 3.0449 | 3.0000 | RUNNING |

## 2. Airborne transitions

### Root cause (two defects)

1. **Starting or stopping flight swapped the pose source with no cross-fade.** `OFF_GROUND` renders the jumping ladder while
   jumping and the dedicated `off_ground` clip while flying. The flag changed the clip but not the state, and both are the
   same controller, so `startTransition` bailed out (`controllerOf(previous) == controllerOf(next)`): the whole pose switched
   in one frame - the ~20 px first-frame jolt when the flight ends (and the mirror when it starts).
2. **The overlay weight was stepped once per tick and eased afterwards.** `advanceWeight` moved the weight a fixed fraction of
   its range per tick (`moveTowards`) and `weightAt` eased the *absolute* interpolated value. Measured weight curve of a 0.2 s
   hand-over: 0.03, 0.09, 0.14, 0.19, 0.23, 0.26 | 0.62, 0.70, 0.74, 0.74, 0.70, 0.61 | 0.26, ... - a 2.4x slope jump at the
   tick boundary, and the duration halved after the first tick because `weightFadeSeconds` was re-chosen every tick.

### Fix

- `MovementLayer#update` captures the displayed pose *before* the flight flag is applied (`previousFlying`), and when the
  state stays airborne while the flag toggles it calls `startPoseTransition(outgoing, AIRBORNE_TRANSITION_SECONDS)`: the
  jumping ladder and the off-ground clip now cross-fade in both directions.
- The weight is a real-time tween: `weightFadeFrom/To/Elapsed/Duration`, snapshotted at the top of the tick
  (`previousWeightFrom/To/Elapsed/Duration`) so `weightAt(offset)` evaluates the same eased curve at the frame's own time.
  The duration belongs to the whole fade, not to each tick. Measured: 0.000, 0.156, 0.500, 0.844, 1.000 with smoothly rising
  and falling frame steps and no tick-boundary jump.

## Files modified

Main:
- `common/src/main/java/com/arg_studios/arg_weaponry/weapon/animation/MovementLayer.java`
- `common/src/main/java/com/arg_studios/arg_weaponry/client/animation/WeaponViewController.java`

Tests:
- new `weapon/animation/MovementLayerInspectReleaseTest.java` (4 tests)
- new `weapon/animation/MovementLayerAirborneTransitionTest.java` (4 tests)
- new `client/animation/WeaponViewControllerInspectReleaseTest.java` (2 tests)
- `weapon/animation/MovementLayerInspectReloadExitTest.java`: the one test that pinned the `RUNNING_START` re-prime now pins
  the resumption of the run loop (renamed, with a comment explaining the release semantics this task defines).

## Verification

- New tests only: 10 tests / 0 failures.
- Proved to be regression tests: with the four fixes reverted, **8 of the 10 fail** (`...StartsFromTheWalkOnScreen`,
  `...CrossFadesIntoTheRunInsteadOfCutting`, `...NeverPlaysTheRunningStart`, both flight-toggle tests, the eased-curve test,
  and both controller tests).
- Full suite: **2412 tests, 32 failures, 0 errors** - the identical 32-name baseline set, no new failure, none removed
  (`2402 - 0 + 10 = 2412`).
- `:fabric:classes` and `:neoforge:classes`: BUILD SUCCESSFUL.
- Fabric client (`:fabric:runClient -PargQuickPlay="New World"`): started, joined, 23 locomotion transitions logged with the
  modified layer live, **0 errors/exceptions**; stopped with SIGTERM (gradle reports exit 143).

## Remaining limitation

The graphical session cannot be driven by scripted input from here (no `xdotool`/`wmctrl`), so the visual confirmation of the
two fixes in the recording's exact scenarios remains a manual pass; the headless tests assert the same state transitions and
composed root values frame by frame, including the eased interpolation curve and its frame-rate independence.
