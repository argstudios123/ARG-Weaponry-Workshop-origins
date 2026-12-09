# API research — Blockbench 5.2.2 / 5.2.4

Every fact below was read from the Blockbench source that ships in the desktop app (extracted from
`app.asar` / its source map), not from memory or guesswork. The 5.2.2 release was extracted from the
official AppImage and diffed against the installed 5.2.4 build; the API surface used here is
identical in both.

## Plugin registration

- `Plugin.register(id, data)` — `js/plugin_loader.ts:1078`.
- `BBPlugin` is an alias for the same class — `js/plugin_loader.ts:1111`.
- Local plugin ids come from the file name: `loadFromFile` sets `this.id = pathToName(file.path)` and
  `Plugins.registered[this.id] = this` before evaluating the file (`js/plugin_loader.ts:559-561`).
  **The file must be named after the plugin id**, otherwise `register()` cannot find the entry and
  shows "load_plugin_failed".
- `runOnLoad` only calls `onload` when the plugin has an `unload` function on its prototype
  (`js/plugin_loader.ts:419-425`); the class always provides one.
- Plugin files are executed with `new Function('requireNativeModule', 'require', code)` in the page
  scope (`js/plugin_loader.ts:805-810`), so a classic script bundle is the correct format.
- Blockbench removes plugin-owned panels, settings and bar items on unload by comparing
  `plugin == plugin.id` (`js/plugin_loader.ts:1689-1750`).

## Panels

- `new Panel(id, options)` — `js/interface/panels.ts:86`.
- `Panels[id] = this` happens in `Panel#setup` (`js/interface/panels.ts:538`), invoked through the
  panel registration flow.
- `options.component` is a Vue component; Blockbench wraps its `mounted` hook and calls
  `new Vue(component).$mount(component_mount)` (`js/interface/panels.ts:198-223`).
- The bundled Vue is **2.7.16** with a template compiler (`Vue.version` read from the running app).
  Templates must therefore have exactly one root element; a render error leaves `$el` as a comment
  node and Blockbench then throws in `$el.classList.add` — a useful signal that a computed property
  threw during render.
- `panel.delete()` removes `Panels[id]` and the DOM nodes (`js/interface/panels.ts:1090`).

## Settings

- `new Setting(id, options)`, types `toggle | number | text | password | select | click`
  (`js/interface/settings.ts:12-19`), values read through `settings[id].value` (`:150`).
- `Setting#delete()` exists (`:181`).

## Actions and menus

- `new Action(id, {name, icon, category, condition, click})` — `js/interface/actions.ts:388`.
- `MenuBar.addAction(action, path)` — `js/interface/menu_bar.ts:862`; the action is inserted into the
  menu's **`structure`** array, not into the runtime `children` list.
- `view` and `tools` are existing bar menus (`js/interface/menu_bar.ts:543` and the menu definitions).

## Undo

- `Undo.initEdit(aspects)` / `Undo.finishEdit(message)` — `js/undo.js:17`, `:31`.
- `Undo.cancelEdit(revert_changes = true)` reverts and discards the current edit (`js/undo.js:143`).
- `Undo.undo()` / `Undo.redo()` exist (`js/undo.js:209`, `:233`).
- The aspects are consumed by `UndoSystem.save#fromState`, which calls `obj.getUndoCopy(aspects)` for
  every element in `aspects.elements` (`js/undo.js:281-320`). Elements without `getUndoCopy` cannot be
  tracked, so the plugin refuses to move them.

## Outliner and transforms

- Element types registered by core: `cube`, `mesh`, `locator`, `null_object`, `spline`,
  `texture_mesh`, `generated_item_mesh`, `bounding_box`, `billboard`, `armature`, `armature_bone`
  (`OutlinerElement.registerType` calls in `js/outliner/types/*`). **There is no core Camera
  element**; cameras come from the Cameras plugin as a custom `type: 'camera'` element.
- `Group.behavior` and `Cube.behavior` set `use_absolute_position: true`
  (`js/outliner/types/group.js:471`, `js/outliner/types/cube.js:979`).
- `Cube#from/to/origin/rotation` are prototype getters/setters backed by `_static.properties`
  (`js/outliner/types/cube.js:177-186`). They are **not** own data properties — reading the property
  and mutating the returned array in place is the correct access pattern.
- `Mesh#vertices`/`faces` are the same kind of accessor (`js/outliner/types/mesh.js:459-464`).
- `NodePreviewController#updateTransform` sets `mesh.position = element.origin`, applies rotation and
  scale, parents the mesh into the parent group and subtracts the parent pivot when the parent's
  behavior has `use_absolute_position` (`js/outliner/outliner.js:294-331`). Element coordinates are
  therefore absolute model coordinates; the scene graph performs the pivot subtraction.
- `Cube#getGlobalVertexPositions()` returns world-space corners and subtracts `scene.position`
  (`js/outliner/types/cube.js:611-635`). The live test uses it as an independent second opinion.
- `Mesh#updateGeometry` only builds triangles and quads; faces with more than four vertices are
  skipped (`js/outliner/types/mesh.js:1283-1318`). This is why the live fixture uses quads.
- Group rotations use `Format.euler_order` (default `ZYX`, `js/io/format.ts:717`). The plugin never
  converts Euler angles: it reads `matrixWorld` quaternions, so the euler order cannot affect it.

## Camera forward axis

- The Cameras plugin computes the preview target as `(0, 0, -16)` rotated by the camera's world
  quaternion (its `updatePreviewCamera`), so a camera's forward direction is local **-Z**. The plugin
  defaults to -Z and exposes the axis as a setting.

## Preview and viewport

- `Canvas.scene` is the model scene (`js/preview/canvas.js:35-42`, attached at `:912`).
- `Canvas.updateView({elements, element_aspects: {transform, geometry}})` refreshes meshes
  (`js/preview/canvas.js:523`).
- Objects added to `Canvas.scene` are not part of `Outliner`, so they can never be exported.

## Events

- `Blockbench.on(name, cb)` returns a deletable handle (`js/util/event_system.ts:20-53`).
- Events used by the runtime exist in the application: `select_project`, `unselect_project`,
  `finished_edit`, `undo`, `redo`, `update_selection`, `update_project_settings`, `select_mode`
  (dispatched in `js/io/project.ts:399`, `js/undo.js:226/247`, and the outliner/interface modules).

## Version diff

Extracted 5.2.2 vs installed 5.2.4 for `group.js`, `cube.js`, `mesh.js`, `outliner.js`, `undo.js`,
`panels.ts`, `plugin_loader.ts`, `canvas.js`. The differences are unrelated bug fixes (for example
the `group_elements` action condition); every API used by this plugin is identical in both versions.
