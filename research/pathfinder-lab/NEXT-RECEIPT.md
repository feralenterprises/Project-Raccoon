# PF-L02 · Pathfinder laboratory receipt

- Branch `dev/pathfinder-lab`. Base `4bad89ddd70b7cb8de7a7e4b174505732c603521`. Recovered import `ee3be372b84815cf6cd3a5751470a2f83e88b659`. Tested lab implementation `0a4aed85ed6a54a28b1d3a451c6703f356afd038`.
- Changed paths are under `research/pathfinder-lab`. The original 185 development cases retain their exact digest. The 191-case expansion adds Witch’s House, Mudfoot’s Big Adventure, fixture-backed background GP receipts, and the versioned interface adapter.

## Expanded paired development run

The same 191 initial accounts and seeds ran against all three revisions. The independent player demonstrated feasibility for 171 unfinished accounts. The remaining cases were 5 with bounded blockers, 13 indeterminate, 1 already complete, and 1 withdrawn.

| Metric | ENGINE-003 | PF-01 | PF-01d public import |
| --- | ---: | ---: | ---: |
| Feasible unfinished accounts completed | 129/171 | 137/171 | 137/171 |
| Verified captain-matrix completions | 0 | 8 | 8 |
| Supported Witch’s House completions | 75 | 75 | 75 |
| Supported Mudfoot completions | 0 | 0 | 0 |
| Unmapped stops | 0 | 0 | 0 |
| Background spending coverage differences | 434 | 434 | 434 |
| Fixture-backed background GP discrepancies | 0 | 0 | 0 |
| Background reward comparison differences | 0 | 0 | 0 |
| False READY offers | 12 | 12 | 12 |
| Deadlocks | 48 | 48 | 48 |
| False COMPLETE | 0 | 0 | 0 |
| Transport errors | 0 | 0 | 0 |
| Planner round-trip median / p95, ms | 955 / 1427 | 948 / 1435 | 933 / 1535 |

PF-01d and PF-01 both finished 137 feasible cases. PF-01d alone finished 0, PF-01 alone finished 0, and neither finished 34.

### Public reproduction cases

- `f2p-sawmill-order`. Turn 8 still offers the plank conversion before ship ownership. The world refuses the transaction, leaves coin and plank balances unchanged, and detects a repeat on turn 9. [OSRS Wiki — Sawmill operator](https://oldschool.runescape.wiki/w/Sawmill_operator).
- `fight-recovery-repair`. Turn 1 loses the fight and consumes food. Turn 2 repeats Elvarg without repaired transport or an open wall. Turn 3 detects the deadlock. The matched `fight-recovery-wall` case completes. [OSRS Wiki — Dragon Slayer I quick guide](https://oldschool.runescape.wiki/w/Dragon_Slayer_I/Quick_guide).
- `captain-hidden-f2p-iron-briefed`. PF-01 and PF-01d finish after correctly progressing through the map and ship prerequisites before directly observing captain. ENGINE-003 stops at the captain evidence gap.

The Mudfoot receipt and its turn-in are covered by the independent tests. No arm completed Mudfoot during the closed-loop comparison. Background spending comparisons include synthetic fixture-specific purchases. A coverage difference means the lab does not have a complete receipt for the corresponding planner spend vector. Treat it as a model coverage result. Completion measures the supported world and this cohort. Combat preparation and encounter outcomes remain synthetic. Round trips include JVM startup and IPC under concurrent load. They do not isolate engine computation.

## Exact evaluation pins and checks

| Arm | Engine source | Transport |
| --- | --- | --- |
| ENGINE-003 | `c166175b6de41bffe1b4a25d9e009daa402d9e52` | plan/2 |
| PF-01 | `8517ff0b1a3a4f6db839954ba2758ce35a89461c` | plan/2 |
| PF-01d | [`996d576fcf1c6695ef3059053b512123a2375889`](https://github.com/feralenterprises/Project-Raccoon/commit/996d576fcf1c6695ef3059053b512123a2375889) | pathfinder.interface/1 |

- [Engine import lineage](https://github.com/feralenterprises/Project-Raccoon/blob/996d576fcf1c6695ef3059053b512123a2375889/research/pathfinder-engine/engine/IMPORT.md) maps original PF-01d `91b2dcc7f0a595be50356158625472aaf2729ae6` to public import `66073b0455d5e8ac19c90ecf1591369ff09325b0`. The tested public descendant adds the engine provenance record and public guard behavior.
- Expanded cohort SHA-256 `c7f1e4c03b533eda213ce95d34113cd10600ddeb5ba45fe8dc08a484b3afa466`. Shared catalog `cc163aae4f0c72c586f4c939958862a17641c0c8acea6bfaaf3455a54573da67`. PF-01d action model `6afb846e87c19098993eea51e25f8e0126a9bf01bd6dbc87d06f533704623e1f`.
- Executable SHA-256 pins in arm order are `8b85bd72e44fbc1c63996990a78526ce30731e84f007ead61bedb267857f38da`, `0e9b4ff4ef226ab88fedcf71e85497470c3773106d48bb9c9cbd7faeb80babc8`, and `7b60a9431b4f9959e775cdb66ce1f7b46c8c3c2bb2a4bcd1ccd96884603a279c`. The public PF-01d executable was built from blob-verified GitHub source on Corretto 11.0.33.1. Adapter SHA-256 pins are `abbe480b0b1c501f23534b36744d65b219900a1001a81c5b90a9d56dbbb46597` for plan/2 and `20ddd6281d08d9a01eaeddaa3d024bd77267cec2b3749d80de37b6bd8c364dd1` for interface/1.
- All 26 independent Python tests passed. Java 11 engine suites passed 55 core, 9 structural, 17 planner, 42 ledger, 12 PF-01, 21 PF-01d interface and 20 route checks. The two guard checks passed using the recovered frozen private inputs, including all 98 start rows. Python transport suites passed 21 plan/2 and 7 interface tests. Twelve independently selected frames agreed across both public PF-01d entry points.
- All 573 development case traces and their independent feasibility witnesses replayed exactly. The closed loop uses the world’s observed facts. It uses the public interface as advice transport and does not substitute the engine’s ledger for its own truth. See [reproduction commands](README.md).

## Publication and remaining dependencies

The repository contains project-authored lab code, tests, synthetic development cases and aggregate receipts. [Import provenance](PROVENANCE.md) records excluded restricted sources and raw evaluator outputs. No blind cases, seeds, per-case holdout outcomes, private accounts or compiled engines are included. The independent blind holdout was not opened for this development pass.

The two remaining reproduced defects belong to PF-E02. Requalify the next pinned engine revision against this unchanged development suite once the ship purchase ordering and post-fight access changes are available.
