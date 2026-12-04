import copy
from dataclasses import asdict
import hashlib
import unittest
from unittest.mock import patch

import hull_probes_v1 as hull
import retry_diagnostics_v1 as retry
from world import Action, State, run


def fight_trace(*, failures=1, restore=True):
    island = State(seed=55, location='crandor', flags=['ship-owned', 'sailed', 'wall'],
                   options={'forced_failures': failures})
    initial, outcome, debits, receipts = run(island, [Action('fight-elvarg')])
    frame = {'facts': {'state:ds1:on-crandor': {'status': 'VERIFIED', 'value': 1}}}
    fight = {
        'turn': 1, 'truth_before': asdict(island), 'request': dict(frame, revision=1),
        'reply': {'steps': [{'id': 'ds1:elvarg'}]}, 'outcome': outcome,
        'debits': debits, 'receipts': receipts,
    }
    trace = [fight]
    state = initial
    if restore:
        state, outcome, _, receipts = run(initial, [Action('return-via-wall')])
        trace.append({'turn': 2, 'outcome': outcome, 'receipts': receipts})
    trace.append({'turn': len(trace) + 1, 'truth_before': asdict(state),
                  'request': dict(frame, revision=len(trace) + 1), 'reply': fight['reply'],
                  'outcome': 'deadlock'})
    return {'terminal': 'deadlock', 'trace': trace, 'metrics': {'repeated_unchanged': 1}}


class RetryTests(unittest.TestCase):
    def test_receipted_recovery_allows_one_isolated_draw_without_rescoring(self):
        result = fight_trace()
        original = copy.deepcopy(result)
        with patch.object(retry, 'run', wraps=run) as replay:
            report = retry.summarize([{'scenario': 'synthetic-retry', 'candidate': result}])
        self.assertEqual(replay.call_count, 1)
        self.assertEqual(report['original_repeated_unchanged'], 1)
        self.assertEqual(report['classification_counts'], {'legal_stochastic_retry': 1})
        self.assertEqual(report['cases']['synthetic-retry']['draw_index'], 1)
        self.assertTrue(report['cases']['synthetic-retry']['elvarg_defeated'])
        self.assertEqual(result, original)

    def test_legal_retry_can_also_fail_without_a_third_attempt(self):
        result = fight_trace(failures=2)
        with patch.object(retry, 'run', wraps=run) as replay:
            finding = retry.classify(result)
        self.assertEqual(replay.call_count, 1)
        self.assertEqual((finding['classification'], finding['probe_outcome']),
                         ('legal_stochastic_retry', 'setback'))

    def test_missing_access_receipt_or_new_draw_does_not_probe(self):
        no_return = fight_trace(restore=False)
        no_receipt = fight_trace()
        no_receipt['trace'][1]['receipts'] = []
        no_draw = fight_trace()
        no_draw['trace'][-1]['truth_before']['attempts'] = {}
        with patch.object(retry, 'run') as replay:
            for result in (no_return, no_receipt, no_draw):
                with self.subTest(trace_length=len(result['trace'])):
                    self.assertEqual(retry.classify(result)['classification'], 'unclassified_repeat')
        replay.assert_not_called()

    def test_the_latest_matching_rejection_takes_precedence_over_an_earlier_setback(self):
        result = fight_trace()
        rejected = dict(result['trace'][-1], outcome='blocked',
                        receipts=[{'reason': 'Elvarg encounter unavailable'}])
        result['trace'].insert(-1, rejected)
        result['trace'][-1]['turn'] += 1
        with patch.object(retry, 'run') as replay:
            self.assertEqual(retry.classify(result)['classification'], 'unchanged_invalid_repeat')
            rejected['receipts'][0]['reason'] = 'no further certified mining training'
            self.assertEqual(retry.classify(result)['classification'], 'repeated_fixture_limit')
            rejected['commit_events'] = [{'op': 'inventory-change'}]
            self.assertEqual(retry.classify(result)['classification'], 'repeated_after_commit_race')
        replay.assert_not_called()


class HullTests(unittest.TestCase):
    def test_all_frozen_probes_agree_with_independent_world_and_reference(self):
        bundle = hull.suite()
        self.assertEqual(hashlib.sha256(hull.serialize(bundle).encode()).hexdigest(), hull.SUITE_SHA256)
        results = hull.verify(bundle)
        self.assertEqual(len(results), 10)
        one_patch = results['hull-verified-2']['repair']
        self.assertEqual(one_patch, {'outcome': 'applied', 'debits': {'item:960': 1, 'item:1539': 30},
                                     'hammer_debit': 0})
        self.assertEqual(results['hull-missing-hammer']['repair']['debits'], {})

    def test_unknown_progress_twins_have_same_evidence_and_different_world_costs(self):
        cases = {row['scenario']['id']: row for row in hull.suite()['cases']}
        one = cases['hull-unknown-one-repaired']
        two = cases['hull-unknown-two-repaired']
        self.assertEqual(one['observation'], two['observation'])
        self.assertEqual(one['scenario']['state']['items'], two['scenario']['state']['items'])
        self.assertNotEqual(one['expected_repair']['debits'], two['expected_repair']['debits'])
        for name in ('hull-stale', 'hull-conflict'):
            self.assertNotIn('completed_patches', cases[name]['observation'])
