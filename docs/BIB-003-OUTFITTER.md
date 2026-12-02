# BIB-003 — Outfitter functional completion: methodology and owner decision package

Source of decisions: `afk/queue` `research/afk/decisions/OUTFITTER-2026-11-30.md`, the condensed index of the owner's decision file (SHA-256 `acf8066f…`). Feature IDs (`research/afk/FEATURE-INDEX.md`): O3H7Z Outfitter, D5P9K Best in Bank, U2R6X Pre-pot, W8C4J Wilderness. AFK-096 to AFK-107 (the combat mechanics research tier) have no receipts yet, so nothing below repeats or replaces them. AFK-013 (supply accounting) is the only related receipt; it is cited where it applies.

## What is implemented (no owner choice needed)

| Settled decision | Implementation | Checkpoint |
|---|---|---|
| Three objectives in one shared optimizer | DPS, Balanced and Defensive are three fixed priority orders in the same Gear Lab search (`FillMode`). No second engine. | BIB-003.1 |
| Balanced is the default for each new boss | A boss with no saved choice is Balanced. | BIB-003.1 |
| Persisted per account **and** boss; no global override | `best_in_bank_objectives_<account>`, one line per boss. The BIB-001 account-wide file is no longer opened, and Settings has no objective control. | BIB-003.1 |
| No unapproved scoring weights | None of the three objectives weighs damage against defence. BIB-001's equal-weight trade (`BalancedEstimate`) is no longer applied; it is kept and tested as Method B below. | BIB-003.1 |
| Player-selected maximum equipment changes per style transition, enforced inside the search before scoring | `HybridBankPlanner.candidate`: a candidate whose worst style change exceeds the limit is infeasible (score 0) with a reason, so no selection or refinement can pick it. Low limits add a weapon-only seed. | BIB-003.2 |
| Count every transition, 2H/offhand interactions and inventory space | Donor `HybridTransitions` (verified action order, two-handed displacement, peak carried items vs free inventory) and `LoadoutInventory` switch-space checks; the worst direction of every pair of styles is limited. | BIB-003.2 |
| Persist per account/boss; a single style needs no limit | Saved alongside the objective. The control is shown only for style-changing setups. | BIB-003.2 |
| Explain infeasible combinations | "needs N equipment actions in its worst style change (your limit: L)", and the planner's existing "No complete usable hybrid candidate" blocker. | BIB-003.2 |
| Pre-pot is an independent utility, not tied to a boss or Pathfinder; verify donor behaviour; no automation | Donor `PrePotBankLayout` (Burrow `67b7d84`) ported as `PrePotShelf`. The bank's Pre-pot button shows the open bank's own supplies; no boss, Outfitter selection or Pathfinder input. | BIB-003.3 |
| Custom loadouts never overwritten by recommendations | Unchanged; saving is explicit. | — |
| Wilderness and Never Risk | Unchanged and conservative: Best in Bank and the native bank offer are off under Wilderness rules (BIB-002). Never Risk is not implemented anywhere yet (see Gaps). | — |

### The three objectives, exactly

| Objective | Rule (strict priority, no weights) | What it guarantees | What it does not model |
|---|---|---|---|
| DPS | Highest calculated damage; empty armour slots take defence. | Unchanged from canonical. | Uptime, phases, specials beyond assumptions. |
| **Balanced** (default) | 1. The same damage as DPS, exactly. 2. Then the most defence against this boss's own attack styles in every slot where an item adds no damage. | Never trades damage for defence. Tested: equal DPS and weapon for every tested method, and through the 49-boss matrix. | Healing, supplies, prayer drain, survival, trip length. |
| **Defensive** | 1. The most defence against this boss's attack styles in every armour slot. 2. The weapon and fired ammunition stay as searched, and any slot change must leave the setup still dealing damage. 3. The weapon is then ranked by damage with that armour. | Mechanically viable offence (damage > 0, engine immunity rules). Tested across the matrix. | Whether the defence is worth the lost damage; a survival or trip model. |

"Defence against this boss" is the target-focused defence bonus (`DefenceFocus.TARGET`: the boss's attack styles from the Gear Lab data). It is an equipment-bonus proxy, not damage taken.

## Measured, estimated and unknown

| Quantity | Status | Source |
|---|---|---|
| Owned items, quantities, worn items, levels, quests, world type | **Measured** (live client, central account intelligence) | R02 observation; Bank Memory |
| Item bonuses, monster stats, attack styles, max hits | **Sourced** (game data / Wiki dataset pinned in the Gear Lab) | `gearlab` data |
| DPS, kill time (HP ÷ DPS), monster accuracy against a loadout | **Estimated** (formula; accuracy has no monster accuracy bonus for melee/ranged in the data) | Gear Lab; `BalancedEstimate` hand-calculation test |
| Incoming damage per kill, prayer points per kill | **Estimated, bounded** (each attack and accuracy bound a separate case; unknown attack mix) | `BalancedEstimate` |
| Attack frequency/mix weights, phase uptime, healing effects, eating and switching delay, trip overhead (bank, travel), deaths | **Unknown** (not in evidence) | AFK-096, 097, 098, 099, 100 and 105 are queued for these |
| Supply use per trip | **Unknown** until AFK-013's observed supply ledger is implemented | AFK-013 |

## Optimization mathematics: competing methods (owner choice, not selected)

One synthetic encounter, computed independently in Python (no engine code), shows where the candidates disagree. A melee boss with 600 HP attacks every 2.4 s, maximum hit 30 (mean 15 on a hit). The player owns two loadouts:

| | A (DPS armour) | B (defence armour) |
|---|---|---|
| DPS | 6.0 | 5.4 |
| Boss hit chance | 0.60 | 0.40 |
| Prayer bonus | 2 | 10 |
| Kill time (600/DPS) | **100.0 s** | 111.1 s |
| Boss attacks per kill | 41.7 | 46.3 |
| HP lost per kill (attacks × hit chance × 15) | 375.0 | **277.8** |
| Sharks per kill (20 HP each) | 18.75 | **13.89** |
| Prayer points per kill (protection, 1 point per 5·(1+bonus/30) s) | 18.75 | **16.67** |

| Method | Rule | Weights needed | A vs B | Pick |
|---|---|---|---|---|
| **A. Lexicographic (implemented Balanced)** | Damage first, then defence where free | None | B loses damage | **A** |
| **B. Equal-weight proxy (BIB-001, not applied)** | Σ (kill time, HP, prayer) each ÷ DPS-setup value | Equal weights (unapproved) | 3.000 vs 2.741 | **B** |
| **C. Sustained kills per hour** | Food-limited kills per trip; trip = kills × kill time + overhead | None, but needs trip overhead, eating and healing evidence | Overhead 30 s: 28.10 vs 27.28 /h. Overhead 120 s: 16.94 vs 18.51 /h | **A** at 30 s, **B** at 120 s |
| **D. Pareto (dominance only)** | Trade damage only if every cost is no worse | None | Neither dominates | **A** (keeps DPS) |

Defensive candidates: **D1 (implemented)** target defence first in armour, damage kept above zero; **D2** least HP lost per kill subject to damage ≥ X% of DPS (needs X); **D3** most food-limited kills per trip (needs the Method C evidence).

Reading: Method C is the closest to the owner's description ("useful sustained performance … damage, healing, prayer, duration, inventory and supply tradeoffs"). However, its answer flips on an unknown (trip overhead), and it needs healing and eating evidence (AFK-098, AFK-105) before it can be applied honestly. Methods A and D are safe with today's evidence; B is an arbitrary weighting.

## Owner decision package

| # | Decision | Options | Recommendation | Trade-off |
|---|---|---|---|---|
| 1 | Balanced methodology | A Lexicographic (now) · B Equal-weight · C Sustained kills/h · D Pareto | **Keep A now; adopt C once AFK-096–100/105 evidence exists** | A never loses damage but ignores survival; C models it but changes answer with unknown overhead today |
| 2 | Defensive methodology | D1 defence first (now) · D2 HP-per-kill with a damage floor X% · D3 kills/trip | **Keep D1; consider D2 with an owner-chosen X** | D1 can give up a lot of damage; D2 needs a number only the owner can set |
| 3 | Objective control placement | Outfitter Best in Bank section, under Gear source (now) · elsewhere | **Keep** (approved card, one dropdown, 225 px) | Native visual check required |
| 4 | Migration of BIB-001 account-wide objective values | Ignore (now) · copy to every boss · copy to bosses already planned | **Ignore** (never released; avoids a hidden global default) | A playtester's earlier choice is not carried over |
| 5 | Default switch limit | No limit (now) · a fixed number | **No limit** (no behaviour change until the player sets one) | The player must opt in |
| 6 | Offered limits | No limit, 1–6, 8 (now) | Keep, or trim to No limit, 2, 3, 4 | Fewer choices are clearer at 225 px |
| 7 | Counting rules (open in the decision index) | a. Worst single direction (now) vs round trip · b. Two-handed weapon removing the offhand counted 0 (now) or 1 · c. Ammunition change counted 1 (now) or 0 · d. Removing an item to leave a slot empty counted 1 (now) · e. Spell/spellbook and prayer changes not counted (now) | **Keep donor counting (a–e as now)** | Matches Burrow; round-trip counting would roughly double limits |
| 8 | Inventory capacity | Switch items and peak carried items must fit beside supplies (now, donor) | Keep | Can make low limits or full inventories infeasible; explained in the plan |
| 9 | Pre-pot placement | Native bank header "Pre-pot" button (now, donor placement from #34) · also a sidebar entry later | **Keep the bank button**; no new sidebar UI | No in-panel preview yet |
| 10 | Pre-pot section headings | Blank heading row per section (now) · donor text overlay on heading rows | Port the donor overlay in a later native-UI checkpoint | Overlay needs native acceptance |
| 11 | Pre-pot under Wilderness rules | Shown (now; the player's own bank, no recommendation; includes blighted supplies) · hidden | **Shown** | Never Risk does not yet exist to filter it |

## Remaining gaps (not implemented here)

- **Never Risk** (absolute account-wide exclusion) and the **Wilderness GP-loss budget** do not exist in canonical. Best in Bank stays off under Wilderness rules until they do (W8C4J; AFK-102 and AFK-103 queued).
- **Effective kill speed** (uptime, phases) and the Method C sustain model need AFK-096–100/105 evidence.
- **Custom loadouts:** saved setups are not flagged stale against a changed bank (existing behaviour).
- **Pre-pot:** no per-boss restock quantities (the donor's boss-tied `PrePotRoutine` stays in the Outfitter as an advisory list); section heading text overlay not ported.
- **Native:** the objective and switch-limit controls, and the Pre-pot shelf in the real bank, need signed-in acceptance.
