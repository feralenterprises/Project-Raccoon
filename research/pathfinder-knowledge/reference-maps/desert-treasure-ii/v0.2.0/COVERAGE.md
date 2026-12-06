# DT2 gold-standard coverage (v0.2.0), against the owner directive

Legend:

- ✅ done and verified;
- ◐ partial;
- ☐ not done (the reason is given, and genuine limits are separated from choices).

Engine: `dev/pathfinder-goals` `d30d8f8`. Counts are from `plans/sub-fresh-account.json`: 182 nodes for DT2.

## §3 network depth

| Item | State | Detail |
|---|---|---|
| All 41 prerequisite quests | ✅ | 38 quests and 4 miniquests, counting DT2. Matches the Wiki list exactly. Plague City appears only through the either/or. |
| Every meaningful recursive dependency | ✅ | Full recursion with no depth limit; completed branches expand too. Also shown: 3 "quest started" requirements, 4 quest-point gates (each with every candidate quest), 2 "check in game" requirements, and 1 either/or. |
| Skill requirements | ✅ | 62 skill milestones. DT2's 6 are "to start" and not boostable (from the sheet). Each lists every training method, boost and banked-supply chain. |
| Required items and quantities | ✅ | 9 items with exact quantities. Combat gear and food are listed but untracked (player's choice). |
| Alternative items | ✅ | Facemask or any of 44 Slayer helmet variants. Recommendations list their own alternatives. |
| Item acquisition methods | ◐ | 11 routes, joined into the network. Shops, crafting, NPCs and recipes are covered. Monster drops are ☐: no cleared drop source (a genuine rights limit). |
| Combat preparation | ✅ | An optional branch with 13 required fights (levels and the source conflict) and 9 advice nodes. It never gates. |
| Optional recommendations | ✅ | 11 (6 from the Wiki, 5 single-source), with ownership judged on current evidence. |
| Rewards and unlocks | ✅ | 9, placed above the destination; earned (gold) once the quest is finished. |
| Additional progression opportunities | ◐ | Quest-point options, "serves several" skills, and every quest re-plannable as a destination. Wider opportunity mining (for example, diaries unlocked along the way) is not done yet. |
| Every meaningful node explorable | ✅ | "Expand all" reaches 182/182. Every node has a dock. |

## §4–7 visual and living behaviour

| Item | State | Detail |
|---|---|---|
| Branching and converging map, zoom/pan/fit, back, persistent destination | ✅ | Prototype and client map |
| Expand/collapse, progressive disclosure | ✅ | Completed and faded branches start collapsed; "+N" badges show hidden nodes |
| Gold completed / illuminated relevant / gray unnecessary / unknown | ✅ | Engine `relevance`; tests REL-1…5, LIVING-1…3 |
| Faded paths re-light when evidence changes | ✅ | Death runes: owned → routes fade; 0 → routes lit (REL-1, REL-2) |
| Stale or unavailable evidence is distinct, never missing | ✅ | REL-3, REL-4; stale-bank render |
| Big Tree and Close-Goal view of the same plan | ✅ | VIEW-1…3 |
| Authentic OSRS sprites | ◐ | Items: the client map draws real item art at runtime. Skills: ☐, because the shared `NativeSprite` catalogue has no skill icons (a cross-lane UI-framework change). The HTML prototype can't redistribute art (genuine). |

## §8–11 intelligence

| Item | State | Detail |
|---|---|---|
| Alternatives judged against account type | ✅ | Verified `accountType` comes from the central snapshot; a route marked `notFor` a type is locked (TYPE-1) |
| … current skills, unlocks, banked supplies, XP | ✅ | Existing planner behaviour, kept |
| … estimated time | ☐ | No cleared rates data (genuine) |
| … resource costs | ◐ | Shop prices are shown per route; no totals or GE pricing yet |
| … player preferences | ☐ | No preference source Pathfinder may read (genuine) |
| Central Account Intelligence only | ✅ | The duplicate host collector is removed; host files are byte-identical to `7347b49` |
| Reusable generator, no hand-coded maps | ✅ | One planner plus fact-sheet data; DT2 is the first sheet |
| Quest boundary | ✅ | No walkthrough, steps, puzzles, encounter order or in-quest route |

## Still open

- **Spellbook evidence.** It needs a central projection, so the spellbook shows "?" until then.
- **Fact sheets for other quests.** These are held on Wiki redistribution clearance. Without one, a quest shows its Quest Helper-derived network only.
- **The two "check in game" requirements** stay unknown by design.
