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

## Live evidence from the client

On top of skills, bank, inventory and equipment, the host plugin now reads three more things on the client thread. All three are read-only.

- **Quest states:** RuneLite's `Quest.getState` for every quest the client lists, re-read at most once a minute per account.
- **Quest point total:** varp 101.
- **Diary completion:** the varbit Quest Helper uses for each of the 48 tiers.

The rules for this evidence:

- Quests are published as verified with complete coverage. Quest Helper's split entries (Shield of Arrav gangs, Recipe for Disaster parts) take their parent's state only when the parent is finished or not started. Anything else, including Balloon Transport, stays unknown individually.
- Only completed diary tiers are published. An incomplete tier stays unknown, because "not complete" can't be stated without inventing a zero.
- `HostTests` allows the two new RuneLite types (`Quest`, `QuestState`).
- `StubSignatureCheck` pins them to the 1.13.8 blobs.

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

## Known gaps

- **Start versus later requirements.** Quest Helper doesn't separate requirements needed to start a quest from those needed later, so "start" steps carry a note. Burrow's Wiki-reviewed `QuestSkillGates` covers a few quests and could refine this.
- **Training data.** The method source has no XP-per-hour or AFK rating, so methods are ordered by XP per action only. Combat skills have no calculator methods.
- **Item goals.** Item and gear goals (e.g. Bowfa, blowpipe), boss and Slayer goals, and acquisition routes are not in the planner yet. The curated Bow of Faerdhinen route remains in the sidebar as a featured route.
- **Membership and account type.** The account adapter doesn't yet read membership or account type (Ironman). The planner only filters F2P quest-point options when membership is known.
- **Quest refresh.** Quest states are re-read at most once a minute, so a quest finished seconds ago can lag by up to a minute.
- **Per-task diary completion.** Only tier completion is used.
