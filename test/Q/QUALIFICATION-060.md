# Live Playtest Correction Wave 01 · 60-encounter qualification (QUAL-060)

**Playtest only, 15 December 2026** · Baseline `3f9d9f96` (canonical `test/r02-windows-playtest`) · RuneLite 1.13.10 · JDK 11 · Windows and Linux CI.

**Every result below is simulated or source-verified. Nothing here is live gameplay acceptance.** Live acceptance needs the owner retest at the end of this file.

## How the matrix is produced

Every row is one of the 60 catalogue encounters (`B/outfitter.json`), all of them, in catalogue order. No sampling. Each cell comes from an automated program in `test/Q` (or `test/C`) that runs under `test/qualify.py` against the real RuneLite 1.13.10 client JAR. The programs print one `MATRIX|feature|encounter|result|note` line per cell (980 lines). The table is generated from the Linux log of the qualifying CI run and checked line by line against the Windows log. The two platforms give identical results.

| Column | What is checked | How |
|---|---|---|
| Styles | Supported Best in Bank styles and the Outfitter heading (never "Unknown") | Product advisor `supports`, `OutfitPanel.defaultStyle` and `styleLabel` |
| DPS / Bal. / Def. | A non-blocked recommendation with owned weapon for each objective | `BurrowCombatAdvisor.bestInBank` on a synthetic members account: levels 99, every listed quest complete, broad bank |
| Obj. | Defensive never loses both weighted defence and prayer vs DPS; ≤ 20% DPS loss | The objective's own comparison (`EncounterObjective.explain`) |
| Supplies | Inventory or pre-pot routine is populated, checks reported | Balanced plan |
| Reqs | Quest and skill requirements known for the boss | `BossRegistry`, as used by Bounties and Chronicle |
| Wild gate | Wilderness bosses are blocked with the opt-in off and planned with it on | Product advisor, `WildernessBestInBankPolicy` |
| Def. switch | Defensive switches on Wilderness plans are justified or absent | Plan switch text (Scorpia: Feral `3f9d9f96`) |
| Bounties | Gear grade against the Wiki Entry / Recommended / Optimal tiers | `bountyFit` on the Balanced plan |
| KC | The game's kill or chest line reaches this encounter's Chronicle count | Production registry, RuneLite Hiscores catalogue, `NativeLogReaders` |
| Loot | Loot paired with the kill line is saved under the encounter name Chronicle reads | Boss identity name = catalogue name (pairing simulated in `BossActivityTest`) |
| PB | A duration line after a kill line gives a personal best for this encounter | `NativeLogReaders.chatPersonalBest`, Chronicle exact-name rule |
| Activity | One count line (or demi-boss loot) starts the boss trip and counts one | The real activity engine, every game name per encounter |
| Sprites | Every notable drop has an item sprite and is painted live | Catalogue reward IDs |
| Odds | Supported probability calculations return a result for 100 eligible KC | `BurrowDropOdds` (reviewed scope only) |
| Icon | Native Best in Bank tab icon | `BankTabIcons` = activity icon |

## Totals

| Column | PASS | N/A | FAIL | BLOCKED | UNTESTED |
|---|--:|--:|--:|--:|--:|
| Styles | 60 | 0 | 0 | 0 | 0 |
| DPS | 60 | 0 | 0 | 0 | 0 |
| Bal. | 60 | 0 | 0 | 0 | 0 |
| Def. | 60 | 0 | 0 | 0 | 0 |
| Obj. | 60 | 0 | 0 | 0 | 0 |
| Supplies | 60 | 0 | 0 | 0 | 0 |
| Reqs | 60 | 0 | 0 | 0 | 0 |
| Wild gate | 11 | 49 | 0 | 0 | 0 |
| Def. switch | 11 | 49 | 0 | 0 | 0 |
| Bounties | 52 | 8 | 0 | 0 | 0 |
| KC | 57 | 3 | 0 | 0 | 0 |
| Loot | 60 | 0 | 0 | 0 | 0 |
| PB | 55 | 5 | 0 | 0 | 0 |
| Activity | 60 | 0 | 0 | 0 | 0 |
| Sprites | 60 | 0 | 0 | 0 | 0 |
| Odds | 5 | 55 | 0 | 0 | 0 |
| Icon | 60 | 0 | 0 | 0 | 0 |

**Not applicable, by design:**
- Wilderness gate and defensive switch apply to the 11 Wilderness and Wilderness-access encounters only.
- The game keeps no kill count for Tormented Demons, Demonic Gorillas or Lizardman Shamans. Their trips count their own loot, and they have no personal best.
- Dagannoth Kings are three separately counted kings, and Barrows is a chest count. Neither has a shared timed kill.
- **Bounties** (8): K'ril Tsutsaroth, Nex, Maggot King, Doom of Mokhaiotl, Abyssal Sire, Thermonuclear smoke devil, Alchemical Hydra and The Mimic have no Wiki tier reference for the planned method. Their Bounties row is decided by plan readiness alone, with no gear grade.
- **Odds**: drop probabilities are a reviewed scope. That scope is Zulrah, Vorkath, and the pet odds for Giant Mole, Sarachnis and Kraken. The other 55 encounters show no probability rather than an unreviewed one.

**Readiness on the fixture.** Nine encounters plan valid equipment, but the plan is "Not ready". The synthetic bank does not hold their encounter-specific items:
- Brutus, Bryophyta, Hespori, Kree'arra, Grotesque Guardians, King Black Dragon
- The Nightmare, Phosani's Nightmare, The Whisperer

That is correct planner behaviour, not a defect.

## Matrix

| # | Encounter | Group | Styles | DPS | Bal. | Def. | Obj. | Supplies | Reqs | Wild gate | Def. switch | Bounties | KC | Loot | PB | Activity | Sprites | Odds | Icon |
|--:|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Scurrius | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 2 | Brutus | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 3 | Vorkath | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS |
| 4 | Zulrah | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS |
| 5 | Yama | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 6 | Dagannoth Kings | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | N/A | PASS | PASS | N/A | PASS |
| 7 | Giant Mole | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS |
| 8 | Sarachnis | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS |
| 9 | Obor | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 10 | Bryophyta | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 11 | Hespori | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 12 | Deranged archaeologist | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 13 | Amoxliatl | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 14 | Hueycoatl | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 15 | Phantom Muspah | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 16 | Kalphite Queen | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 17 | Corporeal Beast | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 18 | Royal Titans | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 19 | General Graardor | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 20 | Kree'arra | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 21 | Commander Zilyana | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 22 | K'ril Tsutsaroth | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | N/A | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 23 | Nex | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | N/A | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 24 | Skotizo | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 25 | Barrows | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | N/A | PASS | PASS | N/A | PASS |
| 26 | Grotesque Guardians | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 27 | The Nightmare | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 28 | Phosani's Nightmare | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 29 | Araxxor | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 30 | Maggot King | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | N/A | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 31 | The Leviathan | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 32 | The Whisperer | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 33 | Vardorvis | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 34 | Duke Sucellus | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 35 | Doom of Mokhaiotl | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | N/A | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 36 | Mad Angel | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 37 | Abyssal Sire | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | N/A | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 38 | Kraken | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS |
| 39 | Cerberus | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 40 | Thermonuclear smoke devil | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | N/A | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 41 | Alchemical Hydra | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | N/A | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 42 | Shellbane gryphon | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 43 | Tormented Demons | Demi | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | N/A | PASS | N/A | PASS | PASS | N/A | PASS |
| 44 | Demonic Gorillas | Demi | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | N/A | PASS | N/A | PASS | PASS | N/A | PASS |
| 45 | Lizardman Shamans | Demi | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | N/A | PASS | N/A | PASS | PASS | N/A | PASS |
| 46 | Eclipse Moon | Moons | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 47 | Blood Moon | Moons | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 48 | Blue Moon | Moons | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 49 | The Mimic | Regular | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | N/A | N/A | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 50 | King Black Dragon | Wilderness access | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 51 | Chaos Fanatic | Wilderness | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 52 | Crazy archaeologist | Wilderness | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 53 | Scorpia | Wilderness | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 54 | Chaos Elemental | Wilderness | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 55 | Vet'ion | Wilderness | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 56 | Calvar'ion | Wilderness | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 57 | Venenatis | Wilderness | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 58 | Spindel | Wilderness | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 59 | Callisto | Wilderness | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |
| 60 | Artio | Wilderness | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | PASS | N/A | PASS |

## Findings and corrections (each separately)

1. **ACT-BOSS-01 · Current Activity stayed idle after a Brutus kill (P0).** The donor's boss-trip path was never ported, so no boss reached Current Activity. Brutus was not a special case. Fixed with one boss adapter per encounter. The game's count line is decisive, so a single kill starts the trip. Fight duration and personal best show as times. Boss loot follows its kill line. Chat event IDs and loot identity keep kills single. A Slayer task does not take a boss trip over. Regression: `test/C/BossActivityTest`.
2. **ACT-BOSS-01 · Boss Chronicle was partly affected.** Chat KC reached Chronicle for bosses with a Hiscores row, Brutus included. The three Moons and the Barrows chest count never did. Personal bests came only from Collection Log pages, never from the kill's duration line. Loot from a differently named NPC or chest was never attributed. All three are fixed. Regression: `KillTrackingMatrix`, `ChronicleMatrix`.
3. **OUT · Scorpia redundant d'hide switches and "Unknown" style (P0).** Already corrected by Feral in `3f9d9f96`. Escape armour now competes only when it is a real Magic-defence upgrade over the worn piece, and it is off by default. The sole documented approach supplies the heading. Re-verified here by CI and the matrix; Feral's Balanced objective and poison logic are untouched.
4. **OUT-STYLE-02 · 22 encounters with several documented approaches read "Unknown".** Outfitter still never guesses between styles, as in Feral's rule. The heading now reads "Choose a style".
5. **BNT-002 · Rigid 80% Bounties threshold (P0).**
   - Gear is graded against the Wiki tiers. The Entry tier means Sufficient, Recommended means Close, and Optimal means Near-optimal.
   - Kill history softens the wording but never upgrades short gear.
   - Wilderness bosses use Outfitter's own gate instead of being excluded.
   - Categories, manual refresh and the scan are unchanged, and no background work was added.
   - Regressions: `test/B`.
6. **CHR-002 · Missing notable-drop sprites on every boss.** Rows froze a scaled copy of RuneLite's asynchronous item image when the row was built, so uncached sprites stayed blank. Rows now paint the current image every frame. Separately, 28 archived drops had no item ID. They now have Wiki-verified IDs.
7. **CHR-002 · Chronicle presentation.**
   - The Overview shows difficulty, approaches, location and current requirements from live evidence (the same source as Bounties).
   - Archived research, quality notes, historical access notes, sources and saved-data status are collapsed under "Research and evidence".
   - The dropdowns no longer wrap, and the totals summary no longer clips.
   - Personal bests show as game times.
8. **PF-WIN-01 · Pathfinder atlas window emptied on logout.** The signed-out page took over the parked window and replaced the neutral view with an empty atlas. Now only a live signed-in account takes the window back. Size, position and monitor are never changed by parking. Regression: `test/F`.
9. **HOME-002 · Did You Know card removed.** Reminders, objectives and activity are unchanged.
10. **TPT-ICON-001 (PR #137) qualified.** It compiles and passes against RuneLite 1.13.10 on both platforms. It changes no Best in Bank engine files.

## Not verified here (needs the owner retest)

- Live game text for every boss. Count, duration and loot-source wording comes from the Hiscores names and the Wiki, not from a live client.
- The appearance of the changed panels at the actual sidebar width.
- The Pathfinder window on Windows across logout and login, including multiple monitors.
- The native bank tab icon in a real bank: a player-chosen icon, a restart, an account switch and Pre-Pot.
- Bounties readiness against a real bank and real kill history.

## Proposed parity ledger rows (for Solis; `main` was not edited)

| ID | State | Capability | Evidence |
|---|---|---|---|
| ACT-BOSS-01 | AUTOMATED VERIFIED | Boss trips in Current Activity; chat KC, PB and paired loot in Chronicle | `BossActivityTest`, `KillTrackingMatrix`, `ChronicleMatrix`; CI both OSes. Native pending. |
| BNT-002 | AUTOMATED VERIFIED | Tiered Bounties gear grade; Wilderness parity with Outfitter | `test/B`, `OutfitterMatrix` Bounties column. Native pending. |
| CHR-002 | AUTOMATED VERIFIED | Live drop sprites, 28 drop IDs, simplified overview, current vs historical access | `ChronicleMatrix`. Visual check pending. |
| PF-WIN-01 | AUTOMATED VERIFIED | Atlas window parked while signed out | `PathfinderWindowTest`. Native pending. |
| HOME-002 | AUTOMATED VERIFIED | Did You Know removed | Source and packaging tests. Visual check pending. |
| OUT-STYLE-02 | AUTOMATED VERIFIED | "Choose a style" instead of "Unknown" | `OutfitterMatrix` Styles column. |
| TPT-ICON-001 | AUTOMATED VERIFIED | Encounter icon on the persistent Best in Bank tab | `BankTabIconTest`, matrix Icon column. Native pending. |
| QUAL-060 | AUTOMATED VERIFIED (simulated) | 60-encounter qualification matrix | This file. Live acceptance not declared. |
