# ARG Attachment System — Implementation Report

Companion documents: [`ARCHITECTURE.md`](ARCHITECTURE.md) (the Phase 0 investigation and the integration plan) and
[`CONTENT_GUIDE.md`](CONTENT_GUIDE.md) (the creator-facing JSON and Blockbench documentation).

---

## 1. Architecture report

The attachment system is a self-contained subsystem, `com.arg_studios.arg_weaponry.attachment`, that owns its
definitions, registry, categories, groups, connectors, compatibility rules, hierarchy, persistence, networking and UI. It
is reached from the rest of the mod through **ten documented integration points** (section 5), each of which is a call
into existing code or a call out of it — never a rewrite.

```
content packs (JSONC)
   └─ AttachmentDefinitionLoader ─→ AttachmentDefinition (+ features)
        └─ AttachmentRegistry (immutable snapshot, one per generation)
             ├─ AttachmentScreenModel ─→ AttachmentScreen (client)
             ├─ AttachmentAuthority   ─→ AttachmentService (server) ─→ AttachmentStorage
             │                                                        (data component, synced)
             └─ AttachmentRenderer    ─→ weapon hierarchy walk (client)
```

Key decisions, and why:

* **No second animation engine.** The screen owns one `WeaponAnimationController` and resolves its clips through
  `WeaponAnimationCache`; `FirstPersonWeaponPass` prefers that pose while the screen is open.
* **No second renderer.** Attachments are drawn from *inside* the existing `WeaponRenderer` hierarchy walk, at the
  connector bone, with the existing pose stack, `AnimatedBoneTransform` and cube/poly renderers.
* **No second ADS.** An installed scope's `Aiming` factor is handed to the existing `WeaponAiming` zoom, so the easing,
  speed, FOV conversion, sprint guards and reload rules stay exactly where they were.
* **No weapon-schema change.** The weapon's four attachment keys are read from `WeaponDefinition.source()`, and those keys
  are added to the parser's known-property set so shipped content stops reporting them as typos.
* **Server truth.** Every install/remove is re-evaluated on the server by the same pure `AttachmentAuthority` the screen
  uses to filter its list; the approved tree travels on the network-synchronized data component.

## 2. Package structure

| Package | Responsibility |
| --- | --- |
| `attachment` | `AttachmentType` — the declared `type` value. |
| `attachment.category` | `AttachmentCategory` (value + five defaults + custom ids), `AttachmentCategories` (the catalog of one generation). |
| `attachment.group` | `AttachmentGroups` — group-id validation, merging and intersection. |
| `attachment.definition` | `AttachmentDefinition` (immutable), `AttachmentDefinitionParser` (JSONC → definition, diagnostics). |
| `attachment.definition.feature` | `AttachmentFeature`, `AttachmentFeatureParser`, `AttachmentFeatures` (the type registry), `FeatureContext`, `AimingFeature`, `ScopeViewFeature`. |
| `attachment.registry` | `AttachmentDefinitionLoader` (discovery), `AttachmentRegistry` (immutable, duplicate-safe, indexed), `AttachmentLoadResult`, `AttachmentRepository` (the live snapshot + reload). |
| `attachment.connector` | `AttachmentConnector` (`ac_`/`am_` naming), `ConnectorResolver`, `ConnectorTransform` (the alignment matrix), `ConnectorCatalog` (model resolution usable by both sides). |
| `attachment.compatibility` | `AttachmentCompatibilityPolicy`, `AttachmentCompatibility` (the two content rules), `AttachmentVerdict` (stable wire values), `AttachmentHost`. |
| `attachment.hierarchy` | `AttachmentInstall` (slot path), `AttachmentTree` (immutable, nested, subtree removal), `AttachmentLimits` (central, configurable). |
| `attachment.authority` | `AttachmentAuthority` — the pure install/remove rules and their check order. |
| `attachment.weapon` | `WeaponAttachmentCompatibility` — reads the weapon document's attachment keys. |
| `attachment.persistence` | `AttachmentState` (pure), `AttachmentStateCodecs` (codec + stream codec), `AttachmentComponents` (the data component), `AttachmentStorage` (stack access). |
| `attachment.networking` | `AttachmentRequestPayload`, `AttachmentResultPayload`, `AttachmentProtocol`, `AttachmentService` (server action), `AttachmentHosts` (host/slot resolution shared by both sides). |
| `attachment.client` | `AttachmentClient` (open/tick/reset), `AttachmentPreview` (the ghost render state). |
| `attachment.client.render` | `AttachmentRenderer` (the recursive walk), `AttachmentRenderTypes`, `AttachmentTextures`. |
| `attachment.client.scope` | `ScopeOverlayQuad` (pure corner maths), `ScopeOverlayRenderer` (submission). |
| `attachment.client.animation` | `AttachmentScreenClips` (clip names), `AttachmentScreenVisuals` (playback adapter). |
| `attachment.client.aiming` | `AttachmentAimZoom` — the adapter into the existing aiming system. |
| `attachment.client.gui` | `AttachmentScreenModel` (what to show), `AttachmentScreenSession` (request bookkeeping). |
| `attachment.client.gui.layout` | `Rect`, `AttachmentPanelLayout` (the panel geometry). |
| `attachment.client.gui.component` | `AttachmentSlotEntry`, `AttachmentListEntry` (row values). |
| `attachment.client.gui.screen` | `AttachmentScreen` (drawing and input only). |
| `attachment.client.input` | `AttachmentKeys` (five rebindable bindings). |

## 3. Files changed

### New

* **56 main source files** in `common/src/main/java/com/arg_studios/arg_weaponry/attachment/…` (see section 2).
* **11 test classes** in `common/src/test/java/com/arg_studios/arg_weaponry/attachment/`.
* **1 content texture**: `…/arg_pack/textures/gui/dmr_scope_overlay.png` — a placeholder reticle the shipped definition
  points at, so the scope-overlay path has a real file to resolve. It is art, not code; replace it with the authored
  texture.
* **3 documentation files**: `docs/attachment-system/{ARCHITECTURE,CONTENT_GUIDE,IMPLEMENTATION_REPORT}.md`.

### Modified (12 files, each with the reason)

| File | Change | Why it had to change |
| --- | --- | --- |
| `ArgWeaponry.java` | one call to `AttachmentRepository.load(...)` after the weapon load; one call to `AttachmentComponents.register(...)` | the content-pack pass and the data-component registration point are the only two lifecycle hooks the subsystem needs |
| `WeaponDefinitionParser.java` | four keys added to `KNOWN_PROPERTIES` | shipped weapon definitions already declare them; without this they are reported as unknown properties |
| `WeaponRenderer.java` | a 9-argument `submitFirstPerson` overload that also takes the attachment tree (the 8-argument one delegates with an empty tree); the tree is carried in the private `Materials` record; one call to `AttachmentRenderer.submitAtBone(...)` after a bone's own meshes; `invalidateCaches()` also clears the attachment caches | attachments must inherit the weapon's animated bone transform, and there must be one invalidation entry point |
| `FirstPersonWeaponPass.java` | prefers `AttachmentScreenVisuals.poseFor(...)` when it is active; passes the stack's tree to the renderer | the authored screen clips must reach the renderer without touching the gameplay controller |
| `WeaponAiming.java` | `applyConfiguration` takes the held stack and lets an installed scope's `Aiming` factor override the weapon's zoom | no second ADS implementation; the value flows through the existing transition |
| `WeaponClientTick.java` | one `AttachmentClient.clientTick(...)` in `tick`, one `AttachmentClient.reset()` in `reset` | the screen animation needs a tick, and the reset is the existing world-unload hook |
| `common/.../lang/en_us.json` | five key-binding labels | untranslated bindings show raw keys |
| `fabric/.../ArgWeaponryFabricClient.java` | registers the five bindings, drains the open key | Fabric's established key registration point |
| `fabric/.../FabricWeaponNetworking.java` | declares the attachment payloads (both sides) | the existing protocol declaration point |
| `neoforge/.../NeoForgeClientSetup.java` | registers the five bindings, drains the open key | NeoForge's established key registration point |
| `neoforge/.../NeoForgeWeaponNetworking.java` | declares the attachment payloads | the existing protocol declaration point |
| `…/attachments/scopes/dmr_default_scope.json` | added `attachment_model`, `attachment_texture`, `attachment_description`; every original field kept verbatim | the definition had no model/texture reference, and its model file is not at the default path |

Nothing was deleted. No existing test was modified, weakened or removed.

## 4. JSON documentation

Full documentation, including the nested example and the animation clip convention, is in
[`CONTENT_GUIDE.md`](CONTENT_GUIDE.md). The scope configuration from the brief, verbatim, is exactly what the parser
accepts:

```json
{
  "attachment_name": "dmr_scope",
  "attachment_Id": "arg_pack:dmr_scope",
  "type": "Attachment",
  "attachment_category": "scope",
  "attachment_groups": ["arg_scope_default"],
  "advanced_features": [
    { "feature_type": "Aiming", "zooming_levels": [1, 4, 8] },
    {
      "feature_type": "scope_view",
      "scope_overlay_texture": "textures/gui/dmr_scope_overlay.png",
      "parallax": true
    }
  ]
}
```

`AttachmentDefinitionParserTest.theDesignDocumentLoadsExactlyAsWritten` asserts that this document loads with the
capital-I id spelling, both features parsed, and zero errors.

## 5. Integration report

1. **Content-pack loader** — `ArgWeaponry.init()` calls `AttachmentRepository.load(contentPacks, report)`. Discovery
   reuses `WeaponDefinitionDiscovery.listDefinitionFiles`, reads through `ContentPackResources`, and reports through
   `ValidationReport`; the directory is `weapons_registry/attachments/`. A reload calls `AttachmentRepository.reload(...)`,
   which rebuilds the snapshot from scratch (so it can never duplicate) and clears the connector catalog.
2. **Weapon renderer** — `WeaponRenderer.submitBone` calls `AttachmentRenderer.submitAtBone(...)` after submitting the
   bone's own meshes, inside the bone's frame. `AttachmentRenderer` resolves the definition and its model through
   `ConnectorCatalog`, aligns the attachment's connector onto the host's with `ConnectorTransform`, walks the attachment
   model with `AnimatedBoneTransform`, submits geometry through `BedrockCubeRenderer`/`PolyMeshRenderer`, submits the
   scope quad through `ScopeOverlayRenderer`, and recurses into nested connectors.
3. **Animation controller** — `AttachmentScreenVisuals` owns one `WeaponAnimationController`, resolves clips through
   `WeaponAnimationCache`, and sequences start → loop → (slot pose) → end. `FirstPersonWeaponPass` prefers its pose for
   the main hand while it is active. The gameplay controller is never touched and never reset.
4. **Networking** — `AttachmentProtocol.declarePayloads(...)` is called from both loaders' existing declaration points.
   Client → `AttachmentRequestPayload` (action, slot path, attachment id, sequence) → `AttachmentService` (server
   authority) → `AttachmentResultPayload` (verdict). The state itself rides the data component.
5. **Persistence** — `arg_weaponry:attachment_state`, `persistent` + `networkSynchronized`, holding a schema integer and a
   list of `(attachment id, slot path)`. Registered next to `WeaponState` and `EquipComponents`. An empty tree removes the
   component, so an unmodified weapon stores nothing.
6. **GUI** — `AttachmentScreen` extends the vanilla `Screen`, overrides `extractBackground` to draw nothing (the world and
   the weapon stay visible), returns `false` from `isPauseScreen`, and uses the five rebindable `AttachmentKeys`. The model
   it draws is rebuilt per tick from the stack's component, so the server's answer is what the player sees.

## 6. Test report

### Attachment subsystem tests

| Test class | Tests | Result |
| --- | --- | --- |
| `AttachmentDefinitionParserTest` | 13 | pass |
| `AttachmentRegistryTest` | 5 | pass |
| `AttachmentDefinitionLoaderTest` | 4 | pass |
| `AttachmentAuthorityTest` | 12 | pass |
| `AttachmentConnectorTest` | 7 | pass |
| `ScopeOverlayQuadTest` | 6 | pass |
| `AttachmentStateTest` | 8 | pass |
| `AttachmentScreenModelTest` | 4 | pass |
| `AttachmentScreenLayoutTest` | 5 | pass |
| `AttachmentWeaponAdapterTest` | 5 | pass |
| `ShippedAttachmentDefinitionTest` | 1 | pass (the shipped scope definition loads from the bundled pack with no error) |
| **Total** | **70** | **70 passed / 0 failed** |

### Whole shared test suite

* Command: `./gradlew :common:test`
* **1796 tests, 26 failures** — the same 26 failures, in the same 13 classes, that the working tree already had **before
  this milestone**. They come from the in-progress content rework in this tree (the AK74M definition moved to
  `assault_rifles`, the HUD document was rewritten, the DMR display/model changed, and several `Shipped*` tests still assert
  the previous content). Measured on the untouched tree: 1726 tests / 26 failures in those 13 classes. After the change:
  1796 tests (70 added) / the same 26 failures. **No new failure was introduced and no existing test was changed.**

### Build results

| Command | Result |
| --- | --- |
| `./gradlew :common:compileJava` | **success** |
| `./gradlew :common:test --tests 'com.arg_studios.arg_weaponry.attachment.*'` | **success** (70/70) |
| `./gradlew :fabric:compileJava :neoforge:compileJava` | **success** |
| `./gradlew buildFabricJar` | **success** → `build/distributions/arg_weaponry-fabric-26.3-26.3.0.0.jar` (contains the attachment classes and the shipped scope content) |
| `./gradlew buildNeoForgeJar` | **success** → `build/distributions/arg_weaponry-neoforge-26.3-26.3.0.0.jar` |
| `./gradlew buildUniversalJar` | **success** |
| `./gradlew build` (full) | **fails only in `:common:test`**, on the 26 pre-existing content failures above; every compile and jar task succeeds |

Two environment notes, so the numbers can be reproduced:

* The suite has to run with `JAVA_TOOL_OPTIONS=-XX:TieredStopAtLevel=1` on this machine. Without it the Temurin 25.0.5.1
  C2 compiler segfaults in `PhaseCFG::schedule_node_into_block` while compiling JUnit's own
  `AnnotationUtils::findRepeatableAnnotations`, before any mod class is loaded. That is a JDK/JIT crash, not a test
  failure, and it reproduces on the untouched tree.
* The Gradle builds were run with `--offline`.

### What is *not* verified

* **In-game visual behaviour.** This environment has no display, so nothing was verified by running the client. The
  rendering maths (alignment matrix, quad bounds, quad depth, UV order, layout rectangles) is covered by headless tests;
  the *appearance* — how the assembled optic reads on the weapon — must be checked in game. Where the parts land is
  answered numerically in §11. The placeholder reticle is symmetric, so the U direction cannot be read from it; an asymmetric
  overlay is the quickest way to confirm the orientation.
* **Multiplayer round trip.** The payload codecs, the request/verdict flow and the authority are tested as pure logic; the
  server→client component synchronization of the new component was not exercised on a live connection here.

## 7. Isolation audit

Everything below is the complete list of changes **outside** `com.arg_studios.arg_weaponry.attachment` (main and test):

1. `ArgWeaponry.init()` — one call. *Necessary:* it is the only place content packs are read.
2. `ArgWeaponry.registerComponents()` — one call. *Necessary:* data components must be registered in this exact safe point.
3. `WeaponDefinitionParser.KNOWN_PROPERTIES` — four keys added. *Necessary:* shipped content already declares them.
4. `WeaponRenderer` — one overload, one private record field, one call in `submitBone`, one call in `invalidateCaches`.
   *Necessary:* attachments must be drawn inside the existing hierarchy walk and invalidated by the existing hook.
5. `FirstPersonWeaponPass` — one pose preference, one extra argument. *Necessary:* the screen's authored clips have to
   reach the renderer.
6. `WeaponAiming` — one private signature change, one override of the zoom value. *Necessary:* an installed scope must
   change the magnification through the existing system.
7. `WeaponClientTick` — one tick call, one reset call. *Necessary:* playback and the existing world-unload hook.
8. Two loader client classes — key registration and one key drain. *Necessary:* the established per-loader key point.
9. Two loader networking classes — payload declaration. *Necessary:* the established per-loader protocol point.
10. `lang/en_us.json` — five labels. *Necessary:* otherwise the bindings show raw keys.
11. The shipped scope definition — three added properties, nothing removed or rewritten. *Necessary:* it had no model or
    texture reference.

Explicitly **not** touched: firing, projectile and hitscan handling, bullet holes, block destruction, the HUD, the custom
crosshair, movement animation, weapon sway, the aiming implementation, sound handling, the general renderer architecture,
the animation engine, the weapon state schema and its codecs, the content-pack scanner, the recoil system, the equip
system, or any other content-pack category. No mixin was added. No dependency was added — GeckoLib is still only a jar in
`refrence_mods/` — and the mod still builds against the versions declared in `gradle.properties` (Minecraft 26.3,
NeoForge 26.3.0.99, Fabric loader 0.19.5, Java 25).

## 8. Remaining work

**Delivered and tested**

* Definition schema (all documented fields, both id spellings, both group spellings, defaults, diagnostics).
* Registry with duplicate detection, categories (defaults + custom), groups, and a reload that cannot duplicate.
* Feature registry with `Aiming` and `scope_view`; unknown or malformed features are reported and skipped.
* Connector naming (`ac_`/`am_`), resolution, and the alignment matrix (tested, including a rotated ancestor).
* Immutable nested hierarchy with subtree removal, cycle prevention, the 20-total limit and a separate depth guard.
* Compatibility: category/slot rule, group and id policies for weapons and for hosting attachments.
* Server-authoritative install/remove with intent-only payloads and a verdict payload.
* Persistence on a dedicated, network-synchronized data component with its own schema.
* Attachment rendering inside the existing hierarchy walk, nested at any depth, following the host's animation.
* Scope overlay quad: bone-anchored, geometry-sized, on the eye-side face of the lens cube, upright UVs, translucent
  pipeline.
* `Aiming` zoom wired into the existing aiming system (the first level drives ADS).
* The ArcCW-inspired screen: connected sidebar + list, information panel, footer, purple styling, live world, scrolling,
  dynamic slots (including nested), dynamic compatible-only candidates, apply/remove/preview/close on rebindable keys.
* Screen animations: start → loop → end plus the optional per-slot pose, with graceful absence.
* 70 headless tests (including one that loads the shipped pack); both loader jars and the universal jar build.

**Not implemented (deliberately, with the reason)**

1. **Zoom-level cycling.** The data (`zooming_levels`) and the accessor (`AimingFeature.zoomAt`) are complete and the first
   level drives ADS; switching levels in game needs an input decision (scroll? a new binding? a modifier) that the brief
   left open, so it was not invented.
2. **`parallax`.** Parsed, validated, preserved — not interpreted. A parallax overlay is an optical behaviour and the
   milestone explicitly forbids inventing one prematurely.
3. **Presets.** Not implemented. The format is already obvious (`AttachmentState` is a list of installs, so a preset is
   the same list stored outside the stack), but saving/loading presets is a separate feature with its own UI.
4. **`default_attachments` / `default_attachment_tag_groups`.** Parsed and exposed; not applied, because seeding a stack
   belongs to crafting/draw, which is gameplay code this milestone must not change.
5. **Third-person / dropped-item attachments.** The first-person path draws attachments; the static world path does not,
   because `WeaponStaticRenderer.Target` carries no stack, so a dropped or holstered weapon shows its bare model.
6. **Per-attachment animations.** An attachment model is drawn with its authored transforms only; there is no
   per-attachment animation document in this milestone.
7. **In-game visual verification** and a **live multiplayer round trip**, as stated in section 6.
8. **A reticle / thermal / PIP optical pipeline.** Out of scope by the brief; the `scope_view` feature is the extension
   point.

## 9. Phase log

| Phase | State | Note |
| --- | --- | --- |
| 0 — investigation | done | `ARCHITECTURE.md`; no subsystem code was written before it |
| 1 — definitions and registry | done | parser, registry and loader tests |
| 2 — connectors and basic rendering | done | alignment matrix and quad maths tested headlessly |
| 3 — hierarchy, compatibility, limits, persistence, authority, networking | done | authority, hierarchy, state and adapter tests |
| 4 — `Aiming`, `scope_view`, overlay quad | done, `parallax` deferred | rendering maths tested |
| 5 — customization GUI | done | model and layout tested; drawing validated by compilation only |
| 6 — viewmodel animations | done | clip naming tested; playback requires a client |
| 7 — presets and refinements | **not done** | listed in section 8 |

## 10. Defect report — "the attachment screen shows 0/20, No connectors, Select a slot"

**Symptom.** With the M100 DMR held, the screen opened, named the weapon correctly, and showed an empty slot list.

**Trace.** The screen builds its slots from `AttachmentHosts.weapon(pack, definition)`, which resolves
`definition.display()` → the display document → `display.model()` → `ConnectorCatalog` → `ConnectorResolver.slotNames`.
Every step was checked against the real files:

| Step | Source content | Content the client actually loaded |
| --- | --- | --- |
| Weapon definition | `weapons_registry/weapons/dmrs/m100_dmr.json` (display → `weapons/dmrs/m100_dmr/m100_dmr`) | same document (older revision) |
| Display document | `model: arg_pack:weapons/dmrs/m100_dmr/m100_dmr` | same field |
| Geometry | `models/weapons/dmrs/m100_dmr/m100_dmr.json`, **55 bones**, including `attachments_positions` → `am_stock`, `am_scope`, `am_grip`, `am_muzzle` | the installed copy under `<gameDir>/arg_weaponry/arg_default_pack`, **44 bones, no `am_*`/`ac_*` bone at all** |

**Root cause.** The connector code was never reached with a connector bone, because the client was running a **stale
installed content pack**. `BundledPackInstaller` deliberately preserves a `managed` pack folder whose tree no longer
matches the hash it wrote ("modified locally … delete the folder to receive the bundled version"), so the older model kept
being loaded even though the source pack had gained the four mounts. Fingerprints proved it:

* bundled pack (source and build resources, identical): 122 files, `fb1d6e43…`;
* installed pack actually read by the client: 111 files, `1950ba9c…`;
* the install-state file recorded `205b002e…` for both, so the installed tree was neither what the mod wrote nor what the
  mod now ships. A plain relaunch could not fix it.

**Why it was invisible.** `AttachmentHosts.weaponSlots(...)` collapsed four different outcomes - display missing, model
missing, model without connectors, no connectors declared - into one empty list. The screen could only say "No
connectors", and nothing in the log explained it.

**Fix (smallest architectural one).**

1. `HostModelResolution` (new, `attachment/connector`): the resolution is now a value with a `Status`
   (`RESOLVED`, `DISPLAY_UNAVAILABLE`, `MODEL_UNAVAILABLE`, `NO_CONNECTORS`), the model resource, the bone count and a
   message that names exactly what was looked at.
2. `AttachmentHosts.resolveHostModel(...)` reports the failing step (once per generation) instead of returning `[]`, and
   its result is cached per content generation, so the screen can show the reason every frame without doing I/O per frame.
3. `HostSource` (new, `attachment/connector`): the host's four real inputs (pack, display id, name, policy) as a value,
   with `HostSource.of(pack, definition)` as the adapter. This removed the dependency of connector resolution on
   `WeaponDefinition` - which is what made the path impossible to test headlessly - and gave the weapon host and a nested
   host one code path.
4. `WeaponDisplayLoader.load(pack, displayId, source, report)` overload: the existing method now delegates to it, so a
   display document can be resolved from its identifier alone. Behaviour unchanged for every existing caller.
5. The screen shows the reason in the sidebar instead of a bare "No connectors".

No connector was hardcoded, `WeaponRenderer` and the animation system were not touched, and the compatibility/enforcement
logic is unchanged.

**Regression tests.**

* `M100DmrConnectorDiscoveryTest` - runs the real chain (shipped weapon document → display → geometry → connectors →
  screen model) over the mod's own default pack and asserts that `stock`, `scope`, `grip`, `muzzle` reach the sidebar and
  that the shipped scope is offered for the `scope` connector.
* `AttachmentHostResolutionTest` - asserts the three failure modes are distinguishable, that the message names the model
  and the accepted spellings, and that the real bone count is reported (the shipped model with its four connector bones
  renamed away).

**Files changed by this fix**

| File | Change |
| --- | --- |
| `attachment/connector/HostModelResolution.java` | new: the resolution value and its four statuses |
| `attachment/connector/HostSource.java` | new: the small host input value + the `WeaponDefinition` adapter |
| `attachment/networking/AttachmentHosts.java` | resolves and reports through the two new types; caches the resolution per generation; explains a failure once |
| `attachment/client/gui/screen/AttachmentScreen.java` | draws the resolution's reason under "No connectors" |
| `client/display/WeaponDisplayLoader.java` | `load(pack, displayId, source, report)` overload; the definition method delegates to it |
| `common/src/test/.../attachment/M100DmrConnectorDiscoveryTest.java` | new end-to-end test |
| `common/src/test/.../attachment/AttachmentHostResolutionTest.java` | new failure-mode test |
| `common/src/test/.../attachment/ShippedPackFixture.java` | new shared fixture that copies the shipped pack for a test |

The stale run-directory pack (`fabric/runs/client/arg_weaponry/arg_default_pack`) was moved aside so the next launch
installs the current bundled content; the folder is a generated run artifact and the previous copy was preserved as
`arg_default_pack.stale-<timestamp>`.

## 11. Scope attachment rendering: what was verified

This section answers the seven verification questions from the rendering phase, then reports the two defects the answers
turned up. Everything here is measured from the shipped files by `ScopeAttachmentRenderingTest`; nothing was verified by
looking at a screen, because this environment has no display.

### 11.1 The scope is mounted on `am_scope` through `ac_scope`

The shipped weapon model has a bone `am_scope` (pivot `(0, 8.375, 5.40625)`, parent `attachments_positions`, no
rotation) and the shipped scope model has a bone `ac_scope` (pivot `(0, -0.21875, -2.3125)`, root, no rotation). The
screen installs `arg_pack:dmr_scope` at the slot path `scope`, and the renderer resolves that path to the connector
`am_scope` on the weapon and `ac_scope` on the attachment. The placement matrix is therefore
`T(0, 8.59375, 7.71875)`: it puts the scope's `ac_scope` pivot exactly on the origin of the weapon's `am_scope` frame, and
its basis columns have unit length, so the attachment is neither rescaled nor rotated. All three properties are asserted
against the real files.

### 11.2 The model that is rendered is the configured one

`attachment_model` is `arg_pack:attachments/scopes/sassy_dmr_scope`, i.e. `models/attachments/scopes/sassy_dmr_scope.json`,
and `attachment_texture` is the matching 2048x2048 atlas. **Content note:** that model currently contains ten bones and
thirteen cubes, and all of them belong to the ocular cluster (`ocular` 4 cubes, `ocular_ring` 8) and the lens
(`scope_overlay` 1). `sassy_scope` and `scope_body` carry no geometry, so there is no tube and no receiver between the
mount and the eyepiece. The optic therefore renders as a lens ring, roughly 2 x 2.26 x 2.26 model units, floating where
the eyepiece belongs - not because of a placement bug, but because the body of the model is not authored yet.

### 11.3 Position, rotation and scale against the Blockbench model

Composed into weapon model space (units of 1/16 block, `-Z` is the muzzle):

| Part | Position |
| --- | --- |
| rail mount `am_scope` | `(0, 8.375, 5.406)` |
| scope connector `ac_scope` | lands exactly on the rail mount (see 11.1) |
| lens cube `scope_overlay` | `x[-1,1]`, `y[9.469, 11.469]`, `z[13.219, 13.719]` |
| reticle plane (this build) | `z = 13.739`, i.e. the lens' eye-side face |
| whole scope geometry | `x[-1,1]`, `y[9.314, 11.572]`, `z[12.460, 14.720]` |

The mount is at `z = 5.406`, so the authored `ac_scope` pivot puts the eye-piece 8.06 units (0.50 blocks) behind the rail
and 2.09 units above it. That is a plausible place for an eyepiece, and it is exactly where the scope model says it should
be: the offset comes from the content (`ac_scope` at `z = -2.31` versus the ring at `z = 5.86`), not from the matrix,
which is a pure translation between the two connector pivots.

### 11.4 The `scope_overlay` bone is found at runtime

The renderer walks every bone of the attachment model and compares `bone.name()` with `scope_view.overlay_bone`. The
shipped definition does not override the key, so the default `scope_overlay` is used, and the shipped model has a bone
with that name under `sassy_scope` (pivot `(0, 1.875, 5.75)`, one cube). The test asserts the bone exists, that it carries
geometry, and that it is a child of the scope body rather than a root.

### 11.5 The configured texture is drawn as a model-space quad - on the eye side of the lens

**Defect found and fixed.** The quad was placed behind the lens (`minZ - 0.02`), which is invisible with this content: the
`scope_overlay` cube maps the whole `[0,0]-[2,2]` atlas tile onto its `north`/`south` faces, and that 256x256 region of
the atlas is **100% alpha 255**. An opaque lens occludes a plane behind it in every frame, from every angle, so the reticle
could never appear. The quad now sits on the eye-side face (`maxZ + 0.02`), which is correct for both authorings - an
opaque lens shows the reticle on its surface, a transparent one still shows it behind the glass - and is asserted
(`corners[0].z() > bounds.maxZ()`). The pixel evidence is itself a test, so the day the atlas gains transparency the
decision is re-examined instead of silently inherited.

### 11.6 Orientation, depth ordering, transparency, visibility

* **Orientation.** Corners are emitted bottom-left, bottom-right, top-right, top-left at a constant `Z`, with `+Y` up and
  `u` along `+X`; `v = 0` is the image's top row, so the sprite is upright. Seen from `+Z` - the side the optic is looked
  through - the winding is counter-clockwise, which is the front face, and the vertex normal is `+Z`. That is the same
  convention as `MuzzleFlashQuad`, the project's existing model-space quad.
* **Depth ordering.** The lens cube is submitted through the cutout pipeline and writes depth; the reticle is translucent
  and drawn after it, on the near side, so it always blends over the lens and is still hidden by anything in front of it.
* **Transparency.** The reticle texture is 64x64 with 3743 of 4096 pixels fully transparent, so it needs blending rather
  than a cutout; `AttachmentRenderTypes.overlay` uses the vanilla translucent entity pipeline, falls back to cutout if a
  backend cannot build it, and writes full brightness because a reticle is an illuminated element.
* **Visibility.** The quad is submitted only when an installed attachment declares `scope_view`, the model contains the
  configured bone and the texture resolves; each missing ingredient is a silent no-draw plus one diagnostic, never a
  placeholder texture.

### 11.7 Behaviour during aim-down-sights

The quad is submitted inside the attachment's own bone chain, which lives inside the weapon's placement, so it inherits the
whole hierarchy: the hip pose, the ADS blend, recoil, sway and every animated bone above the scope. It is not a screen
overlay and needs no special case for aiming.

**Open issue, content not code.** With the shipped numbers the reticle plane composites to `z = 13.74` while the weapon's
`aiming_view` anchor - the camera during a full aim - is at `z = 13.125`, and the barrel points at `-Z`. The plane is
0.34 units *behind* the eye and 0.54 units above it, so at full aim it is out of view. Either the content moves the anchor
back (`aiming_view` around `(0, 10.47, 13.97)` would give 0.23 units of eye relief in front of the reticle) or the scope
moves forward (shifting `ac_scope` in the scope model by about `(-0.03, +0.54, +0.34)`). Both are Blockbench decisions and
neither belongs in the renderer, so neither was made here; the relationship is pinned by a test with the numbers above so
that a content change cannot pass unnoticed.

### 11.8 The sidebar screenshot: two real causes, both fixed

With the scope installed the sidebar highlighted **Stock** while the scope sat in **Scope**, and the scope appeared in the
candidate list. That was not intended hierarchy presentation:

1. **The default selection was the first connector.** `AttachmentScreen.rebuild()` selected `slots.get(0)`, which the bone
   order makes `stock`. The screen now selects the first *occupied* connector (`AttachmentScreenModel.preferredSlot()`), so
   it opens on `Scope` with the installed scope highlighted.
2. **The scope was compatible with every connector.** The shipped weapon names `arg_pack:dmr_scope` in
   `supported_attachments`, and only the host side of the connector rule was enforced, so the explicit id made the scope
   acceptable on `stock`, `grip` and `muzzle` too - where its model has no connector to mount on. The authority now also
   requires the attachment to expose the connector it is installed on (`AttachmentVerdict.ATTACHMENT_CONNECTOR_MISSING`),
   fed by `AttachmentConnectors` (cached per pack and model). The renderer refuses to draw such an installation instead of
   placing it with an identity alignment, so an older save cannot produce a scope parked at the stock.

### 11.9 Files changed in this phase

| File | Change |
| --- | --- |
| `attachment/client/scope/ScopeOverlayQuad.java` | quad moved to the lens' eye-side face, with the pixel evidence recorded in the javadoc |
| `attachment/client/scope/ScopeOverlayRenderer.java` | javadoc corrected to the new depth relationship |
| `attachment/client/render/AttachmentTextures.java` | resolves a texture id once, dropping `textures/` and the extension, so every spelling shares one upload |
| `attachment/client/render/AttachmentRenderer.java` | skips (and reports once) an installation whose slot the attachment has no connector for; clears the new caches |
| `attachment/connector/AttachmentConnectors.java` | new: the attachment-side connector lookup, cached per pack and model |
| `attachment/compatibility/AttachmentVerdict.java` | new verdict `ATTACHMENT_CONNECTOR_MISSING` |
| `attachment/authority/AttachmentAuthority.java` | `check`/`install` take the attachment's own connector slots |
| `attachment/client/gui/AttachmentScreenModel.java` | attachment-side lookup seam, `preferredSlot()` |
| `attachment/client/gui/screen/AttachmentScreen.java` | opens on the occupied connector |
| `attachment/networking/AttachmentService.java` | server passes the attachment's own connectors |
| `attachment/registry/AttachmentRepository.java` | clears the new cache on reload |
| `common/src/test/.../attachment/ScopeAttachmentRenderingTest.java` | new: alignment, overlay bone, quad geometry, texture resolution, lens opacity, ADS relationship |
| `common/src/test/.../attachment/AttachmentAuthorityTest.java` | attachment-side connector rule |
| `common/src/test/.../attachment/M100DmrConnectorDiscoveryTest.java` | the screenshot scenario, end to end |
| `common/src/test/.../attachment/ScopeOverlayQuadTest.java`, `AttachmentScreenModelTest.java` | updated to the new depth side and the new seam |
| `docs/attachment-system/CONTENT_GUIDE.md` | documents the eye-side placement |

**Tests.** 84 in the attachment package (75 before this phase), all passing. `WeaponRenderer`, the animation system and the
GUI layout were not touched.

## 12. Scope zoom-level cycling

The configured `Aiming.zooming_levels` array was parsed and validated but only its first entry was ever used. This phase
makes the rest reachable through one rebindable key, without adding a second aiming path, a camera system or a persistent
component.

### 12.1 Where the pieces live

| Concern | Type | Notes |
| --- | --- |
| Which level is selected, and cycling rules | `attachment/client/aiming/ScopeZoomStore` | pure, no Minecraft types |
| Which stack is held, which optic is on it | `attachment/client/aiming/ScopeZoomSelection` | reads `LocalPlayer` + `ItemStack` |
| The binding | `attachment/client/input/ScopeZoomKey` | `KeyMapping`, drained once per tick |
| Level -> magnification | `attachment/client/aiming/AttachmentAimZoom` | index-aware overload added |
| Applying the magnification | `client/aiming/WeaponAiming#applyConfiguration` | three lines changed |

### 12.2 State storage

**A client-side map keyed on `(hotbar slot, item id)`.** The selection never leaves the client: it changes nothing on the
item, so a data component would have meant a schema change, a save size cost and a network round trip for a camera
preference. The key is `(slot, item id)` rather than the `ItemStack` instance because the client replaces stack instances on
every inventory synchronization - an identity map would forget the selection the first time the weapon fired.

What that buys, and what it costs:

* two M100 DMR stacks in two slots keep independent selections, and returning to a stack restores its own level;
* switching weapons does not carry a level across, and a weapon without an optic has no level at all;
* the selection is **not** serialized with the inventory and does not survive a world reload or a game restart (stated in
  the content guide as well);
* a stack moved to a different slot does not take its selection with it, and a different weapon put into a slot inherits
  that slot's index - safe, because every read is clamped against the levels the optic actually has.

`ScopeZoomSelection.reset()` runs from `AttachmentClient.reset()`, which is called on world unload, so nothing leaks
between worlds. A content reload needs no reset: features are resolved fresh on every read, and the index is clamped
against the level count each time.

### 12.3 The key

`Cycle Scope Zoom`, default **Z**, in the mod's own `ARG Weaponry` category on both loaders
(`KeyMappingHelper.registerKeyMapping` on Fabric, `RegisterKeyMappingsEvent#register` on NeoForge). Z is the only letter
mnemonic no vanilla or ARG control uses: vanilla owns WASD, space, shift, ctrl, 1-9, E, Q, F, T, /, Tab, Esc, L, P and
F1-F12; ARG owns R (reload), B (fire mode), I (inspect), G (attachment screen), C (screen-only close) and the Ctrl+Alt
developer shortcuts; firing and aiming stay on the mouse buttons. `consumeClick()` is drained in a loop, so one press is
one level change and holding the key does nothing further - the same pattern as the reload, fire-mode and inspect keys.
The press is inert unless the main hand holds a weapon with an installed optic that declares `Aiming` with more than one
level.

### 12.4 WeaponAiming integration

`applyConfiguration` already replaced the weapon's `aiming_zoom` with an installed optic's factor. The only change is that
the factor now comes from the selected level of that optic:

```java
AimingFeature optic = AttachmentAimZoom.aimingFor(AttachmentStorage.tree(stack), AttachmentRepository.registry());
if (optic != null) {
    zoom = (float) AimZoom.sanitise(optic.zoomAt(ScopeZoomSelection.indexFor(player, stack, optic)));
}
```

The factor is assigned to the existing `zoom` field exactly once and converted to a field-of-view multiplier once, by
`AimZoom.fovMultiplier`. Nothing else in the aiming path changed: the same transition duration, the same easing curves, the
same `aimProgress`/`zoomProgress` interpolation, the same sprint and reload rules, the same single `fovMultiplier` read by
the camera. A weapon with no optic, or one without an `Aiming` feature, resolves no factor at all and keeps its own
`aiming_zoom`, so untouched content behaves exactly as before.

Because `zoom` is re-resolved every client tick, a scope installed, removed or swapped takes effect on the next tick with no
event plumbing, and a level change while already aiming applies immediately (the aim transition is already complete; no
second smoothing was introduced for it).

### 12.5 Safe behaviour when the optic changes

| Situation | Behaviour |
| --- | --- |
| optic removed | index is irrelevant (no feature) and the weapon's own zoom applies; the stored index is kept for a re-fit |
| optic replaced by a weaker one | index clamped to the new last level on the next read, and the clamped value is written back |
| optic replaced by a stronger one | the previous index is reused (it is still valid), so a re-fitted stronger optic keeps the player's level |
| optic with one level | index resolves to `0`, and the key does nothing |
| no optic / no `Aiming` feature | no override, no cycling, no feedback message |
| corrupt or out-of-range index | clamped to `0` (negative) or the last level (too large) |
| content reload | features are re-read per call, so new levels are picked up immediately; the index is clamped as usual |

### 12.6 Feedback

The action bar message `Scope zoom: 4x` uses `LocalPlayer#sendOverlayMessage`, the channel the firing-mode key already
uses, and the label comes from `ScopeZoomStore.label` (`4`, `2.5`, ...). No HUD change was made. A future ammo-HUD widget
can read the selected factor through `ScopeZoomSelection.selectedZoom(player, stack)` without touching `WeaponAiming`.

### 12.7 Tests

`ScopeZoomStoreTest` (13 cases): default is the first level; cycling; wraparound for 1-7 configured sizes; single level;
zero/negative level count; invalid and corrupt indices; two stacks independent; returning to a stack; clamping when the
optic gets weaker; null keys; clearing; label formatting; and that the key survives a replaced stack object.

`AttachmentZoomCyclingTest` (7 cases, run against the shipped pack): the shipped `dmr_scope` really declares
`[1, 4, 8]`; each level is applied exactly once (no double magnification); the default is the first level; an out-of-range
index falls back to it; no optic, no registry and a non-`Aiming` part all change nothing; and a weaker optic clamps the
selection before it can reach the aim.

`ShippedTranslationsTest` now also asserts that the binding label and the action-bar message are translated.

Attachment package: **104 tests, 0 failures** (84 before this phase).

### 12.8 Not verified in game

Nothing in this phase was seen running: this environment has no display. Not verified by observation: that Z produces one
level change per press in the real client, that the action-bar text renders as expected, that cycling while aiming looks
right with the 4x and 8x fields of view, and that the two loaders' registration shows the entry in the Controls screen.
Those follow from the same `KeyMapping`/`consumeClick` pattern the reload, fire-mode and inspect keys already use, and from
compilation of both loaders, but they are code-level and test-level results, not visual ones.

## 13. Phase 7 + 8: remaining features, integration and final verification

The audit that opened these phases found the subsystem complete except for five things, which is what was built. Nothing
that already worked was rebuilt: the screen's start/loop/end clips, the connector discovery fix, the zoom cycling and the
first-person rendering path were left exactly as they were.

### 13.1 Presets

**Implemented. Tested headlessly. Not visually verified (no display in this environment).**

* Storage is the `arg_weaponry:attachment_presets` data component on the weapon stack - a *new* component, so the weapon
  state and attachment state schemas are untouched. Presets therefore travel with the item: they survive saves, reconnects
  and restarts, they are synchronized by vanilla, and each stack keeps its own collection.
* The client sends a **name only**. Save snapshots the server's own tree; load replays the stored entries through
  `AttachmentAuthority` on the live registry and applies the result only if every entry is accepted (`AttachmentPresetValidator`,
  all-or-nothing). Delete touches nothing but the preset.
* `AttachmentPreset`/`AttachmentPresets` (pure) own the rules: names trimmed and clipped to 32 printable characters, unique
  case-insensitively, at most 8 presets, installs ordered parents-first so a replay always finds its host.
* GUI: a 12-pixel preset strip as the last line of the information panel (no new panel, no dialog, no text field). Chips
  are clickable, the matching configuration is tinted green, `P` saves (overwriting the selected preset or the next free
  `Preset N`), `L` loads, `Delete` removes, and the server's answer appears at the right end of the strip.
* Verdicts added: `preset_unknown`, `preset_name_invalid`, `preset_limit_reached`, `preset_empty`; a stale entry's failure
  is reported with the underlying verdict plus the slot path and attachment id that broke it.

### 13.2 Default attachments

**Implemented. Helper logic tested. The stack-level half is code- and compile-verified only.**

The existing `default_attachments` and `default_attachment_tag_groups` keys are now applied by `AttachmentDefaults.seed`
from `WeaponItem#inventoryTick` (server only). Each default lands on the first connector its own model exposes, is checked
by the same authority as a manual install, and failures are reported once per id and skipped so one bad entry cannot strip
a weapon of the rest. A one-bit `arg_weaponry:attachment_seeded` component makes it happen exactly once and never over an
existing configuration. Nested defaults cannot be expressed by this schema and are documented as such instead of being
invented.

### 13.3 Scope parallax

**Implemented. Maths tested. Not visually verified.**

`ScopeParallax` turns the overlay bone's origin in view space into a displacement: lateral offset over distance, ratio
clamped to `0.35`, scaled so the worst case is `0.6` model units, applied opposite to the eye offset and smoothed at
`0.35` per frame. It is exactly zero when the eye is centred (so aiming is unaffected), zero when the optic is behind the
camera or further than 4 blocks away (which is what a world-space pose looks like), and cleared when `parallax` is false or
absent. The offset moves only the reticle quad's corners inside the `scope_overlay` bone's frame, so the quad still
inherits the weapon, the animation and the ADS blend - no second camera, no PIP, no render-state change.

### 13.4 Dropped and holstered rendering

**Implemented. Compile-verified and code-reviewed; not visually verified.**

The limitation recorded earlier turned out to be narrower than described: `WeaponStaticItemModel#update` already receives
the `ItemStack`, so the stack's attachment tree was available at the one place where vanilla hands it over. The tree now
travels inside `WeaponStaticRenderer.Target`, and `WeaponRenderer.submitStaticBone` calls the very same
`AttachmentRenderer.submitAtBone` hook the first-person walk uses. Consequences: dropped items, ground items, item frames,
shelves and other players' weapons draw their own attachments through the connector/alignment machinery with no duplicated
rendering logic, nested attachments work because the hook recurses through the tree, and no global or player-held state is
read at draw time, so two stacks cannot leak into each other. The display editor's preview deliberately passes an empty
tree: it previews an authored transform, not a stack.

### 13.5 Nested GUI navigation

**Implemented. Model logic tested. Not visually verified.**

The recursive slot collection, the per-depth indentation and the per-slot select/install/remove already existed. What was
missing was orientation and a way back:

* the information panel's heading is now the breadcrumb of the selected path (`SCOPE > ACCESSORY`) whenever the selection
  is nested, and the plain heading at the weapon level;
* `Backspace` (rebindable) selects the parent connector, and does nothing at a weapon-level connector instead of selecting
  a path that does not exist;
* one new footer entry documents it, next to the four existing controls;
* empty nested connectors remain visible only while their parent is installed, removing a parent still removes its whole
  subtree, and the candidate list is still filtered by the real host - so an impossible combination cannot be shown.

### 13.6 Multiplayer authority

Unchanged in shape and extended in scope: every new action is an intent. `SAVE_PRESET`, `LOAD_PRESET` and
`DELETE_PRESET` reuse the existing request/result payload pair (the name travels in the request's free-text field) and the
existing `AttachmentResultPayload` carries the verdict back. The server resolves the held stack, the definition, the
connectors, the policy and the limits from its own side, so a modified client can neither invent a configuration to save
nor force a preset that no longer fits the content. There is still no client-side attachment state: the screen renders the
synchronized component.

### 13.7 Performance

The preset and default paths were designed to cost nothing when unused. `AttachmentDefaults.seed` returns on a cached
boolean for weapons that declare no defaults and on one component lookup for stacks already seeded; the preset strip reads
the component only while the screen is open; `AttachmentPresetValidator` runs once per load request, never per frame; the
parallax offset is a handful of float operations per overlay plus one small map entry, cleared on reload. No new
per-frame allocation was added to the render path, and no cache was introduced where the existing ones (connector catalog,
model cache, texture cache, host resolution) already answer.

### 13.8 Tests

| Suite | Cases | Covers |
| --- | --- | --- |
| `AttachmentPresetTest` | 9 | names, ordering, collection limits, matching, all-or-nothing replay, stale id, wrong connector, empty preset, null safety |
| `ScopeParallaxTest` | 7 | centred, off-axis, bound, behind/far, disabled/NaN, translated pose, smoothing |
| `AttachmentDefaultsTest` | 4 | id and group expansion, empty document, first connector, part without connectors |
| `AttachmentNestedNavigationTest` | 3 | breadcrumb, parent path, depth-ordered nested rows |

Attachment package total: **127 cases, 0 failures** (104 before this phase). The full suite result and the loader builds are
recorded in the final report below.

### 13.9 Phase 8 verification results

| Check | Result |
| --- | --- |
| `:common:test` | 1853 tests, **26 failures** - the same pre-existing set as before this phase (`WeaponHudConfig`, `ShippedCubeGeometry`, `M100DmrDisplayCompatibility`, the `ak74m` item translation, `ShippedWeaponDefinitions`, `ShippedWeaponEquipSound`, `ShippedGlowingPartsConfiguration`, `ShippedSwayConfiguration`, `ShippedJumpClipContinuity`, `ShippedEquipClipsHaveNoDeadTail`, `BedrockCubeUvMapping`, `WeaponDefinitionParser*`). No attachment or aiming test fails. |
| Attachment package | 127 tests, 0 failures (was 104) |
| `:fabric:build` | success (jar produced) |
| `:neoforge:build` | success (jar produced) |
| `buildUniversalJar` | success (`build/distributions/arg_weaponry-universal-26.3-26.3.0.0.jar`) |
| `:fabric:javadoc` | 5 errors, all pre-existing and outside this subsystem (`weapon/effects/*`, `BulletTrailConfig`); no attachment javadoc error |

**Not verified in game (no display in this environment):** the preset strip's appearance and clicks, the breadcrumb line,
`Backspace` navigation, one-key-per-press behaviour of the four new bindings, dropped/shelved/third-person attachment
appearance, the parallax offset's direction and feel, defaults seeding a real crafted weapon, and a two-client
multiplayer session. Those are compile-, test- and review-level results only. The parity note: on NeoForge the attachment
key drain runs after the shared client tick, so a screen key takes effect on the following tick; the screen itself reads
the synchronized component, so the visible result is the same.

## 14. Modernized GUI, HUD suppression, movement and attachment items

### 14.1 Textured GUI (implemented, tested, not visually verified)

**Assets** - all original, all inside `assets/arg_weaponry/textures/`:

| Path | Size | Purpose |
| --- | --- | --- |
| `gui/attachments/panel.png` | 48x48, 12px caps | the connected panel surface (nine-slice) |
| `gui/attachments/header.png` | 24x24, 6px caps | header and footer bars |
| `gui/attachments/row_normal.png` | 24x16, 6x4 caps | an idle list row |
| `gui/attachments/row_hover.png` | 24x16 | a row under the pointer |
| `gui/attachments/row_selected.png` | 24x16 | the selected row |
| `gui/attachments/accent.png` | 8x8 | the purple stripe under the header |
| `gui/attachments/icons/{scope,grip,muzzle,stock,accessory,preset,empty}.png` | 16x16 | connector and category icons |
| `item/attachment.png` | 32x32 | the attachment item icon |

They are 32-bit with alpha, so the world and the first-person weapon stay visible behind the interface, and they are drawn
through `RenderPipelines.GUI_TEXTURED` only - no render state is touched anywhere. `AttachmentGuiAssets` holds the paths, the
icon fallback and the nine-slice geometry (pure), `AttachmentGuiTextures` the identifiers, `AttachmentGuiRenderer` the blits.
Every panel, bar, row and chip the screen used to fill is now a textured nine-slice draw; the layout, the scrolling, the
preset strip, the nested navigation, the information panel and the keybindings are unchanged.

**Tests:** `AttachmentGuiAssetTest` (6 cases) - every declared texture exists and decodes, the sizes match the nine-slice
assumptions, an unknown category falls back to the empty icon, the nine patches tile the destination exactly once and never
leave it, a destination smaller than its borders degrades instead of producing a negative patch, and the HUD rule only fires
for this screen in a world.

### 14.2 HUD suppression (implemented, tested, not visually verified)

`HudAttachmentScreenMixin` cancels `Hud#extractRenderState` at HEAD while the attachment screen is open. Because
`HudWeaponHudMixin` appends the ARG weapon HUD at that method's tail, one cancellation removes the vanilla overlay (health,
armour, hunger, experience, hotbar, crosshair, effects) **and** the weapon HUD. No option is written, `Hud#isHidden` (F1) is
untouched, and every exit path - Escape, the close key, a forced close, another screen replacing this one, death, disconnect, a
world unload - restores the overlay on the next frame because the decision is re-evaluated per frame from the current screen.
The first-person weapon and the world are drawn by other renderers and stay visible.

### 14.3 Movement while customizing (implemented, tested, not visually verified)

`AttachmentScreen#isPauseScreen()` was already `false`, so the world ticks; the missing piece was the input. A screen swallows
key events, `Minecraft#handleKeybinds` is skipped while one is open, and vanilla therefore never marks a movement binding
down. `AttachmentScreen` now mirrors exactly seven bindings - forward, back, left, right, jump, sneak, sprint - through
`AttachmentMovement`, and lets go of all of them in `removed()`, `onClose()` and the world-unload reset. `AttachmentMovementState`
(pure) is that bookkeeping, so "no stuck key" is a tested property rather than a hope. Nothing else is mirrored: firing,
aiming, reloading, fire-mode switching, inspecting and the screen's own controls keep their existing paths, and clicks go to
the screen because vanilla skips the keybind pass entirely.

**Known limitation:** the mouse cursor stays free for the interface, so the camera does not rotate while the screen is open.
Vanilla only turns the player while the mouse is grabbed, and grabbing it would make the panels unclickable; WASD movement was
the requested behaviour and is what was implemented.

**Tests:** `AttachmentMovementStateTest` (5 cases) - exactly seven intents, none of them a gameplay action; press/release
semantics; `clear()` reports exactly what must be released; null safety; the held view is a copy.

### 14.4 Attachment items (implemented, tested where testable, not visually verified)

`AttachmentItemRegistration.registerItems` mirrors `AmmunitionRegistration` exactly and runs in the same registry pass from
`ArgWeaponry.registerItems()`, after `init()` parsed the definitions - so it never touches a frozen registry. Item id = attachment
id, one `AttachmentItem(pack, definition)` per definition, stack size 16, name via `ItemNames` (pack translation, else the
humanised `attachment_name`), icon via one shared model `arg_weaponry:attachment` (resolved by `AttachmentItemModels` through
the existing `ModelManagerMixin`), and creative-tab placement after the pack's ammunition through `CreativeTabContents`.

| Question | Answer |
| --- | --- |
| Are attachments consumed on install? | **No.** Installation is unchanged: server-authoritative slot+id, no inventory operation. |
| Do they need to be in the inventory? | **No.** They are registry entries (creative, `give`, pick-block, future recipes). |
| Can two attachments share an id? | No - the second is reported and skipped. |
| Foreign namespace? | Reported, no item. |
| Missing definition? | Nothing is registered; the loader report names the file. |
| Reload double registration? | Impossible: the pass is guarded by `itemsRegistered` and a duplicate check. |

**Tests:** `AttachmentItemIdTest` (6 cases) - identity mapping, registerable, missing definition, foreign namespace, duplicate,
and namespace-before-duplicate ordering.

### 14.5 Verification status

* Attachment package: **144 tests, 0 failures** (127 before this phase).
* Full suite: 1870 tests, 26 failures - the identical pre-existing set; no new failure.
* `:fabric:build`, `:neoforge:build` and `buildUniversalJar` all succeed.
* **Nothing in this phase was seen running.** GUI appearance, HUD hiding, in-game movement and the item icons are compile-,
test- and review-level results only; the in-game checklist in Part 9 of the request has not been executed.

## 15. Fix: missing-texture checkerboard on the attachment GUI

### 15.1 Why the checkerboard appeared

`GuiGraphicsExtractor#blit(Identifier, ...)` is not a sprite call: it resolves its argument with
`minecraft.getTextureManager().getTexture(location)`, i.e. the identifier is a **resource key** that must carry the full path
including the `.png` extension - exactly as vanilla writes `minecraft:textures/gui/container/inventory.png`. The new
identifier helper built `arg_weaponry:textures/gui/attachments/panel` with the extension omitted, so the texture manager had
no resource for that key, registered its missing-texture fallback for the unknown id, and every panel, bar, row and chip drew
the black-and-magenta checkerboard. The PNGs themselves were present, valid and correctly pathed inside the JAR the whole time -
the lookup key was simply wrong, which is why the defect appeared on *every* surface at once and never on the item icon (that
one is resolved by an item model, not by this helper).

### 15.2 Which identifiers were wrong

One helper, `AttachmentGuiTextures.id(String)`, and therefore every texture it produced (`panel`, `header`, `row_*`, `accent`,
`icons/*`, plus the identifiers added here). No path, namespace or file name was wrong; only the extension was missing. The fix
is one line, now expressed through `AttachmentGuiAssets.resourcePath(String)` so the contract is testable:

```java
public static String resourcePath(String path) {
    return "textures/" + path + ".png";       // the TextureManager key, not a sprite id
}
```

A second, independent defect of the same family was found while validating: `AttachmentGuiAssets.slices(...)` filled each
patch's *source* rectangle from its destination size. With a 300-pixel-wide panel the top edge asked for `u = 12..288` of a
48-pixel texture, so once the identifiers were fixed the edges would have smeared the clamped last column instead of drawing a
border. The source bands are now the authored ones (cap, stretched middle, cap), and `AttachmentGuiRenderer.icon(...)` and
`accent(...)` had the same destination-as-source mistake, which cropped icons to their top-left corner and duplicated the
accent stripe 37 times across the header; both now scale from the full source.

### 15.3 Were the original PNGs valid?

Yes - all fourteen decoded correctly and were present in the built JAR. They were nonetheless thin placeholders (flat fills,
one-pixel accents), so every one of them was repainted, and three were added.

### 15.4 Regenerated artwork

| Resource (under `assets/arg_weaponry/textures/`) | Size | Nine-slice caps | Notes |
| --- | --- | --- | --- |
| `gui/attachments/panel.png` | 48x48 | 12,12 | charcoal-to-deep-purple vertical sheen (alpha 210), dark outer frame, purple mid frame, pale inner highlight, bright top-left / bottom-right corner ornaments, corner studs |
| `gui/attachments/header.png` | 24x24 | 6,6 | deep purple gradient, pale top highlight, dark bottom shadow, inset divider line |
| `gui/attachments/sidebar.png` (new) | 24x24 | 6,6 | darker connector column with a purple right-hand edge |
| `gui/attachments/row_normal.png` | 24x16 | 6,4 | translucent charcoal, faint left accent, 1px top sheen |
| `gui/attachments/row_hover.png` | 24x16 | 6,4 | purple-tinted translucent, brighter frame and left bar |
| `gui/attachments/row_selected.png` | 24x16 | 6,4 | purple gradient, pale frame, left accent bar, two studs |
| `gui/attachments/chip.png` (new) | 24x16 | 6,4 | idle preset chip |
| `gui/attachments/chip_selected.png` (new) | 24x16 | 6,4 | selected preset chip |
| `gui/attachments/accent.png` | 8x8 | stretched | transparent-to-purple gradient stripe |
| `gui/attachments/icons/{scope,grip,muzzle,stock,accessory,preset,empty}.png` | 16x16 | - | redrawn with 2px strokes, highlights and rounded plates |
| `item/attachment.png` | 32x32 | - | scope silhouette with lens highlight, used by the attachment item model |

All sixteen are 32-bit RGBA: the centre alpha stays between ~90 and ~235 so the world and the first-person weapon still read
through the panels, while the frames stay crisp. The set is original, procedurally drawn for this mod - no external assets and
no third-party artwork.

### 15.5 Screen changes

The slot column now draws `sidebar.png`, the preset chips draw `chip.png` / `chip_selected.png`, and the panel, header,
footer, rows, icons and accent stripe keep their previous roles. The nine-slice renderer, the layout, the model, the preset
logic, the nested navigation, the keybindings and every attachment rule are unchanged.

### 15.6 Tests

`AttachmentGuiAssetTest` was extended from 6 to 9 cases and re-aimed at the two defects:

* every declared texture is shipped and decodes (now including `sidebar`, `chip`, `chip_selected`);
* dimensions match the nine-slice assumptions (48 panel, 24 header/sidebar, 24x16 rows and chips, 16 icons, 32 item icon);
* **every texture is addressed by its full resource path** - starts with `textures/`, ends with `.png`, no doubled separators,
  and the named resource really exists on the classpath (this is the regression guard for the checkerboard);
* the nine patches tile the destination exactly once, stay inside it, and no source band reads past the texture;
* the four corners keep their authored size and sample the authored corner;
* the edges stretch their own stripe and the centre stretches both ways;
* a destination smaller than its borders degrades instead of producing a negative patch;
* the icon fallback and the HUD rule are unchanged.

### 15.7 Results

* Attachment package: **147 tests, 0 failures**.
* Full suite: 1873 tests, 26 failures - the identical pre-existing set, no new failure.
* `:fabric:jar`, `:neoforge:jar` and `buildUniversalJar` succeed.
* The built JAR was inspected directly: 16 attachment GUI PNGs plus `textures/item/attachment.png`, all valid RGBA (source -
  directory checks are not what this conclusion rests on).

### 15.8 Visual verification

**Not performed.** There is no display or game instance in this environment, so the corrected GUI has not been seen rendering.
What is verified is the lookup key, the packaged resources, the pixel data (dimensions, mode and alpha ranges read back out of
the built JAR) and the slicing geometry.

## 16. Refinement: third-person crosshair, tag groups, discovery, GUI polish and UI sounds

### 16.1 Third-person crosshair

**Root cause.** ARG's custom crosshair was drawn by `DynamicCrosshairRenderer` from `Hud#extractCrosshair` with no camera check:
it declined for the debug screen, the aiming/inspection rule and a missing weapon, but not for the camera mode, so it stayed on
screen in both third-person views.

**Fix.** A pure rule, `CrosshairVisibility.allowsCustomCrosshair(firstPersonCamera, attachmentScreenOpen)`, consulted first in
`render(...)`. Third-person rear and front are both "not the first-person camera", so no per-mode list is needed, and the
attachment screen is excluded by the same call. Vanilla's crosshair, `WeaponCrosshair` and the player's settings are untouched.
**Tests:** `CrosshairVisibilityTest` (3 cases).

### 16.2 Multiple tag groups

**Already supported - no implementation change.** Both sides already parse a list
(`attachment_tag_groups`, `supported_attachment_tag_groups`), and `AttachmentCompatibilityPolicy#allowsExplicitly` answers
"named directly **or** shares any one group" through `AttachmentGroups.intersects`. What was missing was proof, so
`AttachmentGroupCompatibilityTest` (10 cases) now pins: one group on each side, an attachment with three groups matched through
the second, a weapon supporting three, any-shared-group acceptance, no-shared-group refusal, direct-id acceptance, a matching
group **not** overriding the connector rule, the weapon-connector check, and the authority's tree-untouched refusal.

### 16.3 Attachment discovery in the GUI

**Root cause - content, not inventory.** The candidate list was already built from the loaded definitions
(`AttachmentScreenModel.candidatesFor` iterates `AttachmentRegistry.all()`; the model has no `ItemStack` parameter anywhere).
The list was empty because the shipped definition names its resources with the weapon-style `"display"` key, which the parser
ignored: the model fell back to `models/attachments/scopes/dmr_default_scope.json`, which did not exist, so the definition
exposed no `ac_scope` connector and the authority refused it for every slot - silently.

**Fix.** (a) the parser accepts `display` / `attachment_display`; (b) `AttachmentDefinitionLoader` resolves `display` through
`display/<path>.json` and takes that document's `model` and `texture` (an explicit `attachment_model` / `attachment_texture`
still wins), exactly like a weapon's display document; (c) `AttachmentScreenModel.rejectionReason(...)` plus the screen now name
the first refusal in the list panel, so a definition that cannot resolve never disappears without a word.

**Is an inventory required? No.** Nothing in the path reads items or stacks. **Tests:** `AttachmentDiscoveryTest` (6 cases) -
the shipped scope is offered on `scope` with an empty tree, it is not offered on `stock`/`muzzle`/`grip`, discovery works with
only a registry and a connector slot, a selective host hides it, the definition carries the category and group the filtering
uses, and the display document really provides the model the connector gate needs.

### 16.4 GUI polish

Borders were thinned to hairlines: panel caps `12 -> 8`, header `6 -> 4`, rows `6x4 -> 4x3`, and the artwork was redrawn with a
single 1px purple frame, a barely-there inner light and a soft top highlight instead of the previous dark outer ring plus bright
inner ring. Rows lost their heavy outlines and studs; the selected row keeps a pale frame and a 1px left accent bar. The
information panel now has a hierarchy - name (white) with the status word on the right, then the category in purple, then the
magnification, then the description - instead of a run-on line. Dimensions and paths are unchanged, so the identifiers, the
nine-slice renderer and the layout are the same; `AttachmentGuiAssetTest` grew to 10 cases, now deriving its nine-slice
expectations from `AttachmentGuiAssets` and the real PNG size, and asserting the borders stay thin.

### 16.5 Interface sounds

Six original placeholder cues, generated for this mod with ffmpeg (real Ogg Vorbis, verified by the `OggS` magic in the test):

| Cue id | File | Length |
| --- | --- | --- |
| `ui.attachment_hover` | `sounds/ui/attachment_hover.ogg` | 40 ms |
| `ui.attachment_select` | `sounds/ui/attachment_select.ogg` | 80 ms |
| `ui.attachment_apply` | `sounds/ui/attachment_apply.ogg` | 145 ms |
| `ui.attachment_remove` | `sounds/ui/attachment_remove.ogg` | 125 ms |
| `ui.attachment_back` | `sounds/ui/attachment_back.ogg` | 60 ms |
| `ui.attachment_preset` | `sounds/ui/attachment_preset.ogg` | 170 ms |

`AttachmentUiSoundCues` (pure) owns the ids, the action mapping and the `HoverGate`; `AttachmentUiSounds` (client) resolves the
registered `SoundEvent` and plays it through `SimpleSoundInstance.forUI`. Playback rules: the hover tick fires only when the
pointer enters a different element (slot row, candidate row or preset chip), selection/navigation/confirmation sounds fire from
the action itself, and the apply/remove/preset confirmations fire from the *server's answer* - once per answered request, and not
at all for a refusal. Opening or closing the screen clears the gate, so nothing is replayed after it closed. **Tests:**
`AttachmentUiSoundCueTest` (6 cases) - the six ids and their mapping, every file present and a real Ogg stream, `sounds.json`
declaring each one in this mod's namespace with the matching path, and the hover gate's edge behaviour including `clear()`.

### 16.6 Verification

* Attachment package: **173 tests, 0 failures** (147 before this phase).
* Full suite: 1899 tests, 26 failures - the identical pre-existing set, no new failure.
* `:fabric:build`, `:neoforge:build` and `buildUniversalJar` succeed; the JAR was inspected directly: 6 UI Ogg files, 16 GUI
  PNGs, the scope model/texture and the `display/attachments/scopes/dmr_default_scope.json` document.
* **Not verified in game**: the crosshair in third person, the refined GUI at various scales, and the sounds themselves have not
  been heard or seen - no display or audio device is available in this environment.

## 17. Connector verification and GUI model previews

### 17.1 The "no connector for that slot" message was correct

**Root cause: the message, not the connector.** The report came from the diagnostic added in the previous phase, displayed
while the **Stock** connector was selected. The chain is intact end to end: the definition parses, its `display` document is
resolved (`display/attachments/scopes/dmr_default_scope.json`), that document names
`attachments/scopes/sassy_dmr_scope`, the geometry parses, `ac_scope` is discovered, the weapon's `am_scope` is discovered, and
the alignment matrix maps one onto the other. A scope is a `scope`-category optic whose model exposes `ac_scope`: mounting it on
the stock connector is exactly what the authority must refuse. No validation was weakened.

What *was* wrong is that the sentence named neither the connector nor the reason, so a correct refusal read like a broken
attachment. `AttachmentScreenModel.rejectionReason(...)` now produces, for Stock:

```text
Stock . arg_pack:dmr_default_scope - its model exposes no connector for the Stock slot . it fits Scope
```

and nothing at all for Scope. The verdict itself (`ATTACHMENT_CONNECTOR_MISSING`) is untouched, and the same rule is enforced
server-side.

**Runtime check performed:** the installed run pack (`fabric/runs/client/arg_weaponry/arg_default_pack`) was inspected directly:
the definition file is present, the display document resolves to `sassy_dmr_scope`, and that model contains `ac_scope`. No stale
pack is involved this time.

**Regression tests** (`AttachmentConnectorPairingTest`, 6 cases) read the real shipped files: `am_scope` discovered on the DMR
with `Origin.MOUNT`; `ac_scope` discovered on the optic with `Origin.CONNECTOR` and reported by `AttachmentConnectors.slots`;
the two frames coinciding under the alignment matrix with unit scale; the optic offered on Scope and refused on Stock; the Stock
refusal naming the connector and the slot it fits; and Scope needing no explanation.

### 17.2 Display-document resources

Already introduced in the previous phase and re-verified here: `model` and `texture` resolve through the display document, an
explicit `attachment_model` / `attachment_texture` still wins, and the document's **`slot`** now becomes the attachment's icon
(`AttachmentDefinition.icon()`, the same field `attachment_icon` writes). The shipped `slot` id has no texture in the pack yet, so
the list falls back to the category icon - through `AttachmentListIcons` (pure decision) and `AttachmentIconCache` (one resource
manager probe per id, cleared on reload).

### 17.3 GUI model preview

The selected candidate's model is drawn in a 46x46 square on the right of the information panel, as a picture-in-picture scene
registered beside the display editor's own renderer. `AttachmentPreviewLayout` (pure) measures the model's real bounds from its
vertices, centres them, scales them to 74% of the square and applies a fixed 32 deg yaw / 14 deg pitch;
`AttachmentPreviewRenderer` submits the geometry with `BedrockCubeRenderer` / `PolyMeshRenderer` and the attachment render type at
full brightness. The preview state carries only the attachment's model, texture and framing - no player, no held stack, no
attachment tree - so it cannot disturb the weapon renderer or an installed attachment's world transform, and two candidates
cannot show each other's model. A missing model or texture prints "no preview" instead of drawing anything.

`display_views` are deliberately **not** applied: they describe Minecraft item contexts (held, dropped, shelved), and the panel
preview uses its own framing. Documented in the content guide.

**Tests** (`AttachmentPreviewTest`, 7 cases): the optic is measured from its real geometry; the framing fits the model into the
square, centres it and uses the documented orbit; an empty model is not drawable and never divides by zero; the square stays
inside the panel with its margin; the row icon uses the authored slot texture when present and the category icon when not; an
attachment without an icon always falls back; and the preview's resources are the definition's own, proving the isolation.

### 17.4 Verification

* Attachment package: **186 tests, 0 failures** (173 before this phase).
* Full suite: 1912 tests, 26 failures - the identical pre-existing set; one attachment assertion that pinned old scope numbers
  was made relationship-based because the shipped optic was enlarged (its reticle plane now sits 0.5 units in front of the ADS
  anchor instead of 0.34 behind).
* `:fabric:build`, `:neoforge:build` and `buildUniversalJar` succeed; the JAR contains the three preview classes and the icon
  helpers.
* **Not verified in game**: the 3D preview has not been seen rendering, and the Stock sentence has not been read on screen. No
  display is available here.

## 18. Fix: connectors could not be selected in the screen

### 18.1 Root cause

One wrong constant in one guard:

```java
// before
if (event.button() != 0 || layout == null) {
    return super.mouseClicked(event, doubleClick);   // every primary click ended up here
}
```

In this Minecraft version `InputConstants.MOUSE_BUTTON_LEFT` is **1** (middle 2, right 3; only GLFW is zero based), and
`MouseButtonEvent#button()` returns exactly that value. A primary click therefore had `button() == 1`, the guard was always
true, and the handler forwarded every click to the parent - the slot rows were never hit-tested. The screen kept whatever
`preferredSlot()` had chosen at open time (Stock, because nothing was installed), which is exactly the reported behaviour:
Scope, Grip and Muzzle listed but unselectable, and the information panel stuck on Stock's rejection.

Nothing in the connector system, the definitions, the model resolution or the networking was involved; the refusal text on
screen was itself correct.

### 18.2 The failing input path

```text
MouseHandler -> Screen.mouseClicked(MouseButtonEvent, boolean)
  -> AttachmentScreen.mouseClicked
       button() == 1  ->  guard `!= 0` true  ->  super.mouseClicked  ->  nothing selected
```

### 18.3 Fix

* `AttachmentMouseInput` (pure) names the buttons and documents the one-based convention; the guard is now
  `!AttachmentMouseInput.isPrimary(event.button())`.
* The row hit test moved into `AttachmentRowHitTest` (pure): panel rectangle, header offset, row height and scroll in, absolute
  index out - the same arithmetic both lists use, now asserted directly instead of being buried in the screen.
* Arrow Up/Down walk the connector list through the **same** `selectSlot(...)` the mouse calls, so the two input paths cannot
  disagree; `selectSlot` also logs one line per change (`Attachment screen selected '<path>' (N candidate(s))`).
* Selection still lives in one field, is only reset when the selected path disappears from the model, and `rebuild()` keeps it
  otherwise - no second selection system, no change to networking or the authority.

### 18.4 Runtime verification (one authorised launch)

The Fabric development client was launched once (quick-play into the existing world, screen injection through XTEST), the DMR
was given into the first hotbar slot, the attachment screen opened with `G`, and the connector list was walked with the arrow
keys. Log evidence from that run:

```text
[ARG] Attachment definitions: 1 parsed, 1 rejected; 1 registered, 5 categor(ies), 1 group(s)
[ARG] Registered 1 attachment item(s) for 1 definition(s)
[ARG] Attachment item 'arg_pack:dmr_default_scope' uses the shared item model 'arg_weaponry:attachment'
[ARG] Attachment screen selected 'scope' (1 candidate(s))
[ARG] Attachment screen selected 'grip' (0 candidate(s))
```

The rejected definition in that first line belongs to the stale pack copy `arg_default_pack.stale-20261203-214057` that is still
present in the run directory; the live pack parsed and registered normally. The two `selected` lines prove, in the real client,
that Scope is selectable, that selecting it offers one candidate (the optic), that the candidate list is rebuilt per connector,
and that the selection changes with input. The scope's slot pose clip is not authored yet, which the log also notes.

### 18.5 Tests

`AttachmentGuiSelectionTest` (7 cases): the primary button is 1 and 0/2/3 are refused (the regression itself), a click inside the
rows resolves to the row under it, the header and the panel edges are not rows, scrolling shifts the index into the whole list,
degenerate geometry never throws, all four connectors have a row (so a selection can survive `rebuild()`), and switching the
selection changes the candidate list while `preferredSlot()` prefers the occupied connector.

Attachment package: **193 tests, 0 failures** (186 before). Full suite: 1919 tests, 26 failures - the identical pre-existing set.
`:fabric:build`, `:neoforge:build` and `buildUniversalJar` all succeed.

## 19. Fix: installed attachment aligned by its full connector frame

### Symptom

The installed optic was drawn in the wrong place on the weapon even though selection, installation and removal worked.

### Root cause

Two independent errors, both in the placement matrix:

1. **The host frame was never applied.** `BoneTransformPolicy` draws every bone as `T(pivot) · R · T(-pivot)` around its
   **absolute** model-space pivot, and the geometry is authored in absolute model space, so those translations cancel: the
   `PoseStack` at `am_scope` was the same matrix as at the weapon root. The hook assumed the stack already sat in the mount's
   frame, so the attachment was only shifted by `-connector_pivot` and landed near the model origin - inside the weapon body.
2. **The attachment half was the inverse of the wrong rotation.** It built `R⁻¹ · T(-p)`, the inverse of a rotation about the
   origin, instead of `T(p) · R⁻¹ · T(-p)`, the inverse of a rotation about the connector pivot. Unrotated content hid this;
   a rotated connector, or one under a rotated parent, would have been rotated about the origin as well as misplaced.

### Corrected calculation

```text
M = F_mount * inverse(F_connector)
  = T(p_mount) * [ T(-p_connector) * prod_chain(T(p_i) * R_i^-1 * T(-p_i)) ]
```

* `ConnectorTransform.mountPlacement(weapon, boneName)` - the weapon half, a translation to the mount pivot resolved through
  every ancestor. Applied once, by `AttachmentRenderer.submitAtBone`.
* `ConnectorTransform.attachmentPlacement(model, connector)` - the attachment half, connector to the origin first, then the
  chain's rotations undone about their own pivots (`R_i^-1` negates the angles and visits X, Y, Z).
* The pose stack is not a frame in this renderer, so the mount translation is added exactly once: the `assertNotEquals`
  test pins that applying it twice moves the attachment a whole pivot away.

### Files

`ConnectorTransform.java` (both halves and the corrected order), `AttachmentRenderer.java` (`submitAtBone` takes the host
model, pushes the mount, nested attachments recurse through the same entry point, `submitBone` carries the model),
`WeaponRenderer.java` (`Materials` carries the `WeaponModel`, both call sites pass it), and javadoc repairs in
`AttachmentGuiTextures`, `AttachmentPreviewLayout`, `BulletTrailConfig`, `ImpactEffectSet`, `ImpactResolution`,
`EnvironmentalParticleRegistry`, `EnvironmentalEffects` (the `build` task runs javadoc).

### Tests

`AttachmentAlignmentTest` (6 cases): shipped optic lands exactly on the shipped mount; the mount translation is what the pose
stack does not carry (the shipped mount is 8.47 units above the origin, so omitting it is visible); a connector rotated 90°
aligns by orientation; a connector under a rotated parent still aligns; all four shipped `am_*` mounts resolve to their own
frame; applying the mount twice is not the same as applying it once. Attachment package: **199 tests, 0 failures**
(193 before). Full suite: **1925 tests, 26 failures** - the identical pre-existing set.
`:fabric:build` and `:neoforge:build` succeed.

### In-game check (one Fabric development client launch)

Third person, M100 DMR with the scope installed: the optic sits on the rail over the receiver, inline with the barrel, with its
ring blocks on the rail - it is no longer inside the weapon body. Measured headlessly, the attachment's drawn geometry moves
from `y ≈ 0.2` (the weapon spans `y -1.35..14.66`) to `y 8.37..12.81` with the mount at `y 8.47`, spanning `z -7.1..12.7` over a
receiver whose rail is at `z 4.56`.

Caveat, stated plainly: the session is Wayland, so the launched window accepted no injected input and no screenshot tool reached
it through X11. The observed scene came from a desktop screenshot (KWin) of the running client, and the scope's texture upload
line in the client log (`Uploaded weapon texture 'arg_pack:attachments/scopes/sassy_dmr_scope'`) confirms the attachment was the
geometry on screen. First-person ADS was therefore not re-inspected in this run; `ScopeAttachmentRenderingTest` and the
untouched overlay/parallax/anchor paths cover it headlessly.

## 17. Reflex Sight: discovery, removal ghosts, the optic aiming anchor and the generic overlay

### 17.1 Why the Reflex Sight was not in the list (content, not registration)

The client log already answered the "is it an item?" half:

```
[ARG] Registered 2 attachment item(s) for 2 definition(s)
[ARG] Attachment item 'arg_pack:reflex_sight' uses the shared item model 'arg_weaponry:attachment'
```

Both shipped definitions already had real item ids. The list was empty because the definition's `display` document named
`arg_pack:attachments/scopes/reflex_sight` while the model and the display document lived under `attachments/sights/`, so
the model never resolved, the definition exposed no `ac_scope` connector and the authority refused it on every slot. The
same run also showed the two feature errors (`zooming_levels: [0.2]` is below the magnification minimum of `1.0`; the
declared feature was `scope_view` while its properties were the `reticle` ones).

**Fix.** The Reflex Sight's model, display document and definition now all live under `attachments/scopes/`, its display
document names that path, its magnification level is `1.0` (a 1x sight declares no magnification in this schema) and its
overlay is the `reticle` feature with `overlay_bone: reticle`. Nothing about the loader, the registry or the screen needed
a special case; `ShippedAttachmentRegistrationTest` now asserts, for **every** shipped definition, that its item id is
registerable in its own namespace, that its display document resolves a model, and that the model exposes a connector -
which is exactly the pair of conditions that make it appear on a slot.

The item pass itself is unchanged in architecture: content is discovered during initialisation and the item registry is
written at each loader's registration point, so runtime JSON never races the registry lifecycle. It now logs one line per
registered item so that question is answered by the log.

### 17.2 Why a removed optic kept rendering

`AttachmentRenderer.submitAttachment` draws an installation, and when there is none it falls back to
`AttachmentPreview.ghostFor(key, path)`. The preview ghost was only cleared when the screen closed, when the weapon changed
or when the world unloaded - not when the server accepted a change. So the exact reported sequence (preview an optic with
`F`, install it with `E`, remove it with `R`) left the ghost active, and the renderer drew it because the real installation
was gone. The tree was already correct: the server's debug log recorded `removed the attachment at 'scope'`.

**Fix.** One client-side rule, in `AttachmentScreen#handleServerAnswer`: when an accepted answer arrives, the ghost is
cleared, the cached aiming anchor of the previous optic is dropped and the stack's cycled magnification level is forgotten.
`removeSelected`/`applySelected` also clear the ghost with the request, so the removal is visible immediately.
`AttachmentService#remove` now validates the slot path and the installed id on the server before writing, removes only that
subtree, and logs what was cleared and whether the definition still loads (a stale install from a removed pack must stay
removable). Persistence is unchanged: the tree is the persistent, network-synchronized `arg_weaponry:attachment_state`
component, so the result survives weapon switching, inventory moves and a save/reload.


### 17.3 Dynamic aiming anchor (`scope_view`)

`AttachmentViewAnchors` resolves the aiming placement in this order:

1. every installed attachment, in tree order (weapon-level first, then nested), whose **model** declares `scope_view`;
2. the first such attachment supplies the anchor - its bone is composed through the host connector chain, the mount
   pivot, the attachment's inverse connector frame and its own ancestors, and turned into `S * mirror * R^-1 * T(-q)`, the
   identical formula `ViewBoneTransform` uses for weapon anchors;
3. no such attachment: the weapon's `aiming_view`, exactly as before.

`FirstPersonWeaponPass.aimingPlacement` uses that placement for the ADS blend, so the iron-sight transform is never applied
while an optic's view is active, and `WeaponAiming` now accepts aiming when either the weapon's `aiming_view` or an
installed `scope_view` exists. The result is cached per weapon and installed tree (resolving an attachment model checks the
file on disk) and dropped on a content reload and on an accepted install/removal. Magnification is untouched: it is still
the `Aiming` feature, so alignment and zoom stay separate systems.

### 17.4 Generic bone overlay renderer

The scope overlay was one class with an attachment-shaped API. It is now:

* `BoneOverlayFeature` - the shared contract (`overlayTexture`, `overlayBone`, `parallax`, `overlaySize`), implemented by
  the existing `scope_view` feature and the new `reticle` feature;
* `AttachmentDefinition#overlays()` - every declared overlay, in declaration order, so the renderer never asks which
  `feature_type` produced one;
* `BoneOverlayQuad` (was `ScopeOverlayQuad`) - the bone-space quad maths, unchanged in behaviour;
* `BoneOverlayRenderer` (was `ScopeOverlayRenderer`) - the single renderer: look up the bone, take its transform, submit a
  textured quad through the frame's submit collector with a translucency pipeline, full-bright light and the same bounded,
  smoothed parallax. It knows nothing about attachments, scopes or reticles, so a weapon model or a future model feature
  can call it with any bone name. Missing bone or missing texture: no draw plus one diagnostic.

`AttachmentRenderer` builds the overlay list once per attachment per frame and submits each overlay at the bone whose name
matches it; two overlays on different bones (or two on the same bone) both draw.

### 17.5 Tests and builds

* New: `ReticleOverlayFeatureTest` (7 cases - documented shape, arbitrary bone, default bone, missing texture, unknown
  property, size clamp, category-free definition wiring), `AttachmentViewAnchorsTest` (5 cases - no optic, the Reflex
  Sight supplies the anchor and the camera lands exactly on its authored point, an optic without the bone falls back, a
  bone-less optic does not hide one that has the bone, removal removes the anchor), `ShippedAttachmentRegistrationTest`
  (3 cases - every shipped definition is registerable and GUI-resolvable, the Reflex Sight's declared overlay resolves to
  a real bone and a real texture, the Reflex Sight loads without a warning).
* Extended: `BoneOverlayQuadTest` (renamed, same cases), `AttachmentAuthorityTest` (removing one optic leaves other
  installations intact), `ScopeZoomStoreTest` (forgetting one stack), `AttachmentDefinitionParserTest` (its "unknown
  feature" fixture used `Reticle`, which is now known - it uses `Handling`).
* Attachment package: **216 tests, 0 failures** (the two shipped-content failures are gone).
  Full suite: **1942 tests, 26 failures** - the identical pre-existing set, none in the attachment or item packages.
  `:fabric:jar`, `:neoforge:jar` and `buildUniversalJar` succeed.
* **Not** verified in game: there is no display or game instance in this environment. The reticle's on-screen size follows
  the reference cube (0.4375 units for the shipped `reticle` bone) unless the creator adds `overlay_size`; that and the
  overlay's visual orientation should be checked in a client run.


## 18. In-game round: the drawn stack, the exclusive connector, and the feature spellings

### 18.1 Why an installed optic was not drawn (the drawn stack was a snapshot)

The first-person pass does not read the player's hand. It draws `FirstPersonVisualWeapons.renderStack(hand)`, which is
`VisualWeapons.stackFor(hand)`, and that answered:

```java
VisualWeapon weapon = active(hand);
if (weapon != null) {
    return weapon.stack();      // the snapshot taken at adoption; "Never mutated."
}
```

A `VisualWeapon` is adopted once (on equip / at a handoff boundary) and, for the main hand, deliberately kept alive
(`stillHeld` returns true) so an outgoing weapon can finish its holster after the slot has already changed. Its `stack` is
a copy from that moment. Every per-stack data component - the attachment tree, the ammunition count, the fire mode -
changes later on the live stack and never reaches the snapshot.

Consequences: the renderer saw the tree the weapon had when it was drawn (empty), so `AttachmentRenderer.submitAttachment`
returned before it resolved any model; the customization screen read `player.getMainHandItem()` (live) and therefore
correctly showed "INSTALLED"; the `scope_view` anchor and the reticle were missing for the same reason, while the
magnification (read from the live stack by `WeaponAiming`) did apply. That is exactly the reported split: the GUI says
installed, the weapon shows nothing.

**Fix.** `stackFor` now returns the **live** stack while the hand still holds the weapon the visual weapon represents, and
the adoption snapshot only for an outgoing weapon (`VisualWeapons.tracksLiveStack`, a pure predicate). The handoff is
untouched: during a holster the identity no longer matches, so the outgoing weapon keeps its own stack, attachments
included.

### 18.2 Why two same-category optics could coexist (the host's own mount was offered)

Two scopes cannot share one path - `SLOT_OCCUPIED` already refused that. They were installed at **different paths**, and
the server log proves it:

```
installed 'arg_pack:reflex_sight'      at 'scope'
installed 'arg_pack:dmr_default_scope' at 'scope/scope'
```

`AttachmentHosts.resolve` described an installed attachment as a host by returning *every* connector its model declares.
The Reflex Sight's `ac_scope` is the connector that mounts it on the weapon, so the resolver offered "the optic's own
mount" as a slot to nest another optic into. Nothing looked at the category; the duplicate existed because one connector
was treated as both a mount and a free rail.

**Fix - two layers, one rule:** a host's own mating connector cannot carry another attachment.

* `AttachmentAuthority.check` refuses a nested install whose slot name equals its host install's slot, with the new
  verdict `MOUNT_CONNECTOR_OCCUPIED`. It is a path/tree rule, so it also covers preset replays and any caller that resolves
  slots differently (a modified client included: the server never consults the client's list).
* `AttachmentHosts.resolve` withdraws that connector from the host it describes (`AttachmentHost.withoutSlot`), so the
  screen does not even offer the row. Which connector is occupied depends on the install path, so the cached host keeps
  every connector and the withdrawal happens per resolution.

The rule is the **slot name**, never the category: a host that wants to carry a nested attachment declares a second
connector (`ac_scope_accessory`), and that one stays available. Custom categories therefore keep working, and two rails
on one weapon stay possible by declaring two names.

`AttachmentTreeRepair` is the migration for saves written before the rule: it drops a nested install that targets its
host's mating connector (and an orphaned nested install), logs what it removed, and writes the cleaned tree. It runs from
the weapon's server-side inventory tick and touches nothing else - an install whose definition merely stopped loading is
still kept.

### 18.3 Why the magnification feature was inactive (a feature-type spelling)

The shipped Reflex Sight declared `"feature_type": "scope_zooming"`. An unknown type is reported and skipped by design, so
the `Aiming` feature never existed for it. `scope_zooming` is now an accepted **spelling** of `Aiming` (one alias map in
`AttachmentFeatures`, no second parser): the object shape, the validation and the feature it produces are the same. The
content was left as the author wrote it.



### 18.4 Tests

* `DrawnWeaponStackTest` (2 cases): the held weapon draws the live stack; an outgoing weapon, another slot, or no weapon
  keeps the snapshot - the regression guard for 18.1.
* `ExclusiveAttachmentSlotTest` (10 cases): one attachment per slot; a second in the same slot refused; the host's own
  mount refused with `MOUNT_CONNECTOR_OCCUPIED` even when the caller passes an unfiltered slot list; a dedicated
  accessory connector still accepted; the same category on a different connector accepted (identity, not category);
  removal frees the slot; an independent slot stays usable; a custom category gets the same rule; `AttachmentHost`
  withdrawal keeps the other connectors; and the resolved host of the shipped Reflex Sight offers no second mount.
* `AttachmentTreeRepairTest` (4 cases): the duplicate from an old save is dropped with its reason; a legitimate nested
  attachment and an ordinary configuration are untouched; an orphan is dropped.
* `InstalledAttachmentPipelineTest` (4 cases): an installed id resolves to a definition, pack, model, `ac_scope` connector
  and shipped atlas; the mount lands the mating connector exactly on `am_scope` and puts the optic's body above the rail
  (x within ±2, y 8.5..11.2, z 2.2..6.4 model units); the installed tree supplies the features and removal deactivates
  them; the installed model resolves with no preview state at all.
* Attachment package: **234 tests, 0 failures**. Full suite: **1962 tests, 26 failures** - the identical pre-existing,
  unrelated set (weapon display/HUD/animations/translations); none in the attachment, item or animation packages.
  `:fabric:jar`, `:neoforge:jar` and `buildUniversalJar` succeed, and the jars carry
  `assets/arg_pack/textures/gui/reticle_overlay.png` (64x64 RGBA, transparent background, red dot plus crosshair ticks).
* **Not** verified in game from this environment: the fix is proven by code, by the previous session's log and by
  headless assertions, not by a rendered frame.

## 19. Scope rendering: see-through optics, exact magnification, optical parallax, and optional renderers

Goal of this round: a player aims through an installed optic, sees the ordinary world through its transparent lens, cycles
magnification, sees the configured mask and reticle, and gets optical parallax - **without a second world camera**. PiP is
not implemented, not as an option and not as a fallback.

### 19.1 Architecture

Five small pieces, each with one job, none of them a renderer of the world:

| Piece | Where | Job |
| --- | --- | --- |
| `AimZoom` (+ `WeaponAiming.fovFor`) | `weapon/aiming`, `client/aiming` | the magnification convention, the tangent relation, the eased transition, the reload multiplier |
| `CameraFovMixin` | `mixin/client` | replaces `Camera#calculateFov`'s result with the magnified one; `calculateHudFov` untouched |
| `OverlayReferenceBones` | `attachment/client/render` | which bones are plates (transform + extent) rather than geometry to submit |
| `ScopeRenderer` | `attachment/client/scope` | scope policy: which overlay is the lens mask and how strongly it draws |
| `ScopeParallax` + `ScopeParallaxController` | `attachment/client/scope` | the optical displacement of an overlay, its bounds, its smoothing and its per-overlay state |
| `BoneOverlayRenderer` / `BoneOverlayQuad` | `client/render` | generic bone-space textured quad: size, plane, uvs, alpha, parallax hook |

`AttachmentRenderer` stays a walk, not a scope feature: it resolves the definition's overlays, skips the geometry of the
bones those overlays stand on, asks `ScopeRenderer` for each overlay's alpha and hands the quad to `BoneOverlayRenderer`.
Nothing in it mentions a scope, a bone name or `dmr_default_scope`.

### 19.2 How the non-PiP scope works (three pieces, one world pass)

1. **The world, once.** The main camera renders the world with the magnification in its field of view. There is no second
   camera, no scope framebuffer, no second scene pass, no per-frame render target and no GPU resource creation.
2. **The hole.** Every bone an overlay feature names is a *reference plate*. `AttachmentRenderer.submitBone` still applies
   its transform and still walks its children and nested connectors, but does not submit its meshes. The lens is therefore a
   hole in the optic through which the already-rendered world is visible.
3. **The glass.** The `scope_view` mask and the `reticle` are one translucent quad each, in the plate's frame, at the
   plate's own extent, through the vanilla translucent entity render type. They composite over the world; the transparent
   part of the artwork stays transparent.

The weapon is drawn with the hand field of view (`calculateHudFov`), the world with the magnified camera field of view.
That is what makes the optic readable at high magnification: the optic keeps its authored size while the world behind it is
magnified. It is an optical see-through, not an image restricted to the lens - documented as such in `CONTENT_GUIDE.md`
§5.6 and in the acceptance criteria of this round.

### 19.3 Camera magnification

`AimZoom.magnifiedFov(baseFov, m) = 2 * atan(tan(baseFov / 2) / m)`, in degrees, which is the relation the projection
actually needs: `m` divides the *tangent* of the half angle. The previous implementation divided the angle itself, which
over-magnifies at high factors (an 8x optic looked stronger than 8x) and is why this was replaced rather than extended.

`AimZoom.interpolateMagnification(m, progress) = m^progress` makes the aim transition uniform in apparent size while being
exact at both ends (`1` at hip fire, `m` at full aim). `WeaponAiming.fovFor(vanillaFov, partialTick)` composes:
eased zoom progress (the weapon's own zoom curve) -> interpolated factor -> `magnifiedFov` -> the existing reload-zoom
multiplier. `1x` returns the game's own field of view, so hip fire, a refused aim and a weapon without an optic are
untouched. The player's FOV setting is never written.

Zoom selection: `ScopeZoomStore.StackKey` now carries the installed optic's id next to the slot and the weapon id, so
fitting a different optic starts at that optic's first level instead of inheriting the previous one's index. The store is
still clamped per optic and still forgotten on an accepted install/removal.

### 19.4 Lens overlay

`scope_view` keeps its authored meaning - a texture on `overlay_bone` - with two behavioural additions:

* **the plate is not drawn** (`OverlayReferenceBones`), so the lens is see-through, while the plate's transform and extent
  keep driving the quad (nothing is discarded: `BoneOverlayQuad.rectInto` reads the same mesh positions as before);
* **the mask follows the aim** (`ScopeRenderer.alphaFor`): a vignette authored for the eye behind the lens fades in with
  the eased aim progress and is not submitted at the hip, where it would hang as a dark plate on the optic. A `reticle`
  overlay is *not* a mask and is drawn at full strength whatever the aim state.

The alpha is a vertex colour, not a render-state change, so the pipeline stays a vanilla translucent one that any shader
pack already handles.

### 19.5 Reticle and optical parallax

The reticle reuses the generic overlay: `reticle` feature -> any bone -> `BoneOverlayRenderer`. It deactivates with the
installation because the whole overlay list is derived from the installed definition, and it follows the weapon through the
same pose the model is drawn with (placement, aim blend, recoil, sway, attachment mount).

Parallax is the eye's **line of sight meeting the lens plane**. In the first-person pass the camera is the origin looking
down `-Z`; the plate's inverse pose maps that axis into the plate's frame, where the lens is `z = planeZ`:

```
o = M^-1 (0,0,0)        the eye, in plate space
d = M^-1 (0,0,-1)       the line of sight, in plate space
t = (planeZ - o.z) / d.z
hit = o + d t           where the eye axis crosses the lens
offset = hit.xy - lensCentre.xy
```

The quad is centred on `hit`, clamped to 92% of the lens' half extent and to 0.6 model units, faded by the eased aim
progress, and smoothed (35% per frame, snapped to zero below 1e-4). A lens plane behind the eye, a plate parallel to the
line of sight, a singular pose or a disabled feature all produce exactly zero - never a random shift. This replaced the old
`eyeX / -eyeZ` ratio approximation, which assumed an axis-aligned plate and used the bone origin rather than the plane.

What the `parallax` flag therefore controls: *whether the overlay is centred on the line of sight or pinned to its bone*. It
never moves the optic itself, never touches the camera and never reads the world.

### 19.6 Performance

* No second camera, no second world pass, no scope framebuffer, no `RenderTarget`/texture created at runtime.
* Per overlay per frame: one 4x4 inversion, two vector transforms, a handful of multiplies, four vertices. All scratch
  objects (inverse, vectors, target/smoothed pair, lens rectangle, quad corners) belong to a per-overlay state and are
  allocated once; the quad is written straight from the rectangle instead of building a `Corner[]`.
* No raycast against the world; the only geometry in the parallax is the plate's plane.
* No model or definition resolution added to the hot path: the definition, pack, model and overlay texture are resolved
  where they already were, once per attachment per frame.
* The camera costs one eased progress, one `pow` and one `atan`/`tan` pair per frame - cheaper than the two matrix
  operations vanilla already performs.
* State cannot survive: `BoneOverlayRenderer.invalidate()` (resource reload) and `ClientWorldCleanup.onWorldUnload()` both
  reset the parallax controller; a feature that loses its parallax drops its state on the next frame.

No frame was measured in this environment (there is no game/display instance here); the cost above is the cost of the code
as written, not a measured FPS claim.

### 19.7 Iris

ARG makes **no Iris-specific rendering call**, and that is the integration. The scope is drawn with vanilla render types and
the vanilla world pass, so a shader pack renders the overlays like any other translucent model surface; there is no custom
core shader for Iris to replace, no pipeline to assign and no dimension/state to wrap (contrast with TaCZ, which assigns
scope pipelines to `IrisProgram` and can disable its mask under a pack - unnecessary here because there is no custom
program).

What remains is diagnostics: `RendererCompatibility` (common, pure) reports presence and, when Iris is present, its shader
state. Presence comes from the loader's own mod list (`FabricLoader#isModLoaded` / `ModList#isLoaded`); the shader state
comes from a per-loader bridge class (`FabricIrisBridge`, `NeoForgeIrisBridge`) that is the only code naming `IrisApi`, and
that is only *registered* when Iris is loaded. A dedicated server never loads the client entry point, and a client without
Iris never resolves the bridge.

### 19.8 Sodium

Referenced by nothing in ARG: Sodium replaces chunk rendering, not the hand pass or the render types the overlays use. It is
declared `compileOnly` (Fabric and NeoForge) so the exact pair validated against Iris 1.11.7 for 26.3 is recorded, and it
remains an opt-in dev-runtime aid behind the existing `-PargRenderers=true` switch. It is never bundled, never declared in
the mod metadata and never required.

### 19.9 Distant Horizons

The DH public API is a `compileOnly` dependency and is used for exactly one thing: the API version reported by the
diagnostic line (`DhApi.getApiMajorVersion/Minor/Patch`, wrapped so a mismatched or mid-initialisation API cannot crash).
**No rendering hook exists, because none is needed:** DH draws its LODs inside the ordinary world pass with the camera
projection, which is the projection ARG magnifies, so LOD terrain is magnified with the rest of the world and nothing about
an aim start/stop has to be signalled. The classic PiP failure mode - a second camera whose matrices DH does not follow -
cannot happen here because there is no second camera. `Iris + DH` is therefore two independent, unmodified pipelines plus a
quad.

The dependency routing is exclusive-content: both loader builds declare `maven.modrinth` to
`https://api.modrinth.com/maven` with `includeGroup('maven.modrinth')`, so no other coordinate can be satisfied from
Modrinth. Versions are pinned in `gradle.properties` by Modrinth version id (`iris_*`, `sodium_*`,
`distanthorizons_api_version`) and were resolved against the project's MC 26.3 metadata.

### 19.10 Files

Created:

* `attachment/client/render/OverlayReferenceBones.java` - which bones are plates (pure).
* `attachment/client/scope/ScopeRenderer.java` - mask vs reticle, aim-driven alpha (pure).
* `attachment/client/scope/ScopeParallaxController.java` - per-overlay parallax state, smoothing, reset.
* `client/compat/RendererCompatibility.java` - optional-renderer findings and the one diagnostic line (pure).
* `fabric/.../compat/FabricIrisBridge.java`, `FabricDistantHorizonsBridge.java`, `FabricRendererCompat.java`.
* `neoforge/.../compat/NeoForgeIrisBridge.java`, `NeoForgeDistantHorizonsBridge.java`, `NeoForgeRendererCompat.java`.
* Tests: `weapon/aiming/ScopeMagnificationTest`, `attachment/ScopeRendererTest`, `attachment/OverlayReferenceBonesTest`,
  `attachment/ScopeParallaxControllerTest`, `attachment/ScopeOverlayGeometryTest`, `client/compat/RendererCompatibilityTest`.
* This section, and `CONTENT_GUIDE.md` §5.1, §5.2, §5.3 and the new §5.6.

Modified:

* `weapon/aiming/AimZoom.java` - `magnifiedFov`, `magnificationFor`, `interpolateMagnification`.
* `client/aiming/WeaponAiming.java` - `fovFor(vanillaFov, partialTick)`, `magnification()`.
* `mixin/client/CameraFovMixin.java` - replaces the naive multiplier with `fovFor`.
* `attachment/client/scope/ScopeParallax.java` - rewritten: line-of-sight/lens-plane intersection, allocation-free, lens
  clamp, aim gating.
* `client/render/BoneOverlayRenderer.java` - alpha, delegation to the parallax controller, no per-frame `Corner[]`.
* `client/render/BoneOverlayQuad.java` - `rectInto` (the shared lens rectangle) and `corners` built from it.
* `attachment/client/render/AttachmentRenderer.java` - plate hiding, per-overlay alpha, `aimProgress` threaded through the
  attachment walk.
* `client/render/WeaponRenderer.java`, `client/render/FirstPersonWeaponPass.java` - the aim progress reaches the attachment
  walk from the first-person pass (third person and static draws pass `0`, so a mask is never drawn outside first person).
* `attachment/client/aiming/AttachmentAimZoom.java` (`aimingInstallFor`), `ScopeZoomSelection.java` (`keyOf` includes the
  optic), `ScopeZoomStore.java` (`StackKey` carries the optic id).
* `client/ClientWorldCleanup.java` - resets the parallax controller on world unload.
* `fabric/.../ArgWeaponryFabricClient.java`, `neoforge/.../NeoForgeClientSetup.java` - register the diagnostics.
* `gradle.properties`, `fabric/build.gradle`, `neoforge/build.gradle` - Modrinth exclusive-content repository, compile-only
  Iris/Sodium/DH API, version pins.

### 19.11 Tests and builds

* New/updated: `ScopeMagnificationTest` (8 cases: 1x/4x/8x against the tangent relation, the inverse, geometric easing,
  monotonic transition, broken inputs, clamping), `ScopeRendererTest` (5), `OverlayReferenceBonesTest` (6),
  `ScopeParallaxTest` (10, rewritten for the new maths: centred, off-axis sign, bounds, small lens, behind the camera,
  world-space pose, disabled/broken input, aim gating, tilted lens, smoothing), `ScopeParallaxControllerTest` (7),
  `ScopeOverlayGeometryTest` (5, against the shipped pack: the 2x2 `scope_overlay` lens, the hidden plate, the reflex
  reticle, removal, the mask's hip/aim alpha), `RendererCompatibilityTest` (8: absent, Iris alone with/without a shader
  pack, Sodium alone, DH alone, Iris + DH, ignores probes for absent mods, a broken probe), plus the zoom-key case in
  `ScopeZoomStoreTest`.
* Builds: `:common:test` -> **2005 tests, 26 failures**, and the 26 are the identical pre-existing, unrelated set (shipped
  content/display/HUD/translations/sway/animation fixtures); none of them is in the attachment, weapon, aiming, animation or
  compat packages - the attachment package alone is **261 tests, 0 failures**. `:fabric:jar`, `:neoforge:jar` and
  `buildUniversalJar` succeed. Each jar carries `assets/arg_pack/textures/gui/reticle_overlay.png` and contains **no**
  `net/irisshaders`, `net/caffeinemc` or `com/seibel` class, so nothing from the optional renderers is bundled.

### 19.12 Remaining manual in-game tests

None of the visual claims below can be checked from this environment (no game/display instance):

1. Fabric and NeoForge client, M100 DMR with the Reflex Sight on `am_scope`: the optic's model is visible, its `reticle`
   plate no longer draws as a solid cube, and the `scope` slot offers no second optic.
2. Aim: the world behind the lens is magnified by the authored factor, the camera uses the optic's `scope_view`, and the
   reticle texture is centred in the lens.
3. `Cycle Scope Zoom` on the DMR scope walks 1x/4x/8x without snapping, and each level is a different, correct view.
4. DMR scope aimed: the mask fades in with the weapon and is absent at the hip; moving the view makes the reticle drift
   inside the lens and it recentres when the aim is released.
5. Remove the optic: model, mask, reticle, parallax and magnification revert; muzzle and stock are untouched; survives a
   weapon switch and a save/reload.
6. Optic on, Iris with a shader pack: the mask and reticle still render (vanilla translucent pipeline); Sodium alone; DH
   alone (LOD terrain visible through the lens and magnified); Iris + DH together.
7. The log line `[ARG] renderer compatibility: ...` reports the installed combination correctly in each of those runs.

### 19.13 Known limitations

* The magnification is applied to the whole frame, not to the lens only. That is the declared see-through trade-off; there
  is no PiP path to fall back on.
* The mask and the reticle are separate quads: an author who puts a reticle *behind* an opaque mask plane will see the mask
  occlude it. Documented rather than special-cased.
* The scope mask is a first-person, aiming element. It is not drawn in third person or in the static/item draws, and not
  while the aim progress is zero.
* Parallax needs the plate's pose to be in view space; a world-space weapon (on the ground, in an item frame) gets none.
* Iris, Sodium and Distant Horizons could not be run in this environment: this machine cannot create Minecraft 26.3's
  OpenGL backend (EGL_BAD_DISPLAY under SDL3/NVIDIA on Wayland) and Iris/Sodium are OpenGL-only, so the dev client runs on
  Vulkan without them. Their integration is compile-verified and code-reviewed, not frame-verified.
* No FPS measurement was taken; §19.6 states the cost the code has, not a measured overhead.

## 20. See-through optics without touching the model: what Point Blank does, and the ARG equivalent

The previous round cut triangles out of the optic's meshes to open the aperture. That is gone: it made the models look
broken, and the geometry a creator authored is not the renderer's to delete. This round produces the same optical effect
from **render state only**, following the mechanism Point Blank actually uses.

### 20.1 What Point Blank's see-through rendering really does

Decompiled from `pointblank-neoforge-26.1.2-2.2.0.jar` (`SeeThroughItemLayer`, `ScopeRenderUtil`, `ScopeAlignmentHelper`,
`ReticleItemLayer`, `RenderTypeProvider`, `DefaultRenderTypeProvider`, `PointBlankRenderPipelines`, `DeferredRenderHelper`,
`StencilState`, `StencilStateRegistry`, `PipFeature`):

* **`SeeThroughItemLayer.preRender`** submits the *mask* as two passes on the `scopepip` bone, with
  `getPipMaskRenderType(new RenderTypeKey(maskTexture, true, 519, 7681, 1))` and `(…, 514, 7682, 1)` - those ints are GL
  constants: `GL_ALWAYS`/`GL_REPLACE` then `GL_EQUAL`/`GL_INCR`, i.e. the mask writes a **stencil region** shaped like the
  lens. The pipeline behind it (`PointBlankRenderPipelines.SEE_THROUGH_MASK`) is the entity shader with `ALPHA_CUTOUT`,
  `withCull(false)`, `ColorTargetState(Optional.empty(), 0)` (**no colour write**) and `DepthStencilState(LEQUAL, false)`
  (**no depth write**).
* **`SeeThroughItemLayer.submitRenderTask`** submits the *overlay* and a **vignette** with `GL_EQUAL` and reference 2, so the
  artwork is drawn **only inside the lens region** the mask wrote. That pipeline (`SEE_THROUGH_OVERLAY`) is
  `core/position_tex_color` with `NO_DEPTH_STENCIL = Optional.empty()`.
* **The item itself** is drawn with `ENTITY_CUTOUT_NO_CULL_STENCIL`, registered with
  `StencilState.MAIN_ITEM = (func 517 = GL_NOTEQUAL, ref 2)`: the weapon's own fragments are **rejected inside the lens
  region**. That is the entire trick - the model is never modified; the GPU simply does not paint it where the lens is.
* The stencil is applied with **raw OpenGL** (`GL11.glStencilFunc/glStencilOp/glStencilMask`, plus a
  `glClear(GL_STENCIL_BUFFER_BIT)` before the first mask pass) through `StencilStateRegistry`, keyed by render type.
* Geometry ordering is explicit: `DeferredRenderHelper.submitPosedGeometry(…, priority, …)` with priorities -2, -1, +1, +2, so
  the mask is drawn before the item and the overlay after it.
* The lens quad is `ScopeRenderUtil.extractNorthQuad(bone)` on the `scopepip` bone; while aiming the second mask pass uses
  `RenderUtil.resizeQuad(quad, 4.6F * aimingProgress)` with a -2 z offset, and the overlay applies the reticle-style parallax
  from `ScopeRenderUtil.getPlayerViewIntersection(...)`, clamped to ±1 and gated at `aimingProgress >= 0.8`.
* Consequence: **the world visible through a Point Blank scope is the ordinary world already rendered behind the weapon.**
  Their models have an opening at the lens; Point Blank's layers hide the item inside that opening and composite the mask,
  overlay and vignette. There is no second camera in this path - `PipItemLayer` + `AuxLevelRenderer` are the separate PiP
  path, which is what draws a second scene.

### 20.2 Why the first two depth attempts failed

Both are recorded because they show what a headless projection test cannot see.

**Attempt 1 - the punch was drawn in the wrong space.** `LensPunch` built its quad in *camera* space and submitted it through a
**fresh identity `PoseStack`**. `GameRenderer#renderItemInHand` pushes `viewRotationMatrix.invert()` onto the hand pass's pose
stack and sets the **model-view matrix** to `viewRotationMatrix`, so a vertex is only in camera space when it is submitted
through *that* stack. With an identity stack the model-view rotation was applied to already camera-space vertices and the quad
landed somewhere else entirely - off the lens, often behind the camera. Nothing was rejected, so the lens stayed opaque, while
the model, reticle and magnification were unaffected: exactly what was observed.

**Attempt 2 - a cone from the eye cannot be expressed by one depth plane.** A disc just in front of the eye, scaled to the
lens's cone, rejects the bore at any depth - but it also rejects the muzzle and the barrel beyond the optic, because one depth
value per pixel is a half-space. A depth buffer cannot express "this funnel up to here and no further".

### 20.3 The implementation that ships

The aperture is the set of pixels inside the bore, and the geometry that must disappear is exactly what the bore *contains*, so
the punch is a **disc across the bore, at the front of what the bore hides**:

1. **The bore** is the `scope_view` plate's rectangle, read through the plate's own bone chain, so the mount, parent rotations
   and authored size all apply - no new or renamed bones.
2. **The radius** is that rectangle's inscribed radius: a round aperture that stays inside the tube.
3. **The plane** is `LensPunch.eyeMostZ(model, plateBone)` - the largest `z` of any authored vertex, measured in the plate's
   space - plus a 0.03 margin. Everything the bore contains (lens plate, eyepiece lens, body interior, far end cap) is behind it.
4. **The disc is submitted through the pose stack pushed to that same plate**, at `SubmitNodeCollector.order(-1)`, with the
   depth-only pipeline: no colour write, depth write on, `GREATER_THAN_OR_EQUAL` (depth is reversed in this version - the hand
   pass clears its depth texture to `0.0`), no culling.
5. **The geometry is untouched.** Every triangle is still submitted with its ordinary cutout pipeline; the GPU rejects the ones
   behind the plane inside the disc. The tube's walls, rings, turrets, rail and the barrel are outside the disc or in front of
   the plane, so they draw exactly as authored.
6. **The lens artwork** (mask, vignette, reticle) uses `ScopeRenderPipelines.overlay(texture)` - translucent and **without depth
   test**, because it sits behind the punch plane and a depth-tested quad would be rejected exactly where it is needed.

The measured numbers for the shipped DMR scope, from `ScopeLensTest`: the plate's inscribed radius is 0.96 model units, the
bore's eye-side extreme sits in front of the plate, and **every vertex inside the bore lies behind the punch plane** while the
housing - the larger part of the mesh - is outside the disc.

### 20.4 Which state, and why not stencil

Point Blank marks the lens with a **stencil** region and draws the item with `GL_NOTEQUAL`. That is not portable here: this
Minecraft version's `DepthStencilState` is only `(compareOp, writeDepth, biasScale, biasConstant)` - there are **no stencil
operations in the pipeline API at all**, which is why Point Blank applies stencil with raw `GL11` calls, and raw GL does not
exist on the Vulkan backend this project runs on. The depth plane is the portable equivalent of "do not paint the item inside
the lens", and it is exact for a scope's aperture because everything that must disappear lies behind the bore's front.

### 20.5 Preserved

`OverlayReferenceBones` (the reference plate's cube is still not drawn as geometry - the round-1 requirement, and it is not lens
glass), `BoneOverlayRenderer`, `ScopeParallaxController`, `ScopeRenderer`, `AttachmentViewAnchors`, every connector, every model
resource, magnification and the ADS blend. Nothing cuts, deletes, hides or rewrites geometry, nothing makes the weapon
transparent, and there is no second camera, no PiP pass and no framebuffer.

### 20.6 Tests and builds

* `ScopeModelPreservationTest` (5): every authored triangle is still there, per bone and in total; the only skipped bone is the
  overlay reference plate; the body keeps its full poly mesh; punching, zooming and uninstalling change no geometry; the reference
  bones stay available.
* `ScopeLensTest` (6): the render-state contract in `ScopeLensState` (punch order −1 before the item's 0, no colour write, depth
  write, reversed-depth comparison, no culling, no depth test on the artwork, and the `rejects(...)` rule); and, against the
  shipped DMR mesh, that every vertex inside the bore is behind the punch plane, that the housing is outside the disc, and that an
  optic with no `scope_view` plate never punches.
* Attachment package: 273 tests, 0 failures; the full `:common:test` run and the three jars are reported with this round's
  hand-off.

### 20.7 Limitation of the verification, stated plainly

Minecraft is deliberately **not on this project's test classpath** (ModDevGradle keeps it off), so a test cannot hold a
`RenderPipeline`, a `RenderType` or a `SubmitNodeCollector` and inspect them. The GPU-state decisions are therefore published as
values in `ScopeLensState`, the pipelines are built *from* those values and `ScopeLens` submits at that same order, so the tested
values and the shipped pipeline cannot drift apart - but the *compiled* state and the actual pixels can only be confirmed with a
running client. That is the difference between "the contract is tested" and "the frame is verified", and this report does not
claim the latter: no launch was made for this round, as instructed.

## 21. Creator-defined apertures, the visible ring, and the overlay that stopped floating

This round keeps section 20's mechanism - the punch is depth state, never a mesh edit - and changes two things: *what* the
punch covers is now the creator's geometry instead of a disc derived from the lens plate, and the lens artwork is separated
from the reticle so that camera movement can no longer drag the vignette off the optic.

### 21.1 The floating overlay: what was actually wrong

The reported symptom was a scope whose texture drifted over its own lens while the camera moved, with the housing still
attached. The transforms were not the defect: `BoneOverlayRenderer` builds its quad in the bone's own frame from
`BoneOverlayQuad.rectInto(bone, ...)` and submits it through the pose stack pushed to that same bone, so the mount, the
parent chain, the animation and the ADS blend apply exactly once. The defect was **which quad was being displaced**.

`ScopeParallaxController` (via `ScopeParallax`) offsets the quad it is handed by where the eye's line of sight crosses the
lens plane. `scope_view.parallax` was passed straight into that call, so the *mask* - the vignette and the lens artwork,
the thing painted on the glass - was offset by the reticle's optical displacement. The lens plate itself was not moving; the
picture on it was, by up to 0.6 model units, and because the mask is drawn with a depth-less pipeline it sat on top of the
tube. Rotating the camera moved the eye off the optic's axis, the parallax grew, and the artwork slid relative to the
housing. That is the "floating" scope, exactly.

### 21.2 Optic space against reticle space

The fix makes the separation structural rather than per-definition: a new pure class `OverlaySpaces` answers the only two
questions the renderers need.

* `OverlaySpaces.followsOptic(feature)` - `true` for a `scope_view` mask: it is painted on the optic and belongs to it.
* `OverlaySpaces.parallaxes(feature)` - `feature.parallax() && !followsOptic(feature)`: only a `reticle` may be displaced.

`BoneOverlayRenderer.submit(...)` now takes its parallax flag from that rule instead of from `feature.parallax()` directly,
so the decision has one implementation. Consequences:

* the `scope_view` quad, its vignette and its artwork are pinned to the lens whatever the JSON says - `"parallax": true` on a
  `scope_view` is still accepted (old definitions keep loading) and now simply has no effect on the mask;
* a `reticle` overlay keeps the whole optical parallax behaviour: clamped to 92% of the lens' half extent and 0.6 model
  units, smoothed per frame, faded with the aim, and *only* on the reticle quad;
* the aperture and the ring were never part of the parallax path - one is punch geometry, the other is ordinary model
  geometry - so they were already fixed to the optic.

Nothing in the magnification mathematics changed.
### 21.3 The geometry-driven aperture

`ApertureSilhouette` replaces `LensPunch`'s inscribed disc as the source of the punch geometry. Input: the `scope_aperture`
bone, its descendants, and every cube and mesh under them, transformed into the aperture bone's space through
`LensPunch.boneToModel`.

Why a silhouette and not "one disc per cube": the requirement is one opening, and drawing each component's projection
independently would leave seams where components abut and holes where a tube's walls enclose an empty middle. The build is:

1. **Collect** every triangle of the group and its children into the aperture bone's space.
2. **Rasterise** them onto a `RESOLUTION` (128) cell grid over the group's bounding box, testing cell centres against each
   triangle (either winding). A duplicate or internal edge simply marks a cell that is already marked, so overlaps, shared
   boundaries and duplicate surfaces cannot punch a gap.
3. **Fill enclosed cells**: flood-fill the empty cells reachable from the grid border, then treat the remaining empty cells as
   part of the opening. This is what makes a hollow outline - a tube, a rim, a window modelled as a shell - open its whole
   interior instead of a rim, and it is why cylinders need no author-facing restriction.
4. **Merge** each row's run of filled cells into one quad. A 128-cell disc costs 128 quads instead of 16 384, and a rectangle
   costs a dozen; concave outlines keep their notches because a run ends where the shape does.
5. **Place the plane** at `max(LensPunch.eyeMostZ(model, apertureBone), the group's own max z) + 0.02` - the eye-side extreme
   of the *optic*, exactly as section 20 did. Anything inside the opening (lens plate, tube interior, eyepiece, far cap) is
   behind it and is rejected; nothing outside the opening is affected.

The result is submitted through the aperture bone's own pose chain at order `-1` with the same depth-only pipeline
(`ScopeRenderPipelines.punch()`), so every transform the model carries applies to the punch exactly as it does to the
geometry. No triangle of the model is removed, hidden or rewritten.

Restrictions, documented in section 5.2.1 of the content guide rather than guessed at: the group must enclose the area it
describes. Geometry that encloses nothing - an anchor bone, a degenerate triangle - yields no shape, and the optic is left
opaque with one warning naming the bone. A missing bone altogether is the *legacy* case and uses the previous circular
aperture from the `scope_overlay` plate, with an information line saying so.

### 21.4 The ring

The `scope_aperture_ring` bone needs no renderer code, and deliberately so: the requirement is that the creator's authored
geometry draws normally, and in this architecture that is what happens to every bone that is not a reference plate. The only
change is to the set of reference bones: `OverlayReferenceBones.of(...)` now also returns the `scope_view` feature's
`apertureBone`, because that group is helper geometry the punch reads. The ring's bone is *not* added, so its cubes and
meshes keep their texture, their UVs and their place in the bone chain, and it can never be used as punch geometry.

The shipped DMR optic already authors both: a `scope_aperture` poly mesh and an eight-cube `scope_aperture_ring`, with
`aperture_bone` and `aperture_ring_bone` in its definition. The only visible difference for it is that the aperture mesh,
which was previously drawn as geometry across the lens, is now the punch source and is no longer submitted.
### 21.5 JSON schema and backward compatibility

```json
{
  "feature_type": "scope_view",
  "aperture_bone": "scope_aperture",
  "aperture_ring_bone": "scope_aperture_ring",
  "overlay_bone": "scope_overlay",
  "scope_overlay_texture": "textures/gui/dmr_scope_overlay.png",
  "parallax": true
}
```

* `aperture_bone` defaults to `scope_aperture`; `aperture_ring_bone` defaults to `scope_aperture_ring`. Both accept any
  non-blank string, so a pack that names its groups differently keeps working; a malformed value is a warning, not an error.
* `scope_overlay_texture` is now **optional**. A blank or absent value is a valid optic: the aperture and the ring are model
  geometry, so an optic that wants no vignette needs no texture at all. The artwork quad is skipped and the plate bone stays
  a hidden reference. A `ScopeViewFeature` therefore may carry `""` as its texture, which is why `hasOverlay()` exists.
* A definition that predates this round - no `aperture_bone`, no group in the model - takes the documented compatibility path:
  the `scope_overlay` plate's inscribed circle, unchanged from the shipped implementation, plus one information line naming
  the missing group. `LensPunch` is retained for exactly that path and for the bone-space maths it shares.
* Configuration errors are reported at load, once: an unknown property warns, a malformed property warns and falls back, and
  the two new keys are part of `ScopeViewFeature.KEYS` so a valid definition produces no findings at all.

### 21.6 Caching and cost

* The processed opening is built once per attachment, aperture bone and model instance
  (`ScopeLens`'s `SHAPES`, keyed by `id@bone#identityHashCode(model)`), and replayed every frame as a plain vertex array.
  A group that yields no shape is remembered in `UNUSABLE` so the warning is not re-emitted per frame.
* A frame with the optic aimed allocates nothing new: the vertex array is read, not rebuilt, and the pose stack is pushed and
  popped around the submission.
* `ScopeLens.invalidate()` - already called from `WeaponRenderer.invalidateCaches()` on every resource reload - clears the
  shapes, the unusable set, the legacy notices, the measured bores and the diagnostic flag, so a reload re-reads everything.
* The punch is still one draw at order `-1`: a round opening is ~128 quads, an average optic a few dozen. No framebuffer, no
  second camera, no world pass, and no per-frame triangulation.

### 21.7 Diagnostics

`ScopeLens.diagnose()` runs once per content generation, from `WeaponRenderer.invalidateCaches()`, and states what each
loaded optic's lens resolved to: the aperture bone, how many quads it opens, its size and plane z, the ring bone and its
triangle count, and the artwork. A missing group, an enclosing-less group or an unresolvable texture is therefore a log line
rather than an unexplained opaque scope - which is what made the in-game run below conclusive without a screenshot.
### 21.8 Files

Created:

* `attachment/client/render/ApertureSilhouette.java` - the geometry-driven opening (collect, rasterise, fill enclosed cells,
  merge runs, place the plane).
* `attachment/client/render/OverlaySpaces.java` - optic space against reticle space.
* `common/src/test/java/.../attachment/ApertureSilhouetteTest.java` (14 cases).
* `common/src/test/java/.../attachment/OverlaySpacesTest.java` (5 cases).

Modified:

* `attachment/definition/feature/ScopeViewFeature.java` - `apertureBone`, `apertureRingBone`, optional texture, `hasOverlay()`,
  two new parsed keys, a five-argument constructor kept for every existing call site.
* `attachment/client/render/ScopeLens.java` - the authored-aperture path, the legacy fallback, the shape cache, `diagnose()`.
* `attachment/client/render/OverlayReferenceBones.java` - the aperture group is a reference bone; the ring is not.
* `attachment/client/render/AttachmentRenderer.java` - skips the artwork quad for an optic with no texture.
* `client/render/BoneOverlayRenderer.java` - parallax from `OverlaySpaces`.
* `client/render/WeaponRenderer.java` - the per-generation diagnostic pass.
* Tests: `OverlayReferenceBonesTest` (2 new cases, 3 updated), `ScopeModelPreservationTest` (1 new case, 1 updated),
  `AttachmentDefinitionParserTest` (1 updated, 1 new).
* Docs: `CONTENT_GUIDE.md` sections 1, 5.2, 5.2.1-5.2.3, 5.3, 5.6; this report.

Deleted: nothing. `LensPunch` stays for the compatibility path.

### 21.9 Tests

`:common:test` - **2037 tests, 26 failures**, and all 26 are the pre-existing content/pack failures listed in section 19
(shipped shotguns, the shipped HUD document, translations, sway, glowing parts, display contexts). The attachment package is
clean: 273 tests, 0 failures.

New coverage, by requirement:

* *Overlay transforms*: `OverlaySpacesTest` - a `scope_view` never parallaxes even when it asks to; a reticle keeps its
  parallax; a reticle without parallax is pinned; a null feature does neither. `OverlayReferenceBonesTest` - the aperture
  group is hidden, the ring is not, a custom aperture name replaces the default, duplicates collapse.
* *Aperture geometry*: `ApertureSilhouetteTest` - single cube, two overlapping cubes (area equals the union, so an overlap
  cannot double or seam), single mesh (hexagon: open in the middle, closed outside its own outline, area within 0.12 of the
  analytic value), several meshes, cube plus mesh, concave L (the notch stays closed), a hollow square tube (the enclosed
  middle opens), a group with no geometry, a degenerate triangle, a missing bone, children included and siblings excluded,
  the shape expressed in the bone's own space under a rotated parent and a distant pivot, the plane in front of the ocular
  end, and determinism (same model, same vertices - which is what makes the cache safe).
* *Aperture ring*: the ring is never a reference bone, is never part of the silhouette, keeps its triangles, and its bone is
  independent of the aperture's.
* *Model preservation*: every authored triangle is still counted per bone and in total; the only skipped bones are the
  overlay plate and the aperture helper; uninstalling changes nothing; and on the shipped DMR the aperture resolves to a
  usable opening whose centre is punched and whose outside is not.
* *Regression*: `ScopeLensTest` (the render-state contract and the shipped-mesh bore measurements) still passes unchanged.
### 21.10 Builds

* `:common:test` - 2037 tests, 26 failures, all pre-existing (section 19). Attachment package: 273 tests, 0 failures.
* `:fabric:jar` - BUILD SUCCESSFUL, `arg_weaponry-fabric-26.3-26.3.0.0.jar` rebuilt after the last code change.
* `:neoforge:jar` - BUILD SUCCESSFUL, `arg_weaponry-neoforge-26.3-26.3.0.0.jar` rebuilt.
* `buildUniversalJar` - BUILD SUCCESSFUL, `arg_weaponry-universal-26.3-26.3.0.0.jar` rebuilt.

### 21.11 In-game runs: exactly two launches, ~83 s total

The two authorised launches were made and no more. Neither was restarted, no second client was opened, and each was stopped
deliberately.

**Launch 1 - Fabric client, Vulkan, quick play into the existing world. ~65 s (15:42:25-15:43:30).**

What the log shows, in order:

* the client started on `Vulkan 1.4.357`, loaded the content packs and joined the world;
* `[ARG] 'arg_pack:dmr_default_scope': aperture 'scope_aperture' opens 128 quads (2.01952x2.0195198 model units at z=6.02),
  ring 'scope_aperture_ring' 96 triangles, artwork textures/gui/dmr_scope_overlay.png` - the new per-content diagnostic, so the
  authored-group path resolved in a real client: the group is found, its silhouette is built, the ring is found and the
  artwork resolves. No fallback line and no "encloses no usable opening" warning;
* ~2 s later, `[ARG] 'arg_pack:dmr_default_scope' aperture 'scope_aperture': 128 quads on z=6.02 covering x -1.00976..1.00976
  y 0.83399..2.85351`. That line comes from `ScopeLens.shapeOf`, which only runs inside `ScopeLens.submit` - i.e. **while the
  optic was being aimed through**. The punch pipeline had been created (`ScopeRenderPipelines.punch()` logs a warning if the
  backend refuses it; there was none), the pose chain was pushed on the aperture bone and the geometry was submitted at order
  -1. It appears **once**, which is also the evidence that the per-frame path replays the cached shape instead of rebuilding
  it;
* no exception, no crash report, no render-pipeline warning anywhere in the run.

What that does and does not prove: the geometry, the ring lookup, the artwork resolution, the pipeline creation and the
submission of the punch are verified in a running client on Vulkan. The *pixels* are not, because this environment has no way
to drive input - the player could not be made to aim, move the camera, or install/remove the optic, and no screenshot could
be taken. "The punch is submitted and the pipeline exists" is therefore verified; "the world is visibly seen through the bore
while the camera moves" remains a manual check.

**Launch 2 - NeoForge client (that module has no quick-play wiring). ~18 s (15:43:29-15:43:49).**

The NeoForge client aborted during mixin application, before any window or world:

```
InvalidMixinException: @Shadow field pictureInPictureRenderers was not located in the target class
net.minecraft.client.gui.render.GuiRenderer. No refMap loaded.
```

This is **pre-existing and unrelated to the scope work**: `client.GuiRendererMixin` (added in an earlier round for the display
editor's picture-in-picture preview) shadows a vanilla map field, and NeoForge 26.3's patched `GuiRenderer` does not have it -
`javap` on `neoforge/build/moddev/artifacts/minecraft-patched-26.3.0.99-merged.jar` shows
`pictureInPictureRendererPools` of NeoForge's own `PictureInPictureRendererPool` type, and a constructor that takes a
`List<PictureInPictureRendererRegistration<?>>`, which is NeoForge's own extension point for exactly this registration. So the
Fabric path works and the NeoForge path needs a platform-specific hook. Nothing about the aperture, the ring or the overlay was
exercised on NeoForge, because the client never got that far.

### 21.12 Remaining limitations

1. **The frame is unverified visually.** See launch 1 above: submission and pipeline creation are confirmed, the rendered
   result is not. The acceptance criteria that depend on eyes - world visible through the complete opening, overlay attached
   while the camera moves, only the reticle drifting with parallax, magnification unchanged - need one manual session.
2. **NeoForge clients do not start** with the current `GuiRendererMixin` (section 21.11). This blocks any NeoForge testing of
   anything, including this round's work, and is the highest-priority follow-up. The fix is a NeoForge-specific
   `PictureInPictureRendererRegistration` in the neoforge module plus excluding the mixin there; it was not attempted here
   because it is unrelated to the optics, needs its own verification, and the launch budget was spent.
3. ~~**The aperture edge is quantised.**~~ **Superseded by section 22.** The 128-cell raster described here was replaced by
   the exact union of the group's projected triangles, so the boundary is now the authored geometry itself. The limitation no
   longer applies; the section is kept because it explains what the pixelation was.
4. **The opening must enclose its area.** A hollow tube works because the enclosed interior is filled, but geometry that
   closes nothing (a lone triangle, an open surface seen edge-on) is rejected with a warning instead of being guessed at, and
   the optic stays opaque.
5. **Enclosed holes become part of the opening.** The interior fill is what makes tubes work, and it means a deliberate island
   inside a ring-shaped aperture is punched too. This is documented rather than configurable.
6. **`scope_view.parallax` is now inert.** Definitions that set it keep loading and keep drawing their mask; the drift they
   used to get is gone by design, and a `reticle` overlay is the replacement.
## 22. High-precision apertures: the exact silhouette, and what the reference implementation taught

Section 21 opened the bore with the creator's own group, but it sampled that group onto a fixed 128-cell grid. This round
removes the grid: the aperture is now the exact union of the group's projected triangles, triangulated from the model's own
vertices. The punch pipeline, the render order, the depth state, the ring, the overlay, the parallax and the magnification are
untouched.

### 22.1 Why 128 cells produced pixelated boundaries

The raster stage was a quantisation, not an approximation of a curve. A cell grid can only place a boundary *on a cell edge*,
so a circular aperture came out as a 128-step staircase: every diagonal or curved edge was snapped to the nearest cell
boundary, and the error was 1/128 of the opening - about 2 px on a 200 px lens. More samples would have made the steps smaller
but never gone, and a finer grid costs memory and CPU on every build. The real problem was that the shape was being
*reconstructed* from samples instead of taken from the geometry that already described it.

### 22.2 What the reference implementation actually does (verified against the bytecode)

The supplied jar was inspected class by class with `javap -p -c`. The findings in the brief are accurate, and the details
that matter for ARG are:

* `ScopeMaskGeometry` keeps a static list of `Entry(Matrix4f pose, List<BedrockCube> cubes)` - geometry plus the pose it was
  collected under - with `add`, `entries`, `isEmpty`, `clear` and a `viewmodelClipEnabled` flag. `BedrockAttachmentModel`
  collects the ocular geometry through its parent chain and calls `add(pose, cubes)`.
* `ScopeMaskRenderer.buildMesh` iterates those entries and, per entry, calls `writeHullFill(buffer, pose, cubes)`; if that
  returns `false` it draws every cube separately with `writeCube` (the fallback the brief mentions).
* `writeHullFill` obtains the hand-pass projection matrix (`GameRendererProjectionAccessor.tacz$getHudProjection()` ->
  `Projection.getMatrix`), multiplies each cube vertex (`pos / 16`, `w = 1`) through **pose then projection**, divides by `w`
  to normalised device coordinates, rejects non-finite or `|x|,|y| > 2` points, sorts them, de-duplicates within `1e-6`, and
  then builds a 2D **convex hull** with a `cross(...)` helper, triangulating it as a fan.
* `emitNdcAsQuad` writes three vertices and repeats the third - a degenerate quad per triangle, exactly the trick ARG's own
  `QUADS` pipeline uses, reached independently.
* `ScopeMaskTarget` creates one `TextureTarget` at `max(1, window.getWidth())` by `max(1, window.getHeight())`
  (`RGBA8_UNORM`), recreates it only when those dimensions change, latches a `failed` flag on error, and is closed on reload.

Three conclusions shaped the ARG design:

1. **The screen projection is a consequence of the mask being a texture.** A screen-space mask has to be rebuilt (and its
   points sorted) every frame because the projected polygon changes with the camera. ARG's aperture is depth-only geometry in
   the aperture bone's frame that the GPU projects with the same matrices as the rest of the optic, so it needs the
   <em>local</em> silhouette: view-independent, computed once, cached, and impossible to get out of step with the model.
2. **A convex hull is not enough.** A hull fills every concavity, cannot represent a hole at all, and is built per geometry
   entry, so two overlapping parts are not merged. For an aperture - a shape whose entire purpose is to be an outline - that
   would have been a regression from the raster version, which at least kept concavity.
3. **Per-frame projection is unnecessary work for ARG.** The reference sorts and de-duplicates screen points every frame
   because it must; ARG must not, and does not.
### 22.3 The new algorithm, in stages

The pipeline is split into four pure classes so each stage can be asserted on its own:

| Stage | Class | What it does |
|---|---|---|
| Collect and project | `ApertureProjection` | Reads every triangle of the group and its descendants, transforms them into the aperture bone's space, and projects them onto that bone's `X`/`Y` plane, winding each counter-clockwise and dropping zero-area ones. |
| Union | `PolygonUnion` | Splits every edge at each crossing (and at the ends of a collinear overlap), de-duplicates shared sub-edges, classifies each piece as boundary or interior by probing either side of it, orients it with the inside on the left, and walks the pieces into closed loops - splitting the walk wherever it revisits a vertex. |
| Triangulate | `PolygonTriangulator` | Ear-clips each loop, after removing repeated and collinear vertices, so every emitted corner is one of the model's own. |
| Submit | `ApertureSilhouette` | Places the triangles on the punch plane at the optic's eye-side extreme, applies the documented "an enclosed region is part of the opening" rule, and emits each triangle as a degenerate quad for the existing depth-only pipeline. |

The union is exact rather than sampled. Its vertices are the authored ones (plus a computed crossing where two components
cross), the tolerance used for vertex identity is `1e-7` of the opening - a ten-thousandth of a model unit on a thousand-unit
opening, i.e. invisible - and there is no resolution anywhere.

### 22.4 How concavity and holes survive

* **Concavity** needs nothing special: the loops are built from the geometry's own edges, so an L-shaped or notched outline is
  an L-shaped polygon, and the ear-clipping triangulation covers exactly it. A hull could not do this, and a fan could not
  either - the triangulator's tests assert the analytic area of an L (`6.0`, not the hull's `8.0`).
* **Holes** appear as clockwise loops, because every boundary piece is oriented with the union's interior on its left. That is
  measured, not assumed: a square tube produces two loops, one counter-clockwise (the material) and one clockwise (the hole),
  with the hole's area exactly `2.89` on a `2x2` tube.
* The **documented aperture rule** is that the opening is the region its outline encloses, so a hollow group opens its whole
  interior: the clockwise loop is not subtracted, and the ring-shaped `scope_aperture` the shipped optic could use punches a
  filled opening. A creator who wants a ring-shaped *hole* in the world view would need a different rule; this one was chosen
  in section 21 and is kept, because it is what makes a tube work.
* **Overlaps** are resolved by the union itself: a seam between two adjacent triangles de-duplicates to one interior piece and
  is dropped; two crossing components are split at the crossing and the interior pieces dropped. Two `2x2` squares overlapping
  by `1x2` produce one loop of exactly `6.0`.
* **Self-touching boundaries** (two openings meeting at a corner) are cut into simple loops at the repeated vertex, so each
  one triangulates on its own instead of becoming a figure-eight.

### 22.5 Cubes and custom meshes

Both geometry systems are read the same way - `BoneMesh.positionsUnsafe()` and the triangle index list - so nothing here
depends on whether a part came from a `cubes` array or a `poly_mesh`, and a bone may carry both. A cube contributes its six
faces, four of which project to zero area and are dropped, leaving the two faces that define its rectangle; a fan mesh
contributes its triangles. The tests cover one cube, four cubes, one mesh, several meshes, a cube plus a mesh, an overlap,
an L, a tube, regular polygons from 3 to 512 sides, and a rotated, scaled and nested case.
### 22.6 Was a native-resolution mask target necessary?

No, and adding one would have made things worse. The reference needs its window-sized render target because it *draws* a mask
mask texture and then composites it; the target's resolution is therefore the mask's resolution. ARG never draws a mask - it
writes depth with geometry - so the "resolution" of the aperture is whatever the GPU's rasteriser does with those triangles in
the real framebuffer, which is already the output resolution. There is no intermediate image to be too small, no texture to
upload, no framebuffer to allocate, and no per-frame pass. The pixelation came from ARG quantising the geometry itself, and
that is where it was fixed.

### 22.7 Anti-aliasing

ARG applies none of its own, and does not need to: an exact triangle edge is rasterised by the GPU with the same coverage
rules as the rest of the optic, so it inherits the pass's own multisampling if the pass has any. What changed is that there is
no longer a 1/128-of-the-opening step for an edge to be snapped to. It is important not to overclaim here: exact geometry
does *not* guarantee an anti-aliased edge - without MSAA a diagonal edge still shows one-pixel steps at screen resolution,
exactly like every other triangle in the game. What it guarantees is that the step is the GPU's pixel, not a 128-cell grid
cell, and that a smoother authored curve produces a smoother edge.

### 22.8 Cost, measured

From `AperturePerformanceTest` (one warm-up build, then a timed build in the test JVM; microseconds, on the development
machine):

| Case | Triangles | Vertices (floats) | Build time |
|---|---|---|---|
| Shipped DMR `scope_aperture` (a disc poly mesh) | 38 | 456 | ~2.4 ms |
| 64-segment circle | 62 | 744 | ~2.9 ms |
| 256-segment circle | 254 | 3 048 | ~8.5 ms |
| Four overlapping cubes | 10 | 120 | ~0.5 ms |
| Hollow square tube | 2 | 24 | ~0.3 ms |
| 512-segment circle (worst case) | 510 | 6 120 | ~22 ms |

For comparison, the previous 128-cell raster emitted **128 quads (512 floats) for every shape**, including the shipped optic -
so the exact version is not more expensive at the vertex level for real content (38 vs 128 quads), and it is exact rather than
128-stepped. The worst case a creator can plausibly author (512 segments) costs 22 ms, once, on a content load - not per
frame. Everything above is a one-off build cached per attachment, aperture bone and model instance; an aimed frame allocates
nothing and replays a cached `float[]`.

Complexity: the arrangement's candidate pairs are generated by an x-sorted sweep, so a few hundred edges behave close to
linearly; the boundary probe is `O(pieces x triangles)` with the same few hundred of each, and the ear clipping is
`O(corners^2)` inside one loop. `PolygonUnion.MAX_TRIANGLES` (4 096) bounds the worst case and, if a group ever exceeded it,
falls back to the projection itself with a warning rather than stalling.

Cache invalidation is unchanged: `ScopeLens.invalidate()` clears the shapes, the measured bores, the notices and the diagnostic
flag, and it is called from `WeaponRenderer.invalidateCaches()` on every resource reload.

### 22.9 Tests and builds

`:common:test` - **2 065 tests, 26 failures**, and all 26 are the same pre-existing content/pack failures listed in section 19 (shipped shotguns, HUD document, translations, sway, glowing parts, display contexts). The
attachment package is clean, and this round added 28 cases:

* `ApertureProjectionTest` (6): winding normalisation, zero-area and non-finite rejection, bounding box and extent, and a
  24-triangle fan round-tripping to a 24-corner union loop.
* `PolygonUnionTest` (7): exact square area and corner count, overlapping squares merging to `6.0` in one loop, an L keeping
  its notch, a tube reporting an outer loop plus a `2.89` clockwise hole, two shapes touching at a corner staying two loops,
  regular polygons from 3 to 64 sides with their analytic areas, and degenerate input.
* `PolygonTriangulatorTest` (8): square, concave L (`6.0`, not `8.0`), clockwise input, collinear and repeated vertices,
  regular polygons whose every emitted corner is an authored vertex, a self-touching boundary that terminates instead of
  spinning, degenerate input, and the union-to-triangulation round trip.
* `ApertureSilhouetteTest` (20, up from 14): a 64-segment circle comes back with exactly 64 corners on the authored radius and
  its analytic area; an octagon with 8 corners; a rotated square as a diamond; scaled and translated cases; a rotated bone
  keeping its local opening while a rotated child mesh changes it; plus the cube, mesh, L, tube, transform, plane and
  determinism cases from before.
* `AperturePerformanceTest` (1): the measurements above, with bounds so the cost cannot regress silently.
* `ScopeModelPreservationTest`, `ScopeLensTest`, `OverlaySpacesTest`, `OverlayReferenceBonesTest`: unchanged and green - the
  model is still never modified, the ring is still plain geometry, and the render-state contract still holds.

Builds: `:fabric:jar`, `:neoforge:jar` and `buildUniversalJar` all **BUILD SUCCESSFUL**, rebuilt with the final sources.
### 22.10 What is verified, and what is not

Two different things, stated separately because they are not the same:

* **Algorithmically verified.** Every stage has headless tests that assert exact values rather than "close enough": the
  analytic area of a hexagon, octagon, 24-, 32-, 64- and 512-gon; the exact corner count of a 64-segment circle; that every
  emitted corner of a polygon sits on the authored radius; that a tube reports its hole as a clockwise loop of exactly its
  area; that an L keeps its notch; that two overlapping squares merge to exactly `6.0` in one loop; that a rotation preserves
  area and a scale multiplies it by the square of the factor. The vertex counts and build times above are measured, not
  estimated.
* **Not verified visually.** No Minecraft launch was made for this round - the brief forbade it without separate authorisation
  - so nothing here claims anything about the pixels on screen. The depth-punch pipeline itself, the render order and the
  depth comparison are unchanged from section 21 (where a running client did submit the punch), and the geometry now fed to
  that pipeline is tested exactly. The remaining visual step is to look through a curved optic and confirm the edge is smooth
  at the screen's own resolution - the one thing a headless test cannot see.

### 22.11 Known limitations

1. **Enclosed regions are part of the opening.** A tube opens its middle; an island inside an opening is punched too. This is
   the documented rule from section 21, kept because it is what makes hollow apertures usable.
2. **The group must enclose its area.** A stray triangle or an open surface that closes nothing is rejected with a warning and
   the optic stays opaque - never guessed at.
3. **Groups above 4 096 triangles** skip the arrangement and use the projected triangles directly, with a warning. Exact
   outline, but a hollow group would then not open its interior.
4. **A self-touching boundary that the arrangement cannot cut cleanly** would deviate at the touch point; the walk splitting
   handles the common cases (two openings meeting at a corner), and the triangulator degrades to over-coverage rather than a
   hole, so the failure mode is a slightly larger opening rather than a broken one.
5. **No anti-aliasing of ARG's own.** Edges inherit whatever the pass's target does; ARG adds no MSAA and no post-process.
6. **Aperture precision is bounded by the authored mesh.** A 12-segment circle is punched as 12 segments - smooth it in
   Blockbench, not in code.
## 23. The aperture ring as a foreground optical element

Section 22 made the opening exact. This round makes the creator's border around it visible *where it belongs*: when the player
looks through the optic, `scope_aperture_ring` is drawn above the lens artwork, the reticle and the world in the opening, with
the geometry, texture, UVs, lighting and transforms it was authored with. Nothing in the optical path changed.

### 23.1 How the reference implementation does it, and what does not transfer

Verified against the supplied jar with `javap -p -c`:

* `BedrockAttachmentModel` keeps `ocularRingPart` (the bone literally named `ocular_ring`), plus `ocularByIndex` and
  `ocularParts`, and walks the part's parents to build its pose. `BedrockRenderSnapshot.captureSubtree(part, poseStack, ...)`
  bakes that subtree into an immutable list of draw commands.
* `ScopeFinalOverlayState` keeps a per-frame `PENDING_RINGS` list of `RingDraw(snapshot, renderType)` and a
  `HandTransform(modelView, projection GpuBufferSlice, projectionType)` captured at the phase boundary. `beginFrame()` clears
  both, `queueOcularRing(...)` fills them, and `renderAfterLevelComposite()` replays every pending ring through the captured
  matrix at submit order `20001` - its log line is literally "Redrew ocular ring after shader-pack PIP composite".
* `ScopeBodyRenderTypes.finalOcularRing(texture)` builds `FINAL_OCULAR_RING_PIPELINE`: `tacz:core/scope_ring_final`, `ALPHA_CUTOUT`
  0.1, `PER_FACE_LIGHTING`, `SAMPLER1`, `withCull(false)`, `DepthStencilState(ALWAYS_PASS, writeDepth = false)`, default colour
  target, entity vertex format, quads.

Two of those are characteristics of *their* lifecycle rather than of the problem:

1. **The post-composite replay exists because their optical contents are composited after the level** in the shader-pack PiP
   path. ARG's optical contents (lens artwork, reticle, punch) are submitted into the same hand pass as the weapon, so there is
   nothing to wait for and nothing to replay.
2. **The snapshot exists because the ring is redrawn from outside the model walk.** ARG redraws nothing: the ring is submitted
   during the very walk that draws the optic, in the very pose that walk has built.

What does transfer is the state choice and the intent: a late order plus a pipeline that cannot be rejected by the depth left
in the aperture, so the ring cannot be clipped by the thing it frames.
### 23.2 ARG's adaptation: the same walk, a different target

`AttachmentRenderer.submitBone` already walks every bone of the attachment, pushing the authored transform as it goes. The change
is one decision per bone and two parameters at the point of submission:

```java
boolean ring = ForegroundRing.staysInside(insideRing, bone.name(), ringPlan);
RenderType type       = ring ? ringType : renderType;
OrderedSubmitNodeCollector target = ring ? collector.order(FOREGROUND_ORDER) : collector;
for (BoneMesh mesh : bone.meshes()) { ...submit(mesh, poseStack, target, type, lightCoords); }
```

* `ForegroundRing.plan(feature, model, aimProgress)` decides once per attachment per frame (pure, see 23.6).
* `staysInside` carries the flag down the walk, so a *subtree* - cubes, meshes, nested children - is selected without a second
  traversal and without a per-frame collection.
* `FOREGROUND_ORDER = 20001` (section 23.3) is the late submit order.
* The meshes are handed to the same `BedrockCubeRenderer`/`PolyMeshRenderer` calls as ordinary geometry; only their collector
  and render type differ. Positions, normals, UVs, texture, lightmap, overlay and the pose chain are untouched by construction -
  there is no copy, no snapshot, no re-triangulation and no generated quad anywhere in the path.

### 23.3 Which rendering stage, and why the ring must be blended

The submit order alone is not enough in this version, and this is the one place where copying the reference's pipeline state
would have been wrong. `FeatureRenderDispatcher.renderAllFeatures` runs whole **categories** in a fixed sequence -
`executeSolid`, `executeTranslucent`, `executeTranslucentAfterTerrain`, `executeSeeThrough`, `executeAlwaysOnTop` - and only
*inside* a category does it walk the submit orders ascending. `SubmitNodeCollection.submitCustomGeometry` routes a geometry
submit into `solid` or `translucentCustomGeometry` depending on `renderType.hasBlending()`.

The lens artwork is a translucent custom geometry at order `0`. An opaque (cutout) ring would therefore be drawn in `solid`, i.e.
**before** the artwork, and the artwork would paint over it - the exact problem this round exists to fix. The ring's pipeline is
therefore blended: it lands in `translucentCustomGeometry`, where the order-20001 collection is drained after the order-0 one, so
it is drawn last among the optical content. A pleasant side effect is that a ring authored with soft or semi-transparent texels
blends instead of being cut at 0.1 alpha.

The pipeline itself (`ScopeRenderPipelines.foreground`) is the stock entity program - `core/entity`, entity vertex format, quads,
bind groups `GLOBALS`, `PROJECTION`, `DYNAMIC_TRANSFORMS`, `FOG`, `LIGHTING`, `SAMPLER0`, `SAMPLER1`, `SAMPLER2`, defines
`ALPHA_CUTOUT 0.1` and `PER_FACE_LIGHTING` - with exactly three overrides:

| State | Value | Why |
|---|---|---|
| Depth comparison | `ALWAYS_PASS` | `GREATER_THAN_OR_EQUAL` would reject the ring exactly where the punch wrote the near plane, biting a notch out of the edge that frames the opening. |
| Depth write | off | The ring must not occlude the optic or anything else drawn later in the pass. |
| Culling | off | A ring modelled as a single-sided band must not disappear from one side. |

The render type is built with the same `RenderSetup` shape as vanilla's cutout entity type - the atlas on `Sampler0`, `useLightmap()`,
`useOverlay()`, outline `NONE` - so the ring is lit, fogged and sampled exactly as it is outside the foreground pass.
### 23.4 How duplicates, transitions and removal are handled

**No duplicates, structurally.** The ring's meshes are not submitted twice: inside the ring group the ordinary submission is
*replaced* by the foreground one. A duplicate would require the same mesh to be submitted with two targets, and the code has one
submission per mesh, with `type`/`target` chosen by a single boolean. `ForegroundRingTest` pins the partition: every bone of the
subtree resolves to foreground, every other bone to ordinary geometry.

**ADS transitions.** The plan is recomputed every frame from the live aim progress with the same threshold that fades the lens
mask in (`ScopeRenderer.draws`, i.e. `aimProgress >= 0.02`), so the ring switches together with the rest of the optic's optical
presentation instead of on a second, unrelated threshold. Releasing the aim returns the ring to the ordinary pass on the next
frame; nothing has to be "ended".

**Weapon switching, removal, replacement, world unload.** There is no pending geometry to clean up: the foreground submission
happens inside the frame that decides it, so a removed optic is simply never walked again. What does persist is small and is
cleared explicitly - `ForegroundRingState` (a diagnostic ledger, 23.6) is cleared from `AttachmentRenderer.invalidate()` (resource
reload) and `AttachmentRenderer.onInstalledTreeChanged()` (an install or removal), and the memoized foreground `RenderType` per
atlas is dropped by `ScopeRenderPipelines.invalidate()`, which `AttachmentRenderer.invalidate()` already calls. A ghost preview
never lifts its ring, so the attachment screen's preview panel cannot have one painted over it.

**HUD safety.** The ring is submitted into the world/hand pass at a submit order; it is not GUI geometry. It cannot overlap the
crosshair, the weapon HUD or any other screen-space element, and the order-20001 collection contains nothing but ring geometry.

### 23.5 Performance

* Per frame: one `plan(...)` call and one boolean per bone - no allocation, no traversal, no geometry work.
* Per frame while aiming: one `RenderType` cache lookup per attachment (`ConcurrentHashMap`-style memoization in
  `ScopeRenderPipelines`, one entry per atlas).
* Per content generation: one pipeline, one render type per atlas, cleared on reload.
* Nothing else: no snapshot, no capture, no buffered vertices, no framebuffer, no second camera, no PiP, no extra world pass.
* The vertex stream is the same one the ordinary pass would have submitted - the ring's own meshes, once.

### 23.6 What is a ledger, and what is a decision

`ForegroundRing` is the pure decision: does the group exist, does the creator want the layer, is the optic being aimed through,
and is this bone inside the group. `ForegroundRingState` is a *diagnostic ledger*, not a queue of work: it records which optics
were lifted in the current frame (one entry per optic, using a 2 ms monotonic window to tell frames apart), remembers the ring's
triangle count, and logs one line per optic per content generation so an in-game session can confirm the layer is active. Its
frame inference affects a log line and a count; it never affects what is drawn. Saying that plainly matters, because the
reference implementation's pending list *is* load-bearing and ARG's is not.

JSON: `foreground_ring` on `scope_view`, optional, `true` when absent; `false` keeps the ring in the ordinary pass. The key is in
`ScopeViewFeature.KEYS`, so a definition that writes it produces no "unknown property" finding, and a malformed value warns once
and falls back to `true`. No other schema change; a definition that never writes it behaves exactly as before, and an optic with
no ring group is unaffected.
### 23.7 Tests, builds, and what is not verified

`:common:test` - **2 078 tests, 26 failures**, all 26 the same pre-existing content/pack failures listed in section 19. This
round adds 13 cases:

* `ForegroundRingTest` (9): the default group is found and a configured name replaces it (a custom name is honoured and the default
  is not invented); an optic with no ring still works and is never lifted; the subtree is the group and its children in walk order
  and no sibling; every ring bone resolves to foreground and every other bone to ordinary geometry (the no-duplicate partition);
  `foreground_ring: false` lifts nothing; the layer follows the aim in both directions and ignores a missing feature or model; the
  ring is the authored geometry (mixed cube + mesh counted, and positions/UVs/normals are the same arrays); a rotated parent's
  rotation reaches the ring's children exactly as it reaches the rest of the optic; the ledger follows frames, collapses repeats
  and is cleared by a reload; a removed optic cannot leave a ring behind.
* `AttachmentDefinitionParserTest` (+2): `foreground_ring` is optional and defaults to `true` with no finding, an explicit `false`
  is accepted with no finding, and a malformed value warns once and falls back to `true`.
* `ScopeModelPreservationTest` (+1): the shipped optic's ring is authored geometry, the shipped definition needs no flag, aiming
  lifts the ring at `1.0` and at `0.9` and hip fire does not, and the ring, the aperture and the punch remain three separate
  groups.

Builds: `:common:test` (above), `:fabric:jar`, `:neoforge:jar` and `buildUniversalJar` all **BUILD SUCCESSFUL**, rebuilt with the
final sources.

**Headless versus visual.** Everything above is algorithmic: which bones are selected, that their meshes and metadata are the
authored ones, that each is submitted once, that the plan follows the aim state and the JSON flag, and that nothing survives the
frame or a reload. What a headless test cannot show - and this round does **not** claim - is the pixel result: that the ring
really appears above the artwork and the world at the intended moment. No Minecraft launch was made, as the brief requires.
The remaining in-game check is short: aim through the shipped DMR, confirm the bezel is visible over the lens and the reticle,
move and rotate, release the aim and confirm the ring returns to ordinary rendering with no duplicate, then remove the optic and
confirm nothing is left behind. The log line
`[ARG] '<attachment>@<slot>' draws its 'scope_aperture_ring' ring in the foreground while aiming (<n> triangles)` confirms the
layer was active during that session.

### 23.8 Remaining limitations

1. **The foreground ring is not depth-tested against the optic at all** (`ALWAYS_PASS`, no depth write). That is deliberate - it
   is what stops the punch from clipping the bezel - but it means a ring modelled *behind* the lens (inside the tube) would still
   paint over the optical contents instead of being hidden by the front of the tube.
2. **Self-overlap of the ring itself is not resolved**, because culling and depth testing are both off: a deep, multi-surface band
   may show its far side over its near side. A flat bezel - the common case, and the shipped one - is unaffected.
3. **The layer switches with the lens mask threshold** (2% of the aim transition), not at full aim. During the transition the ring
   is already on top of the optic, which is intended (all optical elements switch together) but is a visible choice rather than a
   physical one.
4. **One ring group per optic.** `aperture_ring_bone` names a single subtree; an optic that wants two independently layered
   borders cannot express it.
5. **Shader packs.** The pipeline is a stock `core/entity` program with a depth-state override, so a pack that replaces the entity
   shader affects it exactly as it affects the optic's own body - nothing new is introduced for a pack to replace, and no
   Iris-specific bridge is needed for the ring. This is a reasoned statement about the pipeline's construction; it is not a claim
   of having verified the result under a shader pack in game, which was not tested.

## 24. The aperture ring's own depth buffer: root cause of the artifacts, and the pass that fixes them

Section 23 lifted the ring above the optical contents by drawing it with the depth test disabled. In game that produced dark
triangular surfaces, visible internal and rear-facing geometry, overlapping cube surfaces and wrong-looking corners. This round
finds the exact cause, removes the state that caused it, and moves the ring into a pass with a depth buffer of its own - which is
the only way for the same geometry to be both *in front of everything* and *correctly self-occluded*.

### 24.1 What the two render states actually are

The ring is an ordinary authored plaque: the shipped `scope_aperture_ring` is eight cubes forming an octagonal bezel roughly
0.25 model units thick in `z` (measured from the shipped JSON: `z` 5.744..5.997, against a body that reaches 5.804). It has a near
side, a far side, inner walls and outer walls. The two pipelines differ in exactly these fields:

| field | ordinary body (`entityCutout`) | old foreground pipeline |
| --- | --- | --- |
| depth test | `GREATER_THAN_OR_EQUAL` (`DepthStencilState.DEFAULT`, reversed depth) | `ALWAYS_PASS` |
| depth write | `true` | `false` |
| colour target | no blending | `TRANSLUCENT` |
| culling | `false` | `false` |

Culling is **not** one of the differences: vanilla's own `entityCutout` pipeline - the one the optic's body is drawn with - does
not cull either (`RenderPipelines.ENTITY_CUTOUT` is `ENTITY_SNIPPET` + `ALPHA_CUTOUT` + `PER_FACE_LIGHTING` + `SAMPLER1` +
`withCull(false)`; `ENTITY_CUTOUT_CULL` is the separate culled variant, and `RenderTypes.entityCutout` does not use it). The
artifacts therefore come from the two depth fields alone, exactly as 23.8.2 predicted:

* with no depth test, every fragment of the plaque is blended in submission order, so the far side, the inner walls and the back
  faces of the cubes are painted over the near side;
* with no depth write, the buffer never records the ring's own surfaces, so even a later draw of the same plaque cannot be
  rejected by it.

### 24.2 Why restoring the depth test in the shared buffer cannot work

The obvious repair - draw the ring with `DepthStencilState.DEFAULT` against the hand pass's buffer - is not available, and the
numbers say why. In `ApertureSilhouette` the punch plane is

```
planeZ = max(eyeMostZ(whole model), projection.maxZ()) + MARGIN(0.02)
```

For the shipped optic `eyeMostZ` is 6.0 (the `scope_overlay` plate) and the verification run logs `aperture 'scope_aperture':
6 exact triangles on z=6.02`. The ring's eye-side face is at `z = 5.997`. So the punch plane is **in front of the bezel by
construction**: it is derived from the eye-most vertex of the whole model, and the ring is part of that model. Worse, the punch's
silhouette covers `x -1.03..1.03`, i.e. radius about 1.03-1.12, while the bezel's band is radius about 0.99..1.13 - the punch disc
covers almost the whole ring. A `GREATER_THAN_OR_EQUAL` test against that buffer would therefore reject the ring everywhere it
matters, not "bite a notch": the whole bezel would disappear while aiming. `LEQUAL` is worse still, because reversed depth makes
it reject everything the camera can see.

That is also why section 23 reached for `ALWAYS_PASS`. The previous state was not arbitrary; it was the only way to be visible,
and it paid for that with the ring's self-occlusion.

### 24.3 The solution: one more pass, one reused depth texture

`ForegroundRingPass` (new) draws the ring in a pass of its own, at the end of the hand stage:

1. `FirstPersonWeaponPass.submit` opens a sink (`begin`/`end`, in a `finally`) around the hand walk. While it is open, the
   attachment walk submits the ring's meshes into the pass's own `SubmitNodeStorage`, with **the very render type the optic's body
   uses**: same shader, same defines, same depth state, same culling, same lightmap, same overlay, no blending.
2. On the first ring of the frame the pass captures the draw state it was submitted under: projection buffer and type, fog, light
   directions, global settings and the model-view matrix. Ten field reads and one matrix; no geometry.
3. At `RETURN` of `GameRenderer.render3dHud` - i.e. once the hand, the lens artwork and the screen effects are on screen - the pass
   clears its own `D32_FLOAT` depth texture to the far plane, creates a render pass on the **existing main colour attachment** with
   that depth texture, replays the captured uniforms, binds the default uniforms, and lets vanilla's own
   `FeatureRenderDispatcher.renderAllFeatures` draw the ring.

The ring is therefore depth tested against itself and against nothing else: front surfaces hide rear surfaces, inner geometry
cannot show through the exterior, and the ring is composited over the world, the artwork and the reticle because the pass runs
last. Nothing is captured as geometry, nothing is triangulated again, nothing is re-uploaded, and the creator's cubes and meshes
are drawn exactly as authored, at the same transform they had in the optic.

### 24.4 The approaches that were evaluated and not taken

* **`LEQUAL`/`GREATER_THAN_OR_EQUAL` against the shared buffer** - rejected on the numbers in 24.2: the punch plane is derived
  from the model's eye-most vertex, so it is always in front of the ring and covers its whole band.
* **Enabling depth writes in the old pass** - cannot help: the comparison is what has to be bypassed, and writing depth without a
  test only makes the *last* fragment win.
* **A depth-only pre-pass of the ring before the punch** - the punch is nearer than every ring surface by construction, so it
  overwrites the stamp and the colour pass is rejected anyway.
* **A depth bias toward the viewer** - would have to exceed the eye-most-vertex margin *and* the model's own depth extent, is
  expressed in backend-specific depth units, and would break on a model with an eyecup sticking further forward. Not portable, not
  testable, not used.
* **A separate colour target plus a composite** - unnecessary: the pass draws straight into the main colour attachment through the
  engine's own API (`createRenderPass(label, colourView, clear, depthView, clearDepth)`), so there is no ring texture, no
  full-screen composite and no second camera.
* **A custom shader that rewrites `gl_Position.z`** - rejected: the mod writes no shaders, and a shader pack replacing the entity
  program would have to replace this one too.
* **A picture-in-picture or a second world camera** - never considered as anything but forbidden; the pass draws into the same
  image, with the same projection, in the same frame.

### 24.5 Cost

Nothing per frame except a boolean, and on the frames that actually draw a ring one storage lookup: `begin`/`end` are two field
writes, `collector()` one read, `noteCollected()` one boolean (plus one matrix copy on the first ring of the frame). The pass
itself is one depth clear plus the ring's own few dozen quads - 96 triangles for the shipped optic - into the colour attachment the
frame is already writing. The depth texture (one `D32_FLOAT` of the window size, `854x480` in the verification run) is created
once, reused every frame and replaced only when the window size changes; `invalidate()` merely marks it for replacement, because a
resource reload is not guaranteed to run on the render thread and a GPU object is never released from the wrong one. There is no
model traversal beyond the one the walk already does, no geometry rebuild, no per-frame framebuffer recreation, no second
`RenderTarget`, and no full-screen pass.

### 24.6 What a headless test can pin, and what it cannot

* `ForegroundRingTest` (+1): `lifts(...)` is the *complete* condition - the ring's bones leave the optic only when a foreground
  pass is collecting *and* the bone is inside the group. With no pass (display editor, attachment screen preview, recoil preview,
  world-space draws) every ring bone stays in the optic, so a ring can never be submitted to a pass that will not run and vanish
  from those views.
* The rest of the ring contract is unchanged and still asserted: the meshes are the authored ones (positions, UVs, normals), one
  subtree, one submission per bone, and the plan follows the aim state and the `foreground_ring` flag.
* A headless test cannot hold a `RenderPipeline`, a depth texture or a frame, so the *state* claims are made in code the compiler
  and the engine check instead: the ring uses `AttachmentRenderTypes.body`, the exact `RenderType` of the optic's body, so there is
  no second set of state choices left to be wrong about.

### 24.7 Verification

* `:common:test`: every `com.arg_studios.arg_weaponry.attachment.*` suite passes, including the extended `ForegroundRingTest`. The
  full run reports 26 failures, all in shipped-content suites unrelated to rendering (for example `ShippedTranslationsTest`
  reporting a missing `item.arg_pack.ak74m` translation for a weapon added by the uncommitted content work); they are unchanged by
  this round.
* `:fabric:jar`, `:neoforge:jar` and `buildUniversalJar`: **BUILD SUCCESSFUL**.
* **In game** (NeoForge developer client, Vulkan backend, no crash): the client started - the previous startup crash is fixed, see
  24.8 - a world loaded, the optic was aimed through, and the log shows
  `[ARG] 'arg_pack:dmr_default_scope@scope' draws its 'scope_aperture_ring' ring in the foreground while aiming (96 triangles)`,
  the punch resolving to `6 exact triangles on z=6.02`, and `[ARG] The aperture ring now draws in its own pass: one 854x480 depth
  buffer, reused until the window changes size`. That last line is printed from inside the pass, immediately before the ring's
  frame is prepared and drawn, and no failure line followed it: the captured uniforms, the depth clear, the render pass and the
  engine's feature dispatch all executed in a real frame. What that supports is that the ring is still drawn in the foreground;
  whether every corner now reads exactly like Blockbench is the visual check the reader still has to make - and it is precisely
  why the state was moved back to vanilla's own instead of tuned by hand.

### 24.8 The startup crash this round also had to fix

The `GuiRendererMixin` that registers the display editor's and the attachment screen's picture-in-picture renderers shadowed
`GuiRenderer.pictureInPictureRenderers`. NeoForge **patches that class**: the field is
`pictureInPictureRendererPools` (`Map<Class<?>, PictureInPictureRendererPool<?>>`) and the constructor takes NeoForge's own
`PictureInPictureRendererRegistration` list, so the shadow could not apply and the NeoForge client died during startup with
`@Shadow field pictureInPictureRenderers was not located`. Fixed by using each loader's own mechanism:

* **Fabric**: the mixin moved to the Fabric source set and to `arg_weaponry.fabric.mixins.json`, where vanilla's map is still the
  vanilla field.
* **NeoForge**: `NeoForgeClientSetup` registers the same two renderer classes through
  `RegisterPictureInPictureRenderersEvent#register`, that loader's supported extension point; the mixin does not load there at all.

No attachment, optical or connector code changed for this.

### 24.9 Remaining limitations

1. **The ring is composited after the hand stage**, so it also paints over the screen-effect overlay (the fire/lava overlay) and
   the debug 3D crosshair for the frames in which an optic is being aimed through. The HUD crosshair is unaffected, because the GUI
   pass runs later.
2. **The ring ignores the optic's own depth**, by construction. A ring authored *inside* the tube would therefore still be drawn
   over the front of the tube instead of being hidden by it - the price of the guarantee that the bezel can never be erased by the
   punch.
3. **One ring group per optic**, as before: `aperture_ring_bone` names a single subtree.
4. **One depth clear per aiming frame.** That is the whole added cost; all lifted rings share the one pass, the one clear and the
   one storage.
5. **Backend coverage.** Verified on the Vulkan backend with the run above. The pass uses only engine-level calls
   (`createCommandEncoder`, `clearDepthTexture`, `createRenderPass`, `bindDefaultUniforms`, `renderAllFeatures`) in the same shapes
   vanilla's own hand pass uses, with a format vanilla's render targets use, so nothing here is backend specific - but the OpenGL
   backend was not exercised in this round.
## 25. The `glow` reticle option: an illuminated dot without a shader

### 25.1 What was asked, and what was there

A creator writes:

```json
{
  "feature_type": "reticle",
  "reticle_overlay": "textures/gui/crosshairs/sight_reticles/red_dot_scope.png",
  "overlay_bone": "reticle",
  "glow": true
}
```

Before this round the key was unknown: `ReticleOverlayFeature.KEYS` did not list it, so the loader reported it as an unknown
property and the quad was drawn exactly like a printed reticle. Two consequences were visible in game: the dot was drawn with
`entity_translucent` (a *lit* pipeline - it samples the lightmap, so a dark room makes a dark dot), and it was submitted at the
default order `0`, i.e. in the same drain as the optic's lens artwork, so a translucent pane blended over it.

### 25.2 The data

* `BoneOverlayFeature#glow()` is a **default** method returning `false`, so the renderer can ask any overlay whether it is
  illuminated without knowing which `feature_type` produced it - the same rule the interface already follows for the bone, the
  texture, the size and the parallax. `ScopeViewFeature` is untouched and answers `false`.
* `ReticleOverlayFeature` gains a `glow` component, `"glow"` in `KEYS`, a parse branch that mirrors `parallax` (a non-boolean
  warns once and falls back to `false`) and a five-argument convenience constructor so every existing caller and test keeps
  compiling. Absent key: `false`, no finding - a definition written before this round behaves identically.
* The feature is **not** network state: a definition is parsed on both sides from the content pack, and the only thing the
  attachment protocol carries is the installed id/slot tree (`AttachmentStateCodecs`). There was therefore nothing to add to a
  codec, and no packet changed.

### 25.3 The pipeline

`AttachmentRenderTypes.glow(texture)` memoizes `RenderTypes.entityTranslucentEmissive(texture)` per texture, with the same
one-line fallback policy `overlay(...)` already uses: if a backend cannot build the emissive type, the ordinary translucent
overlay is returned and one diagnostic is logged, so a missing optimisation never removes the reticle. That factory is vanilla's
own `ENTITY_TRANSLUCENT_EMISSIVE`: `core/entity` with the `EMISSIVE` define, translucent blending, `OIT_ENTITY_EMISSIVE`, **no
lightmap** and no depth write. No shader file, no `RenderPipeline` of our own, no Iris/Optimum-specific code - which is what
keeps the dot working under a shader pack and on a non-OpenGL backend.

### 25.4 The two ordering decisions

Both are values in the new pure class `ReticleGlow`, and both are asserted headlessly (`ReticleGlowTest`), for the same reason
`ScopeLensState` exists: a test can hold `100 > 0`, it cannot hold a `RenderType`.

* **`ReticleGlow.ORDER = 100`.** `SubmitNodeStorage` keeps one `SubmitNodeCollection` per submit order and drains them in
  ascending key order (`Int2ObjectAVLTreeMap`), so a glowing reticle is drained after the optic's own geometry and after every
  overlay submitted at `0` - the glass, the `scope_view` mask, the lens artwork, a second reticle. This is the structural answer
  to "the dot appears behind the glass": it is no longer in the same drain as the glass.
* **`ReticleGlow.DEPTH_OFFSET = 0.1F`** model units, against `BoneOverlayQuad.DEPTH_OFFSET = 0.02F` for an ordinary overlay.
  Same geometry, same bone, same parallax; only the plane moves a little further toward the eye, which clears the plate's own
  thickness and thin authored detail printed on it instead of z-fighting with it. `BoneOverlayRenderer.submit` therefore takes
  the offset from the feature now instead of reading one constant.

### 25.5 What was checked

`:common:compileTestJava` and `:common:test --tests 'com.arg_studios.arg_weaponry.attachment.*'` - `ReticleGlowTest` (4 cases:
drawn after the optic, in front of the plate but still inside the optic, only the reticle can ask for a glow, a lens mask never
glows) and `ReticleOverlayFeatureTest` (+3: absent key is `false` with no finding, explicit `true` is accepted with no finding, a
malformed value warns once and falls back to `false`). The shipped Reflex Sight loads cleanly with `"glow": true`, which
`ShippedAttachmentRegistrationTest` already asserts for every shipped definition.

### 25.6 Remaining limitations

1. **Depth is still tested.** An opaque plate genuinely *in front* of the dot by more than the offset still occludes it - that is
   the same documented trade-off as the mask (§19.13): the renderer does not delete occlusion to force an artist's intent. The
   fix for such a model is content-side (make the pane transparent, or move the reticle bone in Blockbench).
2. **The emissive flag belongs to the pipeline**, so a shader pack that replaces `entity_translucent_emissive` with its own
   lighting model may draw the dot shaded. That is a property of the pack, not something this mod can or should override.
3. **Verified by build and unit tests only.** The visual claims (bright in a dark room, dot in front of the glass) need an
   in-game pass; this environment cannot create the GL backend.


## 26. `reticle_visibility`: the dot is the sight picture, so it follows the aim

### 26.1 What was asked, and what was there

A `reticle` overlay was drawn at full strength at every aim progress: `ScopeRenderer.alphaFor` returned `1.0` for anything
that was not a `scope_view` mask, so a red dot hung on the glass while the weapon sat at the hip and, in third person, on a
part the player looks at from the side. The aim state was already threaded all the way to the quad, so no input, networking or
new state was needed - only a policy.

### 26.2 Where the aim state already lives

* `client/aiming/WeaponAiming` owns it: `easedProgress(partialTick)` returns the **eased 0..1** transition (0 = hip, 1 = full
  ADS), `isAiming()` returns a boolean, and the value is smoothed across frames by the existing controller.
* `client/render/FirstPersonWeaponPass` computes `scopeAimProgress = hand == MAIN_HAND ? WeaponAiming.easedProgress(t)
  : 0.0F` and passes it into `WeaponRenderer.submitFirstPerson(...)`.
* `WeaponRenderer.Materials.scopeAimProgress()` carries it to `AttachmentRenderer.submitAtBone(..., aimProgress)`, which
  threads it through `submitAttachment` and `submitBone` and into `ScopeRenderer.alphaFor(feature, aimProgress)` - the exact
  call that decides the quad's alpha. The off-hand is already reported as `0.0F`.
* Static draws (`WeaponRenderer.submitStatic`, used for third person, dropped items, item frames and GUI item models) build
  their materials with `0.0F`, deliberately: this is the same rule that already keeps the `scope_view` mask out of those draws.

### 26.3 The change, in three places

1. **Data.** New pure enum `ReticleVisibility` (`aiming_only`, `always`, `DEFAULT = AIMING_ONLY`, tolerant `lookup`).
   `ReticleOverlayFeature` gains a `visibility` component and the `"reticle_visibility"` key in `KEYS`; the parser mirrors
   `glow` (missing → default, no finding; unusable → one warning and the default). `BoneOverlayFeature#aimingOnly()` is a new
   **default** method returning `false`, overridden by the reticle, so the renderer still never switches on a `feature_type`
   and `ScopeViewFeature` is untouched. Two convenience constructors (the pre-`glow` five-argument shape and the
   `glow` six-argument one) keep every existing caller and test compiling.
2. **Policy.** `ScopeRenderer.alphaFor` now returns the clamped aim progress for the mask **and** for any overlay that is
   aiming-only, and `1.0` for everything else. Because the quad is a translucent, vertex-coloured one, that alpha *is* the
   fade: no threshold, no second pipeline, no new render type. `AttachmentRenderer.submitBone` already skips a submission
   below `MIN_VISIBLE_ALPHA`, so at the hip the quad is not submitted at all.
3. **Docs.** `CONTENT_GUIDE.md` §5.3 documents the key (and §5.2.3's "a reticle is always drawn" note is corrected).

Nothing else changed: `glow` still selects the emissive type and the late submit order (`ReticleGlow`), the parallax and the
reference-plate offset are untouched, and `scope_view` / `scope_zooming` (`Aiming`) parse and render exactly as before.

### 26.4 Third person, other players, other attachments

* **First person** (the local player's main hand): the dot fades in with ADS and is absent otherwise - the requested
  behaviour.
* **Third person / static draws**: the aim progress there is `0.0F` by design, so an aiming-only reticle is not drawn - the
  same rule the scope mask already follows (§19.13), and the reason the dot cannot appear on another player's weapon, on a
  dropped weapon, in an item frame or on a GUI item icon.
* **Other players' held weapons** never reach the first-person pass at all, so they can never inherit the local player's aim.
* **Other attachments** are unaffected: the rule is asked of each overlay (`aimingOnly()`), not of the attachment, and a
  definition with `"always"` keeps the old behaviour bit-for-bit.

### 26.5 Tests

`:common:test --tests 'com.arg_studios.arg_weaponry.attachment.*'` - `ScopeRendererTest` rewritten for the new rule
(`aReticleFadesInWithTheAimByDefault`, `aReticleThatAsksToAlwaysBeDrawnIgnoresTheAim`, and the threshold case now asserts the
hip is *not* submitted), `ReticleOverlayFeatureTest` +5 (absent key → default with no finding, explicit `always`, case and
whitespace tolerance, unknown value warns once and falls back, non-string value treated as missing), `ReticleGlowTest` +1 (a
glowing reticle is still aiming-only). Builds: `:common:compileTestJava`, `:fabric:jar`, `:neoforge:jar`.

### 26.6 Remaining limitation

The fade uses the aim progress only, so a definition with `"always"` cannot fade. That is deliberate: it is the old
behaviour, and "belongs to the optic at all times" has to mean exactly that.

## 27. Muzzle attachments: a data-driven `muzzles` feature, and the conditional `sound` feature it needed

### 27.1 What the investigation found

* **Loading.** `AttachmentDefinitionLoader` scans `weapons_registry/attachments/**`, `AttachmentDefinitionParser` reads
  `attachment_name`/`attachment_id`/`type`/`attachment_category`/`attachment_groups`+`attachment_tag_groups`/
  `advanced_features`/`display`, and `AttachmentDefinition` keeps the typed result. Nothing enumerates categories.
* **Categories are data.** `AttachmentCategory` is a validated string record with five *defaults* (`scope`, `magazine`,
  `underbarrel`, `barrel`, `muzzle`) used only for screen ordering; `AttachmentCategories` collects whatever the registry
  holds. There is no per-category branch and no registration step for a creator.
* **Groups are data too.** A weapon's `supported_attachment_tag_groups` is read by `WeaponAttachmentCompatibility.of(...)`
  from the retained document and becomes the `AttachmentCompatibilityPolicy` the authority enforces;
  `AttachmentCompatibility.evaluate` is the one rule (policy acceptance **or** category == connector slot name).
* **Installed state.** `AttachmentStorage.tree(stack)` reads the synced component; `AttachmentTree` is immutable and only the
  server writes it (`AttachmentService`/`AttachmentAuthority`).
* **Rendering.** `AttachmentRenderer` draws an installed attachment from its `display` document at the weapon's `am_*`
  connector. **The suppressor's display document pointed at the reflex sight's model and atlas**, so a fitted suppressor
  would have rendered as a red dot; that content bug is fixed here.
* **Features.** `AttachmentFeatures` maps `feature_type` to a parser; consumers ask the typed feature, never the type
  string. `muzzles` was **not registered**, so the shipped suppressor warned "unknown feature type" and did nothing.
* **Firing.** `WeaponFireService.shoot` is the only firing path (range, damage, trail, sound); the client reacts to the
  accepted shot in `WeaponFireInput.onAcceptedShot` (animation, sound, recoil, flash).
* **The `sound` advanced feature was content only.** `fire_sounds` and `when.supports_attachment_tag_groups` existed in the
  shipped DMR document and in **no Java class**; `supports_attachment_tag_groups` had no implemented semantics, so this round
  defines and documents the one it now has.
* **No spread outside shotguns.** `spread` exists only as `shotgun_damage.spread`, so `spread_multiplier` applies there -
  the one place a spread value exists in this build.

### 27.2 What was implemented

1. **`MuzzleFeature`** (`attachment/definition/feature/MuzzleFeature.java`, registered in `AttachmentFeatures`): parses
   `suppressor`, `show_muzzle_flash`, `use_suppressor_sound`, `tracers.visible` and the four `modifiers.*`; every property is
   optional and every malformed value is reported once and replaced by the documented default. `FeatureContext` gained
   `nested(property)`, so a finding points at `$.advanced_features[0].modifiers.damage_multiplier`.
2. **`MuzzleProfile`** (pure): the *effective* values folded from the installed features. Flags combine defensively (a device
   that silences silences, one that hides the flash hides it) and multipliers multiply, so each device contributes exactly
   once. `NONE` is the identity; `damage(...)`/`range(...)`/`spread(...)`/`recoil(...)` apply a factor once.
3. **`MuzzleProfiles`**: reads a stack's tree plus the registry into a profile, and exposes the **equipped groups** (every
   `attachment_tag_groups` entry of every installed attachment, at every depth). No cache: an install or a removal is a
   component write, so the next shot already sees it.
4. **`FireSoundRules`**: parses the weapon's `sound` feature (`fire_sounds[]`, `sound`/`sounds`, `volume`,
   `randomized_pitch`, `when.supports_attachment_tag_groups`) from the retained document; the first matching rule wins.
5. **`FiringSoundSelection`**: the single policy both sides use - a conditional rule that matches, else the classic
   `fire_suppressed` key while a silencer is fitted and asks for a suppressor sound, else the normal `fire`. One selection,
   one playback, normal sound always the fallback.
6. **Wiring**: `WeaponFireService` resolves the profile once per shot and applies damage, range, shotgun spread, shotgun
   pellet range and tracer visibility; `BulletTrailBroadcast.onShot(..., tracersVisible)` skips the packet entirely when
   tracers are hidden; `WeaponSoundBroadcast.shot(..., profile, groups)` and `WeaponActionSounds.shot(...)` select and play
   one sound through the new `WeaponAudio.playWorld(definition, key, set)` overload; `MuzzleFlash.onAcceptedShot` returns
   early when the fitted device hides the flash; `WeaponRecoil.onAcceptedShot` scales the profile once through the new
   `RecoilProfile.scaled(factor)`.
7. **Content**: the suppressor display document now names its own model and atlas
   (`attachments/muzzle/arg_suppressor`).

No code reads `attachment_category`: the `muzzle` category is only a default used for ordering and for the category icon that
already existed, and a `tactical_device` or `custom_barrel` attachment with the same feature behaves identically.

### 27.3 Files

* New: `attachment/definition/feature/MuzzleFeature.java`, `attachment/muzzle/MuzzleProfile.java`,
  `attachment/muzzle/MuzzleProfiles.java`, `weapon/audio/FireSoundRules.java`, `weapon/audio/FiringSoundSelection.java`.
* Changed: `AttachmentFeatures`, `FeatureContext`, `WeaponFireService`, `BulletTrailBroadcast`, `WeaponSoundBroadcast`,
  `WeaponActionSounds`, `WeaponAudio`, `MuzzleFlash`, `WeaponRecoil`, `RecoilProfile`,
  `display/attachments/muzzles/arg_suppressor.json`, `CONTENT_GUIDE.md` (§5.7, §5.8).
* Tests: new `MuzzleFeatureTest` (7), `MuzzleProfileTest` (3), `MuzzleProfilesTest` (3), `FiringSoundSelectionTest` (7);
  `AttachmentConnectorPairingTest` scoped to the optic, because the pack now ships a second attachment that is legitimately
  refused on the optic's connector.

### 27.4 Verification

`:common:test --tests 'com.arg_studios.arg_weaponry.attachment.*' --tests 'com.arg_studios.arg_weaponry.weapon.audio.*'` -
**397 tests, 6 failures**, all six pre-existing and unrelated (a stale file-identity expectation, three DMR-scope texture
paths, and the two `ShippedWeaponEquipSoundTest` cases whose resource is not on the test classpath). The wider
`weapon.*`/`client.recoil.*` run - **1173 tests, 17 failures** - is the same pre-existing content set (`ak74m.json` drift,
shotgun cube geometry, missing shipped files); `RecoilProfileTest` (21) and every muzzle test pass.
`:fabric:jar` and `:neoforge:jar` both **BUILD SUCCESSFUL**, so both loaders carry the same common code.

### 27.5 Remaining limitations

1. **Verified by build and unit tests only.** The visual and audible claims need an in-game pass; this environment cannot run
   the client.
2. **`spread_multiplier` has one consumer** (the shotgun pattern): a rifle shot is exactly along the view vector in this
   build, so the multiplier has nothing to scale there.
3. **`randomized_pitch` is interpreted**: values above `1` are percentages (`5.0` = ±5 %), values in `0..1` are fractions;
   `volume` is clamped to the engine's `2.0`.
4. **The `when` condition supports one key.** `supports_attachment_tag_groups` is implemented (string or array); any other
   condition key is ignored, so such an entry applies whenever it is read. Documented rather than silently claimed.
5. **One muzzle device in practice.** Two features would fold multiplicatively - defined and tested - but the authority
   allows a single attachment per connector.

## 28. Attachment muzzle-flash bones, and the real cause of the "suppressed shot from a plain muzzle" defect

### 28.1 Part 1 — what the investigation found

* `WeaponDefinition.MuzzleFlash` holds the flash configuration (`enabled`, `bones`, texture, size, sprite grid, duration) and
  `MuzzleFlashAttachment` filters the configured names against the weapon's model and picks one per shot - the multi-bone
  rule that had to be reused, not re-implemented.
* `MuzzleFlash` (client) records one `Active` per accepted shot; `WeaponRenderer` turns each into a flash draw (sprite frame,
  pipeline, size) and submits the quad **inside the weapon bone's frame** while walking the weapon model. A bone name that
  exists only in an attachment model could therefore never receive a flash.
* The attachment walk (`AttachmentRenderer.submitBone`) already stands on every attachment bone with the fully transformed
  pose: the mount (`ConnectorTransform.mountPlacement`), the connector alignment and every authored transform above the bone.
  That is exactly the frame a flash needs, and it was the missing seam.

### 28.2 Part 1 — what was implemented

1. **Data.** `MuzzleFeature` gained `muzzleFlashBones`, parsed from `use_muzzle_flash_bone` (one name) and `bones` (array,
   merged, deduplicated, capped at `MAX_FLASH_BONES = 10` with one warning), every invalid entry reported and ignored.
   `MuzzleProfile` folds it (the first device that claims a bone owns it) and exposes `overridesFlashBones()`.
2. **Resolution.** New `AttachmentMuzzleFlash.resolve(tree, registry, models, random)` walks the installs, skips installs whose
   definition is gone or whose feature claims nothing, filters the claimed names against **that attachment's** model with
   `MuzzleFlashAttachment.present`, and returns `Plan(path, bone)` with the slot path so the owning walk can draw it. Every
   "no" is `Plan.NONE`, i.e. the weapon's own configuration.
3. **State.** `MuzzleFlash.Active`/`MuzzleFlashState.Flash` carry the path, and `MuzzleFlash.onAcceptedShot` asks the resolver
   *before* it looks at the weapon model, so the weapon's list is a fallback and never a second flash.
4. **Rendering.** The quad writer moved out of `WeaponRenderer` into the new public `MuzzleFlashDraw` (path, bone, frame,
   pipeline, size) with `submit(...)`; the weapon walk submits only draws whose path is empty, and
   `AttachmentRenderer.submitBone` submits the ones whose path is the attachment being drawn. The pose is the one the bone's
   geometry was drawn with, so the flash inherits the connector and the hierarchy, and the two walks are mutually exclusive by
   construction.

### 28.3 Part 2 — the root cause

Two independent defects produced the report:

1. **Content (the trigger).** The shipped DMR gated its suppressed sample on `arg_muzzle_default`, a group **every** muzzle
   device declares (the suppressor simply declares it too). The engine follows the documented priority - a matching
   conditional rule first - so a plain muzzle brake matched the rule and the silenced recording played. Fixed by gating the
   sample on `arg_suppressors_default` (suppressor-only), which the engine already evaluates against the **fitted**
   attachments, and by documenting the trap.
2. **Engine (the latent one).** `MuzzleProfile` folded `suppressor` and `use_suppressor_sound` as two independent ORs across
   devices, so `prefersSuppressedSound()` could become true from a *pair* of devices where neither was both (a silencer with
   `use_suppressor_sound: false` plus a brake that asks for it). It is now folded **per device**:
   `prefersSuppressedSound || (feature.suppressor() && feature.useSuppressorSound())`, and the record exposes that single
   value. The classic-key path is therefore reachable only when one device is genuinely both.

The priority is unchanged and single-valued: matching conditional rule → classic suppressed key (silencer that asks for it)
→ normal shot. One `Selection` is produced per shot, so two sounds can never be played.

### 28.4 Files

* New: `attachment/client/render/AttachmentMuzzleFlash.java`, `client/render/MuzzleFlashDraw.java`.
* Changed: `MuzzleFeature`, `MuzzleProfile`, `MuzzleFlash`, `MuzzleFlashState`, `WeaponRenderer` (draw type, per-walk filter,
  flash list handed to the attachment walk), `AttachmentRenderer` (flash draws on attachment bones),
  `weapons_registry/weapons/dmrs/m100_dmr.json` (suppressor group in the sound rule), `CONTENT_GUIDE.md` (§5.7 flash override,
  §5.8 group-vs-category warning).
* Tests: new `AttachmentMuzzleFlashTest` (5), `MuzzleFeatureTest` +4 (single key, merge/dedupe, ten-bone cap, broken entries),
  `MuzzleProfileTest` +2 (flash bones, per-device pairing), `FiringSoundSelectionTest` +6 (cases A-E, group specificity),
  `MuzzleFlashStateTest` updated for the path.

### 28.5 Verification

`:common:test --tests '…attachment.*' --tests '…weapon.audio.*' --tests '…client.render.*'` - **438 tests, 6 failures**, all
six pre-existing and unrelated (`AttachmentRegistryTest`'s stale identity expectation, three DMR-scope texture paths, two
`ShippedWeaponEquipSoundTest` cases). The muzzle suites: `AttachmentMuzzleFlashTest` 5/5, `MuzzleFeatureTest` 11/11,
`MuzzleProfileTest` 5/5, `FiringSoundSelectionTest` 13/13, `MuzzleFlashStateTest` 10/10.
`:fabric:jar` and `:neoforge:jar` both **BUILD SUCCESSFUL**.

### 28.6 Remaining limitations

1. **Verified by build and unit tests only.** The pixel and audio claims need an in-game pass; this environment cannot run a
   client. What *is* pinned is the decision: which walk owns the flash, which bone, and which sound.
2. **One device owns the flash.** With two devices claiming bones the first install (shallowest) wins; the authority allows one
   attachment per connector anyway.
3. **A conditional rule is still a rule.** A pack that gates a sample on a shared group will still hear that sample with a
   plain device - that is the documented, established meaning of the condition, and the fix is content, not a silent override.
4. **`bones` is capped at ten**, the same bound the weapon schema documents; extras are reported and ignored.




---

## 30. Grip pose: why the support hand did not move, and the two fixes

### 30.1 Symptom

With the grip installed and every JSON, asset and tag group verified, the first-person support hand stayed exactly where the
idle clip put it. Nothing threw, nothing failed to build, and every unit test passed.

### 30.2 The render path, traced end to end

| Step | Call | Result on the failing build |
| --- | --- | --- |
| 1 | `FirstPersonWeaponPass#submitHand` -> `FirstPersonVisualWeapons.poseFor(hand, partial)` -> `VisualWeapons#poseFor` | called every frame |
| 2 | `VisualWeapon#poseFor(ammo, partial)` -> `animator.poseFor(...)` then `gripPose.apply(pose, **stack**, ...)` | called, pose non-empty |
| 3 | `GripPoseRuntime#apply` -> `AttachmentStorage.tree(stack)` -> `GripPosePlan.resolve` | **plan = NONE, tree empty** |
| 4 | `GripPoseBlend#advance(..., plan.isActive(), ...)` | weight stays `0.0` |
| 5 | `GripPoseRuntime` returns `pose` untouched | no overlay at all |
| 6 | `WeaponRenderer#submitFirstPerson(..., pose, ...)` -> `submitBone` -> `AnimatedBoneTransform.poseFor/apply` | correct bone, correct transform |
| 7 | `PlayerArmRig.submit(armRig, LEFT, bone, poseStack, ...)` inside that stack | arm drawn *inside* the bone transform |

Steps 5-7 were never the problem: the arm renderer has no pose of its own. `PlayerArmRig` is submitted inside the pose
stack `AnimatedBoneTransform#apply` just built for the arm bone, so any translation or rotation that reaches `submitBone`
reaches the visible arm. The break was at step 3, before the pose was ever built.

### 30.3 Root cause 1 - the pose read the adoption snapshot, not the held stack

`VisualWeapon` owns a **snapshot** `ItemStack` taken when the weapon was adopted, and `VisualWeapons#active` deliberately does
not re-adopt when the live stack changes (a holster draws the outgoing weapon while the hand already holds the incoming one).
`grip_pose` is the only pose layer whose input is *installed attachments*, so reading the snapshot meant: install a grip in
the attachment screen and the tree the pose resolved against still contained no grip. `GripPosePlan.resolve` returned `NONE`,
the blend weight never left `0.0`, and `GripPoseRuntime` returned the animation pose unchanged. The hand was not "drawn from a
different pose" - no grip pose was ever computed.

**Fix.** `VisualWeapons#poseFor(hand, partialTick)` now passes the hand's live stack and `VisualWeapon#poseFor` gained a
three-argument overload (`poseFor(ammo, partial, liveStack)`); the two-argument form delegates with the snapshot, so every
other caller is unchanged. The snapshot still drives everything it was meant to (the weapon identity being drawn); only the
attachment-derived pose reads the live stack.

### 30.4 Root cause 2 - the arm bone was chosen without the renderer's own criterion

`GripPoseRuntime#supportArmBone` returned the first bone whose name resolved to the LEFT arm, in `bonesByName()` iteration
order. The renderer draws the player's arm at a bone that satisfies **two** conditions together - `armSideOf(name) == LEFT`
**and** `carriesCubeGeometry(bone)`. A rig that also contains a left-named locator, IK target or empty parent (the usual
Bedrock layout) would therefore have received the placement on a bone nobody draws: the pose would be built, blended to
weight `1.0`, and be invisible.

**Fix.** `supportArmBone` now walks `bonesInOrder()` and returns the first LEFT bone that carries cube geometry, falling back
to the first LEFT bone only for the override path (which needs nothing but a name). It mirrors `WeaponRenderer#submitBone`
exactly, so the bone the pose writes and the bone the arm is drawn at are the same bone by construction.

### 30.5 Diagnostics left in place

`GripPoseRuntime#report` prints **once per state change**, not per frame:

* `grip pose: plan=IK path='…' locator='hand_grip' weight=0.874 arm=[left_hand]` - the plan resolved and what it moves.
* `grip pose: ik target=(x, y, z) original=(x, y, z) offset=(x, y, z) arm='left_hand'` - the resolved locator position, the
  arm bone's position before the overlay, and the delta between them. Zero offset with a non-zero weight means the locator
  happens to sit on the arm; a huge offset is clamped and reported.
* `grip pose: plan=IK path='…' locator='hand_grip' -> nothing applied (locator, model or arm bone unresolved)` - a warning.
  This is the line that would have named root cause 1 and 2 immediately, so it is now permanent.

### 30.6 Verification

`:common:compileJava` clean; `:common:test --tests '*GripPose*' --tests '*WeaponPoseLayers*' --tests '*AnimatedBoneTransform*'`
passing; `:fabric:jar` and `:neoforge:jar` **BUILD SUCCESSFUL**. The visible motion itself still needs the in-game pass - what
is proven here is that a resolved plan now produces a `left_hand` entry with a non-zero offset and that the renderer draws the
arm inside that transform.

## 31. Grip pose, part 2: the base hands over instead of displacing the animation

### 31.1 What the in-game evidence said

The authorised development run of the in-game harness (`-Darg_weaponry.grip_verify=true`) printed the values the renderer
consumed, frame by frame. During the shipped reload and inspection the composed support arm was the authored frame
translated by a **constant 2.691 model units** (`|shift| = 2.6910`, `shiftErr = 0` on every frame). The authored motion was
therefore reaching the arm, but its whole path was displaced: the hand reached 2.691 units to the side of the magazine the
reload clip is authored to grab, which is what made the reload and the inspection stop looking like the animations the pack
ships. The same measurement after the fix shows `|shift| = 0.0000` on every moving frame and `2.691` only on the frames the
clip holds at rest.

### 31.2 The root cause

The composition added one constant locator offset to every authored arm frame (`base + weight * (authored - reference)`).
That is correct for a *delta* authored against a moving reference, but the shipped clips are authored as **poses**: the value
that puts the hand on the magazine *is* the absolute channel. Adding a constant to it moves the pose instead of refining it.

### 31.3 The fix: the base yields to the authored frame

`ArmPoseComposition#composeBone` now evaluates how far the authored channel has deliberately moved away from the rest pose
and lets the locator offset *yield* in proportion (`deviation` + `yieldWeight`, a smoothstep with a dead zone). The offset is
what fades, never the authored motion:

* authored at rest -> the locator base is drawn (the hand on the `hand_grip` locator);
* authored away from rest -> the authored frame is drawn exactly, so reload, inspect, fire, draw, holster, melee and the
  attachment-screen clips look the same with and without an attachment;
* in between -> the authored frame carries a fading part of the grip, continuously (zero velocity at both ends), so the hand
  leaves and rejoins the locator along the animation's own curve.

The hand-over is per bone and per channel, so both arms stay independent (`left_hand` is the placed arm, `right_hand` keeps
its own base), and it is driven by the authored value, so no per-animation configuration is needed. Authored scale is now
drawn as authored instead of being replaced by the rest scale; an intentional `(1, 1.5, 1)` survives, and so does any
deliberate stretch.

### 31.4 Two further defects fixed in the same pass

* **Ownership sampled at the wrong clip time.** `WeaponViewController#influence(double)` takes *seconds*, but the grip
  composition was handed the raw partial tick. The clip controller caps a sampling offset, so the two answers could differ by
  that cap; next to a track edge the ownership of a frame whose pose is mid-animation was read as "no ownership" and the arm
  fell back to the grip base for one frame. `influenceAtPartialTick(float)` now converts the same way `poseFor` does, and
  `VisualWeapon` uses it.
* **The attachment screen cut between its clips.** Start -> Loop, Loop -> End (and any slot pose) now cross-fade over 0.12 s
  through the existing `WeaponTransition`, and the closing clip hands the arm back to the *authored* gameplay pose through the
  same fade (`FirstPersonVisualWeapons#rawPoseFor`), so the blend happens before the single grip composition instead of
  doubling it.

### 31.5 Evidence

In-game (one authorised Fabric development client launch, quick-play, `-PargGripVerify=true`), shipped M100 + shipped
skeleton grip, `left_hand` composed channels:

| stage | authored position | composed position | `|shift|` |
| --- | --- | --- | --- |
| idle | `(0.404, -1.027, 0.767)` | `(-0.997, -3.169, 1.596)` | 2.6910 (the locator base) |
| reload, moving | `(-1.038, -6.155, 9.145)` | `(-1.038, -6.155, 9.145)` | 0.0000 (the authored frame) |
| reload, end | `(0.404, -1.027, 0.767)` | `(-0.997, -3.169, 1.596)` | 2.6910 (back on the locator) |
| inspect, moving | `(-0.131, -6.025, 8.083)` | `(-0.131, -6.025, 8.083)` | 0.0000 |
| screen start/loop/end | authored | identical to authored | 0.0000 |

Composed scale was `(1.000, 1.500, 1.000)` on every printed frame, and the composed rotation equalled the authored rotation
on the moving frames. `GripAuthoredBehaviourTest` pins the same contract headlessly (reload, inspect, idle, endpoints, scale,
both arms, continuity), and the existing arm, grip, transition and screen-sequence tests were rewritten to state it.

### 31.6 What is not verified

* The visual smoothness of the hand-over was not watched: the session is Wayland and no screenshot or input tool reaches the
  game window, so only the numeric values the harness printed are evidence.
* `WeaponAnimationController.java` was found empty in the working tree (an interrupted write from the previous session) and
  was restored from the last checkpoint before anything else was done; every result above is from the restored file.

## 32. The attachment screen sequence: why it snapped, and the timeline that replaced it

### 32.1 The root cause (measured, not assumed)

The screen plays Start and End **once**, and both clips ship with `"loop": true`. The controller honoured that override in
its clock, but **the sampler did not**: `AnimationSampler.sample(animation, time)` re-resolved the time through
`AnimationTime.resolve(animation, time)`, which reads the clip's *own* `loop` property. The clock clamped at the clip length
while the sample wrapped that length back to `0.0`, so the last drawn frame of each one-shot clip was its **first** frame.

Measured on the shipped M100 clips (`AttachmentScreenTransitionProbeTest`, since removed):

| boundary | frame before | frame at the boundary | step |
| --- | --- | --- | --- |
| Start -> Loop | `ct=0.367`, hand `(0.40, -29.31, 0.77)` | `ct=0.009`, hand `(-1.00, -3.17, 1.60)` | **26.192 units** |
| End -> hand-off | `ct=0.500`, hand `(-1.00, -3.17, 1.60)` | `ct=0.017`, hand `(0.40, -29.31, 0.77)` | **26.192 units** |

Because the cross-fade starts from the last drawn pose, that wrap was then *carried into* the next clip: the hand-off slid
from the inspection height back to gameplay at 1.5-6.0 units per frame. The loop clip was unaffected (override `LOOP` equals
the data), and the gameplay controller passes no override, which is why only these clips misbehaved.

### 32.2 The fix

1. **The mode the clip is played with is the mode the sample is resolved with.** `AnimationTime.resolve(animation, t, mode)`
   and `AnimationSampler.sample(animation, t, mode)` were added; `WeaponAnimationController.poseAt`, `currentPose` and
   `sampledTime` pass their own `effectiveLoopMode()`. The two-argument forms still resolve with the animation's own setting,
   so no caller that does not use an override changes behaviour. After the fix the same probe reports **step 0.000** at both
   boundaries, with `ct=0.375` and `ct=0.500` (the final frames) held.
2. **The sequence itself moved into a pure object**, `AttachmentScreenTimeline`: Start once (fading in from the gameplay pose
   on the first frame), cross-fade into Loop, loop without restarting, cross-fade into End - including a close during Start,
   Loop or a slot pose - then fade the last screen pose into the **current** gameplay pose, which the caller supplies on every
   frame. `AttachmentScreenVisuals` is now only the Minecraft-facing half (weapon, cache resolution, partial tick in seconds).
3. **The coverage of both clips is reported during a fade**, so a channel only the outgoing clip keys cannot be pulled back
   to the grip base mid-transition.
4. **`playSlot` never restarts the clip that is already playing**, closing without an End clip hands the arm back through the
   fade instead of cutting, and a weapon that authors no Start begins on the loop (none at all stays inactive).

No JSON, no new animation engine: the timeline uses the existing `WeaponAnimationController` and `WeaponTransition`.

### 32.3 Verification

`AttachmentScreenTransitionTest` (headless, shipped M100 clips, 7 tests): Start->Loop, Loop->End, End->gameplay hand-off,
close during Start, position/rotation/scale continuity on every rendered frame, no restart on a repeated selection, missing
clips, and the root-cause regression (a `loop: true` clip played ONCE holds its final frame a fraction of a tick later).
Full common suite: 2239 tests, 31 failed - the same pre-existing shipped-content failures listed in section 31 (missing
`dmrs/ak74m.json`, emptied example JSONs, HUD/shotgun expectations); no arm, grip, screen or animation test fails.
`:fabric:jar` and `:neoforge:jar` build successfully. No Minecraft launch was performed for this round.

## 33. Attachment screen locomotion: walking, sprinting and the dedicated jump clips

### 33.1 What already existed, and what it gave us

* **Movement is one projection.** `PlayerLocomotion.sample(LocalPlayer, delta, actionOwned)` projects the player through
  `LocomotionStabilizer` into a pure `MovementState` (forward/right, sprint, airborne, intent, vertical velocity). The
  gameplay controllers each own a `MovementLayer` that turns that value into a gait (`walk_forward`, `walking`, `run`,
  `run_start`, `run_end`, ...) with its own state machine, direction blending, playback-rate scaling and phase.
* **The gait is a root-only layer.** Locomotion clips animate the weapon's master bone `base`; the gameplay controller composes
  them with `WeaponPoseLayers.overlay` when nothing else owns the pose, and with `WeaponPoseLayers.composeActionMovement`
  (additive on `base`) when an action owns it.
* **`MovementLayer` also has gameplay jump/land clips** (`jump_start`, `land`, `sprint_jump_start`, ...) which this screen
  must **not** use: they are authored for the gameplay pose, and the brief forbids them as fallbacks.
* **The screen** (`AttachmentScreenVisuals` -> `AttachmentScreenTimeline`) owns its own `WeaponAnimationController`, is fed
  in seconds, and hands the composed pose to the grip composition in `AttachmentScreenVisuals#poseFor`.

### 33.2 The architectural limits found

1. The screen pose path had no locomotion input at all: `poseFor` returned the timeline pose unchanged, so walking while the
   screen was open did not move the weapon at all.
2. `PlayerLocomotion` is a single stabiliser; a second caller sampling it in the same tick would have advanced the graces
   twice and let the two consumers disagree. It needed one projection per tick.
3. The screen's gait, started from phase zero, would disagree with the gameplay gait that keeps running underneath; closing
   the screen would then step the weapon root by that phase difference. `MovementLayer.timeline()/restore()` already exists
   for exactly this handover.

### 33.3 What was implemented

* `AttachmentScreenLocomotion` (pure, new): one reused `MovementLayer` plus one `WeaponAnimationController` for the three
  reserved jump clips, a `WeaponTransition` between them and a `GripPoseBlend` weight ramp. `compose(screen, offset)` adds
  the gait **additively on `base`** over the screen pose and then blends the jump pose over the result. The airborne flag and
  the vertical velocity are masked on the way into `MovementLayer`, so the gameplay jump/land clips can never play here.
  Jump life cycle: takeoff edge -> `jump_start` (once) -> `jump_loop` (loop) -> landing edge -> `jump_end` (once) -> fade to
  zero and the current gait. Missing clips degrade: no opener starts the loop, no loop holds the opener, no landing clip
  fades the layer out, no clips at all keeps the gait.
* `AttachmentScreenClips` gained the three reserved names, matched **by suffix** (`attachments_screen_jump_start` and
  `anim.model.attachments_screen_jump_start` both resolve) - no JSON, no configuration.
* `AttachmentScreenVisuals` binds the weapon's locomotion file and the three jump clips on `open`, advances both layers on
  `clientTick(delta, movement)`, composes locomotion over the timeline pose in `poseFor`, and unions the jump clip's coverage
  into `influence` so the grip composition sees the arm channels the jump moves. `carryLocomotionFrom(timeline)` continues
  the phase of the drawn weapon's own controller.
* `AttachmentClient` feeds the shared movement sample and carries the locomotion timeline on open; `PlayerLocomotion` gained
  `beginTick()` and a per-tick cache; `WeaponClientTick` calls it once per tick.
* The timeline, the grip locator, `ArmPoseComposition`, reload/inspect and the screen Start/Loop/End life cycle were **not**
  changed.

### 33.4 Measured transforms (temporary probe, shipped loop clip as the base)

| block | gait state | jump | weight | composed `base` x | support-hand y | scale |
| --- | --- | --- | --- | --- | --- | --- |
| still | STANDING | NONE | 0.00 | -17.84 (the screen pose) | -29.31 (the screen pose) | (1, 1.5, 1) |
| walk | WALKING | NONE | 0.00 | -1.84 (screen + 16 deg) | -29.31 | (1, 1.5, 1) |
| sprint | RUNNING | NONE | 0.00 | 78.16 | -29.31 | (1, 1.5, 1) |
| walk | WALKING | NONE | 0.00 | 14.16 | -29.31 | (1, 1.5, 1) |
| takeoff | WALKING | START | 1.00 | -9.84 (gait kept) | -20.00 (jump clip) | (1, 1.5, 1) |
| airborne | WALKING | LOOP | 1.00 | 6.16 | -20.00 | **(1, 2, 1)** authored stretch |
| land | WALKING | NONE | 0.00 | -17.84 | -29.31 | (1, 1.5, 1) |

The worst single-frame step across that whole sequence was **1.095 units** at 60 fps; the screen pose is returned
bit-for-bit when nothing moves, and the arms never left the screen pose during walking or sprinting.

### 33.5 Verification

`AttachmentScreenLocomotionTest` (8 tests, headless, the real layer over the shipped screen pose): walking composes over the
screen pose without replacing it, walking returns to zero, walk <-> sprint without restarting the clip, the full jump life
cycle, a jump during a walking transition, missing jump clips, the grip locator and both-arm independence, and the untouched
screen pose at rest. Full common suite: 2247 tests, 31 failed - the same pre-existing shipped-content failures listed in
section 31/32; no attachment, arm, grip, screen, locomotion or animation test fails. `:fabric:jar` and `:neoforge:jar` build
successfully. **No Minecraft launch was performed**: the feature is proven by measured transforms and tests, not observed in
game.

## 34. Attachment screen locomotion, part 2: idle/walk blending and sprint-as-faster-walk

### 34.1 What was measured before the change (temporary probe, since removed)

The composed root (`base`) relative to the screen pose, walking then releasing the keys:

```
walking  36.00 deg  ->  release  ->  14.00  ->  0.00
```

A **22 degree step in one tick and then a hard zero**: idle was literally "no locomotion pose", not a blended state.

Sprinting, same probe: the state machine went `PREPARE_RUNNING` -> `RUNNING`, the **`run` clip** took the root to a 120
degree pose, and `speedScale` stayed `1.00` (the stabiliser's reference already accounts for the sprint bonus, so the rate
never changes). A different animation swapped in, at the same speed - the opposite of what the screen wants.

### 34.2 Root causes

1. **The gait's weight came from `MovementLayer.weightAt`**, which multiplies the layer's weight by the *instantaneous* input
   magnitude. Releasing a key zeroes that magnitude in one tick, so the gait collapsed. The layer also deliberately produces
   **no pose at all** in its standing state, so once the state machine left the walk there was nothing left to fade out - the
   screen pose appeared in one frame.
2. **Sprint was delegated to the layer's sprint states**, which select `run_start`/`run`/`run_end`. The screen must not use
   them, and the rate stayed 1.0 because the sprint is already folded into the stabiliser's reference speed.
3. **The jump layer's coverage during its own cross-fade** reported only the incoming clip, so a channel only the outgoing
   clip keyed could lose its coverage mid-hand-over.

### 34.3 The changes (all inside `AttachmentScreenLocomotion`)

* **The screen owns the gait's blend.** `walkWeight` (`GripPoseBlend`) ramps in over `WALK_IN_SECONDS = 0.2` and out over
  `WALK_OUT_SECONDS = 0.25`, scaled by a *smoothed* input magnitude that is frozen while the player is not moving (two ramps
  multiplying made the first frame after release drop half the gait). The weight is interpolated across the tick, so a fade is
  a ramp and not a staircase. The layer keeps advancing every tick, so the phase never resets.
* **The outgoing gait holds its final pose.** When the layer stops producing a pose (its standing state) while the fade still
  has weight, the last sampled gait pose is held for the fade - the same rule a one-shot clip follows. A fresh walk-in can
  never resurrect an old pose because the hold only applies while the gait is *fading out*.
* **Sprint is the walk at a higher rate.** The state handed to `MovementLayer` masks `sprinting` and `sprintIntent`, and its
  `LocomotionIntent.speedScale` is multiplied by `SPRINT_RATE = 1.6`, which the layer smooths over its own
  `SPEED_SCALE_BLEND_SECONDS` and applies as the walk clock rate. `PREPARE_RUNNING`/`RUNNING` are therefore unreachable and
  no `run*` clip can play; the phase is preserved because only the rate changes.
* **The jump layer reports both clips while it cross-fades** (`outgoingJumpClip` + its time and hold flag), so the grip
  composition cannot drop a channel in the middle of a jump hand-over.
* `compose(null, ...)` returns `null`, so a closed screen can never leave a jump or gait pose behind.

### 34.4 Evidence after the change

| scenario | before | after |
| --- | --- | --- |
| walk -> idle (root steps) | 36 -> 14 -> **0** (22 deg/tick cliff) | 36 -> 16.8 -> 7.35 -> 2.86 -> 0.83 -> 0 (0.25 s settle) |
| worst frame, idle <-> walking | 7.29 deg (and a 22 deg tick cliff) | **3.33 deg** |
| sprint | `RUNNING`, `run` clip, speed 1.00 | `WALKING`, no run clip, speed 1.00 -> 1.38 -> 1.52 -> 1.57 -> 1.59 -> **1.60** |
| walking over Start / Loop / End | gait present | gait present on all three, arms untouched, screen clip name preserved |
| at rest | screen pose | screen pose, bit-for-bit |

### 34.5 Verification

`AttachmentScreenLocomotionTest` grew to 13 tests covering: walking composed over every screen clip and across their
Start->Loop->End transitions, the timeline kept running while walking, idle <-> walking without a step, walking returns to
exactly the screen pose, sprint accelerating the walk without a run clip or a phase reset, the full jump life cycle, jumping
from idle/walking/sprinting, landing during Jump Start and during Jump Loop, missing jump clips, the grip locator and both-arm
independence, closing the screen while moving or jumping, and the screen pose untouched at rest. Full common suite: 2253
tests, 31 failed - the same pre-existing shipped-content failures; no attachment, arm, grip, screen, locomotion, reload or
inspect test fails. `:fabric:jar` and `:neoforge:jar` build successfully. **No Minecraft launch was performed**, so the result
is measured and asserted, not observed in game.

## 35. Directional blending and simultaneous jump composition over the attachment screen

### 35.1 What was measured before the change (temporary probe, since removed)

Both defects were reproduced against the **shipped** directional clips (`walk_forward`, `walk_backward`, `walk_left`,
`walk_right`), composed over the shipped attachment-screen loop pose, three rendered frames per client tick (offsets `0`,
`0.34`, `0.67`). The composed weapon root, one row per scripted walk:

```
left -> right   worst single-frame step  12.415 deg   (left +7.52 -> right -5.02 in one frame)
right -> left   worst single-frame step  12.310 deg
fwd + left -> fwd + right                5.905 deg   (and the pose never settled on the right side)
forward -> left                          1.458 deg
```

And the jump, walking forward across a take-off, per tick (`gaitDelta` = composed root minus the screen's own root):

```
 tick  8  ground  jump=NONE   gaitDelta=( -0.15, -0.18,  0.31)
 tick  9  ground  jump=NONE   gaitDelta=(  0.09, -0.01,  0.32)
 tick 12  air     jw=1.00     gaitDelta=(  0.17, -0.01, -0.16)   <- the walk's oscillation is gone
 tick 16  air     jw=1.00     gaitDelta=(  0.11, -0.05, -0.18)   <- pinned, the walk is being replaced
 tick 24  ground  jw=0.58     gaitDelta=(  0.11, -0.05, -0.18)
```

The walk was still ticking (its phase never reset) but its contribution was **replaced** for as long as the jump played: the
root sat on the jump clip's absolute pose instead of carrying the walk.

### 35.2 Root causes

1. **Directional snapping: the four directional clips are blended by *unsigned* weights, so a direction has an amplitude of
   "full" or "nothing", never in between.** `MovementLayer.walkingPose` splits the input into `max(0, f)`, `max(0, -f)`,
   `max(0, r)`, `max(0, -r)` and `blendDirections` returns whichever clip of the axis exists **at full amplitude** (it only
   mixes the two *between* them). On a reversal both halves of the axis reach zero on the same tick, so the axis contributes
   nothing at all for that tick and the opposite clip takes over at full amplitude on the next. The layer's own direction
   smoothing is `AnimationBlending.approach`, an exponential that covers **68 percent of the change per tick**, so the whole
   hand-over happens inside one tick: 7.31 degrees of `walk_left` and -5.13 of `walk_right` swap in a single frame, measured
   as the 12.4 degree step above. Weight-based fixes cannot help - the amplitude is already full - and no transition duration
   is involved (`startTransition` deliberately starts no fade between the four walking states because they sample the same
   clip set).
2. **A second, smaller cause of the same symptom: the walk weight was ramped from "the player is pushing a key", not from
   "the gait is contributing".** The state machine needs one or two ticks to leave `STANDING`, so the ramp was already at 60
   percent when the first gait pose appeared, and the pose appeared at 0.6 x full amplitude in one frame - a 5.9 degree step
   for a strafe out of idle (measured).
3. **Jump/locomotion replacement: the jump was composed as an absolute pose.** `blendOver(base, jumpPose, weight)` slerped and
   lerped *towards the jump clip's own values* on every channel the clip authors - and a real jump clip authors `base`. At
   weight 1 the root was the jump's root, so the gait's contribution vanished even though the gait kept running.
4. **A state-based trigger would have been worse.** `AttachmentScreenLocomotion` first detected direction changes by
   comparing the resolved `LocomotionState`; measuring twenty ticks of forward-left showed the state oscillating
   `WALKING` <-> `WALKING_LEFT` **every tick** (the dominant direction is read off the smoothed weights while they hover on the
   boundary), which restarted the cross-fade every tick and froze the pose 3.9 degrees away from where it belonged. The trigger
   is therefore a zero crossing of an axis, not a state comparison.

### 35.3 The architecture: three independent layers

```
Attachment screen base   (attachments_screen_position_start / _loop / _end)
        + locomotion   (idle | walk forward/backward/left/right | diagonal, sprint = the walk at 1.6x)
        + jump         (attachments_screen_jump_start -> _loop -> _end, as a reference-relative delta)
        = the authored pose
        -> ArmPoseComposition, once, exactly as before
```

Every layer contributes **simultaneously**; none of them replaces another.

**Layer 1** is untouched: `AttachmentScreenTimeline` still owns Start -> Loop -> End and its hand-over to gameplay.

**Layer 2** is `MovementLayer`, driven exactly as chapter 34 describes (masked sprint/airborne, `speedScale` x 1.6 while
sprinting, so no `run*` clip is reachable). Idle is a genuine baseline: the layer produces no pose in `STANDING`, the screen's
walk weight is zero there, and the composed pose is the screen pose bit-for-bit. Two things were added on top:

* **A pose-space direction cross-fade** (`gaitFade`, a `WeaponTransition`, `DIRECTION_BLEND_SECONDS = 0.2`). On the tick an
  axis of the movement crosses zero, the pose that is on screen is kept and slerped into the live gait pose over 0.2 s. The
  outgoing pose is the *composed* pose of the previous frame, so rapid reversals chain: reversing every single tick stays
  continuous instead of stacking.
* **The walk weight follows whether the gait is contributing**, not whether a key is held (`locomotion.pose(0.0) != null`),
  so the ramp starts on the tick the first gait pose exists and the pose can never appear at 60 percent strength.

**Layer 3** is the dedicated jump, now composed additively.

### 35.4 Additive jump composition (the Phase 3 requirement)

`addDelta(base, pose, reference, weight)` in `AttachmentScreenLocomotion`:

| channel | the contribution applied |
| --- | --- |
| position | `base + (pose - reference) * weight` |
| rotation | `base * slerp(identity -> (reference^-1 * pose), weight)` (`WeaponPoseBlend.compose` + `relative` + `scaleDelta`) |
| scale | `base * lerp(1 -> pose / reference, weight)`, component-wise, guarded by `SCALE_EPSILON` |
| channel the jump does not author | the base is kept untouched |
| channel the base does not author | the model's own rest value is the base (`0`, identity, `1`) |

`reference` is **the jump clip's own first frame**, captured with `jumpController.poseAt(0.0)` when the sequence starts
(`beginJump`). That choice is what makes the layer authoring-agnostic:

* a clip authored *from the screen pose* contributes its movement (delta 0 on its first frame, so no take-off pop);
* a clip authored as a bare offset contributes itself;
* the delta is continuous across the Start -> Loop -> End hand-overs because it is measured against one fixed reference;
* the authored `(1, 1.5, 1)` stretch is preserved: a clip that holds the same scale as its reference has a ratio of exactly 1.

The reference is forgotten with the held pose (`jumpWeight.isIdle()`), so a closed screen or a new weapon cannot inherit it.
`compose(null, ...)` still returns `null`. The grip composition still runs once, over the result.

### 35.5 Evidence after the change

Same probe, same shipped clips:

| script | before | after |
| --- | --- | --- |
| left -> right | **12.415 deg/frame** | **1.893 deg/frame** |
| right -> left | 12.310 | 1.943 |
| forward -> left | 1.458 | 1.434 |
| forward -> right | 3.243 | 1.457 |
| forward-left -> forward-right | 5.905 | 1.216 |
| diagonal -> still | - | 0.847 |
| reversal every single tick (16 ticks) | - | < 1.3 |

Jump over a walk (jump clip authored with a zero root delta on purpose, so any root movement left is the walk's):

```
 tick  9  ground  gaitDelta=(  0.09, -0.01,  0.32)
 tick 12  air     gaitDelta=(  0.49,  0.18, -0.02)   <- still oscillating with the walk
 tick 16  air     gaitDelta=(  0.31, -0.10, -0.62)
 tick 21  air     gaitDelta=( -0.64, -0.56,  0.12)
 tick 26  ground  gaitDelta=(  0.32,  0.14,  0.28)   <- and still on the same phase after landing
```

Phase continuity is asserted exactly, not by eye: after a jump and a landing, and after a direction reversal, the composed
root equals the root of a layer that walked the *target* direction for the same number of ticks (0.00 degrees within 0.05).

### 35.6 Files and methods changed

| file | change |
| --- | --- |
| `attachment/client/animation/AttachmentScreenLocomotion.java` | `gaitFade` (pose-space direction cross-fade), `DIRECTION_BLEND_SECONDS`, `DIRECTION_EPSILON`, `previousForward`/`previousRight`, `directionReversed`/`reversed`, the contribution-driven walk ramp, `addDelta` + `deltaRotation`/`deltaPosition`/`deltaScale`/`scaleRatio`/`componentRatio`/`UNIT_SCALE`/`SCALE_EPSILON` (replacing `blendOver`/`blendPosition`/`blendScale`), `jumpReference` captured in `beginJump` and dropped with the held pose, `gaitFading()` accessor, resets in `bind`/`reset` |
| `attachment/AttachmentScreenBlendingTest.java` (new) | 24 regression tests, chapters 35.7 |
| `docs/attachment-system/IMPLEMENTATION_REPORT.md` | this chapter |

No JSON, no authored asset, no GUI, no new configuration, and nothing outside the attachment-screen layer was rewritten. The
shipped clips, the grip composition, the timeline and the state machine inputs are exactly as they were.

### 35.7 Regression tests

`AttachmentScreenBlendingTest` (24 tests) drives the real `AttachmentScreenLocomotion`, the real `MovementLayer`, the real
`WeaponAnimationController` and the real cross-fades over the shipped screen pose, and binds the **shipped** directional clips
(`walk_left` +7.31 deg, `walk_right` -5.13 deg) so a cut cannot hide in a synthetic clip. Jump clips are synthetic, authored
the way a pack would author `attachments_screen_jump_*`: first frame = the screen pose, then a +6 deg root turn, a +9.31 lift
of the support hand, a +2 slide of the firing hand and a x2 vertical stretch.

| group | tests |
| --- | --- |
| directional blending | forward->left, left->right, right->left, forward->right, forward-left->forward-right (plus an exact phase comparison against a continuous walk), diagonal->idle, sprinting strafe at 1.6 with no run clip, a reversal every single tick, and a reversal that keeps the walk clock |
| simultaneous blending | screen+idle, screen+walk, screen+idle+jump, screen+walk+jump, screen+strafe+jump, screen+sprint+jump, jump fading out while the walk keeps running, changing direction while airborne, stopping while airborne, landing without a locomotion reset |
| transform integrity | the authored scale ratio (x2 on y only, never normalised), missing-channel preservation for every other shipped channel, both arms carrying their own delta in one frame, the grip contract (`assertDrawnArm`) over the composed pose, and the Start->Loop->End life cycle with a jump in the middle |

Every jump assertion is written as "the composed root is *the base root with the jump's delta composed after it*"
(`assertRootIsJumpOverScreen`), not as "the root moved a bit", so a jump that replaces the gait fails the test instead of passing
it. Every continuity assertion is a per-frame step limit measured across the three frames of every tick.

### 35.8 Verification

* `:common:test --tests '*AttachmentScreen*' --tests '*Grip*' --tests '*Arm*' --tests '*InfluenceSampling*'` - green.
* Full `:common:test`: **2277 tests, 31 failed** - the same pre-existing shipped-content failures (missing `ak74m.json`,
  the emptied `example_*.json`, HUD/shotgun/scope expectations). No attachment, arm, grip, screen, locomotion, reload or
  inspect test fails.
* `:fabric:build` and `:neoforge:build` - BUILD SUCCESSFUL.
* **No Minecraft launch was performed.** Everything above is headless and measured; the in-game feel of the 0.2 s directional
  cross-fade is still unverified, and no shipped pack authors `attachments_screen_jump_*` clips yet, so in game a jump keeps
  the idle/walk pose until one is authored (suffix matching - no code change needed).

### 35.9 Remaining limitations

* The directional cross-fade freezes the outgoing pose for 0.2 s, the same rule the controller already applies to one-shot
  clips. The walk's motion slows slightly during a reversal instead of continuing at full speed on both sides.
* Gait clips animate the weapon root only. If a pack authors arm bones in a `walk_*` clip, those channels are not overlaid on
  the screen pose; that would need an influence-track decision, not a composition change.
* The jump delta is measured against the clip's first frame, which is the only reference the layer can know. A pack that
  authors `attachments_screen_jump_loop` as a *displacement from a different pose* than its own `_start` first frame will see
  that displacement added to the locomotion instead of replacing it - correct for the layered contract, but worth documenting
  for pack authors.
