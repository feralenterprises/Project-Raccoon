# PF-L07-PREP · Public numeric lab gate

This preparation freezes independent Firemaking development checks before any engine candidate is evaluated. The oracle accepts normalized lab observations and synthetic logical stock lots. It neither loads an engine nor reads engine goldens, a game account, or a blind dataset.

## Source pins

- [PF-E03 design revision R1](https://github.com/feralenterprises/Project-Raccoon/blob/d9998dece8be4b9e5c3f6188483e7bce6a37f108/research/pathfinder-engine/engine/contract/numeric/PROPOSAL.md) supplies the question under test. The [binding planning-only coordinator decision](https://github.com/feralenterprises/Project-Raccoon/blob/407d9661929b0d031200106963b932c8d6bbceb4/engineering/QUEUE.md) controls wherever the earlier design discusses immediate action legality.
- [PF-K03 cleared Firemaking facts](https://github.com/feralenterprises/Project-Raccoon/tree/449426b315dfdcb9c66935e7992a12bf811f8339/research/pathfinder-knowledge) supplies normal/oak/willow/maple prerequisites and nominal rewards, with RuneLite and Quest Helper attribution by reference. The stock bounds, cases, evaluator and invariants are lab-authored.
- [PF-K06 evidence](https://github.com/feralenterprises/Project-Raccoon/blob/eb2f9357057b8c5b98135dd120865c93e2ed1e27/research/pathfinder-knowledge/numeric-evidence/v0.1.0/EVIDENCE.md) and [RuneLite Experience](https://github.com/runelite/runelite/blob/8397ec7131ec029bef30ab8ae835b3eb3ebffd9a/runelite-api/src/main/java/net/runelite/api/Experience.java) (BSD-2-Clause, RuneLite contributors) support the client constants and level threshold curve. The independent lab calculates thresholds from the curve at fixed decimal precision and checks fixed boundaries. No third-party source files or held catalog assets are included.

## Frozen acceptance checks for a later dispatched candidate

| Dimension | Public acceptance criterion |
| --- | --- |
| Completion | Whole-XP goals require the verified XP fact. Base-level goals require the verified base-level fact. Contradictory verified XP/level cannot produce COMPLETE. A forecast reaching a threshold or cap cannot complete an unobserved goal. Missing/stale evidence cannot prove completion. |
| Units and gates | Compare whole-client-XP planning summaries with whole-XP nominal rewards under the declared synthetic model cap. Validate both sides of the exact tier thresholds and the observed base-level versus projected level boundary. Preserve cap saturation, ignore boosts for unlocks and refuse out-of-scope goal units. The model makes no claim about server rounding or exact internal XP. |
| Objective | Across legal small-stock routes report the fewest burns to the projected target and the maximum reachable XP and base level independently. Full completion and exact action-count comparisons require a captured usable baseline. Any candidate tie route is acceptable for this oracle if its independently replayed quantities achieve the same objective. |
| Evidence | Current unnoted stock supplies a confirmed potential. Historical stock may add a separately labelled conditional projection. Incomplete, stale or ambiguous coverage cannot establish an exhaustive shortage. Noted units remain visible as owned and do not contribute to immediately usable stock. Retain progress independently of reachability labels. |
| Conservation | Replay all projected burns against the relevant logical lots. Each consumes one eligible log. No duplicate use across captures, no counterfactual credit above the cap and no tinderbox debit. Overlapping fixture lot IDs stand for disputed quantities and remain unresolved. A missing, unknown or conflicting reusable tool must be visible as a separate prerequisite. |
| Planning-only shape | No scene confirmation, bank-access witness, slot count, withdrawal order, per-burn READY, action receipt, movement or tick input is needed to compute planning potential or observed progress. |

Coverage labels in the oracle are lab vocabulary. The transport mapping and any terminal precedence combination must be documented independently at the next dispatch. The oracle deliberately has a ten-usable-log bound and rejects broad or malformed cases rather than scoring an unsupported input. Its input represents isolated evidence classes at a normalized account-observation boundary. It does not certify native evidence assembly, transfer fencing or item legality.

## Reference and reproduction

Layered reachability visits every reachable vector of consumed logs. Starting XP and a debit vector determine the same capped projected XP, so equivalent vectors share their future choices. The earliest target layer establishes the minimum burn count. Traversing all layers establishes maximum XP. The self-tests independently visit literal legal sequences with duplicates, compare both objectives and replay witnesses for conservation.

```sh
LC_ALL=C python3 -B -m unittest discover -s research/pathfinder-lab/numeric -v
LC_ALL=C python3 -B -O -m unittest discover -s research/pathfinder-lab
```

The public grid covers 972 start/stock pairs and 3,291 target comparisons. Existing DS1 tests are run only to confirm the untouched lab suite. No numeric candidate, restricted holdout or qualification decision is part of preparation.
