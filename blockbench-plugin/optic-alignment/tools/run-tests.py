#!/usr/bin/env python3
"""Run the test suites for the Optic Alignment Tool.

  python3 tools/run-tests.py            # build check + pure tests (node or Blockbench)
  python3 tools/run-tests.py --live     # everything, including the live Blockbench suite
  python3 tools/run-tests.py --json

The pure suite runs in Node when it is available, otherwise inside Blockbench's own JavaScript
engine through tools/live-check.py. Neither path needs npm or any third-party package.
"""
from __future__ import annotations

import argparse
import pathlib
import shutil
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]


def run(command: list[str]) -> int:
    print('$ ' + ' '.join(command))
    completed = subprocess.run(command, cwd=str(ROOT))
    return completed.returncode


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--live', action='store_true', help='also run the live Blockbench suite')
    parser.add_argument('--node', help='Node.js executable override')
    parser.add_argument('--phase', choices=['pure', 'live', 'all'], default='pure',
                        help='phase passed to tools/live-check.py')
    parser.add_argument('--blockbench', help='Blockbench executable for the live suite')
    args = parser.parse_args()

    status = run([sys.executable, 'build.py', '--check'])
    if status:
        print('plugin.js is stale: run python3 build.py', file=sys.stderr)
        return status

    node = args.node or shutil.which('node') or shutil.which('nodejs')
    if node:
        status |= run([node, 'tools/run-pure-tests.js'])
    else:
        print('Node.js not found; running the pure suite inside Blockbench instead.')
        command = [sys.executable, 'tools/live-check.py', '--phase', 'pure']
        if args.blockbench:
            command += ['--blockbench', args.blockbench]
        status |= run(command)

    if args.live:
        command = [sys.executable, 'tools/live-check.py', '--phase', args.phase]
        if args.blockbench:
            command += ['--blockbench', args.blockbench]
        status |= run(command)

    print('\nRESULT: ' + ('PASS' if status == 0 else 'FAIL'))
    return status


if __name__ == '__main__':
    raise SystemExit(main())
