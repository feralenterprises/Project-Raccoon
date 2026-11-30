# PF-PREP-001 · baselines and recovery evidence

| Source | Exact revision or archive SHA-256 | Disposition |
| --- | --- | --- |
| Canonical Raccoon playtest | `5c0a757964c32f84042135a24817a263f6a0fc03` | Development branch parent. Account observer was promoted for bounded playtest. Existing Pathfinder is a narrow fixed Bowfa model and the full-map pop-out is deferred. |
| `research/pathfinder-engine-spec-001` | `433fd50482e61532cb8c4593bd629c32c3b8a874` | Scenario v0.2 specs, schemas, fixture and validator recovered. Compiled Python caches were omitted. |
| `research/pathfinder-ds1-001` | `3099aceb2f3b4899b53f5f58ac6c0e00cf0b0b67` | Pinned reference. 56 tests passed on Temurin 11. Historical membership error reproduced under its controlled case. |
| Burrow progression donor | `eb962df3962eb56b258ee065e50c9ee1d457e479` | Source reviewed read-only. Snapshot, suggestion, routes, task gating, stockpiles, action budgets and resource APIs mapped below. |
| Burrow membership correction | `80c926d9ef8662b3bde3d16a6a7a5d516bb3aaba` | Recorded source review at issue #5. Native Java 17 runtime regression remains open. |
| FERAL-PF-ARCH-001 · Research Handback | `26e768afc7f9e22f4b95bb9827c2d226c39e433f4ba01138b7c1e603029dc8f5` | Identical copies recovered. Architecture comparison, independent checks and stress examples executed. Separate owner research pack `09a28da112f8b5945d207dd1405309ca4823e8b2a5ca25416e50c5d56099c1f0`. |
| ENGINE-001 · `FERAL-PF-ENGINE-001-Handback.zip` | `54ba2a8382476e1dd357ee661ae186c44f16fd7d` · `c752295bb9a03b4077eba2f9d4bcf7d5d8ed1e233bdda6950b52bd60ba3c7b9c` | Exact bundle checked out and 55 Java assertions passed. |
| ENGINE-002 · `FERAL-PF-ENGINE-002-Handback (1).zip` | `870a5ae1c436abf509d1df330609e3fde03553bc` · `be2f8fdb6ad3e5ccb4d26c44f4f7a1f1c7570e6b77c1b8db8d63f564e8a1ef03` | Exact bundle checked out, 55 Java engine assertions, 9 structure checks and 11 optimized adapter tests passed. Took over from the archived bundle matching the original SIM-006 input digest. |
| ENGINE-003 · `FERAL-PF-ENGINE-003-Handback.zip` | `c166175b6de41bffe1b4a25d9e009daa402d9e52` · `926fef71f8347b21647abebf955a0167706fb586e043e104c22ee16881a20b4d` | Verified Git objects and catalog digest. Temurin 11 build passed 55 engine, 9 structure, 16 planner, 42 ledger and 21 optimized adapter checks. Reuse in a private checkout. |
| FL-SIM-005 · `FL-SIM-005-behavioral-policy-simulation(1).zip` | `010773e7fbd35f48dc482eae67ed9196ac7d0c4ace68d23e6cf1a68f9a1a178d` | Frozen behavioral final, all 8,285 decisions across 200 histories independently replayed. Earlier model/transport/partial runs remain historical. The two older GP/QP anecdotes lack a matched run ID and trace. |
| FL-SIM-006 · `FL-SIM-006-Evaluation.zip` | `15d23c288e9a73396ba2b1c3f579b3135b0fbcb6e663ed7ba3318c9c0de1b029` | Manifest verified. The actual 98-case extract matched byte for byte, SHA-256 `8edf326bcadb0d2269b14f2e7ec5fa4940a7f244b7333614f414a557076a336f`. Both rebuilt engines matched every archived output row. |
| `ENGINE-003_Claude_Takeover.zip` | `107726b81a2fa5e414157ff14b03a2e3888b795834dbe8b5d70bfa954f29bd5c` | Container for original ENGINE-002 and FL-SIM-006. Both inner archives match the standalone copies. Superseded as entry point by the ENGINE-003 handback. |

## Burrow migration map

| Donor | Raccoon seam and disposition |
| --- | --- |
| `AccountContext`, `PathfinderAccountTruth`, `PathfinderGoalEvidence` | Read-only behavioral baseline. Project the same meanings from `FixtureSnapshot` with scope/generation/revision and provenance. |
| `SuggestionEngine`, `GoalAwareSuggestions`, `ProgressionAdvisor`, `PopularGoalRegistry`, `PathfinderGoalCatalog` | Canonical Raccoon retains portions of `SuggestionEngine` under the combat port. Recover goal IDs, eligibility rules and choices through one generic planner. Shadow-test shared Home recommendations against donor semantics. |
| `QuestSkillGates`, `QuestSupplyChecks`, `QuestPointChecks`, `QuestXpOpportunities`, `GuideQuestOrder` | Separate actual prerequisites from curated order. Resolve IDs against the reviewed source register. Preserve evidence recovery and optional XP rewards. |
| `ProgressionGraph*`, `DiaryRoadmap`, `DiaryPlanningEvidence`, `StockpileRoadmap` | Use graph semantics as comparison, preserving eligibility, observed milestones and data-authored alternatives. Current R02 presentation groups fixed milestones. |
| `PathfinderActionBudget`, `ProductionRecipes`, `ResourcePlanner`, `ConstructionJourney`, `SkillRoadmap`, `Wave2Methods`, `Wave3Methods`, `Wave4Roadmap` | Preserve verified coverage, order and exact resource accounting. Normalize as data or reuse shared calculations. Keep observed quantities separate from recommendations and estimated rates. |
| `BowfaChasePlan`, `BowfaOwnership`, `BowfaPlanningEvidence`, `DropChance` | Compare distinct ownership variants, own or market acquisition, shard sourcing and conditional RNG. An inactive or traded item cannot implicitly verify preceding milestones. |

## Scope of verification

ENGINE-002 `0/98` ready start offers and ENGINE-003 `98/98` ready start offers independently reproduced. ENGINE-003 still returned `NEEDS_EVIDENCE` for full-route feasibility on every case. This is the same cohort and observations and measures only open-loop response, not treatment efficacy. Historical architecture benchmarks, original mutation totals and full population treatment findings are retained with their reported provenance. The exact ENGINE-003 closed-loop outcome lift and production native acceptance remain open.

Use the [implementation prompt](CLAUDE-IMPLEMENTATION.md) for the pending work. Historical source acquisition, licenses and attribution remain governed by [Research B #5](https://github.com/feralenterprises/Project-Raccoon/issues/5). Private research archives and their underlying compiled catalogs need an authorized private working environment.

## Paired planner performance

Temurin 11.0.33+10, Linux x86-64. Pinned catalog and workloads, 25 warm-up samples and 60 timed in-process plans per fixture. The cold test uses nine separate processes per fixture. These are local timings, alongside equivalent maximum expansion counts. Runtime scheduling and background load can affect the measurements.

| Fixture | ENGINE-002 warm p95 | ENGINE-003 warm p95 | Maximum expansions, both engines |
| --- | ---: | ---: | ---: |
| DS1 F2P main fresh | 3.947 ms | 3.354 ms | 1,086 |
| DS1 F2P Ironman fresh | 6.975 ms | 4.588 ms | 1,621 |
| DS1 members main fresh | 4.452 ms | 3.945 ms | 902 |
| DS1 members Ironman fresh | 4.429 ms | 4.013 ms | 959 |
| Bowfa fresh | 0.869 ms | 0.920 ms | 567 |

Cold F2P Ironman p95 was 364.847 ms for ENGINE-002 and 347.790 ms for ENGINE-003. The owner handoff includes the raw comparative CSV files. Native tick and EDT performance still require measurement in the approved host.
