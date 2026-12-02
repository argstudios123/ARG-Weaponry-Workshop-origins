#!/usr/bin/env python3
"""Run the pure JavaScript contract tests in headless Chromium.

No npm, node or third-party package is required. The test page loads the same IIFE modules
the plugin bundle uses and writes its report into #argwo-test-result.
"""
from __future__ import annotations

import argparse
import pathlib
import shutil
import subprocess
import sys
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
TEST_PAGE = ROOT / "tests" / "test.html"


def find_chromium(explicit: str | None) -> str | None:
    if explicit:
        return explicit
    for name in ("chromium", "chromium-browser", "google-chrome", "google-chrome-stable"):
        found = shutil.which(name)
        if found:
            return found
    return None


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--browser", help="Chromium/Chrome executable override")
    args = parser.parse_args()
    browser = find_chromium(args.browser)
    if not browser:
        print("No Chromium/Chrome executable found; open tests/test.html manually.", file=sys.stderr)
        return 2
    if not TEST_PAGE.is_file():
        print(f"Missing test page: {TEST_PAGE}", file=sys.stderr)
        return 2

    with tempfile.TemporaryDirectory(prefix="argwo-chrome-") as profile:
        command = [
            browser,
            "--headless=new",
            "--no-sandbox",
            "--disable-gpu",
            "--disable-dev-shm-usage",
            f"--user-data-dir={profile}",
            "--allow-file-access-from-files",
            "--virtual-time-budget=3000",
            "--dump-dom",
            TEST_PAGE.as_uri(),
        ]
        completed = subprocess.run(command, text=True, capture_output=True, timeout=60)
    output = completed.stdout
    start = output.find('id="argwo-test-result"')
    if start >= 0:
        open_tag_end = output.find(">", start)
        close = output.find("</pre>", open_tag_end)
        report = output[open_tag_end + 1:close] if open_tag_end >= 0 and close >= 0 else output
    else:
        report = completed.stdout + completed.stderr
    print(report.strip())
    if completed.returncode != 0:
        print(f"Chromium exited with {completed.returncode}", file=sys.stderr)
        return completed.returncode or 1
    if "OK —" not in report and "OK -" not in report:
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
