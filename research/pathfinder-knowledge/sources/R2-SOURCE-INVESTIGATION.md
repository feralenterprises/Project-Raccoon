# Pathfinder knowledge sources: R2 investigation (monsters, drops, transportation, minigames, training rates)

**Basis.** R2 owner response, 2026-12-07: *"Continue investigating compliant knowledge sources for monsters, drops, transportation, minigames and training rates. Preserve redistribution restrictions."*

**Status.** Research authorization only. **Nothing has been imported.** Licences were checked at the source on 2026-12-07; repositories were read as data only, nothing was executed.

**Redistribution classes:**

- **U:** open-source licence. May ship in the plugin with its notice kept.
- **W:** CC BY-NC-SA. Facts may be cited in research; **held** from the plugin until the owner clears it.
- **G:** GPL-3. Not combinable with the plugin's licensing; research reference only.
- **R:** runtime-only service. Fetched live under the provider's terms, never bundled.

## Matrix

| Domain | Source (pin) | Licence (verified) | What it holds | Class | Fit to the one knowledge architecture |
|---|---|---|---|---|---|
| Transportation | **RuneLite client** `8397ec71` (1.13.8): `worldmap/TeleportLocationData`, `TransportationPointLocation`, `fairyring/FairyRing`, `game/AgilityShortcut` | BSD-2-Clause, per-file copyright headers | 218 teleports (with spell levels), 207 transport points, 55 fairy-ring codes, 251 agility shortcuts (with level requirements) | U | Already the pinned client source; the same extractor approach as item ids |
| Transportation | **Shortest Path** `Skretzo/shortest-path` `7190d552` | BSD-2-Clause text. **Caveat:** the LICENSE keeps the template line `Copyright (c) <YEAR>, <COPYRIGHT HOLDER>` | 29 TSV tables, 11,322 rows: teleports, boats, charters, fairy rings, spirit trees, gliders, minecarts, levers, portals, obelisks… Columns: origin, destination, **Skills, Items, Quests, Varbits**, VarPlayers, wilderness level, duration | U (attribute "Shortest Path contributors"; ask the maintainer to fill in the holder) | Requirement columns map directly onto the requirement graph (skills, quests, items) |
| Minigames | **RuneLite** `worldmap/MinigameLocation` | BSD-2-Clause | 58 minigame names and locations | U | Location and identity only; no requirements or rewards |
| Minigames, activities | **Quest Helper** `077d2357` (helpers: `activities/charting`, `combattasks`, `mischelpers/farmruns`, `skills`) | BSD-2-Clause | Sailing charting tasks, easy combat tasks, farm-run patch data, some skill helpers | U | Same extractor as quests; preparation facts only (the walkthrough boundary still applies) |
| Monsters (identity) | **RuneLite** `slayer/Task` and `gameval/NpcID` | BSD-2-Clause | 152 Slayer tasks (task, item, target names); NPC ids | U | Identity only: no stats, no drops |
| Monsters (stats), drops | **OSRS Wiki** (monster pages, drop tables, Bucket) | CC BY-NC-SA 3.0, plus "additional terms" via Weird Gloop | Complete monster stats and drop tables | W | **No permissive source exists for drop tables.** Research and cited facts only; the plugin needs an owner decision |
| Monsters, drops (aggregated) | **osrsreboxed-db** `0xNeffarion/osrsreboxed-db` | GPL-3.0; OSRS content is excepted as Jagex's; wiki-sourced data is CC BY-NC-SA 3.0 | Monster records with `drops` arrays (item, rarity, quantity); cache dump referenced | G + W | Not usable in the plugin. Useful only as a cross-check of field coverage |
| Training rates (EHP) | **Wise Old Man** `176e6fdd` `server/.../efficiency/configs/ehp/*.ts` | MIT, Copyright (c) 2020 Ruben Amendoeira | XP/hour by XP band, per skill, for 9 profiles (main, ironman, ultimate, def1, f2p, f2p ironman, lvl3, f2p lvl3, f2p lvl3 ironman). main.ehp.ts has 146 rate bands | U (keep the MIT notice) | First compliant time source. **Caveat:** these are top-efficiency rates for one method per band (best-case time), not per-method rates. Must be labelled "best-case estimate" |
| Boss rates (EHB) | **Wise Old Man** `configs/ehb/*.ts` | MIT | Kills/hour per boss for 4 profiles (main.ehb.ts: 69 bosses) | U | Time for combat goals, with the same best-case caveat |
| Prices | **OSRS Wiki real-time prices API** | Site CC BY-NC-SA 3.0; the API page sets no separate licence. It requires a descriptive User-Agent, blocks generic agents (Java, curl, python-requests), asks for the bulk endpoint, and doesn't address commercial use | Live GE prices | R | For resource-cost comparisons, runtime only. The client already has prices in the host's bank observation (preferred: no new service) |

## Conclusions

1. **Transportation is solvable now with U-class data.** Shortest Path's tables carry skill, quest and item requirements in a form the requirement graph already models. RuneLite's own tables cover identity and spell levels. One importer fits; there is no new system.
2. **Training time becomes possible with Wise Old Man (MIT).** It gives a best-case time per skill gap and account type, labelled as such. Per-method rates are still not available from any U-class source.
3. **Drop tables and monster stats have no permissive source.** They stay W-class (Wiki) or G-class (osrsreboxed). Including them in the plugin needs an owner decision. This is a genuine limit, not an arbitrary one.
4. **Minigames:** identity and location (U), plus Quest Helper activity helpers. Minigame requirements and rewards still need a source; the Wiki is W-class.
5. **Numeric authority boundary.** Rates would inform *time* comparisons only. Owned-stock projection and completion stay with the numeric authority (`pathfinder.numeric`), so there is no second numeric engine. Folding rates into the authority's model is an engine-owner decision, listed in the model-extension proposal.

## Proposed next executable assignments (not started)

- **K-TRANSPORT-1:** importer for Shortest Path TSVs and RuneLite transport tables into the connected knowledge graph as `transport` nodes with requirement edges. Provenance per row (file, line, pin). After the maintainer confirms the copyright holder, or with "contributors" attribution, class U.
- **K-RATES-1:** Wise Old Man EHP/EHB import as `rates` knowledge keyed by skill, band and account type. Route comparisons gain a labelled best-case time.
- **K-DROPS-0:** owner decision on W-class drop tables (research-only citation, or a runtime-only lookup, or clearance).
