# Inspect / Reload / Item-Switch animation fixes

Session date: 2026-12-07. Scope: the three reported animation problems only. No architecture changes, no new
controllers, no re-tuning of unrelated priorities.

Working tree note: the tree still carries the previous session's uncommitted work (attachments, idle layer, jump
landing work, ADS offset layer, the previous animation-fix tests). Nothing of it was reverted. One file,
`client/animation/WeaponViewControllerActionPriorityTest.java`, was **empty (0 bytes)** when this session started -
most likely the power loss that interrupted the previous session - and has been restored from `HEAD` and kept
green.

## 1. Inspect while sprinting: left/right jitter

**Root cause.** A grounded inspection renders the directional walk in place of the run
(`MovementLayer#setInspectGroundedWalk`). The `RUNNING` branch of `MovementLayer#poseOf` sampled that walk with the
layer's *tick-resolved* fields (`smoothedForward` / `smoothedRight`) instead of the frame's interpolated values that
every walking state receives. The direction weights therefore moved once per client tick (20 Hz) and were then held
for the tick's remaining frames - a staircase. A steady forward sprint hides it (the weights are constant); a
diagonal sprint, or a change between left and right, exposes it as a 3.1 - 4.6 model-unit jump in a single frame.

**Fix.** `MovementLayer#poseOf` (RUNNING + `inspectGroundedWalk`) now passes `forward, right` (the frame's
interpolated pair). Measured before/after with the same authored clips: worst frame step at a direction change
3.1 - 4.6 units -> 0.0 across a tick boundary, <= 1.2 units anywhere.

## 2. Inspect and Reload completion

**2A - Inspect.** Rule 1c (`holdJustEnded` + sprint intent -> `PREPARE_RUNNING`) already gives
`RUNNING_START -> RUNNING` exactly once. New rule **1d** in `LocomotionStateMachine` handles the other half: when
the action ends and the player is *not* sprinting, the run is released straight to the walk/idle the player is
inputting, instead of playing the `run_end` recovery - a sprint pose that was never on screen under the action
(`INSPECT_WITH_SPRINTING = false`) and would otherwise pop in for 0.42 s.

**2B - Reload.** `AnimationActionPriority#reloadingAllowsLocomotion` classified only `run_start` / `run` as the
sprint category; `COMPLETE_RUNNING` (`run_end`) fell through to the *walking* permission, which
`RELOADING_WITH_WALKING = true` allows. A reload that started during a sprint release therefore had the sprint's
wind-down composed on top of it for its whole duration. The new `reloadRunningSequence` helper makes all three
sprint states the sprint category for a reload, so `RELOADING_WITH_SPRINTING = false` suppresses every one of them.
An inspection keeps the old classification on purpose: it renders the walk in place of the run.

Exit rules after the reload are unchanged in intent and now correct in every case: a held sprint re-enters through
`PREPARE_RUNNING` (rule 1c), a released sprint goes straight to the walk (rule 1d), and no stale `RUNNING` state is
ever resumed.

## 3. Q / item switching must cancel Inspect and Reload immediately

**Root cause.** The handoff rewrite replaced `ClientEquipController`, and with it the step that cancelled the
outgoing weapon's action. `WeaponHandoffController` instead *deferred* a hotbar switch while
`env.actionOwnsPlayback()` and *skipped* an externally observed switch entirely; pressing Q does not pass through
the input path at all, so the old action kept running over the new item until its clip ended on its own. Three
client-side states also outlived the switch: the staged reload sequence (`ClientReloadSequence`, keyed per hand),
the accepted inspection session (`WeaponInspectInput`, also per hand, which blocks aiming for the new item), and
the looping action sounds.

**Fix.** New `HandoffVisuals#cancelAction()` port (default `false`, so existing implementations keep working):

- `WeaponHandoffController#requestSwitch`: an inspection or a reload is cancelled and the switch starts at once
  (holster -> boundary -> draw). A shot keeps its existing "wait for it" rule (`cancelAction()` returns `false`).
- `WeaponHandoffController#repairExternalChange`: the same cancellation runs on the transition that observes the
  item change (Q drop, inventory click, another mod, a command) before the holster starts.
- `ClientHandoffVisuals#cancelAction` cancels the clip through the weapon's own animator, then the staged reload
  sequence, the inspection session and both looping sounds.
- `VisualWeapon#cancelAction` -> `WeaponViewController#cancelAction(pack, definition)`: ends the inspection and/or
  reload through the same release a natural completion uses (pose handed back, idle selection resumed, action
  flags and hold counters cleared) and invalidates the sampled-pose cache so no final frame can be re-sampled.
  The movement layer's grounded-walk override stays owned by `inspectPlaying` (the tick re-drives it), so nothing
  is toggled between two ticks.

## Files modified

Main: `weapon/animation/MovementLayer.java`, `weapon/animation/LocomotionStateMachine.java`,
`weapon/animation/AnimationActionPriority.java`, `weapon/handoff/HandoffVisuals.java`,
`weapon/handoff/WeaponHandoffController.java`, `client/animation/ClientHandoffVisuals.java`,
`client/animation/VisualWeapon.java`, `client/animation/WeaponViewController.java`.

Tests: new `MovementLayerInspectSprintDirectionTest`, `MovementLayerInspectReloadExitTest`,
`WeaponViewControllerCancelActionTest`, `WeaponHandoffControllerItemChangeTest`; extended `FakeHandoffVisuals` and
`WeaponViewControllerActionPriorityTest` (restored, +1 test); three assertions updated where they pinned the
behaviour this task changes (`AnimationActionPriorityTest`, `LocomotionStateMachineTest`,
`MovementLayerReloadSprintStabilityTest`) - each with a comment explaining why.

## Verification

- Baseline before any edit: 2364 tests, 32 failures (all shipped-content pins: m100_dmr animation/display, spas12
  display/definition, scope models, HUD config, translations, cube geometry), 0 errors.
- After: 2402 tests, the same 32 failures, 0 errors. No new failure, none removed, +38 tests (25 new + 13 restored).
- Each new test was checked to fail with its fix reverted (MovementLayer sampling, rule 1d, handoff
  `cancelAction`, controller `cancelAction`).
- `:fabric:classes` and `:neoforge:classes`: BUILD SUCCESSFUL.
- `:fabric:runClient -PargQuickPlay="New World"` and `:neoforge:runClient -PargQuickPlay="ARGDevTest"`: both
  clients started, loaded the world, ran ~2m21s / ~1m16s with the locomotion layer live (122 / 3 transitions
  logged) and **no errors or exceptions**. Both were then stopped with SIGTERM (gradle reports exit 143), which is
  the shutdown, not a mod failure.
- Interactive key input could not be scripted from this environment (no xdotool/wmctrl, and synthesising keys into
  the user's focused window is unsafe), so the on-screen checks of sprint+I+strafe, I-completion, R-under-sprint,
  R-completion and Q/hotbar switching remain a manual pass; the headless tests cover the same state transitions
  and composed poses frame by frame.
