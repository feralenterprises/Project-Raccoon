# PF-ENGINE-SPEC-001: Pathfinder intelligence engine architecture

Status: **DRAFT v0.1, not frozen.** Research B (#5) architecture specification only. No implementation is authorized until it passes independent review.
Owner-approved direction: 2026-11-28. Reference prototype: `research/pathfinder-ds1-001` @ `3099aceb`. Coordination input: ENGINE-003 simulator contract request (#5, 2026-11-28).

## 0. Acceptance criterion

> **Adding a new OSRS goal requires adding knowledge, not writing new planning logic.**

This is enforced, not just intended:
- **K1.** No goal-specific identifiers (quest names, item ids, NPC names, stage ids) may appear in engine source. An automated scan fails the build if they do.
- **K2.** After the schema freeze (§9), each new goal ships as a knowledge-only diff. The CI check verifies that no engine file changed.
- **K3.** Stopgap fixes are forbidden. If a goal needs a special case, either the schema gains a general concept (re-opening review), or the goal waits.

## 1. Scope

In scope: one deterministic planning authority for any goal expressible in the knowledge base. The UI, RuneLite capture and LLMs are consumers. An LLM never makes authoritative gameplay decisions.

Non-goals for v1: real-time combat simulation (Outfitter owns gear and damage per second); group storage; any live market feed beyond supplied price observations.

## 2. Core model

Everything is **state + actions**. "Training", "acquisition", "economic" and "readiness" are kinds of action plus one ranking function, not separate engines.

### 2.1 Observations and account state

- **Fact**: a key plus evidence. Keys include: skill XP, item quantity by native id and location coverage, quest state, quest stage, unlock flag, membership, current world, account type, coins.
- **Evidence states** (shared with Raccoon fixtures): VERIFIED, VERIFIED_ZERO, VERIFIED_ABSENT, STALE (needs `observedAt`), UNKNOWN, UNAVAILABLE, NOT_APPLICABLE.
- **Coverage rule**: absence is provable only under COMPLETE coverage of that scope.
- **Monotonic facts** are flagged in knowledge: quest completion, and stages within a quest. A stale "complete" remains true. Non-monotonic facts become uncertain when stale (for example, membership may lapse).
- **Observations are scoped and revisioned**: scope, revision and source, as ENGINE-003 requires.

### 2.2 Two ledgers, never mixed

| Ledger | Holds | Written by |
|---|---|---|
| **Observed** | What the account has | Observations and outcome receipts only |
| **Projected** | What the plan expects | The planner's forward pass |

Forecasts, including expected drops, never update the observed ledger.

### 2.3 Action record (the knowledge unit)

```
action:
  id, kind (QUEST | QUEST_STAGE | TRAIN | GATHER | MAKE | SHOP | SERVICE | SPAWN | KILL | MONEY | TRAVEL | OBSERVE)
  provenance: [{url, revision, retrievedOn}]      # required; no source = record rejected
  restrictions: accountTypes, membersOnly, wilderness, partnerRequired, region access
  requires: [predicate]        # immediate, checked before starting
  requiresDuring: [predicate]  # needed partway (e.g. a boostable later skill)
  consumes: [{resource, qty}]
  produces: [{resource, outcome}]
     outcome: FIXED(qty) | CHANCE(p per attempt, source) | RANGE(min,max) | XP_FORMULA(...)
  repeatable: once | per attempt
  duration: {model: PER_ATTEMPT | PER_UNIT | FIXED | UNKNOWN, range, source}
  risk: tags (PvP, death, item loss), each with source
  monotonicEffects: facts this action makes permanently true
```

- **Predicates**: `level(skill) >= n [boostable]`, `item(id) >= n [location]`, `quest(q) = state`, `stage(q, s)`, `unlock(u)`, `qp >= n`, `members`, `accountType in {...}`, plus `all` / `any` / `not`.
- **Side benefits are derived, never hand-written.** "This quest's XP helps your Smithing gap" is computed from `produces` against open gaps.
- **Unknown is a value.** Any missing number (rate, duration, price) is UNKNOWN. It propagates as UNKNOWN cost, never as a default.

### 2.4 Goal

A goal is a predicate over state (for example `quest(DS1)=COMPLETE`, `item(bowfa)>=1`, `level(Construction)>=99`), plus player constraints (avoid Wilderness, partner quests and so on) and preference weights.

## 3. Planner

### 3.1 Algorithm: bounded goal regression, then a forward ledger check

1. **Regress.** For each unmet predicate, find the actions that produce it (OR), then expand those actions' `requires` (AND). This builds an AND/OR graph over predicates.
2. **Select.** Choose a producer per OR node by the ranking in §3.4. Keep the runner-ups as alternatives.
3. **Linearize.** Topologically order the chosen actions. Only satisfied requirements may precede.
4. **Forward check.** Replay the sequence through the projected ledger from the observed state:
   - Every `consumes` must be covered at that moment. Overdraws are rejected and trigger order repair or re-selection.
   - Quantities for repeatable actions come from the need (`ceil(need / yield)`, or the XP table).
5. **Classify** feasibility (§4) and build the explanation (§6).

### 3.2 Bounds (mandatory, all deterministic)

| Guard | Rule |
|---|---|
| Cycle | A predicate already on the current expansion path cannot be expanded again. This generalizes the Crandor-planks case: an action whose requirements need its own products is never chosen. |
| Depth | Maximum regression depth (configurable, default to be set from DS1/Bowfa measurements). |
| Node budget | A maximum node count per plan call, counted in nodes, not wall-clock time, so results are reproducible. |
| Memo | Subgoal results are cached by (predicate, hash of relevant facts). Repeated subgoals are solved once. |
| Fan-out | Producers per OR node are capped. The top-k are ranked by a cheap admissible estimate first. |
| Exhaustion | Return the best partial plan marked `INCOMPLETE: SEARCH_BUDGET` with the open predicates listed. Never a guess. |

A CPU budget is measured and pinned as a test (§8). A worst-case fixture must finish within budget.

### 3.3 Quantities and rates

XP needs are solved from the XP table. Training is chosen per level band: a method becomes available at its level, and the plan may switch methods as levels unlock (the 99 Thieving case). A method's rate comes from the knowledge record with a range and source; otherwise its duration is UNKNOWN.

### 3.4 Ranking: one function

Plans are compared lexicographically:

1. **Feasibility class**: GUARANTEED > PROBABILISTIC > CONDITIONAL.
2. **Hard player constraints**: violators are excluded, not penalized.
3. **Expected cost**: time plus weighted risk plus weighted coins, using only known values.
4. **Count of UNKNOWN cost terms**: fewer is better.
5. **Stable tie-break**: by id.

Player preferences adjust the weights. Nothing else does, and in particular nothing is tuned to simulation scores.

## 4. Feasibility (guaranteed vs probabilistic)

| Class | Meaning |
|---|---|
| **GUARANTEED** | Every step has deterministic outcomes and every requirement is satisfied by evidence or by earlier deterministic steps. |
| **PROBABILISTIC** | At least one step depends on a CHANCE outcome. Reported with expected attempts and P50/P90/P99 attempts (from the source rate), plus cost ranges. Every later step that depends on it is marked `contingent-on: <step>` and is never treated as owned. |
| **CONDITIONAL** | Depends on UNKNOWN facts. Lists exactly which observations would resolve it. |
| **INFEASIBLE** | Lists the blockers. Alternatives are listed if any exist. |

Two separate questions are always answered separately, per ENGINE-003:
- **Immediate readiness**: can the next action start now, with its immediate requirements met?
- **Route feasibility**: can the whole route complete, and in which class?

An action can be immediately ready while its downstream route is CONDITIONAL.

## 5. Adaptation (foundational, not a later phase)

- **A1. Pure function.** `plan(knowledge, observedState, preferences, previousPlan?) → Plan`. The engine keeps no hidden state. Every change (level up, item gained, death, goal change) becomes a new observed state and a re-plan. Events only trigger it.
- **A2. Cheap re-plan.** The memo is keyed on relevant facts, so only subgoals touched by a changed fact are recomputed.
- **A3. Stability.**
  - The previous plan's current step is kept unless it became infeasible, or a new plan is better by a configured margin in the same or a better feasibility class.
  - Every switch states its reason.
  - A test asserts no oscillation between two plans across alternating small XP gains.
- **A4. Outcome receipts** (ENGINE-003 shape): action id, attempt id, before/after balances, consumed resources, observed rewards, failure reason. Receipts update only the observed ledger, and duplicate attempt ids are rejected.
- **A5. Recovery.**
  - A failed attempt is evidence. Repeated failure of a method lowers it in the ranking by an evidenced reason (for example "died: readiness gap"). It is never silently retried forever.
  - Depletion (coins, supplies) triggers re-selection, including money-making actions sized to the shortfall only.
  - The plan's "stop condition" for repeatable actions is explicit.
- **A6. Probabilistic resolution.** A drop changes the plan only when observed. While unresolved, the plan shows the attempt count so far against the expected value and P90.
- **A7. Goal change** discards the plan but keeps the memo where it is still valid.

## 6. Explanation

Every recommendation's text is generated from the plan trace:
- **why**: which goal predicate it serves, through which chain;
- **missing**: the open predicates with gaps;
- **how**: the chosen producer;
- **alternatives**: the runner-ups with the reasons they lost;
- **confidence**: from evidence and feasibility class.

No hand-written explanation text lives outside knowledge records.

## 7. Knowledge pipeline

- Each record is created from a Wiki page revision, reviewed, and stored with its provenance. A record without a source is rejected.
- A rights inventory is kept per record: whether the value is a factual game value or derived content, plus attribution, licence and modification notes (Solis finding, #5).
- **No scaling of the knowledge base before licensing clearance.** The licence's share-alike term may apply to a published catalog.
- Validation: schema checks, referential integrity (every referenced id exists), cycle report, and a "producers exist" report (every required resource has at least one producer, or is flagged).

## 8. Verification

- **Property tests**, over the whole knowledge base and fixtures:
  - deterministic output;
  - no cycles chosen;
  - budget respected;
  - no projected overdraw;
  - GUARANTEED plans contain no CHANCE steps;
  - the observed ledger is never written by forecasts;
  - UNKNOWN never becomes a number;
  - every BLOCKED step lists what is missing.
- **K1/K2 checks**: an identifier scan, plus an engine-unchanged diff for each goal added after the freeze.
- **DS1 parity**: the engine reproduces the reference prototype's plans for its fixtures, with documented, reviewed deviations. The prototype is the oracle; its DS1-specific code is not ported.
- **Bowfa fixtures**: Ironman with Song of the Elves complete vs not complete; seed not yet dropped vs dropped; partial resources.
- **ENGINE-003 adversarial fixtures**: an eligible action with unknown downstream steps; an unknown immediate requirement; a failed action followed by depletion or changed evidence.
- **Performance**: a pinned worst-case fixture within the node budget, with the measured CPU time recorded.
- **Independent evaluation**: a separate simulator owner, using **its own world truth**, not this knowledge base, so the engine cannot grade itself. Paired seeds, action receipts and a frozen comparison cohort. Native playtest only after independent clearance.

## 9. Milestones and gates

| M | Deliverable | Gate |
|---|---|---|
| M0 | This spec | Independent review (Solis); owner approval to implement |
| M1 | Core types, ledgers, action schema; DS1 knowledge ported | Review: schema handles DS1 with no DS1 code |
| M2 | Planner (bounds, forward check, ranking, explanation, adaptation A1–A7) | DS1 parity plus property tests, independently re-run |
| M3 | Bowfa knowledge (needs new research) | Schema gains only general concepts. **Schema freeze review happens here, not before.** |
| M4 | 99 Construction, 99 Thieving | **Knowledge-only diffs (K2 proven)** |
| M5 | Ingestion pipeline and rights inventory | Licensing cleared |
| M6 | Independent simulation, then native playtest | Simulator owner sign-off, then owner playtest |

## 10. Open items

- Bowfa facts (items, drop chances, skill and quest gates) are not yet researched. The spec states no numbers for them.
- Reconcile with FERAL-PF-ARCH-001 (private owner handback, not visible to this author).
- Nominate the simulator owner (ENGINE-003).
- Default depth and node budgets to be set from M2 measurements, then pinned.
