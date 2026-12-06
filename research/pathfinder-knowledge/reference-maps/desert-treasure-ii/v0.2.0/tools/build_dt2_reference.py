#!/usr/bin/env python3
"""Builds the Desert Treasure II Pathfinder reference map (pathfinder.reference-map/1).

Scope (owner, 2026-12-06): prerequisites, items to bring, optional combat prep, rewards and unlocks. An item may be
flagged as needed later, but the map never says when or how it is used. No walkthrough, no step tracker, no puzzle
solutions, no route through the quest: enemies are listed alphabetically, not in quest order, and no quest section is
named.

Sources: the OSRS Wiki is the primary source for every fact (CC BY-NC-SA 3.0; facts only, no prose reproduced; URL
and retrieval time). Quest Helper (BSD-2-Clause, file and line at a pinned commit) is a cross-check only: where it
agrees it is recorded under crossCheck, where it differs both values are kept, and anything only it states is
marked singleSource. RuneLite 1.13.8 (BSD-2-Clause) supplies item ids. Rights class: W = Wiki fact, held for owner
clearance before it may ship inside the plugin; U = upstream BSD-2 code fact, cleared with notice.

v0.2.0 (owner directive, 2026-12-06): acquisition routes carry structured requirements so the engine can join them
to the wider network (a route that needs 77 Runecraft links to the Runecraft milestones), and the facemask accepts every
Slayer helmet variant (ids from Quest Helper's collection at the pinned commit, resolved through RuneLite 1.13.8).

Usage: build_dt2_reference.py <runelite 1.13.8 api checkout> <quest-helper checkout> <out.json>
"""
import json
import re
import sys

QH_COMMIT = "077d2357b4bdecf3ac7960d8ae8f02e277e4954f"
RL_COMMIT = "8397ec7131ec029bef30ab8ae835b3eb3ebffd9a"
QH = "src/main/java/com/questhelper/helpers/quests/"
WIKI = "https://oldschool.runescape.wiki/w/"


def qh(file, line):
    return {"source": "quest-helper", "file": QH + file, "line": line, "commit": QH_COMMIT, "rights": "U"}


def wiki(page, retrieved):
    return {"source": "osrs-wiki", "url": WIKI + page, "retrieved": retrieved, "rights": "W"}


DT2 = wiki("Desert_Treasure_II_-_The_Fallen_Empire", "2026-12-06T16:39Z")
QH_DT2 = "deserttreasureii/DesertTreasureII.java"


def main():
    rl_root, qh_root, out = sys.argv[1:4]
    src = open(rl_root + "/runelite-api/src/main/java/net/runelite/api/gameval/ItemID.java", encoding="utf-8").read()
    ids = {}
    for m in re.finditer(r"public static final int (\w+)\s*=\s*(\d+);", src):
        ids.setdefault(m.group(1), int(m.group(2)))

    coll = open(qh_root + "/src/main/java/com/questhelper/collections/ItemCollections.java", encoding="utf-8").read()
    block = coll[coll.index("slayer_helmets = ImmutableList.of("):]
    block = block[:block.index(");")]
    helmets = [c for c in re.findall(r"ItemID\.(\w+)", block) if c in ids]

    def skill(s, l, note=None):
        r = {"kind": "skill", "skill": s, "level": l}
        if note:
            r["note"] = note
        return r

    def item(name, consts, qty, cross, where=(), consumed=True):
        return {"name": name, "itemIds": [ids[c] for c in consts], "constants": list(consts), "quantity": qty,
                "consumed": consumed, "neededLater": True,
                "evidence": {"primary": DT2, "crossCheck": cross}, "whereToGet": list(where)}

    aubury = wiki("Aubury%27s_Rune_Shop", "2026-12-06T21:40Z")
    elemental = [{"how": "Buy from a rune shop, e.g. Aubury's Rune Shop (Varrock, free-to-play)", "price": "4 coins each at Aubury's", "evidence": aubury}]
    where = {
        "DEATHRUNE": [{"how": "Buy from most magic shops: Aubury's Rune Shop (Varrock) or Betty's Magic Emporium (Port Sarim), both free-to-play",
                       "price": "180 coins each", "evidence": wiki("Death_rune", "2026-12-06T11:54Z")}],
        "CHAOSRUNE": [{"how": "Buy from a rune shop, e.g. Aubury's Rune Shop (Varrock, free-to-play)", "price": "90 coins each at Aubury's", "evidence": aubury}],
        "BLOODRUNE": [{"how": "Buy (members): Magic Guild Store, Baba Yaga, Ali's Discount Wares, Battle Runes, Regath's Wares, Amlodd",
                       "price": "400-560 coins each by shop", "evidence": wiki("Blood_rune", "2026-12-06T17:43Z")},
                      {"how": "Craft at a blood altar (77 Runecraft)", "price": None, "requires": [skill("RUNECRAFT", 77)],
                       "evidence": wiki("Blood_rune", "2026-12-06T17:43Z")}],
        "SOULRUNE": [{"how": "Buy (members): Magic Guild Store, Baba Yaga, Ali's Discount Wares, Regath's Wares",
                      "price": "300-420 coins each by shop", "evidence": wiki("Soul_rune", "2026-12-04T20:56Z")},
                     {"how": "Craft at the Soul Altar (90 Runecraft)", "price": None, "requires": [skill("RUNECRAFT", 90)],
                      "evidence": wiki("Soul_rune", "2026-12-04T20:56Z")}],
        "WATERRUNE": elemental, "AIRRUNE": elemental, "FIRERUNE": elemental,
        "FD_RING_VISIBILITY": [{"how": "Rasolo, south of Baxtorian Falls, gives it during Desert Treasure I and replaces it free if lost",
                                "price": "free", "requires": [{"kind": "quest", "quest": "DESERT_TREASURE", "state": "STARTED"}],
                                "evidence": wiki("Ring_of_visibility", "2026-12-05T17:45Z")}],
        "SLAYER_FACEMASK": [{"how": "Buy from any Slayer Master (10 Slayer to wear)", "price": "200 coins",
                             "requires": [skill("SLAYER", 10, "needed to wear it")],
                             "evidence": wiki("Facemask", "2026-12-06T21:40Z")}],
    }
    runes = [("Death runes", "DEATHRUNE", 8), ("Chaos runes", "CHAOSRUNE", 16), ("Blood runes", "BLOODRUNE", 2),
             ("Water runes", "WATERRUNE", 4), ("Soul runes", "SOULRUNE", 2), ("Air runes", "AIRRUNE", 3), ("Fire runes", "FIRERUNE", 2)]

    def gate(enemy, wiki_level, qh_level):
        return {"enemy": enemy, "level": wiki_level, "crossCheckLevel": qh_level,
                "levelConflict": qh_level is not None and wiki_level is not None and qh_level != wiki_level}
    gates = [gate("Ancient Guardian", 153, 153), gate("Duke Sucellus", 538, 519), gate("Jhallan", 491, 491), gate("Kasonde", 193, 193),
             gate("Kasonde the Craven", 221, 221), gate("Ketla the Unworthy", 236, 236),
             gate("Lesser demons, black demons and abyssal creatures", None, None),
             gate("Mysterious Figure", 271, 271), gate("Persten the Deceitful", 264, 264), gate("The Forsaken Assassin", 252, 252),
             gate("The Leviathan", 593, 577), gate("The Whisperer", 587, 568), gate("Vardorvis", 572, 553)]
    gates.sort(key=lambda g: g["enemy"].lower())

    doc = {
        "schema": "pathfinder.reference-map/1",
        "version": "0.2.0",
        "status": "REFERENCE / DESIGN ONLY - not activated, not in the plugin bundle",
        "scope": "Prerequisites, items to bring, optional combat prep, rewards and unlocks. Items may be flagged as needed later; "
                 "the map never says when or how they are used. No walkthrough, step tracker, puzzle solutions or route.",
        "goal": {"id": "DESERT_TREASURE_II", "name": "Desert Treasure II - The Fallen Empire", "difficulty": "Grandmaster", "length": "Very Long",
                 "startPoint": "Ancient Vault, north-east of Nardah", "evidence": {"primary": DT2, "crossCheck": [qh(QH_DT2, 947)]}},
        "prerequisites": {
            "toStart": {
                "note": "The Wiki marks these as required to start and the skills as not boostable.",
                "skills": [{"skill": s, "level": l, "boostable": False, "evidence": {"primary": DT2, "crossCheck": [qh(QH_DT2, 947)]}}
                           for s, l in [("MAGIC", 75), ("FIREMAKING", 75), ("THIEVING", 70), ("HERBLORE", 62), ("RUNECRAFT", 60), ("CONSTRUCTION", 60)]],
                "spellbook": {"spellbook": "ANCIENT", "text": "On the Ancient Magicks spellbook", "evidence": {"primary": DT2, "crossCheck": [qh(QH_DT2, 319)]}},
            },
            "quests": {
                "timing": "NOT_STATED",
                "note": "Required for the quest. The Wiki does not mark these as needed to start or only later, so the map shows 'required' with no timing.",
                "direct": ["DESERT_TREASURE", "SECRETS_OF_THE_NORTH", "ENAKHRAS_LAMENT", "TEMPLE_OF_THE_EYE", "THE_GARDEN_OF_DEATH",
                           "BELOW_ICE_MOUNTAIN", "HIS_FAITHFUL_SERVANTS"],
                "fullTreeCount": 41,
                "evidence": {"primary": DT2, "crossCheck": [qh(QH_DT2, 947)]},
                "crossCheckResult": "Quest Helper's recursive tree (pinned graph, extractor fix e1b5236) contains all 41 Wiki quests and no others, "
                                    "except Plague City, which it reaches only through the either/or below.",
                "annotations": [{"quest": "CURSE_OF_THE_EMPTY_LORD", "text": "Listed by the Wiki for full ghostly robes", "evidence": DT2}],
            },
            "alternatives": [
                {"id": "dt1-slayer-or-plague-city", "text": "Within Desert Treasure I's requirements: 10 Slayer OR Plague City started",
                 "options": ["SLAYER 10", "PLAGUE_CITY started"],
                 "evidence": {"primary": None, "crossCheck": [qh("deserttreasure/DesertTreasure.java", 735)], "singleSource": True,
                              "note": "Wiki DT1 page not yet checked for this either/or"}},
            ],
        },
        "itemsToBring": {
            "note": "Required at some point in the quest. Flagged as needed later; when and how they are used is deliberately not shown.",
            "items": [item(n, [c], q, [qh(QH_DT2, 366)], where[c]) for n, c, q in runes] + [
                item("Ring of visibility", ["FD_RING_VISIBILITY"], 1, [qh(QH_DT2, 400)], where["FD_RING_VISIBILITY"], consumed=False),
                item("Facemask or Slayer helmet", ["SLAYER_FACEMASK"] + helmets, 1,
                     [qh(QH_DT2, 384), {"source": "quest-helper", "file": "src/main/java/com/questhelper/collections/ItemCollections.java",
                                        "line": 45, "commit": QH_COMMIT, "rights": "U", "note": "Slayer helmet variants"}],
                     where["SLAYER_FACEMASK"], consumed=False),
            ],
            "general": [
                {"name": "Combat gear for melee, ranged and magic", "tracked": False, "why": "Not one item; see combat prep",
                 "evidence": {"primary": None, "crossCheck": [qh(QH_DT2, 345)], "singleSource": True}},
                {"name": "Food", "tracked": False, "why": "Any good food; amount is the player's choice",
                 "evidence": {"primary": None, "crossCheck": [qh("deserttreasureii/SucellusSteps.java", 135)], "singleSource": True}},
            ],
            "obtainableDuringQuest": [{"name": "Tinderbox", "itemId": ids["TINDERBOX"]}, {"name": "Pestle and mortar", "itemId": ids["PESTLE_AND_MORTAR"]},
                                      {"name": "Pickaxe", "itemId": None}],
            "obtainableEvidence": DT2,
        },
        "recommendations": {
            "note": "Optional. Never a gate.",
            "wiki": [
                {"name": "Combat level 100", "evidence": DT2},
                {"name": "Digsite teleport", "itemIds": [], "evidence": DT2, "crossCheck": [qh(QH_DT2, 334)]},
                {"name": "Desert heat protection", "itemIds": [ids["WATER_SKIN4"]], "evidence": DT2, "crossCheck": [qh(QH_DT2, 317)]},
                {"name": "Desert amulet 4 or Nardah teleport", "itemIds": [ids["DESERT_AMULET_ELITE"]], "evidence": DT2, "crossCheck": [qh(QH_DT2, 323)]},
                {"name": "Xeric's talisman, or access to one in a player-owned house", "itemIds": [ids["XERIC_TALISMAN"]], "evidence": DT2, "crossCheck": [qh(QH_DT2, 382)]},
                {"name": "Stamina potions", "quantity": None, "itemIds": [ids["_4DOSESTAMINA"]], "evidence": DT2,
                 "crossCheck": [qh(QH_DT2, 383)], "crossCheckNote": "Quest Helper suggests 4"},
            ],
            "crossCheckOnly": {
                "note": "Recommended by Quest Helper but not in the Wiki's list. Shown as single-source, lowest confidence.",
                "items": [
                    {"name": "Amulet of the Eye or Temple of the Eye teleport", "itemIds": [ids["GOTR_AMULET_OF_THE_EYE"]], "evidence": qh(QH_DT2, 387)},
                    {"name": "Icy basalt", "itemIds": [ids["WEISS_TELEPORT_BASALT"]], "evidence": qh(QH_DT2, 392)},
                    {"name": "Mind altar or Lassar teleport", "itemIds": [ids["TELETAB_MIND_ALTAR"]], "evidence": qh(QH_DT2, 397)},
                    {"name": "Arclight", "itemIds": [ids["ARCLIGHT"]], "evidence": qh(QH_DT2, 390)},
                    {"name": "Prayer potions", "itemIds": [], "evidence": qh("deserttreasureii/SucellusSteps.java", 136)},
                ],
            },
        },
        "combatPrep": {
            "optional": True,
            "note": "An optional branch. Hard gates are the fights the quest requires; boss advice is how to prepare and is never a gate. "
                    "Listed alphabetically, not in quest order.",
            "hardGates": gates,
            "hardGateEvidence": {"primary": DT2, "crossCheck": [qh(QH_DT2, 814)]},
            "levelConflictNote": "The Wiki and Quest Helper differ on four quest-version boss levels. The Wiki level is shown; the cross-check level is kept.",
            "bossAdvice": [
                {"boss": "Duke Sucellus", "attacks": "Magic and crush", "weakness": "No elemental weakness; fully resistant to freezes",
                 "suggestedStyle": "Melee", "styleSource": "crossCheck",
                 "evidence": {"primary": wiki("Duke_Sucellus", "2026-12-06T11:26Z"), "crossCheck": [qh(QH_DT2, 906)]}},
                {"boss": "The Leviathan", "attacks": "Melee, ranged and magic", "weakness": "No elemental weakness",
                 "suggestedStyle": "Ranged", "styleSource": "primary",
                 "evidence": {"primary": wiki("The_Leviathan", "2026-12-06T03:57Z"), "crossCheck": [qh(QH_DT2, 898)]}},
                {"boss": "The Whisperer", "attacks": "Melee, ranged and magic, plus special attacks", "weakness": "Earth spells (60%)",
                 "suggestedStyle": "Magic", "styleSource": "crossCheck",
                 "evidence": {"primary": wiki("The_Whisperer", "2026-12-06T19:55Z"), "crossCheck": [qh(QH_DT2, 913)]}},
                {"boss": "Vardorvis", "attacks": "Melee (slash)", "weakness": "Fire spells (35%); lowest melee defence is slash",
                 "suggestedStyle": "Melee, slash", "suggestedPrayer": "Protect from Melee", "styleSource": "crossCheck",
                 "evidence": {"primary": wiki("Vardorvis", "2026-12-06T21:40Z"), "crossCheck": [qh("deserttreasureii/VardorvisSteps.java", 363)]}},
            ],
            "bossAdviceNote": "Attack styles and weaknesses come from the Wiki's pages for the standalone bosses (post-quest versions); the quest versions are weaker.",
            "prayerAdviceCrossCheckOnly": [
                {"boss": "Kasonde the Craven", "suggestedPrayer": "Protect from Ranged at range, Protect from Melee up close", "evidence": qh(QH_DT2, 788)},
                {"boss": "Ketla the Unworthy", "suggestedPrayer": "Protect from Ranged", "evidence": qh(QH_DT2, 785)},
                {"boss": "Persten the Deceitful", "suggestedPrayer": "Protect from Magic", "evidence": qh(QH_DT2, 791)},
                {"boss": "The Forsaken Assassin", "suggestedPrayer": "Protect from Ranged", "evidence": qh(QH_DT2, 783)},
            ],
            "general": [{"text": "Freezing spells, with reasonable magic accuracy", "evidence": qh(QH_DT2, 375), "singleSource": True}],
        },
        "rewards": {
            "questPoints": {"value": 5, "evidence": {"primary": DT2, "crossCheck": [qh(QH_DT2, 834)]}},
            "experience": {"text": "3 ancient lamps, 100,000 XP each in Attack, Strength, Defence, Hitpoints, Ranged, Magic or Prayer; the chosen skill must be 60 or higher",
                           "evidence": {"primary": DT2, "crossCheck": [qh(QH_DT2, 840)]}},
            "items": [{"name": "Ring of shadows", "itemId": ids["RING_OF_SHADOWS"]}, {"name": "Ancient lamp", "itemId": ids["DT2_REWARD_LAMP"], "quantity": 3}],
            "unlocks": [
                {"text": "Wearing ancient rings", "evidence": {"primary": DT2, "crossCheck": [qh(QH_DT2, 849)]}},
                {"text": "The Forgotten Four as repeatable bosses, including awakened versions", "evidence": {"primary": DT2, "crossCheck": [qh(QH_DT2, 849)]}},
                {"text": "Smelting chromium ingots at the Blast Furnace (first bar: 35,000 Smithing XP)", "evidence": {"primary": DT2}},
                {"text": "Mining in the Scar essence mine", "evidence": {"primary": DT2}},
                {"text": "Fighting Demonic Brutus", "evidence": {"primary": DT2}},
            ],
        },
        "evidenceRules": [
            "Item status counts only a current, complete bank plus current inventory and equipment. A stale (saved) or unavailable bank never proves an item is missing: the item shows Unknown.",
            "Quest states come only from verified client evidence; unread shows Unknown.",
            "The six skill levels are not boostable, so no boost option is offered.",
            "Boss advice is never a gate; only the hard-gate list is.",
        ],
        "upstream": {
            "osrsWiki": {"site": "https://oldschool.runescape.wiki", "license": "CC BY-NC-SA 3.0", "role": "primary", "used": "facts only; no text reproduced"},
            "questHelper": {"repository": "https://github.com/Zoinkwiz/quest-helper", "commit": QH_COMMIT, "license": "BSD-2-Clause",
                            "copyright": "Copyright (c) 2020, Zoinkwiz", "role": "cross-check"},
            "runelite": {"repository": "https://github.com/runelite/runelite", "commit": RL_COMMIT, "release": "1.13.8", "license": "BSD-2-Clause", "role": "item ids"},
        },
    }
    with open(out, "w", encoding="utf-8") as f:
        json.dump(doc, f, indent=1, ensure_ascii=False)
        f.write("\n")


if __name__ == "__main__":
    main()
