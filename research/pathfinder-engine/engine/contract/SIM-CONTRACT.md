# Simulator integration contract, ENGINE-003

This replaces `SIM-006.md` for evaluations of ENGINE-003. `SIM-006.md` stays unchanged as the ENGINE-002 handoff record. Coordination request: Project-Raccoon issue #5, comment 7244778275. The contract is the same for Dragon Slayer I (`quest:dragon-slayer-i`) and Bowfa (`item:bowfa`). Nothing in it is goal-specific.

## Roles

- **Simulator (outcome authority).** Owns the game state, stochastic resolution from paired seeds, timing and every reward and debit. It turns its state into scoped, revisioned observation frames and emits one receipt per resolved action attempt. It must be implemented and run independently of this engine.
- **Engine planner (advice).** `plan GOAL` reads one frame and returns advice. It writes nothing. `forecastOnly`, `spendIfSelected` and every FORECAST row are projections and must never be written into simulator state.
- **Engine ledger (intake check, optional for the simulator).** `receipt` checks one observed receipt against a frame and the catalog and returns the next frame or a refusal. A simulator may use it as an extra consistency check. It must not replace the simulator's own outcome validation.

## Pins

Record the jar SHA-256, the `catalog-sha` output (`cc163aae4f0c72c586f4c939958862a17641c0c8acea6bfaaf3455a54573da67` for this release), the exact ENGINE-003 commit, and the simulator, policy and fixture digests. Use `tools/sim006_adapter.py`: stdin only, one process per request, `python -O` safe.

## Observation frame: `pathfinder.engine.account/1`

Fence: `authority`, `account`, `epoch`, `revision`. The revision must strictly increase within an epoch. Evidence cells are `{status, value}` with status VERIFIED, ABSENT, PARTIAL, UNKNOWN, STALE or CONFLICT.

| Evidence | Field | Notes |
|---|---|---|
| Exact XP | `facts["xp:<skill>"]` | VERIFIED for an exact count, PARTIAL for a lower bound, omitted when unobserved |
| Quest points, coins | `facts.qp`, `facts.gp`; coins may also appear as `item:995` | Contradictions between them fail closed |
| Individual quest stages | `facts["stage:ds1:<stage>"]`, `facts["quest:<id>"]`, 0 or 1 | An unobserved stage stays omitted. ENGINE-003 derives "incomplete" only from a verified-incomplete prerequisite (see `derived`) |
| Inventory quantities and coverage | `containers.{bank,inventory,equipment}.{coverage,items}` | Coverage COMPLETE, PARTIAL, UNKNOWN, STALE or CONFLICT. Absence is exact only when all three containers are COMPLETE |
| Membership and current world | `membership`, `world` | Supplied separately. Membership never implies the world |
| Account type | `accountType` | MAIN or IRONMAN; others map to unknown |
| Price evidence | `facts["price:<itemId>"]` | VERIFIED quotes only can fund market actions |
| Receipt log | `receipts` | Written by the ledger. Carry it forward unchanged |

## Plan response: `pathfinder.engine.plan/2`

- `readiness.status`: READY, CHECKPOINT or NONE. This is **immediate action readiness**.
- `readiness.basis`: ROUTE (first step of a projected full route), IMMEDIATE (a verified local action while the route is unresolved), or NONE.
- `feasibility.status`: FEASIBLE, COMPLETE, NEEDS_EVIDENCE, UNSUPPORTED, SEARCH_BUDGET or CONFLICT. This is **full-route feasibility**. `feasibility.reasons` lists the observations or blockers.
- `status` equals `readiness.status` when a step is offered and `feasibility.status` otherwise. `forecastGoal` is true only for FEASIBLE or COMPLETE.
- IMMEDIATE has exactly one step and no forecast to the goal. It is never offered for UNSUPPORTED or CONFLICT, and never for EARN, TRAIN or batch work. Replan after its receipt.
- `derived` lists facts inferred as exactly incomplete from progression rules. It is advisory and never written back.
- CHECKPOINT means the action needs confirmation first (quest readiness, an unverified members world, a contingent attempt). The simulator must not force it.

## Receipt: `pathfinder.engine.receipt/1` (one per resolved attempt)

```json
{"schema":"pathfinder.engine.receipt/1","source":"OBSERVED","authority":"fl-sim-007","account":"…","epoch":1,
 "baseRevision":7,"actionId":"ds1:ship","attemptId":"DS1-014-t31-a1","outcome":"FAILED",
 "failureReason":"…","units":1,"consumed":{"item:1539":30},"rewards":{},
 "observedBefore":{"item:1539":90},"observedAfter":{"item:1539":60}}
```

- `observedBefore` and `observedAfter` list exactly the keys consumed or rewarded, and after = before − consumed + rewards (XP capped at 200M).
- SUCCEEDED, fixed actions (EXACT, QUEST): rewards equal the catalog grants × units, and catalog spend is consumed exactly.
- SUCCEEDED, variable actions (EARN, TRAIN, ATTEMPT): reward keys are a subset of the grants, each at or below the grant × units. An ATTEMPT may have no drop. Market purchases report the GP actually paid.
- FAILED: `failureReason` is required. No rewards. Catalog spend consumed is at or below the spend × units, plus any incidental item consumption.
- `attemptId` is unique per attempt. Resubmitting the identical receipt is safe.

## Decision: `pathfinder.engine.receipt-decision/1`

| Verdict | Meaning | Simulator action |
|---|---|---|
| ACCEPTED | Valid. `frame` is the next frame (revision + 1, receipt logged) | Optionally compare it with the simulator's own state |
| DUPLICATE | Identical attempt already applied. `frame` unchanged | No second award |
| REJECTED | Invalid: overdraw, reward mismatch, unmet or ineligible requirement, completed milestone, foreign scope, forecast content, arithmetic, contradiction | Record it as a simulator or mapping defect; never retry as-is |
| EVIDENCE_CHANGED | The receipt was observed against an older revision or a different balance | Send a newly observed frame, replan, then resubmit with a new `attemptId` |
| NEEDS_EVIDENCE | A requirement or balance can't be verified from the frame | Observe the named fact first |

Refusals return no frame. The adapter rejects any refused decision that carries one.

## Required fixtures (`contract/fixtures`, checked by `ContractFixtureTests`)

1. `eligible-unknown-downstream.json`: verified 32-QP start with shield, silk and captain unobserved → READY / IMMEDIATE / NEEDS_EVIDENCE.
2. `unknown-immediate-requirement.json`: QP unobserved → no step, and the start receipt gets NEEDS_EVIDENCE.
3. `failed-then-depletion.json` (Bowfa): failed Gauntlet attempts deplete food; an overdraw in between is refused; the first receipt replayed is DUPLICATE; a singing claim without a seed is refused; a receipt against changed shard evidence gets EVIDENCE_CHANGED, then recovers after a re-observed frame.

## Evaluation rules (unchanged in spirit from SIM-006)

Freeze the cohort, treatment, profile pairs and seed schedule before running. Keep SIM-005 and SIM-006 artifacts unchanged. Apply only simulator transitions. A plan never creates a simulator fact. Repetition means the same action with the same observations and no progress. Report readiness (READY and IMMEDIATE uptake and validity) separately from feasibility (route completion), ledger verdict counts, unsupported mapping seams, and synthetic effects separately from human or native evidence. Simulator success does not show that it works in the real game.
