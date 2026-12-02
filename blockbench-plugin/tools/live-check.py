#!/usr/bin/env python3
"""Live Blockbench 5.2.2 desktop verification for the ARG display bridge.

Dependency-free: uses Blockbench's Electron remote debugging port and a small raw WebSocket
client (tools/cdp_client.py) to drive the real application.

  python3 tools/live-check.py                 # sync phase + reopen phase
  python3 tools/live-check.py --phase sync    # one phase
  python3 tools/live-check.py --project /path/to/model.bbmodel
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
REPOSITORY = ROOT.parent
DEFAULT_PLUGIN = ROOT / 'plugin.js'
DEFAULT_DISPLAY_JSON = (REPOSITORY / 'common/src/main/resources/assets/arg_weaponry/weapon_packs/'
                        'arg_default_pack/assets/arg_pack/display/weapons/assault_rifles/ak74m/ak74m.json')
DEFAULT_ANIMATION_JSON = (REPOSITORY / 'common/src/main/resources/assets/arg_weaponry/weapon_packs/'
                          'arg_default_pack/assets/arg_pack/animations/weapons/assault_rifles/ak74m/'
                          'ak74m.animation.json')
DEFAULT_MESHY = pathlib.Path.home() / '.config/Blockbench/plugins/meshy.js'
DEFAULT_BACKUPS = pathlib.Path.home() / '.config/Blockbench/backups'


def find_blockbench(explicit: str | None) -> pathlib.Path:
    if explicit:
        return pathlib.Path(explicit)
    for candidate in ('/opt/Blockbench/blockbench', '/usr/bin/blockbench'):
        if pathlib.Path(candidate).is_file():
            return pathlib.Path(candidate)
    found = shutil.which('blockbench')
    if found:
        return pathlib.Path(found)
    raise SystemExit('Blockbench desktop executable not found; pass --blockbench')


def find_project(explicit: str | None) -> pathlib.Path:
    """The harness only opens the project the caller names.

    It deliberately has no bundled demonstration or fixture project: the plugin must work on the
    currently open project, and a test run must never present a specific weapon as the default ARG
    project.
    """
    if not explicit:
        raise SystemExit('No project selected; pass --project /path/to/model.bbmodel')
    path = pathlib.Path(explicit)
    if not path.is_file():
        raise SystemExit(f'Project not found: {path}')
    return path


class Session:
    def __init__(self, blockbench: pathlib.Path, project: pathlib.Path, plugin_source: pathlib.Path,
                 port: int, temp: pathlib.Path):
        self.temp = temp
        temp.mkdir(parents=True, exist_ok=True)
        self.plugin = temp / 'arg_weaponry_workshop_origins.js'
        shutil.copyfile(plugin_source, self.plugin)
        self.project_copy = temp / 'project.bbmodel'
        shutil.copyfile(project, self.project_copy)
        self.user_data = temp / 'user-data'
        self.user_data.mkdir()
        self.log_path = temp / 'blockbench.log'
        self.log = open(self.log_path, 'wb')
        extra_args = os.environ.get('ARGWO_BLOCKBENCH_ARGS', '').split()
        self.process = subprocess.Popen(
            [str(blockbench), '--userData', str(self.user_data),
             f'--remote-debugging-port={port}', '--no-sandbox', *extra_args],
            stdout=self.log, stderr=subprocess.STDOUT, start_new_session=True)
        self.port = port

    def evaluate(self, script: str, timeout: float = 300.0):
        ws = WebSocket(wait_for_debugger(self.port, timeout=90))
        try:
            return ws.evaluate(script, await_promise=True, timeout=timeout)
        finally:
            ws.close()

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


def prepare_plain_project(blockbench: pathlib.Path, source: pathlib.Path,
                          temp: pathlib.Path, port: int) -> pathlib.Path:
    """Return a normal .bbmodel.

    Blockbench backups use a compressed envelope and can trigger an internal conversion save while a
    plugin is loading; live tests use a plain JSON copy instead so project identity is deterministic.
    """
    with source.open('rb') as handle:
        prefix = handle.read(4)
    if prefix.startswith(b'{'):
        return source
    target = temp / 'project-source.bbmodel'
    user_data = temp / 'prepare-user-data'
    user_data.mkdir()
    log = open(temp / 'prepare-blockbench.log', 'wb')
    process = subprocess.Popen(
        [str(blockbench), '--userData', str(user_data), f'--remote-debugging-port={port}',
         '--no-sandbox', *os.environ.get('ARGWO_BLOCKBENCH_ARGS', '').split()],
        stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        ws = WebSocket(wait_for_debugger(port, timeout=90))
        try:
            script = r"""
(async () => {
  const waitFor = (fn, timeout) => new Promise((resolve, reject) => {
    const start = Date.now();
    const tick = () => {
      let value = false;
      try { value = fn(); } catch (error) { value = false; }
      if (value) return resolve(value);
      if (Date.now() - start > timeout) return reject(new Error('timeout'));
      setTimeout(tick, 50);
    };
    tick();
  });
  await waitFor(() => window.Blockbench && typeof autoParseJSON === 'function', 60000);
  return await new Promise((resolve, reject) => {
    Blockbench.read([__SOURCE__], {}, files => {
      try {
        const model = autoParseJSON(files[0].content, false);
        if (model.meta) delete model.meta.backup;
        Blockbench.writeFile(__TARGET__, {content: JSON.stringify(model), savetype: 'text'});
        resolve({ keys: Object.keys(model), display: Boolean(model.arg_weaponry_display) });
      } catch (error) { reject(error); }
    });
  });
})()
"""
            script = script.replace('__SOURCE__', json.dumps(str(source)))
            script = script.replace('__TARGET__', json.dumps(str(target)))
            ws.evaluate(script, await_promise=True, timeout=120)
        finally:
            ws.close()
    finally:
        try:
            os.killpg(os.getpgid(process.pid), signal.SIGTERM)
        except ProcessLookupError:
            pass
        try:
            process.wait(timeout=10)
        except Exception:
            try:
                os.killpg(os.getpgid(process.pid), signal.SIGKILL)
            except Exception:
                pass
        log.close()
    if not target.is_file():
        raise SystemExit(f'Could not prepare a plain project from {source}')
    return target



def run_script(session: Session, script_path: pathlib.Path, replacements: dict[str, str]):
    text = script_path.read_text(encoding='utf-8')
    for key, value in replacements.items():
        text = text.replace(key, json.dumps(value))
    return session.evaluate(text)


def print_report(report: dict, label: str, report_path: pathlib.Path):
    info = dict(report.get('info', {}))
    info.pop('loadedArgDocument', None)
    print(json.dumps(info, indent=2))
    for entry in report.get('tests', []):
        print(('PASS ' if entry['ok'] else 'FAIL ') + entry['name'])
        if not entry['ok']:
            print('  ' + str(entry['error']).replace('\n', '\n  '))
    totals = report.get('info', {}).get('totals', {})
    print(f"\n{label}: {totals.get('passed')}/{totals.get('total')} tests passed")
    print(f'Report: {report_path}')
    return 0 if not totals.get('failed') else 1


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--phase', choices=['sync', 'reopen', 'both', 'project', 'project-reopen', 'isolation',
                                         'isolation-reopen', 'ads', 'meshy', 'all'], default='both')
    parser.add_argument('--project', help='AK-74M Bedrock Entity .bbmodel')
    parser.add_argument('--plugin', default=str(DEFAULT_PLUGIN))
    parser.add_argument('--display-json', default=str(DEFAULT_DISPLAY_JSON))
    parser.add_argument('--animation', default=str(DEFAULT_ANIMATION_JSON))
    parser.add_argument('--meshy', default=str(DEFAULT_MESHY))
    parser.add_argument('--arg-project', help='compiled ARG Animated Model .bbmodel for project-reopen')
    parser.add_argument('--blockbench', help='Blockbench desktop executable')
    parser.add_argument('--port', type=int, default=9333)
    parser.add_argument('--keep', action='store_true', help='keep the temporary session directory')
    args = parser.parse_args()

    blockbench = find_blockbench(args.blockbench)
    project = find_project(args.project)
    plugin = pathlib.Path(args.plugin)
    display_json = pathlib.Path(args.display_json)
    animation_json = pathlib.Path(args.animation)
    meshy_plugin = pathlib.Path(args.meshy)
    if not plugin.is_file():
        raise SystemExit(f'Missing plugin build: {plugin} (run python3 build.py)')
    if args.phase in ('sync', 'both', 'all') and not display_json.is_file():
        raise SystemExit(f'Missing display JSON: {display_json}')
    if args.phase in ('ads', 'all') and not animation_json.is_file():
        raise SystemExit(f'Missing animation JSON: {animation_json}')
    if args.phase == 'meshy' and not meshy_plugin.is_file():
        raise SystemExit(f'Missing Meshy plugin: {meshy_plugin} (use --meshy)')

    temp = pathlib.Path(tempfile.mkdtemp(prefix='argwo-live-'))
    project = prepare_plain_project(blockbench, project, temp, args.port + 100)
    reopen_path = temp / 'argwo-reopen.bbmodel'
    arg_project_path = pathlib.Path(args.arg_project) if args.arg_project else temp / 'arg-animated-model.bbmodel'
    status = 0
    port = args.port
    try:
        if args.phase in ('sync', 'both', 'all'):
            session = Session(blockbench, project, plugin, port, temp / 'sync')
            try:
                report = run_script(session, ROOT / 'tests/live/sync-check.js', {
                    '__PLUGIN_PATH__': str(session.plugin),
                    '__DISPLAY_JSON__': display_json.read_text(encoding='utf-8'),
                    '__REOPEN_PATH__': str(reopen_path),
                    '__PROJECT_PATH__': str(session.project_copy),
                })
            finally:
                session.stop()
            report_path = temp / 'sync-report.json'
            report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
            status |= print_report(report, 'sync phase', report_path)
            port += 1

        if args.phase in ('reopen', 'both', 'all'):
            if not reopen_path.is_file():
                raise SystemExit('The sync phase did not write a reopenable project')
            session = Session(blockbench, reopen_path, plugin, port, temp / 'reopen')
            try:
                report = run_script(session, ROOT / 'tests/live/reopen-check.js', {
                    '__PLUGIN_PATH__': str(session.plugin),
                    '__PROJECT_PATH__': str(session.project_copy),
                })
            finally:
                session.stop()
            report_path = temp / 'reopen-report.json'
            report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
            status |= print_report(report, 'reopen phase', report_path)
            port += 1

        if args.phase in ('project', 'all'):
            session = Session(blockbench, project, plugin, port, temp / 'project')
            try:
                report = run_script(session, ROOT / 'tests/live/project-check.js', {
                    '__PLUGIN_PATH__': str(session.plugin),
                    '__PROJECT_PATH__': str(session.project_copy),
                    '__REOPEN_PATH__': str(arg_project_path),
                })
            finally:
                session.stop()
            report_path = temp / 'project-report.json'
            report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
            status |= print_report(report, 'project phase', report_path)
            port += 1

        if args.phase in ('project-reopen', 'all'):
            if not arg_project_path.is_file():
                raise SystemExit('The project phase did not write a reopenable ARG project')
            session = Session(blockbench, arg_project_path, plugin, port, temp / 'project-reopen')
            try:
                report = run_script(session, ROOT / 'tests/live/project-reopen-check.js', {
                    '__PLUGIN_PATH__': str(session.plugin),
                    '__PROJECT_PATH__': str(session.project_copy),
                })
            finally:
                session.stop()
            report_path = temp / 'project-reopen-report.json'
            report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
            status |= print_report(report, 'project reopen phase', report_path)
            port += 1

        if args.phase in ('isolation', 'all'):
            isolation_project = temp / 'isolation-arg.bbmodel'
            session = Session(blockbench, project, plugin, port, temp / 'isolation')
            try:
                report = run_script(session, ROOT / 'tests/live/isolation-check.js', {
                    '__PLUGIN_PATH__': str(session.plugin),
                    '__PROJECT_PATH__': str(session.project_copy),
                    '__MESHY_PATH__': '',
                    '__REOPEN_PATH__': str(isolation_project),
                })
            finally:
                session.stop()
            report_path = temp / 'isolation-report.json'
            report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
            status |= print_report(report, 'isolation phase', report_path)
            port += 1

        if args.phase in ('isolation-reopen', 'all'):
            isolation_project = temp / 'isolation-arg.bbmodel'
            if not isolation_project.is_file():
                raise SystemExit('The isolation phase did not write a reopenable ARG project')
            session = Session(blockbench, isolation_project, plugin, port, temp / 'isolation-reopen')
            try:
                report = run_script(session, ROOT / 'tests/live/project-reopen-check.js', {
                    '__PLUGIN_PATH__': str(session.plugin),
                    '__PROJECT_PATH__': str(session.project_copy),
                })
            finally:
                session.stop()
            report_path = temp / 'isolation-reopen-report.json'
            report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
            status |= print_report(report, 'isolation reopen phase', report_path)
            port += 1

        if args.phase in ('ads', 'all'):
            session = Session(blockbench, project, plugin, port, temp / 'ads')
            try:
                report = run_script(session, ROOT / 'tests/live/ads-check.js', {
                    '__PLUGIN_PATH__': str(session.plugin),
                    '__PROJECT_PATH__': str(session.project_copy),
                    '__ANIMATION_PATH__': str(animation_json),
                })
            finally:
                session.stop()
            report_path = temp / 'ads-report.json'
            report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
            status |= print_report(report, 'ads phase', report_path)
            port += 1

        if args.phase in ('meshy', 'all'):
            if meshy_plugin.is_file():
                session = Session(blockbench, project, plugin, port, temp / 'meshy')
                try:
                    report = run_script(session, ROOT / 'tests/live/isolation-check.js', {
                        '__PLUGIN_PATH__': str(session.plugin),
                        '__PROJECT_PATH__': str(session.project_copy),
                        '__MESHY_PATH__': str(meshy_plugin),
                        '__REOPEN_PATH__': str(temp / 'meshy-arg.bbmodel'),
                    })
                finally:
                    session.stop()
                report_path = temp / 'meshy-report.json'
                report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
                status |= print_report(report, 'meshy phase', report_path)
            else:
                print('Meshy phase skipped: no Meshy plugin at ' + str(meshy_plugin))

    finally:
        if args.keep:
            print(f'Session directory: {temp}')
        else:
            shutil.rmtree(temp, ignore_errors=True)
    return status


if __name__ == '__main__':
    raise SystemExit(main())

