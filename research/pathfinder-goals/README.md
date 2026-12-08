# Pathfinder goals

Pathfinder goals let the player pick a goal and see a Slay-the-Spire-style branching map of everything between their account and that goal. Goals can be any quest, any miniquest, any achievement diary tier, all grandmaster quests, or every quest.

The engine, knowledge and UI live in the R02 plugin source. This folder holds the extractors that generate the knowledge, plus two example account files for the CLI.

| Part | Location |
| --- | --- |
| Planner engine (Java 11, `java.base` only) | `src/r02/java/com/feralenterprises/raccoon/playtest/r02/pathfinder/goals/` |
| Bundled knowledge (JSON) | `src/r02/resources/com/feralenterprises/raccoon/playtest/r02/pathfinder/goals/` |
| Full map, sidebar card, goal picker, session | `src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/` (`PathfinderGoalMap`, `GoalSidebar`, `GoalPicker`, `GoalSession`, `GoalMapModel`) |
| Tests | `GoalPlannerTests` and `GoalMapTests` under `src/r02test/java/...` |

## What it does

1. **Builds the requirement graph for the goal.** This covers prerequisite quests (recursively), quest starts, skill levels, quest points, combat level, diary tasks and the items they need. It also includes quest gates on training a skill at all; for example, Herblore needs Druidic Ritual.
2. **Evaluates the graph against the shared account snapshot.** It reads the same evidence as Home, XP Stash and Quests. Node states are:
   - **Completed:** evidence shows the step is done or the item is owned.
   - **Available:** the step can be done now.
   - **Locked:** a prerequisite is missing.
   - **Unknown:** there isn't enough evidence to say.
3. **Offers branches instead of forcing one route:**
   - OR requirements;
   - diary tasks that can be done two ways;
   - boost versus train;
   - bank supplies versus training methods;
   - which extra quests could close a quest-point gap;
   - every step that is available right now.
4. **Uses the bank.** Bank supplies are converted to XP through chained recipes; for example, herb, then unfinished potion, then potion. Each item is debited once across the whole plan, so two skills never count the same supplies.
5. **Lays out the map.** The goal is on top and prerequisites sit below. Rows are crossing-reduced and wide rows wrap. Each step's skill levels collapse into one "Skills for …" node, which can be expanded onto the map.

## Live evidence: Central Account Intelligence only

Pathfinder has no collector of its own. It reads the shared `FixtureSnapshot` that Native Account Intelligence projects (`QuestDiaryProjection`, `DiaryTiers`, bank/inventory/equipment observations, account type), through `SnapshotAccount`. An earlier host-side quest/diary reader on this branch duplicated that projection and was removed (owner directive §9). The host plugin, host tests and host package are byte-identical to playtest `7347b49`.

The rules for this evidence:

- Only VERIFIED quest rows become states. STALE (saved) rows and missing rows stay unknown.
- Quest Helper's split entries (Shield of Arrav gangs, Recipe for Disaster parts) take their parent's state only when the parent is finished or not started.
- Quest points come from the projected client total.
- Diary tiers count only when VERIFIED. An incomplete or stale tier stays unknown, never "not done".
- All 48 diary keys match `DiaryTiers`.
- Items count as owned now only from a current, complete bank and current carried items. A saved bank is shown as "last seen", never as proof.

## Evidence rules (never broken)

- Missing evidence is never zero and never complete.
- Only VERIFIED quest and diary rows become states. A stale or unknown row stays unknown.
- An item is "missing" only when the bank, inventory and equipment are all current. A historical or partial bank can show what was seen, but can't prove absence.
- Meeting a diary task's requirements doesn't mark the task done. Only tier evidence does that.
- Banked XP from a non-current bank is labelled as possibly changed.
- XP is handled in exact tenths. When exact XP isn't observed, the gap is shown as an upper bound computed from the level.

## Knowledge sources (all public; pinned)

| File | Source | Licence |
| --- | --- | --- |
| `quest-helper-graph.json` | [Quest Helper](https://github.com/Zoinkwiz/quest-helper) `077d2357`: `QuestHelperQuest`, `getGeneralRequirements()`, quest-point rewards, diary `getPanels()` task requirements and diary completion varbits, item collections. Quest names, item IDs and varbit IDs come from [RuneLite](https://github.com/runelite/runelite) 1.13.8 (`8397ec71`), the client the host is pinned to. | BSD-2-Clause |
| `methods.json` | RuneLite 1.13.8 skill-calculator actions (method, level, XP per action) and item IDs. [Banked Experience](https://github.com/TheStonedTurtle/banked-experience) `983d5e04` recipes, secondaries and outputs. Quest Helper `Boosts` ceilings. | BSD-2-Clause |
| `skill-unlocks.json` | OSRS Wiki pages, checked 2026-12-06, cited per entry. Facts only. | CC BY-NC-SA 3.0 (source) |

Coverage at these pins:
- 280 entries: 196 quests, 23 miniquests, 48 diary tiers and others.
- All quest references resolve.
- 7 grandmaster quests.
- 492 diary tasks (4 with two alternative ways). These match Burrow's independent 492-task diary catalogue tier for tier.
- 1,576 training methods across 18 skills.
- 794 banked-XP recipes across 12 skills; 6 skipped, listed in the file.
- 23 boost ceilings.

Anything the extractor can't classify is kept as a "Check in game" node with its upstream file and line. Nothing is dropped or guessed.

## Regenerating the knowledge

```
# Quest Helper, Banked Experience: plain clones. RuneLite: a sparse checkout of
#   runelite-api/.../gameval/ItemID.java, runelite-api/.../Quest.java,
#   runelite-client/.../plugins/skillcalculator/
R=src/r02/resources/com/feralenterprises/raccoon/playtest/r02/pathfinder/goals
python3 research/pathfinder-goals/tools/extract_quest_helper.py <quest-helper> <qh-commit> $R/quest-helper-graph.json <runelite-1.13.8> <rl-commit>
python3 research/pathfinder-goals/tools/extract_methods.py <runelite> <rl-commit> <banked-experience> <be-commit> <quest-helper> <qh-commit> $R/methods.json
```

The output is deterministic: re-running at the same pins gives byte-identical nodes.

## Running

- Tests: `gradlew pathfinderGoalPlannerTests pathfinderGoalMapTests`. Both are part of `check`.
- Review renders: add `-PgoalMapShots=<dir>` to the map tests.
- CLI, printing a plan as JSON: `java -cp <r02 classes> com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Main --bundled SONG_OF_THE_ELVES research/pathfinder-goals/fixtures/fresh-account.json`
  - `--facts <dir>` adds fact sheets (`pathfinder.reference-map/1`, e.g. the Desert Treasure II package on `dev/pathfinder-knowledge`). Sheets are never bundled: they carry Wiki facts held for owner clearance.
  - `--subgoals` plans the goal and every quest in its tree as its own destination.
- Living-map prototype: `python3 research/pathfinder-goals/prototype/render_living_map.py <out.html> "<label>=<subgoals.json>" ...` draws the Big Tree and the Close-Goal view from engine output, one entry per account.

## Living map (owner directive, 2026-12-06)

Every node carries `relevance` and `actionable`, re-derived from evidence on every plan:

- **COMPLETE** (gold): satisfied. Stays visible and explorable.
- **RELEVANT** (illuminated): needed and not yet satisfied. It glows when you can act now.
- **UNKNOWN:** needed or possibly needed, but evidence can't tell. A saved bank never proves an item owned or missing.
- **OPTIONAL:** combat prep and recommendations. Never a gate.
- **BENEFIT:** rewards and unlocks still to earn.
- **UNNECESSARY** (faded): satisfied another way or no longer needed. Kept, never removed. If evidence changes (an item is used up), it lights up again on the next plan.

Fact sheets add these to a quest node:

- `requirementTiming` (START, LATER or NOT_STATED);
- `prepares` (items to bring), whose acquisition routes are alternatives joined into the network;
- `optional` (combat prep, recommendations);
- `unlocks` (rewards).

`plan.views.closeGoal` is the Close-Goal view of the same plan. See `ARCHITECTURE-REVIEW.md` for the directive review.

## Known gaps

See `ARCHITECTURE-REVIEW.md` §2: it separates genuine technical limits from arbitrary restrictions, and lists the arbitrary ones removed.

- **Start versus later requirements.** These are known only where a fact sheet states them (DT2 today). Otherwise they are NOT_STATED, never guessed.
- **Training data.** There is no XP-per-hour or AFK rating, so methods are ordered by XP per action. Every method is listed.
- **Account type** comes from the central snapshot when verified. Membership filtering applies only when membership is known.
- **Quest refresh** follows the central Native Account Intelligence projection. Pathfinder has no collector of its own.
- **Per-task diary completion.** Only tier completion is used.
