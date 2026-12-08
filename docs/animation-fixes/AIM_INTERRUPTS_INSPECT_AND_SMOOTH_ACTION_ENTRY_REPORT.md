# Aim interrupts Inspect, and a smooth entry for Inspect / Reload out of a sprint

Session date: 2026-12-07 (fifth animation-fix session). Scope: exactly the two requested changes. No change to any
`AnimationBlendSettings` value, no new animation layer, no controller rewrite, no timing or speed changes elsewhere.

## Change 1 - the aim input interrupts an inspection

### Root cause

The aiming rule treated an inspection as something that *forbids* aiming instead of something the aim outranks:

* `AimAllowance.evaluate(...)` returned `AimBlockReason.INSPECTING` whenever `WeaponInspectInput.isInspecting(...)` was
  true, so the aim request was refused for the whole clip.
* `AimInput.update(...)` turned that refusal into a latch (`suppressedUntilRelease`), documented as "an inspection cancels
  aiming and keeps it cancelled".
* Nothing ever ended the inspection: the only things that did were a shot, a reload, a weapon change or the clip's own
  duration. So right-click during an inspection did nothing at all.

### Implementation

* `client/aiming/WeaponAiming#clientTick` detects the aim button's **press edge** (`aimKeyWasDown`) *before* the block
  reason is evaluated. On the edge, `WeaponInspectInput.interruptForAiming(MAIN_HAND)` runs, which:
  - clears the client's inspection session (`cancelActive()`),
  - stops the inspection's looping audio (`WeaponActionSounds.stopInspection`),
  - ends the clip through the animator's public `finishInspect` (`WeaponViewControllers#finishInspection`, new facade
    method) - the same release a completed inspection uses, so the pose is handed back rather than cut,
  - tells the server to end its authoritative session with the new `WeaponInspectCancelPayload`.
* `AimInput#clearInspectionSuppression()` drops the "aiming stays cancelled until release" latch, because the press that
  interrupted the inspection is a new, explicit intent. An inspection that ends **on its own** does not do this, so aiming
  still cannot resume by itself while the button is held.
* Only the *press edge* interrupts: a held button does not cancel an inspection the player started while already aiming.
* Server: `WeaponInspectProtocol` declares the new serverbound payload and handles it by calling the existing
  `WeaponInspectService.cancel(player.getUUID(), hand, OK)`. Only the sender's own session can be ended, and a reload, a
  draw and a shot keep their own interruption rules untouched.

## Change 2 - a smooth entry into Inspect and Reload out of a sprint

### Root cause

The previous session made a forbidden locomotion category produce an entry cross-fade of **0 s**, so the clip switched in
one frame. For a sprint that meant the weapon snapped from the run pose straight onto the inspect/reload pose.

### Implementation

`WeaponViewController#startInspect` and `#playReload` now distinguish two cases *by source*, not by duration:

* the locomotion on screen is forbidden for the action **and the player is on the ground** -> the fade starts from the
  weapon's own **base pose** (`blendSource()`, which holds no locomotion at all) over the action's normal entry duration.
  The forbidden run is never part of the fade; the authored entry simply morphs the action pose in from the neutral base.
* everything else -> the previous path (`entryBlendSource(...)` plus the `*EntryBlend` gate), unchanged.

In the air the entry keeps its instant switch: an airborne action may keep *nothing* of the movement, so fading from the
base there would first drop the weapon to the un-overlaid base pose - a larger discontinuity than the cut - and the
airborne isolation tests stay exactly as they were.

Two supporting details were required for this to work:

* the suppression-edge cross-fade in `tick(...)` no longer calls `beginBlend` with a zero duration. A gated-to-zero edge now
  does nothing instead of *clearing* the cross-fade the action itself had just started (that clear was why the reload's new
  entry fade vanished while the inspection's survived).
* no other timing, weighting or speed was touched: `INSPECT_BLEND_SECONDS`, `RELOAD_BLEND_SECONDS`, the transition
  helpers, the playback rates and `InspectAnimationConfig` are unchanged.

## Files modified

Main:
- `client/aiming/WeaponAiming.java` - press-edge detection + interrupt (and `aimKeyWasDown` in `reset()`)
- `client/aiming/AimInput.java` - `clearInspectionSuppression()`
- `client/input/WeaponInspectInput.java` - `interruptForAiming(hand)`
- `client/animation/WeaponViewControllers.java` - `finishInspection(hand)` facade
- `network/WeaponInspectCancelPayload.java` (**new**) + `network/WeaponInspectProtocol.java` (declare + handler)
- `client/animation/WeaponViewController.java` - the two entry sources/durations, and the zero-edge guard

Tests:
- `client/animation/WeaponViewControllerActionPriorityTest` - +2 (the interrupt ends the clip on the call and the aim takes
  the pose over; a reload is never interrupted by aiming), and the run-end-recovery entry re-pinned
- `client/aiming/AimInputTest` - +3 (the interrupting press aims on that tick in hold and toggle mode; an inspection that
  ends on its own still keeps aiming off until release)
- `client/animation/WeaponViewControllerBlendSettingsIsolationTest` - +2 explicit smooth-entry tests
  (`aSprintToInspectionEntryIsACrossFadeAndNotASnap`, `aSprintToReloadEntryIsACrossFadeAndNotASnap`), and the entry
  assertions of four existing cases re-pinned to "ramp inside the permitted envelope"
- `client/animation/WeaponViewControllerJumpBlendTest` - the mid-sprint inspect/reload entries re-pinned to the new
  cross-fade (the "the run is not the source" invariant is kept and strengthened)

## Verification

* `:common:test --offline`: **2452 tests, 32 failures, 0 errors**. The 32 are the identical shipped-content pin set that
  has failed since before this session (`ak74m.json` path, `m100_dmr` `jump_loop` channels, scope/display models, HUD
  config, translations, cube geometry); **no behaviour test fails**. Test count grew by 7.
* `:fabric:classes` and `:neoforge:classes`: BUILD SUCCESSFUL.
* One Fabric client launch (~2m50s, quick-play world) to prove the new payload registers on a real connection and the game
  joins - see the launch result in the session summary. Interactive input cannot be scripted here, so the *feel* of the
  interruption and of the entry cross-fade is not visually verified.

## Not verifiable here

* The server-side cancel handler (`WeaponInspectProtocol#onCancel` -> `WeaponInspectService.cancel`) has no automated test:
  the `common` test source set is deliberately Minecraft-free, so neither the payload record nor the service call can be
  constructed headlessly. It mirrors the existing request handler exactly (same shape, same ownership rule, only the
  sender's own session).
* The visual result of both changes with the shipped clips, and the aim/ADS feel, remain a manual pass.
