# Project Raccoon — Independent Pathfinder Laboratory

**PF-01 fixed the targeted captain-stage stall.** ENGINE-003 completed 53 of 167 independently feasible development cases (31.7%). PF-01 completed 61 (36.5%). All eight additional successes came from the captain-stage matrix. Both versions completed 8 of 14 independently feasible holdout cases. The gain is established for the withheld-captain scenario. The broader run and holdout show no other completion improvement.

## Paired results

| Cohort | Total cases | Independently feasible, unfinished | ENGINE-003 completions | PF-01 completions |
| --- | ---: | ---: | ---: | ---: |
| Deterministic regression | 37 | 33 | 14 | 22 |
| Seeded randomized | 48 | 34 | 22 | 22 |
| Legacy SIM-005 profile identities, new world | 100 | 100 | 17 | 17 |
| Development total | 185 | 167 | 53 | 61 |
| Captain stage withheld, included above | 8 | 8 | 0 | 8 |
| Separate holdout | 24 | 14 | 8 | 8 |

In development, both engines completed 53 pairs, only PF-01 completed eight, and neither completed 106 independently feasible pairs. Five cases had independently proved blockers in this finite world. Eleven were indeterminate, one began complete, and one withdrew. The holdout contained four proved blockers, five indeterminate accounts and one already complete. All cohort results use identical initial accounts, world rules, observation schedules, confirmation policy and per-attempt seeds within each pair. A successful reference trajectory is the feasibility witness.

| Development metric | ENGINE-003 | PF-01 |
| --- | ---: | ---: |
| Planner calls | 2,091 | 2,147 |
| READY offers | 865 | 905 |
| Immediate offers while full route was unresolved | 44 | 36 |
| False READY offers rejected by the world | 12 | 12 |
| Other blocked attempts | 32 | 32 |
| Blocked attempts attributable to fixture capability | 26 | 26 |
| Deadlocks confirmed by unchanged repeated advice | 40 | 40 |
| False COMPLETE or successful finish with wrong quest rewards | 0 | 0 |
| Unmapped action stops | 78 | 78 |
| Recorded fight setbacks | 17 | 17 |
| Evidence refreshes | 29 | 29 |
| Recovery episodes with subsequent applied progress | 44 | 52 |
| Median / p95 planner round trip | 824 / 1,360 ms | 806 / 1,338 ms |

Inputs were both original JARs with intact archive manifests, Git objects and equal catalog bytes. The timing is a one-shot Java CLI measurement including JVM startup and IPC, on the same Corretto 11.0.33.1 runtime under concurrent workloads. It does not resolve an in-process performance difference. The holdout rounded median/p95 was 923/1,278 ms for ENGINE-003 and 907/1,247 ms for PF-01.

## Independently reproduced

1. **PF-01 clears the captain evidence stall.** The eight crossed cases cover F2P and members, regular and Ironman, and fresh and already briefed quest state. The observation channel withholds captain until all three map pieces and the repaired ship can be observed. ENGINE-003 offers locally eligible steps, then asks for the captain stage before the player can reach that observation. PF-01 proceeds through the earlier prerequisites. The world independently applies each action and confirms the final quest reward. See `captain-hidden-f2p-iron-briefed`, ENGINE-003 turn 2 and PF-01 turn 9. The two shipped 98-case replay row lists also match exactly. Those are archived start-readiness receipts and were compared as files.
2. **F2P sawmill ordering still blocks a valid route.** Each engine offered the plank service as READY in 12 development cases and two holdout cases while the ship was still unowned. The F2P exception requires prior purchase. In `f2p-sawmill-order` turn 8, the world rejected the offer with no debit. The same unchanged offer recurred on turn 9. The independently successful sequence buys the ship first, obtains planks and then repairs it. This requires the planner action contract to distinguish purchase from repair. [OSRS Wiki — Sawmill operator](https://oldschool.runescape.wiki/w/Sawmill_operator).
3. **Recovery depends on the Crandor shortcut.** In `fight-recovery-repair` the first failed attempt consumed four food and returned the player to the mainland. Both engines re-offered Elvarg without another seaworthy ship or a shortcut. Six such recommendations were rejected per engine in development and three per engine on holdout. In `fight-recovery-wall` both used a legitimate second attempt with the shortcut available, then turned in the verified kill. The planner frame has a historical sailing milestone but has no dedicated post-crash transport or repair checkpoint. [OSRS Wiki — Dragon Slayer I quick guide](https://oldschool.runescape.wiki/w/Dragon_Slayer_I/Quick_guide).
4. **Evidence controls passed the targeted checks.** A refreshable stale or incomplete inventory was re-observed. Contradictory stage evidence triggered CONFLICT before refresh. Persistently unknown evidence stayed unresolved. An account that began complete received COMPLETE without a new quest action. In `take-supplies-away`, both engines replanned from lost nails to a legitimate smithing route and finished.
5. **Cash and material accounting exposed a model boundary.** Three GE planks were quoted at 615 GP and bought for 720 GP after a scripted commit-time price change. The next observation reported the actual balance. Each engine had 283 deterministic spend discrepancies, all in background quest macros where the fixture certificate covered off-screen supplies. The independently modeled DS1 action debits showed no other applied discrepancy. Invalid actions and insufficient supplies awarded nothing. The 53 shared, independently feasible finishers spent exactly the same total GP under both engines. Against the scripted reference, each of those engine arms spent 19,685 GP more across 29 paired finishers. That comparison includes alternate route choices. The narrower directly replaceable expense, a GE shield purchase when Duke was already available, totaled 1,955 GP for ENGINE-003 and 1,615 GP for PF-01 across the development run.

## Limits and integration

The new-world SIM-005 profile cohort reuses account identifiers, mode, membership, seed and historical starting GP/QP. It does not replay the old behavioral policy. The archived SIM-006 treatment finished 70 of 100 macro accounts with ENGINE-002 and changed zero selected actions. That rate and the new-world 17 of 100 answer different questions. In the new-world cohort, 75 of 100 cases stopped on an unmapped background quest. Across development, 76 cases reached an unmapped Witch's House recommendation and two reached Mudfoot's Big Adventure. Those are world-coverage limits. They remain in the feasible denominator because independent reference routes demonstrate completion. See the [PF-PREP baseline inventory](../pathfinder-engine/BASELINE.md).

The simulator validates covered OSRS gates and quantities. It uses synthetic combat outcomes, a bounded funding and training model, and external certificates for prerequisite quests. It does not establish live quest-varp semantics, combat probabilities, total account progression time or field performance. The captain result depends on the specified observation schedule. Physics, full bank/container attribution, equipment changes and complete quest coverage remain outside this handback.

Use the archived world cases as independent regressions for the captain inference, ship purchase before F2P plank conversion, and transport recovery after a failed fight. For a broader effectiveness claim, first add independently sourced Witch's House and Mudfoot quest receipts and repeat the frozen cohort. Keep current-world access and actual price observations in the adapter.

| Input | Exact revision or digest |
| --- | --- |
| ENGINE-003 | `c166175b6de41bffe1b4a25d9e009daa402d9e52` |
| PF-01 | `8517ff0b1a3a4f6db839954ba2758ce35a89461c` |
| Shared catalog | `cc163aae4f0c72c586f4c939958862a17641c0c8acea6bfaaf3455a54573da67` |
| Development cohort | `21b828976e8c189e2ca364f88683122aecf431974735640950597603e1fbfc37` |

**Verification.** All 16 independent tests and seven recovered PF-PREP laboratory tests passed. Both pinned engine source suites and both 21-test strict transport suites passed on Corretto 11. A fresh invocation of the archived-binary runner reproduced four selected case traces exactly for each arm. All 418 full case traces and feasibility witnesses replayed exactly from archived advice. The binaries, engine source and private reference model remain external inputs. The package stays outside the RuneLite plugin.
