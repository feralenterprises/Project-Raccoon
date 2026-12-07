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

**Verification evidence (all 24).** The proposed entries were checked with `SpriteIdCheck`'s own parsing rules (nested `gameval` classes with aliases, and legacy constants) against the pinned sources:

- `gameval/SpriteID.java` sha256 `79bfb6d3…63bf0a8`
- `SpriteID.java` sha256 `431aaac9…bf721b8e794`

The 23 skills from Attack to Construction are `SOURCE_VERIFIED`: the id matches both constants.

**Sailing: proposed verified contract.** `Staticons2.SAILING` = 228 at the pinned client; there is no legacy `SKILL_SAILING`, and no legacy constant uses id 228. The proposal is a declared `GAMEVAL_ONLY` entry: the legacy constant is null and the entry is explicitly marked. `SpriteIdCheck` would then require three things:

1. the `gameval` constant resolves to the declared id;
2. the legacy file has **no** constant of the entry's legacy-style name;
3. no legacy constant uses that id for anything else.

It would report `SOURCE_VERIFIED_GAMEVAL_ONLY`. Sailing passes all three today. This keeps both-constants verification for every entry that has both, and verifies Sailing as strictly as the pinned sources allow. Owner decision: adopt this rule, or keep Sailing unresolved until a client version adds the legacy constant.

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

## Request 4: qualified capture origin for saved banks

**Owners:** Native Account Intelligence, together with the Firemaking native lane's bank custody work (PF-N01, bank custody candidate `a61b93a`). This stays within their existing qualification gates.

**Ask:** when a saved (HISTORICAL) bank is admitted to the shared snapshot, carry its qualified capture origin alongside the existing `observedAt`. The values are the ones `pathfinder.numeric/2` accepts: `ACCEPTED_HOST_CAPTURE` or `SAME_ACCOUNT_STORE_RESTORE`. Per ADDENDUM-PF-E05, the host qualifies account, world, mode, clock and freshness before a capture may be sent. Pathfinder must not invent this.

**Pathfinder side (done, inert):** `SnapshotAccount` passes the capture time. `NumericRequests` sends a timed numeric/2 capture only when an origin is present, and omits the bank otherwise. This is verified against the real engine (PAR-8, PAR-9).

## Request 3 (information): numeric authority model extensions

See `reconcile/RECONCILIATION.md`. The engine owner decides whether `pathfinder.numeric-methods` gains secondary inputs, rewards that aren't monotonic in level, inputs shared between methods, and an optional tool. Until then the goal planner defers to the engine for every skill the engine declares, and marks every other skill provisional.
