# Desert Treasure II reference map — coverage checklist

Legend: ✅ covered and Wiki-sourced, with the Quest Helper cross-check where one exists · ◐ covered, single-source or partial · ☐ not covered.

## Requirements and scope

| # | Requirement | State | Notes |
|---|---|---|---|
| 1 | Requirements to start | ✅ | 6 skills (Magic 75, Firemaking 75, Thieving 70, Herblore 62, Runecraft 60, Construction 60), all not boostable, plus the Ancient Magicks spellbook. The Wiki marks these "required to start". |
| 2 | Requirements needed later | ✅ | 9 required items, flagged *needed later* with no when or how. Combat gear and food are listed but not tracked. 3 items are obtainable during the quest and never block. |
| 3 | Quest requirements | ◐ | 7 direct quests plus a 41-quest full tree, which matches Quest Helper exactly. The Wiki doesn't say whether each is needed to start or later, so the map shows **timing not stated** and doesn't guess. |
| 4 | Optional recommendations | ✅ | 6 from the Wiki, plus 5 that only Quest Helper lists, marked single-source. |
| 5 | Combat prep as its own branch | ✅ | Optional branch, kept separate from the requirements. |
| 6 | Hard gates kept separate from boss advice | ✅ | 13 hard gates, alphabetical. Advice for the 4 main bosses (Wiki attack styles and weaknesses). Protection-prayer advice for 4 more and freeze advice are single-source. |
| 7 | Required items and quantities | ✅ | Death 8, Chaos 16, Blood 2, Water 4, Soul 2, Air 3, Fire 2, ring of visibility, facemask or Slayer helmet. The Wiki and Quest Helper agree on every quantity. |
| 8 | Where to get missing items | ✅ | Shops and prices for all 7 runes. Crafting routes for blood and soul runes. Rasolo for the ring (free). Slayer masters for the facemask (200 coins). |
| 9 | Stale or unavailable bank shows unknown, not missing | ✅ | Shown in the demo render: Death runes read "Bank is stale: unknown, not missing. Last seen 120 (not proof of now)". Carried blood runes still count as have. |
| 10 | Rewards and unlocks | ✅ | 5 QP, 3 × 100k XP lamps (combat skills at 60+), Ring of shadows. Unlocks: ancient rings, Forgotten Four bosses, chromium ingots, the Scar essence mine, Demonic Brutus. |
| 11 | Citations | ✅ | Every fact carries a Wiki URL and retrieval time, and/or a Quest Helper file:line at a pinned commit. |
| 12 | Redistribution clearance before import | ✅ / held | Quest Helper and RuneLite: BSD-2, verified. Wiki: facts only, CC BY-NC-SA; **shipping inside the plugin is held for owner sign-off**. Nothing was imported into the plugin bundle. |
| 13 | No walkthrough, step tracker, puzzle solutions or route | ✅ | No section names, no quest order, no mechanics. A grep of the JSON for mechanic and section terms returns nothing. |
| 14 | Quest Helper used as a cross-check, not a blueprint | ✅ | The Wiki is primary throughout. Quest Helper only confirms facts, or is labelled single-source. |
| 15 | Rendered map | ✅ | HTML with the dock, zoom, pan, fit, jump-to-goal and back, rendered with no account and with the demo account. 0 node overlaps, 0 script errors in headless Chrome. |

## Known gaps (not claimed)

- ☐ **Quest start/later timing.** No source states it, so it is left unclassified.
- ◐ **Four boss levels conflict** (Vardorvis 572 vs 553, Leviathan 593 vs 577, Duke Sucellus 538 vs 519, Whisperer 587 vs 568). The Wiki value is shown and the Quest Helper value is kept.
- ◐ **Boss attack styles and weaknesses** come from the Wiki pages for the *standalone, post-quest* bosses. The quest versions are weaker.
- ◐ **The DT1 either/or** (10 Slayer or Plague City started) is Quest Helper-only. The Wiki DT1 page has not been checked for it.
- ◐ **Combat gear and food** are not tracked: they are a judgement call, not a single item.
- ☐ **The spellbook** isn't read by the fixture or the live client yet, so it always shows `?`.
- ☐ **Combat readiness** is not inferred from stats, so the hard gates show `?`. This is by design.
- ☐ **Wiki page revision IDs** are not recorded. The revision API is blocked by robots, so retrieval times are used instead.
- ☐ **Not wired into the plugin's GoalPlanner or sidebar.** This is deliberate: design lane only, pending review.
