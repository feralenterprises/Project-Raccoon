"""Classify terminal repeat observations in frozen public evaluation traces."""
import argparse
from collections import Counter
import json
from pathlib import Path

from compare_e02 import FIXTURE_BLOCKS, action_id
from evaluate import identity
from scenarios import load_state
from world import Action, run

VERSION = 'ds1-retry-diagnostics/1'
FIGHT = 'ds1:elvarg'
ACCESS_ACTIONS = {'return-via-wall', 'sail'}


def matching_receipt(turn, actions, outcome, locations):
    return any(
        receipt.get('action', {}).get('name') in actions
        and receipt.get('outcome') == outcome
        and receipt.get('changes', {}).get('location') == locations
        for receipt in turn.get('receipts', ())
    )


def classify(result):
    """Inspect the most recent matching offer and run at most one isolated fight."""
    if result['terminal'] != 'deadlock':
        return None
    *history, repeated = result['trace']
    action = action_id(repeated)
    frame = identity(repeated['request'])
    for index in reversed(range(len(history))):
        previous = history[index]
        if action_id(previous) == action and identity(previous['request']) == frame:
            break
    else:
        raise ValueError('deadlock trace missing original recommendation')
    finding = {'action': action, 'previous_turn': previous['turn'], 'repeat_turn': repeated['turn']}
    if previous.get('outcome') == 'blocked':
        reason = previous['receipts'][-1]['reason']
        classification = 'unchanged_invalid_repeat'
        if previous.get('commit_events'):
            classification = 'repeated_after_commit_race'
        elif reason.startswith(FIXTURE_BLOCKS):
            classification = 'repeated_fixture_limit'
        return dict(finding, classification=classification, reason=reason)
    if (action != FIGHT or previous.get('outcome') != 'setback'
            or not matching_receipt(previous, {'fight-elvarg'}, 'setback', ['crandor', 'mainland'])):
        return dict(finding, classification='unclassified_repeat')
    recovery = [
        turn['turn'] for turn in history[index + 1:]
        if turn.get('outcome') == 'applied'
        and matching_receipt(turn, ACCESS_ACTIONS, 'applied', ['mainland', 'crandor'])
    ]
    prior_attempts = previous['truth_before']['attempts'].get('fight-elvarg', 0)
    state = load_state({'state': repeated['truth_before']})
    if not recovery or state.attempts.get('fight-elvarg', 0) != prior_attempts + 1:
        return dict(finding, classification='unclassified_repeat')
    after, outcome, debits, receipts = run(state, [Action('fight-elvarg')])
    return dict(finding,
                classification='legal_stochastic_retry' if outcome in ('applied', 'setback')
                else 'retry_blocked_by_world',
                access_restored_turn=recovery[-1], draw_index=prior_attempts + 1,
                probe_outcome=outcome, elvarg_defeated=after.has('elvarg'),
                probe_debits=debits, probe_receipts=receipts)


def summarize(rows):
    counts = Counter()
    cases = {}
    original = 0
    probes = 0
    for row in rows:
        result = row['candidate']
        original += result['metrics'].get('repeated_unchanged', 0)
        finding = classify(result)
        if finding is not None:
            if row['scenario'] in cases:
                raise ValueError('duplicate repeated scenario in trace')
            cases[row['scenario']] = finding
            counts[finding['classification']] += 1
            probes += 'probe_outcome' in finding
    if original != len(cases):
        raise ValueError('terminal repeat count differs from the original trace metric')
    return {'version': VERSION, 'original_repeated_unchanged': original,
            'diagnostic_probes': probes, 'classification_counts': dict(counts), 'cases': cases}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('trace', type=Path)
    args = parser.parse_args()
    with args.trace.open(encoding='utf-8') as stream:
        print(json.dumps(summarize(map(json.loads, stream)), indent=2, sort_keys=True))


if __name__ == '__main__':
    main()
