#!/usr/bin/env python3
"""Live verification for the Optic Alignment Tool inside a real Blockbench instance.

  python3 tools/live-check.py                     # full live suite
  python3 tools/live-check.py --phase pure        # pure tests inside Blockbench's JS engine
  python3 tools/live-check.py --blockbench /path/to/blockbench --port 9444 --keep

Blockbench is launched with an isolated --userData directory that contains only this plugin plus
the Cameras plugin (for the camera-element scenario). Nothing in the user's real Blockbench
configuration is touched.
"""
from __future__ import annotations

import argparse
import json
import os
import pathlib
import shutil
import signal
import subprocess
import sys
import tempfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from cdp_client import WebSocket, wait_for_debugger  # noqa: E402

ROOT = pathlib.Path(__file__).resolve().parents[1]
DEFAULT_PLUGIN = ROOT / 'plugin.js'
DEFAULT_CAMERAS = pathlib.Path.home() / '.config/Blockbench/plugins/cameras.js'
PURE_FILES = [
    ROOT / 'src/core/constants.js',
    ROOT / 'src/core/math3.js',
    ROOT / 'src/core/geometry.js',
    ROOT / 'src/core/optics.js',
    ROOT / 'src/core/roles.js',
    ROOT / 'src/core/assignment.js',
    ROOT / 'tests/fixtures/hierarchies.js',
    ROOT / 'tests/fixtures/sim-scene.js',
    ROOT / 'tests/pure-tests.js',
]


def find_blockbench(explicit: str | None) -> pathlib.Path:
    if explicit:
        path = pathlib.Path(explicit)
        if not path.is_file():
            raise SystemExit(f'Blockbench executable not found: {path}')
        return path
    for candidate in ('/opt/Blockbench/blockbench', '/usr/bin/blockbench'):
        if pathlib.Path(candidate).is_file():
            return pathlib.Path(candidate)
    found = shutil.which('blockbench')
    if found:
        return pathlib.Path(found)
    raise SystemExit('Blockbench desktop executable not found; pass --blockbench')


class Session:
    def __init__(self, blockbench: pathlib.Path, plugin_source: pathlib.Path,
                 cameras: pathlib.Path | None, port: int, temp: pathlib.Path):
        self.temp = temp
        temp.mkdir(parents=True, exist_ok=True)
        self.user_data = temp / 'user-data'
        plugins = self.user_data / 'plugins'
        plugins.mkdir(parents=True, exist_ok=True)
        self.plugin = plugins / 'optic_alignment_tool.js'
        shutil.copyfile(plugin_source, self.plugin)
        self.cameras = None
        if cameras and cameras.is_file():
            self.cameras = plugins / 'cameras.js'
            shutil.copyfile(cameras, self.cameras)
        self.log_path = temp / 'blockbench.log'
        self.log = open(self.log_path, 'wb')
        extra = ['--ozone-platform=x11'] + os.environ.get('OAT_BLOCKBENCH_ARGS', '').split()
        self.process = subprocess.Popen(
            [str(blockbench), '--userData', str(self.user_data),
             f'--remote-debugging-port={port}', '--no-sandbox', *extra],
            stdout=self.log, stderr=subprocess.STDOUT, start_new_session=True)
        self.port = port

    def evaluate(self, script: str, timeout: float = 420.0):
        ws = WebSocket(wait_for_debugger(self.port, timeout=120))
        try:
            ws.evaluate(self.READY_SCRIPT, await_promise=True, timeout=150)
            return ws.evaluate(script, await_promise=True, timeout=timeout)
        finally:
            ws.close()

    READY_SCRIPT = """
(async () => {
  const waitFor = (fn, timeout) => new Promise((resolve, reject) => {
    const start = Date.now();
    const tick = () => {
      let value = false;
      try { value = fn(); } catch (error) { value = false; }
      if (value) return resolve(value);
      if (Date.now() - start > timeout) return reject(new Error('Blockbench did not become ready'));
      setTimeout(tick, 100);
    };
    tick();
  });
  await waitFor(() => window.Blockbench && window.Panels && window.Outliner
      && typeof window.Blockbench.on === 'function', 120000);
  await new Promise(resolve => setTimeout(resolve, 800));
  return true;
})()
"""

    def stop(self):
        try:
            os.killpg(os.getpgid(self.process.pid), signal.SIGTERM)
        except ProcessLookupError:
            pass
        try:
            self.process.wait(timeout=15)
        except subprocess.TimeoutExpired:
            try:
                os.killpg(os.getpgid(self.process.pid), signal.SIGKILL)
            except ProcessLookupError:
                pass
        try:
            self.log.close()
        except Exception:
            pass


def pure_script() -> str:
    parts = [path.read_text(encoding='utf-8') for path in PURE_FILES]
    body = '\n'.join(parts)
    return (
        '(async () => {\n'
        + body
        + '\nconst results = OAT_PURE_TESTS.run(window);\n'
        + 'return { tests: results, info: { totals: { total: results.length, '
          'passed: results.filter(entry => entry.ok).length, '
          'failed: results.filter(entry => !entry.ok).length }, '
          'environment: "Blockbench " + Blockbench.version } };\n'
        + '})()\n'
    )


def print_report(report: dict, label: str, report_path: pathlib.Path | None) -> int:
    info = dict(report.get('info', {}))
    if info:
        print(json.dumps(info, indent=2))
    for entry in report.get('tests', []):
        print(('PASS ' if entry.get('ok') else 'FAIL ') + str(entry.get('name')))
        if not entry.get('ok'):
            print('  ' + str(entry.get('error')).replace('\n', '\n  '))
        elif entry.get('value'):
            print('  ' + str(entry.get('value')))
    totals = info.get('totals', {})
    print(f"\n{label}: {totals.get('passed', 0)}/{totals.get('total', 0)} tests passed")
    if report_path:
        report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
        print(f'Report: {report_path}')
    return 0 if not totals.get('failed') else 1


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--phase', choices=['live', 'pure', 'all'], default='all')
    parser.add_argument('--plugin', default=str(DEFAULT_PLUGIN))
    parser.add_argument('--cameras', default=str(DEFAULT_CAMERAS))
    parser.add_argument('--blockbench')
    parser.add_argument('--port', type=int, default=9411)
    parser.add_argument('--keep', action='store_true')
    parser.add_argument('--report')
    args = parser.parse_args()

    blockbench = find_blockbench(args.blockbench)
    plugin = pathlib.Path(args.plugin)
    if not plugin.is_file():
        raise SystemExit(f'Missing plugin build: {plugin} (run python3 build.py)')
    cameras = pathlib.Path(args.cameras) if args.cameras else None
    if cameras and not cameras.is_file():
        print(f'Cameras plugin not found at {cameras}; the camera-element scenario will fall back.')
        cameras = None

    temp = pathlib.Path(tempfile.mkdtemp(prefix='oat-live-'))
    status = 0
    try:
        if args.phase in ('pure', 'all'):
            session = Session(blockbench, plugin, cameras, args.port, temp / 'pure')
            try:
                report = session.evaluate(pure_script())
            finally:
                session.stop()
            report_path = pathlib.Path(args.report) if args.report else temp / 'pure-report.json'
            status |= print_report(report, 'pure suite (inside Blockbench)', report_path)
            args.port += 1

        if args.phase in ('live', 'all'):
            script = (ROOT / 'tests/live/optic-check.js').read_text(encoding='utf-8')
            session = Session(blockbench, plugin, cameras, args.port, temp / 'live')
            try:
                script = script.replace('__PLUGIN_PATH__', json.dumps(str(session.plugin)))
                script = script.replace('__CAMERAS_PATH__',
                                        json.dumps(str(session.cameras) if session.cameras else ''))
                report = session.evaluate(script)
            finally:
                session.stop()
            status |= print_report(report, 'live suite', temp / 'live-report.json')
    finally:
        if args.keep:
            print(f'Session directory: {temp}')
            print(f'Blockbench log: {temp}/blockbench.log')
        else:
            shutil.rmtree(temp, ignore_errors=True)
    return status


if __name__ == '__main__':
    raise SystemExit(main())
