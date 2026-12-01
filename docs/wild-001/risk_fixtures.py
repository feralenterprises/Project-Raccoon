#!/usr/bin/env python3
"""WILD-001 independent risk fixtures.

Brute force, deliberately not the Java formula: for every combination of true unit prices (a grid over each price
range) and both unverified stack semantics (stack units may / may not fill a kept slot), simulate the keep rule —
keep the k most valuable eligible units, lose the rest — and report the true minimum and maximum loss per scenario.
The Java engine must return exactly these values for point prices and a range containing them otherwise.
Run: python3 docs/wild-001/risk_fixtures.py
"""
import itertools

SCENARIOS = [("KILLED_BY_BOSS", 3), ("PKED_NO_PRAYER", 3), ("PKED", 4), ("PKED_SKULLED_PROTECT", 1), ("PKED_SKULLED", 0)]

def loss(items, prices, k, stacks_keepable):
    units = []
    for (name, qty, lo, hi), p in zip(items, prices):
        if qty == 1 or stacks_keepable:
            units += [p] * qty
    total = sum(qty * p for (name, qty, lo, hi), p in zip(items, prices))
    return total - sum(sorted(units, reverse=True)[:k])

def truth(items, k, steps=5):
    grids = [[lo + (hi - lo) * i // (steps - 1) for i in range(steps)] if hi > lo else [lo] for (_, _, lo, hi) in items]
    out = [loss(items, prices, k, s) for prices in itertools.product(*grids) for s in (True, False)]
    return min(out), max(out)

FIXTURES = {
    # point prices; five single items and two stacks that are never among the most valuable units
    "F1": [("Five", 1, 5_000_000, 5_000_000), ("Twelve", 1, 1_200_000, 1_200_000), ("Eight", 1, 800_000, 800_000),
           ("Three", 1, 300_000, 300_000), ("Ninety", 1, 90_000, 90_000), ("Arrows", 500, 120, 120), ("Food", 20, 2_000, 2_000)],
    # a stack worth more per unit than the single item: whether its units are kept is unverified, so the loss is a range
    "F2": [("Single", 1, 100_000, 100_000), ("Bolts", 10, 200_000, 200_000)],
    # price ranges: the true loss depends on which item the game values higher
    "F3": [("A", 1, 900_000, 1_100_000), ("B", 1, 1_000_000, 1_000_000), ("C", 1, 50_000, 60_000), ("D", 1, 400_000, 500_000)],
}

if __name__ == "__main__":
    for name, items in FIXTURES.items():
        print(name, "total", sum(q * lo for _, q, lo, _ in items), "..", sum(q * hi for _, q, _, hi in items))
        for sc, k in SCENARIOS:
            print("  %-22s k=%d  min=%d  max=%d" % ((sc, k) + truth(items, k)))
