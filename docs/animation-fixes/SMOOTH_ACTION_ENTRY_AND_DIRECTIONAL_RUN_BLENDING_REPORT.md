# Smooth action entry and directional run blending

Two scoped changes on the viewmodel animation system:

1. **Task 1** - the weapon visibly *moves* from the sprint pose into the authored start pose of an Inspect or a Reload,
   instead of switching to the clip's first frame.
2. **Task 2** - the directional walking blend contributes to `run_start`, `run_end` and the continuous running loop through
   three new independent switches, which is what removes the walk <-> sprint hand-off snapping.

Nothing else in the animation architecture was rewritten, and no existing `AnimationBlendSettings` value was changed.

---

## 1. Why the previous cross-fade still snapped in game

The previous pass faded the *base* pose (`blendSource()`, the weapon's idle/base sample) into the clip and left the
locomotion overlay to the movement layer. Two separate discontinuities survived that:

* **The pose source of the movement layer changed in a single frame.** A sprint-inspection does not change the state - it
  stays `RUNNING` - it changes which clips that state renders (`run` is replaced by the directional walk). The layer only
  starts a cross-fade when the *state* changes, so the overlay went from the run pose to the walk pose between two frames.
  The base fade was smooth, the overlay swap was not, and the overlay is what owns the weapon's root offset - so the
  composite snapped.
* **The reload had no licence at all**, so the overlay was dropped on the press frame: the composed pose fell from the
  sprint pose straight to the base pose before the base fade even started.

The measured evidence, from the composed pose before the fix (`base` root, sprint = run `3`, walk `5`, inspect `4`):

```
sprint                       3.00      <- what the player is looking at
frame after the press        5.93      <- overlay already swapped to the walk
...                          ramp to 9.00
```

and for a reload:

```
sprint                       3.00
frame after the press        0.00      <- overlay dropped, base pose only
...                          ramp to 1.00
```

## 2. How the weapon now moves between the poses

Two hand-overs, both of which start from the pose that is on screen:

**(a) The movement layer cross-fades its own pose source** (`MovementLayer`). `setInspectGroundedWalk` now captures the pose
that was rendered on the previous tick *before* the mode changes - `inspectWalkEntryPose` for the engagement, the existing
`inspectWalkReleasePose` for the withdrawal - and `update` starts the layer's own `startPoseTransition` from it. That is the
same mechanism the layer already used for the release and for a flight toggle; the engagement simply never used it.

**(b) The action's entry fade starts from the rendered pose.** For a reload - which licenses no locomotion - the fade
source is now `actionBlendSource()` (the pose that is actually being drawn) instead of the neutral base pose. For an
inspection the source stays the base pose, because the layer's own cross-fade already carries the movement hand-over; adding
the displayed pose there would count the overlay twice.

Sampled after the change, per frame at four frames per tick:

```
sprint                4.00        <- run mixed with the walk, see task 2
press frame           4.00        <- exactly the previous frame: no snap
tick 0 f0..f3         4.93 5.40 5.97 6.60
tick 1 f0..f3         7.23 7.84 8.35 8.74
tick 2 f0             8.96
tick 2 f1 onwards     9.00        <- inspect + walk, the authored pose
```

and for a reload:

```
sprint                4.00
press frame           4.00
tick 0 f0..f3         3.22 2.87 ...
...                   1.00        <- the authored reload pose
```

`WeaponViewControllerActionEntryTransitionTest` pins this on the composed pose of two bones (`base` and `right_hand`): the
press frame equals the last pre-action frame exactly, at least three intermediate frames exist on both bones, the motion is
monotonic, it finishes on the authored pose, the clip's own clock is never restarted, and no run contribution is left after
the entry.

> **Note on the strictness rule.** `INSPECT_WITH_SPRINTING = false` and `RELOADING_WITH_SPRINTING = false` still mean the
> run is never *composed* under those actions: after the authored transition its weight is exactly zero and every later
> frame is the action's pose alone. What is unavoidably true of any smooth hand-off is that its first frame *is* the frame
> the player is already looking at - that is the definition of not snapping - so the forbidden pose appears only as the
> decaying outgoing side of the transition, never as a contribution to the action.

A third, smaller discontinuity was removed on the way: the licence that lets an inspection keep the directional walk
(`suppressesMovement`) used to depend on the layer having *already installed* the walk override, which happens one tick
after the press. The frames between the press and that tick therefore had no licensed contribution at all and rendered the
bare base pose. The licence is now granted for the whole time an inspection owns a grounded `RUNNING` pose; when the override
is on the layer renders the walk, and a pack that authors no walking clip renders nothing, so the run can never come back
through it.

## 3. Inspect and Reload entry transitions, end to end

| Step | Inspect | Reload |
| --- | --- | --- |
| press | `playInspect` starts the clip and `beginBlend(base, INSPECT_BLEND_SECONDS)` | `playReload` starts the clip and `beginBlend(displayed, RELOAD_BLEND_SECONDS)` |
| why that source | the layer will cross-fade the overlay itself, so the base must not be counted twice | nothing is licensed, so the only way not to snap is to start from the drawn pose |
| movement | `setInspectGroundedWalk(true)` captures the on-screen pose; the next `update` starts `startPoseTransition(frozenRun, TRANSITION_SECONDS)` and the pose walks from the sprint into the directional walk | the overlay is dropped and the run's share of the entry decays inside the reload's own blend |
| end of fade | `inspect` clip + directional walk, exactly | `reload` clip, exactly |
| the clip | keeps its own clock and phase throughout - nothing is delayed or re-timed | same |

Verified invariants that did **not** change: `INSPECT_WITH_JUMPING`/`RELOADING_WITH_JUMPING` isolation (an airborne entry
still cuts), the draw and holster behaviour, `InspectAnimationConfig`'s 1.10 sprint multiplier, the inspect -> run_start ->
running re-prime, ADS offsets and per-animation ownership, and the idle clock.

## 4. How directional walking blends with `run_start`, `run_end` and running

`MovementLayer.poseOf` now routes the three sprint-family states through `runFamilyPose`, which returns the authored sprint
clip, or a weighted mix of that clip and the directional walking blend when the matching switch is on:

```java
case PREPARE_RUNNING  -> runFamilyPose(RUN_START, ...);   // WALKING_WITH_RUN_START
case RUNNING          -> runFamilyPose(RUN, ...);         // WALKING_WITH_SPRINTING
case COMPLETE_RUNNING -> runFamilyPose(RUN_END, ...);     // WALKING_WITH_RUN_END
```

* `RUN_STATE_WALK_SHARE = 0.5` is how much of the pose the walk owns (`MovementLayer`). It is a documented constant, not a
  per-weapon property: the switches decide *whether*, this decides *how much*, for every weapon at once.
* The blend is a weighted **mix**, not an addition: every locomotion clip in this framework is an absolute offset from the
  identity frame, so adding two would stack their offsets, while mixing stays between two poses an animator authored.
* It is blended *from* the walk *to* the sprint, so the resulting pose keeps the sprint clip's name and sample time. That
  matters: the recovery's own clock, the landing timing and the post-action re-prime checks all read a pose's identity, and
  they keep seeing the clip they are supposed to.
* The airborne sprint carry (`runningCarry`) goes through the same function, so a sprint-jump settles back onto the pose the
  sprint renders instead of onto the bare loop.
* **Why this fixes the walk -> `run_end` snapping:** the walk is now already part of the pose the recovery renders, so when
  the state machine crosses between the walk states and the sprint states the two poses it crosses between are the same
  family of poses, and the existing cross-fade only has to cover the remainder. A pure strafe keeps its full lateral lean
  while the sprint is being left, a diagonal keeps half of it, and a straight sprint adds none.

`WALKING_WITH_SPRINTING` deliberately does not advance the walk clock while the player is sprinting: the walk contributes
its *direction* (the lean, and the authored offset at the phase the player left the gait) but no motion of its own, so the
sprint's gait is still driven by the run clip alone and the player's movement speed is untouched.

## 5. Files

**Main**
* `common/src/main/java/com/arg_studios/arg_weaponry/weapon/animation/AnimationBlendSettings.java` - the three switches.
* `.../weapon/animation/MovementLayer.java` - `RUN_STATE_WALK_SHARE`, `runFamilyPose`, `walkBlendsIntoSprint`,
  `runningCarry` through the same mix, the engagement snapshot (`inspectWalkEntryPose`) in `setInspectGroundedWalk`, the
  engagement cross-fade in `update`, the three switch fields, and the package-private tick that spells them out.
* `.../client/animation/WeaponViewController.java` - `poseOnScreenForbidden` (the entry fade's question, asked without the
  walk licence), the reload entry's source, and the licence on `RUNNING` for the whole inspection instead of only after the
  override is installed.

**Tests added**
* `common/src/test/java/.../client/animation/WeaponViewControllerActionEntryTransitionTest.java` - task 1: composed bone
  transforms (root and hand) across the entry, the clip clock, and the absence of a run contribution afterwards.
* `common/src/test/java/.../weapon/animation/MovementLayerRunWalkBlendTest.java` - task 2: every sprint state with every
  reachable walking direction, each switch on and off, the lateral lean, and the documented fact that a backward or pure
  lateral input leaves the sprint family.

**Tests re-pinned** (the sprint pose is now the run mixed with the walk, and both entries start on the pose on screen):
`WeaponViewControllerActionPriorityTest`, `WeaponViewControllerAdditiveMovementTest`,
`WeaponViewControllerAirborneContinuityTest`, `WeaponViewControllerBlendSettingsIsolationTest`,
`WeaponViewControllerCancelActionTest`, `WeaponViewControllerDrawSprintTest`, `WeaponViewControllerInspectReleaseTest`,
`WeaponViewControllerJumpBlendTest`, `MovementLayerInspectSprintDirectionTest`, `MovementLayerInspectReleaseTest`,
`MovementLayerRunEndTest`, `MovementLayerTimingTest`.

## 6. New configuration

```java
public static final boolean WALKING_WITH_RUN_START = true;
public static final boolean WALKING_WITH_RUN_END = true;
public static final boolean WALKING_WITH_SPRINTING = true;
```

Each one is independent, `false` means a zero walk contribution to that clip, and every pre-existing setting keeps its
shipped value - including `INSPECT_WITH_SPRINTING = false`, `INSPECT_WITH_JUMPING = false`,
`RELOADING_WITH_SPRINTING = false` and `RELOADING_WITH_JUMPING = false`.

## 7. Automated results

* `:common:test` - **2462 tests, 32 failures, 0 errors**. The 32 are the identical pre-existing shipped-content pins
  (`ak74m.json` path, `m100_dmr` display and `jump_loop`, the scope and display models, the HUD config, the translations,
  the cube geometry); none of them is a behaviour test and none changed here. Reference point: the previous session ran 2452
  tests with the same 32 failures, so this pass adds 10 tests and breaks none.
* `:fabric:classes` and `:neoforge:classes` - BUILD SUCCESSFUL.

## 8. In-game verification

One Fabric client launch was spent (`:fabric:runClient -PargQuickPlay="ARGDevTest"`, the project's dev quick-play; 1 of the
3 launches this session allows):

* the client booted with the modified animation code, the content pack loaded with **0 errors**, and the player joined the
  dev world ("Player109 joined the game") with no exception, no crash and no mod-side error in the log;
* the run exercised the new payload registration and the whole client tick path (the movement layer, the view controller and
  the pose pipeline all ticked against the shipped `arg_pack` clips for the duration of the session).

**What this does *not* prove, stated plainly:** I cannot watch the screen, so I have not personally observed the weapon
sliding from the sprint pose into the inspect or reload pose. The "no snap" claim is backed by the frame-by-frame composed
poses in sections 2 and 7 - including the press frame being *identical* to the last pre-action frame, which is exactly what
a snap would violate - and by a launch that shows the pipeline running cleanly against the shipped content. The visual
"feel" still needs one human pass: sprint, press Inspect, sprint, press Reload, and watch the weapon travel.

## 9. Remaining limitations

* The task-2 blend is pinned at the layer and at the composed-pose level, headlessly. The *share* (0.5) is a judgement call
  on how much of the sprint pose the walk should own; if the shipped sprint reads as too "walk-like", lowering
  `RUN_STATE_WALK_SHARE` reduces it without touching any switch.
* A backward or pure lateral input cannot hold a sprint at all - the state machine requires a forward analog input - so
  "backward walking -> run_start" is not a reachable combination. The walk does blend into `run_end` in every direction,
  because the recovery is entered by *leaving* the sprint, which can be into any direction; the tests document both facts.
* The renderer itself is not exercised by automation: every assertion above is about the pose the controller hands to it.



