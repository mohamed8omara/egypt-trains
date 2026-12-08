#!/usr/bin/env python3
"""Offline integrity check for the bundled Egyptian rail snapshot."""
import gzip, json, pathlib, sys
root = pathlib.Path(__file__).resolve().parents[1] / 'assets'
def load(name):
    with gzip.open(root / name, 'rt', encoding='utf-8') as f:
        return [json.loads(line) for line in f if line.strip()]
stations = load('stations.jsonl.gz')
timetable = load('timetable.jsonl.gz')
pairs = load('pairs.jsonl.gz')
ids = {s['id'] for s in stations}
missing = sorted({p[0] for t in timetable for p in t.get('p', [])} - ids)
empty_pairs = sum(not p.get('tr') for p in pairs)
print(f'stations={len(stations)} unique_ids={len(ids)}')
print(f'trains={len(timetable)} stop_points={sum(len(t.get("p", [])) for t in timetable)}')
print(f'pairs={len(pairs)} empty_pairs={empty_pairs}')
if len(ids) != len(stations):
    print('ERROR: duplicate station IDs'); sys.exit(1)
if missing:
    print(f'ERROR: {len(missing)} timetable station IDs missing from station table: {missing[:10]}')
    sys.exit(1)
if any(len(t.get('p', [])) < 2 for t in timetable):
    print('ERROR: timetable record has fewer than two stops'); sys.exit(1)
print('OK: every timetable stop maps to a known station; dataset structure is consistent.')
