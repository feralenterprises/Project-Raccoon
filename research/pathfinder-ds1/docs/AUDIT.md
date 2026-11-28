# PATHFINDER-DS1-001 audit of existing functionality

Audited 2026-11-28. Read-only for every repository except where noted under "Changed".

## Baselines examined

| Repo | Ref | SHA | Notes |
|---|---|---|---|
| feralenterprises/Burrow | `main` | `67b7d84804ac471692bd1785ae52a14be4b06c9d` | The `pathfinder` package is identical to playtest |
| feralenterprises/Burrow | `test/tpt-windows-playtest` | `eb962df3962eb56b258ee065e50c9ee1d457e479` | Same SHA as Research B's pinned Burrow donor |
| feralenterprises/Project-Raccoon | `test/r02-windows-playtest` | `bf22e99e936939270b6d457d0aa21416a43f9de9` | Lane D Pathfinder / Quests panels |
| feralenterprises/Project-Raccoon | `main` | `e2842611f1f6e13d84b1ce04209ff2dbeec69e14` | Base of this research branch |
| Governance | Raccoon #1 (canonical roadmap), #5 (Research B: Quest & Progression) | | #1 entry 2026-11-28 15:12 UTC adds money-making scope to Pathfinder |

## Burrow Pathfinder (donor, read-only)

**Reusable patterns, all kept in this prototype:**
- Evidence discipline in `ProgressionAdvisor`, `QuestPointChecks` and `QuestSupplyChecks`: unknown stays unknown, and a partial bank can prove presence but never absence.
- `QuestSkillGates`: start requirements are kept separate from later or boostable ones. Example: The Knight's Sword's 10 Mining is "later", which agrees with the Wiki.
- `QuestXpOpportunities`: quest XP is offered as an option, never as a forced order. Its two entries (Waterfall 13,750/13,750; Knight's Sword 12,725) agree with the Wiki.
- Several facts agree with the Wiki: `ResearchCombatLoadouts` (green d'hide body needs DS1), `SkillRoadmapCatalog` (Corsair Cove Resource Area after DS1), and `GuideQuestOrder` (Black Knights' Fortress 12 QP, Below Ice Mountain 16 QP, DS1 32 QP).

**Gaps and defects for Dragon Slayer I:**

| # | Finding | Status |
|---|---|---|
| B1 | DS1 is only a selectable target, `quest:Dragon Slayer I`, labelled "Target only; prerequisites and current completion unverified". Its graph is the quest plus a 32 QP notice. There is no route to the quest points, no items, ship, map pieces or GP, and no Ironman or membership distinctions. | Confirmed (source). This is what the prototype replaces. |
| B2 | `ProgressionAdvisor.FREE_QUESTS` spells "Vampire Slayer"; `GuideQuestOrder` uses "Vampyre Slayer", so they never match. It also lacks Misthalin Mystery, X Marks the Spot, The Corsair Curse, Below Ice Mountain, The Ides of Milk, Learning the Ropes and Mudfoot's Big Adventure. On free worlds these are shown as members quests that cannot be started. | Confirmed (source). Fix branch below, not compiled here. |
| B3 | The 32 QP value came from an ironman.guide note marked UNVERIFIED. | Now verified on the Wiki (rev 15405352). |
| B4 | The Quest Month update of 3 November 2026 changed quest rewards (Pirate's Treasure 800 Cooking; Prince Ali Rescue 500 Smithing and 500 Crafting; Ernest the Chicken and Shield of Arrav lamps). None of these are in Burrow. | Confirmed absent. In the catalog now. |
| B5 | The money table in `SuggestionEngine` uses ironman.guide coin estimates, says "market value is not modelled" for mains, and is not linked to any goal's funding need. | Confirmed (source). Replaced here by goal-linked funding. |

## Raccoon (successor)

- Lane D Pathfinder and Quests are panels over frozen review data with typed evidence (`Evidence`, `EvidenceStatus`, `QuestState`). There is no DS1, quest-point route or GP logic.
- **Reused:** the evidence states. They are mirrored, not imported, so the prototype stays independent of the `r02` source set, as #5 requires.
- **Not changed:** `main`, `foundation`, `test/r02-windows-playtest` and all lane branches.

## Discrepancy noted

The ticket cites an unguided FL-SIM-005 player with more than 57,000 GP and 0 QP, and a guided counterpart at 23 QP by turn 20. Issue #1 cites a partial DS1-001 baseline of turn 30, 0 QP and 30,825 GP. These look like different data points. Neither was used to tune recommendations.

## Changed

- Raccoon: new isolated branch `research/pathfinder-ds1-001` (this directory only).
- Burrow: new branch `fix/pathfinder-f2p-quest-list-20261128` with finding B2 and a JUnit regression. It is not merged. It was not compiled here, because the RuneLite Maven host is blocked from this environment, so it needs a Java 17 test run.
