# ARG Attachment System — Architecture Report

This report is the Phase 0 deliverable of the attachment milestone. It records what the existing
project actually does, which parts of it the attachment subsystem reuses, what is new, where the
system touches existing code, and in which order the work is delivered.

Everything below was verified against the working tree, not assumed.

---

## 1. Project shape (verified)

| Item | Value |
| --- | --- |
| Modules | `common`, `fabric`, `neoforge`, `build-logic` (included build) |
| Java | 25 (`java_version=25`), `compatibilityLevel JAVA_25` for mixins |
| Minecraft | `minecraft_version=26.3` (unobfuscated; Loom runs with obfuscation disabled) |
| Loaders | NeoForge `26.3.0.99`, Fabric loader `0.19.5`, Fabric API `0.160.6+26.3` |
| Extra runtime | Architectury API `22.0.5` — declared by both loaders, not used by any attachment code |
| GeckoLib | present only as a jar in `refrence_mods/`; **not** a dependency and still not one |
| Tests | `./gradlew :common:test`, JUnit 5, headless (ModDevGradle keeps Minecraft off the test classpath) |

The common module is loader free. Loaders only boot it and provide the `Services` implementations
(`IPlatformHelper`, `IModRoots`, `IGameDirectory`, `INetworkService`).

## 2. Existing systems relevant to attachments

### 2.1 Content-pack loading (reused as-is)

* `ContentPackScanner.scan(...)` discovers packs below
  `assets/arg_weaponry/weapon_packs/<pack>/` (installed copy wins over the bundled one).
* `ContentPack` = pack identity + `Path root` + resource namespaces.
* `ContentPackResources.find(pack, resourceId, directory, suffixes)` resolves
  `assets/<namespace>/<directory>/<path><suffix>`; there is no vanilla resource-manager mount.
* `ArgWeaponry.init()` is the single load pass: packs → ammunition → weapons → plan → effects.
  `ArgWeaponry.reloadEnvironmentalEffects()` is the only existing *reload* entry point and is called
  by both loaders' client resource-reload listeners.
* Diagnostics go through `ValidationReport` (info/warning/error, `logAll()`), exactly like weapons.

Attachment definitions are discovered by the same pass, below
`assets/<namespace>/weapons_registry/attachments/…` — the directory the shipped pack already uses.

### 2.2 JSON parsing (reused as-is)

`JsoncReader.parse(text)` accepts JSON with comments and trailing commas; `JsonValues` supplies the
type helpers. Every existing parser (`WeaponDefinitionParser`, `BedrockGeometryParser`,
`AnimationFile`) reports through `ValidationReport` and keeps going. The attachment parser follows
that contract.

### 2.3 Weapon identity and definitions

* `ResourceId` (`namespace:path`, strict validation, `tryParse` without exceptions).
* `WeaponDefinition` is an immutable record; the **raw document is kept in `source()`**. That is the
  seam the attachment subsystem uses: `supported_attachments`, `supported_attachment_tag_groups`,
  `default_attachments` and `default_attachment_tag_groups` already exist in shipped content but are
  not parsed by `WeaponDefinitionParser` into typed fields.
* `WeaponItem` holds `ContentPack` + `WeaponDefinition`; per-stack data lives in data components.

### 2.4 Persistence (reused pattern)

`WeaponState` is an immutable record stored in the `arg_weaponry:weapon_state` data component
(`WeaponComponents`), built with
`DataComponentType.builder().persistent(Codec).networkSynchronized(StreamCodec)`.
That single mechanism gives item serialization, inventory moves, world saves *and* client sync for
free — `EquipComponents` already added a second component the same way. The attachment state gets its
own component (`arg_weaponry:attachment_state`) instead of extending `WeaponState`, so the weapon
schema and its codecs stay untouched.

### 2.5 Model, animation and rendering (reused as-is)

* `WeaponModel` / `ModelBone` / `BoneMesh` — pure, Minecraft-free Bedrock geometry. Bones carry
  `name`, `parent`, `pivot`, `rotation`, `meshes`, `children`.
* `WeaponModelCache` / `WeaponTextureCache` resolve `models/…` and `textures/…` from a pack and cache
  the result (including remembered misses); `WeaponRenderer.invalidateCaches()` is the single
  invalidation entry point.
* `WeaponAnimationCache.animation(pack, id, name)` returns a parsed `BedrockAnimation` by name.
* `WeaponAnimationController` is the only mutable playback object (`tick/poseAt/play/finish/stop`,
  loop modes, playback rate). `WeaponPose` is an immutable per-frame bone map.
* `AnimatedBoneTransform.apply(poseStack, bone, sampledBone)` is the single place that turns a bone
  into a `PoseStack` transform (`T(pos) T(pivot) Rz Ry Rx S T(-pivot)`).
* `WeaponRenderer.submitFirstPerson(...)` walks the model hierarchy once per frame, applying
  placement, recoil, sway and the pose, and submits geometry through `SubmitNodeCollector`.
* `ViewBoneTransform.anchorPivot(model, bone)` resolves a bone's pivot **in model space**, including
  ancestor transforms (used for `default_view`), and `toMinecraftSpace` documents the X mirror.
* `MuzzleFlashQuad` is the established precedent for "textured quad in a bone's frame": pure corner
  math in bone space, submitted inside the bone's accumulated transform, with render types memoized
  in `WeaponRenderTypes` and a fallback chain.
* `RenderTypes.entityCutout` for body geometry, `entityTranslucentEmissive`/`energySwirl` for emissive
  geometry. The mod never issues a GL call and never builds its own pipeline.

### 2.6 Gameplay animation controller

`WeaponViewController` (client) owns idle/fire/reload/inspect/draw/holster playback plus the movement
and aim overlays, and `FirstPersonWeaponPass` asks it for the frame's pose
(`FirstPersonVisualWeapons.poseFor(hand, partialTick)`). `AnimationActionPriority` rules which layer
may compose. It is not a place to bolt a new state machine onto.

### 2.7 Networking and authority

`INetworkService` + `Services.NETWORK`: declare a `CustomPacketPayload.Type`, a `StreamCodec` and a
handler, per phase. Existing protocols (`WeaponInspectProtocol`, `WeaponReloadProtocol`, …) all have
the same shape: *client sends an intent (hand + sequence), server resolves the stack, the definition
and the state from its own player, decides, and answers with a result payload*. Serverbound handlers
run on the server thread; the documented rule is that no gameplay value is ever taken from the client.

### 2.8 GUI conventions (verified against the 26.3 sources)

* Screens extend `Screen` and draw in
  `extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a)`, using
  `graphics.fill/outline/text/centeredText`.
* `Screen.extractBackground(...)` is what darkens/blurs the world; overriding it with a no-op keeps
  the world (and the first-person weapon) fully visible.
* `isPauseScreen()` returns `false` for in-world tools (`DisplayEditorScreen`, `RecoilPreviewScreen`).
* Key handling is `keyPressed(KeyEvent event)` with `event.key()` compared to `InputConstants.KEY_*`;
  `KeyMapping.matches(KeyEvent)` exists, which is what makes configurable on-screen controls possible.
* Key bindings are
  `new KeyMapping("key.arg_weaponry.…", InputConstants.KEY_X, WeaponKeyCategory.CATEGORY)` declared in
  `client/input` and registered by both loaders (`KeyMappingHelper.registerKeyMapping` on Fabric,
  `RegisterKeyMappingsEvent` on NeoForge).

### 2.9 Existing attachment-related content and code (what already exists)

* Content: `weapons_registry/attachments/{scopes,sights,muzzles,magazines,stocks,custom_attachments}/…`,
  `models/attachments/…`, `textures/attachments/…`.
* The shipped `dmr_default_scope.json` already contains `attachment_name`, `attachment_id`, `type`,
  `attachment_category`, `attachment_tag_groups` and two `advanced_features` (`Aiming`, `scope_view`).
* Models already use the connector convention on the attachment side (`ac_scope`, `ac_muzzle`,
  `ac_grip`, `ac_stock`) and on the weapon side (`attachments_positions` → `am_scope`, `am_muzzle`,
  `am_grip`, `am_stock`). The scope model contains the authored `scope_overlay` bone with a cube.
* The M100 DMR animation document already contains
  `anim.model.attachments_screen_position_start/_loop/_end`.
* **No Java code reads any of it.** `WeaponState` explicitly documents attachments as absent, and the
  four `supported_*`/`default_*` keys are not in `WeaponDefinitionParser.KNOWN_PROPERTIES`, so shipped
  content currently produces "unknown property" findings.

Conclusion: nothing has to be replaced. The subsystem is new and plugs into existing seams.

## 3. Reused classes (no rewrite)

`ResourceId`, `ValidationReport`, `JsoncReader`, `JsonValues`, `ContentPack`, `ContentPackResources`,
`WeaponModel`, `ModelBone`, `BoneMesh`, `WeaponModelCache`, `WeaponTextureCache`,
`WeaponAnimationCache`, `BedrockAnimation`, `WeaponAnimationController`, `WeaponPose`,
`AnimatedBoneTransform`, `ViewBoneTransform`, `BedrockCubeRenderer`, `PolyMeshRenderer`,
`MeshVertexWriter`, `RenderTypes`, `SubmitNodeCollector`, `WeaponDefinition` (as data), `WeaponItem`,
`INetworkService`, `Services`, the vanilla `Screen` API and `WeaponKeyCategory`.

## 4. New packages

```
attachment/
  AttachmentType.java                  the declared "type" value, tolerant lookup
  category/                            categories incl. the five defaults, extensible
  group/                               group-id validation/normalisation
  definition/                          definition record + JSON parser
  definition/feature/                  feature interface, registry, Aiming, scope_view
  registry/                            discovery/loader, immutable registry, load result
  connector/                           ac_/am_ connector naming, resolution, transform math
  compatibility/                       compatibility policy + verdict
  hierarchy/                           installs, tree, limits
  authority/                           pure install/remove rules (server truth)
  weapon/                              adapter reading a WeaponDefinition's raw document
  persistence/                         state record, data component, codecs, stack access
  networking/                          request/result payloads, protocol, server service
  client/render/                       attachment model renderer + render types
  client/scope/                        scope overlay quad + renderer
  client/animation/                    attachment-screen clip names + playback adapter
  client/gui/layout/                   panel geometry (pure)
  client/gui/component/                slot/list row models (pure)
  client/gui/screen/                   the ArcCW-inspired screen
  client/input/                        key bindings
  client/                              client facade (open/tick/reset/preview state)
```

## 5. Integration points (every one of them, with the reason)

| # | Existing file | Change | Why it is necessary |
| --- | --- | --- | --- |
| 1 | `ArgWeaponry.init()` | load attachment definitions and build the registry right after the weapon load | the content-pack lifecycle is the only place packs are read; a reload must not duplicate the pass |
| 2 | `ArgWeaponry.registerComponents()` | `AttachmentComponents.register(report)` | data components must be registered in the same safe registration point as `WeaponState`/`EquipComponents` |
| 3 | `WeaponDefinitionParser.KNOWN_PROPERTIES` | add the four `supported_*`/`default_*` attachment keys | they are shipped content; without this every shipped weapon reports an unknown property |
| 4 | `WeaponRenderer.submitBone(...)` | one call to `AttachmentRenderer.submitAtBone(...)` | attachments must inherit the weapon's animated bone transform; a second renderer would duplicate the hierarchy walk |
| 5 | `WeaponRenderer.invalidateCaches()` | clear the attachment caches too | the documented single invalidation entry point |
| 6 | `FirstPersonWeaponPass.submitHand(...)` | prefer the attachment-screen pose while the screen owns the hand | the authored start/loop/end clips must reach the renderer without touching the gameplay controller |
| 7 | `WeaponAiming` zoom resolution | use the installed scope's `Aiming` zoom when a scope is installed | no second ADS implementation: the existing transition, curves and FOV path stay the only ones |
| 8 | `WeaponClientTick.tick/reset` | one call each to the attachment client tick/reset | the screen animation needs a tick; the reset is the existing world-unload hook |
| 9 | fabric + neoforge clients | register the attachment key bindings, declare the payloads | the established per-loader registration points |
| 10 | `lang/en_us.json` (both modules) | key binding labels | untranslated bindings show raw keys |

Everything else — firing, projectiles, bullet holes, block destruction, HUD, crosshair, movement,
sway, aiming implementation, sounds, the general renderer, the animation engine and the content-pack
loader — is untouched.

## 6. Potential conflicts and how they are avoided

1. **Pose ownership.** `WeaponViewController` owns the gameplay pose. The attachment screen therefore
   does not talk to it: it owns a *separate* `WeaponAnimationController` and the first-person pass
   prefers that pose while the screen is open. Closing the screen drops the pose, so the gameplay
   controller resumes exactly where it was (its clock keeps ticking because `tickHeldWeapons` keeps
   running).
2. **Render ordering.** Attachment geometry is submitted inside the existing hierarchy walk, at the
   connector bone, after the host bone's own meshes. The scope quad is submitted in the
   `scope_overlay` bone's frame with a small negative local-Z offset, so depth testing hides the part
   that overlaps the cube and the texture is visible through the lens opening. No render-state
   mutation, no custom pipeline, `poseStack.push/pop` in `try/finally`.
3. **Data schema.** The attachment state is its own data component with its own schema integer, so
   `WeaponState`'s schema, codecs and validation stay exactly as they are.
4. **Limits.** There is no existing attachment limit in the project. The task's "20" is therefore
   defined here, explicitly: it is the **total number of installed attachments in one weapon tree**,
   at every nesting level — not a depth. A separate, independently configurable depth guard exists
   because a tree needs one to stay bounded, and it is reported separately.
5. **Connector vs category.** A connector's *slot name* is the bone-name suffix (`ac_scope` → `scope`).
   A category is a logical grouping. Their relationship is one explicit rule (section 8), not an
   identity.

## 7. Connector rules (established from the shipped models)

* **Host side:** a bone whose name starts with `am_` or `ac_` is a connector. The remainder is the slot
  name (`am_scope` → `scope`).
* **Attachment side:** a bone whose name starts with `ac_` is a connector (`ac_scope` → `scope`).
* **Matching:** an attachment can be installed on a connector when the attachment model exposes a
  connector with the same slot name. The attachment's connector frame is aligned onto the host's
  connector frame: `M = F_mount · inverse(F_connector)`, built by `ConnectorTransform` as
  `mountPlacement` (the weapon half) composed with `attachmentPlacement` (the attachment half). See
  section 19 for why the weapon half is a matrix of its own rather than "already applied by the
  renderer", and for the rotation/nesting cases the rule covers.

* **Nesting:** because the rule only looks at bones, an attachment that exposes `ac_*` bones hosts
  attachments through the same code path, at any depth.
* The connector hierarchy is *not* the category hierarchy: a scope's `ac_thermal` connector can host
  the `thermal` category while the scope itself is `scope`.

## 8. Compatibility schema (documented before it is frozen)

Evaluated in this order, server side, for one (host, slot, attachment):

1. Host policy: if the host (weapon or attachment definition) declares `supported_attachments`, the
   attachment's id must be listed. If it declares `supported_attachment_tag_groups`, the attachment
   must declare at least one of those groups. A host that declares **neither** is permissive.
2. Slot rule: the attachment's `attachment_category` must equal the connector's slot name, *or* the
   attachment must be explicitly allowed by rule 1.
3. Hierarchy rule: the slot path must be free (or hold the same attachment), the attachment id must
   not already appear in its own ancestor chain (cycle), the total count must stay within the limit
   and the depth within the depth guard.

## 9. Rendering, persistence and networking summary

* **Rendering:** attachments are models resolved through the existing model/texture caches, drawn by
  the existing cube/poly renderers, inside the existing hierarchy walk, under the existing pose. The
  scope overlay is a textured quad in the `scope_overlay` bone's frame with a translucent pipeline.
* **Persistence:** one new network-synchronized, persistent data component holding an immutable list
  of `(slotPath, attachmentId)` installs.
* **Networking:** one serverbound request payload (intent only: action, slot path, attachment id,
  sequence) and one clientbound result payload (decision + reason). The authoritative change is
  applied to the server stack; component synchronization carries the new state to the client, so the
  GUI never has to trust its own optimistic edit.

## 10. Staged plan

0. This report.
1. Definitions, registry, categories, groups, feature registration.
2. Connector system (naming, resolution, transform math) and basic attachment rendering.
3. Hierarchy, compatibility, limits, persistence, authority, networking.
4. `Aiming` and `scope_view`, zoom integration, bone-anchored overlay quad.
5. Screen (layout, slot list, selection list, info, apply/remove, purple styling, live world).
6. Screen animations (start/loop/end and per-slot poses).
7. Presets and refinements — *not implemented in this milestone; listed in
   `IMPLEMENTATION_REPORT.md` under "Remaining work".*



## Presets, defaults and static rendering (final phase)

Three components complete the data model. All of them follow the rule the rest of the subsystem uses: the server decides,
vanilla transports, and the client draws what it is given.

| Component | Persisted | Synchronized | Purpose |
| --- | --- | --- | --- |
| `arg_weaponry:attachment_state` | yes | yes | the installed tree (unchanged) |
| `arg_weaponry:attachment_presets` | yes | yes | up to 8 named snapshots of that tree, per stack |
| `arg_weaponry:attachment_seeded` | yes | no | one bit: the server has decided this stack's starting configuration |

### Flow of a preset load

```text
data component: name -> preset(installs)
        v
AttachmentPresetValidator.apply(registry, preset, policy, hostSlots, limits)   // all-or-nothing replay
        v
AttachmentAuthority.install(...) per entry, on the live registry
        v
AttachmentStorage.setTree(stack, tree)   ->  vanilla syncs the component  ->  screen redraws
```

Nothing is written unless every entry is accepted, so the rejected state is always the state that was there before.

### Flow of a default attachment

```text
WeaponItem.inventoryTick (server side only)
        v
AttachmentDefaults.seed: marker? -> no defaults? -> already configured?   (three cheap exits)
        v
first connector of the attachment's own model  ->  AttachmentAuthority.install
        v
mark the stack (persistent, so a stripped weapon stays stripped)
```

### Where the stack now reaches the renderer

```text
first person   : FirstPersonWeaponPass -> WeaponRenderer.submitBone -> AttachmentRenderer.submitAtBone(tree)
static / world : vanilla item model -> WeaponStaticItemModel#update(stack) -> WeaponStaticRenderer.Target(stack tree)
                 -> WeaponRenderer.submitStaticBone -> AttachmentRenderer.submitAtBone(tree)
```

Both paths meet at the same hook, which is what keeps one attachment renderer, one alignment matrix and one connector
resolution in the project. The static path carries its tree inside the render argument rather than reading any global state,
so two stacks of one weapon cannot show each other's attachments.

## Presentation, input and item representation (final phase)

Four layers were added on top of the completed subsystem. None of them changes a rule the subsystem already had.

### 1. Textured GUI

The screen still builds its model in `AttachmentScreenModel` and lays out five rectangles in `AttachmentPanelLayout`; only the
painting changed. A plain GUI texture has to be addressed by its **full resource path** - `textures/gui/attachments/panel.png`,
prefix and extension included - because `GuiGraphicsExtractor#blit(Identifier, ...)` resolves the argument through
`TextureManager#getTexture` rather than through a sprite atlas; `AttachmentGuiAssets.resourcePath(String)` is the single place
that builds that string. The nine-slice samples the **authored** border bands of the texture (`0..border`, `border..w-border`,
`w-border..w`) and stretches only the destination, which is what keeps a resized panel from smearing or bleeding. `AttachmentGuiAssets` (pure) owns the asset paths, the icon mapping and the nine-slice geometry;
`AttachmentGuiTextures` turns those paths into identifiers and `AttachmentGuiRenderer` blits them. A panel is therefore one
nine-slice draw, so its border keeps its authored thickness at every window size.

```text
AttachmentGuiAssets      pure: paths, iconKeyFor, slices(...)
        v
AttachmentGuiTextures    Identifier constants
        v
AttachmentGuiRenderer    nine-slice blits on GUI_TEXTURED
        v
AttachmentScreen         panels, bars, rows, icons
```

### 2. HUD suppression

```text
Minecraft frame
  └── Hud#extractRenderState            <- cancelled by HudAttachmentScreenMixin when the screen is open
        ├── vanilla overlay (health .. hotbar, crosshair)
        └── HudWeaponHudMixin TAIL      <- the ARG weapon HUD
```

One cancellation hides both because the weapon HUD is appended inside the same method. `AttachmentHudRule` is the pure
decision; the mixin only supplies two booleans. Nothing writes an option, so every way of leaving the screen restores the
overlay on the next frame.

### 3. Movement while the screen is open

A screen swallows key events, so vanilla never marks a movement binding down and `Minecraft#handleKeybinds` is skipped. The
world still ticks (`isPauseScreen()` is false) and `LocalPlayer#aiStep` still reads the bindings, so the screen mirrors the
seven movement bindings itself through `AttachmentMovement`, and `AttachmentMovementState` (pure) guarantees they are released
on close, removal and world unload. No gameplay binding is mirrored, so nothing can fire, reload or inspect while the
interface is open.

### 4. Attachment items

```text
ArgWeaponry.init()          content packs -> AttachmentRepository (definitions)
        v
ArgWeaponry.registerItems() same registry pass as weapons and ammunition
        ├── WeaponRegistration
        ├── AmmunitionRegistration
        └── AttachmentItemRegistration   id = the attachment id
                    v
        BuiltInRegistries.ITEM  ->  AttachmentItem(pack, definition)
                    v
        AttachmentItemModels (ModelManagerMixin) -> arg_weaponry:attachment icon
                    v
        CreativeTabContents -> the pack's creative tab
```

The item id equals the attachment id, so the three lookups (`byItemId`, `itemFor(definition)` and the registry itself) are all
the same string. `AttachmentItemIds` (pure) decides register/invalid/wrong-namespace/duplicate before anything is written.

## Crosshair, audio and discovery (refinement phase)

### Where the custom crosshair may be drawn

```text
Hud#extractCrosshair
  └── HudDynamicCrosshairMixin -> DynamicCrosshairRenderer.render
          └── CrosshairVisibility.allowsCustomCrosshair(firstPerson, attachmentScreenOpen)
```

The rule is a pure predicate over two facts, so both third-person modes (rear and front) are covered by "not the first-person
camera". Vanilla's own crosshair keeps its own rules: `HudCrosshairMixin` and `WeaponCrosshair` are untouched.

### Interface audio

```text
AttachmentScreen (per frame)        -> AttachmentUiSounds.hover(elementKey)   -> HoverGate (edge trigger)
AttachmentScreen (on an action)     -> AttachmentUiSounds.play(Action)       -> SimpleSoundInstance.forUI
AttachmentScreen (on a server reply)-> playPendingCue (once per answered request, silent on refusals)

AttachmentUiSoundCues   pure: the six ids, the action -> cue mapping, the hover gate
AttachmentUiSounds      client: resolves SoundEvent from sounds.json and plays it
```

Cue ids are `ui.attachment_{hover,select,apply,remove,back,preset}` and map one-to-one onto
`assets/arg_weaponry/sounds/ui/attachment_*.ogg`, so the placeholder audio can be replaced without touching Java.

### Attachment discovery

```text
AttachmentDefinitionLoader
  ├── parse the definition
  └── if it declares 'display' -> read display/<path>.json -> model + texture

AttachmentScreenModel.candidatesFor(slotPath)
  for each definition in the registry:          <- no inventory, no item registry
      AttachmentAuthority.check(tree, definition, host.policy(), host.slots(),
                                AttachmentConnectors.slots(definition), slotPath, limits)
```

An attachment whose model cannot be resolved exposes no connector, so it is refused by the authority - and
`AttachmentScreenModel.rejectionReason(...)` names that refusal in the list panel instead of leaving it empty.

## GUI preview and refusal diagnostics (refinement phase)

### The preview is a picture-in-picture scene

```text
AttachmentScreen.drawPreview
  └── AttachmentPreviewState(model, texture, framing)
        └── guiRenderState.addPicturesInPictureState(...)      <- same mechanism the display editor uses
              └── AttachmentPreviewRenderer.renderToTexture   <- BedrockCubeRenderer + AttachmentRenderTypes
```

It never calls `WeaponRenderer` or `AttachmentRenderer`, never reads the held stack and never touches the installed
attachment's transform: the state carries only the attachment's own model, texture and framing. Framing is pure
(`AttachmentPreviewLayout`): bounds measured from the drawn vertices, centred, scaled to `FILL` of the square, fixed yaw/pitch.

### Why a connector shows nothing

```text
AttachmentScreenModel.candidatesFor(slot)  -> empty?
  └── rejectionReason(...)  -> "Stock . arg_pack:dmr_default_scope - its model exposes no connector for the Stock slot . it fits Scope"
```

The verdict is unchanged (`ATTACHMENT_CONNECTOR_MISSING`, the same rule the server enforces); only the sentence is new, so a
correct refusal can no longer be mistaken for a broken attachment.

## 19. Full connector-frame alignment (alignment fix)

### The defect

The hook that draws an installed attachment runs **inside** the host bone's `PoseStack` transform. That was read as "the
pose stack already sits in the mount's frame, so the attachment only has to undo its own connector". The first half of that
sentence is false in this codebase, and the second half was incomplete:

* `BoneTransformPolicy` draws every bone as `T(pivot) · R · S · T(-pivot)` about its **absolute** model-space pivot, and the
  geometry itself is authored in absolute model space. The translations of the sandwich cancel, so the pose stack at a bone
  carries only the composed **rotation** of its chain - never a translation to the bone. At `am_scope` the stack was therefore
  the same matrix as at the weapon root, and the optic was drawn at the model origin instead of on the rail.
* `attachmentPlacement` built `R⁻¹ · T(−p)`, which is the inverse of a rotation about the origin, not the inverse of a
  rotation about the connector pivot. With unrotated content the error cancelled by luck; with a rotated connector, or a
  connector under a rotated parent, the attachment was rotated about the model origin and landed even further away.

### The corrected rule

```text
M_attachment_to_weapon = F_mount * inverse(F_connector)
                       = T(p_mount) * [ T(-p_connector) * A^-1 ]

A^-1 = product over the connector's chain, innermost bone first, of  T(p_i) * R_i^-1 * T(-p_i)
       R_i^-1 = negated authored angles, axes visited as X, Y, Z (the inverse of Rz * Ry * Rx)
```

* **Weapon half** - `ConnectorTransform.mountPlacement(weapon, boneName)`: a pure translation to the mount pivot, resolved
  through every ancestor (`pivotInModelSpace`). It is applied once, by `AttachmentRenderer.submitAtBone`.
* **Attachment half** - `ConnectorTransform.attachmentPlacement(model, connector)`: the connector is brought to the origin
  first, then the drawn chain gives up its rotations about its own pivots.
* **Consistent pivots** - the mount uses its *composed* pivot (`pivotInModelSpace`) and the attachment uses its composed
  pivot too, so a mount or connector nested under a rotated bone is handled by the same arithmetic the renderer uses.
* **No double application** - the pose stack is not a frame, so adding it *and* the mount translation would move the
  attachment a whole pivot away. Only the translation is added here.

### Where the model is passed

`AttachmentRenderer.submitAtBone(...)` now takes the host model as well as the bone, because the mount pivot has to be
resolved from the host's bone hierarchy. Both call sites (`submitStaticBone` for world/third person, `submitBone` for first
person) pass `materials.model()`, which meant carrying the `WeaponModel` on the private `Materials` record. Nested
attachments recurse through the same entry point with the attachment's own model as the host, so `scope -> thermal -> ...`
needs no extra code.

### What did not change

The attachment's geometry, texture, proportions, internal bone hierarchy and connector-compatibility rules are untouched -
only the root placement is adjusted. Weapon display transforms, ADS anchors, scope overlays, parallax and animations are
untouched as well: the fix lives entirely in the two-by-two composition above the attachment's own root.

### Tests

`AttachmentAlignmentTest` asserts the relationship, not a constant: the shipped optic's connector lands exactly on the
shipped mount; the mount translation is non-trivial in the shipped model (so omitting it is visible); a connector rotated 90
degrees aligns by orientation; a connector under a rotated parent (nested chain) still aligns; every shipped `am_*` mount
resolves to its own frame; and applying the mount twice is not the same as applying it once.

## The screen's presentation layer: type, motion, audio and names

Four systems in this subsystem exist only so the interface reads well. None of them owns attachment state, and none of
them is on the install/remove path.

### Type: two faces, one screen, no global font

`attachments_ui.font` selects `minecraft` (default) or `arg_custom`. The screen resolves the face every frame through
`AttachmentFonts.resolve(...)` into its own `uiFont` field - `Screen#font` is final, so the mode cannot (and does not need
to) replace the game's font. Nothing outside the screen reads the result.

The bundled face is **not** loaded through `assets/<namespace>/font/*.json`. That path resolves through the
`ResourceManager`, and a resource pack loaded above this mod can shadow both the definition and the `.ttf`; a unique
identifier is necessary but not sufficient. `AttachmentFonts` therefore reads the bytes from the mod's own class loader,
builds the FreeType face and glyph atlas in memory (`TrueTypeGlyphProvider` + `FontSet` + `Font`), and hands the result to
this screen. The only shared object it touches is the vanilla `TextureManager`, which is what the atlas has to be stitched
into; both loaders call `AttachmentFonts.invalidate()` from their client reload listener so the atlas is rebuilt after a
reload. A load failure logs once and falls back to the game's font.

`AttachmentFontModeTest` covers the mode resolution and the fallback; the load itself needs a client and is verified by
capture (`docs/gui-textures/README.md` §9).

### Names: translations first, readable fallback second

`AttachmentDisplayNames` resolves every player-facing attachment string: the name (`attachment.<ns>.<path>`), the category
(`attachment_category.<category>`), and the description (the pack's authored `attachment_description` first, then
`attachment.<ns>.<path>.description`). A missing entry never degrades into an identifier: `AttachmentTextKeys.pretty(...)`
turns `skeleton_grip` into `Skeleton Grip`, and an empty slot shows the single fixed phrase `No attachment`. The rules are
pure and asserted by `AttachmentTextKeysTest`, including the check that every shipped attachment and category has an
English entry and that the empty-slot phrase is exactly `No attachment`.

Internal ids, registry keys, tags and the content-pack format are untouched: this is a presentation mapping, not a rename.

### Motion: one compositor fade for the whole composition

`AttachmentScreenAnimation` is a pure state machine: 180 ms to open (ease-out), 160 ms to close (ease-in), a 7-design-unit
settle, and an input gate. The screen draws the whole interface at `alpha()` and translates it by `offsetY()`;
`AttachmentGuiRenderer.setFade` and `AttachmentScreenTheme.setFade` multiply that opacity into every textured blit, every
glyph and every raw fill, so panels, borders, icons and text fade together. Nothing inside the layout is animated, which is
why the global scale and the element scale behave identically on every frame of the transition.

`onClose()` starts the transition instead of dismissing the screen; `finishClose()` runs the cleanup and dismisses it when
the fade ends, and `removed()` finishes it off if the screen is taken away by something else (a death, a world change,
another screen). While the transition runs, keys and clicks are swallowed - except the close key, which always works - so a
dismissed screen cannot apply or remove an attachment after the player left. `AttachmentScreenAnimationTest` covers the
durations, the curves, the idempotent close, the close-during-open case and the input gate.

### Audio: data-driven cues, success-only confirmations

The cues are `sounds.json` entries plus Ogg Vorbis files under `assets/arg_weaponry/sounds/ui/`, regenerated by
`docs/attachment-system/generate_ui_sounds.py`. They are resolved with `SoundEvent.createVariableRangeEvent`, because a
`sounds.json` entry is data the sound manager resolves at play time - it is not, and does not need to be, a sound event
registered in the registry. `attachments_ui.sound_volume` scales this screen's cues only; Minecraft's own sound volume is
never touched.

### Presentation settings: five independent axes, one owner each

The screen's appearance is seven settings under `attachments_ui`, and every one of them owns a single axis:

| Key | Axis | Default | Applied by |
|---|---|---|---|
| `scale` | the whole composition | `1.0` | one pose multiplier over the design canvas |
| `element_scale` | the components' dimensions | `1.0` | `AttachmentPanelLayout`, before layout, so nothing is stretched |
| `texture_opacity` | the material behind the panels | `0.2` | `AttachmentGuiRenderer.tiled` |
| `background_opacity` | the large dark surfaces | `1.0` | the four surface blits: panel, header, footer, configuration card |
| `element_opacity` | the interface elements | `1.0` | `AttachmentGuiRenderer.setElementFade`, read per frame by the row, keycap, badge and stretch draws |
| `sound_volume` | this screen's cues | `0.7` | `AttachmentUiSoundCues` |
| `font` | the face | `minecraft` | `AttachmentFonts.resolve`, re-resolved per frame from the game font |

`element_opacity` deliberately stops at the elements. Text is never faded by it, and neither is a panel or the backdrop
material - the point of the setting is a player who wants the furniture quiet without a single label going soft. It is
applied inside the renderer's `tint(..)` path (`row`, `keyChip`, `badge`, and the whole-texture draws used by icons, the
wordmark, the slashes, the accent, the preview frame and the hairline rules), multiplied by the open/close `fade` and by
nothing else.

Defaults live in `ArgConfig.DEFAULT_ATTACHMENTS_*` and nowhere else. A missing, mistyped or out-of-range key falls back to
the constant for that key alone, so an update never rewrites the values a player has already set, and a new installation
always starts from the constants. No configuration file is shipped with the mod; the file under `fabric/runs/client/config`
is a development artefact.

| Cue | Fires when |
|---|---|
| `ui.attachment_open` / `ui.attachment_close` | the screen's own transition starts, exactly once per transition |
| `ui.attachment_slot_hover` / `ui.attachment_card_hover` | the pointer enters a different slot card or attachment card |
| `ui.attachment_select` | the selection changes within one level |
| `ui.attachment_back` | the selection moves a level up or down the attachment hierarchy |
| `ui.attachment_apply` / `ui.attachment_remove` | the **server accepted** an install or a removal |
| `ui.attachment_preset` | a preset was stored, loaded or deleted successfully |

`AttachmentUiSoundCues.HoverGate` is the edge trigger: a hover cue plays on entry into a new element and is silent on every
following frame over the same element, so moving across the interface cannot machine-gun ticks. Confirmation cues live in
`handleServerAnswer()`, after the `lastAccepted()` check, so a refusal is silent.

### Rendering: one boundary per edge, and no object ever printed

Two rendering rules keep the interface clean, and both are worth knowing before touching the screen.

**Boundary ownership.** `AttachmentGuiRenderer.sliced(...)` takes an `Edge` set: cap patches belonging to an edge that
is not named are skipped, while the fill patches are always drawn. `AttachmentScreen#drawSurfaces` uses that to give every
visible boundary exactly one owner - the panel owns the outer frame, the header band owns only the divider under itself,
the configuration column owns only its left separator, the details box owns only the hairline above it, and the control bar
is a bar of its own. The sheets therefore carry one frame each and no second inner hairline; a surface that sits inside
another one must never outline the edge it shares with it. The violet treatment belongs to the selected row alone.

**Prepared text is drawn, never stringified.** `Font#split` returns `FormattedCharSequence`, which is a prepared line
with no readable `toString()`. Passing one to `String` concatenation or `toString()` prints the implementation class
(`net.minecraft.util.FormattedCharSequence$Lambda...`) into the interface - which is exactly what the empty-state hint and
the details box used to show. `AttachmentScreenTheme.scaledText(...)` has an overload for the sequence itself and
`drawWrapped(...)` uses it, so a wrapped paragraph renders as text and keeps any formatting it carries. When a slot offers
no candidate the screen prints one line - `No compatible attachment` - and nothing else: the rejection reason is
diagnostics and stays in the log.
