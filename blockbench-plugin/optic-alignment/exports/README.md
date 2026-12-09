# Optic Alignment Tool — build export

Ready-to-install build of the plugin, generated from `src/` with `python3 build.py`.

| Item | Value |
| --- | --- |
| Plugin version | `1.0.0` |
| Plugin id | `optic_alignment_tool` |
| Target | Blockbench **5.2.x** (verified on 5.2.2 and 5.2.4) |
| Build file | `optic_alignment_tool.js` (102,721 bytes) |
| SHA-256 | `b01422312a6fe6bd2086b59b21f50cf3278c565fb545b2d894e99bb810a86940` |
| Bundle | `optic_alignment_tool_v1.0.0.zip` (the three files below) |

## Contents

| File | Purpose |
| --- | --- |
| `optic_alignment_tool.js` | the plugin itself — this is the file Blockbench loads |
| `optic_alignment_tool.about.md` | optional "about" text shown in the plugin manager |
| `optic_alignment_tool_v1.0.0.zip` | both files packaged together |

## Install

1. Copy `optic_alignment_tool.js` into the Blockbench plugin folder:

   | OS | Folder |
   | --- | --- |
   | Linux | `~/.config/Blockbench/plugins/` |
   | Windows | `%APPDATA%/Blockbench/plugins/` |
   | macOS | `~/Library/Application Support/Blockbench/plugins/` |

   ```bash
   cp optic_alignment_tool.js ~/.config/Blockbench/plugins/optic_alignment_tool.js
   cp optic_alignment_tool.about.md ~/.config/Blockbench/plugins/optic_alignment_tool.about.md   # optional
   ```

2. **Keep the file name exactly `optic_alignment_tool.js`.** Blockbench derives a local plugin's id
   from the file name, and the plugin registers as `optic_alignment_tool`; a different name makes
   Blockbench report "Could not load plugin".

3. Restart Blockbench, open **File ▸ Plugins**, enable **Optic Alignment Tool**.

4. Open a model with a scope, then use **View ▸ Optic Alignment Tool** (or the right sidebar panel):
   **Analyze Optic** → **Auto Align**. One Ctrl+Z reverts the alignment; **Reset / Revert** restores
   the recorded pre-alignment values.

## Verification of this build

- `python3 build.py --check` — bundle matches `src/`
- `node --check optic_alignment_tool.js` — parses cleanly
- byte-identical to the validated `../plugin.js` (same SHA-256)
- 22/22 pure tests and 28/28 live tests inside Blockbench 5.2.2 with this build

Regenerate with:

```bash
cd ..
python3 build.py
cp plugin.js exports/optic_alignment_tool.js
```
