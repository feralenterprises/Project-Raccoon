import json
import unittest

import e02_compat
from evaluate import identity
from hull_probes_v1 import suite
import r1_compat as r1
from r1_receipts import observed_repair
from scenarios import load_state
from verify_r1 import probe_cases
from world import Action, HAMMER


class R1BindingTests(unittest.TestCase):
    def setUp(self):
        self.cases = {case['id']: case for case in probe_cases(suite())}

    def frame(self, name):
        case = self.cases[name]
        return r1.observation(load_state(case), case, 1, case['masks'])

    def test_unknown_twins_are_identical_except_for_the_account_fence(self):
        first = self.frame('hull-unknown-one-repaired')
        second = self.frame('hull-unknown-two-repaired')
        self.assertNotIn(r1.PATCHES, first['facts'])
        self.assertEqual(identity(first), identity(dict(second, account=first['account'])))
        self.assertNotIn(r1.PATCHES, self.frame('hull-stale')['facts'])
        self.assertEqual(self.frame('hull-conflict')['facts'][r1.PATCHES], {'status': 'CONFLICT'})

    def test_crash_books_observed_patch_state_without_changing_material_debits(self):
        state = load_state(self.cases['hull-wrecked-partial-restart'])
        repaired, _, material, _ = r1.run(state, [Action('wreck-repair')])
        self.assertEqual(material, {'item:960': 1, 'item:1539': 30})
        self.assertEqual(repaired.items[HAMMER], 1)
        old = e02_compat.run(repaired, [Action('e02-sail')])
        new = r1.run(repaired, [Action('e02-sail')])
        self.assertEqual(old[:2], new[:2])
        self.assertEqual(old[2], {r1.SEAWORTHY: 1})
        self.assertEqual(new[2], {r1.PATCHES: 3})
        self.assertEqual(new[0].repairs, 0)
        self.assertEqual(r1.run(state, [Action('e02-sail')])[2], {})

    def test_report_units_and_balances_come_from_world_even_if_plan_is_wrong(self):
        case = self.cases['hull-verified-2']
        before = load_state(case)
        _, _, debits, receipts = r1.run(before, [Action('initial-repair')])
        turn = {'request': self.frame(case['id']), 'truth_before': case['state'],
                'truth_delta': {'repairs': [2, 3], 'items': receipts[0]['changes']['items']},
                'debits': debits, 'reply': {'steps': [{'id': 'ds1:ship',
                                                       'spendIfSelected': {'item:960': 3}}]}}
        receipt = observed_repair(json.loads(json.dumps(turn)))
        self.assertEqual(receipt['units'], 1)
        self.assertEqual(receipt['consumed'], {'item:960': 1, 'item:1539': 30})
        self.assertNotIn('item:2347', receipt['consumed'])
        self.assertEqual(receipt['observedAfter'][r1.PATCHES], 3)
