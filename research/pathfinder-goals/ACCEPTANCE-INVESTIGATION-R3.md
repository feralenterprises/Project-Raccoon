# Pathfinder R3 acceptance investigation

Investigated Dec 7 2026 against `dev/pathfinder-goals-r2` `359cdeca3902ff98337bd73daeadaf770e578ee4`
(candidate `f6651e0c305c2dbb4017d7e069318953b9cf8d3b` carries identical planner code). Probe: the
bundled graph, goal `DESERT_TREASURE_II`, `fixtures/fresh-account.json`. Findings only. No fix is in the
candidate under qualification. Every ticket below is a follow-up on `dev/pathfinder-goals-r2`.

| Ticket | Finding | Evidence | Proposed acceptance |
|---|---|---|---|
| PF-G-AC-DENOM | The journey denominator counts nodes that can never become DONE. | `progress.total` = 302 = 130 requirement-closure nodes + 158 items to bring + **14 GEAR nodes**. GEAR is always UNKNOWN ("Your choice · not tracked"), so 100% is unreachable. The route list is 302 long and includes the GEAR rows. | The denominator holds only nodes with a completion producer. Untracked choices are counted separately as "n player choices". The map header, sidebar and Close Goal show the same done/total. |
| PF-G-AC-PRIORITY | Close Goal "next steps" are not meaningfully prioritized. | The first five next steps are items to bring for the final quest (Iron chainbody, Bronze med helm, Facemask, Any pickaxe, Mithril 2h sword), while 38 prerequisite quests and 86 skill targets are still open. The route opens with 2 CHECK and 10 GEAR rows the player cannot act on. | Ordering: (1) actionable gates on the critical path, by depth and unlock count; (2) training with the largest remaining gap; (3) items to bring, scheduled before the quest that consumes them; (4) non-actionable rows never lead. The ordering is reproducible with a test. |
| PF-G-AC-FIGHT | Mandatory encounters are classified as optional preparation. | 63 FIGHT nodes come from `combatPrep.hardGates` (encounters the quest requires) with relevance OPTIONAL, nested under the "Combat prep" group. | Required encounters are NEEDED, with their own status (level shown, readiness unknown) and are never optional. Boss advice, prayer advice and gear suggestions stay OPTIONAL/INFO. No strategy text is shown (walkthrough boundary). |
| PF-G-AC-UNTRACKED | Unknown evidence and untracked player choice share one status. | GEAR is status UNKNOWN with relevance UNKNOWN. CHECK ("At least 60% favor…") and SPELLBOOK ("Spellbook not read") are also UNKNOWN, but for a different reason: their evidence is missing. One row is also mis-typed: "52 kg of sandstone" is a required item but is rendered as GEAR "your choice". | Two distinct states: UNKNOWN (a producer exists, no qualified evidence) and UNTRACKED (player choice, with no producer by design). Both are excluded from "missing evidence is never zero". Quantity-bearing GEAR lines are re-checked as items. |
| PF-G-AC-XOBJ | Cross-objective opportunity detection is single-goal only. | `close.servesSeveral` lists nodes shared by several quests inside one goal's tree, and `planDemand` shares consumed stock within that tree. Nothing compares separately selected goals (for example a GOALS-001 persistent goal and a Pathfinder goal). | A read-only cross-goal pass over the player's active goals, from the Central Account Intelligence goal producer (GOALS-001), that reports shared requirements and shared stock. It uses one numeric authority and creates no second goal store. It is blocked on the owner choosing the goal-set source. |
| PF-G-AC-DS1 | The extractor fix `e1b5236` changed the generic graph's `DRAGON_SLAYER_I` node. | `requires` went from `[]` to `[questPoints 32]`, and the commit also populated `items`, `recommended`, `combat` and `rewards` (source: Quest Helper `DragonSlayer.java` 589/192–202/472–524). The graph file is new in the candidate (absent on canonical `1081b7f`) and is read only by `pathfinder/goals/Knowledge.java`. The frozen DS1 product path (`d929b8b`) does not read it. | No frozen-path impact. The DS1 data change needs coordinator or owner acknowledgement before any promotion. The DS1 node stays as extracted; no DS1 work was done. |

## Hosted CI note (PF-G-R2-Q)

Run [47808073681](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47808073681) on `9f90347` failed
the pinned gate on Ubuntu and Windows at the first r02test-compiling step. The pinned gate compiles with `-Xlint:all -Werror`,
and the candidate had three `[unchecked]` casts (GoalPlanner 756, GoalPlannerTests 494–495). Local verification
had used `-nowarn`; that was the verification gap. The fix is commit `f6651e0` (candidate) / `359cdec` (r2), which adds local
annotations only. The candidate is lint-clean under `-Xlint:all -Xlint:-serial -Werror` (JDK 21, `-Xlint:-this-escape`, to
mirror the pinned JDK's categories). Canonical `1081b7f` is also clean under the same flags.
