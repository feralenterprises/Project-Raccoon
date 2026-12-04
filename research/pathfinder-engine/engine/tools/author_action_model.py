#!/usr/bin/env python3
"""PF-01d: author data/action-model.json, the per-action outcome, duration and evidence model.

The rules catalog (data/catalog.json, digest cc163aae...) stays the single source of requirements, costs and grants.
This model only adds what the catalog does not carry: outcome class, duration range with uncertainty and the
supporting evidence note. It is pinned to the catalog digest and every catalog action must have exactly one entry.

Durations are ENGINE-TEAM ESTIMATES, uncalibrated: integer seconds of play for one execution (one batch unit for
batch actions), as [low, expected, high]. VARIABLE_YIELD actions give seconds per stated quantity of their target.
The tables below are written in minutes for review and converted to whole seconds.
Quest ranges follow the OSRS Wiki quest length bands (Very short / Short / Medium / Long / Very long) and are not
measured. They exist so that routes can report time with explicit uncertainty; they never change route selection.

Usage: python3 tools/author_action_model.py > data/action-model.json
"""
import hashlib
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
CATALOG = ROOT / "data" / "catalog.json"

# Wiki length bands -> [low, expected, high] minutes (engine-team mapping, uncalibrated).
BAND = {
    "very-short": [4, 8, 15],
    "short": [8, 15, 30],
    "medium": [15, 30, 60],
    "long": [30, 60, 120],
    "very-long": [60, 150, 300],
}

QUEST_BAND = {
    "quest:cooks-assistant": "very-short", "quest:sheep-shearer": "very-short", "quest:x-marks-the-spot": "very-short",
    "quest:pirates-treasure": "short", "quest:rune-mysteries": "short", "quest:romeo-and-juliet": "short",
    "quest:the-restless-ghost": "short", "quest:mudfoots-big-adventure": "very-short", "quest:prince-ali-rescue": "medium",
    "quest:misthalin-mystery": "short", "quest:imp-catcher": "short", "quest:ernest-the-chicken": "short",
    "quest:vampyre-slayer": "short", "quest:dorics-quest": "very-short", "quest:dorics-quest:iron": "short",
    "quest:black-knights-fortress": "short", "quest:shield-of-arrav": "medium", "quest:demon-slayer": "medium",
    "quest:below-ice-mountain": "short", "quest:the-knights-sword": "medium", "quest:the-knights-sword:iron": "medium",
    "quest:witchs-potion": "very-short", "quest:the-corsair-curse": "medium", "quest:goblin-diplomacy": "short",
    "quest:the-ides-of-milk": "short", "quest:learning-the-ropes": "short", "quest:waterfall-quest": "medium",
    "quest:druidic-ritual": "short", "quest:witchs-house": "short", "quest:fight-arena": "medium",
    "quest:tree-gnome-village": "medium", "quest:monks-friend": "short", "quest:plague-city": "medium",
    "quest:clock-tower": "short", "quest:biohazard": "medium", "quest:underground-pass": "long",
    "quest:regicide": "very-long", "quest:roving-elves": "medium", "quest:big-chompy-bird-hunting": "medium",
    "quest:sheep-herder": "short", "quest:mournings-end-part-i": "long", "quest:mournings-end-part-ii": "long",
    "quest:priest-in-peril": "short", "quest:making-history": "medium", "quest:song-of-the-elves": "very-long",
}

# Quests and stages with a mandatory fight: completion is not guaranteed on any single attempt (death and retry).
COMBAT = {
    "quest:vampyre-slayer": "Count Draynor", "quest:demon-slayer": "Delrith", "quest:witchs-house": "the experiment",
    "quest:fight-arena": "arena fights", "quest:tree-gnome-village": "Khazard warlord",
    "quest:the-knights-sword": "ice warriors/giants en route", "quest:the-knights-sword:iron": "ice warriors/giants en route",
    "quest:underground-pass": "Iban's lair", "quest:regicide": "Tyras guards", "quest:roving-elves": "moss giant guardian",
    "quest:mournings-end-part-ii": "shadow and light puzzles with hostile mobs", "quest:song-of-the-elves": "Fragment of Seren",
    "quest:the-corsair-curse": "Ithoi the Navigator",
    "ds1:melzar": "Melzar's Maze monsters (rat, ghost, skeleton, zombie, Melzar, lesser demon)",
    "ds1:elvarg": "Elvarg",
}

DS1 = "https://oldschool.runescape.wiki/w/Dragon_Slayer_I"

# Explicit entries: [low, expected, high] minutes, outcome, evidence note, optional failure.
EXPLICIT = {
    "ds1:start": ([2, 4, 8], "DETERMINISTIC", "Talk to the Guildmaster, then Oziach; 32 QP gate checked by the game."),
    "ds1:melzar": ([10, 20, 40], "PROBABILISTIC", "Maze key, colour keys and the lesser demon; death returns you outside with keys kept per stage."),
    "ds1:thalzar": ([8, 15, 30], "DETERMINISTIC", "Oracle riddle and the dwarven-mine door; four items consumed exactly once."),
    "opt:lozar-pay": ([5, 8, 15], "DETERMINISTIC", "Pay Wormbrain 10,000 coins in Port Sarim jail."),
    "opt:lozar-telegrab": ([5, 10, 20], "DETERMINISTIC", "Kill Wormbrain at range, Telekinetic Grab the piece; one law and one air rune per cast, recast if the grab misses the tick."),
    "ds1:buy-ship": ([3, 5, 10], "DETERMINISTIC", "Klarense, Port Sarim docks: the Lady Lumbridge for 2,000 coins; separate from repair."),
    "ds1:ship": ([2, 3, 7], "DETERMINISTIC", "Per hull patch (three in all): one plank and 30 steel nails, hammer kept; only remaining patches are charged."),
    "ds1:repair-again": ([2, 3, 7], "DETERMINISTIC", "Per hull patch: after the crash, without the Crandor wall shortcut, the hull must be patched again before Ned can sail."),
    "ds1:sail": ([3, 5, 10], "DETERMINISTIC", "Ned sails to Crandor with a repaired ship and the map; the ship crashes on arrival."),
    "ds1:open-wall": ([3, 6, 12], "DETERMINISTIC", "From Crandor, open the secret wall to Elvarg's lair; afterwards Karamja Volcano gives a return route."),
    "ds1:return-via-wall": ([4, 8, 15], "DETERMINISTIC", "Back to Crandor through Karamja Volcano and the opened wall."),
    "opt:plank-sawmill:f2p": ([2, 4, 8], "DETERMINISTIC", "On a free world the sawmill operator converts planks only after the DS1 ship is bought, once."),
    "ds1:captain": ([5, 10, 20], "DETERMINISTIC", "Combine the map and hire Ned in Draynor."),
    "ds1:elvarg": ([8, 15, 40], "PROBABILISTIC", "Fight on Crandor; dragonfire with the anti-dragon shield. Death keeps quest progress; food, potions and runes used are lost."),
    "ds1:finish": ([2, 4, 8], "DETERMINISTIC", "Return Elvarg's head to Oziach."),
    "opt:shield-duke": ([3, 6, 12], "DETERMINISTIC", "Duke Horacio, Lumbridge, after the quest is started."),
    "opt:shield-ge": ([2, 4, 10], "PROBABILISTIC", "Grand Exchange purchase; fill time and price depend on the market."),
    "opt:bowl-make": ([3, 6, 12], "DETERMINISTIC", "Pottery wheel; 8 Crafting."),
    "opt:bowl-ge": ([2, 4, 10], "PROBABILISTIC", "Grand Exchange purchase."),
    "opt:mindbomb-rising-sun": ([2, 4, 8], "DETERMINISTIC", "Rising Sun Inn, Falador."),
    "opt:mindbomb-ge": ([2, 4, 10], "PROBABILISTIC", "Grand Exchange purchase."),
    "opt:pot-gerrant": ([3, 5, 10], "DETERMINISTIC", "Gerrant's Fishy Business, Port Sarim."),
    "opt:pot-ge": ([2, 4, 10], "PROBABILISTIC", "Grand Exchange purchase."),
    "opt:silk-thessalia": ([3, 5, 10], "DETERMINISTIC", "Thessalia, Varrock (shop sell price)."),
    "opt:silk-alkharid:no-toll": ([3, 6, 12], "DETERMINISTIC", "Al Kharid silk trader, toll waived after Prince Ali Rescue."),
    "opt:silk-alkharid": ([3, 6, 12], "DETERMINISTIC", "Al Kharid silk trader plus 10-coin toll."),
    "opt:silk-steal": ([2, 5, 15], "PROBABILISTIC", "Ardougne silk stall, 20 Thieving; guards can catch the player."),
    "opt:silk-ge": ([2, 4, 10], "PROBABILISTIC", "Grand Exchange purchase."),
    "opt:hammer-store": ([2, 4, 8], "DETERMINISTIC", "General store hammer."),
    "opt:nails-smith": ([1, 1, 2], "DETERMINISTIC", "Anvil: one steel bar makes 15 steel nails at 34 Smithing (per batch unit)."),
    "opt:nails-sawmill": ([0.05, 0.1, 0.2], "DETERMINISTIC", "Varrock sawmill shop stock, per nail; stock and travel dominate time."),
    "opt:nails-ge": ([0.02, 0.05, 0.2], "PROBABILISTIC", "Grand Exchange purchase, per nail."),
    "opt:plank-sawmill": ([0.5, 1, 2], "DETERMINISTIC", "Sawmill operator, logs plus 100 coins per plank."),
    "opt:plank-graveyard": ([5, 10, 25], "PROBABILISTIC", "Wilderness plank spawns (risk: player killers); three planks per trip."),
    "opt:plank-members-spawn": ([4, 8, 15], "DETERMINISTIC", "Members plank spawns; three planks per trip."),
    "opt:plank-ge": ([0.2, 0.5, 1.5], "PROBABILISTIC", "Grand Exchange purchase, per plank."),
    "gather:logs": ([1, 2, 4], "DETERMINISTIC", "Cut regular trees; three logs per unit."),
    "gather:clay": ([0.5, 1, 2], "DETERMINISTIC", "Mine clay."),
    "make:soft-clay": ([0.2, 0.5, 1], "DETERMINISTIC", "Use clay with a water source or container."),
    "mine:iron": ([0.3, 0.6, 1.5], "DETERMINISTIC", "15 Mining; ore success per swing is random, so time varies."),
    "mine:coal": ([0.6, 1.2, 3], "DETERMINISTIC", "30 Mining; two coal per unit."),
    "smelt:steel": ([0.1, 0.2, 0.5], "DETERMINISTIC", "Furnace; 30 Smithing; one iron ore and two coal."),
    "market:563": ([0.05, 0.1, 0.5], "PROBABILISTIC", "Grand Exchange purchase."),
    "market:556": ([0.05, 0.1, 0.5], "PROBABILISTIC", "Grand Exchange purchase."),
    "market:1761": ([0.05, 0.1, 0.5], "PROBABILISTIC", "Grand Exchange purchase."),
    "market:2353": ([0.05, 0.1, 0.5], "PROBABILISTIC", "Grand Exchange purchase."),
    "cash:stronghold": ([30, 45, 90], "DETERMINISTIC", "Stronghold of Security floors 1-4 rewards, once per account."),
    "market:enhanced-seed": ([2, 5, 15], "PROBABILISTIC", "Grand Exchange purchase."),
    "market:inactive-bowfa": ([2, 5, 15], "PROBABILISTIC", "Grand Exchange purchase."),
    "bowfa:sing-self": ([2, 4, 8], "DETERMINISTIC", "Singing bowl; 70 Crafting and Smithing."),
    "bowfa:sing-elf": ([3, 6, 12], "DETERMINISTIC", "Ilfeen/elf singer service."),
    "attempt:regular-gauntlet": ([10, 15, 30], "PROBABILISTIC", "One Gauntlet run; seed drop is random (paired seeds belong to the simulator)."),
    "attempt:corrupted-gauntlet": ([7, 10, 20], "PROBABILISTIC", "One Corrupted Gauntlet run; seed drop is random."),
    "attempt:crystal-shards": ([15, 30, 60], "PROBABILISTIC", "Shard source yield varies per activity."),
}

FAILURE = {
    "PROBABILISTIC_COMBAT": {"mode": "DEATH_OR_RETREAT", "grantsOnFailure": False, "retry": True,
                             "note": "No grant on failure; consumables used are lost; observed quest progress is kept."},
    "MARKET": {"mode": "UNFILLED_OR_PRICE_MOVED", "grantsOnFailure": False, "retry": True,
               "note": "Offer may not fill at the observed quote; re-observe the price."},
    "CHANCE": {"mode": "NO_DROP_OR_CAUGHT", "grantsOnFailure": False, "retry": True,
               "note": "Outcome is random; only an observed receipt can award it."},
}

# VARIABLE_YIELD rates: minutes per quantity of the single target, [low, expected, high].
RATES = {
    "earn:varrock-coins": ("gp", 10000, [30, 45, 90], "Coin-spawn route; rate depends on competition."),
    "train:agility": ("xp:agility", 10000, [10, 25, 60], None), "train:construction": ("xp:construction", 10000, [3, 8, 20], None),
    "train:cooking": ("xp:cooking", 10000, [3, 8, 20], None), "train:crafting": ("xp:crafting", 10000, [4, 10, 25], None),
    "train:farming": ("xp:farming", 10000, [5, 15, 40], None), "train:herblore": ("xp:herblore", 10000, [3, 8, 25], None),
    "train:hunter": ("xp:hunter", 10000, [6, 15, 40], None), "train:magic": ("xp:magic", 10000, [6, 15, 40], None),
    "train:mining": ("xp:mining", 10000, [8, 20, 45], None), "train:smithing": ("xp:smithing", 10000, [4, 10, 30], None),
    "train:thieving": ("xp:thieving", 10000, [5, 12, 30], None), "train:woodcutting": ("xp:woodcutting", 10000, [8, 20, 45], None),
}


def seconds(minutes):
    out = [int(round(m * 60)) for m in minutes]
    if not (0 < out[0] <= out[1] <= out[2]):
        raise SystemExit("invalid range " + repr(minutes))
    return out


def entry(action):
    aid, kind = action["id"], action["kind"]
    evidence = [action["source"]]
    if aid in RATES:
        target, quantity, minutes, note = RATES[aid]
        row = {"outcome": "VARIABLE_YIELD", "rate": {"target": target, "quantity": quantity, "seconds": seconds(minutes)},
               "evidence": evidence, "note": note or "Generic training method; the player chooses an eligible method and the XP is observed."}
        return row
    if aid in EXPLICIT:
        minutes, outcome, note = EXPLICIT[aid]
    elif aid in QUEST_BAND:
        minutes, outcome, note = BAND[QUEST_BAND[aid]], "DETERMINISTIC", "OSRS Wiki quest length band: " + QUEST_BAND[aid] + "."
    else:
        raise SystemExit("no model for " + aid)
    if aid in COMBAT:
        outcome = "PROBABILISTIC"
        note = note + " Mandatory fight: " + COMBAT[aid] + "."
    if kind == "ATTEMPT" and outcome != "PROBABILISTIC":
        raise SystemExit("attempt must be probabilistic: " + aid)
    row = {"outcome": outcome, "seconds": seconds(minutes), "evidence": evidence, "note": note}
    if outcome == "PROBABILISTIC":
        if aid in COMBAT:
            row["failure"] = FAILURE["PROBABILISTIC_COMBAT"]
        elif action.get("priceKey") or aid.startswith("market:"):
            row["failure"] = FAILURE["MARKET"]
        else:
            row["failure"] = FAILURE["CHANCE"]
    return row


def main():
    raw = CATALOG.read_bytes()
    catalog = json.loads(raw)
    model = {
        "schema": "pathfinder.engine.action-model/1",
        "version": "pf-01d.1",
        "catalogSha256": hashlib.sha256(raw).hexdigest(),
        "basis": "ENGINE_TEAM_ESTIMATE",
        "calibrated": False,
        "units": "seconds of play [low, expected, high]; batch actions per unit; VARIABLE_YIELD per rate.quantity of rate.target",
        "actions": {a["id"]: entry(a) for a in catalog["actions"]},
    }
    unused = (set(EXPLICIT) | set(QUEST_BAND) | set(RATES)) - set(model["actions"])
    if unused:
        raise SystemExit("model rows without catalog action: " + ", ".join(sorted(unused)))
    json.dump(model, sys.stdout, indent=1, sort_keys=True, ensure_ascii=False)
    sys.stdout.write("\n")


if __name__ == "__main__":
    main()
