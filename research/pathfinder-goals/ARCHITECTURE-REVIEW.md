# Pathfinder architecture review against the owner directive (2026-12-06)

**Scope.** This reviews the goal-network engine on `dev/pathfinder-goals` and the Desert Treasure II reference package (`dev/pathfinder-knowledge`, v0.1.0 and v0.2.0) against *Owner Vision & Visual Architecture Directive*.

**Status.** Development branches only. Nothing is pushed, merged, activated or qualified. Existing gates stand:

- Dragon Slayer I stays frozen at `d929b8b`.
- Firemaking is the only active integration slice.
- The research engine on `dev/pathfinder-engine` stays on hold at `04fe81e`.

## 1. Section by section

| § | Directive | Where it stands | Evidence |
|---|---|---|---|
| 1 | Living, account-aware network; fixed destination, evolving journey | ✅ The engine re-plans from the shared snapshot on every evidence change (`GoalSession.snapshot → rebuild`). The destination is fixed per plan and every node is re-evaluated. | GoalPlannerTests REL-1…5 |
| 2 | No arbitrary limits | ✅ There are no depth or size caps; recursion runs to the root, and completed branches now expand too. **Removed in this pass:** the 6+4 training-method cap and the 15-quest cap on quest-point options. The engine now emits every option and the views page them ("+N more"). Row wrapping and collapsing are presentation only and remove nothing. | `GoalPlanner.skillDetail`, `questPointOptions` |
| 3 | DT2 as the gold standard | ✅ In detail: <ul><li>all 41 prerequisite quests, recursively (38 quests and 4 miniquests in the tree, counting DT2);</li><li>the Plague City / 10 Slayer either-or, plus Desert Treasure I and The Restless Ghost as "started" requirements;</li><li>6 not-boostable start skills and the spellbook;</li><li>9 items with quantities and alternatives (the facemask accepts 44 Slayer helmet variants);</li><li>11 acquisition routes, joined into the network (blood altar → Runecraft 77, soul altar → Runecraft 90, Rasolo → Desert Treasure I started, Slayer master → Slayer 10);</li><li>13 hard-gate fights and 9 advice nodes (optional branch);</li><li>11 recommendations and 9 rewards/unlocks.</li></ul> Every quest node is itself plannable as a destination (`--subgoals`, "Make this the destination"). | `plan-*.json`, living-map render |
| 4 | Visual identity: sprites, branching, zoom/pan, collapse, context, persistent destination | ◐ In place: the branching/converging map, zoom/pan/fit, jump to destination, back, collapse/expand with "+N hidden" badges, the node dock, a persistent destination pill, and the Raccoon stone/gold palette. **Item sprites:** the client map now draws authentic item art from RuneLite at runtime (`AssetProvider.itemIcon`; nothing bundled). **Skill sprites:** not yet; see §2. The HTML prototype uses glyphs because it can't redistribute game art. | `PathfinderGoalMap.itemIcon` |
| 5 | Living map: gold completed, illuminated relevant, gray unnecessary (never deleted), unknown distinct | ✅ The engine computes `relevance` (COMPLETE, RELEVANT, UNKNOWN, OPTIONAL, BENEFIT, UNNECESSARY) and `actionable` for every node. Need flows down from the destination through unfinished nodes only. Owning enough of an item fades its routes; using it up lights them again (the logs example). A stale bank makes items and routes unknown, never missing. | REL-1…4, LIVING-1…3 |
| 6 | Big Tree and Close-Goal view of the same intelligence | ✅ `plan.views.closeGoal` lists ids from the same plan: actionable, outstanding, items to bring, choices, needs evidence, serves several, optional prep, benefits. Both the prototype and the dock read from it. | VIEW-1…3 |
| 7 | Progressive simplification without loss | ✅ Completed and faded branches start collapsed; relevant and unknown ones start open. "Expand all" shows every node (182/182 for DT2). | prototype check |
| 8 | Genuine alternatives evaluated against the account | ◐ Evaluated today: <ul><li>current skills;</li><li>quest unlocks;</li><li>banked supplies and banked-XP chains;</li><li>XP gaps;</li><li>boosts (with the sheet's "not boostable" honoured);</li><li>members-only quest-point options;</li><li>**account type** (new: verified `accountType` from the central snapshot; a route a sheet marks `notFor` an account type is locked for that type).</li></ul> Not yet: time estimates, resource cost totals, player preferences (see §2). | TYPE-1 |
| 9 | Central Account Intelligence only | ✅ **Fixed in this pass.** The goal map had its own host-side quest/diary collector, duplicating `NativeAccountIntelligence`'s `QuestDiaryProjection`. It is removed: the host plugin, host tests and host package are byte-identical to playtest `7347b49`. Pathfinder reads quests, quest points, diaries, coverage, skills, bank, carried items and account type only through `FixtureSnapshot`. All 48 diary keys match the central `DiaryTiers`. | CENTRAL-1…5 |
| 10 | Quest boundary | ✅ No walkthroughs, steps, dialogue, puzzles, encounter order or in-quest navigation. Fights are alphabetical, items are "needed later" only, and no quest section names appear. The `route` field orders *prerequisites* (preparation), never steps inside a quest. Quest Helper is a cross-check only. | sheet scope, JSON scan |
| 11 | Reusable intelligence; dependencies become goals | ✅ One generic planner plus data. Fact sheets (`pathfinder.reference-map/1`) are data any quest can have, loaded by `Knowledge.withFacts`; DT2 is the first. There is no per-quest code in the engine. Item routes also come generically from recipes (`Knowledge.producers`). | `Knowledge.withFacts` |
| 12 | Gates | ✅ No push, merge, activation or qualification, and no shared contract or UI-framework change (`src/main` untouched). See §3 for items that need coordinator review. | — |

## 2. Genuine technical limits vs arbitrary restrictions

**Genuine limits.** Each of these needs a capability that doesn't exist yet.

| Limit | Why it's genuine | Path forward |
|---|---|---|
| Skill sprites in the client map | The shared sprite catalogue (`src/main/.../NativeSprite`) has no skill icons. Adding them changes a shared UI asset contract owned by another lane. | Add skill `SpriteID` entries to `NativeSprite` through the UI-framework lane; the map then draws them exactly as it draws items. |
| Game art in the HTML prototype | Jagex art can't be redistributed in a repository or page. | The prototype stays on glyphs; the client draws real art at runtime. |
| Spellbook state | The central snapshot has no spellbook evidence, so the requirement honestly shows "?". | A central projection of the spellbook varbit through Native Account Intelligence. That is a central-lane change, not a Pathfinder collector. |
| Time estimates | Knowledge has XP per action, but no actions per hour or AFK rates. | Needs a cleared rates dataset. Methods are ordered by XP per action and say so. |
| Total resource cost of a route | Shop prices are sheet text; live GE prices exist only inside the host's bank observation. | Price-aware routes once the central snapshot exposes per-item prices to Pathfinder. |
| Player preferences | There is no preference store Pathfinder may read. | Read from a central settings source when one exists. Until then the player chooses in the UI and no route is forced. |
| Combat readiness | Stats and gear don't prove a boss is beatable. | Required fights stay "?" in the optional branch by design. |
| Fact sheets beyond DT2 | Sheets carry Wiki facts (CC BY-NC-SA). They are cleared for the design lane but **held** from shipping inside the plugin until the owner signs off. | After sign-off, a generic sheet importer (not per-quest code) can cover every quest. Until then, other quests show the Quest Helper-derived network without items, prep or rewards. |
| Drop and monster sources | No cleared drop-table source is imported. | Same rights path as the sheets. |
| Unclassified requirements | Two DT2-tree requirements (60% Tai Bwo Wannai favour; having talked to the Zamorak Mage after Enter the Abyss) can't be read from evidence. | They stay as "Check in game" nodes, never assumed. |

**Arbitrary restrictions, removed in this pass:**

- the 6+4 training-method cap;
- the 15-quest cap on quest-point options;
- not expanding completed quests (they now stay explorable, in gold);
- `Account.owned` counting a saved bank as ownership (items now need current evidence);
- the "+34 earlier quests" summary node in the v0.1.0 reference render (the engine-driven living map draws every node).

**Presentation choices, which are not limits:** rows wrap at 12 in the prototype and 8 in the client; branches start collapsed; methods are paged in the dock. Everything stays reachable.

## 3. Items for coordinator review

1. **Relationship to the research engine** (`dev/pathfinder-engine`, hold `04fe81e`).
   - That engine does bounded action-route search for the frozen Dragon Slayer I catalogue, plus numeric skill planning (`pathfinder.numeric/1-2`) for the Firemaking slice.
   - This goal-network planner does dependency networks, evidence and relevance across all quests and diaries.
   - **They overlap in per-skill XP planning** (XP table, banked supplies).
   - Proposal: no rewrite of either. Once the Firemaking slice is qualified, the goal network delegates numeric skill gaps to the qualified numeric contract through an adapter, keeping one numeric planner. Until then this planner's skill options stay advisory, inside the design lane.
2. **Dragon Slayer I freeze.**
   - No DS1-specific work was done.
   - The generic extractor fix `e1b5236` (two missed Java list builders) changed the extracted requirements of 12 quests in the shared graph, including `DRAGON_SLAYER_I`.
   - If the freeze covers DS1 data in the generic graph, that commit needs review before it lands.
3. **Firemaking slice rule** ("no new skill, planner rewrite").
   - This branch adds no skill content, and it doesn't touch the Firemaking slice, `dev/pathfinder-native` or the native collector.
   - It does extend the goal planner, which the owner asked for directly on 2026-12-06.
4. **Rights.** Wiki-derived sheets stay outside the plugin bundle (`Knowledge.bundled()` has no sheets; LIVING-4, FACT-0). Shipping them needs owner sign-off.

## 4. Verification run for this pass

- **GoalPlannerTests:** 53/53, including 19 new directive checks: FACT-0…5 (with FACT-2b), REL-1…5, PREP-1…3, TYPE-1 and VIEW-1…3.
- **GoalMapTests:** 35/35, including CENTRAL-1…5 and LIVING-1…4.
- **All 20 other R02 suites:** results and exit codes identical to base `7347b49`.
- **HostTests:** 409 passed, with the same 2 jar-build failures as base (the framework and workbench jars can't be built offline).
- **Living-map prototype:** headless Chrome; 0 script errors; 182 of 182 nodes reachable with "Expand all"; screenshots in the knowledge package.

## 5. Follow-up to the owner response (2026-12-06, second pass)

This pass is on `dev/pathfinder-goals-r2`, rebased onto canonical playtest `9578127`. The delivered `dev/pathfinder-goals` (`d30d8f8`) and its patches are unchanged.

| Owner priority | What was done |
|---|---|
| Reconcile with the research engine; one numeric authority | `NumericAuthority` port to the engine's `pathfinder.numeric/1`. For skills the engine declares, completion and owned-stock projections come only from the engine; everything else is marked PROVISIONAL. Verified against the real engine (`04fe81e`), 7/7. See `reconcile/RECONCILIATION.md`, which also lists the engine model extensions needed for one system across every skill. |
| Alternatives never become mandatory | Two leaks fixed: shared-supply reservation and quest-point planning no longer count alternative-only levels or quests, or finished ones. Property check over all 269 goals (ALT-INV). |
| Deduplicate across sources | `FactSheets` merges every source into one sheet per quest. Matched facts are kept once with every source listed; differences are recorded as conflicts. Consumed items needed by several quests add up across the plan. |
| Expand reusable knowledge | Items to bring, recommendations, fights and rewards for all 232 quests and miniquests from Quest Helper (BSD-2, bundled). Bundles keep each member's quantity; shared item collections resolve. |
| Route comparisons | Per alternative: still needed, XP to train, coin cost, secondary benefits. Time is explicitly not estimated (no cleared rates data). |
| Big Tree and Close Goal preserved | Both views unchanged in structure. Comparisons appear in both docks. Disclosure is progressive (alternative-only routes and other quests' rewards open on demand); "Expand all" reaches every node. |
| Skill sprites and spellbook evidence | Requests to the shared-system owners, with constants verified at the pinned client, are in `COORDINATION.md`. The Pathfinder side of both is built and inert. |
| Spoiler-free | Only preparation facts: items, recommendations, fights, rewards. No steps, sections, dialogue or puzzle content. |

Not done, and why:

- **Monsters, drops, minigames, transportation:** no cleared redistributable source has been imported yet. Shortest Path (BSD-2) transports and the Wiki's drop tables are the candidates. The research authorization covers studying them; redistribution still needs clearance per source.
- **Time estimates:** no cleared rates data.
