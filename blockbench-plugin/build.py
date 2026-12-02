#!/usr/bin/env python3
"""Build the Blockbench plugin entry point from the IIFE modules in src/.

Blockbench 5.2.2 evaluates plugin.js as a single script. It does not provide an
ES-module loader for local plugin files, so this deterministic concatenation is
the runtime bundle. No third-party dependency is involved.
"""
from __future__ import annotations

import argparse
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent
OUTPUT = ROOT / "plugin.js"
FILES = [
    "src/core/constants.js",
    "src/core/arg-project.js",
    "src/core/meshy.js",
    "src/core/compatibility.js",
    "src/core/settings.js",
    "src/display/contexts.js",
    "src/display/transform.js",
    "src/display/config.js",
    "src/display/project-property.js",
    "src/display/native.js",
    "src/display/sync.js",
    "src/display/editor.js",
    "src/display/toolbar.js",
    "src/ads/constraint.js",
    "src/ads/workspace.js",
    "src/project/newProject.js",
    "src/project/conversion.js",
    "src/ads/research.js",
    "src/animation/research.js",
    "src/exporter/export-plan.js",
    "src/ui/styles.js",
    "src/ui/about.js",
    "src/ui/menu.js",
    "src/ui/panel.js",
    "src/ui/displayPanelTemplate.js",
    "src/ui/displayPanel.js",
    "src/ui/adsPanelTemplate.js",
    "src/ui/adsPanel.js",
    "src/core/runtime.js",
    "src/plugin-main.js",
]

HEADER = """/*
 * ARG Weaponry Workshop Origins - official Blockbench companion plugin
 * Version: 0.8.0
 *
 * GENERATED FILE. Edit src/*.js, then run: python3 build.py
 * Runtime bundle for Blockbench 5.2.2 (single-script plugin loader).
 */
"""


def build() -> str:
    parts = [HEADER]
    for relative in FILES:
        path = ROOT / relative
        if not path.is_file():
            raise SystemExit(f"Missing source file: {relative}")
        text = path.read_text(encoding="utf-8").rstrip()
        if not text:
            raise SystemExit(f"Empty source file: {relative}")
        parts.append(f"\n// ---- {relative} ----\n{text}\n")
    return "".join(parts)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true", help="fail if plugin.js is stale")
    args = parser.parse_args()
    content = build()
    if args.check:
        current = OUTPUT.read_text(encoding="utf-8") if OUTPUT.is_file() else ""
        if current != content:
            print("plugin.js is stale; run python3 build.py", file=sys.stderr)
            return 1
        print("plugin.js is up to date")
        return 0
    OUTPUT.write_text(content, encoding="utf-8")
    print(f"Wrote {OUTPUT} ({len(content)} bytes, {len(FILES)} modules)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
