# Pathfinder coordination requests (owner response 2026-12-06)

The owner asked Pathfinder to *"coordinate authentic skill sprites and spellbook evidence with their respective shared-system owners."* Pathfinder doesn't change either shared system itself. Both requests below are ready to act on, and the Pathfinder side of each is already built and inert until the owner's change lands.

All constants were checked against the pinned client, RuneLite 1.13.8 (`8397ec7131ec029bef30ab8ae835b3eb3ebffd9a`).

---

## Request 1: skill icons in the shared sprite catalogue

**Owner:** the UI-framework / shared asset lane (`src/main/.../ui/asset/NativeSprite.java`, checked by `SpriteIdCheck`; runtime provider `HostAssets.nativeSprite`).

**Ask:** add one `NativeSprite` entry per skill, named `SKILL_<SKILL>` (the planner's skill names), fetched at runtime like the existing entries. Nothing is bundled.

| Entry | Sprite id | `gameval.SpriteID` | Legacy `SpriteID` |
|---|---|---|---|
| SKILL_ATTACK | 197 | Staticons.ATTACK | SKILL_ATTACK |
| SKILL_STRENGTH | 198 | Staticons.STRENGTH | SKILL_STRENGTH |
| SKILL_DEFENCE | 199 | Staticons.DEFENCE | SKILL_DEFENCE |
| SKILL_RANGED | 200 | Staticons.RANGED | SKILL_RANGED |
| SKILL_PRAYER | 201 | Staticons.PRAYER | SKILL_PRAYER |
| SKILL_MAGIC | 202 | Staticons.MAGIC | SKILL_MAGIC |
| SKILL_HITPOINTS | 203 | Staticons.HITPOINTS | SKILL_HITPOINTS |
| SKILL_AGILITY | 204 | Staticons.AGILITY | SKILL_AGILITY |
| SKILL_HERBLORE | 205 | Staticons.HERBLORE | SKILL_HERBLORE |
| SKILL_THIEVING | 206 | Staticons.THIEVING | SKILL_THIEVING |
| SKILL_CRAFTING | 207 | Staticons.CRAFTING | SKILL_CRAFTING |
| SKILL_FLETCHING | 208 | Staticons.FLETCHING | SKILL_FLETCHING |
| SKILL_MINING | 209 | Staticons.MINING | SKILL_MINING |
| SKILL_SMITHING | 210 | Staticons.SMITHING | SKILL_SMITHING |
| SKILL_FISHING | 211 | Staticons.FISHING | SKILL_FISHING |
| SKILL_COOKING | 212 | Staticons.COOKING | SKILL_COOKING |
| SKILL_FIREMAKING | 213 | Staticons.FIREMAKING | SKILL_FIREMAKING |
| SKILL_WOODCUTTING | 214 | Staticons.WOODCUTTING | SKILL_WOODCUTTING |
| SKILL_RUNECRAFT | 215 | Staticons2.RUNECRAFT | SKILL_RUNECRAFT |
| SKILL_SLAYER | 216 | Staticons2.SLAYER | SKILL_SLAYER |
| SKILL_FARMING | 217 | Staticons2.FARMING | SKILL_FARMING |
| SKILL_HUNTER | 220 | Staticons2.HUNTER | SKILL_HUNTER |
| SKILL_CONSTRUCTION | 221 | Staticons2.CONSTRUCTION | SKILL_CONSTRUCTION |
| SKILL_SAILING | 228 | Staticons2.SAILING | **none in 1.13.8** |

**Decision needed from the owner:** Sailing has no legacy `SpriteID` constant at the pinned client, and `SpriteIdCheck` requires both. Either the check allows gameval-only entries, or Sailing waits.

**Pathfinder side (done, inert):** `PathfinderGoalMap.skillIcon` looks up `NativeSprite.valueOf("SKILL_" + skill)` and draws the icon through the existing asset provider. Until an entry exists, it draws the current medallion. No Pathfinder change is needed when the entries land.

---

## Request 2: spellbook evidence from Central Account Intelligence

**Owner:** Native Account Intelligence (`playtest/account-observation`, `NativeAccountIntelligence` / projections into `FixtureSnapshot`).

**Ask:** project the active spellbook as verified evidence on the shared snapshot, the same way quests and diaries are projected (`QuestDiaryProjection`):

- **Source:** `VarbitID.SPELLBOOK` = **4070** at the pinned client. RuneLite's own spellbook plugin reads the same varbit.
- **Values:** 0 = Normal, 1 = Ancient, 2 = Lunar, 3 = Arceuus. This is the mapping Quest Helper's `Spellbook` enum uses with `VarbitID.SPELLBOOK` (BSD-2-Clause, `077d2357`, `requirements/util/Spellbook.java`).
- **Shape:** for example `Evidence<String> spellbook()` with VERIFIED / STALE / UNKNOWN, like every other cell. A saved value must arrive as STALE: the spellbook can change at any time, so a stale value proves nothing.

**Pathfinder side (done, inert):**
- `Account.spellbook` and the planner's SPELLBOOK node evaluate a verified value: on the right book → done; on another book → a step; no value → "?" (BOOK-1).
- Once the snapshot carries the cell, `SnapshotAccount` needs a single line mapping VERIFIED values to `spellbook`.
- Pathfinder adds no collector of its own (directive §9).

---

## Request 3 (information): numeric authority model extensions

See `reconcile/RECONCILIATION.md`. The engine owner decides whether `pathfinder.numeric-methods` gains secondary inputs, rewards that aren't monotonic in level, inputs shared between methods, and an optional tool. Until then the goal planner defers to the engine for every skill the engine declares, and marks every other skill provisional.
