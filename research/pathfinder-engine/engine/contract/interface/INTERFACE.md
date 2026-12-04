# pathfinder.interface/1 · engine ↔ independent laboratory

This is the minimal, versioned boundary between the Pathfinder engine and an independently owned world and verification laboratory. The laboratory owns the world, its hidden facts, observation, legality and outcomes. The engine owns only recommendations. Nothing in this interface lets the engine decide what happened.

Schema: [`pathfinder.interface-1.schema.json`](pathfinder.interface-1.schema.json) (JSON Schema 2020-12). Entry point: `java -jar pathfinder-engine.jar interface`, one JSON object on stdin and one on stdout, UTF-8, exit 0 (including for `ERROR`). Each process is independent and keeps no state. Identical input bytes produce identical output bytes. No field carries wall-clock timing.

## Exchanges

| Request | Response | Purpose |
|---|---|---|
| `DESCRIBE` | `DESCRIPTION` | Goals and every action the engine can recommend, pinned by `knowledge` digests |
| `PLAN_REQUEST` | `PLAN_RESPONSE` | Account state, goal and limits in. Recommendation, projected route, observation requests and certainty out |
| `OUTCOME_REPORT` | `OUTCOME_DECISION` | An observed receipt checked against the account frame by the engine's ledger |
| anything invalid | `ERROR` | `code` ∈ `SCHEMA`, `MALFORMED`, `UNSUPPORTED_TYPE`, `UNSUPPORTED_MODE`, `UNKNOWN_GOAL`, `LIMIT` |

Every message carries `schema: "pathfinder.interface/1"`, `type` and an optional `requestId` (echoed). Unknown fields are refused. A change to any message shape is a new version, and the engine refuses other versions with `SCHEMA`.

## Inputs

**Account state** is `pathfinder.engine.account/1`, carried unchanged (contract: `../SIM-CONTRACT.md`). In production Central Intelligence produces it. In the Laboratory the world's observation model produces it. It is the only carrier of facts. Each cell has a status: `VERIFIED`, `ABSENT`, `PARTIAL` (lower bound), `UNKNOWN`, `STALE` or `CONFLICT`. Containers declare coverage. `authority`, `account`, `epoch` and `revision` form the fence that every response echoes. A frame from the older `pathfinder.account/1` shape is accepted and converted on read.

**Goal** is `{"mode": "GOAL", "id": <goal id from DESCRIPTION>}`. `DISCOVERY` and numeric targets return `UNSUPPORTED_MODE` (roadmap PF-03).

**Limits** (optional) are `maxExpansions` (1–2400, deterministic node cap, can only lower the default) and `deadlineMillis` (0–60000, a safety stop). A deadline makes the cut-off timing-dependent and is reported as `cutoff: "DEADLINE"`. Use only `maxExpansions` in paired comparisons.

## PLAN_RESPONSE: observed versus predicted

- `status`, `readiness` and `feasibility` are the engine's `pathfinder.engine.plan/2` fields, unchanged. Readiness concerns the first action now. Feasibility concerns the whole route.
- `recommendation` is the one action offered now: `readyNow` is true only for `READY`, and `confirm` lists what to check first for a `CHECKPOINT` (preparation, a training or earning choice, a contingent attempt, a members world). The Laboratory's player policy decides whether to act.
- `route[]`: step 0 is `RECOMMENDED` and every later step is `FORECAST`. A forecast is a projection on a temporary ledger and never a fact. Each step gives `requires`, `consumes`, `produces`, `checkpoints` (stage, quest or unlock facts it would establish), `restrictions` (membership, account type, Wilderness, partner, market), `outcome`, `duration` and `evidence`.
- `outcome`: `DETERMINISTIC` means fixed effects once the requirements hold. `PROBABILISTIC` means the action may fail, and `failure.grantsOnFailure` is always false. `VARIABLE_YIELD` means earning or training with an uncertain rate.
- `certainty` is never "guaranteed". The values are `OBSERVED_COMPLETE` (the goal is already observed), `CONDITIONAL` (a feasible route with only deterministic steps, still subject to observation), `PROBABILISTIC` (a feasible route with any probabilistic or variable step) and `UNRESOLVED` (no full route).
- `estimate.seconds` is `[low, expected, high]`, summed over the step bounds, `calibrated: false`. The durations are engine-team estimates (see `data/action-model.json`) and never influence route selection. `scope` says whether the estimate covers the full route or only the first action.
- `observe[]` holds machine-readable fact keys the engine needs (for example `stage:ds1:captain`, `price:960`, `membership`, `accountType`, `world`) to resolve the route.
- `search` gives `expansions`, `expansionLimit`, `capped` and `cutoff` (`NONE`, `EXPANSIONS`, `DEPTH`, `STEPS`, `DEADLINE` or `INTERRUPTED`). A capped search can still return a feasible incumbent, so read `cutoff` alongside `feasibility`.

## OUTCOME_REPORT

`receipt` is `pathfinder.engine.receipt/1` with `source: "OBSERVED"`. The ledger refuses forecasts, foreign authority or account, stale or future base revisions, overdraws, a reward after failure, reused attempt IDs with different content, and requirements that are not met. An identical resubmission is `DUPLICATE` and changes nothing. On `ACCEPTED`, `account` is the next frame (revision + 1). That frame is the engine's validated bookkeeping. It does not replace the Laboratory's own next observation, which stays authoritative. A disagreement between the two is a finding.

## Suggested loop for the Laboratory (non-normative)

1. The world emits an observation, the account frame.
2. `PLAN_REQUEST`.
3. The player policy picks `recommendation.actionId` or another action. The world alone decides whether that action is legal and what it produces, using its own seeded rules.
4. The world emits a receipt and its next observation. Optionally send `OUTCOME_REPORT` to cross-check the engine's ledger.
5. Repeat until the world observes the goal. Score readiness, projection and outcome separately.

## Fixed by this interface (Laboratory findings from PF-01)

- LAB-03 (observation requests and prices): `observe[]` names the keys. `price:<item>` facts are ordinary account facts in the frame.
- LAB-02 (confirming a CHECKPOINT): `recommendation.confirm` and `readyNow: false` expose the checkpoint. Whether to proceed is the Laboratory's policy and is recorded on the Laboratory side.
- LAB-01 (stale facts): the frame already supports `STALE`. A Laboratory that marks on-request facts STALE after the world changes them gets correct engine behaviour. No engine change is needed.

The engine does not modify, depend on or bundle the Laboratory's simulator.

## PF-E02-R1 additions (same v1 shapes)

- **Progress-bounded actions.** `ds1:ship` and `ds1:repair-again` raise `state:ds1:hull-patches` to 3. In `DESCRIPTION` they appear with `batch: true` (v1 meaning: `consumes`/`produces` per unit, here per hull patch: one plank, 30 steel nails, +1 patch). A `PLAN_RESPONSE` step carries the exact remaining amounts. The hammer is in `requires` and is never consumed. `ds1:sail` consumes all three patches (the crash).
- **Observation.** `state:ds1:hull-patches` is the number of hull patches currently applied (0–3), or omitted when unknown or stale. The engine never guesses it: an unknown counter after the ship is bought produces `observe state:ds1:hull-patches` and no repair offer. Values above 3 are CONFLICT.
- **Compatibility input.** `state:ds1:seaworthy` is no longer produced. An observed `state:ds1:seaworthy = 1` is read as three patches. An observed `0` leaves the count unresolved. Contradicting observations of both facts are CONFLICT.
- **OUTCOME_REPORT.** For a progress action the ledger charges exactly the remaining patches of an exactly observed counter. A receipt `units` field, if present, must equal that remainder.
