# Airborne action entry and the airborne action-end hand-over

Three scoped changes, all on the airborne side of the action system:

1. **Airborne sprint/jump → Inspect** now *travels* from the pose on screen into the clip instead of snapping onto it.
2. **Airborne sprint/jump → Reload** does the same.
3. **Inspect/Reload ending while still airborne sprinting** now plays the whole authored `run_end` recovery and then
   resumes `OFF_GROUND_SPRINTING` (previously it dropped straight back onto the sprint-jump pose).

The grounded entries, `RUN_START → OFF_GROUND_SPRINTING`, the manual `OFF_GROUND_SPRINTING → RUN_END`, the sprint re-prime,
the directional run blending and every `AnimationBlendSettings` value are untouched.

---

## 1. Why the airborne entry snapped

`startInspect` / `playReload` decided two things separately: the cross-fade **source**, and the cross-fade **length**. The
length came from `AnimationActionPriority.inspectingEntryBlend` / `reloadingEntryBlend`, which return `0` when the category
of the pose on screen is forbidden - and `OFF_GROUND` / `OFF_GROUND_SPRINTING` are forbidden by
`INSPECT_WITH_JUMPING = false` / `RELOADING_WITH_JUMPING = false`. The source was already correct (the displayed airborne
pose), but a fade of **zero seconds** is a cut, so the weapon jumped from the sprint-jump pose straight onto the clip's first
frame.

The reason that `0` exists is a different problem: it was there to stop a forbidden gait from being *faded out underneath* an
action, which is what "the jump still plays under the reload for a moment" was about. That is not what a cross-fade from the
displayed pose does - there the forbidden pose is only the frozen outgoing side, and its weight reaches exactly zero when the
fade ends. The two cases were being answered by one rule.

A second, smaller cause sat on top of it: the movement layer forced its own weight to `1` whenever the grounded-walk
override was installed. That is invisible during a grounded inspection (the weight is already 1), but after a landing in the
middle of an airborne entry it made the walk appear at full depth the instant the layer's airborne hand-over ended - a pop
in front of a transition that exists to remove exactly that.

## 2. How the airborne pose is captured and interpolated

Nothing new was invented; the mechanism the grounded entries already use is now reachable for an airborne pose:

```java
// WeaponViewController.startInspect / playReload
boolean forbiddenOnScreen = poseOnScreenForbidden(...);            // no longer restricted to the ground
WeaponPose outgoing = entryBlendSource(composesLocomotion(...));   // base when the gait composes, displayed otherwise
beginBlend(outgoing, replacesAction || forbiddenOnScreen ? INSPECT_BLEND_SECONDS : inspectingEntryBlend(...));
```

* `poseOnScreenForbidden` asks the category policy whether the pose **on screen** holds a contribution the action forbids.
  For an airborne state it is `true` (the jump is forbidden), so the entry uses the full authored `INSPECT_BLEND_SECONDS` /
  `RELOAD_BLEND_SECONDS` instead of `0`.
* `entryBlendSource(...)` picks the source. While airborne the overlay is suppressed, so it returns `actionBlendSource()` -
  the *actual composed pose of the last drawn frame*, captured the moment the action takes ownership. It is not re-sampled
  afterwards, so nothing the player does during the fade can move its starting point.
* `beginBlend` freezes that pose and `blendDisplayed` interpolates every bone from it to the clip's live sample: position is
  lerped, rotation takes the shortest arc (the framework's existing rule), and the clip keeps its own clock from frame zero.
  The action's timing is therefore unchanged - the fade overlaps the clip instead of delaying it.

Measured on the composed pose (root of `base`, then the `right_hand` bone), sprint-jump → inspect, four frames per tick:

```
airborne sprint-jump   7.00        <- what the player is looking at
press frame            7.00        <- identical: no snap
tick 0                 7.07 6.73 6.37 6.00
tick 1                 5.63 5.27 5.27 4.93
tick 2                 4.63 4.37 4.09 4.04
tick 3 onwards         4.00        <- the authored inspect pose
```

and the hand bone travels `0 → 20` across the same frames, so the movement is a real pose change and not an animation weight.

## 3. How the FALSE-based jumping isolation is preserved

`INSPECT_WITH_JUMPING = false` and `RELOADING_WITH_JUMPING = false` still mean the airborne pose is **never composed** under
an action. The overlay gate (`suppressesMovement` → `overlayMovement`) is untouched: for the action's whole duration the
movement layer's pose is dropped, so the clip is the only thing applied. What changed is only that the *first* frames of the
entry are a blend whose outgoing side is the pose the player was already looking at. That is the distinction the request
draws: a temporary starting snapshot versus a continuing contribution. Once the authored transition is over the snapshot's
weight is exactly zero - `WeaponViewControllerAirborneActionEntryTest` asserts that every frame after the entry is the clip
alone, and that no frame ever exceeds the airborne pose (which is what a composed jump would do).

## 4. Landing during the airborne entry

Handled by construction, with one supporting fix:

* The entry's fade source is a **frozen** snapshot, so a state change underneath it (the touch-down) cannot restart, cancel
  or re-source the fade; it keeps its own timeline and its own duration. The suppression edge that the landing produces is
  gated to zero for a forbidden `poseSourceBefore`, which is exactly what stops it from cancelling the action's fade.
* The gait that the landing licenses (the directional walk) joins through the layer's normal **weight fade** instead of
  appearing at once, because the layer no longer forces its weight to 1 (`MovementLayer.advanceWeight`). During the airborne
  part of the entry the caller asks for weight 0 - the overlay is suppressed - and on the landing the weight ramps 0 → 1
  over `FADE_SECONDS`.

Measured (inspection started in the air, landed one tick later):

```
before landing  4.00                     <- the entry had already reached the clip pose
landing tick    4.00 .. 4.16
+1 tick         4.03 4.00 4.00 4.00
+5 ticks        4.00 4.21 4.78 5.58      <- the walk fading in
```

`WeaponViewControllerAirborneActionEntryTest` pins this: no frame moves more than 1.5 units, the clip is never restarted
(`inspectAnimation()` is unchanged), and the pose settles on `inspect + walk` - the grounded behaviour.

## 5. The airborne action-end hand-over (task 3)

`LocomotionStateMachine` gained two rules, both narrow:

* **1e** - a reload or inspection *hold edge* while the player is airborne, still sprinting, and the state is
  `OFF_GROUND_SPRINTING` → `COMPLETE_RUNNING`. The authored `run_end` plays from its first frame.
* **1f** - `COMPLETE_RUNNING` while airborne with the sprint still held, once `completeFinished` → `OFF_GROUND_SPRINTING`,
  so the sprint-jump pose resumes directly instead of the plain airborne hold (rule 12) or a mid-air `run_start` (rule 9's
  recovery branch).

Narrowings that keep everything else intact: rule 1e requires the *hold edge* (a manual "stop sprinting" release still goes
through rule 10a), the *sprint intent* (a released sprint still settles through rule 12 onto the plain airborne hold), and
`!sprintReprime` - which is set **only** by a weapon draw, so a draw's airborne contract (rule 1b holds the sprint-jump pose,
rule 9b re-primes on the touch-down) is unchanged.

Measured, inspection ended mid-air while sprinting:

```
inspect          4.00
+1 tick          state COMPLETE_RUNNING, pose easing 4.00 -> 4.31 -> 5.00 -> 5.69 -> 6.00
+4 .. +11 ticks  pose 6.00 (the whole authored 0.56 s recovery, completeTime strictly increasing)
+12 ticks        state OFF_GROUND_SPRINTING, pose 6.00 -> 6.47 -> 7.50 -> 8.53 -> 7.00 (settled)
```

## 6. Files

**Main**
* `common/src/main/java/com/arg_studios/arg_weaponry/client/animation/WeaponViewController.java` - `forbiddenOnScreen` in
  `startInspect` and `playReload` no longer excludes the airborne states, and the fade source is selected by
  `entryBlendSource(composesLocomotion(...))` so a suppressed (airborne) overlay fades from the displayed pose.
* `.../weapon/animation/LocomotionStateMachine.java` - rules 1e and 1f.
* `.../weapon/animation/MovementLayer.java` - `advanceWeight` no longer forces the weight to 1 for the grounded inspection's
  walk; the caller's target is respected, which is what makes the landing ramp instead of pop.

**Tests added**
* `common/src/test/java/.../client/animation/WeaponViewControllerAirborneActionEntryTest.java` (7 tests) - sprint-jump →
  inspect, sprint-jump → reload, plain jump → inspect, the isolation bound, landing during the entry, a direction change
  during the entry.
* `common/src/test/java/.../client/animation/WeaponViewControllerAirborneActionExitTest.java` (3 tests) - inspect → the whole
  `run_end` → `OFF_GROUND_SPRINTING`, reload → the same, and the released-sprint exit staying on the plain airborne hold.

**Tests re-pinned** (the airborne entry is a fade now, and the sprint-mix constants follow the shipped switches):
`WeaponViewControllerBlendSettingsIsolationTest`, `WeaponViewControllerActionEntryTransitionTest`,
`WeaponViewControllerActionPriorityTest`, `WeaponViewControllerAdditiveMovementTest`,
`WeaponViewControllerAirborneContinuityTest`, `WeaponViewControllerCancelActionTest`, `WeaponViewControllerDrawSprintTest`,
`WeaponViewControllerInspectReleaseTest`, `WeaponViewControllerJumpBlendTest`, `MovementLayerInspectReleaseTest`,
`MovementLayerTimingTest`.

## 7. Tests and results

* `:common:test` - **2472 tests, 32 failures, 0 errors**. The 32 are the identical pre-existing shipped-content pins
  (`ak74m.json` path, `m100_dmr` display and `jump_loop`, the scope and display models, the HUD config, the translations,
  the cube geometry). Reference: the previous session ran 2462 tests with the same 32 failures, so this pass adds 10 tests
  and breaks no behaviour test.
* `:fabric:classes` and `:neoforge:classes` - BUILD SUCCESSFUL.

Note on the switches: the three `WALKING_WITH_RUN_*` switches are `false` in the working tree, so a steady sprint renders the
authored run clip (root `3`) instead of the run/walk mix. The affected test constants now read the switches
(`AnimationBlendSettings.WALKING_WITH_SPRINTING ? mix : run`) instead of assuming `true`, so flipping a switch cannot turn
the suite red for the wrong reason; `MovementLayerRunWalkBlendTest` still drives both sides of each switch explicitly.

## 8. In-game verification

One Fabric client launch (`:fabric:runClient -PargQuickPlay="ARGDevTest"`, the project's dev quick-play):

* the client booted with these changes, the content pack loaded with **0 errors**, and the player joined the dev world
  ("Player645 joined the game");
* no exception, crash or mod error in the log (the only "exception" line is the unrelated offline-mode Realms JWT message);
* the whole client tick path ran against the shipped `arg_pack` clips, including the per-animation diagnostics
  (`anim.model.inspect` arm-scale notices), so the new entry path was exercised on the real content for the session.

**What this does not prove:** I cannot watch the screen, so I have not personally seen the weapon travel out of a
sprint-jump into an inspect or a reload, nor seen a mid-air `run_end` hand-over. Those claims rest on the composed-pose
measurements in sections 2, 4 and 5 and on the 10 new tests that pin them. A human pass is still wanted: sprint-jump, press
Inspect, sprint-jump, press Reload, and let an inspection finish in mid-air.

## 9. Remaining limitations

* The airborne entry is only measurable headlessly here: the frame-by-frame data above is the composed pose the controller
  hands to the renderer, not a screenshot.
* Rules 1e/1f deliberately make an airborne action end *through the ground-authored `run_end` clip*. That is what was asked
  for, but it does mean a `run_end` pose plays while the feet are in the air - the same compromise the existing "release the
  sprint in mid-air" recovery (rule 10a) already makes.

---

## 10. Final fix: `run_end` played twice after an airborne action exit

### Proven root cause

The state machine did not schedule the recovery twice in one tick; it entered `COMPLETE_RUNNING` **twice for one airborne
sprint interlude**, with the sprint-jump pose in between. Instrumented by counting every transition into `COMPLETE_RUNNING`
(reproduced in the harness before the fix):

```
OFF_GROUND_SPRINTING -> COMPLETE_RUNNING   rule 1e  (the action's exit: run_end #1)
COMPLETE_RUNNING      -> OFF_GROUND_SPRINTING  rule 1f  (the sprint-jump pose resumes)
OFF_GROUND_SPRINTING  -> COMPLETE_RUNNING   rule 10a (the sprint is released 2 ticks later: run_end #2)
COMPLETE_RUNNING      -> OFF_GROUND             rule 12
```

Rule 1f parks the machine back in `OFF_GROUND_SPRINTING`, and that state's own "manual stop sprinting" rule (10a) then
answers the *same* release a second time - so `run_end`, which had just finished, played again two ticks later. The release
had already been answered by the action's recovery; the machine had no memory of that.

### The fix (one field, one correction, ~15 lines)

`LocomotionStateMachine` now remembers whether the current **airborne** interlude has already played its recovery:

* the episode opens when the machine *enters* `COMPLETE_RUNNING` with the feet off the ground (from the action's exit or
  from the manual release alike), and closes on the next touch-down;
* `update` rewrites exactly one case: a `next` that would start the recovery again **from `OFF_GROUND_SPRINTING` while
  airborne** and while this interlude's episode is open becomes `OFF_GROUND` - the plain airborne hold. That is the airborne
  counterpart of the existing rule 1d, which stops a ground release straight after an action from re-playing a recovery.

`next(...)` itself - every rule, including 1e, 1f, 10a and 12 - is **unchanged**, so the static seam used by the machine
tests and the pinned rule order are untouched. Nothing was shortened, delayed or gated by a timer: the first recovery still
plays its full authored clip at `RUN_END_PLAYBACK_RATE`, and a *new* sprint cycle (which has to be re-entered through
`run_start`) opens a fresh episode and gets its own recovery.

### Regression tests (`WeaponViewControllerAirborneActionExitTest`, +6, 9 total)

| Test | Pins |
| --- | --- |
| `anAirborneInspectionExitPlaysItsRecoveryExactlyOnce` | 1 start, 1 completion, 12 ticks (the authored `0.56 s`), 1 entry into `OFF_GROUND_SPRINTING`, and it stays there while the sprint is held |
| `anAirborneReloadExitPlaysItsRecoveryExactlyOnce` | the same for the reload |
| `aSprintReleasedRightAfterTheActionRecoveryDoesNotReplayIt` | **the regression** - a release right after the recovery gives 1 start, never 2 |
| `aSprintReleasedRightAfterTheReloadRecoveryDoesNotReplayIt` | the same for the reload |
| `theManualAirborneSprintReleaseStillPlaysItsOwnSingleRecovery` | the locked gesture is bit-identical: 1 start, 1 completion, full duration, settles on `OFF_GROUND` |
| `aSecondSprintInTheSameJumpGetsItsOwnRecoveryAgain` | the episode is not a permanent muzzle: re-entering the sprint in mid-air earns a new recovery |
| `aGroundedInspectionExitStillRePrimesThroughRunningStart` | grounded exits are untouched: 0 recoveries, one `run_start`, ends in `RUNNING` |

The recorder counts transitions into and out of `COMPLETE_RUNNING`, asserts every start opens at the clip's first frame
(`TICK * RUN_END_PLAYBACK_RATE`, never mid-clip) and that the recovery clock only ever advances - so a restart, a resume or a
second request is a hard failure, not just a different final state name.

Verified negatively: with the correction disabled the two "does not replay" tests fail and nothing else does.

### Results

* `:common:test` - **2478 tests, 32 failures, 0 errors**; the 32 are the identical pre-existing shipped-content pins.
* `:fabric:classes` and `:neoforge:classes` - BUILD SUCCESSFUL.
* Main source touched: `LocomotionStateMachine.java` only (plus the test file above and this report). `RUN_START →
  OFF_GROUND_SPRINTING`, the manual `OFF_GROUND_SPRINTING → RUN_END`, the grounded transitions, the airborne entry blending,
  every `AnimationBlendSettings` value and every animation JSON are unmodified.
* **Not visually verified in-game this round**: I cannot drive keyboard input, so I could not reproduce the sprint-jump →
  inspect gesture myself. The claim rests on the counted playbacks above; the launch that accompanied this build only proves
  the client boots and runs the mod.

---

## 11. Final fix: the weapon moved again *after* the recovery

### Proven root cause

Measured with the **shipped** clips (the m100_dmr animation document, driven through the real `MovementLayer`), the hand-over
the previous fix produced looked like this:

```
COMPLETE_RUNNING     base=(0.00, 0.00, 0.00)      <- run_end's last frame: the recovery settles at rest
OFF_GROUND_SPRINTING base=(0.00, 0.00, 0.00)      <- state change, first frame of the ~0.2 s cross-fade
                     base=(1.39) ... (8.88,-0.75,2.44)   <- 8.9 units of travel AFTER the clip had finished
```

The recovery is authored to settle all the way down to rest, while the pose it hands back to is the sprint-jump hold, and in
the shipped content those are ~9 units apart. `LocomotionStateMachine` leaves `COMPLETE_RUNNING` only once `completeFinished`
is true, so `MovementLayer.enter` started the `AIRBORNE_TRANSITION_SECONDS` cross-fade **after** the clip had finished. That
put the whole distance into a visible repositioning once `run_end` was over - the reported bug. Every other hand-over in this
codebase does the opposite: an action's fade *overlaps* the clip instead of being postponed to after it.

(The manual "stop sprinting" release never looked wrong because its destination is the *plain* airborne hold, which this
content also authors at rest - only the action's exit returns to the tall sprint-jump pose.)

### The fix (2 small pieces in `MovementLayer`, shared by inspect and reload)

1. **The hand-over is pre-rolled into the recovery's tail** (`withAirborneRecoveryTail`). For the last
   `AIRBORNE_TRANSITION_SECONDS` of an action-driven recovery the displayed pose blends from the clip towards the pose the
   hand-over will land on, reaching it exactly when the clip ends. The authored clip still plays to its last frame - it is the
   outgoing side of the blend the whole time - so nothing is shortened, sped up or skipped.
2. **The state change starts from the pose on screen** (`startPoseTransition(outgoing, AIRBORNE_TRANSITION_SECONDS)` in
   `update`). Without it the new transition re-sampled the clip's final frame as its outgoing side and replayed the whole
   distance; with it the transition is sprint-pose -> sprint-pose, i.e. invisible.

Which pose the tail aims at is resolved from the same facts the machine decides with
(`LocomotionStateMachine.shouldKeepRunning`, made package-private instead of duplicated): the sprint-jump pose while the run
is still kept, the plain airborne hold once it is not. Only an *action's* exit is pre-rolled (`airborneActionRecovery` =
entered `COMPLETE_RUNNING` while airborne **on the hold edge**); a released sprint keeps its plain post-clip hand-over.

Measured after the fix (same shipped clips):

```
COMPLETE_RUNNING     base=(3.44) ... (8.88)       <- the tail blends 0 -> 8.88 *while* run_end plays (clip time 0.45-0.56)
OFF_GROUND_SPRINTING base=(8.88,-0.82,2.44)       <- the state change moves nothing
                     base=(8.88,-0.81,2.44) ...   <- and nothing moves afterwards
```

and the two paths that must not change:

```
manual release        COMPLETE_RUNNING base=(0.00) -> OFF_GROUND base=(0.00)  (recovery plays to its raw end, unchanged)
sprint released       the tail targets the plain hold instead, so that hand-over moves nothing either
during the recovery
```

### Regression tests (`WeaponViewControllerAirborneActionExitTest`, +4 -> 13)

| Test | Pins |
| --- | --- |
| `theInspectionHandoverStartsOnTheSprintPoseInsteadOfMovingAfterTheRecovery` | the first resumed sprint frame *is* the sprint pose (7.0), every later frame stays there, and >=3 frames *during* the recovery already sit between the recovery pose and the sprint pose |
| `theReloadHandoverStartsOnTheSprintPoseInsteadOfMovingAfterTheRecovery` | the same for the reload |
| `theManualSprintReleaseStillFollowsTheRecoveryClipIntoTheAirborneHold` | a released sprint still hands over from the recovery's own last frame and settles on the plain hold |
| `theRecoveryKeepsPlayingWhileItsTailBlends` | one start, one completion, the whole authored 12-tick clip - the pre-roll does not truncate it |

Verified negatively: with the pre-roll disabled, exactly those two hand-over tests fail and nothing else does.

### Results

* `:common:test` - **2482 tests, 34 failures, 0 errors**. 32 are the pre-existing shipped-content pins. The other two
  (`AttachmentScreenLocomotionTest.theTimelineKeepsRunningWhileThePlayerWalks`,
  `WeaponViewControllerLocomotionTest.theComposedPoseStaysContinuousAtFourPartialTicksPerTick`) are **not** caused by this
  work: they fail identically with every change of this session reverted, and they pass again when `WALK_PLAYBACK_RATE` is
  put back to `1.15`. The working tree has that constant at **`1.04`** (edited outside these sessions), which shifts the
  walk's sampled phase and takes one composed root to `1.32` against that test's `MAX_CLIP_OFFSET = 1.0`. They are a
  rate-tuning pin to re-baseline and were deliberately left untouched here.
* `:fabric:classes` and `:neoforge:classes` - BUILD SUCCESSFUL.
* Files changed: `MovementLayer.java` (pre-roll, hand-over source, two fields), `LocomotionStateMachine.java` (one method made
  package-private so the layer reuses its predicate - no behaviour change), the test file above, this report.
* **Not visually verified in-game**: the launch that accompanies this build only proves the client boots with the change; I
  cannot script the sprint-jump -> inspect/reload gesture to watch the hand-over myself.



