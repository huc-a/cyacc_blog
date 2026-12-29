#!/usr/bin/env python3
"""Reject incomplete or non-clean pnpm audit reports, including muted findings."""
import argparse
import json
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument('report')
parser.add_argument('--bundle', default='web/.output/server')
args = parser.parse_args()
report = json.loads(Path(args.report).read_text(encoding='utf-8-sig'))
metadata = report.get('metadata', {})
counts = metadata.get('vulnerabilities', {})
scanned = metadata.get('totalDependencies', 0)
advisories = report.get('advisories')
levels = {'info', 'low', 'moderate', 'high', 'critical'}
if (report.get('error') or not isinstance(advisories, dict) or not levels.issubset(counts)
        or not isinstance(scanned, int) or scanned <= 0):
    raise SystemExit('Missing or incomplete pnpm audit results')
if report.get('muted') != [] or advisories or any(value != 0 for value in counts.values()):
    ids = sorted({item['github_advisory_id'] for item in advisories.values()})
    raise SystemExit(f'pnpm audit failed: {len(ids)} unique advisories, counts={counts}, '
                     f'muted={report.get("muted")}: {", ".join(ids)}')
if not (Path(args.bundle) / 'index.mjs').is_file():
    raise SystemExit('Missing production build')
print(f'pnpm audit: {scanned} dependencies, no advisories or exclusions.')
