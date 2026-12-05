# PF-E03-PREP · numeric targets and owned-stock batching · design proposal

**Status: DRAFT for coordinator review. Design only.** No Java, runtime, schema, catalog or golden change accompanies this document. Nothing here has been executed, and no test result is claimed. PF-E03 implementation stays gated, and this is not a waiver of DS1 qualification. The frozen candidate `d929b8b` and the `pathfinder.interface/1` behaviour are unchanged by this proposal.

Inputs read:
- `INTERFACE.md` at `d929b8b`;
- knowledge `COMPATIBILITY.md` at `6015d74`;
- PF-K03 Firemaking facts at `449426b`: four owned-stock records in XP tenths, normal 1/400, oak 15/600, willow 30/900, maple 45/1350. Each consumes one unnoted log and needs one reusable tinderbox. Their attribution to RuneLite and Quest Helper contributors, under BSD-2-Clause and with pinned source links, is kept by citing that record rather than copying it.

The held DS1/Bowfa catalog is not used.

## 1. Scope

In scope: a generic, versioned contract for numeric targets (skill XP and level, exact amount thresholds) and for owned-stock batching, with Firemaking normal, oak, willow and maple as the first bounded example.

Out of scope:
- acquiring stock (buying, cutting, banking routes beyond verified withdrawal);
- other skills, methods, lighting tools or XP modifiers;
- quest content;
- multi-goal scheduling;
- native observation implementation (PF-N01);
- anything player-facing beyond readiness and completion evidence.

## 2. Principles

1. **Completion is observed, never forecast.** A numeric goal is COMPLETE only when an observation proves the threshold. A projected route can make a goal FEASIBLE, never COMPLETE. A forecast is never written into the account frame (already true in v1).
2. **Integers end to end.** All quantities are integers in a declared unit. Fractional rewards use a fixed scaled unit (XP tenths), never floating point.
3. **Observation uncertainty is kept, not rounded away.** A whole-XP reading constrains true XP tenths to an interval. Requirements and completion are decided on that interval.
4. **Unknown, stale and conflicting evidence stays unresolved.** These are the v1 statuses. Bounded intervals are added (§3.2) and no other status.
5. **Stock is conserved across the whole route.** One unit of a consumable is committed to at most one step.
6. **Generic engine, data-declared specifics.** There are no skill-specific branches in planner or ledger code. Firemaking is catalog data.

## 3. Units, observations and bounds

### 3.1 Units

| Quantity | Unit in the new contract | Notes |
|---|---|---|
| Skill experience | `xp-tenths`, integer | One XP = 10 units. The nominal rewards in PF-K03 are already in tenths. |
| Skill level | derived only (§3.4) | Never stored as an independent fact that can disagree with XP. |
| Items, coins, counters | `count`, integer | As in v1. |

**Compatibility.** Existing `xp:<skill>` cells in `pathfinder.engine.account/1` stay whole XP. They are never rescaled in place: scaling by ten would silently reinterpret the 200,000,000 XP cap, the existing thresholds, quest rewards and receipts (COMPATIBILITY.md, Precision). The engine converts a whole-XP observation to a tenths interval on read. Existing catalog thresholds and grants in whole XP stay valid and are multiplied by 10 internally. New action rows declare `rewardUnit: "xp-tenths"`.

### 3.2 Interval quantities

A numeric cell gains an optional upper bound: `{status, value, upper?}`.

- `VERIFIED` with no `upper`: exact (as in v1).
- `VERIFIED` with `upper` ≥ `value`: the true amount is within [value, upper].
- `PARTIAL` (v1): lower bound only, no upper bound.

A whole-XP observation W of skill S is read as `xp-tenths ∈ [10·W, 10·W + 9]`. It is never read as exactly 10·W. This assumes that host clients expose whole XP while game state holds tenths. That assumption is a validation need (§8) and is not claimed as fact.

### 3.3 Bounds

- XP: 0 ≤ whole XP ≤ 200,000,000, so 0 ≤ tenths ≤ 2,000,000,000 (fits a signed 64-bit integer with ample room).
- Item counts: ≥ 0. Inventory capacity is 28 slots, with unnoted logs taking one slot each (stackability is action-local evidence, §5.2).
- An observation outside its bounds is CONFLICT, as the v1 `bounds` mechanism already does for state facts. Targets outside their bounds are refused at request time.

### 3.4 Levels

Levels come from the standard experience table: thresholds in whole XP, multiplied by 10. Level L holds for skill S only when the **lower bound** of S's tenths interval is at or above the threshold for L. If only the upper bound reaches it, the level is unresolved. In that case it is neither met nor failed, and the engine asks for an observation. A level is never derived from partial evidence unless the bound itself proves it.

The implementation must pin the table and test it against a reviewed reference implementation; the proposal does not embed one. The standard formula, as implemented in RuneLite's `Experience` (BSD-2-Clause), is the natural reference.

## 4. Numeric target contract

### 4.1 Goal shape (proposed `pathfinder.interface/2` only)

```json
{"mode": "NUMERIC", "fact": "xp:firemaking", "unit": "xp-tenths", "atLeast": 37000}
{"mode": "NUMERIC", "skill": "firemaking", "level": 15}
{"mode": "NUMERIC", "fact": "item:1521", "unit": "count", "atLeast": 27}
```

- Exactly one of (`fact`, `unit`, `atLeast`) or (`skill`, `level`).
- A `level` target is normalized to an `xp-tenths` threshold and echoed back with its normalization.
- `atLeast` is an inclusive integer within the fact's bounds. `atMost` and ranges are reserved, not proposed.
- A `GOAL` request keeps v1 semantics. In v1, numeric targets keep returning `UNSUPPORTED_MODE`, unchanged.

### 4.2 Evaluation

| Observed lower bound vs threshold | Observed upper bound vs threshold | Result |
|---|---|---|
| ≥ | — | `COMPLETE` (observed) |
| < | ≥ | `NEEDS_EVIDENCE`: the threshold lies inside the observation interval; ask for a finer observation or the next receipt. Never COMPLETE. |
| < | < or unbounded | Plan toward the target (§5) |

A forecast that crosses the threshold can make the route FEASIBLE. A response with a forecast-only crossing must not use COMPLETE or OBSERVED_COMPLETE.

### 4.3 Response additions (v2)

- `target`: the normalized threshold and unit.
- `observedInterval`: the current [lower, upper] of the target fact.
- `remaining`: the interval [threshold − upper, threshold − lower], clamped at 0.
- Per step, `units` (executions). The route reports a units interval when observation uncertainty can change the count by one. For example, with one patch-like action of 400 tenths, an observation interval of width 9 can change the required count by at most one.
- `certainty` keeps the v1 vocabulary, and a deterministic-reward numeric route is `CONDITIONAL`.

## 5. Owned-stock batching

### 5.1 Action contract

A Firemaking burn of log *x* (first example) is one catalog row per log type. It is generic: no Firemaking code.

```json
{"id": "fm:burn:oak", "kind": "EXACT", "batch": true,
 "requires": {"level:firemaking": 15, "tool:item:590": 1, "scene:fire-tile": 1},
 "consumes": {"item:1521": 1},
 "produces": {"xp:firemaking": 600}, "rewardUnit": "xp-tenths",
 "stockOnly": true, "evidence": "PF-K03 records (449426b)"}
```

- `tool:` requirements are **reusable**: needed in the action-local container, never consumed, never debited by a receipt. A receipt debiting a tool is refused, as with the v1 hull hammer.
- `stockOnly: true` means the planner may use only verified owned units. It never adds a producer step (no acquisition routing in this scope). A shortfall is reported (§5.4).
- `level:` requirements are evaluated per §3.4 against the projected lower bound.

### 5.2 Action-local evidence

The v1 account contract sums witnesses across containers under one item key, which is not enough for readiness (COMPATIBILITY.md, Action-local readiness). The proposal splits it.

- **Where the units are.** Consumables and tools must be in the action's container (`inventory`) to be READY.
  - Bank units count as owned stock only with verified bank coverage.
  - Using them needs a `withdraw` step, which requires a verified bank-access witness.
  - Noted units are not usable (unnoting is out of scope) and are reported separately.
- **Capacity.** One inventory batch holds at most `28 − slots(tools) − slots(other held items)` logs. Batches beyond that alternate between withdraw and burn steps. A capacity breakdown that can't be observed leaves the batch size unresolved: no READY offer beyond the units actually observed in the inventory.
- **Scene and world.** A fire-eligible tile is a scoped witness with an expiry. When it is missing or expired, the first burn is a `CHECKPOINT` ("confirm a fire-eligible tile"), never READY. Missing current-world evidence keeps the v1 behaviour: members-only content is never READY off a verified members world. Firemaking with these four logs is not members-gated, and that fact belongs to the catalog row.

### 5.3 Choice and ordering

When several log types are eligible and owned, the planner must:
1. use only verified units;
2. respect level gates on the projected lower bound, so that oak becomes eligible only after the projection proves level 15;
3. rank deterministically, with ties broken by action ID.

The **ranking policy is an unresolved owner decision** (§7, D1). The candidates are fewest actions (higher XP per log first) and preserving higher-value logs (lowest-tier eligible first). The contract requires the chosen policy to be declared in the response.

### 5.4 Shortfall

If verified owned stock cannot reach the target, the result is `UNSUPPORTED`, with:
- the exact shortfall interval in target units;
- the stock it would need, per eligible type, as an interval;
- the reason "acquisition routing out of scope".

It is never FEASIBLE. Unobserved stock (PARTIAL or UNKNOWN containers) gives `NEEDS_EVIDENCE` for the container, not a shortfall. A known short supply and an unobserved stock must be distinguishable in the output.

### 5.5 Conservation across the route

- The projection ledger already debits each step from one shared state, so a log committed to step *i* can't be committed again. The proposal makes this explicit with `reserved` per step: units of each consumable the step takes from the verified stock.
- The sum of `reserved` over the route must never exceed the verified lower bound per key.
- When another action in the same route also consumes the same key (for example logs to planks versus logs to fire, which is a reusable test boundary from COMPATIBILITY.md), the planner allocates explicitly. It never approves a batch larger than the unreserved verified remainder.

## 6. Receipts and replanning

### 6.1 Receipt semantics (OUTCOME_REPORT, v2)

- `units`: actual executions completed. It may be fewer than planned (partial batch).
- `consumed`: exactly `units ×` per-unit consumption. Tools are never consumed. Any other debit is refused, except incidental items under the existing v1 rule. Whether incidental items apply to numeric skilling is an open decision (D4).
- `rewards`: exactly `units ×` nominal tenths. The ledger checks the receipt against the whole-XP observations before and after. The receipt is accepted only if some true tenths value inside the before-interval, plus the reward, lands inside the after-interval. The next frame then stores the intersected interval. An observed gain above nominal (an unmodelled modifier) is `EVIDENCE_CHANGED`, never silently credited (D3).
- The same `attemptId` with the same content is `DUPLICATE`; with different content it is `REJECTED` (v1).

### 6.2 Deterministic replanning

Each new frame is planned from scratch, so the same input gives the same output (v1 property).

| Event | Required behaviour |
|---|---|
| Partial batch (fewer units than planned) | Replan from the observed remainder. Never assume the unexecuted units happened. |
| External change: logs dropped, traded or banked elsewhere | The new observation wins. Reservations are recomputed, and a shortfall is reported if one now exists. |
| Unknown or stale inventory | No READY step that depends on it; observation requested. |
| Conflict (XP decreased, XP above the cap, inventory over capacity) | `CONFLICT`. No recommendation that depends on the conflicted fact. |
| Level reached mid-route | The next plan may use the newly eligible type, by declared policy, only when the observed lower bound proves the level. |

## 7. Unresolved decisions (owner and coordinator)

- **D1 — Choice policy** when several stock types qualify: fewest actions, or preserving higher-tier stock. It may be account-preference driven.
- **D2 — Interface versioning.** Either `pathfinder.interface/2` with v1 kept byte-for-byte for v1 requests (proposed), or an additive v1.1. v1 is shape-strict (`additionalProperties: false`), so additive fields are a new version under its own policy.
- **D3 — Unmodelled XP modifiers** (outfits, boosts, events): refuse (`EVIDENCE_CHANGED`) or accept as observed with a flag.
- **D4 — Incidental item consumption** in skilling receipts: keep the v1 allowance or make it strict.
- **D5 — Whole-XP precision.** Confirm the interval model against host behaviour, or substitute an exact-tenths observation if the host can supply one.
- **D6 — Scene witness** representation and expiry (time or region), shared with the native lane (PF-N01).
- **D7 — Bank withdraw.** Whether `withdraw` is an engine action in this scope, or readiness is limited to inventory stock with a CHECKPOINT to fetch more.
- **D8 — Interaction with existing whole-XP catalog thresholds** (for example the magic requirement in DS1 data): internal ×10 conversion only (proposed), or migrating the rows.

## 8. Validation needs (independent; not engine-owned)

- **Laboratory (expected outcomes are theirs to derive).** Numeric targets one XP tenth short and exactly met; whole-XP intervals straddling a threshold; a valid F2P inventory with logs and a tinderbox; known short supply versus unobserved stock; missing current world; conflicting simultaneous demand for the same log; a partial batch; a stale inventory; a mid-route level-up; a tool debit attempt; an above-nominal reward.
- **Native (PF-N01).** What the host exposes for XP precision, inventory and bank coverage, note state, and tile eligibility.
- **Knowledge.** Any further method, modifier or lighting-tool facts, before they are used.

## 9. Synthetic design examples (unexecuted)

These examples are illustrative and were **not executed**. They are not Laboratory fixtures and state no expected oracle outcome. Each lists only the contract boundary an implementation must respect. Account frames are abbreviated to the cells that matter. XP is shown as whole-XP observations and tenths targets.

| # | Situation (synthetic) | Boundary the contract imposes |
|---|---|---|
| X1 | Target `xp:firemaking ≥ 37000` tenths; observed whole XP 3699 → interval [36990, 36999] | Not COMPLETE; the target is not met on either bound, so plan, and a single normal burn suffices on every interval value. |
| X2 | Same target; observed whole XP 3700 → [37000, 37009] | COMPLETE (lower bound meets the threshold). |
| X3 | Target 37005 tenths; observed whole XP 3700 → [37000, 37009] | NEEDS_EVIDENCE (threshold inside the interval); never COMPLETE, never a fabricated "one more burn". |
| X4 | Level-15 target; inventory 10 normal logs and a tinderbox; F2P world verified; tile witnessed | The route uses only those 10 logs; no acquisition step; if insufficient, UNSUPPORTED with an exact shortfall interval. |
| X5 | Same, but the bank coverage is PARTIAL and the inventory holds 3 logs | Up to 3 burns may be READY; the rest is NEEDS_EVIDENCE for the bank, not a shortfall. |
| X6 | The current world is missing | Same readiness rules as v1 for the world; no members-only step READY. |
| X7 | A route with two consumers of the same log type (synthetic second action) and 5 logs | Reservations across both steps total at most 5; no batch exceeds the unreserved remainder. |
| X8 | Receipt: units 2 of 5 planned, consumed 2 logs, rewards 2×400 | Accepted if consistent with the before/after intervals; the next plan starts from 3 remaining logs. |
| X9 | Receipt that debits the tinderbox | Refused (tools are not consumed). |
| X10 | Observed XP gain of 41 whole XP for one normal burn | EVIDENCE_CHANGED (above nominal), not credited. |
| X11 | Inventory status STALE | No READY burn; observe the inventory. |
| X12 | Observed XP below the previous accepted interval | CONFLICT. |

Example request (X4, v2, abbreviated):

```json
{"schema": "pathfinder.interface/2", "type": "PLAN_REQUEST", "requestId": "design-x4",
 "account": {"schema": "pathfinder.engine.account/1", "facts": {"xp:firemaking": {"status": "VERIFIED", "value": 0}}, "containers": {"inventory": {"coverage": "COMPLETE", "items": {"item:1511": 10, "item:590": 1}}}, "world": {"status": "VERIFIED", "value": "F2P"}, "...": "..."},
 "goal": {"mode": "NUMERIC", "skill": "firemaking", "level": 15}}
```

The illustrative response fields (unexecuted) are `target` (the normalized level-15 threshold in tenths), `observedInterval` ([0, 9]), `route` (one batch step `fm:burn:normal` with an exact or interval `units`, `reserved: {"item:1511": n}`), and `status`, which must not be COMPLETE. Whether the 10 logs suffice is for an implementation to compute and the Laboratory to verify.

## 10. Acceptance boundaries for a future PF-E03 implementation

A future PF-E03 implementation (still gated) would need to show:
- no COMPLETE from forecasts;
- no READY on unknown, stale or conflicting evidence;
- no consumption of reusable tools;
- no batch beyond verified, unreserved, action-local stock;
- exact integer conservation;
- receipts consistent with interval observations;
- byte-identical v1 behaviour for v1 requests, including the 98 frozen START decisions and the DS1 goldens;
- independent Laboratory evaluation before any promotion.
