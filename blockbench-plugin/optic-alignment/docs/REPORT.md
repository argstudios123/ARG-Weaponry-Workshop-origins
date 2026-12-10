# Final report — Optic Alignment Tool (Blockbench 5.2.2)

## 1. Files created

Everything lives in `blockbench-plugin/optic-alignment/`; the Minecraft mod was not modified.

| File | Purpose |
| --- | --- |
| `build.py` | deterministic bundler (`src/**.js` → `plugin.js`), with `--check` |
| `plugin.js` | generated loadable plugin (14 modules, ~102 KB) |
| `package.json` | build/test scripts, no dependencies |
| `about.md` | plugin-store "about" text |
| `README.md` | overview, architecture, testing, limitations |
| `docs/INSTALL.md` | exact install/verify/uninstall steps |
| `docs/API-RESEARCH.md` | verified Blockbench 5.2.x API facts with source references |
| `docs/REPORT.md` | this report |
| `src/core/constants.js` | ids, defaults, role labels |
| `src/core/math3.js` | pure vectors, quaternions, transforms |
| `src/core/geometry.js` | bounds, centroids, axis projection |
| `src/core/optics.js` | pure alignment planner and verification |
| `src/core/roles.js` | pure camera/view/overlay/reticle/aperture/ring resolver |
| `src/core/assignment.js` | pure geometry ownership (one element, one role) |
| `src/bench/scene.js` | reads live Blockbench scene graph and geometry buffers |
| `src/bench/align.js` | analysis, guarded write, verification, revert |
| `src/bench/preview.js` | viewport axis/centre helpers |
| `src/bench/runtime.js` | settings, events, panel lifecycle, public API |
| `src/ui/styles.js` | panel CSS registered through `Blockbench.addCSS` |
| `src/ui/panel.js` | the Optic Alignment Tool panel (Vue 2 component) |
| `src/ui/menu.js` | View/Tools menu actions |
| `src/plugin-main.js` | `Plugin.register` entry point |
| `tests/pure-tests.js` | 22 pure tests |
| `tests/fixtures/hierarchies.js` | outliner snapshot fixtures (8 scenarios) |
| `tests/fixtures/sim-scene.js` | pure scene-graph simulator for geometry tests |
| `tests/live/optic-check.js` | 28 live tests executed inside Blockbench |
| `tools/run-pure-tests.js` | Node runner for the pure suite |
| `tools/run-tests.py` | build check + pure suite (Node or Blockbench fallback) |
| `tools/live-check.py` | launches Blockbench with an isolated profile over CDP |
| `tools/cdp_client.py` | dependency-free DevTools-protocol client |
| `.gitignore` | build artefacts |

## 2. Architecture

```
             ┌────────────────────────────── UI (Vue 2 panel) ─────────────────────────────┐
             │ Analyze / Auto Align / Preview / Revert + status, centres, distances        │
             └───────────────────────────────┬─────────────────────────────────────────────┘
                                             │ runtime API (side effects only here)
        ┌────────────────────────────────────┴───────────────────────────────────┐
        │ src/bench/runtime.js  settings · events · panel lifecycle · messages   │
        └───────┬───────────────────────────────┬───────────────────────────────┬─┘
                │                               │                               │
      src/bench/scene.js             src/bench/align.js                 src/bench/preview.js
   (matrixWorld + geometry)      (analyze / apply / verify / revert)      (THREE helpers)
                │                               │
                └──────────────┬────────────────┘
                               │ pure data only (snapshots, centres, vectors)
    ┌──────────────────────────┴──────────────────────────────────────────────┐
    │ src/core/roles.js  src/core/assignment.js  src/core/optics.js           │
    │ src/core/geometry.js  src/core/math3.js  src/core/constants.js          │
    └─────────────────────────────────────────────────────────────────────────┘
```

The split is deliberate: the mathematically interesting code is pure and testable without
Blockbench, and the adapter layer is the only place that touches host objects. The panel contains no
maths at all — every number it prints comes from `runtime.getView()`.

## 3. How the alignment is calculated

Given the camera anchor `A` with world position `P` and world quaternion `Q`, and forward axis `f`
(default `(0,0,-1)`):

```
axis.direction = normalize(Q · f)
axis.origin    = P
```

For a component with measured world centre `C`:

```
d        = C - axis.origin
along    = d · axis.direction
onAxis   = axis.origin + axis.direction · along
offset   = C - onAxis                       (perpendicular only)
distance = |offset|
correction W = -offset                      (axial component untouched)
```

`W` is applied to every geometry element owned by that component. Because element coordinates live
in model space while the correction was measured in world space, the offset is converted through the
element's parent transform:

```
Δ_parent = R_parent⁻¹ · W / s_parent        (R from parent.matrixWorld quaternion, s its scale)
```

Cube-like elements get `from += Δ`, `to += Δ`, `origin += Δ` together, which translates the box
rigidly and keeps its pivot glued to the geometry (the element's own rotation cancels out). Elements
that expose a `position` (camera-style custom elements) get `position += Δ`; mesh-like elements get
`origin += Δ` while their vertices stay untouched. All arrays are mutated in place because
Blockbench exposes them through getters.

After writing, the model is re-measured and each element's geometry signature is compared (cube
size, vertex count, face list, UV buffer). Any residual or signature change triggers `Undo.undo()`
and the operation reports failure instead of leaving a half-aligned model.

## 4. Local/world transformation handling

- Element coordinates in Blockbench 5.2.x are absolute model coordinates; the scene graph subtracts
  the parent pivot when parenting (`use_absolute_position`). The plugin does not re-implement that
  rule — it measures the final `matrixWorld`, so the convention cannot be misread.
- Camera and component measurements are taken from `mesh.matrixWorld`, which already includes parent
  rotations, nested groups, pivots, cube rotations, inflate and scale.
- Corrections are converted back with the inverse parent rotation and scale, so a rotated or nested
  parent at any depth is handled exactly. The live suite verifies this with a 30° yaw on the scope
  group and a 15° tilt on the overlay group: the residual after alignment is `1.24e-7` model units,
  measured with Blockbench's own `getGlobalVertexPositions` (an independent code path).
- Components that share geometry (a single overlay cube that is both lens and reticle) are owned
  once, by the reticle role, and reported as shared instead of being moved twice.

## 5. Tests executed and their actual results

Environment: installed Blockbench **5.2.4** (`/opt/Blockbench/blockbench`) and the official **5.2.2**
AppImage (extracted to `/tmp/bb522/squashfs-root/blockbench`), driven headless over the DevTools
protocol with an isolated `--userData` profile. No claim here is based on static reading alone.

### 5.1 Pure suite (Node 20.18.1 and inside Blockbench's own engine)

```
22/22 tests passed   (Node: tools/run-pure-tests.js)
22/22 tests passed   (inside Blockbench 5.2.2, tools/live-check.py --phase pure)
22/22 tests passed   (inside Blockbench 5.2.4)
```

Covered: quaternion/transform composition, bounds/centroid, axis projection (distance 5 at
`[3,4,10]`), planner correction `[-3,-4,0]` with zero axial drift, rotated-parent simulation
(35° yaw + 20° tilt, 45° cube rotation, mesh vertices) with residual `0`, idempotent second pass
(`[0,0,0]`), remote-pivot cube centre `[0,0,1]` matching the analytic answer, UV/face/topology
invariants, snapshot restore within `1e-12`, and eight role-resolution fixtures (representative,
view-bone axis, camera bone, dedicated reticle, ambiguous reticle, duplicate overlay, no optic,
selection-scoped root).

### 5.2 Live suite inside Blockbench (`tests/live/optic-check.js`)

```
Blockbench 5.2.2 : 28/28 tests passed
  initial distances: reticle=0.3  overlay=0.3  aperture=0.4  ring=0.002766
  after Auto Align : reticle=0  overlay=0  aperture=0  ring=0
Blockbench 5.2.4 : 28/28 tests passed
  initial distances: reticle=0.3  overlay=0.3  aperture=0.4  ring=0.002766
  after Auto Align : reticle=0  overlay=0  aperture=0  ring=0
```

What the live suite proves:

| Area | Evidence |
| --- | --- |
| Registration | plugin entry, panel rendered (1986 chars of DOM), 3 settings, 3 menu actions |
| Panel cleanliness | exactly 8 event listeners, single panel instance after unload + reload |
| Measurements | centre `[0.3, 1.90625, 5.72073]` agrees with `getGlobalVertexPositions`; axis origin equals the camera's world centre, direction `[0,0,-1]` |
| Role resolution | overlay, aperture, ring and reticle found in the real hierarchy; reticle via overlay geometry |
| Alignment | 4 geometry elements moved; all four distances become `0` (tolerance `0.0005`) |
| Non-destructive | UVs, face lists, cube sizes, cube rotations, mesh vertices, materials, group pivots, camera position/rotation/fov and an unrelated mesh are identical afterwards |
| Undo | `Undo.undo()` restores the compiled project **byte-for-byte** |
| Idempotency | second Auto Align applies 0 elements and changes nothing |
| Revert | panel Revert restores the pre-alignment model and clears the record |
| Rotated parents | 30° scope yaw + 15° overlay tilt: residual `1.24e-7` via an independent vertex reader |
| Guarded failures | missing overlay and ambiguous overlay both refuse to write; renamed/re-added nodes restore cleanly |
| Camera fallback | with the camera element removed, the `scope_view` bone defines the axis and alignment still succeeds |
| Preview | 6 THREE objects added to `Canvas.scene`, removed cleanly on toggle-off and on unload |
| Lifecycle | unload removes panel, actions, settings, listeners and preview; reload creates exactly one clean instance |
| No optic | an empty Bedrock project yields a blocked report and a refusal with a message; no exception |

### 5.3 Defects found and fixed during testing

The live suite caught three real problems that static review had missed:

1. a missing module binding in the runtime that broke the panel's first render;
2. menu verification had to read `menu.structure` (the definition list), not `menu.children`;
3. the first test fixture created a Mesh whose vertices were silently ignored because Blockbench
   only triangulates 3- and 4-vertex faces — now documented as a limitation.

## 6. Known limitations

- Translation only; geometry is never rotated or rebuilt. If a scope is authored with a wrong tilt,
  this tool centres it but does not straighten it.
- Identification is name + structure based. Two equally plausible matches are reported as ambiguous
  and block the write, by design.
- The camera forward axis defaults to -Z (Minecraft/Bedrock) and is configurable for other rigs.
- Animation keyframes and animated bone transforms are not edited; alignment operates on edit-mode
  geometry.
- Faces with more than four vertices are not rendered by Blockbench and therefore contribute no
  measurable vertices.

## 7. Installation (Blockbench 5.2.2)

```bash
cd blockbench-plugin/optic-alignment
python3 build.py                       # writes plugin.js
cp plugin.js ~/.config/Blockbench/plugins/optic_alignment_tool.js
cp about.md  ~/.config/Blockbench/plugins/optic_alignment_tool.about.md   # optional
```

Then restart Blockbench 5.2.2 and enable **Optic Alignment Tool** in **File ▸ Plugins**.
The file **must** be named `optic_alignment_tool.js`: Blockbench derives local plugin ids from the
file name and `Plugin.register('optic_alignment_tool', …)` requires the match.
Windows: `%APPDATA%/Blockbench/plugins/`; macOS: `~/Library/Application Support/Blockbench/plugins/`.

## 8. Was the plugin actually loaded and tested inside Blockbench?

Yes. Both builds were launched for real:

- **Blockbench 5.2.2** (official AppImage) — plugin loaded, panel rendered, 22/22 pure tests and
  28/28 live tests passed.
- **Blockbench 5.2.4** (installed build) — identical results.

The live harness loads the plugin through Blockbench's own `Plugin#loadFromFile` inside an isolated
profile, so registration, rendering, undo integration and geometry behaviour were exercised in the
real application, not in a mock.
