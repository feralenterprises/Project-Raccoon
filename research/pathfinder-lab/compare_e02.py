"""Compare exact PF-L03 and PF-E02 development runs without a shared catalog digest."""
import argparse
from collections import Counter
import json
from pathlib import Path

from evaluate import digest
from verify_development import BASELINE, BASELINE_TRACE, CATALOG as BASELINE_CATALOG, COHORT, pin
from verify_e02 import CATALOG, ENGINE

TARGETS = ('f2p-sawmill-order', 'fight-recovery-repair', 'fight-recovery-wall',
           'two-repairs-already-done', 'captain-hidden-f2p-iron-briefed')


def load(path, engine, catalog):
    manifest = json.loads((path / 'manifest.json').read_text())
    for key, expected in [('engine_commit', engine), ('catalog_sha256', catalog), ('scenario_sha256', COHORT)]:
        pin(key, manifest[key], expected)
    rows = {}
    with (path / 'trace.jsonl').open() as stream:
        for line in stream:
            row = json.loads(line)
            if row['scenario'] in rows:
                raise ValueError('duplicate development case')
            rows[row['scenario']] = row
    pin('development case count', len(rows), 191)
    return manifest, rows


def findings(rows):
    counts = Counter()
    rejections = Counter()
    for row in rows.values():
        result = row['candidate']
        counts.update({key: value for key, value in result['metrics'].items() if key in (
            'false_readiness', 'false_complete', 'fixture_capability_blocks', 'world_rule_blocks',
            'background_coverage_differences', 'ledger_mismatch', 'setbacks', 'invalid_action')})
        counts['deadlocks'] += result['terminal'] == 'deadlock'
        counts['unmapped'] += result['terminal'] == 'unmapped'
        counts['transport_errors'] += result['terminal'] == 'contract-error'
        for turn in result['trace']:
            if turn.get('outcome') == 'blocked':
                reason = turn['receipts'][-1].get('reason', '')
                action = turn['reply']['steps'][0]['id']
                rejections[(action, reason.split(', have ')[0])] += 1
    return dict(counts), [{'count': n, 'action': a, 'reason': reason}
                          for (a, reason), n in rejections.most_common()]


def inspect_target(row):
    result = row['candidate']
    transport = {'ds1:buy-ship', 'ds1:ship', 'ds1:repair-again', 'ds1:captain', 'ds1:sail',
                 'ds1:open-wall', 'ds1:return-via-wall', 'ds1:elvarg',
                 'opt:plank-sawmill:f2p', 'opt:plank-sawmill'}
    actions = []
    for turn in result['trace']:
        steps = turn.get('reply', {}).get('steps', ())
        if steps and steps[0]['id'] in transport:
            actions.append(dict(action=steps[0]['id'], outcome=turn.get('outcome'), debits=turn.get('debits')))
    return {'terminal': result['terminal'], 'transport': actions}


def compare(baseline, candidate):
    pin('frozen baseline trace', digest(baseline / 'trace.jsonl'), BASELINE_TRACE)
    original, before = load(baseline, BASELINE, BASELINE_CATALOG)
    revised, after = load(candidate, ENGINE, CATALOG)
    pin('case IDs and order', list(after), list(before))
    for path, sha in original['source_sha256'].items():
        pin(f'frozen lab source {path}', revised['source_sha256'].get(path), sha)
    for key in ('world', 'limit', 'goal'):
        pin(key, revised[key], original[key])
    transitions = Counter()
    for name in before:
        prior, new = before[name], after[name]
        if new['reference'] != prior['reference']:
            raise ValueError(f'independent witness changed for {name}')
        if prior['reference']['feasibility'] == 'feasible':
            a, b = (case['candidate']['world_complete'] for case in (prior, new))
            transitions['both' if a and b else 'baseline_only' if a else 'candidate_only' if b else 'neither'] += 1
    baseline_findings, _ = findings(before)
    candidate_findings, rejections = findings(after)
    return {
        'feasible_pairs': dict(transitions),
        'baseline_findings': baseline_findings,
        'candidate_findings': candidate_findings,
        'candidate_rejections': rejections,
        'candidate_terminals': dict(Counter(row['candidate']['terminal'] for row in after.values())),
        'targeted': {name: {'baseline': inspect_target(before[name]),
                            'candidate': inspect_target(after[name])} for name in TARGETS},
    }


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('baseline', type=Path)
    parser.add_argument('candidate', type=Path)
    args = parser.parse_args()
    print(json.dumps(compare(args.baseline, args.candidate), indent=2, sort_keys=True))
