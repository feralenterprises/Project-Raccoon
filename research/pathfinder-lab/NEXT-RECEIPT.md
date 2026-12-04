# PF-L04 · Independent PF-E02 development comparison

The laboratory compared engine baseline `996d576fcf1c6695ef3059053b512123a2375889` with PF-E02 `e01947624e43a96003d3d47158ec46a681da062b` on the same public synthetic accounts and seeds. The frozen lab oracle and cohort come from `0a4aed85ed6a54a28b1d3a451c6703f356afd038`. The branch is `dev/pathfinder-lab`, with parent `8a3a62658f60140a390caa1f802b3902c00dd093` for this receipt. The [PF-L03 receipt](https://github.com/feralenterprises/Project-Raccoon/blob/67b0e8a4220b2f8d3618f4b8069ea8c46636036b/research/pathfinder-lab/NEXT-RECEIPT.md) remains in history.

The parent adds the candidate transport adapter, runner, comparison, and two public probes. This commit updates `verify_e02.py` to pin the exact green engine SHA, extends `compare_e02.py` with paired case and retry diagnostics, and updates `PF-L04.md` and this receipt. Changes are confined to `research/pathfinder-lab/`. The world, reference player, historical evaluator and baseline runner retain their original bytes.

## Verification

- Independently built and tested exact PF-E02 under `LC_ALL=C` using Corretto `11.0.33.1+1-LTS`. All public Java checks passed, including 10 focused ship and transport checks. The restricted G02 fixture was unavailable. The exact commit also has a successful [hosted Temurin 11 run](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47247913571).
- The candidate and originally reviewed `c446ae454d309b39edd555c785ffc9ab1985166f` have identical runtime source, test source and data. A fresh UTF-8 build of the review pin and a C-locale build of the green pin had 30 byte-identical non-directory JAR entries, excluding ZIP packaging metadata.
- Independently ran the public engine Python suites under Python 3.12.16. All 21 adapter and seven interface tests passed. All 31 laboratory tests passed under `python3 -O`.
- Replayed all 191 development traces and independent witnesses exactly for both engines. The baseline trace matches PF-L03 byte for byte, and every candidate case has the same reference witness as its baseline pair. Both supplemental traces and witnesses also replayed exactly.

## Matched development results

| Measure | Baseline | PF-E02 |
| --- | ---: | ---: |
| Feasible unfinished quests completed | 137/171 (80.1%) | 154/171 (90.1%) |
| Free-to-play completions | 50/74 | 64/74 |
| Member completions | 87/97 | 90/97 |
| Ironman completions | 45/60 | 56/60 |
| Regular account completions | 92/111 | 98/111 |
| False READY offers | 12 | 0 |
| False COMPLETE replies | 0 | 0 |
| Rejected offers outside commit races | 53 | 35 |
| World-rule rejections | 18 | 0 |
| Fixture-capability rejections | 35 | 35 |
| Deadlock observations | 48 | 31 |
| Deadlocks following a fixture-capability rejection of the same offer | 29 | 30 |
| Deterministic spend mismatches outside background coverage and commit races | 0 | 0 |
| Observed progress after a replan trigger | 53/118 | 59/100 |
| Observation refreshes | 29 | 30 |
| GP spent on avoidable shield purchases | 1,615 | 1,530 |
| Recommendation calls | 3,598 | 4,129 |
| End-to-end median / p95 per recommendation | 763 / 1,051 ms | 747 / 1,052 ms |

Both engines finished 137 of the same feasible cases. PF-E02 finished 17 additional cases, and 17 remained unfinished in both. All 137 common completions had matching realized events and identical GP expenditure across engines. The historical evaluator logged 434 baseline and 433 candidate background-spend coverage differences. These concern incompletely modelled background activity. Both engines repriced one action after a commit-time event. Neither run hit a transport error, unmapped action or execution limit. Timing includes adapter and JVM startup on the shared runner, with both evaluations running concurrently.

## Targeted trace findings

| Case | Observed sequence |
| --- | --- |
| `f2p-sawmill-order` | The baseline repeatedly offered sawmill service before ship ownership. PF-E02 bought the ship for 2,000 GP, paid 300 GP and three logs for the offered plank batch, repaired the ship using three planks and 90 nails, and finished. |
| `fight-recovery-repair` | The baseline repeated the fight after a setback and failed the access check. PF-E02 opened the wall before the fight, returned through it after the setback and finished. |
| `fight-recovery-wall` | PF-E02 explicitly returned through the already opened wall and finished after the setback. |
| `e02-already-wrecked-no-wall` | The supplemental probe exercised the repair route from an actual wreck. PF-E02 spent three planks and 90 nails, sailed, opened the wall and finished. Sailing recorded loss of seaworthiness as a state transition separate from the material costs. |
| `e02-only-one-patch-left` | PF-E02 repeatedly offered mining despite the account already holding the materials for the remaining patch. The independent witness completed the quest. An isolated replay of the repair consumed one plank and 30 nails and made the ship seaworthy. The tested interface exposes seaworthiness as a binary fact, which collapses incomplete hull progress. The historical `two-repairs-already-done` case stopped earlier at an uncertified background quest under both engines. |
| `rng-20261203-012` | An Elvarg setback at turn 13 was followed by restored access at turn 14. The player frame matched the earlier frame, so the frozen guard suppressed the fight at turn 15. Replaying only that fight from the logged truth defeated Elvarg on attempt two with no debit. This legal stochastic retry is classified separately and retains the original deadlock score. |

## Reproduction

Run the commands in [PF-L04.md](PF-L04.md). Each run writes a manifest, metrics and per-turn JSONL receipts. The comparator verifies the frozen baseline trace, case order, frozen source hashes and every independent witness. The transport probes run separately from the 191-case denominator.

| Reproduction input | SHA-256 |
| --- | --- |
| Development scenario library | `c7f1e4c03b533eda213ce95d34113cd10600ddeb5ba45fe8dc08a484b3afa466` |
| Baseline catalog | `cc163aae4f0c72c586f4c939958862a17641c0c8acea6bfaaf3455a54573da67` |
| Baseline action model | `6afb846e87c19098993eea51e25f8e0126a9bf01bd6dbc87d06f533704623e1f` |
| Candidate catalog | `8e09edadef10377cb05330f21318cd2024b779e13e3a6eb887e1c687cba7d96d` |
| Candidate action model | `2dd3490d884260ae3478f79ce7980083e9993f91912f3e62d21b97aa6e59004c` |
| Baseline run JAR | `09538e159c442f20d425442bb8afcdd770187a923553d16386000fe01a58ab47` |
| Candidate run JAR | `8ead8a017694346cf30badf426b3f89a64adde8ac264fafcbdfff6d9f8fb62c6` |
| Baseline development trace | `c42d5c39dd059556f0ffb605749557e9f009beed3ec8c1845825d0a969a4ccd4` |
| Candidate development trace | `29c30bd847b04c83a0ee2693d2256111eb2eb219554098f6dca3a47afddc9566` |
| Supplemental scenario library | `f7ad14995df508ccec325f71066187f22792a676e43dc634f8e32597bd86d8a9` |
| Supplemental trace | `04948e15bddac66f62b02ebcd4ef0bfdc629fa1ffb5fff1e7429be988dbb7f29` |

This run covers public development evaluation. The blind holdout and restricted inputs stayed outside this run and the published commit. DS1 qualification and integration remain gated.

For coordinator review, the engineering gap is representing remaining repair materials on a partially repaired hull. The lab gap is distinguishing an observed combat setback and restored access from an unchanged invalid recommendation in future versioned evaluations. The frozen baseline scoring remains available for like-for-like comparison.
