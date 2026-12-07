# PF-OBJ-CONTRACT-1 — Objectives contract: Feral Files ↔ Pathfinder (complete draft v2)

**Status: COMPLETE DRAFT FOR REVIEW.** The owner approved it in principle on Dec 7, 04:10. **No native wiring** until this text is approved.
Objective resume stays **deferred**. Supersedes the v1 draft (`f1aae1f`), which is kept in history.

## 0. Principles

1. **One store.** Feral Files (OBJ-001 / GOALS-001: `ObjectiveService`, `ObjectiveBook`, `ObjectiveBookFile`) is the only
   persistent store of player objectives. Pathfinder keeps no competing store, cache file or shadow list.
2. **One account intelligence.** All evidence comes from the Central Account Intelligence snapshot, and numeric figures from the
   single numeric authority. Neither side adds a collector.
3. **One network.** Every destination resolves to nodes of the one connected progression network. Destinations share
   nodes; they never fork copies.
4. **Hypothetical by default.** Anything Pathfinder explores is unsaved until the player explicitly saves it.
5. **Nothing invented.** Completion only from verified evidence; missing evidence is UNKNOWN, never zero or done.

## 1. Destination model (extensible)

A destination is a typed, versioned value. Feral Files stores it; Pathfinder resolves it.

```
Destination {
  type: String            // registered type id, see table; unknown types are preserved, never dropped
  version: 1
  key: String             // type-specific identity (quest id, skill id, item-set key, diary tier id…)
  measure: STATE | LEVEL | XP | QUANTITY | POSSESSION | EQUIPPED | COUNT
  target: Long | null     // QUANTITY/LEVEL/XP/COUNT target; null for STATE/POSSESSION/EQUIPPED
  pieces: [Piece] | null  // item-bearing types; Piece = { key, label, acceptedIds[≥1], quantity ≥1 }
  label: String
}
```

| type | measure | Network resolution | Completion evidence (authority) |
|---|---|---|---|
| `quest` | STATE (FINISHED) | `quest:<ID>`, the whole requirement journey | Central quest state |
| `quest-start` | STATE (STARTED) | `start:<ID>` | Central quest state |
| `miniquest` | STATE | `quest:<ID>` (MINIQUEST) | Central quest state |
| `diary-tier` | STATE | `diary:<AREA>:<TIER>` | Central diary state |
| `skill-level` | LEVEL | `skill:<SKILL>:<L>` | Central skill XP → level |
| `skill-xp` | XP | `skill:<SKILL>:<level(target)>`; the exact XP is kept for the numeric authority | Numeric authority (observed XP) |
| `item-possession` | POSSESSION | one ITEM node per piece (any accepted id counts), with all sources and alternatives | CURRENT bank + inventory + worn only |
| `item-quantity` | QUANTITY | ITEM node with quantity `target`, with all sources and making routes | CURRENT holdings; the numeric authority for production projections |
| `equipment-set` | EQUIPPED or POSSESSION | one ITEM node per slot piece plus each piece's wear requirements (skills, quests) | Worn items (EQUIPPED) or holdings (POSSESSION), CURRENT only |
| `aggregate` | STATE | `GOAL:<ID>` (for example `GOAL:QUEST_CAPE`) requiring member destinations | Derived from member evidence only |
| `count` | COUNT | not in the network; shown with its Feral Files progress | Feral Files evaluator (KC, laps) |
| *future* | any | resolved when a resolver for `type` is registered | as the resolver declares |

**Extensibility rules:**
- A new category (for example a collection-log slot, combat achievement or minigame unlock) is a new `type` with a
  resolver in Pathfinder and an evaluator in Feral Files. There is no schema break.
- An unregistered `type` stays stored and shown, with status `NOT_IN_NETWORK` and its Feral Files progress. It is never deleted or rewritten.
- Mapping of today's Feral Files requirement kinds:
  - `SKILL_XP` → `skill-xp`;
  - `ITEMS` → `item-possession`, whose pieces keep their accepted ids;
  - `COUNT` → `count`;
  - `DELTA` (login session) → not a destination, so it is excluded.
- Feral Files gains one additive requirement kind, `DESTINATION(Destination)`, for the other types. Existing files stay valid. The
  `ObjectiveBookFile` version bump and migration belong to the Feral Files lane.

## 2. Snapshot: `pathfinder.objectives/2`

Published by a read-only adapter in the objective package, owned by the Feral Files lane.

```
ObjectivesSnapshot { schema, account, availability: NONE|SIGNED_OUT|LOADING|READY|READ_ONLY, readAt,
                     entries: [ { objectiveId, title, state: ACTIVE|PAUSED, origin: SAVED,
                                  destinations: [Destination], feralFilesStatus: OPEN|COMPLETED_VERIFIED } ] }
```

- Only open objectives (ACTIVE, PAUSED) are published as targets. Closed ones never re-enter planning.
- PAUSED objectives are shown, but by default are excluded from shared opportunities.
- The adapter exposes no write method. Saving goes only through `ObjectiveService`'s public creation API, invoked by an
  explicit player action (§4).

## 3. Planning semantics

`GoalPlanner.planObjectives(destinations, account)`, implemented for quest, diary, aggregate and skill-level
destinations:

**3.1 Shared opportunities.** An outstanding node is an opportunity when it lies on the mandatory journey of two or
more active destinations, a destination never counting as its own opportunity. Opportunities are ordered by number of
objectives served, then actionability. Lower skill milestones implied by a higher shared one are collapsed. Each
opportunity names exactly which objectives it serves. Alternatives and full knowledge stay intact.

**3.2 Resource conservation: no double-counting.** One plan-wide ledger:
- **Consumed** items: demand is the sum over every unfinished owner on any active destination's mandatory path. For example,
  8 + 5 death runes need 13. Twelve runes cover DT2 alone but not DT2 with A Tail of Two Cats (verified by probe XOBJ-DC).
- **Kept** items (tools, equipment) are needed once, however many destinations use them.
- **Possession and quantity destinations** add their target to the same ledger as quest consumption. An `item-quantity` target of
  100 plus a quest consuming 10 of the same item needs 110 on hand to satisfy both, so the item is never counted twice.
  An `equipment-set` piece that a quest consumes is flagged as a conflict, never silently satisfied.
- **Owned stock** is allocated once across destinations, and **XP** is never credited twice. One milestone node serves every
  destination that needs it, and banked-XP projections reserve their inputs (numeric authority `reserve`).
- A finished destination, or anything below finished work, reserves nothing.

**3.3 Single-goal preservation.** For every destination, its node statuses and completion inside a set equal its
single-goal plan. The only exception is a consumed-item node whose plan-wide demand is larger, and that difference is shown
("13 across 2 quests"). Verified by probes SOLO-1 (0 differing nodes of 861) and SOLO-2.

**3.4 Completion.** Each destination reports `pathfinder.completion/1`:
- `done + unknown + remaining = total`, with a denominator fixed by the destination and the knowledge;
- untracked choices and required encounters are reported outside the total.

Feral Files' `COMPLETED_VERIFIED` is authoritative. If Pathfinder disagrees, the difference is shown as "evidence pending"
and never applied.

**3.5 Evidence currency.** Possession, quantity and equipment are satisfied only by CURRENT holdings. A historical (saved)
bank makes them UNKNOWN, labelled "last seen N", never done or zero (probe EVID-1). Combat readiness is never inferred,
so required encounters never complete anything on their own (probe FIGHT-2).

## 4. Hypothetical objectives

- These are session-only destinations (`origin: HYPOTHETICAL`), planned in the same call as saved ones and labelled "Exploring — not saved".
- They are never written to Feral Files, Pathfinder settings or any account file. They end with the session or an account switch.
- **Save** is an explicit player action per destination. It creates a Feral Files objective through `ObjectiveService`, and the
  result is read back through the snapshot, so Pathfinder never holds the saved copy itself.
- Objective resume stays deferred. Nothing restores hypothetical goals or prior sessions.

## 5. Availability and accounts

| Availability | Behaviour |
|---|---|
| NONE or SIGNED_OUT | Hypothetical only. Save disabled. |
| LOADING | Plan hypothetical; saved entries shown as "loading". |
| READY | Saved and hypothetical planned together. |
| READ_ONLY | As READY, with Save disabled and Feral Files' notice shown. |

Switching accounts drops every saved and hypothetical destination of the previous account from the plan.

## 6. Acceptance (qualification of the wiring, after approval)

1. The adapter has no write path; `ObjectiveBookFile` is byte-identical after any Pathfinder session with no explicit Save.
2. Hypothetical goals never persist (restart: none restored).
3. Each mapped destination type resolves to the documented node or is `NOT_IN_NETWORK`; unknown types are preserved.
4. No double-counting: consumed sums, kept once, possession or quantity added to the same ledger, owned stock allocated once.
5. Single-goal preservation holds for every destination.
6. Completion: invariant holds; Feral Files COMPLETED wins; historical evidence never completes possession; encounters never complete.
7. Account switch and every availability state behave as in §5.

## 7. Ownership and order

1. Owner approves this text.
2. **Feral Files lane** (OBJ-001 / GOALS-001 owner): the `DESTINATION` requirement kind with evaluators for the item and
   equipment types, plus the read-only snapshot adapter.
3. **Claude (goals lane):** resolvers for `item-possession`, `item-quantity` and `equipment-set` (planner support pending), plus the
   session hypothetical list.
4. **Native wiring** after 1–3, independently qualified, HOLD before activation.

**Implemented today**, on fixtures only: quest, quest-start, miniquest, diary-tier, aggregate and skill-level destinations; shared
opportunities; consumed-stock ledger; per-objective completion.
**Pending:** item, quantity and equipment resolvers; the Feral Files additions; wiring.
