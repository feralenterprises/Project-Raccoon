# PF-L05 · Independent PF-E02-R1 evaluation

Branch `dev/pathfinder-lab`, based on `f063e348c068ceca7393380bbdbdfbb70ff3d8ac`. Compared PF-E02 `e01947624e43a96003d3d47158ec46a681da062b` with the exact green PF-E02-R1 candidate `d929b8b240188fc76df0287921bd1cfe5dacbef7`. The later engine receipt commit was outside the build. The original cohort, oracle, witnesses, scoring, PF-E02 runner and frozen hull bundle retain their published bytes. See the prior [PF-L05 preparation receipt](https://github.com/feralenterprises/Project-Raccoon/blob/f063e348c068ceca7393380bbdbdfbb70ff3d8ac/research/pathfinder-lab/NEXT-RECEIPT.md).

Added seven lab-owned files under `research/pathfinder-lab` covering the candidate observation and interface bindings, runner, paired comparator, interface receipt audit, three regression tests and reproduction guide. This receipt is the eighth changed path. All engine changes remain on the engine branch.

## Verification

- Built the candidate under `LC_ALL=C` with Corretto Java `11.0.33.1+1-LTS`. Public Java suites passed, including all 14 focused R1 checks. The exact candidate also passed the [hosted Java 11 gate](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47443547638).
- Ran 21 public engine adapter tests, seven interface tests and 40 lab tests under Python 3.12.16. All passed. The restricted G02 corpus was unavailable and outside this run.
- Independently compared fresh plans on all seven public golden inputs against PF-E02. All seven preserved status, readiness, route feasibility status, ordered action IDs and total projected GP, planks and nails.
- Both supplemental runs replayed all ten traces and independent witnesses exactly. The candidate needed a hammer for repair and consumed only the planks and nails the world actually used.

## Matched development results

Both arms replayed all 191 traces and independent witnesses exactly. PF-E02 reproduced its PF-L04 trace byte for byte. All 191 pairs shared the same independent witness and seed. Among 171 feasible unfinished cases, R1 kept all 154 completions, added one and left 16 unfinished.

| Measure | PF-E02 | PF-E02-R1 |
| --- | ---: | ---: |
| Feasible unfinished quests completed | 154/171 (90.1%) | 155/171 (90.6%) |
| False READY / false COMPLETE | 0 / 0 | 0 / 0 |
| World-rule rejections outside commit races | 0 | 0 |
| Fixture-capability rejections | 35 | 34 |
| Original repeat stops | 31 | 30 |
| Repeated fixture limits | 30 | 29 |
| Legal stochastic retries suppressed by the historical guard | 1 | 1 |
| Spend mismatches outside background coverage and commit races | 0 | 0 |
| Observed progress after replanning | 59/100 | 59/99 |
| Observation refreshes | 30 | 30 |
| GP spent on avoidable shield purchases | 1,530 | 1,445 |
| Median / p95 recommendation time | 713 / 1,055 ms | 689 / 1,028 ms |

In `two-repairs-already-done`, PF-E02 bought a shield, then repeated a background quest that the fixture could not execute. R1 used the free shield, spent one plank and 30 nails on the remaining patch, and finished. None of the 154 shared completions incurred a change in physical expenditure for matched realized events. Both arms logged 433 background-spend coverage differences and one commit-time repricing. There were no transport errors or unmapped offers, and all R1 repair forecasts matched the observed patch increments. Timing is wall-clock adapter and JVM time on the shared runner.

Both arms still suppressed the same legal Elvarg retry after restored access in `rng-20261203-012`. One isolated repeat draw per arm confirmed the retry was legal without changing the original score.

## Ten frozen hull probes

| Probe | PF-E02 | PF-E02-R1 |
| --- | --- | --- |
| Verified 0 patches | Complete | Complete with 3 planks / 90 nails |
| Verified 1 patch | Withheld | Complete with 2 planks / 60 nails |
| Verified 2 patches | Withheld | Complete with 1 plank / 30 nails |
| Verified 3 patches | Complete | Complete without repair materials |
| Wrecked restart with 2 patches | Withheld | Repaired with 1 plank / 30 nails, sailed and finished |
| Two unknown twins | Repeated fixture-limited background quest | Both requested hull observation without a repair offer |
| Stale counter | Repeated fixture-limited background quest | Requested hull observation without a repair offer |
| Conflicting counter | Conflict | Conflict, no action offer |
| Missing hammer | Withheld | Repeated fixture-limited background quest; no repair offer or debit |

The missing-hammer witness is indeterminate under the bounded fixture. R1's background quest advice in that case did not advance the goal. The other four incomplete-evidence probes were kept nonrefreshable. Their known world feasibility and withheld recommendations remain separate.

The interface audit checked both per-unit repair declarations and the fixed three-patch sailing debit. All four observed repair receipts were accepted with matching material balances, retained hammer and observed counter advanced to three. All four altered unit counts were rejected, and removing each input counter yielded `NEEDS_EVIDENCE`. Legacy seaworthiness one allowed Ned, legacy zero asked for progress, and contradicting both fields produced `CONFLICT`. An additional plan started with one applied patch and materials for one of the two still needed. R1 proposed acquiring exactly one plank and 30 nails, then debiting two planks and 60 nails at repair.

## Reproduction pins and exclusions

Commands and trace fields are in [PF-L05-R1.md](PF-L05-R1.md). The public cohort SHA-256 is `c7f1e4c03b533eda213ce95d34113cd10600ddeb5ba45fe8dc08a484b3afa466`. The ten-case hull bundle SHA-256 is `4b1bdb7872d7b8e4a3c3c184e310f988036000b74e92a6d48869737d2d0336ae`.

| Input | SHA-256 |
| --- | --- |
| PF-E02 catalog | `8e09edadef10377cb05330f21318cd2024b779e13e3a6eb887e1c687cba7d96d` |
| PF-E02 action model | `2dd3490d884260ae3478f79ce7980083e9993f91912f3e62d21b97aa6e59004c` |
| PF-E02-R1 catalog | `f3f7a1e0e5643b155dc5f67140de7c2be8501ff1b376c13eb4bfd36af2b67091` |
| PF-E02-R1 action model | `d1e43ab340b23c077192f8f61ab0e5efc2678d9a0879e624b2bc330cae1f50f1` |
| PF-E02 development build JAR | `39536f508df84b0c27b959a858e23bc3df47c0160a0565592320a685cf66cbf0` |
| PF-E02-R1 development build JAR | `91b172bff24e1ebbbf52bce90aae934c2a882e8e1850de801c22d60a08a92739` |
| PF-E02 development trace | `29c30bd847b04c83a0ee2693d2256111eb2eb219554098f6dca3a47afddc9566` |
| PF-E02-R1 development trace | `ba136c2cd2a2492b490ac455461d3f23556d8657729751bbf2ae50b91ec16cfe` |
| PF-E02 supplemental trace | `a26720ba212d2efc06fcae9723122ceb53c5f4c4d00be79359b90dff9722ac77` |
| PF-E02-R1 supplemental trace | `34b7c3f1bfbab6af3c5b96e7b968610cd0e9df070fe922ffd3d8bf551d578727` |

The exact R1 change includes the catalog, action model and their generators. The pins document that provenance delta for the coordinator's rights review. This commit publishes only lab-owned code, tests and summaries. Blind holdout, restricted material and native qualification remain outside this evaluation.
