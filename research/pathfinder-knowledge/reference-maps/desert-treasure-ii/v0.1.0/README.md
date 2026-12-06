# Desert Treasure II — Pathfinder reference map v0.1.0

**Status: reference / design only.** This map is not activated and not in the plugin bundle. It is not merged to playtest, and it adds no diaries. It is held for owner review before any of that changes.

## What it is

This is the first complete reference map for one Pathfinder goal. It covers four things, by owner direction on 2026-12-06:

1. **Prerequisites**, split three ways:
   - **To start.** Six skill levels, none of them boostable, and the Ancient Magicks spellbook.
   - **Quests.** Required, but the Wiki does not say when they are needed, so the map gives no timing.
   - **One either/or.** Inside Desert Treasure I: 10 Slayer, or Plague City started.
2. **Items to bring.**
   - Exact quantities, each with where to get it and the price.
   - Items are flagged *needed later*. The map deliberately never says when or how an item is used.
3. **Optional combat prep**, kept as its own branch.
   - **Hard gates:** 13 required fights, listed alphabetically rather than in quest order.
   - **Boss advice:** attack styles, weaknesses and suggested combat style. Advice is never a gate.
4. **Rewards and unlocks.**

It has no walkthrough, step tracker or puzzle solutions, and gives no route through the quest. No quest section is named.

## Files

| File | Purpose |
|---|---|
| `desert-treasure-ii.json` | The map (`pathfinder.reference-map/1`), every fact cited |
| `tools/build_dt2_reference.py` | Regenerates the JSON byte-for-byte from the pinned RuneLite item ids |
| `tools/render_reference_map.py` | Renders the map as one HTML page, optionally overlaid with an account fixture |
| `fixtures/dt2-demo-stale-bank.json` | A **synthetic** account, not a real one: stale bank, Thieving short, one quest unread |
| `render/*.html`, `render/*.png` | The rendered map with no account and with the demo account, plus the dock on the hard-gate node |
| `COVERAGE.md` | The coverage checklist |

## Sources and redistribution clearance

| Source | Licence | Role | Clearance |
|---|---|---|---|
| OSRS Wiki (Desert Treasure II page; rune, item and boss pages) | CC BY-NC-SA 3.0 | **Primary** for every fact | Facts only: no Wiki prose, tables or images are reproduced. Each fact carries its page URL and retrieval time. Rights class **W**: cleared for this design lane. **Held:** shipping these facts inside the plugin needs owner sign-off, because of the share-alike and non-commercial terms. |
| Quest Helper `077d2357b4bdecf3ac7960d8ae8f02e277e4954f` | BSD-2-Clause, "Copyright (c) 2020, Zoinkwiz" (licence file checked at that commit) | **Cross-check only** | Cited by file and line. Redistribution is allowed with the notice kept. Rights class **U**. No step text, section structure or puzzle content is used. |
| RuneLite 1.13.8 `8397ec7131ec029bef30ab8ae835b3eb3ebffd9a` | BSD-2-Clause | Item ids (`gameval/ItemID`) | Cleared with notice. |

The owner's direction ("the only type of data you keep secure is account data") covers public game facts. The demo fixture is synthetic, and no real account data is in this package.

## Evidence rules the map applies

- **Item status** counts a bank only when the bank is CURRENT and complete, plus current inventory and equipment.
  - A **stale or unavailable bank never proves an item is missing.** The item shows `?`, and the last-seen count is labelled "not proof of now".
  - Carried items count as positive evidence.
- **Quest states** come only from client-read evidence. A quest that wasn't read shows `?`.
- **The goal** is gray only when a requirement is *positively* short. Any unknown keeps it at `?`. It is never shown as available on missing evidence.

## Regenerate

```
python3 -I tools/build_dt2_reference.py <runelite-1.13.8 checkout> desert-treasure-ii.json
python3 -I tools/render_reference_map.py desert-treasure-ii.json fixtures/dt2-demo-stale-bank.json render/dt2-map-demo-stale-bank.html
```

The JSON sha256 is `92d2cd1b286509f584605287c559af53257b8bc1ee4653aaab6d92c718a62694`.
