# Desert Treasure II — Pathfinder reference map v0.2.0 (living map)

**Status: reference / design only.** The map is not activated and not in the plugin bundle. Nothing is merged to playtest, and no diaries were added. It is held for owner and coordinator review.

v0.2.0 builds on the reviewed v0.1.0. v0.1.0 is unchanged and stays the record of that review. v0.2.0 follows the *Owner Vision & Visual Architecture Directive* of 2026-12-06: DT2 is the gold standard, the network is complete and explorable, and the living map is driven by account evidence.

## What changed from v0.1.0

- **The sheet joins the network.** Acquisition routes now carry structured requirements, so the engine connects them to the wider progression graph:
  - blood altar → Runecraft 77;
  - soul altar → Runecraft 90;
  - Rasolo's ring → Desert Treasure I started;
  - Slayer master facemask → Slayer 10 to wear.
- **Item alternatives.** The facemask accepts every Slayer helmet variant: 44 ids from Quest Helper's collection, resolved through RuneLite 1.13.8. The Wiki lists "facemask or Slayer helm"; Quest Helper only supplies the ids.
- **The map is generated, not hand-drawn.** v0.1.0's render was a hand-built page with a "+34 earlier quests" summary node. v0.2.0's living map draws the goal-network engine's own output (`dev/pathfinder-goals` at `d30d8f8`). Every node is explorable:
  - **quests:** all 41 prerequisite quests, recursively, each also plannable as its own destination;
  - **skills:** every skill level with every training method, boost and banked-supply option;
  - **items:** every item with each way to get it;
  - optional combat prep, recommendations, rewards and unlocks.
- **Same map, three accounts.** All are synthetic; no real account data is included:
  - **Mid-game, current bank:** owned runes turn gold and their buy/craft routes fade but stay.
  - **Same account, bank saved 3 hours ago:** the same items and routes turn "?". A saved bank is shown as "last seen, not proof of now" and is never treated as missing.
  - **Fresh account:** everything relevant is lit.

## Files

| File | Purpose |
|---|---|
| `desert-treasure-ii.json` | The fact sheet (`pathfinder.reference-map/1`), every fact cited. sha256 `74f8f707…ebbb1` |
| `tools/build_dt2_reference.py` | Regenerates the sheet byte-for-byte (RuneLite 1.13.8 item ids, Quest Helper `077d2357` collection) |
| `plans/sub-*.json` | Engine output (`Main --facts --subgoals`) for each account: DT2 plus all 41 dependency quests as destinations |
| `fixtures/midgame-*.json` | The synthetic accounts (the fresh account is `research/pathfinder-goals/fixtures/fresh-account.json` on the engine branch) |
| `render/DT2 living map.html` | The interactive prototype: Big Tree, Close-Goal view, account switcher |
| `render/*.png` | Screenshots: big tree per account, close-goal per bank state, skill dock, a dependency as destination, and the in-client Swing map |
| `COVERAGE.md` | The directive checklist |

## Regenerate

```
python3 -I tools/build_dt2_reference.py <runelite-1.13.8> <quest-helper@077d2357> desert-treasure-ii.json
# engine branch dev/pathfinder-goals @ d30d8f8, classes compiled with javac --release 11:
java -cp <main>:<r02> com.feralenterprises.raccoon.playtest.r02.pathfinder.goals.Main --bundled DESERT_TREASURE_II <account.json> --facts . --subgoals > plans/sub-<account>.json
python3 -I research/pathfinder-goals/prototype/render_living_map.py "render/DT2 living map.html" "<label>=plans/sub-<account>.json" ...
```

## Sources and clearance

Unchanged from v0.1.0:

- **OSRS Wiki:** the primary source. Facts only, CC BY-NC-SA 3.0, rights class W. Cleared for this design lane. Shipping inside the plugin is **held** for owner sign-off.
- **Quest Helper** `077d2357`: cross-check and item-id collections only. BSD-2-Clause, notice kept.
- **RuneLite 1.13.8:** item ids. BSD-2-Clause.

No game art is bundled. The in-client map draws item sprites from RuneLite at runtime; the HTML prototype uses glyphs.

## Boundary

No walkthrough, steps, dialogue, puzzle solutions, encounter order or in-quest route. Items say only that they are needed later. Fights are listed alphabetically. Pathfinder prepares the adventure; the player experiences it.
