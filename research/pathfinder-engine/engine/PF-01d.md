# PF-01d engineering handback · DS1 action model, laboratory interface, route discovery evidence

PRIVATE. Isolated development continuing PF-01 (`8517ff0`) on the recovered ENGINE-003 lineage. It has not been independently reviewed, merged or promoted, and there has been no native run. Nothing was pushed to `feralenterprises/Project-Raccoon`, which is public. `main`, the canonical playtest, Outfitter and the approved UI are untouched.

## 1. Revisions

| Item | Reference |
|---|---|
| Private engine branch | `pf-01d/ds1-route-model` (bundle `pf01d-engine.bundle`) |
| Base | PF-01 `8517ff0b1a3a4f6db839954ba2758ce35a89461c` ← ENGINE-003 `c166175` ← ENGINE-002 `870a5ae` |
| Feature + red | `bd7961a`: action model, `pathfinder.interface/1`, search limits, route matrix (PF1D-R03 red) |
| Green | `bd69d4a`: funding-aware ranking (PF01D-F1), UTF-8 transport (PF01D-F2), permanent comparison guards |
| Handback | this commit: documentation, interface contract and examples, lane reruns, paired benchmark |
| Catalog | `data/catalog.json` unchanged, `cc163aae4f0c72c586f4c939958862a17641c0c8acea6bfaaf3455a54573da67` |
| Action model | `data/action-model.json` (new) `6afb846e87c19098993eea51e25f8e0126a9bf01bd6dbc87d06f533704623e1f`, pinned to the catalog digest |
| Public Laboratory used for lanes | `dev/pf-prep-001@4bad89dd`, read-only |

Inputs verified before any change: handback zip SHA-256 `98cb8b3a…8c86d`, all 7 `HANDBACK-SHA256SUMS.txt` entries OK, bundle `git fsck --strict` clean, HEAD `8517ff0`. Reproduced on PF-01 before changing anything: 55 / 9 / 17 / 42 / 12, adapter 21, 98 frozen rows identical, DS1 reference `3099aceb` 56/56 with the expected membership red (log identical to `evidence/pf01-reference.log`).

## 2. What the engine can now do

**Arbitrary-state DS1 route discovery (evidence, not new search code).** `Pf01dRouteMatrixTests` runs 480 closed loops: F2P/members × main/Ironman × all 20 consistent DS1 progress states (not started, 16 piece combinations after the start, captain, Elvarg, complete) × three funding levels × with or without supplies. Each turn the planner proposes, `Audit` (the separate transition interpreter) checks legality and applies the first step, and the account is re-observed. On every supplied lane Elvarg kills the player once. **480/480 reach the observed goal** with no illegal step, duplicate award, overdraw, stage regression or repeat without a state change. Maximum turns: F2P Iron 55, F2P main 27, members Iron 28, members main 25.

**Seeded fuzz (600 partial or restricted accounts, seed 20261203).** These include unknown membership, account type or world, a missing stage cell, a missing price, a PARTIAL bank, PARTIAL quest coverage and a market or Wilderness preference. No illegal first step or forecast route. COMPLETE only when the goal is observed. Byte-identical replans. Probabilistic routes are never labelled CONDITIONAL. No READY members action off a members world. Statuses: CHECKPOINT 422, READY 137, NEEDS_EVIDENCE 34, COMPLETE 4, UNSUPPORTED 3.

**Replanning (R01–R09).** Membership lapse mid-journey switches to F2P methods and still completes. Depleted supplies are re-acquired before the stage that consumes them. A price spike drops unaffordable market methods. A stage completed outside the plan is never repeated. An account switch or stale revision is refused by the session fence. The node cap is deterministic and reported. Partially completed quests with missing stage evidence ask for the stage. F2P routes never contain members actions and Ironman routes never contain market or main-only actions, from any progress state.

**Action descriptions.** `data/action-model.json` gives all 106 catalog actions an outcome class (`DETERMINISTIC` 60, `PROBABILISTIC` 33, `VARIABLE_YIELD` 13), a `[low, expected, high]` duration in seconds (per execution or batch unit, or per rate quantity for earning and training), a failure model for probabilistic actions (never grants on failure) and an evidence note. Requirements, consumption, production, restrictions and checkpoints still come only from the rules catalog. The model is kept separate so estimates cannot leak into rules, and the loader enforces full coverage, catalog pinning, ordered ranges, ATTEMPT/risk ⇒ PROBABILISTIC and EARN/TRAIN ⇒ VARIABLE_YIELD. **Durations are uncalibrated engine-team estimates** (OSRS Wiki quest-length bands for quests) and never affect route selection. Elvarg and Melzar's Maze are PROBABILISTIC, as are quests with a mandatory fight, market purchases (fill and price risk), Wilderness spawns and the Gauntlet.

**Bounded search.** `Planner.Limits`: `maxExpansions` can only lower the default 2,400, and an optional `deadlineMillis` acts as a safety stop. Every result reports `cutoff` (NONE, EXPANSIONS, DEPTH, STEPS, DEADLINE or INTERRUPTED). Defaults reproduce plan/2 byte for byte. In-process timing across the matrix and fuzz (5,901 plans, JIT warm after the first loops): p50 113 µs, p95 2.1 ms, max 56 ms.

## 3. Interface for the independent Laboratory

`pathfinder.interface/1`: `contract/interface/INTERFACE.md`, the JSON Schema, and 11 schema-valid example messages generated by this jar. The command is `java -jar pathfinder-engine.jar interface`, one JSON message in and one out. The exchanges are DESCRIBE, PLAN_REQUEST and OUTCOME_REPORT, plus stable ERROR codes. Account state (`pathfinder.engine.account/1`) and receipts (`pathfinder.engine.receipt/1`) pass unchanged. Responses separate RECOMMENDED from FORECAST steps, use `certainty` ∈ {OBSERVED_COMPLETE, CONDITIONAL, PROBABILISTIC, UNRESOLVED} (never guaranteed), list machine-readable `observe[]` keys, carry an uncalibrated time range and report the search. Output is deterministic across separate JVMs. That property did not hold at first: `Map.of` iteration order changes per JVM, and the 12-process conformance test caught it before commit. LAB-01, LAB-02 and LAB-03 from PF-01 are addressed at the interface, with no simulator change (INTERFACE.md §Fixed). The simulator was not touched.

## 4. Findings fixed (red → green)

**PF01D-F1 · price-blind producer ranking (fixed in `bd69d4a`, red in `bd7961a`).** Ranking ignored GP. With equal effort, `opt:nails-ge` at 5,000 GP per nail outranked 3 GP sawmill nails by ID order. Building that route (46 earning sessions) used up the 2,400-node budget before any alternative was tried, and the engine returned a FEASIBLE 67-step route spending about 465k GP. Repair (`Planner.fundingPenalty`, goal-agnostic): a producer whose GP cost (fixed spend plus observed quote, × units needed) exceeds projected GP is charged the effort of each earning session beyond the first, using the best earning method the account may use. One session is free, so the small shortfalls that quest rewards normally cover rank as before. Effect (`evidence/pf01d-price-sweep.txt`): 36 of 60 price-sweep states change, all at quotes ≥ 1,000 GP. For example, a members main with three pieces done at 1,000 GP quotes goes from 32 steps / 11 earning sessions / 96k GP / 1,406 nodes to 9 steps / 0 / 6.3k / 298. **0 of 1,080** matrix and fuzz states and **0 of 7** fixtures change, and the 98 frozen rows are identical.

**PF01D-F2 · CLI output not UTF-8.** Under a C/POSIX locale, `System.out` used the platform charset, so labels such as "Champions’ Guild" became `?` in plan/2 and in interface output. stdout and stderr are now UTF-8 whatever the locale. Regression: `test_utf8_output_under_c_locale` (red before, green after). The plan/2 CLI output now matches the PF-01 jar run with `-Dstdout.encoding=UTF-8` byte for byte on all 7 fixtures. The PF-01 Lab records were not affected (the Python transport kept `’`).

**Test infrastructure.** Mutation M2 (charging the first earning session) changed 2 fixtures and 227 states without failing any suite, because the frozen comparisons lived only in scripts. They are now permanent in-process regressions: PF1D-G01 (golden plan/2 for all 7 fixtures from the PF-01 jar) and PF1D-G02 (98 frozen SIM-006 rows).

## 5. Verification (`evidence/pf01d-*`)

| Check | PF-01 `8517ff0` | PF-01d |
|---|---|---|
| Engine / structural / planner / ledger / PF-01 | 55 / 9 / 17 / 42 / 12 | 55 / 9 / 17 / 42 / 12 (unchanged suites) |
| PF-01d interface / route / guard | n/a | 21 / 20 / 2 (R03 red at `bd7961a`) |
| Adapter `python -O` · interface conformance | 21 · n/a | 21 · 7 (schema, determinism, 12 parallel JVMs, C locale) |
| DS1 reference `3099aceb` | 56/56, membership red | identical log |
| 98 frozen SIM-006 START cases | rows = pinned | rows = pinned (also as PF1D-G02) |
| 7 fixtures plan/2 | n/a | byte-identical to PF-01 (UTF-8) |
| 1,080 matrix + fuzz states | n/a | 1,080/1,080 identical plan/2 to PF-01 |
| 8 private Lab lanes, seed 1201 | 8 PASS | 8 PASS; offers and observed ledgers identical, event for event |
| Mutations on PF-01d changes | n/a | 9/10 caught. M4 (ignore earning eligibility) is equivalent on this catalog: 0 states change |
| Warm p95, paired, same container | 4.3–5.7 ms DS1 fresh | 4.9–7.3 ms (same expansions). About 10–25% slower from the funding check; not optimised |

## 6. Known limitations and unsupported mechanics

- **Not qualifying evidence.** The closed loops use `Audit`, which the engine team wrote. The Lab lanes use the PF-01 engine-team DS1 world. Qualification needs the independent Laboratory (ChatGPT Work) driving `pathfinder.interface/1` from its own world rules.
- **Durations are uncalibrated** and are not used for ranking. Route ranking still uses the synthetic catalog `effort`. Time-optimal routing needs calibrated durations and is out of scope here.
- **Funding-aware ranking is greedy and per producer.** Many small shortfalls that each fit in one earning session can still add up. At ≤100 GP quotes, fresh members main still builds 39–43-step routes with 4–8 earning sessions and sometimes caps the search, exactly as PF-01 did (sweep rows unchanged). Two extreme-price sweep states (50,000 GP quotes, 2,500 GP held) still cap, but with a far cheaper incumbent.
- **Combat and food are not modelled.** Elvarg and Melzar are PROBABILISTIC with retry, but food quantity, combat readiness and death costs are not estimated (Outfitter owns equipment).
- **Probabilities are not quantified.** The engine labels outcome classes but holds no success rates. Seeded outcomes belong to the Laboratory.
- **The 1,441 post-start SIM-006 requests from PF-01 were not re-run.** The extract needs the FL-SIM-006 histories, which are not in the PF-01 handback. The 1,080-state and 98-case identity makes a change unlikely, but this is a stated gap. Supply `FL-SIM-006-Evaluation.zip` (`15d23c28…`) to close it.
- Carried over: GOAL mode only (DISCOVERY and numeric targets are PF-03). The native DS1 stage mapping is not yet established (SIM-01). Market purchases are checked against the observed GP paid, not the quote. Container attribution is simplified. There is no UIM/GIM modelling. The Song of the Elves inference rules and the E3-P07 migration from PF-01 still await reviewer sign-off.
- Toolchain: OpenJDK 21.0.13 with `--release 11` (class major 55). The pinned Temurin 11.0.33 was not available. No native RuneLite run.
- Rights: the catalog, the action model notes (which cite the OSRS Wiki), the interface examples (which embed catalog facts) and the DS1 Lab world stay private under the Research B hold. Only the schema and INTERFACE.md contain no game data.

## 7. Integration instructions

```sh
git clone --branch pf-01d/ds1-route-model pf01d-engine.bundle engine && cd engine
git rev-parse HEAD                      # must equal REVISION.txt commit
./build.sh test                         # 55 9 17 42 12 21 20 2
(cd tools && python3 -O test_adapter.py && python3 -O test_interface.py)   # 21, 7 (needs jsonschema)
java -jar build/pathfinder-engine.jar catalog-sha        # cc163aae...
java -jar build/pathfinder-engine.jar action-model-sha   # 6afb846e...
java -jar build/pathfinder-engine.jar interface < contract/interface/examples/plan.members-main-fresh.request.json
bash tools/reference.sh <DS1 research checkout at 3099aceb>/research/pathfinder-ds1
PF_TOOLS=<dev/pf-prep-001>/research/pathfinder-engine/tools pf01/lab/scripts/run_lane.sh SCENARIO JAR LABEL OUTDIR
```

For the Laboratory, hand over `contract/interface/` (INTERFACE.md, schema, examples) and the built jar or bundle. The Laboratory calls the jar and owns everything else. For Raccoon (PF-02, not started): the host adapter produces `pathfinder.engine.account/1` from `FixtureSnapshot` and calls `Interface.handle` in-process on the bounded worker, with `maxExpansions` and no deadline for reproducibility.

## 8. Transferable architecture for numeric skilling goals

The engine code has no DS1 branch. A numeric goal such as Firemaking to level N is already expressible as a catalog `goals` entry over an `xp:` threshold, with `TRAIN`, `EXACT` and `batch` producers and the existing quantity ledger. The action model's `VARIABLE_YIELD` rate (seconds per quantity) already describes training methods. PF-03 needs: a typed numeric `goal.target` in the interface (rejected today with UNSUPPORTED_MODE), per-method TRAIN rows instead of the generic `train:*` rows, calibrated rates, and duration-aware ranking behind a flag that is measured against the frozen comparisons the same way F1 was.

## 9. Review requests

1. The soundness and blast radius of PF01D-F1 (`Planner.fundingPenalty`), including the "first session free" choice.
2. The action-model outcome classes (especially which quests count as mandatory-fight PROBABILISTIC) and duration bands.
3. The `pathfinder.interface/1` contract, from the Laboratory owner, before its v1 freeze.
4. The FL-SIM-006 package, to rerun the 1,441 post-start comparison.
