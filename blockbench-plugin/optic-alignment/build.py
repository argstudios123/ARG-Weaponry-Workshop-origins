#!/usr/bin/env python3
"""Build the Blockbench plugin entry point from the IIFE modules in src/.

Blockbench 5.2.x evaluates a plugin as one classic script and does not resolve ES imports between
local plugin files, so this deterministic concatenation is the runtime bundle. No dependency is
involved and the output is byte-for-byte reproducible.
"""
from __future__ import annotations

import argparse
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent
OUTPUT = ROOT / "plugin.js"
FILES = [
    "src/core/constants.js",
    "src/core/math3.js",
    "src/core/geometry.js",
    "src/core/optics.js",
    "src/core/roles.js",
    "src/core/assignment.js",
    "src/bench/scene.js",
    "src/bench/preview.js",
    "src/bench/align.js",
    "src/bench/runtime.js",
    "src/ui/styles.js",
    "src/ui/panel.js",
    "src/ui/menu.js",
    "src/plugin-main.js",
]

HEADER = """/*
 * Optic Alignment Tool - Blockbench companion plugin
 * Version: 1.0.0
 * Target: Blockbench 5.2.x (verified against 5.2.2 and 5.2.4)
 *
 * GENERATED FILE - edit src/*.js and rebuild with: python3 build.py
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
