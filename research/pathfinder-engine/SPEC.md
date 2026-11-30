# PF-ENGINE-SPEC-001: Pathfinder intelligence engine architecture

Status: **DRAFT v0.4, not frozen.** Research B (#5) architecture specification only. No implementation is authorized until it passes independent review.
Owner-approved direction: 2026-11-28. Reference prototype: `research/pathfinder-ds1-001` @ `3099aceb`. Coordination input: ENGINE-003 simulator contract request (#5, 2026-11-28).

Crew: Claude 1 (architecture and implementation) · Bandit (independent simulation) · Terra (independent audit) · Solis (coordination and evidence review).

### v0.2 changes (independent review of v0.1 @ `fc598744`: REVISE)

| Pri | Finding | Resolution |
|---|---|---|
| P0 | Planner interface had no goal input | §3.0: `PlanRequest` with a required goal (GOAL mode) or explicit DISCOVERY mode |
| P0 | Unknown costs could rank a route higher | §3.4: an unknown cost term is never cheaper than a known one (R-UNK) |
| P0 | Cached subgoals ignored competing resource use | §3.1 step 4 and §3.2: memo entries carry resource footprints; joint ledger check with bounded backtracking (R-RES) |
| P0 | Unknown membership treated as members | §2.1 restrictive-default rule plus mandatory regression R-MEM. Confirmed in Burrow (`ProgressionAdvisor`, `PrePotRoutine` test `world != FREE`); the DS1 prototype already enforces it (MEM-02) |
| P1 | Guaranteed always outranked probabilistic | §3.4: certainty becomes a risk term in one comparable score, not a lexicographic tier |
| P1 | Only a simple per-attempt drop chance | §2.3: drop model with multiple drops, exclusive tables, guaranteed thresholds and state-dependent rates |
| P1 | Continuous re-planning vs RuneLite performance | §5.2: background thread, coalescing, cancellation, bounded memory, measured budgets |
| P1 | Failure evidence not persistent | §2.5: account-scoped failure history with explicit recovery rules |
| Add | Players without a goal | §6: DISCOVERY mode, knowledge-only opportunity ranking |

### v0.3 changes (Solis review of v0.2 @ `1d4928a4`: verified; four further requirements; Laboratory added by owner)

| Requirement | Resolution |
|---|---|
| Evidence recovery | §2.6: missing facts produce ranked observation actions that guide the player; partial progress continues (R-OBS) |
| Account isolation | §5.3: every plan, memo entry, receipt and failure record is keyed by account and knowledge version (R-ISO) |
| Search exhaustion | §3.2: INFEASIBLE only with a complete proof; any budget cut means INCOMPLETE (R-EXH) |
| Discovery quality | §6: never pad the list; no verified candidate gives observation guidance, not forced picks (R-DISC) |
| Laboratory | §10: standalone Pathfinder Intelligence Laboratory, built in M1 |

### v0.4 changes (owner, 2026-11-28)

| Change | Resolution |
|---|---|
| Discovery must still suggest worthwhile long-term goals | §6: two lanes, **Ready Now** and **Worth Working Toward** |
| Laboratory is the permanent development and testing environment | §10 rewritten; scenario format PF-SCENARIO-001 (`SCENARIO.md`, schemas, examples) |

## 0. Acceptance criterion

> **Adding a new OSRS goal requires adding knowledge, not writing new planning logic.**

This is enforced, not just intended:
- **K1.** No goal-specific identifiers (quest names, item ids, NPC names, stage ids) may appear in engine source. An automated scan fails the build if they do.
- **K2.** After the schema freeze (§9), each new goal ships as a knowledge-only diff. The CI check verifies that no engine file changed.
- **K3.** Stopgap fixes are forbidden. If a goal needs a special case, either the schema gains a general concept (re-opening review), or the goal waits.

## 1. Scope

In scope: one deterministic planning authority with two modes. GOAL mode plans toward a player-selected goal expressible in the knowledge base. DISCOVERY mode recommends worthwhile goals when none is selected (§6). The UI, RuneLite capture and LLMs are consumers. An LLM never makes authoritative gameplay decisions.

Non-goals for v1: real-time combat simulation (Outfitter owns gear and damage per second); group storage; any live market feed beyond supplied price observations.

## 2. Core model

Everything is **state + actions**. "Training", "acquisition", "economic" and "readiness" are kinds of action plus one ranking function, not separate engines.

### 2.1 Observations and account state

- **Fact**: a key plus evidence. Keys include: skill XP, item quantity by native id and location coverage, quest state, quest stage, unlock flag, membership, current world, account type, coins.
- **Evidence states** (shared with Raccoon fixtures): VERIFIED, VERIFIED_ZERO, VERIFIED_ABSENT, STALE (needs `observedAt`), UNKNOWN, UNAVAILABLE, NOT_APPLICABLE.
- **Coverage rule**: absence is provable only under COMPLETE coverage of that scope.
- **Restrictive default (R-MEM, mandatory).** When membership or account type is UNKNOWN or stale, every *default* choice must be valid under the most restrictive reading: free-to-play, and Ironman for acquisition. Less restrictive options appear only as alternatives conditional on the missing fact, with the observation that would unlock them. The engine never makes a check like `world != FREE` that turns UNKNOWN into permission.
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
     outcome: FIXED(qty) | RANGE(min,max) | XP_FORMULA(...) | DROP(dropModel)
  repeatable: once | per attempt
  duration: {model: PER_ATTEMPT | PER_UNIT | FIXED | UNKNOWN, range, source}
  risk: tags (PvP, death, item loss), each with source
  monotonicEffects: facts this action makes permanently true
```

- **Drop model** (§4 uses this):
  ```
  dropModel:
    rolls: [ { table: INDEPENDENT | EXCLUSIVE_ONE_OF,
               entries: [{resource, qty | range, rate | rateBy}] } ]   # several drops per attempt
    rateBy: [{when: predicate, rate}]      # the rate changes with state (method, quest, unlock, KC band)
    guarantee: {afterAttempts n | onAttemptsSinceLast n, resource}   # pity or threshold, if sourced
    duplicateRule: NONE | REROLL | DROPS_OTHER   # behaviour when the item is already owned, if sourced
    source per field; any unsourced field = UNKNOWN (the action's outcome becomes UNKNOWN, never assumed)
  ```
  Attempt-count distributions come from the model exactly (convolution over the rolls, with the threshold truncating the tail), not from a single averaged rate.
- **Predicates**: `level(skill) >= n [boostable]`, `item(id) >= n [location]`, `quest(q) = state`, `stage(q, s)`, `unlock(u)`, `qp >= n`, `members`, `accountType in {...}`, plus `all` / `any` / `not`.
- **Side benefits are derived, never hand-written.** "This quest's XP helps your Smithing gap" is computed from `produces` against open gaps.
- **Unknown is a value.** Any missing number (rate, duration, price) is UNKNOWN. It propagates as UNKNOWN cost, never as a default.

### 2.4 Goal

A goal is a predicate over state (for example `quest(DS1)=COMPLETE`, `item(bowfa)>=1`, `level(Construction)>=99`), plus player constraints (avoid Wilderness, partner quests and so on) and preference weights.

### 2.5 Failure history (account-scoped, persistent)

- Stored per account and isolated like every other account fact. It is the outcome receipts (§5 A4) where `failureReason` is set: action id, attempt id, time, reason category (DIED, RAN_OUT, REQUIREMENT_MISSING, ABANDONED, OTHER), and the facts at the time.
- **Recovery rules** (all in the engine, generic):
  - **F1.** A failure is evidence about a *state*, not a permanent ban. A method is marked "failed at state S".
  - **F2.** Two or more failures of the same action and reason category in comparable states lower its ranking and surface the readiness gap. For DIED, the gap is the readiness predicates in knowledge.
  - **F3.** A relevant change in state (a level gained, gear or supplies changed) clears the penalty for that action, and the reason is stated.
  - **F4.** RAN_OUT triggers re-selection for the depleted resource, including money making sized to the shortfall only.
  - **F5.** Never retry the same failing step unchanged more than once without saying why.
- Retention is bounded (per-action cap), and the player can clear it.

### 2.6 Evidence recovery (missing information is guidance, not a dead end)

- **E1.** Every UNKNOWN fact that a decision depends on generates an **OBSERVE action**. It is knowledge, like any other action: the fact keys it reveals, and *how* the player reveals it (open the bank, open the quest list, check a skill, visit a shop). It is generic in the engine and specific only in knowledge.
- **E2.** Observations are ranked by **value of information**: how many pending decisions they resolve, and how much the best plan could change. The plan leads with the single most valuable one and states why it matters.
- **E3.** Unknowns never freeze the whole plan. Steps that do not depend on the missing fact stay actionable, so the player can keep progressing while the fact is still unobserved.
- **E4.** A requested observation that stays unresolved is shown once, as "waiting on: X". It is not re-raised as a fresh blocker on every re-plan. It escalates only if it becomes the only thing blocking all progress.
- **E5. Metric.** "Actionable rate" = the share of plan results whose lead recommendation is a READY action or a ranked observation. It is tracked in the Laboratory and in simulation, and is not a tuning target. (Solis reports an earlier SIM-006 figure of 1.7% actionable recommendations. Not yet verified against the run artifact; it is the motivating case for E1–E4.)

## 3. Planner

### 3.0 Interface

```
plan(PlanRequest) -> PlanResult
PlanRequest:
  mode: GOAL | DISCOVERY                       # required
  goal: predicate + constraints                # required when mode = GOAL; rejected when DISCOVERY
  knowledgeVersion: id + hash                  # required; plans are reproducible per version
  observedState: facts with evidence           # required
  preferences: weights, hard constraints, riskAversion
  failureHistory: §2.5
  previousPlan: optional (stability, §5 A3)
  budget: nodes, memoryCap                     # defaults pinned by test
```
A missing goal in GOAL mode is a request error, never "plan something".

### 3.1 Algorithm: bounded goal regression, then a forward ledger check

1. **Regress.** For each unmet predicate, find the actions that produce it (OR), then expand those actions' `requires` (AND). This builds an AND/OR graph over predicates.
2. **Select.** Choose a producer per OR node by the ranking in §3.4. Keep the runner-ups as alternatives.
3. **Linearize.** Topologically order the chosen actions. Only satisfied requirements may precede.
4. **Joint resource check (R-RES).** Subgoals solved separately can claim the same coins, items or inventory. Every chosen sub-plan carries its **resource footprint**: what it consumes and when. Combining sub-plans sums the footprints against the observed ledger *before* accepting the combination. On a conflict, the engine:
   - backtracks to the cheapest alternative producer for one of the conflicting subgoals, in a fixed order, within the node budget; or
   - adds a producer for the shortfall, such as a money-making or gathering action; or
   - reports INFEASIBLE / INCOMPLETE naming the contested resource.
5. **Forward check.** Replay the sequence through the projected ledger from the observed state:
   - Every `consumes` must be covered at that moment. Overdraws are rejected and trigger order repair or re-selection.
   - Quantities for repeatable actions come from the need (`ceil(need / yield)`, or the XP table).
6. **Classify** feasibility (§4) and build the explanation (§7).

### 3.2 Bounds (mandatory, all deterministic)

| Guard | Rule |
|---|---|
| Cycle | A predicate already on the current expansion path cannot be expanded again. This generalizes the Crandor-planks case: an action whose requirements need its own products is never chosen. |
| Depth | Maximum regression depth (configurable, default to be set from DS1/Bowfa measurements). |
| Node budget | A maximum node count per plan call, counted in nodes, not wall-clock time, so results are reproducible. |
| Memo | Subgoal results are cached by (predicate, hash of relevant facts) **with their resource footprint**. A cached result is reused only if its footprint still fits the remaining ledger at that point; otherwise it is re-solved. The memo is capped in entries and bytes, with least-recently-used eviction. |
| Fan-out | Producers per OR node are capped. The top-k are ranked by a cheap admissible estimate first. |
| Exhaustion (R-EXH) | Every search records whether *any* branch was cut by depth, node budget, fan-out cap or cancellation. **INFEASIBLE is returned only when nothing was cut:** every producer of a blocking predicate was examined and failed for a stated reason. If anything was cut, the result is `INCOMPLETE: SEARCH_BUDGET` with the open predicates and the cut branches listed, and the UI says "not found yet", never "impossible". |

A CPU budget is measured and pinned as a test (§8). A worst-case fixture must finish within budget.

### 3.3 Quantities and rates

XP needs are solved from the XP table. Training is chosen per level band: a method becomes available at its level, and the plan may switch methods as levels unlock (the 99 Thieving case). A method's rate comes from the knowledge record with a range and source; otherwise its duration is UNKNOWN.

### 3.4 Ranking: one function

1. **Exclude** plans that break hard player constraints, and INFEASIBLE plans.
2. **Score** each remaining plan on one comparable scale:
   `score = E[cost] + riskAversion × (P90[cost] − E[cost]) + Σ weighted risk tags`
   - Cost is time plus weighted coins.
   - A guaranteed plan has P90 equal to E, so certainty is rewarded through the risk term, not a tier. A 1-in-10 drop route can therefore beat a much longer guaranteed grind, and a 1-in-5,000 route will not.
   - `riskAversion` comes from preferences (default to be pinned, moderate).
3. **Unknown is never rewarded (R-UNK).**
   - A cost term with a sourced range uses the pessimistic bound in E and P90.
   - A term with no bound makes the plan's cost UNKNOWN. An UNKNOWN-cost plan can never be chosen over a feasible plan of known cost for the same goal. It is shown as an alternative ("cost unknown: <terms>").
   - It is chosen only when no known-cost plan exists, and is then labelled so.
   - Every comparison treats "unknown" as worse than any known value, never as zero.
4. **CONDITIONAL plans** rank below non-conditional plans of comparable score, and always list the observations that would resolve them.
5. **Stable tie-break**: by id.

Player preferences adjust the weights. Nothing else does, and in particular nothing is tuned to simulation scores.

## 4. Feasibility (guaranteed vs probabilistic)

| Class | Meaning |
|---|---|
| **GUARANTEED** | Every step has deterministic outcomes and every requirement is satisfied by evidence or by earlier deterministic steps. |
| **PROBABILISTIC** | At least one step depends on a DROP outcome. Reported with expected attempts and P50/P90/P99 attempts computed from the full drop model (several drops, state-dependent rates, thresholds), plus cost ranges. Every later step that depends on it is marked `contingent-on: <step>` and is never treated as owned. |
| **CONDITIONAL** | Depends on UNKNOWN facts. Lists exactly which observations would resolve it. |
| **INFEASIBLE** | Lists the blockers. Alternatives are listed if any exist. |

Two separate questions are always answered separately, per ENGINE-003:
- **Immediate readiness**: can the next action start now, with its immediate requirements met?
- **Route feasibility**: can the whole route complete, and in which class?

An action can be immediately ready while its downstream route is CONDITIONAL.

## 5. Adaptation (foundational, not a later phase)

- **A1. Pure function.** `plan(PlanRequest) → PlanResult` (§3.0), with the goal, knowledge version, observed state, preferences, failure history and optional previous plan all passed in. The engine keeps no hidden state. Every change (level up, item gained, death, goal change) becomes a new observed state and a re-plan. Events only trigger it.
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

### 5.2 Runtime constraints (RuneLite)

- **Off the client thread.** Planning never runs on the game or UI thread; results are published to the UI as immutable snapshots.
- **Coalescing.** State-change events within a window, for example an XP drop on every action, merge into one re-plan. The window and the triggering fact classes come from knowledge-free engine configuration.
- **Cancellation.** Each re-plan carries a generation number. A newer state cancels older in-flight work, and stale results are discarded, never shown.
- **Bounded resources.** Per call: node budget (§3.2), memory cap, memo cap. Results that exceed them return INCOMPLETE, never block.
- **Measured.** CPU time per plan call and memory peak on the pinned worst-case fixture are recorded per milestone. The thresholds are set at M2 and enforced by test.

### 5.3 Account isolation (R-ISO)

- Every plan, memo entry, receipt, failure record and observation carries an **account key** (stable, non-identifying, per profile) plus the knowledge version.
- Caches are partitioned by account. An account switch or logout drops in-memory plans and memo for the previous account, and in-flight work is cancelled (§5.2 generation).
- A receipt or observation whose account key does not match the request, or whose generation is older than the latest applied state, is rejected and logged, never applied.
- A plan made under knowledge version V is never reused under V′; it is re-planned.
- Persistence follows the existing per-account isolation rules. No account data leaves the client.

## 6. Discovery mode (no goal selected)

The player does not have to know what they want, and beginners especially won't. DISCOVERY uses the same engine and the same knowledge. There are no hand-made lists (K1 applies).

1. **Candidates**: all goal records in the knowledge base that are not yet satisfied and not excluded by hard constraints.
2. **Prefilter**: a cheap admissible cost estimate per candidate; keep the top N (N pinned by test).
3. **Plan** each survivor in GOAL mode with a reduced per-candidate node budget.
4. **Value**, derived from knowledge, never hand-assigned per goal:
   - what completing it unlocks, as a graph measure of how many other goals and actions become reachable or cheaper;
   - its direct rewards;
   - the player's preference categories.
5. **Two lanes**, ranked separately, each with up to 5 entries and **never padded**:

| Lane | Admission (all required) | Shows |
|---|---|---|
| **Ready Now** | Immediate readiness verified (first action READY on evidence); route GUARANTEED or PROBABILISTIC with known cost | why it's worth it *for this account*, the first step, feasibility class, cost |
| **Worth Working Toward** | High value from §6.4; goal knowledge sourced; route is not INFEASIBLE (it may be long, PROBABILISTIC, or CONDITIONAL on observable facts) | why it's worth aiming for, the main gaps (levels, quests, items), how far away it is with honest uncertainty, the first step that moves toward it, and for CONDITIONAL routes the observation that would settle it |

   - Worth Working Toward is ranked by value first and distance second. A goal may appear there long before the player can start it; that is the point of the lane.
   - Neither lane presents an unknown as known. A Worth Working Toward entry built on unknowns says so and leads with the deciding observation.
   - INCOMPLETE (search budget) candidates appear only in Worth Working Toward, labelled "route not fully explored", never as impossible.
6. **Empty lanes are allowed.** If Ready Now has no verified candidate, it says so, and the top observations (§2.6) that would unlock candidates are shown. Worth Working Toward still shows long-term goals if any qualify.
7. **Selecting** an entry from either lane switches to GOAL mode with that goal.

Same correctness rules throughout: unknown is never rewarded, restrictive defaults apply, and results are deterministic per state.

## 7. Explanation

Every recommendation's text is generated from the plan trace:
- **why**: which goal predicate it serves, through which chain;
- **missing**: the open predicates with gaps;
- **how**: the chosen producer;
- **alternatives**: the runner-ups with the reasons they lost;
- **confidence**: from evidence and feasibility class.

No hand-written explanation text lives outside knowledge records.

## 8. Knowledge pipeline

- Each record is created from a Wiki page revision, reviewed, and stored with its provenance. A record without a source is rejected.
- A rights inventory is kept per record: whether the value is a factual game value or derived content, plus attribution, licence and modification notes (Solis finding, #5).
- **No scaling of the knowledge base before licensing clearance.** The licence's share-alike term may apply to a published catalog.
- Validation: schema checks, referential integrity (every referenced id exists), cycle report, and a "producers exist" report (every required resource has at least one producer, or is flagged).

## 9. Verification

- **Property tests**, over the whole knowledge base and fixtures:
  - deterministic output;
  - no cycles chosen;
  - budget respected;
  - no projected overdraw;
  - GUARANTEED plans contain no CHANCE steps;
  - the observed ledger is never written by forecasts;
  - UNKNOWN never becomes a number;
  - every BLOCKED step lists what is missing.
- **Mandatory review regressions** (must exist before M2 passes):
  - **R-GOAL**: a GOAL request without a goal is rejected.
  - **R-UNK**: an unknown-cost route never beats a known feasible route, including a case where the unknown route's known part is cheaper.
  - **R-RES**: two subgoals competing for the same coins or items are caught and resolved by backtracking, including with a warm memo.
  - **R-MEM**: unknown or stale membership never defaults to members content; the same holds for an unknown account type and market routes.
  - **R-PROB**: a short-odds drop route can outrank a long guaranteed route, and a long-odds one cannot. A threshold or pity rule truncates the P99.
  - **R-FAIL**: repeated failure shifts the ranking and states the reason; a relevant state change clears it.
  - **R-PERF**: a burst of events gives one re-plan; a cancelled generation is never published; the memory cap is respected.
  - **R-DISC**: discovery is deterministic and contains no goal-specific engine code. An account with nothing verifiably ready gets an empty Ready Now lane plus observations, never padding. Worth Working Toward still lists qualifying long-term goals, with gaps and the deciding observations. A goal not yet startable never appears in Ready Now.
  - **R-OBS**: an unknown blocking fact yields a ranked observation with instructions; independent steps stay READY; an unresolved observation is not re-raised as a new blocker on every re-plan.
  - **R-ISO**: alternating two accounts never leaks a plan, memo entry, receipt or failure record across them; a mismatched or stale receipt is rejected.
  - **R-EXH**: a goal whose search hits the budget is INCOMPLETE, never INFEASIBLE; a genuinely impossible fixture (all producers fail, nothing cut) is INFEASIBLE.
- **K1/K2 checks**: an identifier scan, plus an engine-unchanged diff for each goal added after the freeze.
- **DS1 parity**: the engine reproduces the reference prototype's plans for its fixtures, with documented, reviewed deviations. The prototype is the oracle; its DS1-specific code is not ported.
- **Bowfa fixtures**: Ironman with Song of the Elves complete vs not complete; seed not yet dropped vs dropped; partial resources.
- **ENGINE-003 adversarial fixtures**: an eligible action with unknown downstream steps; an unknown immediate requirement; a failed action followed by depletion or changed evidence.
- **Performance**: a pinned worst-case fixture within the node budget, with the measured CPU time recorded.
- **Independent evaluation**: a separate simulator owner, using **its own world truth**, not this knowledge base, so the engine cannot grade itself. Paired seeds, action receipts and a frozen comparison cohort. Native playtest only after independent clearance.

## 10. Pathfinder Intelligence Laboratory (permanent environment)

The Laboratory is the engine's **permanent** development and testing environment, not a temporary validation harness. It runs with no RuneLite and no game client. Every engine and knowledge change is developed, inspected and proven in it, for as long as the engine exists.

Its unit of work is the **scenario** (PF-SCENARIO-001, `SCENARIO.md`): a versioned, deterministic file holding an account at any progression stage, a goal (or discovery), a timeline of play, failures and unexpected events, independent expectations, and the metrics to record.

| Capability | How |
|---|---|
| Custom accounts at any stage | base fixtures + deterministic ops (levels, quests, items, coins, coverage, staleness) |
| Arbitrary goals and goal changes | start request + `GOAL` events, including switches to/from DISCOVERY |
| Simulated play, failures, the unexpected | `FOLLOW` (scripted or seeded choice), `PERFORM`, `FAIL`, `DROP`, `CHANGE`, `OBSERVE`, `SWITCH_ACCOUNT`, `KNOWLEDGE`, `RECEIPT` |
| Independent expected outcomes | INDEPENDENT scenarios with author-owned expectations and a world-truth/world-model separate from engine knowledge; triage on failure |
| Identical replay across versions | pinned scenario, engine commit, knowledge hash, world-model hash and seed; run records and `lab compare` |
| Quality, adaptability, accuracy, performance | the default metric families in SCENARIO §9; regression policy in SCENARIO §10 |

- **Inspector:** the chosen plan and feasibility class; the AND/OR graph explored; rejected alternatives with reasons; the ledger per step; budget used and cut branches; observations and their value; plan diffs with switch reasons.
- **Record → regression:** any session can be saved as a permanent scenario. A bug found in the Laboratory becomes a scenario before it is fixed.
- **Suites grow forever:** `core`, `regression`, `terra`, `feral-labs`, `owner`. Old scenario revisions stay runnable; schema changes migrate by tool.
- **Build order:** headless runner and validator in M1 (the M1 proof harness); compare/suite reports in M2; visual inspector after M2, reading the same run records. It is not production UI.

## 11. Milestones and gates

| M | Deliverable | Gate |
|---|---|---|
| M0 | This spec (v0.2) | Independent audit (Terra) and evidence review (Solis); owner approval to implement |
| M1 | Core types, ledgers, action schema, account isolation, observation actions; DS1 knowledge ported; **Laboratory validator + headless scenario runner** | Architecture **and** scenario format reviewed first. Then: schema handles DS1 with no DS1 code; Laboratory runs the DS1 scenarios |
| M2 | Planner (bounds, joint resource check, ranking, explanation, adaptation A1–A7, runtime §5.2, discovery §6) | DS1 parity, property tests and R-* regressions, independently re-run (Terra) |
| M3 | Bowfa knowledge (needs new research) | Schema gains only general concepts. **Schema freeze review happens here, not before.** |
| M4 | 99 Construction, 99 Thieving | **Knowledge-only diffs (K2 proven)** |
| M5 | Ingestion pipeline and rights inventory | **Licensing cleared before any broad knowledge expansion** |
| M6 | Independent simulation (Bandit), then native playtest | Simulator sign-off, then owner playtest |

## 12. Open items

- Bowfa facts (items, drop chances, skill and quest gates) are not yet researched. The spec states no numbers for them.
- Reconcile with FERAL-PF-ARCH-001. Solis recovered the earlier review findings but not the full private handback; reconciliation is still outstanding.
- Bandit qualification for simulation duty has not been recorded as complete (Feral Labs). M6 depends on it.
- The SIM-006 1.7% actionable figure needs reconciling with its run artifact ID.
- Default values for `riskAversion`, the coalescing window, discovery N and the budgets are to be set from M2 measurements.
- Nominate the simulator owner (ENGINE-003).
- Default depth and node budgets to be set from M2 measurements, then pinned.
