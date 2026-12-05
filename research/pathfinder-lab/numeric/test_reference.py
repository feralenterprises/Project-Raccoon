"""Public synthetic development checks. No engine imports, adapters or expected engine output."""
from collections import Counter
from itertools import product
import unittest

from reference import (
    CAP, GATES, NAMES, REWARDS, THRESHOLDS, Lot, Observation, Status, Stock,
    base_level, enumerate_projection, evaluate,
)


def verified(value):
    return Observation(Status.VERIFIED, value)


def literal_sequences(start, stock):
    """Independent cross-check: expand every sequence, including duplicate end states."""
    def visit(xp, remaining, count):
        yield count, xp
        if xp < CAP:
            for tier in tuple(remaining):
                if remaining[tier] and xp >= GATES[tier]:
                    remaining[tier] -= 1
                    yield from visit(min(CAP, xp + REWARDS[tier]), remaining, count + 1)
                    remaining[tier] += 1
    return tuple(visit(start, dict(enumerate(stock)), 0))


class NumericReferenceTests(unittest.TestCase):
    def test_thresholds(self):
        self.assertEqual(GATES, (0, 2411, 13363, 61512))
        self.assertEqual(THRESHOLDS[-1], 13034431)
        for level, threshold in enumerate(THRESHOLDS, 1):
            self.assertEqual(base_level(threshold), level)
            if level > 1:
                self.assertEqual(base_level(threshold - 1), level - 1)

    def test_mixed_unlock_chain(self):
        result = enumerate_projection(2400, (1, 1, 3, 2), 2500)
        self.assertEqual(result.target_witness, ("normal", "oak"))
        self.assertEqual((result.fewest_burns, result.maximum_xp), (2, 2500))

    def test_locked_stock_does_not_produce_xp(self):
        result = enumerate_projection(13200, (1, 1, 3, 3), 13363)
        self.assertEqual((result.maximum_xp, result.fewest_burns), (13300, None))

    def test_minimum_burns_distinct_from_maximum(self):
        result = enumerate_projection(61512, (1, 1, 1, 1), 61600)
        self.assertEqual(result.fewest_burns, 1)
        self.assertIn(result.target_witness, (("willow",), ("maple",)))
        self.assertEqual(result.maximum_xp, 61837)
        self.assertEqual(Counter(result.maximum_witness), Counter(NAMES))

    def test_cap_and_exact_threshold(self):
        result = enumerate_projection(CAP - 1, (0, 0, 0, 2), CAP)
        self.assertEqual((result.maximum_xp, result.maximum_level, result.fewest_burns), (CAP, 99, 1))
        self.assertEqual(result.maximum_witness, ("maple",))
        self.assertEqual(enumerate_projection(CAP, (1, 1, 0, 0), CAP).target_witness, ())
        self.assertEqual(enumerate_projection(2371, (1, 1, 0, 0), 2411).fewest_burns, 1)

    def test_observed_completion_is_independent(self):
        supplies = (Lot("a", "normal", 1, Stock.CURRENT),)
        projected = evaluate(xp=verified(2371), target=15, base_level_goal=True, lots=supplies)
        self.assertEqual(projected.completion, "NEEDS_EVIDENCE")
        self.assertEqual(projected.current.fewest_burns, 1)
        projected = evaluate(xp=verified(2371), level=verified(14), target=15,
                             base_level_goal=True, lots=supplies)
        self.assertEqual(projected.completion, "INCOMPLETE")
        self.assertEqual(evaluate(level=verified(15), target=15, base_level_goal=True).completion, "COMPLETE")
        self.assertEqual(evaluate(xp=verified(2411), target=2411).completion, "COMPLETE")
        self.assertEqual(evaluate(level=verified(99), target=CAP).completion, "NEEDS_EVIDENCE")
        self.assertEqual(evaluate(xp=verified(CAP), target=99, base_level_goal=True).completion, "NEEDS_EVIDENCE")

    def test_conflicting_and_unverified_evidence(self):
        self.assertEqual(evaluate(xp=verified(0), level=verified(45), target=45,
                                  base_level_goal=True).completion, "CONFLICT")
        for status in (Status.UNKNOWN, Status.STALE):
            self.assertIsNone(evaluate(xp=Observation(status, CAP), target=20).current)
        self.assertEqual(evaluate(xp=verified(CAP + 1), target=40).completion, "CONFLICT")

    def test_coverage_and_stale_bank(self):
        supplies = (Lot("inv", "normal", 1, Stock.CURRENT), Lot("bank", "normal", 1, Stock.HISTORICAL))
        both = evaluate(xp=verified(0), target=80, lots=supplies, complete_coverage=True)
        self.assertEqual((both.reachability, both.current.maximum_xp,
                          both.including_history.maximum_xp), ("CONDITIONAL_STOCK", 40, 80))
        self.assertEqual(evaluate(xp=verified(0), target=120, lots=supplies,
                                  complete_coverage=True).reachability, "UNKNOWN_COVERAGE")
        current_only = evaluate(xp=verified(0), target=80, lots=supplies[:1], complete_coverage=True)
        self.assertEqual((current_only.reachability, current_only.current.maximum_xp), ("KNOWN_SHORTAGE", 40))
        self.assertEqual(evaluate(xp=verified(0), target=40, lots=supplies).reachability, "CONFIRMED_STOCK")
        unknown = evaluate(xp=verified(0), target=40, lots=(Lot("?", "normal", 1, Stock.UNKNOWN),),
                           complete_coverage=True)
        self.assertEqual(unknown.reachability, "UNKNOWN_COVERAGE")

    def test_conservation_overlap_notes_and_tool_are_separate(self):
        lots = (Lot("moving", "normal", 1, Stock.CURRENT), Lot("moving", "normal", 1, Stock.HISTORICAL),
                Lot("note", "normal", 2, Stock.NOTED), Lot("usable", "normal", 1, Stock.CURRENT))
        result = evaluate(xp=verified(0), target=80, lots=lots, complete_coverage=True, tool=verified(0))
        self.assertEqual((result.current.maximum_xp, result.noted, result.tool,
                          result.reachability), (40, (2, 0, 0, 0), "MISSING", "UNKNOWN_COVERAGE"))
        with_tool = evaluate(xp=verified(0), target=80, lots=lots, complete_coverage=True, tool=verified(1))
        self.assertEqual(result.current, with_tool.current)
        self.assertEqual(with_tool.tool, "PRESENT")
        self.assertEqual(evaluate(xp=verified(40), target=40, tool=verified(0)).completion, "COMPLETE")

    def test_no_scene_slot_or_action_requirements(self):
        result = evaluate(xp=verified(600), target=640, lots=(Lot("stock", "normal", 1, Stock.CURRENT),))
        self.assertEqual((result.current.fewest_burns, result.completion), (1, "INCOMPLETE"))

    def test_scope_validation(self):
        for call in (lambda: enumerate_projection(0, (11, 0, 0, 0), 1),
                     lambda: evaluate(xp=verified(0), target=100, base_level_goal=True),
                     lambda: evaluate(xp=verified(0), target=0.1)):
            with self.assertRaises(ValueError):
                call()

    def test_public_grid_against_literal_sequences_and_receipt_replay(self):
        starts = (0, 2371, 2410, 2411, 13273, 13362, 13363, 61377, 61511, 61512, CAP - 1, CAP)
        for start, stock in product(starts, product(range(3), repeat=4)):
            literal = literal_sequences(start, stock)
            maximum = max(xp for _, xp in literal)
            for target in sorted({start, min(CAP, start + 41), min(CAP, maximum + 1), maximum}):
                result = enumerate_projection(start, stock, target)
                fewest = min((n for n, xp in literal if xp >= target), default=None)
                self.assertEqual((result.maximum_xp, result.fewest_burns), (maximum, fewest))
                for witness, expected in ((result.maximum_witness, maximum), (result.target_witness, None)):
                    if witness is None:
                        continue
                    remaining = list(stock)
                    xp = start
                    for log in witness:
                        tier = NAMES.index(log)
                        self.assertGreater(remaining[tier], 0)
                        self.assertGreaterEqual(xp, GATES[tier])
                        remaining[tier] -= 1
                        xp = min(CAP, xp + REWARDS[tier])
                    if expected is not None:
                        self.assertEqual(xp, expected)
                    else:
                        self.assertGreaterEqual(xp, target)
