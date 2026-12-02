# ARG Weaponry Workshop Origins — Blockbench Companion Plugin

Official Blockbench companion for the **ARG Weaponry Workshop Origins** Minecraft mod.

This repository contains **the ARG Blockbench authoring extension**: native project identity, explicit conversion of existing Bedrock Entity, Bedrock Block, legacy Bedrock Entity and Generic Model projects into ARG Animated Models, an empty ARG Animated Model starter, **Blockbench's native Display editor as the only transform editor** exposed as the **ARG Display** workspace tab, and the real `AdsConstraint` preview in a dedicated **ARG ADS** mode. ARG UI is shown only for explicitly marked ARG projects, so ordinary Bedrock Entity, Bedrock Block, Generic Model, Meshy-enabled and camera/stitched-texture projects remain outside ARG functionality. The plugin never rewrites cube/mesh geometry, bones, textures or third-party metadata; source-format conversion is delegated to Blockbench's native Bedrock migration, with an invariant guard that preserves plugin data and only adjusts UV coordinate space when an atlas requires it to keep the original visual result.

## Requirements

- Blockbench Desktop **5.2.2** (the installed API version this plugin was built against).
- The mod source in the sibling directory `../common` (research reference only).
- Python 3 for the deterministic build/test helpers.
- Chromium/Chrome for the headless contract tests (optional; the plugin itself needs no browser test runtime).

No npm dependencies are required. `package.json` is metadata only; `src/` is plain IIFE JavaScript.

## Project layout

```text
blockbench-plugin/
├── plugin.js                    generated loadable bundle
├── about.md                     optional plugin-manager About text
├── build.py                     concatenates src modules into plugin.js
├── package.json                 metadata/build/test scripts, no dependencies
├── README.md
├── src/
│   ├── core/
│   │   ├── constants.js         mod paths, bones, contexts, plugin ids
│   │   ├── arg-project.js       persistent ARG project identity and legacy recognition
│   │   ├── meshy.js             optional Meshy capability detection (plugin id meshy)
│   │   ├── compatibility.js     pure analysis + Blockbench project adapter
│   │   ├── runtime.js           onload/onunload lifecycle, menu/panel/settings state
│   │   └── settings.js          plugin settings descriptors + creation
│   ├── display/contexts.js      actual display_views contexts and transform fields
│   ├── display/transform.js      pure T*Rz*Ry*Rx*S matrix math and unit conversion
│   ├── display/config.js         import/export model that preserves omitted fields
│   ├── display/project-property.js project-scoped ARG display storage
│   ├── display/native.js         Blockbench DisplaySlot bridge, context map and conversions
│   ├── display/sync.js           native Display observer, rotation order and restore
│   ├── display/editor.js         stateful controller and file workflows
│   ├── ads/constraint.js        Java-parity retention, correction, placement and camera math
│   ├── ads/workspace.js         ARG ADS Mode, isolated clone, animation sampling and scene lifecycle
│   ├── ads/research.js          exact AdsConstraint / ads_offset contract
│   ├── project/newProject.js    ARG Animated Model New Tab entry and project initialization
│   ├── animation/research.js    Bedrock animation and reload contract
│   ├── exporter/export-plan.js  complete weapon export plan and safety rules
│   ├── ui/
│   │   ├── styles.js            scoped ARGWO panel CSS
│   │   ├── menu.js              dedicated menu + actions
│   │   ├── panel.js             compatibility/research panel
│   │   ├── displayPanelTemplate.js ARG Display panel template
│   │   ├── displayPanel.js      ARG Display controls and wiring
│   │   ├── adsPanelTemplate.js  ARG ADS controls and read-only inspection template
│   │   ├── adsPanel.js          ARG ADS panel wiring
│   │   └── about.js             read-only research dialogs
│   └── plugin-main.js           Plugin.register entry point
├── tests/
│   ├── test.html                headless test page
│   ├── run-tests.js             pure contract tests
│   └── live/
│       ├── sync-check.js        live native Display synchronization checks
│       ├── reopen-check.js      live save/reopen checks
│       ├── project-check.js     live ARG Animated Model checks
│       ├── project-reopen-check.js live ARG project save/reopen checks
│       ├── isolation-check.js   ordinary/block/Meshy/ARG panel isolation and reload checks
│       └── ads-check.js         live ARG ADS workspace checks
│   └── fixtures/ak74m.arg.bbmodel optional plain-JSON Bedrock Entity fixture for an explicit `--project`
├── tools/
│   ├── run-tests.py             headless Chromium runner
│   ├── cdp_client.py            dependency-free DevTools protocol client
│   └── live-check.py            Blockbench 5.2.2 desktop live verification
└── docs/
    ├── RESEARCH.md              source inspection findings
    └── INSTALL.md               install and verification
```

## Build

```bash
cd blockbench-plugin
python3 build.py
```

`plugin.js` is generated. Edit `src/` and rebuild; do not edit `plugin.js` by hand.

```bash
python3 build.py --check        # fail if plugin.js is stale
python3 tools/run-tests.py      # pure contract tests in headless Chromium
python3 tools/live-check.py --project /path/to/model.bbmodel  # real Blockbench desktop verification
```

## Install in Blockbench (desktop)

1. Build `plugin.js`.
2. Copy it into Blockbench's plugin directory:
   - Linux: `~/.config/Blockbench/plugins/arg_weaponry_workshop_origins.js`
   - Windows: `%APPDATA%/Blockbench/plugins/arg_weaponry_workshop_origins.js`
   - macOS: `~/Library/Application Support/Blockbench/plugins/arg_weaponry_workshop_origins.js`
3. **Install it once through Blockbench**: **File → Plugins → menu (top-right) → Load Plugin from File**, and select that `.js` file. Copying the file is not enough — Blockbench 5.2.2 only auto-loads plugins recorded in its `installed_plugins` list, and this action records it.
4. The dedicated **ARG Weaponry** menu appears in the menu bar and the **ARG Weaponry** panel can be opened from it.

For development, replace the file with a fresh `plugin.js` and use **File → Plugins → menu → Reload Plugins** (or restart Blockbench). Disable/enable is supported through normal Blockbench plugin controls.

## What the plugin provides

- Plugin registration with `Plugin.register(...)`.
- `onload` / `onunload` lifecycle, including removal of every menu, action, panel, setting and event listener.
- Dedicated **ARG Weaponry** menu.
- Main native Blockbench panel (ARG projects only) with compatibility status, bone contract, context list and research links.
- Plugin settings:
  - open panel on load;
  - require `base` root;
  - show research details;
  - default asset namespace;
  - auto-refresh panel.
- Project compatibility detection for marked ARG Bedrock Entity projects.
- A compact **ARG Display** companion panel that does not duplicate Blockbench's transform controls.
- Blockbench's native Display editor as the only translation/rotation/scale editor, exposed as the **ARG Display** workspace tab in the main toolbar for ARG projects.
- Native Display workspace navigation for the seven ARG contexts through Blockbench's own context selector.
- Synchronization of native Display edits into the `arg_weaponry_display` project document.
- ARG display JSON import and export with identifier preservation and omitted-field preservation.
- Resource identifiers and display configuration persisted in the project property, separate from geometry and animation data.
- Clear warnings for Blockbench-only state that ARG cannot represent (pivots, native-only contexts, shelf alignment).
- **ARG Animated Model** under Minecraft in the New Tab: a launcher that creates a native, empty Bedrock Entity project with the ARG marker and display property.
- **ARG Weaponry → Convert Project to ARG Animated Model**: converts a Bedrock Entity project in place (non-destructive), or migrates a compatible Bedrock Block, legacy Bedrock Entity or Generic Model through Blockbench's native Bedrock conversion. Unsupported data is reported before anything is changed.
- **File → Convert Project → ARG Animated Model**: the same conversion is offered as a destination in Blockbench's native Convert Project dialog for those supported source formats. The native “create a copy” option is honoured; the original project is left untouched and the copy receives the ARG identity. Cubes and polygon meshes are preserved together; Generic Model meshes require Meshy to be active.
- **ARG ADS** mode next to Edit/Paint/Animate for marked ARG Bedrock Entity projects, with hip-fire/ADS/progress controls, real retention math, reload-retention locking and read-only bone, placement and camera inspection.

## Project isolation

ARG identity is a persistent project property, not a guess based on bones, mesh counts or geometry:

- `arg_weaponry_project: true` is written only for ARG projects.
- Existing ARG projects from before the marker are recognized from persisted ARG data: a non-empty
  `arg_weaponry_display` document, or the legacy `geometry_name = "arg_weapon"` /
  `name = "arg_animated_model"` identifier written by the ARG Animated Model creator.
- Bones, mesh counts, vertex data and edited geometry are never used to decide project identity.
- Ordinary Bedrock Entity, Bedrock Block and Meshy-enabled projects receive no ARG marker and no
  `arg_weaponry_display` field when saved. Their native display settings are not hydrated or
  rewritten.
- The ARG Weaponry and ARG Display panels, compatibility warnings, ARG-only menu actions, the
  **ARG Display** toolbar tab and the ARG ADS mode are conditioned on the marker. Switching project
  tabs refreshes those conditions, so stale panels cannot stay visible on an ordinary project.
- Existing legacy ARG projects are recognized without being mutated merely by opening them. The
  marker is persisted when the author uses an ARG feature or edits ARG data.
- Disabling/reloading the plugin removes its UI but keeps the marker and display property
  registered so a later save cannot drop ARG data.

The marker property is `exposed: false` and its custom save copy writes only `true`; ordinary
projects never gain `"arg_weaponry_project": false`. The display property's save copy likewise
omits the empty ordinary default, so normal projects remain unchanged on disk.

## Meshy (optional polygon-mesh integration)

The actual Meshy plugin ID is **`meshy`**. Blockbench's dependency mechanism is a required-dependency
array passed to `Plugin.register` (`dependencies: ['meshy']`); it installs/loads dependencies first
and has no optional-dependency variant. This plugin deliberately does **not** declare a hard
dependency: compatibility, project identity, display editing, ADS preview and `.bbmodel` workflows
work without Meshy.

Meshy exposes no public global API. On load it sets `Formats.bedrock.meshes` and
`Formats.bedrock_old.meshes` to `true` and installs Bedrock codec `parsed`/`compile` hooks for
`poly_mesh`; on unload it clears them. `src/core/meshy.js` therefore detects the plugin by ID and
uses `Format.meshes` as the capability flag. It never toggles that flag itself and never replaces
Meshy, native Bedrock formats or polygon geometry. `Format.texture_meshes` is a separate native
Bedrock flag and is not used as evidence that Meshy is active.

If Meshy is missing or disabled, the ARG panel labels polygon-mesh authoring/export as unavailable
and recommends enabling plugin `meshy`; ARG core features continue to work. Creating an ARG
Animated Model shows the same non-blocking notice.


## Native Display synchronization

Blockbench's native Display panel owns translation, rotation and scale. The plugin keeps the
durable ARG document in `Project.arg_weaponry_display` and projects it onto the seven ARG-owned
native `DisplaySlot` entries when the workspace opens.

While the Display workspace is active, the plugin observes `DisplayMode.updateDisplayBase()`.
That function is the single funnel for native slider input, numeric commits, channel resets,
mirror toggles, presets, paste and context switches in Blockbench 5.2.2. The observer forwards the
original call unchanged and copies the selected slot into the ARG document. `finish_edit`,
`undo` and `redo` are also handled as a second safety net. The observer and the rotation-order
override are removed when the workspace closes or the plugin unloads.

Translation numbers are shared: Blockbench stores display translation in model units at 16 units
per block, which is numerically the same as ARG's authored 1/16-block value. The ARG matrix
performs its single /16 conversion inside `DisplayTransformMatrix`; the bridge never divides or
multiplies twice. Rotation stays in degrees, and scale is applied after rotation.

The native scene uses Three.js Euler order `XYZ` (`Rx*Ry*Rz`) by default. While the ARG workspace
is active, `display_base.rotation.order` is set to `ZYX` so the viewport composes `Rz*Ry*Rx`, the
ARG order. The authored numbers never change, and the original order is restored afterwards.

No context adds a frame rotation on top of the authored transform: the two third-person hands use
vanilla's hand frame plus exactly the numbers shown in the native Display panel, as
`StaticWeaponPlacement.localTransform()` does in the mod. A weapon that has to be pitched in the hand
puts that pitch in its own `display_views` rotation, so the Blockbench preview and the in-game pose
are built from the same data.

Projects whose third-person values were authored while the mod still applied the old hidden
`Rx(-90)` hand frame need that one-time conversion, or their pose changes once: the new authored
transform is `Rx(-90) * D_old`. For the values the shipped weapons used (X-only rotations) that is
`translation = (x, z, -y)` and `rotationX = rotationX - 90`; the default pack has already been
converted. Right-hand and left-hand values are converted the same way, because Blockbench's native
left-hand mirror and vanilla's left-hand negation are view-level operations that leave the authored
numbers alone.

Left-hand slots are not given reversed ARG values. Blockbench negates translation X and rotation
Y/Z for `*lefthand` slots to reproduce the game's view-level X mirror; the ARG document keeps the
authored values, which is exactly what the exported JSON must contain.

Zero scale remains zero in the ARG document and export. Blockbench's viewport substitutes its own
`0.001` fallback, which is native rendering behaviour and is not written back to ARG data.
Negative ARG scale is represented in native slots with `scale = abs(value)` and `mirror = true`.

Native `rotation_pivot` and `scale_pivot` have no ARG equivalent. They are cleared for contexts
written from the ARG document, and the panel warns if any remain. Blockbench-only contexts
(`firstperson_righthand`, `firstperson_lefthand`, `embedded`) are never mapped into ARG.

## ARG Animated Model entry

Blockbench builds its New Tab from `Formats` (and `ModelLoader` entries). The plugin registers a
lightweight launcher `ModelFormat` named **ARG Animated Model** in the `minecraft` category. Its
`new()` method calls `newProject('bedrock')`, so the created tab uses the native Bedrock Entity
format, codec, animation mode, display mode, Bedrock manager and polygon mesh support. The launcher
is never assigned to the project, is not a conversion target and is deleted on plugin unload.

Creation initializes the `arg_weaponry_display` project property and sets the ARG identity marker.
No bones are created: a new project starts empty, so ARG never invents a `base` root or any other
bone. Author `base`, `ads_offset`, `default_view`, `aiming_view` and `camera` only when the weapon
needs them; the compatibility panel and the ADS workspace report a missing contract instead of
depending on a generated bone.

## Project conversion

**ARG Weaponry → Convert Project to ARG Animated Model** converts the currently active project. An
ARG Animated Model is a Bedrock Entity project plus the persistent marker and the project display
document. Converting a **Bedrock Entity** project changes no format and no authoring data: geometry,
polygon meshes, textures and texture references, bones and hierarchy, pivots/transforms, animations
and any existing `arg_weaponry_display` data are left untouched.

**Bedrock Block**, **legacy Bedrock Entity** and **Generic Model** projects are migrated through
Blockbench's own native Bedrock Entity conversion and then marked. That path preserves both geometry
kinds together: cubes, polygon meshes, their per-face UVs and texture references, the bone hierarchy,
cube positions/rotations/pivots and existing animation clips. No ARG-owned codec is involved.

Before changing the format the command inspects the project and reports data the native migration
would discard:

- projects with more than one texture are blocked, because an ARG/Bedrock Entity weapon uses one
  texture per model; merge the textures into one atlas first;
- unsupported element types (splines, billboards, armature bones, texture meshes/generated item meshes)
  are blocked instead of being removed or left unrendered silently;
- Generic Model polygon meshes are blocked while Meshy is inactive, because Blockbench's native
  Generic → Bedrock conversion removes `Mesh` elements when `Format.meshes` is false. With Meshy
  active the meshes are preserved;
- differing per-texture UV sizes and non-repeat wrap modes are reported as warnings because the
  Bedrock migration rescales or normalises them.

**Java Block/Item** models remain unsupported as an ARG source: they use a different coordinate
space and display block, so the command reports the limitation and changes nothing.

### Native Convert Project destination

The same conversion is exposed as **ARG Animated Model** in Blockbench's native
**File → Convert Project** dropdown. Blockbench 5.2.2 has no separate custom-destination API: the
dialog lists `Formats` entries with `can_convert_to`, and its confirm path calls the destination
format's `convertTo()`. The plugin reuses the existing launcher `ModelFormat` as that destination:

- `can_convert_to` is a getter for Bedrock Entity, Bedrock Block, legacy Bedrock Entity and Generic
  Model sources;
- `convertTo()` calls the same `projectConversion.convert()` used by the ARG Weaponry menu;
- for Bedrock Entity sources it only adds the marker/display document and never changes the format;
- for the other supported sources it runs Blockbench's native `Formats.bedrock.convertTo()` and then
  adds the marker;
- native “create a copy” runs Blockbench's own project compile/parse copy first, then the copy is
  migrated and marked while the original stays untouched;
- if the project contains geometry that cannot be represented, conversion is refused before the
  format migration and the project is left unchanged.

### Meshy-dependent geometry

Meshy remains optional. ARG detects polygon mesh elements and Meshy availability without touching
`Format.meshes` or Meshy's codec hooks. ARG never deletes, flattens or replaces mesh data.

- A **Bedrock Block**, legacy Bedrock Entity or Bedrock Entity project that already contains mesh
  elements keeps those elements even when Meshy is absent; its `.bbmodel` data remains intact.
  Polygon mesh **export** to Bedrock `poly_mesh` still needs Meshy.
- A **Generic Model** containing mesh elements can only be migrated while Meshy is active. With Meshy
  inactive the conversion is refused with an explanation, and the project remains a Generic Model
  with every mesh intact.
- Mesh authoring/display and Bedrock `poly_mesh` export may be unavailable without Meshy; install or
  enable the `meshy` plugin for those features.

### Camera and editor-only elements

The Cameras plugin registers `camera` as an `OutlinerElement`, not as a cube or polygon mesh. ARG
classifies it as editor-only metadata, so a camera no longer makes a project unsupported. During a
native format migration ARG snapshots and restores camera position, rotation, FOV, aspect ratio,
visibility, preview link, camera-linked state and UUID, including camera animator references. Cameras
remain in the `.bbmodel` project and are never converted into cubes/meshes or emitted by Bedrock
geometry export.

The same guard preserves locators, bounding boxes and unknown project root fields. Unknown **element
types** are blocked before a format-changing conversion (or reported for a mark-only conversion),
because ARG cannot guarantee that an unrecognized plugin element is safe to migrate. Known
editor-only types are always retained.

### Stitched Textures / atlases

Texture Stitcher produces one atlas texture and remaps cube/mesh UVs into its UV space. ARG never
regenerates, resamples or overwrites the atlas pixels. Before conversion it inspects the authored UV
extents, the texture UV size and the atlas image size:

- if the UVs are already expressed in the existing project UV space, that space is kept even when
  the texture metadata carries a different atlas size;
- if the UVs exceed the project resolution and match the atlas space, the project UV resolution is
  repaired to the authored atlas space without scaling the UVs;
- if a per-texture UV atlas uses a different image resolution, cube and mesh UVs are rescaled with
  Blockbench's own `UVSizeUtil.adjustProjectResolution()` so the same pixels are sampled at the same
  normalized positions;
- texture UUIDs, names, wrap metadata, image data and per-face/mesh texture references are preserved.

The native migration is wrapped in a snapshot/restore guard for cube/mesh data, camera/editor
elements, texture metadata and unknown root properties. Any element or texture that the native
migration removes or mutates is reported in the conversion message rather than silently accepted.

### Third-party compatibility

Compatibility is explicit and data-driven:

- **Meshy** (`meshy`): detected through the plugin registry and `Format.meshes`; required only for
  Generic Model mesh conversion/export.
- **Cameras** (`cameras`): camera elements are recognized by type and preserved without requiring the
  plugin to be installed at conversion time; the report names the missing plugin if it is inactive.
- **Texture Stitcher** (`texture_stitcher`): atlases are recognized from their data (single texture
  and UV/image geometry), not from an assumption that the plugin is installed. The plugin has no
  persistent project property to copy.
- **GeckoLib** (`geckolib`): detected for reporting; GeckoLib project formats remain unsupported as
  ARG sources.
- Unknown element types and unknown root data are never silently deleted; conversion is refused for
  unknown geometry during a format change, or the data is preserved with a warning for mark-only
  conversion.


### Java hybrid geometry

The Java model loader and renderer already consume cubes and `poly_mesh` blocks from the same Bedrock
geometry and the same bone hierarchy. `BedrockGeometryParser` keeps both as `BoneMesh` entries,
`WeaponRenderer.submitMeshes()` dispatches each entry to `BedrockCubeRenderer` or
`PolyMeshRenderer`, and `PolyMeshGeometryTest` covers two poly meshes plus a cube on one bone. The
shipped M100 DMR is itself hybrid (4 cubes and 19 poly meshes), so no Java or rendering change was
needed for this conversion work.

## ARG Display workspace

`ARG Display` is not a second editor and not a second mode object. For a recognised ARG Bedrock
Entity project the plugin exposes Blockbench's native `display` mode under the **ARG Display** label
and moves its tab to the end of the main workspace toolbar:

`Edit | Paint | Animate | ARG ADS | ARG Display`

Ordinary projects keep the native `Display` label and native tab order. The mode itself, its display
scene, its seven ARG-owned contexts, its transform controls and the ARG synchronization/import/export
bridge are reused unchanged; entering the mode opens the ARG Display companion panel. The old
"Open ARG Display Editor" menu item and sidebar launch button were removed, so the toolbar tab is the
only entry point.

## ARG ADS workspace

`ARG ADS` is a real Blockbench `Mode` (`Modes.options.arg_ads`) shown next to Edit/Paint/Display/
Animate for Bedrock Entity projects. It opens the **ARG ADS** panel, hides the original model from
the viewport and adds an isolated clone under a preview root. ARG ADS belongs to one project: switching
projects exits it and restores the previous scene, so a hidden model can never leak into another tab. The clone is removed and the camera,
gizmo, grid, ground and model visibility are restored on every mode change or plugin unload.

The workspace samples the selected authored animation clip using Blockbench's own
`BoneAnimator.interpolate` (linear, Catmull-Rom, endpoints, missing channels and explicit zeros).
The panel lists every authored clip and provides Play/Pause, restart and timeline scrubbing; these
advance the preview only and never modify keyframes, Timeline state or project data. When the Cameras
plugin has a camera linked to the active preview, ARG ADS calls that plugin's own
`updatePreviewCamera()` each frame, so camera position, rotation and FOV stay synchronized. Clearing
the link restores the normal ADS framing; no second camera system is installed.

The sampled pose is then corrected with `AdsConstraint` exactly:

```text
corrected = animated + animated * (retention - 1) * progress
```

Rotation retention is `abs(authored ads_offset rotation + animated rotation)`, position retention
is `abs(animated ads_offset position)`, both clamped to `[0, 1]`. Scale is not a retention channel
and `ads_offset` is never modified. `base` and `camera` are corrected only on the animated channels
they actually have; the preview clone receives the corrected pose while the original model keeps
its authored/animated data.

`default_view` and `aiming_view` are resolved from their authored group chains. The two placements
are blended with translation lerp, quaternion slerp and uniform scale lerp, using the Java
`ViewBoneTransform` anchor inverse in Blockbench authoring space and `ViewBoneTransform.SCALE`
(0.42 model units). The camera channel is inspected separately with the
`CameraBoneAnimation` orientation quaternion and the `camera_constraint_modifier` / `ads_offset`
retention modes; it is not forced onto Blockbench's inspection camera.

Reloads keep their own authored `ads_offset` sample. The panel offers **Lock reload retention** so
an idle/aim clip can be inspected with the reload-authored retention held, which is the initial
preview's explicit representation of the reload return transition. Action clips that do not author
`ads_offset` use the last sampled ADS retention, matching
`WeaponViewController.preserveAdsRetention`; a reload never uses that fallback.

## Deliberately not implemented yet

- Full runtime animation-layer playback (idle/walk/reload/aim/controller cross-fades) inside ARG ADS.
- Runtime recoil, kickback and sway pose transforms (applied after the constraint in the mod and independent of ads_offset).
- Automatically reading the weapon definition's `ads_constraint`/camera modifier (the panel exposes it manually).
- Automatic reload/action classification beyond the clip-name heuristic used by the initial preview.
- HUD editor.
- Complete geometry/animation/texture/ZIP exporter.

Display JSON export is active and independent from the complete weapon exporter.

## Verification

Executed against the installed **Blockbench 5.2.2 desktop** app:

- `python3 build.py --check` — plugin bundle up to date.
- `python3 tools/run-tests.py` — **61/61** pure contract tests passed.
- `python3 tools/live-check.py --phase all` —
  **28/28** display sync, **5/5** display save/reopen, **6/6** ARG Animated Model,
  **3/3** ARG project save/reopen, **9/9** project isolation, **3/3** isolation reopen,
  **16/16** ARG ADS and **9/9** Meshy-enabled isolation checks passed.

The live harness opens only the project passed with `--project` through the real app, loads
`plugin.js` through Blockbench's own `Plugin.loadFromFile`, imports the mod's actual display and
animation JSON for the project under test, and checks:

1. the plugin registers, the project property exists and the menu/panels are created;
2. the native Display workspace opens for the Bedrock Entity format;
3. all seven ARG context labels are present in Blockbench's own context selector;
4. native rotation, translation and scale slider DOM events update the ARG document;
5. switching native contexts updates only the selected ARG context;
6. each of the seven contexts maps to its own ARG entry;
7. left-hand ARG values stay authored while the native scene applies its view mirror;
8. zero scale stays zero in the ARG document and export;
9. omitted transform fields stay omitted;
10. export produces the canonical `display_views` document with no Blockbench-only metadata;
11. the ARG document survives `Codecs.project.compile()` and a full save/reopen cycle;
12. disabling and re-enabling the plugin removes and restores its UI without dropping the property;
13. the compiled project geometry hash is identical before and after the entire run;
14. **ARG Animated Model** appears under Minecraft, creates a native Bedrock project in Edit mode
    with no generated bones and the ARG property, and survives save/reopen;
15. normal Bedrock Entity creation and the project passed with `--project` remain unaffected;
16. **ARG ADS** is a real mode with a mounted panel whose slider and numeric progress inputs drive
    the preview;
17. hip-fire, ADS and intermediate progress blend placements and run the Java retention/correction
    formulas on the real imported clips;
18. reload clips own `ads_offset`, the lock reproduces the retained return value and action clips use
    the last ADS retention, never a reload fallback;
19. camera correction uses the `ads_offset` or `camera_constraint_modifier` path and exposes the
    `CameraBoneAnimation` quaternions;
20. leaving/switching modes/re-entering/disable-re-enable restores the scene and camera without
    accumulating clones or modifying geometry/animations, while native Display sync still works;
21. ordinary Bedrock Entity and Bedrock Block projects show no ARG panels, warnings, menu actions
    or saved ARG fields; switching tabs updates the panels immediately;
22. Meshy-enabled non-ARG projects still show no ARG panels, and disabling Meshy leaves ARG
    identity and ordinary projects untouched.

The AK-74M counts and the geometry hash are recorded in the generated reports. The native Display
workspace is opened with `Modes.options.display.select()` because Bedrock Entity formats in 5.2.2
do not expose `Format.display_mode` even though `DisplayMode`'s scene works for them. The plugin
does not register a fake mode, replace the native Display UI, or keep a second set of transform
controls.

`live-check.py` supports `--phase sync|reopen|both|project|project-reopen|isolation|isolation-reopen|ads|meshy|all` and optional
`--project`, `--plugin`, `--display-json`, `--animation`, `--arg-project`, `--meshy` and
`--blockbench` paths. It starts the desktop app with a temporary `--userData` directory, so it does
not modify the normal Blockbench configuration. A compressed Blockbench backup passed with
`--project` is converted to a plain JSON test copy before loading; use `--meshy` only for the
optional Meshy phase.

## Important semantics from the mod

`ads_offset` is a **retention**, not an additive offset:

```text
corrected = animated + animated * (retention - 1) * easedAdsProgress
```

A smaller retention keeps less of the animation movement. For a reload, the reload clip owns its authored `ads_offset` retention; entering ADS before or during the reload must not change the result.

See [`docs/RESEARCH.md`](docs/RESEARCH.md) for the complete file-by-file findings.
