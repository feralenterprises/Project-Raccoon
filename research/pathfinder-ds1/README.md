# PATHFINDER-DS1-001: Dragon Slayer I journey (isolated research prototype)

This takes a player from their current account state to Dragon Slayer I completion. It covers the 32 quest points, quest XP that replaces training, supplies, coins (earned only when actually short), preparation and the quest stages. It is source-backed, Java 11 and has no runtime dependencies.

It is a **research prototype under Raccoon #5 (Research B)**. It is not wired into Burrow or Raccoon. It does no production integration, merge or release, and it uses synthetic fixtures only.

```
./build.sh               # compile (--release 11, -Werror), package, run the 56-test regression suite
./build.sh walkthroughs  # also regenerate docs/walkthroughs and contract/examples
java -jar build/pathfinder-ds1.jar text fixtures/f2p-ironman-fresh.json
```

## Layout

| Path | What |
|---|---|
| `catalog/ds1-catalog.json` | Source-backed catalog: the single source of truth for code and simulators |
| `src/main/java/.../ds1/Planner.java` | Recommendation logic (pure function of catalog + account snapshot) |
| `src/main/java/.../ds1/Replay.java` | Deterministic journey replay used by tests and as the FL-SIM-006 reference |
| `src/test/java/.../ds1/Ds1Tests.java` | Permanent regression suite |
| `fixtures/` | Synthetic account snapshots (four fresh account types + nothing-observed) |
| `contract/` | FL-SIM-006 contract, JSON Schemas, Python adapter, example plans and replays |
| `docs/AUDIT.md`, `docs/SOURCES.md`, `docs/walkthroughs/` | Audit, sources, walkthroughs for all four account types |

## Account-specific logic

| | F2P main | F2P Ironman | Members main | Members Ironman |
|---|---|---|---|---|
| QP pool | 24 F2P quests | 24 F2P quests | + 8 curated members quests | + 8 curated members quests |
| Steel nails | GE (unpriced unless a price is supplied) | Smith them: 34 Smithing, plus 30 Smithing / 15 and 30 Mining for the bars | Sawmill operator, 270 coins | Sawmill operator, 270 coins |
| Unfired bowl | GE if under 8 Crafting, else make | Make; 8 Crafting comes from quest XP alone | as main | as Ironman |
| Planks | Sawmill (logs + 100 each) | Sawmill | Members spawns | Members spawns |
| Lozar's piece | Pay 10,000 (funded by earning if short) | Pay (F2P law rune source unverified) | Pay | Telekinetic Grab: Monk's Friend law runes + 33 Magic, no earning needed |
| Earning | GE snapshot methods, ranked by progression side-benefit | Direct-coin methods only; quest coin rewards first | GE methods | Direct-coin only |
| Item-skill gates | none (buy) | Knight's Sword: 15 Smithing / 15 Mining / 10 Cooking; Doric's: 15 Mining | none | as Ironman |

On every account:
- An unknown account type or membership falls back to options valid for both, and the rest are shown as conditional alternatives.
- Wilderness options are never the default unless the player opts in.
- Partner quests are used only if needed.
- The player's preferences override the defaults whenever the chosen option is eligible.

## Results

56/56 tests pass on OpenJDK 21.0.13 with `--release 11` (class major 55). Pinned Temurin 11 was not available here.

Eight mutation checks were each caught by the suite: Ironman GE, members-only ignored, always funded, used items re-acquired, QP gates ignored, Wilderness default, members quests on F2P, and the route-quest omission.

Two defects found while building have permanent red/green regressions: reward items not feeding later routes, and Ironman item-skill gates.

Replays complete for all four fresh accounts in 26–32 turns, with at most one earning step, always after quest progress. A funded journey never earns. A nothing-observed account stops and asks rather than guessing.

## Limitations and blockers

- Members quests are a curated subset of 8. Unlisted members quests are not evaluated (and not claimed unavailable).
- No live GE prices. Money-making rates are Wiki snapshots from 2026-11-28; Ironman eligibility is unstated by the source for the coin-spawn method.
- F2P Ironman law rune sources are unverified beyond "monster drops".
- Progress inside DS1 needs `questStages` evidence. The client-side varbit mapping is not researched here.
- Equipment is delegated to Outfitter (encounter "Elvarg", shield slot locked). The quest's own reward armour is never recommended for the fight.
- Combat difficulty is advisory (based on the enemies you must defeat); food quantity is not estimated.
- Wiki-derived data rights are still a #5 clearance item (public repository).
- Production integration needs a separate authorization, plus FR-019 and the shared quest/skill evidence contract.
