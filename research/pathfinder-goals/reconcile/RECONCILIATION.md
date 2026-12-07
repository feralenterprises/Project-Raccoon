# Goal planner ↔ research engine: one authoritative numeric system

Owner response, 2026-12-06: *"Reconcile the goal planner with the existing research engine. Preserve one authoritative numeric progression intelligence system. Do not restart existing work or create competing intelligence systems."*

## Decision implemented

- **The authority is the research engine's numeric planner.** That is `pathfinder.numeric/1` (engine `pf-e03`; `pf-e05` adds `numeric/2`), on `dev/pathfinder-engine`, held at `04fe81e`. It owns two things:
  - observed progress and completion, kept separate from projection;
  - owned-stock projection, with confirmed (current) stock separate from conditional (historical) stock, and overlaps never summed.
- **The goal planner reaches it through one port, `NumericAuthority`.** The port takes a strict request map and returns the reply. For every skill the authority declares:
  - completion comes **only** from the authority's `observed.status`: COMPLETE → done; NOT_COMPLETE → still needed; INDETERMINATE, UNKNOWN or CONFLICT → unknown;
  - the skill's owned-stock option **is** the authority's projection. The planner computes no projection of its own for that skill;
  - stock in the authority's confirmed projection is reserved in the plan-wide ledger, so no other skill counts it again.
- **Every other skill stays provisional.** Each skill node carries `numericBasis` (`AUTHORITY` or `PROVISIONAL`). With no transport wired (the plugin today), every figure is `PROVISIONAL`; none claims authority.
- **No engine change.** The engine, its contracts and its qualified Firemaking methods file (sha256 `a62d511d…58dd`) are untouched. The plugin does not link the engine. Wiring a production transport is an integration step behind the existing gates.

## Verified against the real engine

`EngineParity` compiles nothing into the plugin. It runs the goal planner with the engine (compiled read-only from `04fe81e`) as its authority, through the engine's own byte-level entry point `NumericMain.reply`, which is what the packaged numeric artifact runs. Result: **7/7**.

| Check | Result |
|---|---|
| PAR-1 | The engine accepts every request the planner builds (no MALFORMED) |
| PAR-2 | The engine answers with the qualified Firemaking methods file |
| PAR-3 | With 10,000 current maple logs at level 60, the confirmed projection is 6,939 burns to level 75. The planner shows that as the authority's answer |
| PAR-4 | The same logs in a saved bank are only conditional, never confirmed coverage |
| PAR-5 | With no logs, the planner invents no stock |
| PAR-6 | Level 80 observed: complete, from the engine's observation |
| PAR-7 | A milestone with a stale bank or no stock stays needed |

Unit tests NUM-1…4 (stub authority, always run) pin the port's behaviour.

Run it:

```
javac -d E <engine src at 04fe81e>/pf/*.java && cp <engine>/data/numeric/firemaking-owned-stock.json E/numeric/
javac -d P -cp <main>:<r02> research/pathfinder-goals/reconcile/*.java
java -cp P:<main>:<r02>:E ...goals.reconcile.EngineParity [facts dir]
```

## Path to one system for every skill (engine lane, needs its owner)

The goal planner's knowledge holds 794 banked recipes from Banked Experience (BSD-2). The engine's `pathfinder.numeric-methods/1` model accepts methods that consume exactly one unique item and need a reusable tool, with rewards that never decrease as the level gate rises.

| Skill | Recipes | Fit as-is | Several inputs | Secondaries | Random/custom | Input shared by recipes | Reward drops as level rises |
|---|---|---|---|---|---|---|---|
| Construction | 39 | 14 | 0 | 25 | 4 | 4 | 4 |
| Cooking | 69 | 63 | 0 | 6 | 0 | 2 | 15 |
| Crafting | 144 | 75 | 0 | 69 | 5 | 6 | 19 |
| Farming | 41 | 41 | 0 | 0 | 0 | 0 | 19 |
| Firemaking | 16 | 16 | 0 | 0 | 0 | 0 | 3 |
| Fletching | 95 | 31 | 0 | 64 | 0 | 6 | 11 |
| Herblore | 160 | 61 | 4 | 68 | 31 | 15 | 15 |
| Hunter | 18 | 18 | 0 | 0 | 0 | 0 | 0 |
| Prayer | 164 | 115 | 0 | 49 | 0 | 19 | 1 |
| Sailing | 8 | 8 | 0 | 0 | 0 | 0 | 0 |
| Smithing | 32 | 16 | 0 | 16 | 0 | 7 | 8 |
| Thieving | 8 | 4 | 0 | 3 | 1 | 0 | 0 |
| **All** | **794** | **462** | **4** | **300** | **41** | **59** | **95** |

These are **genuine model limits, not data gaps.** Exporting only the fitting subset would silently drop methods, which is an arbitrary limit the owner ruled out. So the proposal to the engine owner is a model extension, not a data dump:

1. **Secondary inputs per action** (300 recipes), for example unfinished potion plus secondary → potion.
2. **Rewards that are not monotonic in level** (95), solved by choosing the best method per level stage instead of assuming monotonic rewards.
3. **One input feeding several methods** (59), for example a herb into different potions.
4. **An optional tool:** many skills need none.
5. **Recipe chains** (output used as input), which the goal planner already handles: herb → unfinished → finished.

Once the engine declares a skill, the goal planner defers to it immediately. No planner change is needed; the authority's `declaredSkills()` decides. The planner's provisional projection for that skill then stops being computed. Firemaking's own coverage (16 log types here versus 4 qualified methods) is likewise for the engine and Firemaking owners to decide. Nothing here changes the qualified Firemaking boundary.

## numeric/2 timed-bank contract (R2 owner response, reconciled)

`NumericRequests` follows ADDENDUM-PF-E05 exactly, preserving historical evidence semantics:

| Evidence | Sent as |
|---|---|
| Current, complete bank | `numeric/1`, `account/2`, bank `CURRENT` (the unchanged path) |
| Saved bank **with** a host-qualified origin | `numeric/2`, `account/3`, bank `HISTORICAL` with `provenance {TIMED_BANK_CAPTURE, capturedAtUtc (original capture time), origin}`. **No `capturedRevision`.** |
| Saved bank **without** a qualified origin | **Omitted** ("unqualified evidence is omitted, never sent") |
| Partly seen bank, inventory that isn't current | **Omitted** |

The R2 adapter sent a saved bank as `numeric/1` HISTORICAL with an invented `capturedRevision: 0`. **That is removed.** No revision or capture field is ever invented.

- The capture time comes from the central snapshot (`ContainerObservation.observedAt`).
- The central snapshot doesn't yet carry a qualified capture origin. Today a saved bank therefore never reaches the authority, and the planner shows it only as "last seen, not proof of now". COORDINATION.md request 4 asks the central and native owners for the origin.

Against the real engine (`04fe81e`), **9/9** (PAR-1…9):

- PAR-8: a saved bank with a qualified origin is answered on numeric/2 by `pf-e05` as conditional stock only.
- PAR-9: without an origin, the bank is omitted. No MALFORMED, no conditional coverage.
- Unit tests: NUM-5…7.

## Not reconciled here (needs the engine owner)

- Per-skill evidence status: **fixed in this pass.** A saved level now travels as `levelStale` from the central snapshot, is sent to the authority as STALE, proves a requirement only when it already meets it, and otherwise shows unknown (STALE-1).
