# Wave 02 permanent finding registry

Windows playtest [a58a996](https://github.com/feralenterprises/Project-Raccoon/commit/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc) · Pathfinder development [1ba7c7b](https://github.com/feralenterprises/Project-Raccoon/commit/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02) · Wave 01 [7438b7b](https://github.com/feralenterprises/Project-Raccoon/commit/7438b7b2b52045cb6bdd2503293faeecb45c981d)

The [PERF-F001–F021 registry](../discovery-wave-01/FINDING-REGISTRY.md) is preserved. F022–F030 add five verified, one source confirmed, one suspected and two not reproduced findings. Severity is two high, four medium and three low.

## Supplements to existing findings

| Finding | Additional evidence |
| --- | --- |
| PERF-F003 | Separated planner and map-construction costs on both SHAs. Candidate moves later rebuilds to its worker but the first synchronous constructor took 538 ms while the worker was parked. F024 covers a distinct queue issue. |
| PERF-F004 | Large synthetic Zulrah hybrid Balanced needed 9.35–10.02 s and allocated about 2.27–2.33 GiB in two ordinary runs. The 32-request supersession trial ran only the first and latest solves, with 1.03 s latest latency and zero earlier callbacks. The fixture returned NOT_READY. |
| PERF-F005 | Base observation copying remains separate from F023, the repeated normalized map materialization within planning. Both paths have compatible but separate reuse opportunities. |
| PERF-F018 | Confirmed board evaluation and ledger observation are separate; F025 measures archive traversal in the ledger. Populated native Objectives UI costs remain unmeasured. |

PERF-F016 remains a negative result. The mounted PLAY advisor leaves the dormant sweep off.

## PERF-F022 — Coin-only stock changes force a full gear calculation

**High · VERIFIED · `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`**

**Reproduction and impact**

At 800 item types, CombatScaling changes coin quantity after a warm hit. Zulrah Balanced hybrid recomputes in 1,869 ms and allocates 695 MiB. Verdict, gear and inventory compare equal for this fixture.

**Cause and affected engine**

The prepared generation and selection memo depend on broad stock evidence. The real advisor key includes the full bank map. Distinct freshness authority and reusable solver work are invalidated together.

**Candidate, dependencies and acceptance**

Use stage-level equivalence for identical eligible physical candidates and evaluated assumptions. Recheck fresh supplies, readiness and bank authority. Cash-dependent methods may differ. Accept a stage hit with identical outputs and no stale or unauthorized bank layout.

[CombatEvidence](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/shared/CombatEvidence.java#L25-L44) · [BurrowCombatAdvisor](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/com/feralenterprises/raccoon/playtest/r02/combat/BurrowCombatAdvisor.java#L643-L668) · [FeralGearLabBestBank](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/gg/feral/burrow/core/FeralGearLabBestBank.java#L39-L146)

## PERF-F023 — One scoped ownership slice is repeatedly copied

**Medium · VERIFIED · `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`**

**Reproduction and impact**

CombatScaling followup calls combined() 400 times per bank size. At 1,400 item types each call allocated 156.1 KiB and averaged 0.405 ms including equality check. Repeated contents matched. Solver-wide call count was not instrumented.

**Cause and affected engine**

Immutable BankEvidence builds two maps and copies the result on each combined() call. Selection and hybrid stages request it repeatedly.

**Candidate, dependencies and acceptance**

Memoize or pass one immutable combined view per BankEvidence. Preserve exact quantities, arithmetic checks, overlapping epochs and current carry. Accept the same output and eliminate repeated maps on the same observation.

[BankEvidence](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/gg/feral/burrow/core/BankEvidence.java#L105-L133) · [FeralGearLabBestBank](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/gg/feral/burrow/core/FeralGearLabBestBank.java#L427-L499) · [HybridBankPlanner](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/gg/feral/burrow/core/HybridBankPlanner.java#L39-L100)

## PERF-F024 — Candidate queues superseded Pathfinder requests before skipping them

**High · VERIFIED · `1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02`**

**Reproduction and impact**

CandidateQueueProbe holds the executor and submits 500 alternating goal changes. All 500 queued; EDT submission and evidence adaptation took 351 ms. On release one callback published the final goal and the queue drained.

**Cause and affected engine**

Unbounded single-worker submission occurs before the generation check. Candidate first model still constructs synchronously. Panel disposal does not explicitly retire the session worker generation, which is a source-level risk, not a measured stale display.

**Candidate, dependencies and acceptance**

Coordinate a latest-only pending slot and explicit scoped retirement with Pathfinder owner. Keep already-published valid map semantics and retain generation checks. Accept bounded pending work, delivery of the newest goal, and no disposed or cross-account notification.

[GoalSession](https://github.com/feralenterprises/Project-Raccoon/blob/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/GoalSession.java#L37-L78) · [GoalSession](https://github.com/feralenterprises/Project-Raccoon/blob/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/GoalSession.java#L137-L169) · [PathfinderPanel](https://github.com/feralenterprises/Project-Raccoon/blob/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/PathfinderPanel.java#L75-L113)

## PERF-F025 — Objectives rescans archived evidence on equivalent revisions

**Medium · VERIFIED · `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`**

**Reproduction and impact**

ObjectiveScaling uses 40 equivalent repeats across 1/16/64 active objectives and 0/100/1,000 archive rows. At 64 objectives and 1,000 irrelevant rows median was 0.531 ms versus 0.069 ms with no rows. With 100 already credited relevant rows median reached 2.399 ms and 186.6 KiB per revision. Book identity did not change.

**Cause and affected engine**

ObjectiveBook.observe visits archive rows per active template before credit/idempotence checks. This ledger observation is distinct from F018 display evaluation.

**Candidate, dependencies and acceptance**

Index archive deltas by activity and stable record ID or skip equivalent archive versions after validation; continue evaluating current evidence changes. Preserve pause semantics, archive recovery and account provenance. Accept no repeated archive traversal for identical histories and unchanged credited totals.

[ObjectiveBook](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/objective/ObjectiveBook.java#L79-L108) · [ObjectiveService](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/objective/ObjectiveService.java#L65-L76)

## PERF-F026 — XP Stash recomputes deterministic XP thresholds

**Low · SOURCE CONFIRMED · `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`**

**Reproduction and impact**

Run XpStashProbe for Fletching and Herblore on a pinned recipe bundle. The probe measures full calculation plus projected-level conversion. Read XpEngine.level to see its repeated threshold calls. Isolated threshold cost is unmeasured.

**Cause and affected engine**

Each threshold recomputes its prefix, and level repeatedly evaluates thresholds. Recipe/version dependencies remain separate.

**Candidate, dependencies and acceptance**

Reuse a parity-verified level table. Benchmark before and after, with exact XP boundary and recipe parity tests. Defer behind hot gear and presentation paths.

[XpEngine](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/xpstash/XpEngine.java#L108-L123) · [XpStashPanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/xpstash/XpStashPanel.java#L118-L162)

## PERF-F027 — Pathfinder planning and map conversion both cost measurable work

**Medium · VERIFIED · `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`**

**Reproduction and impact**

PathfinderScaling confirms deterministic outputs with identical input. The 2,182-node grandmaster fixture measured 45.0 ms median and 22.3 MiB allocation per planning call. Building a UI map from the same computed plan still incurs a separate allocation and layout cost. Single numeric Firemaking was under 1 ms median.

**Cause and affected engine**

GoalPlanner builds and lays out dependency graph; GoalMapModel materializes grouped view-specific nodes and lays them out again. Their layouts have distinct view inputs.

**Candidate, dependencies and acceptance**

Share immutable graph topology and goal model pieces where no view input changes. Preserve alternatives, verified states, grouped/hide behavior and complete dependencies. Accept materially lower allocation for repeated large goals with unchanged route and map tests.

[GoalPlanner](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/pathfinder/goals/GoalPlanner.java#L630-L702) · [GoalPlanner](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/pathfinder/goals/GoalPlanner.java#L1715-L1783) · [GoalMapModel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/GoalMapModel.java#L89-L148) · [GoalMapModel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/GoalMapModel.java#L304-L372)

## PERF-F028 — Bounties and Pre-Pot run independent Best in Bank solvers

**Low · NOT REPRODUCED · `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`**

**Reproduction and impact**

Trace live readiness and shelf paths. CombatScaling followup prepared deterministic shelf IDs at 100–1,400 stock types, sub-ms mean. Bounties calls the shared advisor; shelf groups actual available stock.

**Cause and affected engine**

Consumers can make independent requests, but matching prepared keys have a shared cache. The stock shelf has no boss gear optimizer.

**Candidate, dependencies and acceptance**

Keep one advisor and scoped matching-plan reuse; preserve standalone supply behavior. Accept one solver invocation for compatible equivalent requests and correct shelf inventory and categories.

[BountiesPanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/bounties/BountiesPanel.java#L118-L150) · [BountiesModel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/bounties/BountiesModel.java#L62-L94) · [PrePotShelf](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/gg/feral/burrow/core/PrePotShelf.java#L148-L183)

## PERF-F029 — Late item facts may leave a prepared result stale

**Medium · SUSPECTED · `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`**

**Reproduction and impact**

Compare CombatEvidence.key with the names passed to Gear Lab. The key excludes descriptions. Reproduce with paired snapshots that keep quantities, scope and bank timestamp equal but add late item facts. A changed plan output was not demonstrated.

**Cause and affected engine**

Advisor short-circuits on equal key while exact names can feed physical candidate mapping. Cosmetic/price fields and semantic facts should not share a single invalidation policy.

**Candidate, dependencies and acceptance**

Test a late authoritative variant or name proof. Invalidate only affected semantic candidate stages. Accept correct result with changed eligibility and no replan on mere price/cosmetic changes.

[CombatEvidence](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/shared/CombatEvidence.java#L25-L44) · [BurrowCombatAdvisor](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/com/feralenterprises/raccoon/playtest/r02/combat/BurrowCombatAdvisor.java#L643-L668) · [FeralGearLabBestBank](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/gg/feral/burrow/core/FeralGearLabBestBank.java#L484-L558)

## PERF-F030 — Equivalent warm results always invoke the gear solver

**Low · NOT REPRODUCED · `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`**

**Reproduction and impact**

All seven repeated requests across 12 fixture cases returned the same Prepared object and zero additional computations. At source, verified level changes reach the key, whereas exact XP alone does not.

**Cause and affected engine**

Prepared cache already handles the narrow equivalence case. Scope, custody and dependent configuration changes can still require checking.

**Candidate, dependencies and acceptance**

Preserve zero-work warm behavior and XP-only key equivalence. Retain actual relevant invalidation and authorization checks.

[CombatEvidence](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/shared/CombatEvidence.java#L25-L62) · [BestBankPreloader](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/gg/feral/burrow/core/BestBankPreloader.java#L281-L345)
