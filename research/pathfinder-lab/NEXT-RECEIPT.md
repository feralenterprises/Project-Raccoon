# PF-L07-PREP · Independent numeric lab preparation

**Preparation complete. Hold for a dispatched, frozen PF-E03 candidate and compatible adapter.**

Lab branch `dev/pathfinder-lab`, base `70346d1b9bfdeb1c6bd51081fe5d2cfbaad4560f`. The [numeric gate and reference instructions](numeric/README.md) pin proposal `d9998dece8be4b9e5c3f6188483e7bce6a37f108` and binding planning-only decision `407d9661929b0d031200106963b932c8d6bbceb4`. The receipt commit freezes the evaluator, public synthetic tests and acceptance criteria together.

## Verification actually run

- Python 3.12.16, C locale. The new suite passed 12 tests, including 3,291 target comparisons across 972 start/stock pairs against literal sequence enumeration and replay of the reference witnesses.
- The unchanged DS1 lab suite passed 40 tests.
- The bounded oracle reports fewest burns and maximum reachable XP independently. Tests cover exact and adjacent level thresholds, cap clipping, mixed gated stock, observed versus projected completion, missing/stale/conflicting observations, known versus unknown coverage, isolated historical estimates, noted stock, reusable tool state, conservation and duplicate transfer evidence. The planning request needs no scene or slot prerequisite.

Only this receipt and `numeric/{README.md,reference.py,test_reference.py}` changed. No engine, engine goldens, DS1 oracle/scoring/gate, restricted input or native changes. No engine was evaluated in this pass. The ten-usable-log bound is a laboratory limit. Next pass needs an exact dispatched candidate, compatible lab adapter and explicit observed-to-model and precedence mapping before comparison. PF-L06 remains blocked/indeterminate pending the independent custodian handoff. The [prior PF-L06 receipt](https://github.com/feralenterprises/Project-Raccoon/blob/70346d1b9bfdeb1c6bd51081fe5d2cfbaad4560f/research/pathfinder-lab/NEXT-RECEIPT.md) remains in history.
