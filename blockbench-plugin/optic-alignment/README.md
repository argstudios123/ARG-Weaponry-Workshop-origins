# Optic Alignment Tool

Align weapon optics in Blockbench 5.2.x.

The tool measures the real world-space geometry of a scope — camera, overlay, reticle, aperture and
aperture ring — and translates the geometry so that every measured centre lies on the camera's
optical axis. It is non-destructive: UVs, cube sizes, mesh topology, materials and the camera are
never modified, and every alignment is a single undo step.

## What it does

- Finds the `scope_view` bone and its camera child (a camera element, a camera bone, or the view
  bone itself) and derives the optical axis from that object's world transform.
- Measures component centres from the rendered geometry buffers, so cube rotation, remote pivots,
  nested groups, inflated cubes and polygon meshes are all handled.
- Aligns the overlay, reticle, aperture and aperture ring by translating only the perpendicular
  component of each offset; the depth of each component along the axis is preserved.
- Reports per-component distances to the axis, the axis itself and the anchor that defined it.
- Refuses to write anything when a required component is missing or ambiguous, and explains why.
- Draws the optical axis and the measured centres in the viewport on demand.

## Panel

**View ▸ Optic Alignment Tool** opens the panel (it also lives in the right sidebar):

- **Analyze Optic** — measures the model and fills the report.
- **Auto Align** — applies the computed corrections as one undoable edit.
- **Preview** — toggles the viewport helpers (axis, camera anchor, component centres).
- **Reset / Revert** — restores the values recorded before the last alignment.
- Component status, centre, distance and state tables, plus blocking messages and notes.

Settings live in **File ▸ Preferences ▸ Settings ▸ Tools**:

| Setting | Default | Meaning |
| --- | --- | --- |
| Optic Alignment: snap tolerance | `0.0005` | distance below which a component counts as aligned |
| Optic Alignment: camera forward axis | `-Z` | local axis of the camera that points through the scope |
| Optic Alignment: show viewport preview | off | starting state of the Preview toggle |

## Install

See [docs/INSTALL.md](docs/INSTALL.md). In short: build `plugin.js`, copy it into the Blockbench
plugin folder **as `optic_alignment_tool.js`** (the file name must match the plugin id, which is how
Blockbench tracks local plugins), optionally copy `about.md` beside it as
`optic_alignment_tool.about.md`, then restart Blockbench and enable the plugin in
**File ▸ Plugins**.

A prebuilt, install-ready copy is also kept in [`exports/`](exports/README.md)
(`optic_alignment_tool.js`, its `about.md`, and a zip of both).

## How the alignment works

1. **Scene snapshot.** The outliner is walked into a plain snapshot (id, name, type, parent, geometry
   and camera flags). Nothing is measured yet.
2. **Role resolution** (`src/core/roles.js`, pure). The camera anchor is chosen from a camera
   element, a camera bone or the view bone. The optic root is the common ancestor of the scope
   components (or the current selection). Overlay, reticle, aperture and ring are matched by name
   *and* structure; equally good candidates make a role ambiguous and block the write.
3. **Geometry ownership** (`src/core/assignment.js`, pure). Each geometry element belongs to exactly
   one role (reticle > overlay > aperture > ring) so the overlay is measured without the reticle
   nested inside it and no element is translated twice.
4. **Measurement** (`src/bench/scene.js`). The optical axis is the camera object's world position and
   world quaternion applied to the forward axis. Component centres are the bounding-box centres of
   every world-space vertex taken from the live geometry buffers (`mesh.matrixWorld` applied to
   `geometry.attributes.position`).
5. **Planning** (`src/core/optics.js`, pure). The offset from the axis is split into an axial and a
   perpendicular component; the correction is the negated perpendicular part, so depth is preserved.
6. **Write** (`src/bench/align.js`). A world-space correction becomes `Δ = R⁻¹·W / s` in the parent
   space of each element (`R`, `s` from the parent's decomposed `matrixWorld`). Cubes get
   `from/to/origin` shifted together; mesh-like elements get their origin/position shifted. The whole
   operation runs inside one `Undo.initEdit` / `Undo.finishEdit` pair.
7. **Verification.** The model is re-measured and every element's geometry signature (cube size,
   vertex count, face list, UVs) is compared. If a residual or a signature mismatches, the edit is
   rolled back through undo and the operation reports failure.

## Coordinate handling

Blockbench 5.2.x stores element coordinates (cube `from/to`, mesh vertices) in absolute model space
and converts them into a scene graph by subtracting the parent pivot when parenting. The plugin never
re-derives that convention: it reads the final `matrixWorld` for measurement and converts corrections
back with the inverse parent rotation and scale, which is correct for rotated parents at any depth.
`docs/API-RESEARCH.md` records the exact source references for these facts.

## Tests

```bash
python3 build.py                     # bundle src/ into plugin.js
python3 tools/run-tests.py           # pure suite (Node if available, otherwise Blockbench)
python3 tools/run-tests.py --live    # adds the live Blockbench suite
```

- 22 pure tests: quaternion/transform math, axis projection, rotated-parent simulation, remote-pivot
  cube measurement, mesh handling, idempotency, destructive-change guards, snapshot restore and role
  resolution fixtures.
- 28 live tests inside Blockbench: registration, panel rendering, settings, menu actions, real
  measurements cross-checked against Blockbench's own `getGlobalVertexPositions`, alignment results,
  invariant preservation, undo/revert, rotated parents, guarded failures, viewport preview and
  unload/reload hygiene.
- `tools/live-check.py` launches Blockbench with an isolated `--userData` directory and drives it over
  the DevTools protocol; nothing in the user's own Blockbench profile is touched.

## Known limitations

- Only translation is applied; the tool never rotates geometry, by design.
- A component is identified by name and structure. Custom naming is supported through the same
  patterns, but two equally plausible matches are reported as ambiguous rather than guessed.
- The camera forward axis is a setting; `-Z` matches Minecraft/Bedrock cameras.
- Polygon meshes with faces of more than four vertices are not rendered by Blockbench itself, so their
  vertices are not part of any measurement (Blockbench only triangulates 3- and 4-vertex faces).
- Animation keyframes are not edited; if a bone is animated the alignment moves the edit-mode
  geometry only.

## Layout

```
build.py                     deterministic bundle builder (src -> plugin.js)
plugin.js                    generated loadable plugin
src/core/                    pure modules: math, geometry, optics, role resolution, ownership
src/bench/                   Blockbench adapters: scene reading, preview, alignment, runtime
src/ui/                      panel, styles, menu actions
tests/                       pure suite, fixtures, simulator, live suite
tools/                       test runners and the DevTools-protocol harness
docs/                        API research, install guide, final report
```
