# Install and verify

## 1. Build the loadable file

```bash
cd blockbench-plugin/optic-alignment
python3 build.py
```

This writes `plugin.js`. It is the only file Blockbench needs at load time.

## 2. Copy it into the plugin folder

| OS | Plugin folder |
| --- | --- |
| Linux | `~/.config/Blockbench/plugins/` |
| Windows | `%APPDATA%/Blockbench/plugins/` |
| macOS | `~/Library/Application Support/Blockbench/plugins/` |

The file name **must** be `optic_alignment_tool.js`. Blockbench derives a local plugin's id from the
file name (`Plugin#loadFromFile` → `pathToName`), and `Plugin.register('optic_alignment_tool', …)`
only finds the entry when the two match. Copying the file as `plugin.js` results in Blockbench
reporting "Could not load plugin".

```bash
cp plugin.js ~/.config/Blockbench/plugins/optic_alignment_tool.js
cp about.md  ~/.config/Blockbench/plugins/optic_alignment_tool.about.md   # optional
```

## 3. Enable it

Restart Blockbench 5.2.x, open **File ▸ Plugins**, find **Optic Alignment Tool** under *Local* and
enable it. On load it adds:

- the **Optic Alignment Tool** panel in the right sidebar (also in the **View** menu),
- **Analyze Optic** and **Auto Align Optic** in the **Tools** menu,
- three settings under **File ▸ Preferences ▸ Settings ▸ Tools**.

## 4. Verify with a scope

1. Open a Bedrock model that contains a scope (`scope_overlay`, `scope_aperture`,
   `scope_aperture_ring` and a `scope_view` bone with a camera).
2. Select the scope group (optional; it limits the search to that subtree).
3. Press **Analyze Optic**. The panel shows `Found` for the roles that exist and a distance per
   component.
4. Press **Auto Align**. The distances become `0` and a single Ctrl+Z restores the previous state.
5. Press **Preview** to see the axis and the measured centres in the viewport; press it again to
   remove them.
6. Press **Reset / Revert** to restore the values recorded before the last alignment.

## 5. Uninstall

Disable or remove the plugin in **File ▸ Plugins**. The panel, menu entries, settings, event
listeners and preview objects are removed on unload; disabling and re-enabling does not duplicate
any of them.

## Optional dependencies

None. If the **Cameras** plugin is installed, its camera element is used as the optical-axis anchor.
Without it, a bone named `camera`, or the `scope_view` bone itself, defines the axis.

## Troubleshooting

| Symptom | Cause |
| --- | --- |
| Plugin is not listed | file name is not `optic_alignment_tool.js` |
| "Scope Camera was not found" | no camera element, no `camera` bone and no view bone in the model |
| "Scope Overlay is ambiguous" | two nodes match the overlay pattern; rename one or select the scope group |
| "has no measurable geometry" | the component exists but its geometry is empty |
| Nothing changes on Auto Align | the components are already within the snap tolerance |
