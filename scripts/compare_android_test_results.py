#!/usr/bin/env python3
# Copyright (C) 2026 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
"""Compares an instrumented (connectedAndroidTest) JUnit XML report with a known-failures list.

Usage:
  compare_android_test_results.py REPORT.xml BASELINE.txt [--write]

BASELINE.txt holds one "fully.qualified.Class#method" per line; blank lines and lines starting
with '#' are ignored. The script prints failures not in the baseline (regressions) and baseline
entries that passed (fixed or no longer failing), and exits non-zero if there are regressions.
With --write, the tests that failed in REPORT.xml replace the entries in BASELINE.txt (comments
and the order of the existing entries are kept).
"""

import sys
import xml.etree.ElementTree as ET


def read_report(path):
    failed, passed = set(), set()
    for case in ET.parse(path).getroot().iter('testcase'):
        name = f"{case.get('classname')}#{case.get('name')}"
        if case.find('failure') is not None or case.find('error') is not None:
            failed.add(name)
        elif case.find('skipped') is None:
            passed.add(name)
    return failed, passed


def read_baseline(path):
    with open(path, encoding='utf-8') as f:
        lines = f.read().splitlines()
    entries = [l.strip() for l in lines if l.strip() and not l.lstrip().startswith('#')]
    return lines, entries


def write_baseline(path, lines, failed):
    out, seen = [], set()
    for line in lines:
        entry = line.strip()
        if entry and not entry.startswith('#'):
            if entry not in failed:
                continue
            seen.add(entry)
        out.append(line)
    out.extend(sorted(failed - seen))
    with open(path, 'w', encoding='utf-8') as f:
        f.write('\n'.join(out) + '\n')


def main(argv):
    args = [a for a in argv[1:] if a != '--write']
    if len(args) != 2:
        print(__doc__, file=sys.stderr)
        return 2
    report, baseline_path = args
    failed, passed = read_report(report)
    lines, baseline = read_baseline(baseline_path)
    known = set(baseline)

    if '--write' in argv:
        write_baseline(baseline_path, lines, failed)
        print(f'Wrote {len(failed)} known failures to {baseline_path}')
        return 0

    regressions = sorted(failed - known)
    fixed = sorted(e for e in baseline if e in passed)
    print(f'{len(failed)} failed ({len(failed & known)} known), {len(passed)} passed.')
    if regressions:
        print(f'\nNew failures ({len(regressions)}):')
        print('\n'.join(f'  {t}' for t in regressions))
    if fixed:
        print(f'\nKnown failures that now pass ({len(fixed)}); remove them from the baseline:')
        print('\n'.join(f'  {t}' for t in fixed))
    return 1 if regressions else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
