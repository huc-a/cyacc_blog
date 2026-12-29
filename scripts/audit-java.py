#!/usr/bin/env python3
"""Query OSV for the resolved runtime Maven dependencies; fail closed on unavailable scans."""
import argparse
import json
from pathlib import Path
import re
import urllib.request

parser = argparse.ArgumentParser()
parser.add_argument('dependencies', help='mvn dependency:list -DincludeScope=runtime -DoutputFile=...')
parser.add_argument('--out', required=True)
args = parser.parse_args()
entries = []
for line in Path(args.dependencies).read_text(encoding='utf-8-sig').splitlines():
    match = re.match(r'\s*([\w.-]+):([\w.-]+):jar:(?:[^:\s]+:)?([^:\s]+):(compile|runtime)(?:\s|$)', line)
    if match:
        entries.append({'package': {'ecosystem': 'Maven', 'name': f'{match[1]}:{match[2]}'}, 'version': match[3]})
if not entries:
    raise SystemExit('No resolved dependencies parsed; scan did not run')


def post(data):
    request = urllib.request.Request('https://api.osv.dev/v1/querybatch', data=json.dumps(data).encode(), headers={'Content-Type': 'application/json'})
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.load(response)


result = post({'queries': entries})
results = result.get('results')
if not isinstance(results, list) or len(results) != len(entries):
    raise SystemExit('Incomplete OSV response')
findings = []
for entry, item in zip(entries, results):
    if not isinstance(item, dict) or item.get('next_page_token') or item.get('error'):
        raise SystemExit(f'Incomplete OSV result for {entry["package"]["name"]}')
    for vuln in item.get('vulns', []):
        findings.append({**entry, 'id': vuln['id']})
report = {'dependenciesScanned': len(entries), 'unassessed': findings, 'assessed': []}
Path(args.out).write_text(json.dumps(report, indent=2), encoding='utf-8')
print(json.dumps(report, indent=2))
raise SystemExit(1 if findings else 0)
