# PF-G-AC-DS1: independent verification of Dragon Slayer I facts in the goal network

Owner decision R3 §4: the generic-extractor side effect is acknowledged. This note verifies the corrected facts.
It is **not** authorization to unfreeze Dragon Slayer I.

## Scope and immutability

- The facts checked here are the `DRAGON_SLAYER_I` node of the goal-network graph
  (`src/r02/resources/.../pathfinder/goals/quest-helper-graph.json`). It was extracted from Quest Helper
  `DragonSlayer.java` and is read only by `pathfinder/goals/Knowledge.java`.
- The frozen DS1 work is engine candidate `d929b8b240188fc76df0287921bd1cfe5dacbef7` (PF-E02-R1). Its 40 changed files lie
  only under `research/pathfinder-engine/**` and `.github/workflows/pathfinder-engine.yml`.
- No Pathfinder goals commit (R2 or R3) touches either path. The frozen scenario, fixtures, engine behaviour and
  qualification evidence are therefore unchanged. Nothing here was re-run or edited.

## Verification

The independent source is the OSRS Wiki *Dragon Slayer I* page, read on 2026-12-07. Wiki text is research-only (CC BY-NC-SA)
and is not bundled; only the agreement is recorded here.

| Fact | Goal network (Quest Helper extract) | Wiki | Result |
|---|---|---|---|
| Start requirement | 32 quest points | 32 quest points (Champions' Guild) | ✓ |
| Items | Unfired bowl, Wizard's mind bomb, Lobster pot, Silk, Hammer, 3 Planks, 90 Steel nails, 2,000 Coins; Telegrab-or-10,000 coins either/or | Same set and quantities; the anti-dragon shield is obtained during the quest | ✓ |
| Combat equipment | "Combat equipment" | Implied by the encounters | ✓ (now UNTRACKED, a player choice) |
| Required encounters | Zombie rat 3, Ghost 19, Skeleton 22, Zombie 24, Melzar the Mad 43, Lesser demon 82, Elvarg 83 | Same levels; Wormbrain 2 is listed as optional | ✓ (Wormbrain correctly absent from the mandatory set) |
| Rewards | 2 QP; 18,650 Strength XP; 18,650 Defence XP | 2 QP; 18,650 Strength; 18,650 Defence | ✓ |
| Unlocks | Wear rune platebody, green d'hide body, dragon platebody | Same | ✓ |

**Result.** The corrected generic-graph facts agree with an independent source. The pre-fix state (`requires: []`, no items,
fights or rewards) was the error. Under R3 classification, the Telegrab either/or is an `UNRESOLVED_ITEM` (mandatory,
ownership unknown) and "Combat equipment" is `UNTRACKED`.
