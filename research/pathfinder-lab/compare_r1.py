"""Compare public PF-E02 and PF-E02-R1 runs with separate supplemental scores."""
import argparse
from collections import Counter
import json
from pathlib import Path

from compare_e02 import action_id, findings, inspect_target, TARGETS
from retry_diagnostics_v1 import summarize
from r1_compat import PATCHES, REPAIRS, SEAWORTHY
import verify_e02
import verify_r1
from verify_development import COHORT, digest, pin

REFERENCE_TRACE = '29c30bd847b04c83a0ee2693d2256111eb2eb219554098f6dca3a47afddc9566'


def load(path, revision, catalog):
    manifest = json.loads((path / 'manifest.json').read_text())
    pin('engine revision', manifest['engine_commit'], revision)
    pin('catalog', manifest['catalog_sha256'], catalog)
    rows = {}
    with (path / 'trace.jsonl').open() as stream:
        for row in map(json.loads, stream):
            pin('unique case ID', row['scenario'] in rows, False)
            rows[row['scenario']] = row
    return manifest, rows


def physical_spend(result):
    # Both forms were checked against the actual state transition during replay.
    # The counters have different units and neither is a physical resource.
    return {key: n for key, n in result['spend'].items() if key not in (PATCHES, SEAWORTHY)}


def probe_summary(row):
    result = row['candidate']
    boundary = [{'turn': turn['turn'], 'action': action_id(turn),
                 'outcome': turn.get('outcome'), 'actual': turn.get('debits'),
                 'offered': turn['reply']['steps'][0]['spendIfSelected'],
                 'forecast': turn['reply']['steps'][0]['forecastOnly'],
                 'truth_change': turn.get('truth_delta', {}).get('repairs')}
                for turn in result['trace'] if action_id(turn) in (*REPAIRS, 'ds1:sail')]
    first = result['trace'][0]
    return {'terminal': result['terminal'], 'first_status': first['reply']['status'],
            'first_action': action_id(first), 'observe': first['reply']['interface']['observe'],
            'hull_observation': {key: first['request']['facts'][key] for key in (PATCHES, SEAWORTHY)
                                 if key in first['request']['facts']},
            'boundary': boundary, 'spend': physical_spend(result)}


def repair_forecast_mismatches(rows):
    mismatches = []
    for row in rows.values():
        for turn in row['candidate']['trace']:
            if action_id(turn) not in REPAIRS or turn.get('outcome') != 'applied':
                continue
            old, new = turn['truth_delta']['repairs']
            forecast = turn['reply']['steps'][0]['forecastOnly'].get(PATCHES)
            if forecast != new - old:
                mismatches.append({'case': row['scenario'], 'turn': turn['turn'],
                                   'forecast': forecast, 'applied_patches': new - old})
    return mismatches


def compare(reference, candidate, probes=False):
    old_meta, before = load(reference, verify_e02.ENGINE, verify_e02.CATALOG)
    new_meta, after = load(candidate, verify_r1.ENGINE, verify_r1.CATALOG)
    pin('cohort and seeds', new_meta['scenario_sha256'], old_meta['scenario_sha256'])
    pin('identities and order', list(after), list(before))
    pin('case count', len(after), 10 if probes else 191)
    if not probes:
        pin('development cohort', old_meta['scenario_sha256'], COHORT)
        pin('frozen PF-E02 trace', digest(reference / 'trace.jsonl'), REFERENCE_TRACE)
    for key in ('world', 'limit', 'goal'):
        pin(key, new_meta[key], old_meta[key])
    for name in ('bridge.py', 'e02_compat.py', 'evaluate.py', 'reference.py', 'scenarios.py', 'world.py'):
        pin(f'frozen source {name}', new_meta['source_sha256'][name], old_meta['source_sha256'][name])
    completions = Counter()
    changes = {}
    physical_changes = {}
    for key, old in before.items():
        new = after[key]
        a, b = old['candidate'], new['candidate']
        pin(f'reference witness {key}', new['reference'], old['reference'])
        pin(f'seed {key}', b['seed'], a['seed'])
        if old['reference']['feasibility'] != 'feasible':
            continue
        gained, lost = b['world_complete'], a['world_complete']
        category = 'shared' if gained and lost else 'gained' if gained else 'lost' if lost else 'neither'
        completions[category] += 1
        if category in ('gained', 'lost'):
            changes[key] = category
        if category == 'shared' and a['events'] == b['events'] and physical_spend(a) != physical_spend(b):
            physical_changes[key] = {'reference': physical_spend(a), 'candidate': physical_spend(b)}
    old_findings, old_rejections = findings(before)
    new_findings, new_rejections = findings(after)
    details = probe_summary if probes else inspect_target
    return {
        'feasible_pairs': dict(completions), 'completion_changes': changes,
        'physical_spend_changes_on_shared_completions': physical_changes,
        'reference_findings': old_findings, 'candidate_findings': new_findings,
        'reference_rejections': old_rejections, 'candidate_rejections': new_rejections,
        'candidate_repair_forecast_mismatches': repair_forecast_mismatches(after),
        'reference_repeats': summarize(before.values()), 'candidate_repeats': summarize(after.values()),
        'reference_terminals': dict(Counter(row['candidate']['terminal'] for row in before.values())),
        'candidate_terminals': dict(Counter(row['candidate']['terminal'] for row in after.values())),
        'selected_cases': {key: {'reference': details(before[key]), 'candidate': details(after[key])}
                           for key in (before if probes else TARGETS)},
    }


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('reference', type=Path)
    parser.add_argument('candidate', type=Path)
    parser.add_argument('--probes', action='store_true')
    args = parser.parse_args()
    print(json.dumps(compare(args.reference, args.candidate, args.probes), indent=2, sort_keys=True))
