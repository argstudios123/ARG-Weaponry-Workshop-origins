# Strict action-animation isolation: FALSE means no contribution

Session date: 2026-12-07 (fourth animation-fix session). Scope: make `AnimationBlendSettings` authoritative through the
whole composition pipeline. No new configuration fields, no new animation system, no changes to any TRUE/FALSE value.

## Baseline

`:common:test --offline` -> **2424 tests, 32 failures, 0 errors** (the shipped-content pin set). All of them content pins;
every animation/state-machine behaviour test green.

## The four ways a forbidden contribution was still reaching the composed pose

The switches were read at pose time - but only by *three* of the four places a pose can enter the composition, and two of
them classified the wrong thing.

### 1. `run_end` was composed under an inspection (sustained leak)

`AnimationActionPriority.inspectingAllowsLocomotion` classified `COMPLETE_RUNNING` as an ordinary moving pose, so
`INSPECT_WITH_WALKING = true` allowed it. A sprinting player who stopped during an inspection therefore had the run's
wind-down composed under the clip for its whole length (measured: compose root `10.0` = inspect `4` + `run_end` `6`).
Only `run_start`/`run` were keyed to `INSPECT_WITH_SPRINTING`.

**Fix.** The whole sprint sequence - `run_start`, `run`, `run_end` - is one category for every pose-owning action
(`sprintSequence`, shared by the reload and the inspection).

### 2. The entry cross-fade bypassed the switch (`entryLocomotion`)

`inspectingEntryBlend` / `reloadingEntryBlend` classified an active sprint as `WALKING` before reading the permissions,
so a FALSE `*_WITH_SPRINTING` still produced a 0.15-0.16 s fade **from the run pose** into the action. A cross-fade is a
contribution: it is the run pose, on screen, for its whole duration.

**Fix.** `entryLocomotion` is gone; the entry blends classify the real state, so a forbidden category yields `0` and the
action starts on its own first frame.

### 3. The suppression edge re-faded the forbidden pose (stale transition weight)

`WeaponViewController.tick` started a `TRANSITION_SECONDS` (0.10 s) / `AIRBORNE_TRANSITION_SECONDS` (0.20 s) cross-fade
from the *displayed* pose whenever locomotion became suppressed - unconditionally, overriding the gated entry blend that
had just been set to zero. That is why a reload or an inspection started in the air showed the jump pose fading out first
(measured: `8.0 -> 1.0` over four ticks).

**Fix.** New `AnimationActionPriority.suppressionBlend(...)`: the fade may only run when the category of the pose that is
being removed is *permitted* for the action. Forbidden -> duration `0`, cut on the first frame.

### 4. `STANDING` was classified as *idle* while contributing the **run** pose

`MovementLayer` keeps the pose of the state it just left in `frozenPose`, so a gait can fade out instead of being cut,
and `poseOf(STANDING)` returns it. The controller classified `movement.state()` - `STANDING` - which is the *idle*
category, and `DRAW_WITH_IDLE` is permitted. So a draw that released the run through rule 1b received the run pose
through the "standing" carry plus the layer's own RUNNING->STANDING fade (measured: `12.0` = draw `9` + run `3`).

**Fix.** New `MovementLayer#poseSource()` (backed by `frozenPoseSource`, carried in `Timeline`): it reports the state whose
pose is *actually* contributed, or `null` when the contribution is the weapon's own base pose (a landing tail). Every
category decision now classifies `poseSource()` instead of `state()`. With `DRAW_WITH_RUNNING = false` the run is
suppressed and the draw owns the pose; with `DRAW_WITH_RUNNING = true` it still composes.

## How FALSE is now enforced, end to end

| Stage | Enforcement |
|---|---|
| Sustained overlay | `overlayMovement` calls `suppressesMovement(...)`, which checks **every** state contributing this tick (`MovementLayer#contributingStates()`: the pose source and, while a cross-fade runs, the outgoing state) at pose time; forbidden -> base pose only |
| Overlay weight | the same answer targets `0`, so nothing lingers on a weight |
| Entry cross-fade | `inspecting/reloading/drawing/holsteringEntryBlend` classify the real state -> `0` when FALSE |
| Suppression cross-fade | `suppressionBlend(...)` -> `0` when the removed pose's category is FALSE |
| Layer-internal fade | the layer's own carry (RUNNING/run_end -> STANDING) keeps its provenance through `poseSource()`, and the outgoing half of the fade is in `contributingStates()`, so the pose-time gate covers it |
| Airborne / landing | `jumping()` is classified first for every action; the landing reaction only starts when the airborne overlay was visible (`weightTarget > 0`) |
| Inspect walk exception | only the `RUNNING` contributor is excused while the inspection's grounded walk renders, so the walk is kept and an airborne pose it cross-fades from is still excluded |
| Root vs bones | `composeActionMovement` still adds only the movement's `base` root to the action root - a forbidden category never reaches it, because the overlay is dropped before the composition |

## Files modified

Main:
- `weapon/animation/AnimationActionPriority.java` - `sprintSequence` (inspect + reload), `suppressionBlend` added,
  `entryLocomotion` removed, class/entry-blend documentation
- `weapon/animation/MovementLayer.java` - `frozenPoseSource` + `poseSource()` + `contributingStates()` + `sourceOf()`,
  `Timeline` component
- `client/animation/WeaponViewController.java` - new `suppressesMovement(...)` checks every contributor; every category
  decision uses it; the suppression edge is gated by `suppressionBlend`

Tests:
- new `client/animation/WeaponViewControllerBlendSettingsIsolationTest` (16 cases, every frame of every transition)
- new `weapon/animation/MovementLayerPoseSourceTest` (5 cases: the pose-provenance contract)
- `weapon/animation/AnimationActionPriorityTest` - sprint-sequence classification, entry blends (2 tests re-pinned)
- `client/animation/WeaponViewControllerJumpBlendTest` - mid-sprint entry is a cut now, mid-air reload never blends
  (4 tests re-pinned)
- `client/animation/WeaponViewControllerAirborneContinuityTest` - jumping during an inspection removes the walk at once
- `client/animation/WeaponViewControllerLocomotionTest` - the continuity bounds now cover the locomotion phases (an action
  started out of a forbidden pose cuts it by design) and the range bounds still cover the whole script

## Tests that prove the absence

`WeaponViewControllerBlendSettingsIsolationTest` authors one unique root per clip (idle 0, reload 1, run_start 2, run 3,
inspect 4, walk 5, run_end 6, off_ground 7, off_ground_sprinting 8, draw 9, land 11, fire 12) and samples **every frame**
of **every tick**, so a contribution that only appears during a cross-fade is caught:

| Test | Setting | Assertion |
|---|---|---|
| `anInspectionWhileSprintingShowsOnlyTheInspectPoseAndTheDirectionalWalk` | INSPECT_WITH_SPRINTING = false | every frame is exactly `4 + 5` (inspect + licensed walk) - never `4 + 3`, `4 + 2`, `4 + 6` |
| `anInspectionWhileSprintJumpingShowsOnlyTheInspectPose` | INSPECT_WITH_JUMPING = false | exactly `4` while airborne; after the landing every frame stays in `[4, 9]` (a jump/landing would exceed it) |
| `aReloadStartedWhileAirborneShowsOnlyTheReloadPose` | RELOADING_WITH_JUMPING = false | exactly `1` while airborne; after landing `[1, 6]`, settles on `1 + 5` (walk is TRUE) |
| `aReloadWhileSprintJumpingShowsOnlyTheReloadPose` | RELOADING_WITH_SPRINTING = false | exactly `1` through the sprint-jump and the landing |
| `aReloadWhileSprintingOnTheGroundShowsOnlyTheReloadPose` | RELOADING_WITH_SPRINTING = false | exactly `1` |
| `aDrawStartedWhileAirborneShowsOnlyTheDrawPose` | DRAW_WITH_JUMPING = false | exactly `9` |
| `aDrawWhileSprintingOnTheGroundShowsOnlyTheDrawPose` | DRAW_WITH_RUNNING = false | exactly `9` (this is the `STANDING` carry leak) |
| `anInspectionStartedWhileStandingAfterASprintDoesNotFadeFromTheRun` | INSPECT_WITH_SPRINTING = false | exactly `4`, and no `4+2` / `4+3` / `4+6` frame (the entry-blend leak) |
| `aDrawStartedWhileStandingAfterASprintDoesNotFadeFromTheRun` | DRAW_WITH_RUNNING = false | exactly `9` (the same leak for the draw) |
| `anInspectionNeverPicksUpTheRunningEndRecovery` | INSPECT_WITH_SPRINTING = false | exactly `4` after the player stops (was `10`) |
| `anInspectionNeverPicksUpTheRunningEndRecoveryWhileWalking` | INSPECT_WITH_SPRINTING = false | `run_end` never composed |
| `aReloadInTheAirStaysOnTheReloadPoseThroughADirectionChange` | RELOADING_WITH_JUMPING = false | exactly `1` through strafe, reversal and diagonal |
| `anInspectionInterruptedWhileAirborneStaysOnTheInspectPoseUntilItEnds` | INSPECT_WITH_JUMPING = false | exactly `4` while it plays; after the cancel it settles on `8` and nothing else joins |
| `aReloadInterruptedWhileAirborneStaysOnTheReloadPoseUntilItEnds` | RELOADING_WITH_JUMPING = false | exactly `1` while it plays; after the cancel it settles on `7` |
| `thePermittedCombinationsStillComposeTheGait` | TRUE switches | reload+walk `6`, fire+walk `17` |
| `thePermittedAirborneCombinationsStillComposeTheAirbornePose` | TRUE switches | fire+airborne `20`, holster+airborne `17`, draw+walk `14` |

`MovementLayerPoseSourceTest` pins the provenance contract underneath them: `STANDING` after a walk reports `WALKING`, after
a sprint reports a sprint-sequence state, a landing tail reports `null`, and `contributingStates()` names both halves of a
running cross-fade.

Every one of these failed before the fix, with the measured leak in the assertion message (e.g. `12.0` for the draw, `10.0`
for the run_end, `8.0 -> 1.0` fades for the airborne entries).

## Previous fixes re-verified

`MovementLayerInspectReleaseTest`, `MovementLayerInspectReloadExitTest`, `MovementLayerInspectSprintSpeedTest`,
`MovementLayerDrawSprintReprimeTest`, `WeaponViewControllerInspectReleaseTest`, `WeaponViewControllerDrawSprintTest`,
`MovementLayerInspectSprintDirectionTest`, `MovementLayerInspectGroundedWalkTest`,
`MovementLayerAirborneSprintTransitionTest`, `MovementLayerReloadSprintStabilityTest`, `MovementLayerRunStartTimingTest`,
`WeaponViewControllerEquipTest`, `WeaponViewControllerAdsReloadTest`, `WeaponViewControllerIdlePhaseTest` - all green.
`InspectAnimationConfig.SPRINT_MOVEMENT_ANIMATION_SPEED` is untouched and still pinned at exactly 1.10x the ordinary
walking rate, and `Inspect -> Run Start -> Running` / `Draw -> Run Start -> Running` are unchanged.

## Verification

- `:common:test --offline`: **2445 tests, 32 failures, 0 errors** - the identical shipped-content pin set as the baseline,
  no behaviour test failing (2413 passing, up from 2392; 21 new tests).
- `:fabric:classes` and `:neoforge:classes`: BUILD SUCCESSFUL.
- Not visually verified in game: the interactive scenarios cannot be scripted from this environment. The evidence is the
  frame-by-frame composed pose - the exact value the renderer receives - sampled at six frames per client tick through
  every transition, including the entry, the airborne hand-over, the landing and the release.

## Remaining problems

- The 32 shipped-content failures are pre-existing and unrelated (scope/display models, HUD config, translations, cube
  geometry, `ak74m.json` path, `m100_dmr` `jump_loop` channels). Untouched.
- A FALSE category now means a hard cut when the action starts, or when the player leaves the ground under it. That is the
  requested semantics; if a cross-fade is wanted for a category, its setting must be `true`.
