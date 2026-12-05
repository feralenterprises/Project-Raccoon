from collections import Counter
from hashlib import sha256
from itertools import product
import json
import unittest

from oracle import Fact, combine, evaluate, locked_stock
from reference import CAP, GATES, NAMES, REWARDS, THRESHOLDS, base_level
from vectors import HOST, RESTORE, TIME, bundle, capture, contents, large, semantic, valid, wire


def objectives(value):
    return (value.maximum_xp, value.fewest_burns) if value is not None else None


class TimedBankTests(unittest.TestCase):
    def test_bounded_semantic_expectations(self):
        for name, arguments, expected in semantic():
            with self.subTest(name=name):
                result = evaluate(**arguments)
                actual = (result.completion, result.reachability, result.stock.tool,
                          objectives(result.current), objectives(result.conditional))
                self.assertEqual(actual, expected)
                for projection, stock in ((result.current, result.stock.current),
                                          (result.conditional, result.stock.conditional)):
                    if projection is None:
                        continue
                    self.replay(projection.maximum_witness, result.baseline_xp, stock, projection.maximum_xp)
                    self.assertEqual(projection.maximum_level, base_level(projection.maximum_xp))
                    if projection.target_witness is not None:
                        self.assertEqual(len(projection.target_witness), projection.fewest_burns)
                        target = arguments['target']
                        threshold = THRESHOLDS[target - 1] if arguments.get('level_goal') else target
                        self.assertGreaterEqual(self.replay(projection.target_witness, result.baseline_xp, stock), threshold)

    def replay(self, witness, xp, stock, exact=None):
        remaining = list(stock)
        for log in witness:
            index = NAMES.index(log)
            self.assertLess(xp, CAP)
            self.assertGreaterEqual(xp, GATES[index])
            self.assertGreater(remaining[index], 0)
            remaining[index] -= 1
            xp = min(CAP, xp + REWARDS[index])
        self.assertEqual(remaining[-1], stock[-1])
        if exact is not None:
            self.assertEqual(xp, exact)
        return xp

    def test_81_form_and_overlap_combinations(self):
        for inv_open, inv_notes, old_open, old_notes in product(range(3), repeat=4):
            with self.subTest(stock=(inv_open, inv_notes, old_open, old_notes)):
                inventory = contents(inv_open, tool=1, notes=(inv_notes, 0, 0, 0, 0))
                bank = capture(contents(old_open, notes=(old_notes, 0, 0, 0, 0)))
                result = evaluate(80, xp=valid(0), inventory=inventory, bank=bank)
                same_base = bool((inv_open + inv_notes) * (old_open + old_notes))
                overlap_ambiguous = same_base and inv_notes + old_notes > 0
                accepted_old = 0 if overlap_ambiguous else old_open
                possible = sorted((inv_open, accepted_old))[-1]
                self.assertEqual(result.stock.conditional[0], possible)
                self.assertEqual(result.stock.excluded_history[0], overlap_ambiguous)
                self.assertEqual(result.stock.current_noted[0], inv_notes)
                self.assertEqual(result.stock.historical_noted[0], 0 if overlap_ambiguous else old_notes)
                self.assertEqual(objectives(result.current), (40 * inv_open, 2 if inv_open == 2 else None))
                self.assertEqual(objectives(result.conditional), (40 * possible, 2 if possible == 2 else None))

    def test_large_normal_log_arithmetic(self):
        for name, inventory, bank, target, expected in large():
            with self.subTest(name=name):
                stock = combine(inventory, bank)
                current, historical = stock.current[0], stock.conditional[0]
                needed = (target + 39) // 40
                total = (current * 40, historical * 40,
                         needed if current >= needed else None, needed if historical >= needed else None)
                self.assertEqual(total, expected)

    def test_provenance_and_missing_empty_coverage(self):
        missing = combine(None, None)
        self.assertEqual((missing.inventory_coverage, missing.bank_coverage, missing.capture),
                         ('UNKNOWN', 'UNKNOWN', None))
        for origin in (HOST, RESTORE):
            result = combine(contents(), capture(contents(complete=False), origin=origin))
            self.assertEqual(result.capture, (TIME, origin))
            self.assertEqual(result.inventory_coverage, 'COMPLETE')
            self.assertEqual(result.bank_coverage, 'PARTIAL')

    def test_historical_notes_and_tool_do_not_become_owned_current_resources(self):
        inventory = contents(1, notes=(2, 0, 0, 0, 0))
        bank = capture(contents(3, tool=1, notes=(1, 4, 0, 0, 0)))
        stock = combine(inventory, bank)
        self.assertEqual(stock.current_noted, (2, 0, 0, 0, 0))
        self.assertEqual(stock.historical_noted, (0, 4, 0, 0, 0))
        self.assertEqual((stock.current[-1], stock.conditional[-1], stock.tool), (0, 1, 'HISTORICAL_ONLY'))

    def test_cap_surplus_and_locked_stock_are_distinct(self):
        cap = evaluate(CAP, xp=valid(CAP - 1), inventory=contents(tool=1), bank=capture(contents(maple=2)))
        self.assertEqual(cap.conditional.maximum_witness, ('maple',))
        self.assertEqual(locked_stock(cap.stock.conditional[:-1], cap.conditional), (0, 0, 0, 0))
        gated = evaluate(80, xp=valid(0), inventory=contents(tool=1), bank=capture(contents(oak=2)))
        self.assertEqual(locked_stock(gated.stock.conditional[:-1], gated.conditional), (0, 2, 0, 0))

    def test_wire_design_inventory_and_isolation_shapes(self):
        rows = wire()
        self.assertEqual((len(semantic()), len(large()), len(rows)), (29, 4, 31))
        self.assertEqual(Counter(result for _, result, _ in rows),
                         {'ADMIT': 5, 'REFUSE': 24, 'REVIEW': 1, 'HOST_ONLY': 1})
        names = [name for name, _, _ in rows] + [name for name, *_ in semantic()] + [name for name, *_ in large()]
        self.assertEqual(len(names), len(set(names)))
        admitted = [body for _, category, body in rows if category == 'ADMIT']
        self.assertTrue(all(x['schema'] == 'pathfinder.numeric/2'
                            and x['account']['schema'] == 'pathfinder.engine.account/3' for x in admitted))
        self.assertTrue(all('capturedRevision' not in x['account']['containers'].get('bank', {}) for x in admitted))

    def test_bundle_fingerprint(self):
        body = json.dumps(bundle(), sort_keys=True, indent=2) + '\n'
        self.assertEqual(sha256(body.encode()).hexdigest(), '3bc7475b917a2497ccd700d5a50bb8925ecfd47f86c94aa1ad33050469041535')
