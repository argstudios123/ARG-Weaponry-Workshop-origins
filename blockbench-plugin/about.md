# ARG Weaponry Workshop Origins — Blockbench Companion

Official Blockbench companion for the ARG Weaponry Workshop Origins Minecraft mod.

**Version 0.8.0 — ADS camera linking, native animation playback and display-editor polish**

This release covers:

- **ADS camera link**: when the Cameras plugin links a camera to the active preview, ARG ADS follows that camera's position, rotation and FOV in real time; clearing the link restores the normal ADS framing. No second camera system is created.
- **ADS animation playback**: select any authored clip, play/pause, restart and scrub a native Blockbench-evaluated timeline without changing keyframes or project data.
- **Display-editor polish**: the in-game preview has orbit/pan/zoom controls and a documented closer default zoom; the GUI context is no longer editable, `fixed` has a recognizable item-frame reference and `on_shelf` has a wooden shelf reference.
- dedicated **ARG Weaponry** menu;
- native compatibility panel;
- project-format and ARG bone-contract detection for explicitly marked ARG projects;
- persistent `arg_weaponry_project` marker and legacy ARG display-data recognition;
- **Convert Project to ARG Animated Model**: Bedrock Entity projects are marked in place without touching authoring data; Bedrock Block, legacy Bedrock Entity and Generic Model projects are migrated through Blockbench's native Bedrock conversion, preserving cubes and polygon meshes together. Incompatible geometry, multiple textures and Generic Model meshes without Meshy are reported before any format change;
- **Editor/plugin metadata preservation**: Cameras-plugin camera elements, locators, bounding boxes and unknown root fields survive conversion as editor-only data and are excluded from Minecraft geometry; unknown plugin element types are reported instead of being destroyed;
- **Stitched Textures / atlas preservation**: Texture Stitcher atlases keep their pixel data, UUIDs, names and UV references; UV resolution is repaired from authored UV extents and atlas UVs are rescaled with Blockbench's UVSizeUtil without regenerating textures;
- isolated ARG panels/actions that never appear on ordinary Bedrock Entity, Bedrock Block, Generic Model or Meshy-enabled non-ARG projects;
- optional Meshy detection (plugin id `meshy`) without a hard dependency or native `Format.meshes` changes;
- plugin settings;
- a compact **ARG Display** companion panel with **no duplicate transform controls**;
- Blockbench's native Display editor as the only translation/rotation/scale editor, exposed as the **ARG Display** tab in the main workspace toolbar (`Edit | Paint | Animate | ARG ADS | ARG Display`) for recognised ARG projects;
- synchronization of native Display edits into the seven-context ARG display document;
- native Display workspace navigation for all seven ARG contexts;
- ARG display JSON import and export;
- project-persisted resource identifiers and display configuration;
- **ARG Animated Model** entry under Minecraft in the New Tab, creating a real Bedrock Entity project with the ARG marker and project display document and **no generated bones**;
- **ARG ADS** mode alongside Edit/Paint/Animate, with hip-fire/ADS/progress controls, live AdsConstraint retention, reload-retention locking and read-only bone/placement/camera inspection;
- polygon mesh, bone, animation, UV and texture preservation.

The complete weapon exporter remains a later phase.

## Project isolation

ARG identity is stored in `arg_weaponry_project: true`, never inferred from bones, mesh counts or geometry. Existing ARG projects saved before the marker are recognized from their persisted `arg_weaponry_display` document or the legacy ARG Animated Model identifier. Ordinary projects receive no marker, no empty ARG display field on save, no ARG panels, and no compatibility warnings. Open tabs refresh the panel conditions immediately. Disabling the plugin removes its UI but preserves project data and identity.

## Meshy

Meshy's actual plugin id is `meshy`. Blockbench's `dependencies: ['meshy']` mechanism is a hard dependency with no optional variant, so this plugin intentionally does not declare it: core ARG features work without Meshy. Meshy has no public API; it sets `Formats.bedrock.meshes` and installs Bedrock codec poly_mesh hooks. ARG detects that state, never toggles `Format.meshes` or replaces Meshy/native Bedrock formats, and clearly labels polygon-mesh authoring/export as unavailable when Meshy is missing or disabled.

The plugin writes only the ARG display configuration, the seven ARG-owned native Display settings and
temporary ARG ADS preview clones. It never edits geometry, polygon meshes, bones, animations, UVs or
textures, and a new ARG project starts without any generated bone. ARG JSON export never writes
Blockbench-only metadata such as rotation pivots, scale pivots or mirror flags.

## ARG ADS preview scope

The ARG ADS workspace samples one selected authored animation clip with Blockbench's own
interpolation and applies the real `AdsConstraint` formulas to `base`/`camera` using the
`ads_offset` retention values. It renders the blended `default_view`→`aiming_view` placement and
supports locking a reload's authored retention to inspect the return transition's retained value.
Every authored clip is selectable; Play/Pause, restart and timeline scrubbing preview it without
changing keyframes or project data. If the Cameras plugin links a camera to the active preview,
ARG ADS follows that camera through the plugin's own `updatePreviewCamera()`; clearing the link
restores the normal ADS framing.

The mod's runtime animation-layer selection (idle/reload/aim/movement/controller cross-fades) is not
simulated in this preview. The panel labels this limitation; camera correction values and quaternions
remain available for inspection.
