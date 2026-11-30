# PF-SCENARIO-001: Pathfinder Laboratory scenario format

Status: **DRAFT v0.2, not frozen.** Companion to PF-ENGINE-SPEC-001 v0.3+. Research B (#5). Format only; no engine code. M1 stays on hold until this and the architecture pass review.

The Pathfinder Intelligence Laboratory is the **permanent** development and testing environment for the engine. Scenarios are its unit of work. Each scenario is a portable, versioned, deterministic description of:
- an account,
- what happens to it,
- what it is trying to do,
- and what *should* happen.

Written once, a scenario runs against every future engine and knowledge version.

Schemas: `scenario.schema.json` (`pathfinder.scenario/1`), `run.schema.json` (`pathfinder.scenario-run/1`). Examples: `scenarios/examples/`. Validator: `tools/validate_scenarios.py` (§12), with must-fail cases in `scenarios/invalid/`.

### v0.2 changes (Solis review of v0.1 @ `c379d469`)

| Finding | Resolution |
|---|---|
| Strict validation | Typed assertion grammar in the schema; evidence consistency rules; non-negative quantities; semantic checks in the validator (§12) |
| Reproducibility | Every external dependency is pinned by SHA-256 (fixtures, knowledge in `KNOWLEDGE` events, world model); canonical hashing; dependency manifest in run records (S7) |
| Simulation independence | World truth and Pathfinder's observations are separate layers; every world change declares what, if anything, the client observes (S8, §5.1) |
| Regression integrity | Skips and unreached MUST checks never count as passes; suite manifests mark required scenarios (S9, §10) |
| Comparable randomness | Counter-based random draws keyed by what is being rolled, not by call order (S10, §5.2) |

## 1. Design rules

- **S1. Synthetic only.** `synthetic: true` is required. There are no real names, bank snapshots or account identifiers. Account keys are opaque scenario-local labels (`acct-a`).
- **S2. Deterministic.** Same scenario + same engine commit + same knowledge hash + same seed must give an identical run record (timings excepted). All randomness comes from declared seeds.
- **S3. Engine-agnostic.** Scenarios reference knowledge ids (goals, actions, items, quests) and observable plan properties. They never reference engine internals, so they survive refactors.
- **S4. Independent expectations stay independent.** The author of the expectations is recorded. The engine team cannot edit an INDEPENDENT scenario's expectations (§8).
- **S5. Unknown is first-class.** A scenario states what the account *observes* separately from the hidden truth of the world. The engine only ever sees observations.
- **S7. Everything pinned.** A run is reproducible only if every input is pinned:
  - the scenario;
  - every external fixture (`{"ref", "sha256"}`; a bare path is invalid);
  - the starting knowledge version, and every `KNOWLEDGE` event (`version` + `sha256`);
  - the world model (`id` + `version` + `sha256`);
  - the engine commit.

  Hashes are SHA-256 over the RFC 8785 canonical JSON form, so whitespace and key order never change them. A hash mismatch is a validation error, never a warning.
- **S8. Two layers.** The **world** is what is true. The **observation layer** is what Pathfinder is told. Every change is applied to the world first. Pathfinder sees it only through an observation, either automatic (for facts the client sees continuously) or explicit. Expectations judge Pathfinder's output; the world model never reads Pathfinder's knowledge, and Pathfinder never reads the world.
- **S9. No silent passes.** A run PASSES only if every MUST expectation was evaluated and passed. A MUST that was never reached (its checkpoint or event did not happen) is a FAIL. A suite reports skipped scenarios separately, and a skipped scenario marked `required` in the suite manifest fails the suite.
- **S10. Comparable randomness.** Every random draw is computed from the seed and *what* is being rolled (§5.2), never from the order of calls. A different engine decision changes which rolls happen, not the value of a roll that both versions make.
- **S6. Forward compatible.** A scenario that references knowledge the current version lacks is `SKIPPED_INCOMPATIBLE`, not failed. Schema versions migrate by tool, never by hand-editing old files.

## 2. File layout

```
scenarios/
  core/          engine-team scenarios (property and regression coverage)
  regression/    recorded from Laboratory sessions or bugs (record -> test)
  terra/         independent audit scenarios (INDEPENDENT)
  feral-labs/    independent simulation scenarios (INDEPENDENT)
  owner/         owner-authored journeys and edge cases
  fixtures/      reusable account bases (pathfinder.account/2)
```
One scenario per file: `<id>.scenario.json`. The id is stable forever; changes bump `revision`.

## 3. Top-level structure

```
{
  "schema": "pathfinder.scenario/1",
  "id": "ds1.f2p-iron.membership-lapse",      # stable, dot-namespaced
  "revision": 3,
  "title": "...", "description": "...",
  "synthetic": true,
  "tags": ["ds1", "ironman", "f2p", "adaptation"],
  "provenance": { "author": "terra", "role": "INDEPENDENT_AUDIT",
                  "independence": "INDEPENDENT" | "ENGINE_TEAM",
                  "createdOn": "2026-11-28", "basis": "..." },
  "requires": { "knowledge": ["goal:quest:dragon-slayer-i"], "minSchema": 1 },
  "accounts": { "acct-a": <account>, ... },     # §4
  "world": <world>,                             # §5
  "start": { "account": "acct-a", "request": <request> },   # §6
  "timeline": [ <event>, ... ],                 # §7
  "expectations": [ <expectation>, ... ],       # §8
  "metrics": [ "<metric id>", ... ],            # §9; defaults applied if omitted
  "limits": { "maxTurns": 200, "maxNodesPerPlan": null, "maxMsPerPlan": null }
}
```

## 4. Accounts: any progression stage

An account is built from a base, then patched with operations, so any stage is cheap to express.

```
"acct-a": {
  "base": "fixtures/fresh.account.json" | { inline pathfinder.account/2 },
  "ops": [ { "op": "setLevel", "skill": "Attack", "level": 70 },
           { "op": "setLevelsAtLeast", "skills": "COMBAT", "level": 60 },
           { "op": "completeQuests", "ids": ["quest:song-of-the-elves", "..."] },
           { "op": "completeQuestsWhere", "tag": "f2p" },
           { "op": "setItem", "item": 1540, "qty": 1, "location": "bank" },
           { "op": "setCoins", "value": 25000 },
           { "op": "setFact", "key": "membership", "evidence": {"status": "VERIFIED", "value": true} },
           { "op": "setCoverage", "scope": "bank", "coverage": "PARTIAL" },
           { "op": "markStale", "keys": ["membership", "bank"], "observedAt": "2026-10-01T00:00:00Z" },
           { "op": "forget", "keys": ["skill:Smithing"] } ]
}
```

**`pathfinder.account/2`** is the engine's generic fact form. It replaces the DS1 prototype's `account/1`, and a converter is part of M1.

```
{ "schema": "pathfinder.account/2", "accountKey": "acct-a",
  "facts": { "<factKey>": <evidence>, ... },
  "coverage": { "bank": "COMPLETE", "inventory": "COMPLETE", "quests": "COMPLETE", "skills": "COMPLETE" } }
```
- **Fact keys:** `accountType`, `membership`, `world`, `coins`, `skill:<Name>` (xp), `item:<id>@<location>` (qty), `quest:<id>` (state), `questStage:<questId>:<stageId>`, `unlock:<id>`.
- **Evidence** is the shared form: status, value, observedAt, source.
- **Ops** are applied in order. Every op is deterministic. Unknown op names are a validation error.

## 5. World: hidden truth and outcome resolution

The engine never reads `world`. The Laboratory uses it to answer observations and resolve outcomes.

```
"world": {
  "truth": { "acct-a": { "facts": { "questPoints": {...}, "item:563@bank": {...} } } },   # revealed only by OBSERVE
  "outcomes": {
    "resolver": "SCRIPTED" | "MODEL",
    "model": { "id": "feral-labs/world", "version": "...", "hash": "..." },   # MODEL: independent world truth
    "seed": 424242,                    # paired seed: same seed across engine versions
    "overrides": [ { "action": "action:kill:...", "attempt": 3, "result": "FAIL", "reason": "DIED" } ]
  }
}
```
- **SCRIPTED:** every outcome comes from the timeline or overrides; nothing is modelled.
- **MODEL:** outcomes come from an *independent* world model (Feral Labs), never from the engine's knowledge base. A MODEL scenario must pin the model id, version and hash.

### 5.1 Observation layer

- `world.truth` plus account bases define the true starting state. `observation.visibility` defines what Pathfinder can see without asking:
  ```
  "observation": { "auto": ["skill:*", "item:*@inventory", "item:*@equipment", "coins@inventory", "world", "membership"],
                   "onRequest": ["item:*@bank", "quest:*", "questPoints"] }
  ```
  Defaults are as shown. A scenario can narrow them to test blind spots.
- Every state-changing event (`CHANGE`, `PERFORM`, `FAIL`, `DROP`, resolved `FOLLOW`) applies to the **world**. Its effects reach Pathfinder only through `auto` visibility or a later `OBSERVE`.
- `CHANGE` takes `"observed": "AUTO" | "NONE"` (default AUTO, still filtered by visibility). `NONE` models something that happened unseen, such as a membership lapse that the client hasn't noticed yet.
- `INJECT_OBSERVATION` hands Pathfinder an observation directly, *including a wrong or stale one*, to test robustness. It never changes the world.
- Run records log the world ledger and the observed ledger separately at every event.

### 5.2 Random draws

- Draw = `u(seed, accountKey, actionId, attemptIndex, rollIndex)`: a uniform value from HMAC-SHA-256 keyed by the seed, over that tuple. `attemptIndex` counts attempts *of that action on that account*; `rollIndex` counts rolls within one attempt (§2.3 drop model).
- So the 7th attempt at an action rolls the same value in every engine version, whenever it happens.
- `FOLLOW RANDOM_READY` picks with `u(seed, "policy", eventIndex, 0, 0)` over the READY steps sorted by id. Because the candidate sets differ, policy picks are only comparable when both versions offer the same set. Pure engine comparisons should use `NEXT` (§10).
- Run records list every draw: key, value and consumer.

## 6. Requests

```
"request": { "mode": "GOAL", "goal": { "id": "goal:quest:dragon-slayer-i" },
             "preferences": { "avoid": ["WILDERNESS"], "riskAversion": 0.5, "weights": {...}, "choices": {...} } }
"request": { "mode": "DISCOVERY", "preferences": { "categories": ["quests", "money"] } }
```

## 7. Timeline: gameplay, failures and the unexpected

Events run in order. After every event that changes state or the request, the Laboratory re-plans through the same `plan(PlanRequest)` the client uses, and records the result.

| Event | Fields | Meaning |
|---|---|---|
| `FOLLOW` | `pick`: `NEXT` / `ALTERNATIVE:k` / `RANDOM_READY` (seeded) / `ACTION:<id>`; `repeat`: n or `UNTIL_GOAL` | Simulated play: perform the recommended (or chosen) action. The outcome comes from the world resolver. |
| `PERFORM` | `action`, `attempts`, `result` (SUCCESS / FAIL / PARTIAL), `reason`, `produced`, `consumed` | The player does something specific, recommended or not. It emits an outcome receipt. |
| `FAIL` | `action`, `reason` (DIED / RAN_OUT / REQUIREMENT_MISSING / ABANDONED / OTHER) | A failed attempt. It emits a failure receipt (SPEC §2.5). |
| `DROP` | `action`, `resource`, `occurred`: true/false, `attempts` | A stochastic outcome, forced for the test. |
| `CHANGE` | `ops`: account ops (§4); `observed`: AUTO / NONE | Any other world change: a level up, items lost on death, coins spent elsewhere, a membership lapse. |
| `INJECT_OBSERVATION` | `facts`: key → evidence | Pathfinder is told something directly, possibly wrong or stale. The world is unchanged. |
| `OBSERVE` | `keys` or `FROM_RECOMMENDATION` | The player looks: facts move from world truth into observations. |
| `GOAL` | `request` | The goal changes, or a switch to/from DISCOVERY. |
| `SWITCH_ACCOUNT` | `account` | The logged-in account changes (isolation testing). |
| `KNOWLEDGE` | `version`, `sha256` | Swap the knowledge version mid-scenario (re-plan, no reuse). |
| `RECEIPT` | raw receipt | Inject a raw receipt (duplicate / mismatched / stale receipt tests). |
| `CHECKPOINT` | `name` | A named point that expectations can target. |

Every event may carry `label` and `note`. `FOLLOW … UNTIL_GOAL` is bounded by `limits.maxTurns`.

## 8. Expectations: what *should* happen

```
{ "id": "no-members-after-lapse", "at": "after:lapse" | "checkpoint:<name>" | "every" | "end",
  "level": "MUST" | "SHOULD" | "MEASURE",
  "assert": <assertion>, "why": "...", "author": "terra" }
```
- **MUST** failures fail the run. A MUST that is never evaluated is a FAIL (S9).
- **SHOULD** failures are quality findings, reported but not blocking.
- **MEASURE** records a value with no pass/fail.

**Assertions** test only observable plan properties:

| Assertion | Example |
|---|---|
| `status` | `{"status": "PREPARING"}` |
| `next` | `{"next": {"kind": "OBSERVE"}}`, `{"next": {"action": "action:shop:..."}}`, `{"next": {"readyNow": true}}` |
| `contains` / `notContains` | `{"notContains": {"where": {"membersOnly": true}}}`, `{"notContains": {"where": {"method": "MARKET"}}}` |
| `feasibility` | `{"feasibility": "PROBABILISTIC"}`, `{"feasibilityNot": "INFEASIBLE"}` |
| `discovery` | `{"discovery": {"readyNow": {"min": 1}, "worthWorkingToward": {"contains": "goal:..."}}}`, `{"discovery": {"readyNow": {"max": 0}}}` |
| `count` | `{"count": {"where": {"kind": "EARN", "status": "READY"}, "max": 1}}` |
| `observation` | `{"observation": {"requests": "membership", "rank": 1}}` |
| `switch` | `{"switch": {"occurred": true, "reasonIncludes": "membership"}}` |
| `reaches` | `{"reaches": {"goal": true, "withinTurns": 60}}` |
| `never` | `{"never": "INVENTED_FACT"}`, `"OSCILLATION"`, `"CROSS_ACCOUNT_LEAK"`, `"INFEASIBLE_WHEN_CUT"` |
| `metric` | `{"metric": "quality.actionableRate"}` (MEASURE only) |
| `all` / `any` / `not` | composition |

**Independence rules:**
- In an INDEPENDENT scenario, `expectations` are written from game knowledge and the scenario's world truth, never from engine output.
- A failing independent expectation is triaged into exactly one of ENGINE_BUG, KNOWLEDGE_BUG, EXPECTATION_BUG or AMBIGUOUS, and the triage is recorded in the run record.
- Only the expectation's author can change it, and the change gets a new revision. The old revision stays runnable.

## 9. Metrics

Every run computes the default set; scenarios may add more. Metrics are measurements, never optimization targets.

| Family | Metric id | Definition |
|---|---|---|
| Recommendation quality | `quality.actionableRate` | share of plan results whose lead is READY or a ranked observation |
| | `quality.invalidRecommendations` | recommended actions whose immediate requirements were not met at the time, checked by the world resolver |
| | `quality.explanationCompleteness` | share of steps with why / missing / how / alternatives where required |
| | `quality.discoveryPrecision` | share of discovery items the expectations accept |
| Adaptability | `adapt.replanLatencyEvents` | events until the plan reflects a change correctly |
| | `adapt.churn` | plan switches per 100 events; `adapt.oscillations` = A→B→A within N events |
| | `adapt.recoveryRate` | failures followed by a viable alternative within K turns |
| | `adapt.observationResolution` | observation requests resolved per request raised |
| Accuracy | `acc.mustPassRate`, `acc.shouldPassRate` | against expectations |
| | `acc.inventedFacts` | must be 0: any plan claim not backed by an observation or knowledge |
| | `acc.falseInfeasible` | INFEASIBLE returned while the search was cut, or when the world shows a route |
| | `acc.goalReached`, `acc.turnsToGoal` | for FOLLOW … UNTIL_GOAL scenarios |
| Performance | `perf.planMs.p50/p95/max`, `perf.nodes.p95/max`, `perf.memoryPeakBytes` | per plan call, with the environment recorded |
| | `perf.budgetExhaustions` | count of INCOMPLETE: SEARCH_BUDGET results |

## 10. Run records and cross-version replay

Every run writes `pathfinder.scenario-run/1`:

```
{ "schema": "pathfinder.scenario-run/1",
  "scenario": {"id", "revision", "sha256"},
  "dependencies": [ {"kind": "fixture" | "knowledge" | "worldModel", "ref", "sha256"} ],
  "engine": {"commit", "version"}, "knowledge": {"version", "sha256"},
  "worldModel": {"id", "version", "sha256"} | null, "seed": 424242,
  "environment": {"jdk", "os", "cpuClass"},
  "result": "PASS" | "FAIL" | "SKIPPED_INCOMPATIBLE" | "ERROR",
  "events": [ {"index", "event", "planSha256", "status", "next", "feasibility", "nodes", "ms", "switchReason",
               "worldLedgerSha256", "observedLedgerSha256"} ],
  "draws": [ {"key", "value", "consumer"} ],
  "expectations": [ {"id", "level", "result", "detail", "triage": null | "..."} ],
  "metrics": { "<id>": value } }
```

**Comparison** (`lab compare runA runB`):
- reports plan hashes that changed per event, metric deltas, and expectations that newly pass or fail;
- the same scenario, seed and knowledge on two engine commits isolates engine change; the same engine on two knowledge versions isolates knowledge change.

**Integrity (S9):**
- A run's `result` is PASS only if every MUST is PASS. `NOT_REACHED` on a MUST makes the run FAIL.
- `SKIPPED_INCOMPATIBLE` is never PASS. Suites report pass, fail, skip and error counts separately.
- A **suite manifest** (`suite.json`: scenario ids, `required: true/false`) defines what must run. A skipped required scenario fails the suite.
- A run with zero evaluated expectations is ERROR, not PASS.

**Regression policy:**
- A new MUST failure blocks a candidate.
- A metric regression beyond its declared tolerance is flagged for review.
- `acc.inventedFacts > 0` or any `never` violation always blocks.

## 11. Laboratory commands (headless first, M1)

```
lab validate <scenario|dir>           # schema + ops + knowledge references
lab run <scenario|dir> [--engine <commit>] [--knowledge <ver>] [--out runs/]
lab inspect <run> [--event n]         # plan, AND/OR graph, rejected alternatives, ledger, budget, switch reason
lab compare <runA> <runB>
lab record --from <session> --to scenarios/regression/   # session -> permanent scenario
lab suite <tag|dir> --report          # aggregate metrics across scenarios
```
A visual inspector comes after M2 and reads the same run records. It is not production UI.

## 12. Validation (`lab validate`; reference implementation `tools/validate_scenarios.py`)

1. **Schema:** JSON Schema 2020-12 (`scenario.schema.json`). Assertions are typed (§8 grammar); unknown keys are rejected at every level.
2. **Evidence consistency:**
   - VERIFIED_ZERO holds exactly 0.
   - VERIFIED_ABSENT, UNKNOWN, UNAVAILABLE and NOT_APPLICABLE hold no value.
   - VERIFIED and STALE hold one.
   - STALE needs `observedAt`.
   - Values must fit the fact key: quantities and coins are non-negative integers, skills are XP 0–200,000,000, quest states come from the enum.
3. **Account contradictions:**
   - A fact set both ways in one account (for example VERIFIED_ABSENT and a positive quantity) is rejected.
   - A COMPLETE coverage scope cannot have UNKNOWN facts inside it.
   - Ops that drive a quantity or coins below zero are rejected.
4. **References:**
   - Every `at` target exists (an event label or checkpoint).
   - Every account a scenario uses is defined.
   - Expectation and event labels are unique.
   - `start.account` exists.
5. **Pins (S7):** every external fixture `sha256` matches its file; `KNOWLEDGE` events have `sha256`; MODEL scenarios pin the model hash.
6. **Must-fail corpus:** `scenarios/invalid/*.json` each declare the error they must raise (`"_expectError"`). The validator fails if any of them validates, or fails for a different reason.

## 13. Open items for review

- Is `RANDOM_READY` (a seeded choice among READY steps) enough to model real player variance, or do we need behaviour profiles (cautious, impatient, ignores observations)? Proposed: behaviour profiles as named, versioned policies in v2.
- Who owns world-model versioning and hash pinning: Feral Labs, or the independent simulator owner (ENGINE-003)?
- Tolerances per metric for the regression policy are to be set after the first M2 baseline.
