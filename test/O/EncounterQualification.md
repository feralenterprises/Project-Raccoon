# Best in Bank • encounter qualification

**Playtest only, 15 December 2026** · Baseline `4e28a41` · Functional freeze remains open for live validation.

The original build packed 28 sharks for Blood Moon with verified gathering skills. The same bank now reserves the inventory for camp supplies. The original Scorpia plan rejected 12 packed venom sacs and reported zero Ice Barrage casts despite 300 ice sacks. Both readiness errors reproduced independently of the equipment objective.

## What the numbers mean

The [executable comparison](EncounterQualification.java) builds two synthetic members accounts. Relevant levels are 78 or 95. The smaller bank contains a whip, defender, Barrows gear, Proselyte, a crossbow and trident. The larger bank adds higher-tier armour, a dragon hunter crossbow, Kodai wand and shield options. These banks are regression fixtures with deliberate alternatives and surplus quantities. They do not represent a player's wealth. The Scorpia comparison uses uniform test prices to isolate equipment choice. Separate assertions enforce restrictive prices, Ironman spares and the disabled Wilderness gate. Never use the comparison as an assessment of actual death risk.

Every row goes through Feral Gear Lab and the final Best in Bank planner. The test compares the returned worn items, checks actual allocation against stock and rejects blockers for these fixtures. Some results remain provisional because checks and missing optional supplies are independent of equipment quality. Default offline assumptions include off-task combat, gated prayers assumed unlocked when unobserved, no thralls, no Mark of Darkness, and no kill specials. A separate case enables those toggles.

DPS means estimated outgoing damage per second for the selected target and style. Percentages use that account's DPS choice. Parenthetical numbers are equipment bonuses. Prayer points here mean equipment prayer bonus, never doses saved. All changes are relative to the DPS row.

## Scorpia escape switches

The live playtest confirmed that packed Araxyte venom sacs now clear the poison warning. The follow-up exposed two unrelated issues. The guide packed both d’hide pieces regardless of the actual equipment, and the two headings used a blank archived style. Best in Bank now uses the sole supported documented approach when the archived style is blank. The Swing test checks Magic on the equipment panel and the published bank heading.

**Settings → Wilderness Best in Bank → Wilderness escape switches** defaults to off in the RuneLite profile. Enabling it allows each piece to compete for a slot after required supplies and reserved switch space. The lockpick and poison checks are separate. The table uses the level 95 Balanced fixture with different body and leg options, sufficient blighted fish, and no sharks. All six plans fill 28 slots and keep the lockpick, sacs and ice sacks.

| Worn body and legs | Magic defence change from body / chaps | Packed when on | Blighted mantas off / on |
|---|---:|---|---:|
| Elite Void | 0 / −7 | Neither | 21 / 21 |
| Ahrim’s | +15 / +1 | Body | 21 / 20 |
| Mystic | +25 / +8 | Both | 21 / 19 |

The cutoff of +8 Magic defence per slot is a conservative tuning choice. A switch also has to preserve Prayer and the sum of stab, slash, crush and ranged defence. Any individual physical loss greater than twice the Magic gain disqualifies it. Ahrim’s body illustrates the trade-off. It gives up 22 stab and 18 crush defence for 15 Magic, 50 ranged and 1 slash. The stronger Magic improvement gets priority if only one slot remains. Unknown stock, unverified requirements and items outside the risk allowance cannot qualify. No escape probability or food-equivalent survival value is inferred.

A separate Swing test with three spell rune stacks has space for just the body. Changing the policy on the same bank drops that body and preserves all three rune stacks. The remaining Wilderness profiles were checked for the same armour references. Only Scorpia uses these pieces as escape switches. Combat swaps and route tools keep their existing rules.

## Rune pouch qualification

[Reproducible cases](RunePouchQualification.java) exercise regular, divine and Trouver-locked pouches. Item identity comes from the physical item ID. Current carried rune types and counts come from the client’s rune pouch varbits and rune enum. Banked pouches establish identity and lock status only. Changing the contents retires the old plan. Pouch contents stay separate from bank ownership, bank withdrawals and saved account data.

For Scorpia a pouch has to replace at least two full combat rune stacks. A synthetic Fire Surge setup replaces three stacks with one carried locked pouch, freeing two slots for blighted food. Partial stacks receive no credit toward this slot-saving rule. Ice sacks that already fund an ice spell need no pouch. Other guide setups can retain a pouch for support spells, with a reminder to verify its contents.

The Wilderness policy checks the physical lock, conflicting death evidence and every rune stack, including unused runes. Main accounts allow for a possible 500,000 GP deep Wilderness repair under the per-item limit. Ironman plans check spare runes in a current bank. The [lock](https://oldschool.runescape.wiki/w/Locked) does not protect [stored runes](https://oldschool.runescape.wiki/w/Rune_pouch) in PvP. Exact death costs and escape success remain unverified.

## Encounter decisions

| Encounter | Decision and important constraint | Balanced loss ceiling |
|---|---|---:|
| Blood Moon | Slash defence can interrupt the escalating chain and reduce healing. The highest armour preference applies here. | 12% |
| Blue Moon | Slash defence against chains. Crush is an offensive weakness. | 8% |
| Eclipse Moon | Slash defence against chains. Stab is an offensive weakness. The regular target does not simulate clone timing. | 8% |
| Zulrah | Magic-only gear against Serpentine. Weight ranged defence heavily for Tanzanite while praying Magic, with a smaller magic allowance. Keep the venom and recoil checks. | 6% |
| Vorkath | With shield and Protect from Missiles, favour magic defence. Melee covers slash and ranged. Dragonfire protection is checked separately. Preserve recovery and compare the owned bolt options. | 6% shielded ranged, 7% otherwise |
| Giant Mole | At 43+ Prayer assume Protect from Melee. Extra crush defence then earns no credit. Conserve prayer while chasing. Without that evidence value crush defence. | 4% |
| Commander Zilyana | For a ranged kite with Magic protection, value ranged defence against Bree and prayer efficiency. Keep movement supplies separate. | 8% |
| Scorpia | Value prayer and magic accuracy for freezes. Keep stab defence for melee exposure and cover offspring when missile prayer is unavailable. Retain the risk and escape checks. | 6% |

## Equipment comparisons

### Account with levels at 78

| Encounter | Objective | DPS | Change | Slash / stab / crush / ranged / magic | Prayer | Gear or replacements |
|---|---|---:|---:|---|---:|---|
| Blood Moon | DPS | 7.9320 | — | 275 / 257 / 266 / 225 / 18 | 10 | Helm of neitiznot, Fire cape, Amulet of fury, Abyssal whip, Fighter torso, Dragon defender, Dharok's platelegs, Barrows gloves, Dragon boots, Berserker ring (i) |
| Blood Moon | Balanced | 7.7568 | -2.21% | 310 / 317 / 311 / 282 / 26 | 14 | Dharok's platebody, Verac's plateskirt |
| Blood Moon | Defensive | 7.2720 | -8.32% | 367 / 366 / 356 / 360 / 26 | 14 | Verac's helm, Dharok's platebody, Dragon sq shield, Verac's plateskirt |
| Blue Moon | DPS | 7.5850 | — | 275 / 257 / 266 / 225 / 18 | 10 | Helm of neitiznot, Fire cape, Amulet of fury, Abyssal whip, Fighter torso, Dragon defender, Dharok's platelegs, Barrows gloves, Dragon boots, Berserker ring (i) |
| Blue Moon | Balanced | 7.5850 | +0.00% | 275 / 257 / 266 / 217 / 22 | 14 | Verac's plateskirt |
| Blue Moon | Defensive | 7.3075 | -3.66% | 339 / 341 / 331 / 308 / 23 | 14 | Verac's helm, Dharok's platebody, Verac's plateskirt |
| Eclipse Moon | DPS | 4.2741 | — | 275 / 257 / 266 / 225 / 18 | 10 | Helm of neitiznot, Fire cape, Amulet of fury, Abyssal whip, Fighter torso, Dragon defender, Dharok's platelegs, Barrows gloves, Dragon boots, Berserker ring (i) |
| Eclipse Moon | Balanced | 4.2741 | +0.00% | 275 / 257 / 266 / 217 / 22 | 14 | Verac's plateskirt |
| Eclipse Moon | Defensive | 4.1422 | -3.09% | 310 / 317 / 311 / 282 / 26 | 14 | Dharok's platebody, Verac's plateskirt |
| Zulrah | DPS | 3.9103 | — | 111 / 130 / 145 / 27 / 122 | 5 | Ahrim's hood, Saradomin cape, Amulet of fury, Trident of the seas (full), Ahrim's robetop, Mage's book, Ahrim's robeskirt, Barrows gloves, Mystic boots, Ring of recoil |
| Zulrah | Balanced | 3.8612 | -1.26% | 156 / 170 / 183 / 83 / 116 | 8 | Verac's helm |
| Zulrah | Defensive | 3.6608 | -6.38% | 214 / 199 / 205 / 164 / 86 | 13 | Verac's helm, Verac's brassard |
| Vorkath | DPS | 4.1952 | — | 129 / 139 / 148 / 156 / 134 | 12 | Helm of neitiznot, Ava's accumulator, Amulet of fury, Ruby bolts (e), Rune crossbow, Karil's leathertop, Anti-dragon shield, Karil's leatherskirt, Barrows gloves, Mystic boots, Ring of the gods |
| Vorkath | Balanced | 4.1952 | +0.00% | 129 / 139 / 148 / 156 / 134 | 12 | Same gear |
| Vorkath | Defensive | 4.1952 | +0.00% | 129 / 139 / 148 / 156 / 134 | 12 | Same gear |
| Giant Mole | DPS | 2.1844 | — | 275 / 257 / 266 / 225 / 18 | 10 | Helm of Neitiznot, Fire cape, Amulet of fury, Abyssal whip, Fighter torso, Dragon defender, Dharok's platelegs, Barrows gloves, Dragon boots, Berserker ring (i) |
| Giant Mole | Balanced | 2.1579 | -1.21% | 202 / 208 / 205 / 160 / 22 | 24 | Proselyte hauberk, Proselyte cuisse |
| Giant Mole | Defensive | 2.1579 | -1.21% | 202 / 208 / 205 / 160 / 22 | 24 | Proselyte hauberk, Proselyte cuisse |
| Commander Zilyana | DPS | 1.9879 | — | 171 / 181 / 195 / 197 / 131 | 8 | Helm of neitiznot, Ava's accumulator, Amulet of fury, Diamond bolts (e), Rune crossbow, Karil's leathertop, Dragon sq shield, Karil's leatherskirt, Barrows gloves, Mystic boots, Berserker ring (i) |
| Commander Zilyana | Balanced | 1.9755 | -0.62% | 201 / 206 / 208 / 224 / 129 | 12 | Verac's helm, Ring of the gods |
| Commander Zilyana | Defensive | 1.9755 | -0.62% | 201 / 206 / 208 / 224 / 129 | 12 | Verac's helm, Ring of the gods |
| Scorpia | DPS | 4.4741 | — | 111 / 134 / 145 / 27 / 122 | 5 | Ahrim's hood, Saradomin cape, Amulet of fury, Trident of the seas (full), Ahrim's robetop, Mage's book, Ahrim's robeskirt, Barrows gloves, Mystic boots, Treasonous ring |
| Scorpia | Balanced | 4.4574 | -0.37% | 167 / 181 / 193 / 95 / 118 | 14 | Verac's helm, Fire cape, Ring of the gods |
| Scorpia | Defensive | 4.4518 | -0.50% | 184 / 197 / 211 / 95 / 115 | 14 | Verac's helm, Fire cape, Dragon boots, Ring of the gods |

### Account with levels at 95

| Encounter | Objective | DPS | Change | Slash / stab / crush / ranged / magic | Prayer | Gear or replacements |
|---|---|---:|---:|---|---:|---|
| Blood Moon | DPS | 10.0734 | — | 248 / 264 / 275 / 264 / 0 | 9 | Helm of neitiznot, Infernal cape, Amulet of torture, Abyssal whip, Bandos chestplate, Avernic defender, Bandos tassets, Ferocious gloves, Primordial boots, Berserker ring (i) |
| Blood Moon | Balanced | 10.0628 | -0.11% | 277 / 288 / 295 / 290 / -3 | 9 | Verac's helm |
| Blood Moon | Defensive | 9.5333 | -5.36% | 384 / 381 / 373 / 371 / 31 | 14 | Verac's helm, Amulet of fury, Dharok's platebody, Dragonfire shield, Verac's plateskirt |
| Blue Moon | DPS | 12.0663 | — | 248 / 264 / 275 / 264 / 0 | 11 | Helm of neitiznot, Infernal cape, Amulet of torture, Inquisitor's mace, Bandos chestplate, Avernic defender, Bandos tassets, Ferocious gloves, Primordial boots, Berserker ring (i) |
| Blue Moon | Balanced | 12.0663 | +0.00% | 277 / 288 / 295 / 290 / -3 | 11 | Verac's helm |
| Blue Moon | Defensive | 11.5391 | -4.37% | 384 / 381 / 373 / 371 / 31 | 16 | Verac's helm, Amulet of fury, Dharok's platebody, Dragonfire shield, Verac's plateskirt |
| Eclipse Moon | DPS | 7.7910 | — | 248 / 264 / 275 / 264 / 0 | 11 | Helm of neitiznot, Infernal cape, Amulet of torture, Inquisitor's mace, Bandos chestplate, Avernic defender, Bandos tassets, Ferocious gloves, Primordial boots, Berserker ring (i) |
| Eclipse Moon | Balanced | 7.7910 | +0.00% | 248 / 264 / 275 / 264 / 0 | 11 | Same gear |
| Eclipse Moon | Defensive | 7.2829 | -6.52% | 350 / 352 / 341 / 365 / 12 | 10 | Verac's helm, Dharok's platebody, Dragonfire shield |
| Zulrah | DPS | 6.0880 | — | 171 / 180 / 201 / 0 / 116 | 4 | Ahrim's hood, Imbued Saradomin cape, Occult necklace, Kodai wand, Ahrim's robetop, Ancient wyvern shield, Ahrim's robeskirt, Tormented bracelet, Eternal boots, Ring of recoil |
| Zulrah | Balanced | 5.8315 | -4.21% | 191 / 201 / 237 / 113 / 125 | 10 | Verac's helm, Spectral spirit shield |
| Zulrah | Defensive | 5.4179 | -11.01% | 247 / 247 / 279 / 246 / 89 | 11 | Verac's helm, Bandos chestplate, Spectral spirit shield |
| Vorkath | DPS | 9.0076 | — | 179 / 185 / 198 / 188 / 146 | 10 | Armadyl helmet, Ava's accumulator, Salve amulet(ei), Ruby dragon bolts (e), Dragon hunter crossbow, Armadyl chestplate, Dragonfire shield, Armadyl chainskirt, Barrows gloves, Pegasian boots, Ring of the gods |
| Vorkath | Balanced | 9.0076 | +0.00% | 179 / 185 / 198 / 188 / 146 | 10 | Same gear |
| Vorkath | Defensive | 9.0076 | +0.00% | 179 / 185 / 198 / 188 / 146 | 10 | Same gear |
| Giant Mole | DPS | 3.9702 | — | 248 / 272 / 267 / 264 / 0 | 11 | Helm of Neitiznot, Infernal cape, Amulet of torture, Inquisitor's mace, Bandos chestplate, Avernic defender, Bandos tassets, Ferocious gloves, Primordial boots, Treasonous ring (i) |
| Giant Mole | Balanced | 3.8759 | -2.38% | 186 / 201 / 180 / 132 / 0 | 23 | Proselyte hauberk, Proselyte cuisse |
| Giant Mole | Defensive | 3.8759 | -2.38% | 186 / 201 / 180 / 132 / 0 | 23 | Proselyte hauberk, Proselyte cuisse |
| Commander Zilyana | DPS | 3.4662 | — | 155 / 164 / 203 / 167 / 165 | 8 | Armadyl helmet, Ava's accumulator, Necklace of anguish, Diamond dragon bolts (e), Dragon hunter crossbow, Armadyl chestplate, Spectral spirit shield, Armadyl chainskirt, Barrows gloves, Pegasian boots, Berserker ring (i) |
| Commander Zilyana | Balanced | 3.4662 | +0.00% | 156 / 165 / 196 / 168 / 166 | 12 | Ring of the gods |
| Commander Zilyana | Defensive | 3.3455 | -3.48% | 206 / 214 / 240 / 216 / 156 | 14 | Verac's helm, Ring of the gods |
| Scorpia | DPS | 6.7025 | — | 171 / 188 / 201 / 0 / 116 | 4 | Ahrim's hood, Imbued saradomin cape, Occult necklace, Kodai wand, Ahrim's robetop, Ancient wyvern shield, Ahrim's robeskirt, Tormented bracelet, Eternal boots, Treasonous ring (i) |
| Scorpia | Balanced | 6.7025 | +0.00% | 172 / 181 / 202 / 1 / 117 | 8 | Ring of the gods |
| Scorpia | Defensive | 6.7025 | +0.00% | 172 / 181 / 202 / 1 / 117 | 8 | Ring of the gods |

## Audit findings and limits

- **Gear search.** The old Balanced path required zero loss and a null protection input disabled its experimental cost comparison. Defensive accepted any positive damage. The previous cost model bounds attacker accuracy but lacks phase frequencies, incoming accuracy bonuses and reliable exposure timing. It remains outside the production decision. The corrected search reuses the lab's damage, availability, special, style and lock checks. It ranks worn damage without hypothetical switch specials. It compares up to three weapon results per tab and repeatedly takes the best improving single armour change. This bounded search cannot prove a global optimum across every gear combination.
- **Trade-offs.** [EncounterObjective](../../src/main/java/gg/feral/burrow/gearlab/calc/EncounterObjective.java) scores log DPS, encounter-weighted defence with diminishing returns, and the relative prayer drain per damage proxy proportional to 1 / (DPS × (30 + prayer bonus)). Ammunition recovery and Scorpia freeze accuracy have explicit preferences. Defensive triples the armour weight and increases prayer weight by half, retaining at least 80% of the best worn DPS within the same search. Thresholds and weights are tunable playtest decisions. They are not measured probabilities. The floor is applied once across attack tabs, before separate ammo transitions, hybrid execution and risk-constrained searches.
- **Damage model.** The lab uses attack rolls, speed, damage distributions, target armour, equipment effects and health-sensitive calculations including ruby bolts. Vorkath can separately recommend a diamond bolt switch. The figures do not integrate the player's actual switch timing. Zulrah single-style DPS is not a rotation average. The lab does not turn Blood Moon healing, failed freezes, walking, missed ticks, eating, prayer flicking, Mole digs or minion exposure into net encounter DPS.
- **Moons.** Camp food requires 30 Cooking and either 20 Hunter for moss lizards or 20 Fishing for bream. The plan compares the two healing limits when both routes qualify. The local potion requires 38 Herblore and restores prayer. Attack and Strength boost tiers change at 45 and 55. Local supplies have no bank IDs or withdrawal claims. If skill evidence falls short, offer up to ten owned foods or two restoration vials independently, with a verification prompt. These are fallback budgets only. Quest stage, actual preparation and camp access still need confirmation. Optional special weapons and a clone alternative never require missing bank food.
- **Scorpia.** A single observed sac can cover poison. Guide quantities, potion alternatives and worn immunity are separate from prolonged venom protection. Sacs inflict potentially lethal self-damage. Ice sacks cover Ancient ice casts at Scorpia, never unrelated spells or other bosses. Below a full sack budget, the existing loose-rune or powered-staff fallback is used. Mixed partial stacks and loose runes are not combined into a cast forecast. Check the spellbook, freezes, route, equipment charges and death interface in game. The lockpick is independent of optional escape armour. Both use observed, risk-filtered stock.
- **Unmeasured.** No prediction of incoming damage per kill, exact prayer or food consumption, death probability, kills per trip, net profit or sustainable kills per hour. The existing 250-attack stock rule is a preparation policy. Gear bonuses are not damage-reduction percentages. No estimate certifies actual protection in PvP.

## Reproduction and release check

Use the repository's integrated qualification workflow with JDK 11 and RuneLite 1.13.10. Run the Gradle qualification task followed by `python test/qualify.py`. The test prints the 48 rows above. The normal Windows check is `PLAY-RACCOON.cmd --check`. No player files or saved settings are needed for these tests.

Live sign-off still requires a Windows session with a real bank, current quest and skill evidence, signed-in profile changes, and the user's risk settings. Check the Moons preparation notes, the physical Scorpia grid, and the objective details with the same bank before and after each toggle.

## Mechanics references

[Moons of Peril strategy](https://oldschool.runescape.wiki/w/Moons_of_Peril/Strategies) · [Moonlight potion](https://oldschool.runescape.wiki/w/Moonlight_potion) · [Moss lizard](https://oldschool.runescape.wiki/w/Moss_Lizard) · [Bream](https://oldschool.runescape.wiki/w/Raw_bream) · [Scorpia](https://oldschool.runescape.wiki/w/Scorpia/Strategies) · [Araxyte venom sac](https://oldschool.runescape.wiki/w/Araxyte_venom_sac) · [Ice sacks](https://oldschool.runescape.wiki/w/Blighted_ancient_ice_sack) · [Zulrah](https://oldschool.runescape.wiki/w/Zulrah/Strategies) · [Vorkath](https://oldschool.runescape.wiki/w/Vorkath/Strategies) · [Giant Mole](https://oldschool.runescape.wiki/w/Giant_Mole/Strategies) · [Commander Zilyana](https://oldschool.runescape.wiki/w/Commander_Zilyana/Strategies)
