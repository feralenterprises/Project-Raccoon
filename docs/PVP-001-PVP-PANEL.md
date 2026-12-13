# PVP-001 — PvP panel

Owner direction 2026-12-12. Post-beta scope: **Risk Preview + Last Encounter, with Death Recap built in.**

## What ships
- New `PvP` rail page (Combat lane), native OSRS skull sprite (`sprite-439_0`), placed after Friends. Rail is now twelve pages.
- **Risk Preview**: four scenarios (skulled / not × Protect Item / not), current one marked NOW. GE estimate (3 kept, +1 Protect Item, 0 skulled). "You keep right now" shows **in-game item icons** (game-cache sprites by item id, stack count in yellow when one item fills several slots); initials only while a sprite loads. Notes: estimate caveat, looting bag lost with contents, unpriced items, Hardcore/HCGIM group-life warning for hardcore accounts.
- **Last Encounter**: outcome (death detected; win/escape/disengage confirmed by the player via pills), mode tag set at record time (Wilderness / PvP world / LMS / PvP Arena), dealt vs taken, hits landed, hits taken, your 0-hits, splashes (separate from 0s), supplies used.
- **Death Recap** inside Last Encounter: facts-only line ("14 HP → took 22 damage → died. Protect from Magic was on. 2 brew doses and 3 food left."), last-10s HP chart, timestamped moments. Never labels a switch or prayer "wrong".
- **Recent fights**: last 10, stored per account in `<account>.pvp` (PVP1 lines) via the AccountStore disk worker.

## Guardrails
- Own character only, reviewed after the fight. No opponent names, stats, gear, or predictions are read, shown, or stored.
- Unknown is shown as unknown. No in-fight advice, no prayer/switch prompts (Jagex third-party client guidelines; RuneLite rejected-features list).
- Glue (`R02PvpSignals`) is read-only: varbits, own hitsplats, splash graphic on your target, deaths, own prayers/boosted HP, item prices via ItemManager. HostTests forbidden-API scan covers the new types and Client calls; StubSignatureCheck has PVP-001 rows pinned to RuneLite 8397ec71.

## Evidence
- `pvpTests` (74 checks) added to `check`; renders in `docs/pvp-001/`.
- Full local suite green, incl. hostTests 545, r02ContractTests 154, r02LookTests 42, adaptiveTests 14236. Glue compiled against real RuneLite 1.13.8.

## Later (not in this PR)
Supply efficiency split by kills / escapes / deaths, LMS and Arena separate from Wilderness. Bankroll and share cards after fight records prove trustworthy.

## Owner steps
In a Wilderness trip: check Risk Preview icons match Items Kept on Death; take a hit and a death on a test account; confirm the recap line and that tags stick after relog.
