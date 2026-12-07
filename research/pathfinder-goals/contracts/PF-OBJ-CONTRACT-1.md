# PF-OBJ-CONTRACT-1 — Feral Files objectives → Pathfinder (draft for review)

**Status: DRAFT, REVIEW REQUESTED.** No native wiring exists or will be added before this is approved. The planner side,
`GoalPlanner.planObjectives`, is implemented and tested on fixtures only (`dev/pathfinder-goals-r2`, XOBJ-1..3).

Owner decision R3 §3:
- Feral Files is the authoritative source of saved, player-selected progression objectives.
- Pathfinder consumes them through a shared contract and reports opportunities that advance several goals at once.
- Hypothetical and exploratory goals are supported and are never saved automatically.
- The deferred objective-resume feature stays deferred.

## 1. Authorities (one of each, nothing duplicated)

| Concern | Authority | Pathfinder's role |
|---|---|---|
| Which objectives the player saved, and their lifecycle state | Feral Files: `objective.ObjectiveService` / `Objectives.Board` (OBJ-001, GOALS-001) | Read only. Never writes, reorders, pauses, completes or archives. |
| Whether an objective is COMPLETED | Feral Files `ObjectiveEvaluator` (verified Central Account Intelligence evidence) | Displays Feral Files' state. Where its own journey view disagrees, Feral Files wins and the difference is shown as "evidence pending". |
| Account evidence (skills, quests, bank, spellbook, bank origin) | Central Account Intelligence snapshot | Consumes as today. No Pathfinder collector. |
| Numeric progress (XP, owned-stock projections) | The engine numeric authority (numeric/1, numeric/2) | Consumes as today. |
| Journey, alternatives, shared opportunities | Pathfinder planner (one connected network) | Produces advice only, with no persisted state. |

## 2. Shape: `pathfinder.objectives/1`

Feral Files publishes a read-only snapshot. An adapter in the shared objective package, owned by the Feral Files lane,
translates `Objectives.Board` into this shape:

```
ObjectivesSnapshot {
  schema: "pathfinder.objectives/1"
  account: String                 // ObjectiveBook.account (live-xxxxxxxxxxxx | single letter)
  availability: NONE | SIGNED_OUT | LOADING | READY | READ_ONLY   // Objectives.Availability, verbatim
  readAt: Instant
  entries: [ObjectiveEntry]       // open objectives only (ACTIVE, PAUSED); closed ones are not progression targets
}
ObjectiveEntry {
  objectiveId: "obj-<16 hex>"     // Objective.id, never re-minted
  title: String
  state: ACTIVE | PAUSED
  origin: SAVED                   // always SAVED here; HYPOTHETICAL exists only inside a Pathfinder session
  targets: [Target]               // one per Objective.Requirement
}
Target {
  kind: SKILL_XP | ITEMS | COUNT | DELTA | PROGRESSION
  networkId: String | null        // the planner destination, or null when not in the progression network
  targetXp: Long | null           // SKILL_XP only: exact XP, kept (the level is derived, never the reverse)
  unsupportedReason: String | null
}
```

### Mapping of existing requirement kinds (no Feral Files change needed)

| `Objective.Requirement.Kind` | `networkId` | Planner behaviour |
|---|---|---|
| `SKILL_XP(key, targetXp)` | `skill:<KEY>:<level for targetXp>` | A skill milestone node. The exact `targetXp` stays with the numeric authority for completion. |
| `ITEMS(pieces[acceptedIds])` | `items:<requirement key>` (proposed) | **Gap:** the planner has no item-set destination yet. Proposed as an ITEM node per piece, any accepted id counting, sources from knowledge. Until then the target is shown with `unsupportedReason = "item destinations pending"`. |
| `COUNT(kcKey, target)` | null | Shown, but not part of the progression network: "kill counts are tracked by Feral Files". |
| `DELTA` (login-session gain) | null | Excluded: session-scoped, not a progression destination. |

### Proposed addition (needs Feral Files owner review)

`Requirement.Kind.PROGRESSION(key = network id)` would let the player save a Pathfinder destination (quest, diary tier,
`skill:X:L` or a `GOAL:` aggregate) as a Feral Files objective. Completion is still evaluated only by Feral Files from verified
evidence (quest state, diary state, skill XP). This is the only change requested of the Feral Files model. It is
additive: existing objective files stay valid, and the `ObjectiveBookFile` schema version is bumped by the Feral Files lane.

## 3. Hypothetical and exploratory goals

- A Pathfinder session may add any destination as `origin: HYPOTHETICAL`. It is planned identically, in the same call
  (`planObjectives(saved ∪ hypothetical)`), and is visibly labelled "Exploring — not saved".
- Hypothetical goals are never written to Feral Files, the Pathfinder session file or any account store. They end with the
  session, and nothing resumes them (the deferred objective-resume feature stays deferred).
- Saving is an explicit player action ("Save to Feral Files"). It calls `ObjectiveService` through its own public creation API,
  after the PROGRESSION kind is approved. Pathfinder never saves on the player's behalf.

## 4. Planner contract (implemented)

`GoalPlanner.planObjectives(List<String> goalIds, Account, boolean)` returns the normal plan, plus:

```
objectives: {
  schema: "pathfinder.objectives-plan/1",
  goals: { <goalId>: { goal, node, status | "NOT_IN_NETWORK", progress: pathfinder.completion/1 } },
  sharedOpportunities: [ { node, label, kind, status, serves: [goalId…], actionable } ],   // serves ≥ 2
  note: "Advice only. …"
}
```

- **One network:** shared requirements and shared consumed stock are planned once (`planDemand`), so 8 + 2 death runes need 10.
- **Own completion:** each objective's progress equals its single-goal completion (XOBJ-3). Another objective never inflates it.
- **Opportunities:** outstanding nodes needed by two or more objectives, a destination never counting as its own opportunity.
  They are ordered by how many objectives they serve, then actionability. Lower skill milestones implied by a higher shared
  one are collapsed. Alternatives and full knowledge are untouched.
- **Availability:**
  - `SIGNED_OUT` / `NONE`: hypothetical goals only.
  - `LOADING`: plan hypothetical goals and mark saved ones "loading".
  - `READ_ONLY`: plan as READY, and the Save action is disabled.
- **PAUSED** objectives appear in `goals`, but by default are excluded from `sharedOpportunities` (the player can include them).

## 5. Acceptance for review

1. The snapshot is read-only; the adapter has no write path into `ObjectiveBook`.
2. Hypothetical goals never appear in `ObjectiveBookFile` after a session ends (file byte-identical).
3. COMPLETED comes only from Feral Files; a Pathfinder disagreement is shown, never applied.
4. Switching accounts drops the previous account's saved and hypothetical goals from the plan.
5. Per-objective completion equals its single-goal completion; opportunities list ≥ 2 objectives each.

## 6. Ownership and order

1. **Owner review:** this document, and the PROGRESSION kind.
2. **Feral Files lane** (GOALS-001 / OBJ-001 owner): the snapshot adapter, and PROGRESSION if approved.
3. **Claude (goals lane):** the planner consumer (done), the ITEMS destination, and the session-side hypothetical list.
4. **Native wiring** only after 1–3, behind HOLD.
