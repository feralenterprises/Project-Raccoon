# FERAL-PF-ENGINE-003 verification receipt

Isolated research and development. This has not been independently accepted, is not merged anywhere and is not in a playtest. Branch `research/pathfinder-engine-003`, built on ENGINE-002 `870a5ae1c436abf509d1df330609e3fde03553bc`. ENGINE-002's commits and evidence are kept unchanged.

## Inputs (verified before any change)

| Input | Identity | Check |
|---|---|---|
| ENGINE-002 handback ZIP | SHA-256 `be2f8fdb…a1ef03` | matches the takeover `SHA256SUMS.txt` and the SIM-006 README |
| ENGINE-002 source | `870a5ae1c436abf509d1df330609e3fde03553bc`, parent `54ba2a83…` | verified with `git` from the enclosed bundle (not only `REVISION.txt`); the working tree matches `source/` byte for byte; 63/63 payload hashes pass |
| ENGINE-002 rebuild | 55/55 engine, 9/9 structural, 11/11 adapter (`python -O`) | class files differ in bytes from the shipped jar (different `javac`), so the shipped jar `26f65ff1…` is the canonical ENGINE-002 for replays |
| FL-SIM-006 evaluation | ZIP SHA-256 `15d23c28…b1c029` | 320/320 internal hashes pass; catalog `cc163aae…` is the same in ENGINE-002, SIM-006 and ENGINE-003 |
| DS1 reference | `research/pathfinder-ds1-001@3099aceb` (GitHub) | 56/56 original tests; blob pins and catalog `cb87e150…` pass |
| Contract | issue #5 comment 7244778275 (2026-11-28 19:45 UTC) | requirements mapped below |

## D1–D7 against ENGINE-002, and the defects confirmed in ENGINE-002

| # | Defect (first reproduced on 3099aceb) | ENGINE-002 status | ENGINE-003 |
|---|---|---|---|
| D1 | Item overdraw accepted | Fixed in *projection* (`State.delta` throws). Outcome checking existed only in the test-side `Audit`; there was no runtime intake | `Ledger` rejects before any write (E3-L04, E3-L13e) |
| D2 | Coin overdraw accepted | Same as D1 | Rejected (E3-L04b) |
| D3 | Duplicate receipt applied twice | **Open.** No attempt identity at runtime; `Audit` remembered one-time tokens per instance only | Identical resubmission → `DUPLICATE` with the frame unchanged; a reused attempt ID with different content → `REJECTED`; a completed milestone can't be re-awarded or re-attempted (E3-L02/02b/03/03b, every closed-loop turn) |
| D4 | XP for an unobserved skill dropped | Fixed in projection (lower bound) | XP stays exact when exact; an unobserved skill becomes a `PARTIAL` lower bound (E3-L11/11b) |
| D5 | Earning jumped to the target | Fixed (exact shortfall, CHECKPOINT) | Kept; observed proceeds bounded by the catalog grant (E3-L12/12b) |
| D6 | Repeat guard keyed on id/status | Fixed in the test `Replay` (state-based key) | Kept; the closed loops use the same state-based key |
| D7 | Adapter shared temp file | Fixed (stdin, 12 concurrent) | Kept; +12 concurrent receipts |
| **RC1** | **Readiness tied to full-route feasibility** (SIM-006 finding: 98/98 eligible START_DS1 turns, 0 offers) | **Confirmed**, reproduced 98/98 with the shipped jar | Fixed. See below |
| **RC2** | **Progression rules not used for inference.** An unobserved `stage:ds1:captain` blocks even though `stage:ds1:start` is verified incomplete | **Confirmed** (E3-P08 red: a fixture with a feasible route drops to NEEDS_EVIDENCE when only captain is unobserved) | Fixed: sound contrapositive, reported in `derived` |
| **E3** | No observed-outcome intake at runtime; outcome validation was test-only | **Confirmed** (red: `LedgerTests` don't compile against 870a5ae1) | `pf.Ledger` + `receipt` CLI command |

Root cause of the 98 cases: two separate causes, and both had to be fixed. RC1 alone does not help. Walking back from the goal, the start action is reachable only through `ds1:elvarg → ds1:captain`, and captain is unobserved in every frozen frame. RC2 settles captain as incomplete, which opens the walk; RC1 then publishes the verified local step. No tuning against the frozen results was involved: the catalog, ranking weights and search bounds are unchanged.

## What changed (exact files)

- `src/main/java/pf/Planner.java`: response schema `pathfinder.engine.plan/2`: `readiness {status, basis: ROUTE|IMMEDIATE|NONE, action}` and `feasibility {status: FEASIBLE|COMPLETE|NEEDS_EVIDENCE|UNSUPPORTED|SEARCH_BUDGET|CONFLICT, reasons}`, plus `derived`. When the route is unresolved (never when it is UNSUPPORTED or CONFLICT), `immediate()` offers one verified local action. The walk goes only through exactly-unmet gates that **every** eligible producer shares, so work for an alternative route is never treated as needed. A candidate must have every gate, cost, quote and one-time token verified in the current frame. EARN, TRAIN and batch actions are never offered (they need a quantified shortfall).
- `src/main/java/pf/Catalog.java`: `derivedIncomplete()` (RC2).
- `src/main/java/pf/Snapshot.java`: `withDerived()` (a copy with the derived facts; observed values are never overwritten).
- `src/main/java/pf/Ledger.java` (new) and `Main.java` `receipt` command: see the updated simulator integration contract (`contract/SIM-CONTRACT.md`).
- `tools/sim006_adapter.py`: plan/2 validation, `apply_receipt()`, `validate_decision()`.
- Tests: `Engine003PlannerTests` (16), `LedgerTests` (42), `tools/test_adapter.py` (+10 → 21), `contract/fixtures/*` (3).
- One ENGINE-002 assertion was migrated: "partial container shortfall is an observation gap" now reads `feasibility` (route gap plus `observe item:1539`) instead of the top-level status, which in plan/2 reports readiness. Its meaning is unchanged.
- **Not changed:** `data/catalog.json` (digest `cc163aae…`), ranking weights, search bounds, `LegacySnapshot`, `reference/Ds1Tests.java`, ENGINE-002 evidence files, the SIM-006 package, the DS1 research branch, every Raccoon/TPT branch and main.

## Verification (logs in `evidence/engine003-*`; `src/main` is identical between 4dc0c87, where the mutation log was taken, and the final commit)

| Suite | Result |
|---|---|
| ENGINE-002 engine assertions | 55/55 (one migrated as above) |
| Structural probes | 9/9 |
| ENGINE-003 planner | 16/16 (red on 870a5ae1: 8/15 failing; the 7 that passed are guards) |
| ENGINE-003 ledger | 42/42 (red: does not compile on 870a5ae1) |
| Adapter + contract fixtures, `python -O` | 21/21 |
| Original DS1 suite at 3099aceb | 56/56, expected membership red reproduced, comparison rows identical to ENGINE-002 `reference.log` |
| Modeled replays (4 DS1 fresh profiles) | identical turns and GP to ENGINE-002 (27/55/25/28) |
| Closed-loop observed ledger (Audit-built receipts) | DS1 4/4 complete (27/55/25/28 turns); Bowfa singer complete (1); Bowfa fresh complete (27, attempt success is controlled by the test, not modeled); every resubmitted receipt was `DUPLICATE` |
| Mutation checks | 14/14 caught (two survived at first, M11 and M14; each got a permanent regression) |

## The 98 eligible DS1 start cases (frozen SIM-006 frames, open-loop replay)

Extracted with the same rule as SIM-006 `analyze.py:156` (engine arm, not started, QP ≥ 32): 98 turns, 91 profiles, 75 members and 23 F2P. Extract SHA-256 `8edf326b…6f`; source history hashes are inside it. `evidence/sim006-replay/cases98-comparison.csv` has one row per case.

| | ENGINE-002 (shipped jar) | ENGINE-003 |
|---|---|---|
| READY `ds1:start` | **0/98** | **98/98** |
| Status | NEEDS_EVIDENCE 98 | READY 98 (basis IMMEDIATE) |
| Full-route feasibility | n/a (not separated) | NEEDS_EVIDENCE 98 |
| Route blockers reported | `item:1540`, `stage:ds1:captain` | `item:1540` (anti-dragon shield), `item:950` (silk) |
| Independent cross-check | | On 90/98 turns the frozen simulator's own player took START_DS1, and all 90 were `APPLIED`. On the other 8, eligibility rests on SIM-006's rule; the policy chose something else |

All 9,298 unique planner requests across the 300 frozen histories, re-planned in-process by both engines and checked by an independent Python evidence reader (`scripts/legality.py`):

| | ENGINE-002 | ENGINE-003 |
|---|---|---|
| READY | 211 (`ds1:finish`, ROUTE) | 493 (211 `ds1:finish` ROUTE, unchanged; 282 `ds1:start` IMMEDIATE) |
| CHECKPOINT | 0 | 4,711 IMMEDIATE quest offers on frames below 32 QP |
| NEEDS_EVIDENCE (no offer) | 9,087 | 4,094 |
| Offers that changed from ENGINE-002 | n/a | 0 of 211 |
| Legality problems (membership, world for READY, mode, gates, one-time tokens, quantity work) | n/a | **0** |

## Known limitations and unresolved items

- **Behavioral effect is unknown.** The replay above is open-loop on frozen frames and shows offers, not outcomes. Whether 98 start offers and 4,711 quest checkpoints change completion or time needs the independent closed-loop evaluation. Simulator success would still not show that it works in the real game.
- The immediate offer uses ENGINE-002's ranking heuristic. It is not optimal and can pick a QP quest a full route would not. Those are always CHECKPOINT ("confirm quest supplies and readiness").
- The ledger never adopts absolute values from a receipt for keys the frame knows only as lower bounds. New evidence must come as a new frame.
- Incidental consumption (for example food) is accepted for any item key and checked only for overdraw. There is no consumable bound model, and food is not in the catalog. Market purchases accept the observed GP paid without checking it against the quote.
- Container attribution is simplified: debits draw inventory, then bank, then equipment; credits go to inventory. The receipt log in the frame is never compacted.
- Stochastic resolution and paired seeds belong to the simulator. The engine resolves no outcomes.
- The `receipt` command accepts `pathfinder.engine.account/1` frames only, not legacy `pathfinder.account/1`.
- Not changed from ENGINE-002 and still open: UIM/GIM capability modelling, quest-macro granularity, combat/food forecasting, native readers.
- Toolchain: OpenJDK 21.0.13 `--release 11` (class major 55). Pinned Temurin 11 was not available here. No native RuneLite run of any kind.
- **Not pushed to GitHub.** `feralenterprises/Project-Raccoon` is public, and the engine catalog is a private research catalog under the Research B rights hold. It is delivered as a git bundle with this exact SHA, like ENGINE-002.

## Recommended next independent evaluation (FL-SIM-007)

The simulator owner should be independent of this implementation. Keep the frozen cohort as it is: the same 100 SIM-005 profiles, seeds, attention draws, limits and frozen baseline/guided histories.

1. **Arm A, comparability:** rerun the SIM-006 protocol with ENGINE-003 in place of ENGINE-002, same macro mapping. Preregister the primary metric as uptake and outcome of START_DS1 on the 98 turns. Secondary metrics: completion, minutes, invalid offers, and how the 4,711 quest checkpoints map.
2. **Arm B, richer mechanics:** an action-level simulator that emits receipts per `contract/SIM-CONTRACT.md`, with exact XP, items, stages, world, coins and prices, and paired seeds. Report ledger verdict counts, duplicate handling, recovery after EVIDENCE_CHANGED and depletion, and actual versus projected spending.
3. Score readiness and feasibility separately. Report synthetic paired effects separately from any human or native evidence.
