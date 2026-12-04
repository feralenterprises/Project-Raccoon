"""Compare exact PF-L03 and PF-E02 development runs without a shared catalog digest."""
import argparse
from collections import Counter
import json
from pathlib import Path

from evaluate import digest, identity
from scenarios import load_state
from verify_development import BASELINE, BASELINE_TRACE, CATALOG as BASELINE_CATALOG, COHORT, pin
from verify_e02 import CATALOG, ENGINE
from world import Action, run

TARGETS = ('f2p-sawmill-order', 'fight-recovery-repair', 'fight-recovery-wall',
           'two-repairs-already-done', 'captain-hidden-f2p-iron-briefed')
RECOVERY_ACTIONS = {'ds1:return-via-wall', 'ds1:sail'}
FIXTURE_BLOCKS = ('background quest completion unavailable', 'no further certified')


def action_id(turn):
    steps = turn.get('reply', {}).get('steps', ())
    return steps[0]['id'] if steps else None


def probe_suppressed_retry(result):
    """Replay a suppressed fight from its recorded truth, outside cohort scoring."""
    if result['terminal'] != 'deadlock':
        return None
    *prior, retry = result['trace']
    if action_id(retry) != 'ds1:elvarg':
        return None
    setbacks = [turn for turn in prior if action_id(turn) == 'ds1:elvarg'
                and turn.get('outcome') == 'setback'
                and identity(turn['request']) == identity(retry['request'])]
    if not setbacks:
        return None
    setback = setbacks[-1]
    restored = [turn for turn in prior if turn['turn'] > setback['turn']
                and turn.get('outcome') == 'applied' and action_id(turn) in RECOVERY_ACTIONS]
    attempts = retry['truth_before']['attempts'].get('fight-elvarg', 0)
    if not restored or attempts <= setback['truth_before']['attempts'].get('fight-elvarg', 0):
        return None
    state = load_state({'state': retry['truth_before']})
    state, outcome, debits, receipts = run(state, [Action('fight-elvarg')])
    return {'setback_turn': setback['turn'], 'access_restored_turn': restored[-1]['turn'],
            'retry_turn': retry['turn'], 'prior_attempts': attempts, 'outcome': outcome,
            'elvarg_defeated': state.has('elvarg'), 'debits': debits, 'receipts': receipts}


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
        last_rejection = None
        for turn in result['trace']:
            if turn.get('outcome') == 'blocked':
                reason = turn['receipts'][-1].get('reason', '')
                action = action_id(turn)
                rejections[(action, reason.split(', have ')[0])] += 1
                last_rejection = (action, reason)
        if result['terminal'] == 'deadlock' and last_rejection:
            action, reason = last_rejection
            if action == action_id(result['trace'][-1]) and reason.startswith(FIXTURE_BLOCKS):
                counts['deadlocks_after_fixture_block'] += 1
    return dict(counts), [{'count': n, 'action': a, 'reason': reason}
                          for (a, reason), n in rejections.most_common()]


def inspect_target(row):
    result = row['candidate']
    transport = {'ds1:buy-ship', 'ds1:ship', 'ds1:repair-again', 'ds1:captain', 'ds1:sail',
                 'ds1:open-wall', 'ds1:return-via-wall', 'ds1:elvarg',
                 'opt:plank-sawmill:f2p', 'opt:plank-sawmill'}
    actions = []
    for turn in result['trace']:
        action = action_id(turn)
        if action in transport:
            actions.append(dict(action=action, outcome=turn.get('outcome'), debits=turn.get('debits')))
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
    changed_cases = {'baseline_only': [], 'candidate_only': []}
    for name in before:
        prior, new = before[name], after[name]
        if new['reference'] != prior['reference']:
            raise ValueError(f'independent witness changed for {name}')
        if prior['reference']['feasibility'] == 'feasible':
            a, b = (case['candidate']['world_complete'] for case in (prior, new))
            transition = 'both' if a and b else 'baseline_only' if a else 'candidate_only' if b else 'neither'
            transitions[transition] += 1
            if transition in changed_cases:
                changed_cases[transition].append(name)
    baseline_findings, _ = findings(before)
    candidate_findings, rejections = findings(after)
    retry_probes = {}
    for name, row in after.items():
        probe = probe_suppressed_retry(row['candidate'])
        if probe is not None:
            retry_probes[name] = probe
    return {
        'feasible_pairs': dict(transitions),
        'changed_feasible_cases': changed_cases,
        'baseline_findings': baseline_findings,
        'candidate_findings': candidate_findings,
        'candidate_rejections': rejections,
        'candidate_terminals': dict(Counter(row['candidate']['terminal'] for row in after.values())),
        'suppressed_fight_retry_probes': retry_probes,
        'targeted': {name: {'baseline': inspect_target(before[name]),
                            'candidate': inspect_target(after[name])} for name in TARGETS},
    }


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('baseline', type=Path)
    parser.add_argument('candidate', type=Path)
    args = parser.parse_args()
    print(json.dumps(compare(args.baseline, args.candidate), indent=2, sort_keys=True))
