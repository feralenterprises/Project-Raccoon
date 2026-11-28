# FL-SIM-006 integration contract: Pathfinder DS1 journey

Purpose: let Feral Labs evaluate the verified Dragon Slayer I progression logic on its own terms. It does not modify the FL-SIM-005 experiment or its frozen baseline. The recommendations were not tuned to any simulation score.

## Versioned artifacts

| Artifact | Schema id | File |
|---|---|---|
| Source-backed catalog | `pathfinder.ds1.catalog/1` | `catalog/ds1-catalog.json` |
| Account snapshot (input) | `pathfinder.account/1` | `contract/account.schema.json`, examples in `fixtures/` |
| Plan (output) | `pathfinder.ds1.plan/1` | `contract/plan.schema.json`, examples in `contract/examples/plan-*.json` |
| Replay summary | `pathfinder.ds1.replay/1` | `contract/examples/replay-*.json` |

Pin every evaluation to the catalog SHA-256 printed by `java -jar build/pathfinder-ds1.jar catalog`. A run with a different catalog hash is a different treatment.

## Two ways to use it

1. **Call the reference planner** (recommended). Python, standard library only: `contract/sim006_adapter.py` runs the jar once per turn and validates the plan. Java 11 or newer is needed; there are no other dependencies.
2. **Reimplement from the catalog.** Every fact the planner uses is in the catalog JSON. If you do this, the reference planner's plan JSON is the oracle to compare against, not the other way round.

## Turn protocol

1. Serialise the simulated player's *observed* state as `pathfinder.account/1`. Anything the simulated client would not observe stays `UNKNOWN`. Never fill a value in.
2. Plan it. Read `nextStepId`, or choose any `READY` step: the player may follow an alternative.
3. Apply the outcome in the simulation engine. `modelledEffects` on each step are hints for reference replays only. The engine owns reality and must decide real outcomes: GP rates, fight results, time taken.
4. Repeat until `status == COMPLETE`.

Effect keys: `completeQuest`, `questPoints`, `xp` (fixed quest XP; lamps are listed but never auto-spent), `coins` (signed delta), `addItems` / `removeItems` (native item id → quantity), `raiseXpTo`, `coinsAtLeast` (money-making target: earn up to this, then stop), `ds1Stage`, `setQuest`, `observe` (the field the player should look at).

## Statuses

`DONE`, `PLANNED` (satisfied by earlier steps in the plan), `READY`, `BLOCKED` (always lists `missing`), `UNKNOWN` (needs an observation). Requirements: `MANDATORY` (the quest needs it), `ROUTE` (needed by the acquisition route chosen), `RECOMMENDED` / `OPTIONAL` (these never gate a mandatory step).

## Suggested metrics (pre-register before running)

- Turns and modelled time to DS1 completion, and the completion rate.
- Money-making turns *after* `funding:coins` reports DONE or PLANNED. The design target is 0; this is the SIM-005 failure signature.
- Quest-point progress per turn; turns with no QP, item or stage progress.
- Repeated recommendations: the same step id with the same status on consecutive turns, when the state did not change.
- Recommendations that were invalid at the time they were given: members content on F2P, Grand Exchange routes for Ironmen, gates not yet met.
- Behaviour under UNKNOWN or STALE inputs: whether the plan asked to observe, or guessed.

## What the planner guarantees, with tests in `Ds1Tests`

- Deterministic: the same snapshot always gives byte-identical plan JSON.
- No forward or circular `dependsOn`; the Crandor planks option is excluded as circular.
- Never invents account state, ownership, prices or GP rates. Grand Exchange purchases with no supplied price make the funding requirement a stated lower bound.
- Earning is recommended only for the shortfall left after coins on hand and planned quest coin rewards, and always says when to stop.
- Recommended combat, Prayer and equipment never block the quest.

## Known gaps that matter to a simulator

- Only a curated 8 of the members quests are evaluated (plus all 25 F2P quests).
- Money-making figures are Wiki snapshots (2026-11-28) based on cached Grand Exchange prices; DIRECT_COINS methods are coins. The simulator's own rate model should be used instead.
- Progress inside DS1 is only visible if the snapshot supplies `questStages`. The live client would need a quest varbit for this, which has not been verified.
- Free-to-play Ironman law rune sources are unverified beyond "monster drops", so Telekinetic Grab is not the default there.
