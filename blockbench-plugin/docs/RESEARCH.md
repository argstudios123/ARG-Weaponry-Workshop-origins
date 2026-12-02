# Research — ARG Weaponry Workshop Origins ↔ Blockbench

This document records what the Minecraft mod actually does. It is the authority for the future
native Display bridge, ADS preview and exporter. No property, bone or animation rule below is invented.

## 1. Bedrock model implementation

### 1.1 Geometry document

A weapon model is a Bedrock Entity geometry document:

- `format_version` is `1.12.0` in the shipped AK-74M.
- Geometry is under `minecraft:geometry[0]`.
- `description` declares `identifier`, `texture_width`, `texture_height` and visible bounds.
  The AK-74M declares `geometry.unknown`, `1026 × 1283`.
- `bones[]` carries the hierarchy. A weapon root is named `base`; only this name is recognised
  as the animated master root (`ModelBoneNames.masterBone`).
- Bones can carry:
  - `cubes` (Bedrock box geometry);
  - `poly_mesh` (Meshy / imported polygon mesh);
  - both, in declaration order;
  - no geometry at all (anchors such as `views`, `default_view`, `aiming_view`, and animation
    targets such as `camera`).
- `poly_mesh` is supported as one object or as an array of mesh objects on one bone.
  It contains `positions`, optional `normals`, optional `uvs`, `polys` and `normalized_uvs`.
- A `poly_mesh` is never converted to cubes and no polygon is silently dropped.
- `cubes` support `origin`, `size`, per-face or box UV, `uv_size` (including negatives), cube
  rotation about its own pivot, and cube-level or bone-level inflate.
- Unsupported constructs (`mirror`, per-face `uv_rotation`, locators exposure) are reported rather
  than guessed.

Relevant classes:

- `BedrockGeometryParser`
- `PolyMeshGeometry`
- `BedrockCubeGeometry`
- `BoneMesh`
- `ModelBone`
- `WeaponModel`

### 1.2 Mesh representation

`BoneMesh` stores triangle corners in model space:

- positions: `x, y, z` per corner;
- normals: unit vectors per corner;
- UVs: normalised `0..1` per corner;
- triangle indices;
- polygon count;
- source: `POLY_MESH` or `CUBE`.

Polygon V coordinates use a bottom-left origin and are flipped once during parsing
(`v -> 1 - v`). Cube UVs keep their top-left convention and are not flipped.

### 1.3 Transform composition

The model renderer composes each bone as:

```text
T(animatedPosition) * T(pivot) * Rz(authored+animated) * Ry(...) * Rx(...) * S(animatedScale) * T(-pivot)
```

- Position is an additive offset in the bone's parent space.
- Rotation is added to the authored Euler angles before one Z-Y-X rotation is built.
- Scale is a per-axis multiplier about the pivot.
- Missing animation channels keep the authored transform; an animated zero stays zero.
- Bedrock geometry is mirrored in X once at the view boundary (`scale(-1, 1, 1)`), not per bone.
- Bedrock model units are converted to view units with the shared `ViewBoneTransform` scale
  (`16` units per block in the authoring convention).

`AnimatedBoneTransform` and `BoneTransformPolicy` own this policy. `ViewBoneTransform` owns
`default_view` / `aiming_view` placement and the handedness conversion.

### 1.4 Static and first-person contexts

`StaticWeaponContexts` separates:

- static model contexts: `thirdperson_righthand`, `thirdperson_lefthand`, `ground`, `head`, `fixed`,
  `on_shelf`, `none`;
- first-person contexts: `firstperson_righthand`, `firstperson_lefthand` (animated renderer);
- `gui` is deliberately **not** a model context: the inventory and the hotbar draw the flat `slot`
  icon synthesised from the display document, so the 2D inventory appearance is preserved and
  `display_views.gui` is stored but never applied to a weapon model.

All six world contexts draw the weapon's own geometry through the item-model system, and their
authored `display_views` values reach the renderer. The two first-person contexts stay with the
animated camera-space renderer and are never fed an item transform. The HUD slot texture (`slot`) is
the same icon resource, so HUD and inventory agree.


## 2. Weapon display JSON

### 2.1 Registry and resource roots

A content pack lives at:

```text
assets/arg_weaponry/weapon_packs/<pack>/
```

Inside it, resources are exposed under their own namespace:

```text
assets/arg_weaponry/weapon_packs/<pack>/assets/<namespace>/
```

A weapon definition is discovered below:

```text
assets/<namespace>/weapons_registry/weapons/**.json
```

The weapon definition has a required `display` resource id, for example:

```json
"display": "arg_pack:weapons/assault_rifles/ak74m/ak74m"
```

That resolves to:

```text
assets/arg_pack/display/weapons/assault_rifles/ak74m/ak74m.json
```

### 2.2 Display document keys

The shipped document uses:

```json
{
  "animations": "arg_pack:weapons/assault_rifles/ak74m/ak74m",
  "model": "arg_pack:weapons/assault_rifles/ak74m/ak74m",
  "texture": "arg_pack:weapons/assault_rifles/ak74m/ak74m",
  "slot": "arg_pack:gui/hud/slots/ak74m",
  "display_views": { }
}
```

`WeaponDisplayLoader` interprets:

- `model` — required by validation; resolved under `models/`, suffix `.json`;
- `texture` — required; resolved under `textures/`, suffix `.png`;
- `animations` — optional; resolved under `animations/`, suffixes `.json`, `.animation.json`;
- `slot` — optional HUD slot texture; canonicalised through `SlotTextureId`;
- `display_views` — per-context transforms; the older `display` key is accepted and wins when both
  are present.

Resource ids use `namespace:path`. Namespace must be provided by the same content pack. Textures
may also be written with a `.png` extension; the resolver strips a known texture suffix when the
direct form does not exist.

### 2.3 Contexts

`WeaponDisplayLoader.KNOWN_CONTEXTS` in loader order:

```text
none
thirdperson_lefthand
thirdperson_righthand
firstperson_lefthand
firstperson_righthand
head
gui
ground
fixed
on_shelf
```

The initial editor scope is the seven contexts requested for the plugin:
`thirdperson_righthand`, `thirdperson_lefthand`, `gui`, `ground`, `head`, `fixed`, `on_shelf`.
The other three are documented and preserved so valid authored data is never dropped.

### 2.4 Transform values

Each context uses:

- `translation` — 1/16 block units;
- `rotation` — degrees, composed **Z, then Y, then X**;
- `scale` — plain multiplier applied after rotation.

`DisplayTransformMatrix.of` builds:

```text
T(translation / 16) * Rz * Ry * Rx * S(scale)
```

Those numbers are measured from the **item origin**, not from the Bedrock pivot `(0, 0, 0)`. For a
Bedrock model the item origin is the centre of the nominal 16-unit block, `(0, 8, 0)` in geometry
coordinates: Blockbench's Display mode puts the model group at `(0, -8, 0)` inside `display_base`
(`Project.model_3d.position.y = -8`), and vanilla's item transform puts the centre of its `[0, 1]`
cube on the origin with its final `translate(-0.5, -0.5, -0.5)`. A static weapon is drawn directly
from Bedrock geometry, so the Minecraft side reproduces the alignment once, in
`ViewBoneTransform.staticItemPlacement()` (`S(1/16) * mirrorX * T(0, -8, 0)`); it is *not* part of
the authored transform and must never be added to the exported numbers. Omitting it makes every
context sit eight model units above the Blockbench preview (scaled and rotated with the authored
transform); adding it twice moves the model below it by the same amount.

A zero scale in any axis is how a pack hides a context (`head` commonly uses `[0, 0, 0]`).

Vanilla has one more term in the chain: `ItemTransform#apply` ends with
`translate(-0.5, -0.5, -0.5)` on **both** of its branches (bytecode-verified for 26.3), so a
weapon layer cannot opt out by supplying a different transform. The layer therefore installs an
item transform whose only purpose is to cancel that centring (`+0.5` on every axis, with X
pre-negated for a left-hand context because vanilla negates a left-hand item transform's X first).
It composes to the identity and is never written to the document.

## 3. ADS Constraint and `ads_offset`

### 3.1 Bones

`ModelBoneNames` defines the only supported names:

- `base` — animated master root corrected by the constraint; historical `main` / `root` /
  `weapon_base` are not master bones.
- `ads_offset` — the dedicated retention control bone.
- `default_view` — first-person hip placement anchor.
- `aiming_view` — first-person ADS placement anchor.
- `camera` — camera animation target; not a placement anchor.

### 3.2 Retention rule

`AdsConstraint` is a pure pose transform. At eased ADS progress `w` in `[0, 1]`:

```text
retentionRotation = clamp(abs(authoredRotation + animatedRotation), 0, 1)
retentionPosition = clamp(abs(animatedPosition), 0, 1)
corrected = animated + animated * (retention - 1) * w
```

Important consequences:

- `ads_offset` is a **retention**, not an additive offset.
- A value of `0.3` retains 30% of that axis's animated deviation at full ADS.
- A value of `0.03` retains only 3%, so it removes more motion.
- Only `base` is corrected for the weapon, plus optionally `camera`.
- `ads_offset` scale is not a retention channel.
- Only animated rotation/position channels are corrected; authored transforms are not rewritten.
- `ads_offset` itself is never modified.
- The function returns the original pose object when nothing changes, so corrections cannot
  accumulate across frames.

Camera:

- when `camera_constraint_modifier` is declared, it is the retention for all six camera axes;
- otherwise the camera uses the `ads_offset` values;
- `FirstPersonCamera.transformForFrame` reads the same constrained pose as the weapon.

### 3.3 Reload behavior

`WeaponViewController` has one deliberate rule for reloads:

- a reload (normal or empty) owns the `ads_offset` group authored in its own clip;
- entering ADS before or during reload must produce the same retention at the same clip time;
- releasing and re-engaging ADS during reload must not latch a different idle retention;
- the return cross-fade retains the reload's authored value until the fade resolves;
- only after the reload return fade does the idle retention take over.

The idle-retention fallback remains for shot/inspection/equip compositions, but is suspended for
the whole reload. This is the fix that made ADS reload positioning deterministic.

### 3.4 Actual render order

From `FirstPersonWeaponPass`, `WeaponViewController` and `FirstPersonCamera`:

1. Base pose cross-fade (idle/walk/action).
2. Movement overlay composition.
3. Aiming overlay composition.
4. ADS constraint on the gameplay `base` and optional `camera`.
5. Camera-bone compensation.
6. Kickback + sustained-recoil pose transform (`WeaponRecoilPose`).
7. Weapon sway.
8. ADS placement blend `default_view` → `aiming_view`.
9. `WeaponRenderer` submission.

`WeaponRecoilPose` only appends a camera-space pose-stack transform. Sustained recoil never reads
or writes `ads_offset`, `base` animation channels or retention. If a burst is active/recovering
during a reload, its pose offset is composed on top; that is composition, not an ADS regression.

## 4. Bedrock animations

`AnimationSampler` evaluates an animation at a time and returns an immutable `WeaponPose`:

- channels: `rotation`, `position`, `scale`;
- missing channel = `null`, never an invented zero;
- explicit zero stays zero (e.g. a scale zero hides a bone);
- linear interpolation is component-wise;
- Catmull-Rom is used when either endpoint of a segment declares `lerp_mode: "catmullrom"`;
- before the first keyframe: first outgoing value;
- after the last keyframe: last outgoing value;
- exact keyframe: outgoing value;
- one-keyframe channel: constant.

`WeaponPoseBlend` uses shortest-arc rotation blending for cross-fades. `WeaponTransition` ports
TaCZ's cross-fade behaviour: outgoing pose frozen at the switch, incoming clip keeps running,
ease-out curve, no restart at the end.

`ads_offset` is just a normal bone group in the animation document. It is evaluated by the sampler
with the rest of the clip and then consumed by `AdsConstraint`.

Shipped AK-74M examples observed in the source:

- `anim.model.aiming_offsets` — short 0.125 s loop with `ads_offset` plus hand positions;
- `anim.model.idle` — 4.8833 s loop with `base`, `ads_offset`, hands;
- `anim.model.reload` — 2.65 s with `base`, `camera`, `ads_offset`, magazine and hands;
- `anim.model.reload_empty` — 3.9 s with the same plus `charging_handle`.


## 5. Blockbench 5.2.2 plugin API findings

Verified against the installed Blockbench 5.2.2 `app.asar` source and the official v5.2.2 tree.

### 5.1 Loading model

- A plugin is one script. `Plugins#runCode` evaluates the file with
  `new Function('requireNativeModule', 'require', code + ...)`.
- `plugin.js` is not an ES module. There is no local-file `import` or relative module loader.
- `require`/`requireNativeModule` is a scoped native-module bridge, not a bundler. It is for
  Electron/native modules, not for `./src/foo.js`.
- Decision: source is written as IIFE modules and concatenated into one generated `plugin.js` by
  `build.py`. No bundler or dependency is required.

### 5.2 Registration and lifecycle

`Plugin.register(id, data)` accepts:

- `title`, `author`, `description`, `about`, `icon`, `tags`, `version`;
- `variant: 'both' | 'desktop' | 'web'`;
- `min_version`, `max_version`;
- `dependencies`, `contributes`;
- `onload`, `onunload`, `oninstall`, `onuninstall`.

`BarMenu`, `Action`, `Panel` and `Setting` have their own `delete()` methods, which the runtime
uses in reverse order. `Blockbench.on(...)` returns a deletable handle; all handles are removed on
unload. This makes disable/enable and reload safe.

### 5.3 Menu and actions

- `new BarMenu(id, items, {name, icon})` registers a menu-bar menu immediately.
- `MenuBar.addMenu(menu, positionId)` reorders it; the plugin inserts after the native `tools` menu.
- `new Action(id, {name, description, icon, click, condition})` creates a global action.
- Actions can be placed directly in a `BarMenu` structure.
- `menu.delete()` removes the menu and its label.

### 5.4 Panel

`new Panel(id, options)` accepts:

- `name`, `icon`, `optional`, `growable`, `resizable`, `min_height`;
- `default_position` / `mode_positions`;
- `condition`;
- `component`, a Vue component object;
- `form`, `toolbars`, `insert_before`, `insert_after`.

The plugin uses a Vue component with `data`, `computed`, `methods` and a plain `template`.
The component is presentation-only. A sidebar panel is folded/unfolded through
`panel.fold(false|true)`, refreshed with `panel.update(true)`, and focused with the global
`setActivePanel(panel.id)`.

### 5.5 Settings

`new Setting(id, data)` supports:

- `type: 'toggle' | 'number' | 'text' | 'password' | 'select' | 'click'`;
- `value`, `category`, `name`, `description`, `onChange`;
- `min`, `max`, `step`, `options`, `condition`.

`Setting.delete()` removes it from the settings store and category. The plugin uses the existing
`export` category because creating a brand-new settings category through
`Settings.addCategory(...)` expects the settings dialog instance to be available; that is not a
safe assumption while plugins are loading. Settings still remain associated with this plugin and
persist across disable/enable.

### 5.6 Project detection

- Bedrock Entity Model: `Format.id === 'bedrock'`.
- Bedrock Block: `Format.id === 'bedrock_block'` (not a weapon model).
- `Project`, `Format`, `Group.all`, `Animation.all`, `Texture.all` are available globally.
- `Group` objects carry `name`, `parent`, `children`, `project`.
- `Project.display_settings` and `DisplayMode.slots` are the native Bedrock display-value store.
  `DisplaySlot` supports rotation, translation, scale, rotation/scale pivots and mirroring.
  The ARG bridge reads and writes these native slots for the seven ARG contexts; the durable ARG
  document remains `Project.arg_weaponry_display`.
- `Codecs.bedrock` is the native Bedrock geometry exporter. Animation data uses the Bedrock
  animation codec. The complete exporter must reuse these instead of writing a second format.

### 5.7 API limitations relevant to later phases

- No local ES-module plumbing in `plugin.js`; use the generated bundle.
- `Panel` has no `open()` method; use `fold(false)`, `update(true)` and `setActivePanel`.
- A custom settings category is not safe to assume during load; existing categories are used.
- The built-in display transforms expose `rotation_pivot` / `scale_pivot` / `mirror`; the ARG mod's
  display loader only reads translation, rotation and scale. The bridge must not write the extra
  keys into ARG display JSON unless the mod is extended.
- `DisplayMode.slots` is the Java display-slot list; the ARG mod's loader also accepts `none`
  and uses `on_shelf`, so the plugin keeps its own researched context list rather than depending
  on that UI list alone.
- No stable public API exists for evaluating Blockbench's native animation interpolation outside
  the Blockbench animation engine. A future ADS preview must use `Animation`/`Animator` sampling
  or a pure port of the mod's sampler; it must not approximate the result.
```

## 6. Native Display bridge implementation (Phase 3)

### 6.1 Verified native Display data model

Extracted from the Blockbench 5.2.2 `app.asar` source map
(`js/display_mode/display_mode.js`, `js/display_mode/DisplayModePanel.vue`, `js/undo.js`,
`js/formats/bedrock/bedrock.js`, `js/formats/bbmodel.js`, `js/io/project.ts`).

- `Project.display_settings[slot]` holds `DisplaySlot` instances. `Blockbench.DisplaySlot` and
  `window.DisplaySlot` are exposed globals, so plugin code can create a slot and call `update()`.
- A slot stores `translation`, `rotation` (degrees), `scale`, `rotation_pivot`, `scale_pivot`,
  `mirror` and `fit_to_frame`.
- `DisplayMode.updateDisplayBase()` writes the slot into `DisplayMode.display_base`:
  - `position` = translation directly (model units, 16 per block);
  - `rotation` = degrees converted to radians;
  - `scale` = scale, with `(value || 0.001) * (mirror ? -1 : 1)`.
- `DisplayMode.slots` (from `displayReferenceObjects.slots`) contains:
  `thirdperson_righthand`, `thirdperson_lefthand`, `firstperson_righthand`,
  `firstperson_lefthand`, `ground`, `gui`, `head`, `embedded`, `fixed`, `on_shelf`.
- For `*lefthand` slots the native scene negates `translation.x` and `rotation.y/z`, reproducing
  the game's view-level X mirror.
- For `on_shelf` with `Project.shelf_align_bottom === false`, the native scene forces
  `display_base.position.y = 0`; the slot value itself is not changed.
- `rotation_pivot` and `scale_pivot` are applied to `display_base.position` when non-zero.
- The native panel clamps scale to `0..4` and translation to `-80..80` on focus-out.
- `Format.display_mode` is `false` for the Bedrock Entity format (`Format.id === 'bedrock'`).
  Consequently `js/formats/bbmodel.js` does **not** write `model.display` for these projects.
  `arg_weaponry_display` is a `ModelProject` property and is written by `Codecs.project.compile()`.
  Native display settings are nevertheless loaded from Bedrock `item_display_transforms` when a
  geometry file is opened (`DisplayMode.loadJSON`) and are exported to `item_display_transforms`
  by `Codecs.bedrock`.

### 6.2 Context mapping

All seven ARG contexts have a native Blockbench slot with the same identifier, including
`on_shelf` (`DisplayMode.loadShelf()` → `loadDisp('on_shelf')`):

| ARG context | Native slot | ARG transform source |
| --- | --- | --- |
| `thirdperson_righthand` | `thirdperson_righthand` | native `DisplaySlot` |
| `thirdperson_lefthand` | `thirdperson_lefthand` | native `DisplaySlot` |
| `gui` | `gui` | native `DisplaySlot` |
| `ground` | `ground` | native `DisplaySlot` |
| `head` | `head` | native `DisplaySlot` |
| `fixed` | `fixed` | native `DisplaySlot` |
| `on_shelf` | `on_shelf` | native `DisplaySlot` |

The mapping is an explicit table in `src/display/native.js`, not a name transformation. Native
`firstperson_righthand`, `firstperson_lefthand` and `embedded` are listed as native-only and are
never written into or read from the ARG document.


### 6.3 Units, rotation order and left-hand semantics

ARG's authoritative matrix is `T(translation / 16) * Rz * Ry * Rx * S`. Blockbench's native scene
uses the slot numbers directly in model space. Because Blockbench model units are 16 per block,
the number is numerically identical to ARG's authored 1/16-block value:

- a native `translation` of `[16, -2.75, 0.5]` moves the model 16 model units (one block);
- ARG's `[16, -2.75, 0.5]` is divided by 16 inside `DisplayTransformMatrix` into one block;
- therefore the bridge copies translation unchanged. Dividing or multiplying in the bridge would
  apply the conversion twice.

Scale is likewise copied unchanged: both formats multiply after the rotation. Zero scale stays `0`
in ARG data; Blockbench's `(scale || 0.001)` is viewport-only. Negative ARG scale is represented in
the native slot as `scale = abs(value)` with `mirror = true`, and folded back into a negative ARG
scale when read.

Blockbench's Three.js `Euler` default order is `XYZ`, which composes `Rx * Ry * Rz`. ARG composes
`Rz * Ry * Rx`. While the ARG display workspace is active, `DisplayMode.display_base.rotation.order`
is set to `ZYX` (`Rz * Ry * Rx`) and restored to the previous order on exit or unload. The authored
rotation numbers are not changed.

The static item path also applies Blockbench's model-group position `(0, -8, 0)` model units, because
the native Display viewport gives `Project.model_3d` exactly that offset inside `display_base`. The
Minecraft side applies the same alignment in `ViewBoneTransform.staticItemPlacement()`, so the
complete contract is:

```text
Minecraft (static):  [T(±0.5, 0.5, 0.5) * T(-0.5, -0.5, -0.5)] * T(t/16) * Rz * Ry * Rx * S
                       * [ (1/16) * mirrorX * T(0, -8, 0) ] * geometry
Blockbench preview:  T(t) * Rz * Ry * Rx * S * T(0, -8, 0) * geometry, in model units
```

The bracketed item transform is vanilla's, and the translation in it only cancels vanilla's own
`translate(-0.5, -0.5, -0.5)`; the net effect of the two brackets is the identity.

`src/display/transform.js` exposes the same pair as `composeForArg()` (the `display_base` matrix) and
`composeForStaticItem()` (the matrix including the model-group offset, in block space). The offset is
model normalisation, not authored data: it is never written to the ARG document.

No context receives an additional frame rotation on the Minecraft side. In particular the third-person
hands use vanilla's `ItemInHandLayer` frame plus the authored display transform and nothing else:
`StaticWeaponPlacement.localTransform()` is the single builder both the world item model and the
in-game editor preview call. A weapon that has to be pitched in the hand authors that pitch in its
`display_views` rotation, exactly like a vanilla `item/handheld` display. A hidden `Rx(-90)` hand-frame
correction used to be applied outside the authored transform, which rotated the authored translation
into an axis the Blockbench preview never showed (a `Y` translation moved the weapon backwards rather
than up) and made Hand/Blockbench parity impossible. `M100DmrDisplayCompatibilityTest` now asserts the
parity for all seven contexts through that same builder.

For `*lefthand` slots Blockbench's `updateDisplayBase()` negates translation X and rotation Y/Z.
This is the view-space X mirror `M * argMatrix * M` (with `M = scale(-1, 1, 1)`), not a change of
authored values. The ARG document therefore keeps the unnegated values and no left-hand negation is
applied in the bridge. The live suite verifies the resulting native matrix against
`M * composeForViewport(arg) * M`.

### 6.4 Synchronization mechanism

Blockbench 5.2.2 has no display-specific Blockbench event. The supported alternatives were
evaluated:

1. **`Blockbench.on('finish_edit')`** — fires for native slider commits, resets, preset/paste and
   undo entries; `event.aspects.display_slots` lists the edited slots. It does not fire while a
   slider is being dragged.
2. **`undo` / `redo`** — fire when history is restored.
3. **`select_mode` / `unselect_mode`** — fire when the Display workspace is entered/left.
4. **`render_frame` polling** — reliable but runs every frame; rejected.
5. **Wrapping `DisplayMode.updateDisplayBase()`** — the public function every native slider input,
   numeric commit, reset, mirror toggle, preset, paste, undo restore and `loadDisp()` context switch
   calls. The wrapper forwards arguments and the return value unchanged, calls the original first,
   and only observes `DisplayMode.display_slot`.

The implemented mechanism is (5) plus (1), (2) and (3) as redundant coverage. The wrapper is
installed only while the ARG Display workspace is active and removed on exit or plugin unload.
This is the least fragile option because it is the exact funnel the native UI itself uses; the
trade-off is that it observes an internal-but-public function rather than an official event. If a
future Blockbench version stops calling it, commits still arrive through `finish_edit`, so the ARG
document remains consistent (only live drag updates would lag until commit).

`finish_edit` is also used as the safety net when the observer is unavailable. `undo`/`redo`
resynchronize all seven contexts. `select_mode` hydrates native slots from the ARG document, applies
the ZYX rotation order and installs the observer. `unselect_mode` removes the observer and restores
the original rotation order.

Project load has a separate ordering issue: `select_project` fires before a codec has parsed the
project data and before `ModelProject.properties` are merged, so the ARG property is not readable
yet. The editor also listens to the `parsed` event on `Codecs.project`, `Codecs.bedrock` and
`Codecs.bedrock_old` and re-reads the durable document there. This is what makes save/reopen work
when the plugin is enabled before a project is opened, which is the normal installed-plugin flow.

### 6.5 Native ownership, hydration and omitted fields

- The seven ARG contexts are ARG-owned while the plugin is active. Native-only contexts are never
  touched.
- On project load and workspace entry, declared ARG contexts are written into native `DisplaySlot`s.
  Omitted ARG fields are written as native defaults so the viewport represents the ARG document.
  `rotation_pivot`/`scale_pivot` are cleared for written contexts because ARG has no pivots.
- Import replaces the whole ARG document, so all seven native slots are projected and contexts
  absent from the file are reset to native defaults. `firstperson_*` and `embedded` remain untouched.
- Native edits are compared against a per-context snapshot taken after the last synchronization.
  A field is written to ARG when it is already declared or when it actually changed. Undeclared
  fields that remain at their native defaults are not materialized, which is what keeps omitted
  properties omitted. Context switching reads only the selected native slot.
- "Use native values" is an explicit, user-triggered full read of native values (`force`).


### 6.6 Display document model

`src/display/config.js` remains the single authority for import/export. It stores a transform
property only when it is present in the source document or edited by the native editor. Missing
`translation`, `rotation` or `scale` fields are never materialized during import or export. The
canonical export schema is:

```json
{
  "animations": "namespace:path",
  "model": "namespace:path",
  "texture": "namespace:path",
  "slot": "namespace:path",
  "display_views": {
    "context": {
      "translation": [0, 0, 0],
      "rotation": [0, 0, 0],
      "scale": [1, 1, 1]
    }
  }
}
```

Only those five top-level keys and only `translation`, `rotation`, `scale` per context are written.
`rotation_pivot`, `scale_pivot`, `mirror` and unknown contexts are rejected with import warnings.
The legacy `display` key is accepted and exported as `display_views`, matching
`WeaponDisplayLoader`'s precedence rule.

### 6.7 Project persistence

`Property(ModelProject, 'object', 'arg_weaponry_display')` is registered with `exposed: false`, so
it has no editor UI but is copied by `Codecs.project.compile()` and merged on load. Storage is only
created for Bedrock Entity projects. The property registration intentionally survives plugin
unload, so disabling/reloading the plugin cannot cause a subsequent project save to drop the ARG
document. Native `display_settings` are derived data for these models and are re-hydrated from the
ARG document after a `.bbmodel` reopen, because `Format.display_mode === false` means Blockbench
does not persist `model.display` for the format.

### 6.8 Limitations discovered

- `Format.display_mode` is `false`, so the native Display mode button is hidden. The plugin keeps
  selecting `Modes.options.display` explicitly; this is the only way to reach the native controls.
- The native Display panel clamps scale to `0..4` and translation to `-80..80` on focus-out. Larger
  ARG values are preserved until that field is edited in the native UI.
- `rotation_pivot`/`scale_pivot` have no ARG representation. ARG hydration clears them for written
  contexts; the panel warns if other contexts still use them.
- `on_shelf` Y translation is not visualized when the project's `shelf_align_bottom` is false.
  The ARG value is still synchronized and exported; the panel warns while that context is active.
- `.bbmodel` does not persist native `display_settings` for Bedrock Entity. The ARG project
  property is the durable store; native slots are reconstructed on load.
- The native context selector is driven by clicking its label (`#display_bar label[for="..."]`) or
  by the native `DisplayMode.load*()` functions, so the radio state and scene stay consistent.
  No fake selector or fake workspace is created.

### 6.9 Verification

Pure contract tests (`python3 tools/run-tests.py`) cover: the seven-context mapping, native-only
contexts, translation identity, mirror folding, hydration/defaulting/pivot clearing, baseline-based
materialization, per-context isolation, left-hand mirror math, zero scale, canonical import/export,
project property registration, observer transparency/muting/restoration and the absence of
duplicate transform controls. Result: **50/50**.

Live tests (`python3 tools/live-check.py`) run against Blockbench 5.2.2 desktop and the actual
AK-74M Bedrock Entity project (28 elements, 26 polygon meshes, 2 cubes, 38 bones/groups, one
texture). The sync phase imported the mod's real `ak74m.json`, opened the native Display workspace,
drove native sliders and context labels, exercised all seven contexts, left-hand values, zero scale,
omitted fields, export, `Codecs.project.compile()`, plugin disable/re-enable and the geometry hash.
The reopen phase opened the compiled `.bbmodel` in a fresh session and verified the restored
document, native hydration and geometry. Results: **28/28** sync checks and **5/5** reopen checks.



## 7. ARG Animated Model entry (Stage A)

### 7.1 Blockbench New Tab mechanism

The start screen (js/interface/start_screen.ts) builds its New Tab list from the live `Formats` and
`ModelLoader.loaders` objects. For every entry with `show_on_start_screen !== false` it uses
`category` as the section, `icon` through `Blockbench.getIconNode`, and `format_page` for the
description and create button. Pressing the button calls `entry.onStart()` and then `entry.new()`.

`ModelFormat` (js/io/format.ts) provides the default `new()` that calls `newProject(this)`. A plugin
can override `new()` to run arbitrary registration code. `ModelFormat.delete()` removes the entry.

### 7.2 The implemented entry

`src/project/newProject.js` registers a launcher `ModelFormat` with id `arg_animated_model`:

- `name: 'ARG Animated Model'`, `category: 'minecraft'`;
- the ARG reticle data-URL icon (accepted by `getIconNode`);
- `can_convert_to: false`, `show_on_start_screen: true`;
- `new()` delegates to `newProject('bedrock')`, i.e. the real native Bedrock Entity format.

The launcher is never assigned to a project. The created project uses `Formats.bedrock`, its codec,
animation mode, display mode, Bedrock manager and polygon mesh support. Creation then:

- registers/ensures the `arg_weaponry_display` project property;
- sets `Project.name = 'arg_animated_model'` and `geometry_name = 'arg_weapon'`;
- adds the required ARG `base` root when the new project has no groups;
- selects Edit mode and opens the ARG Weaponry panel.

Optional ARG bones (`ads_offset`, `camera`, `views`, `default_view`, `aiming_view`) are not invented.
The entry is removed by `format.delete()` on plugin unload. `StartScreen.vue.$set/$delete` is used
because the start-screen Vue instance captured the `Formats` object before plugins loaded.

### 7.3 Verification and limitations

Live: the entry appears in the Minecraft category, creates a Bedrock project in Edit mode with the
`base` root and ARG property, compiles with `meta.model_format: 'bedrock'`, survives save/reopen,
normal Bedrock creation still works and the actual AK-74M still opens with 28 elements / 26 polygon
meshes / 38 bones. Result: **6/6** project checks and **3/3** reopen checks.

The launcher is a registered format object for the New Tab, but it is never selected as a project
format. If Blockbench later changes the start-screen contract, the delegation must be updated; the
entry does not clone the Bedrock format or its codec.

## 8. ARG ADS workspace (Stage B)

### 8.1 Authoritative Java sources

The preview was ported from the current mod source, not from documentation:

- `weapon/aiming/AdsConstraint.java` — retention and correction.
- `client/recoil/WeaponRecoilPose.java`, `WeaponSway.java`, `FirstPersonWeaponPass.java` — the
  post-constraint recoil/kickback/sway transforms, which never read or write ads_offset.
- `client/animation/WeaponViewController.java` — `adsRetention`, `preserveAdsRetention`,
  `reloadingAds`, `retentionOf`, reload/action/composition state.
- `client/camera/CameraBoneAnimation.java`, `CameraComposition.java`, `FirstPersonCamera.java` —
  camera-space orientation, inverse view rotation and camera position.
- `client/render/ViewBoneTransform.java`, `ViewPlacement.java`, `AnimatedBoneTransform.java` —
  anchor placement, mirror, ZYX composition and pose application.
- `weapon/model/RotationConvention.java`, `BoneTransformPolicy.java` — authored + animated rotation
  and the ZYX camera-space target.
- `weapon/animation/AnimationSampler.java`, `WeaponPose.java`, `SampledBone.java` — missing-channel
  and interpolation semantics.
- `weapon/model/ModelBoneNames.java` — `base`, `ads_offset`, `camera`, `default_view`,
  `aiming_view`.

### 8.2 Blockbench APIs used

- `new Mode('arg_ads', {onSelect, onUnselect, condition, selectElements:false,
  hidden_node_types, default_tool})` — a genuine workspace. `Mode.select()` calls `onUnselect` on
  the previous mode, so scene cleanup runs before Edit/Paint/Display/Animate re-enter.
- `new Tool(ARGWO.ADS_TOOL_ID, {modes:['arg_ads'], selectElements:false, ...})` — a read-only
  default tool. It prevents element selection/drags in the outliner and viewport.
- `new Panel(ARGWO.ADS_PANEL_ID, {condition: () => Modes.arg_ads, component})` — the ARG ADS panel.
- `BoneAnimator.interpolate('rotation'|'position'|'scale')` — Blockbench's own sampler, using
  `animation.time` (derived from `Timeline.time`) and its linear/Catmull-Rom/bezier/quaternion
  handling. `false` is a missing channel; an array is present, including explicit zeros.
- `Animation.all`, `Animation.length`, `Animation.loop`, `Animator.MolangParser.context.animation`.
- `THREE.Object3D.clone(true)`, `Canvas.scene`, `Preview.selected.loadAnglePreset`,
  `Preview.selected.setProjectionMode`, `Canvas.show_gizmos`, `three_grid.visible`,
  `Canvas.ground_plane.visible`.
- `project.model_3d.visible` — the only change to the original scene; restored on exit.


### 8.3 Space conversion used by the preview

Blockbench imports a Bedrock file into the same authoring space its viewport, Minecraft model space
and the renderer's camera space use (X mirrored once). The Java code converts raw Bedrock numbers
with `M = diag(-1,1,1)` and `RotationConvention.toRenderSpace`.

For a Blockbench project value `p_bb = M p_raw` and a Blockbench rotation triple, the Java anchor
placement `S * M * R_raw^-1 * T(-q_raw)` is equivalent in Blockbench space to
`S * R_bb^-1 * T(-q_bb)` with `S = ViewBoneTransform.SCALE = 0.42` (model units; Java uses
`0.42/16` block units for the same physical size). The preview therefore uses the authored
Blockbench group origins/rotations directly, with no second mirror.

Retention is invariant under the per-axis sign mirror: `abs(authored_raw + animated_raw)` equals
`abs(authored_bb + animated_bb)` for rotation, and `abs(position_raw)` equals
`abs(position_bb)` for position. The preview applies `AdsConstraint.correct` to the Blockbench-space
animated deltas, which is the mirror of the Java-corrected raw delta and therefore the same visual
result.

`ViewBoneTransform.pivotInModelSpace` is reproduced by applying each ancestor's authored rotation
around its pivot to the anchor pivot. The anchor orientation is the root-to-anchor product of ZYX
quaternions. `ViewPlacement.blend` is reproduced with translation lerp, shortest-arc quaternion
slerp and uniform scale lerp.

### 8.4 AdsConstraint reproduction

The preview implements, per axis:

- rotation retention = `clamp(abs(authored ads_offset rotation + sampled ads_offset rotation), 0, 1)`;
- position retention = `clamp(abs(sampled ads_offset position), 0, 1)`;
- corrected = `animated + animated * (retention - 1) * progress`;
- base only when both `base` and `ads_offset` exist;
- camera when enabled and not the master, using either the same retention arrays or
  `camera_constraint_modifier` for all six axes;
- scale is never corrected; `ads_offset` is never corrected.

`src/ads/constraint.js` is pure and contract-tested against these rules; `src/ads/workspace.js`
supplies the sampled pose and applies the result to the preview clone.


### 8.5 Animation, reload and camera rules

**Sampling.** The workspace selects one authored clip and calls
`BoneAnimator.interpolate` for all three channels while temporarily setting `Timeline.time` and the
Molang animation context, then restores both. Missing channels stay `null`, arrays (including
`[0,0,0]`) stay present. The result is applied as additive position, additive Euler rotation
(authored + animated in one ZYX matrix) and multiplicative scale, exactly like Blockbench's own
`BoneAnimator.displayFrame`, to the cloned bone objects.

**Runtime state.** The mod's `WeaponAnimationController`, idle selection, movement/aim overlays,
animation controllers and cross-fades are not simulated in this first iteration. The panel says so.
This is an initial single-clip preview, not a claim of runtime animation parity.

**Reload.** `WeaponViewController.reloadingAds()`/`preserveAdsRetention` make a reload own its
authored `ads_offset` for the whole clip and its return fade. The preview never applies the idle
fallback to a reload. The **Lock reload retention** button captures the reload's effective
`ads_offset` sample and keeps using it after switching to an idle/aim clip, which is the explicit
representation of the retained return transition. Action clips without `ads_offset` use the last
sampled ADS retention, matching `preserveAdsRetention`; a reload never does.

**Camera.** `CameraBoneAnimation` computes the bone orientation change `D` from the animated chain
relative to the rest chain and applies `D^-1` to the Minecraft camera. The preview computes the same
ZYX quaternions in Blockbench space, exposes `orientationChange` and `viewRotation`, and reports the
camera position in model units and blocks (`0.42/16`). It does not drive Blockbench's inspection
camera with the Minecraft composition, because the exact result depends on the live player camera
and CameraComposition. Camera scale is ignored, as in the mod.

### 8.6 Isolation and lifecycle

- The original `Project.model_3d` is only hidden; it is never reparented, rescaled or rotated.
- A deep clone is added under a new `arg_ads_preview_root` in `Canvas.scene`. Bone transforms are
  reset from the authored `Group` data, then the sampled/corrected pose is applied to the clone.
- Geometry and materials are shared by the clone; they are never disposed or edited. Removing the
  root is sufficient, and the original geometry hash is unchanged.
- Snapshot/restore covers model visibility, `Canvas.show_gizmos`, grid/ground visibility, camera
  position/quaternion/zoom/projection and the controls target.
- `onUnselect` (mode switch), project change, plugin unload and `dispose()` all remove the root and
  restore the snapshot. A project change exits the workspace instead of cloning another tab's model. Repeated entry recreates the clone from scratch.
- `finish_edit`/`undo`/`redo` refresh the clone so edits made while the workspace is open are
  reflected; the workspace itself never starts an undo edit.
- The native Display editor remains untouched. It is entered/exited normally after ARG ADS.

### 8.7 Verification and remaining limitations

Live against Blockbench 5.2.2 Desktop and the actual AK-74M (28 elements, 26 polygon meshes, 2
cubes, 38 bones) with its real animation file (17 clips): **16/16** ADS checks, plus **50/50**
contract tests. Verified: mode/panel registration, mounted panel slider/number wiring, missing-bone
warnings, idle sampling, exact retention/correction against the Java formula, hip/ADS/intermediate
placement blending, reload ownership and lock, action fallback, camera modifier correction and
quaternions, scene/camera restoration, repeated entry, Paint/Animate/Display/Edit switching,
disable/re-enable while active, native Display sync, unchanged geometry and animation data.

Remaining limitations:

- No runtime idle/reload/aim/movement layer selection or cross-fade simulation.
- No animation controller evaluation.
- The reload return transition is represented by the explicit retention lock, not a full timeline.
- Reload/action classification uses the animation clip name (`reload`, `fire`, `inspect`, `draw`, ...); the weapon definition is not read.
- The camera modifier is manual; the weapon definition's `camera_constraint_modifier` is not auto-loaded.
- WeaponRecoilPose/WeaponSway/FirstPersonWeaponPass recoil and sway transforms are not simulated;
  they are applied after the constraint and are independent of ads_offset.
- Camera values are inspected, not applied to Blockbench's camera.
- The model's authored anchor and bone transforms are read from the project space; a future
  Bedrock-file-direct preview would need the raw mirror conversion.



## 9. Project isolation and optional Meshy integration (0.5.1)

### 9.1 Why identity cannot be inferred from geometry

Ordinary Bedrock Entity and Bedrock Block projects can contain `base`, `ads_offset`, `camera`,
polygon meshes, or even all ARG bone names. Treating those facts as project identity makes ARG
panels and compatibility warnings appear on unrelated models. Identity therefore comes only from
persisted ARG data:

- `ModelProject.arg_weaponry_project === true` is the explicit persisted marker.
- Legacy projects are recognized from a non-empty `arg_weaponry_display` document (display views or
  persisted resource identifiers), or from the legacy `geometry_name = "arg_weapon"` /
  `name = "arg_animated_model"` identifier written by the ARG Animated Model creator.
- Bone names, mesh counts, vertex data and current geometry are never consulted for identity.

`src/core/arg-project.js` owns registration, pure recognition and marking. The marker property is
`exposed: false` and overrides `Property.copy` to emit only `true`, so ordinary projects cannot gain
`arg_weaponry_project: false` on save. The display property's copy likewise omits the empty ordinary
default. The display editor only reads/hydrates/persists when the project is ARG; it releases any
native observer and clears its local config for ordinary projects.

Panel conditions (`PanelOptions.condition`) and ARG-only `Action.condition` entries evaluate the
marker on every refresh. The ARG ADS `Mode` condition combines the marker with the Bedrock Entity
format, and `workspace.enter/open` repeat the guard. Project selection, new project, close project,
format change and codec-parsed events refresh the conditions, so no stale panel survives a tab
switch. Legacy ARG projects are not marked merely by opening them; an explicit ARG edit/import or
full workspace use persists the marker.

### 9.2 Blockbench plugin dependencies

`Plugin.register(id, data)` accepts `data.dependencies: string[]`. Blockbench resolves and installs
those plugins before the dependent plugin; there is no optional-dependency field. The Meshy plugin
file identifies itself as:

```text
id: "meshy"
name: "Meshy"
version: 1.0.5
repository: https://github.com/Shadowkitten47/Meshy
```

ARG does **not** declare `dependencies: ['meshy']` because core ARG compatibility, identity,
display editing, ADS preview and `.bbmodel` storage work without Meshy. A hard dependency would
make the whole ARG plugin unavailable whenever Meshy is missing or disabled. Instead
`src/core/meshy.js` detects `Plugins` by the exact ID `meshy` and degrades polygon-mesh-specific UI.

### 9.3 What Meshy actually exposes

Meshy has no public API object. Its `onload` sets `Formats.bedrock.meshes = true` and
`Formats.bedrock_old.meshes = true`, registers three settings, and attaches Bedrock codec
`parsed`/`compile` listeners that convert `poly_mesh` into native `Mesh` elements and back. Its
`onunload` clears those flags and listeners.

- `Format.meshes` is the native capability flag for general polygon `Mesh` elements and is the
  flag Meshy toggles.
- `Format.texture_meshes` is a separate native Bedrock flag (texture meshes) and is true without
  Meshy; it is not evidence that `poly_mesh` export works.

`src/core/meshy.js` therefore uses `Format.meshes` plus `Plugins` ID/enabled state. It never mutates
`Format.meshes`, native Bedrock formats, Meshy codecs, or polygon geometry. The ARG panel and new
project notice report whether plugin `meshy` is active; when it is absent/disabled all core ARG
features remain available and only polygon-mesh authoring/export is flagged as unavailable.

### 9.4 Verification

Live against Blockbench 5.2.2 Desktop:

- ordinary Bedrock Entity: no ARG panels, warnings, menu actions or saved ARG fields;
- ordinary Bedrock Block: same;
- Meshy-enabled non-ARG project: same, with `Format.meshes` active;
- ARG Animated Model: marker, panels, actions, display editor and ADS remain available;
- existing ARG project: recognized from persisted ARG display data without mutation on open;
- tab switching: panel conditions and visibility update both ways;
- save/reopen: the explicit marker survives (new project) and legacy display identification persists;
- disable/reload: no stale panels or project fields, and ARG identity returns with the UI.

Results: **28/28** sync, **5/5** display reopen, **6/6** project, **3/3** project reopen,
**9/9** isolation, **3/3** isolation reopen, **16/16** ADS, **9/9** Meshy-enabled isolation and
**50/50** contract tests.

## 10. Hybrid cube + polygon mesh conversion (0.7.0)

### 10.1 What the native Bedrock conversion preserves

Blockbench 5.2.2's `ModelFormat.convertTo()` is the only supported format-migration path. Its
relevant behaviour for an ARG destination is:

- `this.select()` sets both `Format` and `Project.format` to Bedrock Entity, so a source project
  genuinely becomes a Bedrock Entity project;
- `centered_grid` is true for Generic Model, Bedrock Block and Bedrock Entity, so no X/Z shift is
  applied; `bone_rig` is also true for all three, so loose elements are not wrapped or re-parented;
- cube positions, dimensions, pivots, rotations, per-face UVs and texture UUIDs are not rewritten by
  the conversion; `optional_box_uv` keeps per-face UVs;
- the target Bedrock Entity has `animation_mode = true`, so animation clips are not cleared;
- `single_texture` is true, so ARG conversion is blocked when the source has more than one texture;
- `!this.meshes && old.meshes` removes `Mesh` elements. `bedrock_block.meshes` is false even when the
  project already contains Mesh elements, so Block → Entity preserves them without Meshy;
  `free.meshes` is true, so Generic Model → Entity removes them unless Meshy has set
  `Formats.bedrock.meshes = true`;
- splines, billboards, armature and other unsupported element kinds are removed when the target
  lacks them, so ARG detects and blocks those projects before conversion.

The implementation in `src/project/conversion.js` therefore:

1. classifies the source format (`bedrock`, `bedrock_old`, `bedrock_block`, `free`);
2. counts cubes, meshes, unsupported element types, textures and bone-level mixed geometry;
3. builds blocking reasons for multiple textures, unsupported elements and Generic Model meshes
   without Meshy;
4. calls `Formats.bedrock.convertTo()` only when the report has no blocking reason;
5. adds the ARG marker/display document after the native migration.

The native dialog's Create Copy path is reused unchanged: Blockbench copies the source project,
then calls the destination `convertTo()`. The original tab remains in its source format and without
the ARG marker.

### 10.2 Java loader and renderer

The Java side already has the hybrid representation:

- `BedrockGeometryParser` reads `cubes` and `poly_mesh` independently and appends both to the same
  bone's `List<BoneMesh>`; declaration order is retained.
- `BoneMesh.Source` distinguishes `CUBE` from `POLY_MESH`, and `WeaponRenderer.submitMeshes()`
  dispatches each mesh to `BedrockCubeRenderer` or `PolyMeshRenderer` with the same bone pose stack.
- `PolyMeshGeometryTest.severalPolyMeshesAndCubesShareOneBone()` verifies two `poly_mesh` blocks and
  one cube array on one bone, including polygon counts, triangle counts and source order.
- `GlowingBoneSelectionTest.cubesAndMeshesAreBothCovered()` verifies that a bone selection covers both
  geometry kinds.
- The shipped M100 DMR geometry is hybrid: 44 bones, 4 cubes and 19 `poly_mesh` blocks. It is the
  actual model rendered by the mod, so Minecraft already renders both kinds together.

No Java or rendering change was required for this phase.

### 10.3 Verification

Blockbench 5.2.2 Desktop, AK-74M project (`bedrock_block`, 2 cubes, 26 polygon meshes, 38 bones,
one texture):

- native **File → Convert Project → ARG Animated Model** with Create Copy:
  - copy: `bedrock`, ARG marker, 28 elements (2 cubes + 26 meshes), 38 bones, 1 texture,
    12 cube face texture references, 5,754 mesh vertices and 4,694 mesh faces unchanged;
  - original: still `bedrock_block`, no ARG marker, identical geometry.
- Generic Model conversion:
  - `bedrock_block → free` kept 2 cubes + 26 meshes;
  - with Meshy absent, ARG conversion was blocked and the project stayed `free` with all meshes;
  - with Meshy active, ARG conversion produced `bedrock` + marker with the same 2 cubes, 26 meshes,
    38 bones, texture, mesh vertices and faces.
- Meshy absent: `Formats.bedrock.meshes` stayed false and Mesh `.bbmodel` data survived; poly_mesh
  export still requires Meshy.

Contract tests: **58/58**. Java hybrid tests: `PolyMeshGeometryTest` and
`GlowingBoneSelectionTest` pass. The unrelated `ShippedCubeGeometryTest` suite has pre-existing
resource-path failures in this checkout; no Java source was changed by this phase.

### 10.4 Limitations

- ARG does not implement an independent Bedrock `poly_mesh` codec. Meshy remains required for
  polygon mesh export and authoring; ARG only preserves the `.bbmodel` Mesh data.
- A model with multiple textures must be atlased into one texture before ARG conversion. ARG/Bedrock
  Entity uses one texture per geometry.
- Splines, billboards, armature bones, texture meshes and generated item meshes are not rendered by
  ARG's Java loader; those projects are blocked rather than producing incomplete Minecraft geometry.
- Per-texture UV size and non-repeat wrap modes are normalised by the native migration and reported.
- Generic Model meshes without Meshy cannot be migrated safely; the command refuses rather than
  silently deleting them.



## 11. Camera, Stitched Textures and third-party compatibility (0.7.1)

### 11.1 Camera plugin representation

The installed Cameras plugin (id `cameras`, version 1.2.2) registers `CameraElement` with
`OutlinerElement.registerType(CameraElement, 'camera')`. Its saved representation is:

```text
type: "camera", uuid, name, position, rotation, fov, aspect_ratio,
linked_preview, camera_linked, visibility, export, locked, scope
```

It is editor-only: the preview controller builds a Three.js gizmo, but the Bedrock geometry compiler
(`F6`) only emits `Cube`, `Locator`, `NullObject` and `TextureMesh` children. Cameras are therefore
not weapon geometry and must not be rejected by the geometry classifier. They remain in the
`.bbmodel` project, can own camera animators (position/rotation/FOV), and are ignored by Bedrock
geometry export.

### 11.2 Texture Stitcher behaviour

The installed Texture Stitcher plugin (id `texture_stitcher`, version 1.0.7) removes all textures,
creates one bitmap named `stiched_texture`, draws the packed atlas into an offscreen canvas, remaps
every cube face and mesh face UV into the atlas, and sets both `Project.texture_width/height` and
`texture.uv_width/uv_height`. It has no project-level plugin property and no serialization hook
beyond the resulting texture/UV data.

Two distinct states must be preserved:

- the atlas **image** size (`texture.width/height`) can differ from its UV metadata;
- the authored **UV extent** can be 16 units while the atlas image is 1026×1283, which is valid:
  normalized UVs sample the same atlas correctly.

The native `ModelFormat.convertTo()` also clears `Project.unhandled_root_fields` at the start. That is
a separate data-loss risk for plugin root properties.

### 11.3 Conversion guard

`src/project/conversion.js` now does the following around a format migration:

1. classify `camera`/locator/bounding-box elements as editor-only, not unsupported geometry;
2. reject only known unsupported geometry (splines, billboards, armature, texture meshes, generated
   item meshes) and unknown element types for a format-changing conversion;
3. inspect authored UV extents, project UV resolution, texture UV metadata and atlas image size;
4. repair a desynchronised UV resolution only when the authored UV extent actually exceeds the
   current project resolution, choosing the smallest valid authored/atlas candidate;
5. rescale cube/mesh UVs with `UVSizeUtil.adjustProjectResolution()` when a per-texture atlas really
   uses a different image resolution, without regenerating pixels;
6. capture cube/mesh data, camera/editor element save data, texture metadata, animations and unknown
   root fields before the native migration;
7. restore those invariants afterwards; report missing elements, missing animators and changed
   texture image metadata instead of silently accepting them.

Cameras are not converted to cubes/meshes and are not exported by Bedrock geometry. Unknown root
fields are merged back into `Project.unhandled_root_fields`; unknown element types are never silently
dropped.

### 11.4 Actual project data

The latest installed backup (`backup_18.11.26_21.2_arg_animated_mod.bbmodel`, decoded directly from
its `<lz>` envelope) contains:

- **540 cubes, 31 meshes and 2 camera elements**;
- 14 animations;
- one `stiched_texture` at **1026×1283**, `uv_width/height` 1026×1283, `wrap_mode: limited`;
- `Project.texture_width/height = 16/16`, `box_uv = true`;
- authored UV extents **9.95768 × 15.1021** (so the 16-unit project space is valid and must not be
  inflated to 1026);
- `arg_weaponry_project: true` and a persisted ARG display document.

This confirms that the camera rejection was a classification bug, not unsupported weapon geometry,
and that a blanket `texture_width = texture.uv_width` rewrite would damage a valid 16-unit UV space.

### 11.5 Verification limits

Contract tests: **61/61**. Targeted Java hybrid tests remain green; no Java code was changed.

The final real-app verification launch was attempted against the 573-element project with Cameras,
Meshy and ARG loaded, but the host's Blockbench GPU process crashed before the project could be
converted. No further Blockbench launch was made because the task capped launches at three. Project
data was instead decoded directly from the compressed backup for the camera/UV facts above, and the
camera/stitch preservation paths are covered by the new contract tests. No Minecraft launch was made.

## 12. Action priority, ADS camera link and display-editor lifecycle (0.8.0)

### 12.1 Java animation priority

The inspection found that `WeaponViewController.overlayMovement()` deliberately
kept the locomotion layer at full weight and composed it additively onto every
action. That design made a walking/jumping gait visible during reload, inspection
and draw/holster. `AnimationActionPriority` now states the rule explicitly:

- reload, inspection and draw/holster suppress the locomotion pose entirely;
- firing keeps the additive gait, because a shot on the move is part of the gait;
- the locomotion timeline keeps advancing while suppressed, so it resumes in
  phase after the action;
- a suppressing action starts its cross-fade from the last displayed pose
  (including the overlays it removes), avoiding a one-frame offset snap.

### 12.2 ADS camera and animation

The Cameras plugin owns `CameraElement.linked_preview` and
`updatePreviewCamera()`. ARG ADS reuses that API: when a camera is linked to the
active `Preview`, the workspace calls `updatePreviewCamera()` on every
`render_frame` instead of applying its own framing. Clearing the link restores the
normal ADS framing. No second camera system or listener duplication was added.

Animation selection already used `BoneAnimator.interpolate`; 0.8.0 adds real-time
Play/Pause, restart and scrubbing driven by Blockbench's `render_frame` event. It
samples only the ADS clone and restores `Timeline.time`/Molang context, so
keyframes and project data are untouched.

### 12.3 In-game display editor

The reopen crash was reproduced from the crash report: on the second opening,
`syncScale` was still on, and `EditBox.setValue()` ran its responder before
`boxes[]` was fully populated, so `refreshScaleSiblings()` dereferenced a null
box. `init()` now suppresses responders during construction, assigns each box
before setting its value, and null-guards sibling synchronization. The PIP
renderer is also created per `GuiRenderer` because vanilla closes all PIP
renderers when its owner closes; reusing a singleton after that would reuse
closed GPU textures.

The preview now has an isolated orbit/pan/zoom camera (`DisplayPreviewCamera`),
with a documented default zoom; the live scene is still the existing PIP
renderer. The GUI context was removed from the editor's editable contexts while a
legacy `gui` entry is loaded/exported unchanged. `fixed` uses an item-frame
reference built from a backing panel and four border bars; `on_shelf` uses the
oak shelf inventory model with the weapon in front of its back panel. Both are
references only and never affect exported display JSON.

### 12.4 Verification status

Java regression tests for action priority, jumping, locomotion suppression and
resume, display values and preview camera pass, together with the existing
`WeaponViewControllerActionPriorityTest` and `WeaponViewControllerLocomotionTest`
suites. A real Fabric client was launched on X11 with the AK-74M held: the Display
Editor opened, closed and reopened without a new crash report; the six editable
contexts were present (GUI absent); the `fixed` and `on_shelf` references were
visible; left-drag orbit changed the preview. Pan and wheel zoom are covered by
`DisplayPreviewCameraTest` but were not exercised by a live mouse in that session.

The plugin contract suite remains 61/61 and `build.py --check` is up to date. The
host Blockbench GPU process fails under Wayland/Vulkan, and the X11 live attempt
timed out before a report, so the camera-link and playback paths could not be
exercised in a live Blockbench session here. They are implemented against the
installed Cameras plugin API (`CameraElement.linked_preview` /
`updatePreviewCamera()`) and Blockbench's `render_frame` event; the live harness
is available for a machine with a working GPU.
