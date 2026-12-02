# Install and verify

## Build the loadable file

```bash
cd blockbench-plugin
python3 build.py
```

This writes `plugin.js`. It is the only file Blockbench needs at load time.

## Install

Blockbench 5.2.2 desktop plugin directory:

| OS | Path |
| --- | --- |
| Linux | `~/.config/Blockbench/plugins/` |
| Windows | `%APPDATA%/Blockbench/plugins/` |
| macOS | `~/Library/Application Support/Blockbench/plugins/` |

Copy `plugin.js` there as:

```text
arg_weaponry_workshop_origins.js
```

Optionally copy `about.md` beside it as `arg_weaponry_workshop_origins.about.md` so the plugin manager can show the same About text without a fetch warning.

**Copying the file alone does not load it.** Blockbench 5.2.2 only auto-loads plugins listed in its persisted `installed_plugins` record. Install it once through the manager:

1. Start Blockbench.
2. **File → Plugins**, open the menu in the top-right of the Plugins window, and choose **Load Plugin from File**.
3. Select the copied `arg_weaponry_workshop_origins.js` (or the build output `plugin.js`).

This registers the plugin (`source: file`) and stores the path, so it is loaded automatically on later starts. After replacing `plugin.js`, use **File → Plugins → menu → Reload Plugins** (or the Reload action on the plugin) / restart Blockbench; the new bundle is read from the same path.

## In-game verification checklist

1. **Plugin recognized** — the plugin list shows `ARG Weaponry Workshop Origins` and version `0.8.0`.
2. **Load without errors** — open the Blockbench developer console; it logs:
   `[ARGWO] ARG Weaponry Workshop Origins v0.8.0 loaded`
3. **Custom menu** — the menu bar contains **ARG Weaponry**.
4. **ARG panels only on ARG projects** — open an ARG Animated Model or an existing ARG weapon project, then use **ARG Weaponry → Open ARG Weaponry Panel**. The **ARG Weaponry** and **ARG Display** panels appear; compatibility warnings and ARG-only menu actions are available.
5. **Ordinary projects untouched** — open a normal Bedrock Entity, Bedrock Block or Meshy-enabled non-ARG project. No ARG Weaponry/Display/ADS panel, compatibility warning, panel initialization or ARG field appears, and saving the ordinary project does not add ARG properties.
6. **Settings work** — **File → Preferences → Settings → Export** shows the five `ARG Weaponry` settings; toggling "Require the base root bone" changes the ARG panel status.
7. **Native Display workspace** — with an ARG Bedrock Entity weapon open, select the **ARG Display** tab in the main workspace toolbar (`Edit | Paint | Animate | ARG ADS | ARG Display`). Blockbench enters its native Display workspace, the **ARG Display** companion panel opens, and Blockbench's own context selector exposes all seven ARG contexts (including `on_shelf`).
8. **One transform editor** — change translation, rotation or scale with Blockbench's native Display sliders. The actual loaded weapon, including polygon meshes, must move in the viewport. The ARG Display panel must contain no transform sliders or transform number inputs.
9. **Synchronization and context independence** — after a native slider edit, the ARG context shown in the panel updates. Switch contexts with Blockbench's own selector, edit GUI, then switch to Third Person — Right Hand and confirm the GUI values remain. Explicit `[0, 0, 0]` scale stays zero in ARG data and export.
10. **Import/export** — import the example display JSON; identifiers, transform fields and the seven native Display contexts populate. Export it again and confirm only `animations`, `model`, `texture`, `slot`, `display_views`, and only declared transform fields are written (no `rotation_pivot`, `scale_pivot`, `mirror`, first-person or embedded contexts).
11. **Existing ARG data unaffected** — geometry, polygon mesh vertices, UVs, bones, textures and animations must remain unchanged. The plugin writes the ARG display configuration property and the seven ARG-owned native `display_settings` entries; first-person and embedded native contexts are never touched.
12. **Disable/re-enable** — disable the plugin in the plugin manager; menus, panels, settings, styles, the display observer, the ZYX rotation override, the ARG ADS mode/panel and the **ARG Animated Model** entry are removed without leaving stale panels. The `arg_weaponry_project` marker and `arg_weaponry_display` property stay registered and the project data is kept. Re-enable it; the UI returns once and the ARG document is still there.
13. **ARG Animated Model** — in the New Tab, **Minecraft** shows **ARG Animated Model** with the ARG reticle icon. Creating it opens a genuine Bedrock Entity project in Edit mode with `geometry_name = arg_weapon`, the persistent `arg_weaponry_project` marker and the ARG display property; no bones are invented. Normal **Bedrock Entity** creation is unchanged.
14. **Project identity** — ordinary projects never receive the marker. Existing ARG projects saved before the marker are recognized through their persisted ARG display document or the legacy ARG Animated Model identifier; opening them does not rewrite geometry or invent a marker.
15. **ARG project save/reopen** — save the new project as `.bbmodel`, reopen it, and confirm the Bedrock format, `arg_weaponry_project` marker and `arg_weaponry_display` property survive.
16. **Meshy optional** — the ARG panel reports whether plugin `meshy` is active and whether `Format.meshes` is enabled. Without Meshy, compatibility/display/ADS still work and polygon-mesh authoring/export is clearly marked unavailable; enabling/disabling Meshy does not change ARG project identity. The ARG plugin never toggles `Format.meshes` itself.
17. **ARG ADS workspace** — open the AK-74M Bedrock model, import/reload its animation file, and use **ARG Weaponry → Open ARG ADS Workspace** or the **ARG ADS** mode button. The panel opens, the weapon clone is visible, and the original model disappears from the viewport.
18. **ADS controls** — Hip-fire, ADS, the eased progress slider and the numeric input move the weapon between `default_view` and `aiming_view` and apply the retention correction. Intermediate values work. The bone inspection shows `base`, `ads_offset` and `camera`; missing bones produce warnings instead of a crash.
19. **Reload and camera** — select a reload clip, press **Lock reload retention**, then switch to idle/aim and confirm the retained value stays locked. Camera correction follows `ads_offset` or the declared `camera_constraint_modifier` and is shown separately. Switching to Edit/Paint/Animate/Display, re-entering ARG ADS, or disabling the plugin must restore the original scene, camera and geometry.
20. **Hybrid conversion** — open the AK-74M project (Bedrock Block, 2 cubes + 26 polygon meshes). Use **File → Convert Project → ARG Animated Model** with **Create a copy** enabled. The copy becomes Bedrock Entity with the ARG marker and still contains 2 cubes + 26 meshes, 38 bones, one texture and the same UV references; the original remains a Bedrock Block project without the marker. With Meshy inactive, a Generic Model containing meshes is refused instead of losing them; with Meshy active, the same Generic Model converts and keeps both geometry kinds.

21. **Camera and stitched-texture compatibility** — open a project containing Cameras-plugin camera elements and a `stiched_texture`. **ARG Weaponry → Convert Project to ARG Animated Model** must not reject the camera. Camera position, rotation, FOV, aspect ratio, visibility, preview link and camera animation references must survive. The atlas image, UUID, name, wrap metadata and cube/mesh UV references must remain unchanged; if the project UV resolution is 16 but authored UVs use the atlas space, the converter repairs the UV space rather than silently rescaling to a wrong resolution.
22. **ARG ADS camera link and playback** — with the Cameras plugin active, select a camera and use **Link Camera to Preview**, then enter **ARG ADS**. The preview must look through that camera and follow its position, rotation and FOV; clearing the link must restore the normal ADS framing. Select any authored animation, press **Play**, scrub the time slider, press **Pause**, and confirm the preview updates while the keyframes/project data stay unchanged.
23. **In-game Display Editor controls and references** — hold a supported weapon, open the Display Editor (Ctrl+Alt+D), left-drag to orbit, right-drag to pan and scroll to zoom. The preview starts at the documented closer default. Confirm the **fixed** context shows an item-frame reference and **on_shelf** shows a wooden shelf, the GUI context is absent, a previously exported `gui` entry still round-trips through import/export, and closing/reopening the editor repeatedly does not crash.


## Development reload

After editing `src/`:

```bash
python3 build.py
```

In Blockbench, use the plugin manager's reload action. The runtime unloads the old menu, actions, panel, settings and listeners before loading the new bundle.

## Tests

```bash
python3 build.py --check
python3 tools/run-tests.py                 # pure contract tests, headless Chromium
python3 tools/live-check.py --project /path/to/model.bbmodel --phase sync
python3 tools/live-check.py --project /path/to/model.bbmodel --phase isolation
python3 tools/live-check.py --project /path/to/model.bbmodel --phase meshy
python3 tools/live-check.py --project /path/to/model.bbmodel --phase ads
python3 tools/live-check.py --project /path/to/model.bbmodel --phase all
```

`run-tests.py` uses headless Chromium to load `tests/test.html`; no npm dependencies are installed.

`live-check.py` launches the Blockbench desktop executable with a temporary `--userData`
directory, opens the project passed with `--project` (converting a compressed backup to a plain JSON
test copy when needed), loads `plugin.js` through Blockbench's own plugin loader, and drives the
native Display workspace and ARG ADS mode through the Electron DevTools protocol. There is no
bundled demonstration project and the harness never opens one automatically. It verifies synchronization, import/export, save/reopen, the ARG
Animated Model entry, project isolation, Meshy-enabled non-ARG projects, ADS
retention/reload/camera/lifecycle behavior, plugin disable/re-enable and geometry preservation. Use
`--project`, `--plugin`, `--display-json`, `--animation`, `--arg-project`, `--meshy` and
`--blockbench` to point at other
files or installations. The sync phase writes a compiled project that the reopen phase opens in a
fresh session. No file in the normal Blockbench user directory is modified.

## Troubleshooting

- **No menu:** confirm the file is `arg_weaponry_workshop_origins.js` and starts with the generated header; check the developer console for `[ARGWO]` errors.
- **Panel missing:** ARG panels are intentionally hidden unless the open project is an ARG project. Use **Open ARG Weaponry Panel** on an ARG Animated Model or an existing ARG weapon project, or select the **ARG Display** workspace tab to open its companion panel. Ordinary Bedrock Entity, Bedrock Block and Meshy-enabled non-ARG projects never show them.
- **ARG Display unavailable:** confirm the project is a marked ARG Bedrock Entity project (`Format.id === 'bedrock'`). Use **ARG Weaponry → Convert Project to ARG Animated Model** on a Bedrock Entity, Bedrock Block, legacy Bedrock Entity or compatible Generic Model project; incompatible data (multiple textures, splines/billboards/armature, or Generic Model meshes without Meshy) is reported before the format changes.
- **Native sliders do not move the weapon:** select the **ARG Display** tab in the main workspace toolbar so Blockbench enters its native Display workspace. The ARG panel badge shows NATIVE while the workspace is active.
- **Menu survives a reload:** use Blockbench's **Reload** action, not a raw file overwrite without reload; the unload path removes the menu/action IDs.
- **Settings not visible:** this plugin uses the existing **Export** settings category because Blockbench's `Settings.addCategory` requires the settings dialog instance during load.
- **Web Blockbench:** desktop is required for local plugin files. The source is web-compatible in principle, but local module loading is a desktop-only workflow here.
