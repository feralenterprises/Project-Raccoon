#!/usr/bin/env python3
"""Check handback integrity and action invariants using the Python standard library."""
import argparse
from collections import Counter
from decimal import Decimal
import hashlib
import json
import math
from pathlib import Path
import re
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor

ROOT = Path(__file__).resolve().parents[1]
SKILLS = ("firemaking", "herblore", "construction", "thieving")


def require(condition, message):
    if not condition:
        raise ValueError(message)


def load(path):
    def pairs(entries):
        result = dict(entries)
        require(len(result) == len(entries), f"duplicate key in {path}")
        return result

    return json.loads(path.read_text(), object_pairs_hook=pairs)


def xp_threshold(level):
    require(type(level) is int and 1 <= level <= 99, "invalid level")
    return sum(math.floor(n + 300 * 2 ** (n / 7)) for n in range(1, level)) // 4 * 10


def load_catalog():
    packages = {skill: load(ROOT / "catalog" / f"{skill}.json") for skill in SKILLS}
    rows = [a for package in packages.values() for a in package["goals"][0]["actions"]]
    actions = {a["id"]: a for a in rows}
    require(len(actions) == len(rows), "duplicate action ID across packages")
    return packages, actions


def validate():
    packages, actions = load_catalog()
    resources = load(ROOT / "catalog" / "resources.json")
    sources = load(ROOT / "catalog" / "sources.json")["wikiSources"]
    for name, src in sources.items():
        rev = src["revision"]
        require(type(rev) is int and rev > 0, f"invalid revision for {name}")
        require(src["permalink"].endswith(f"oldid={rev}"), f"wrong revision link for {name}")
        require(re.fullmatch(r"[0-9a-f]{64}", src["wikitextSha256"]), f"missing content hash for {name}")
    for key, item in resources.items():
        require(item["source"] in sources and item["name"], f"unresolved resource {key}")

    for skill, package in packages.items():
        goal, = package["goals"]
        require(package["schema"] == "pathfinder.knowledge-intake/1", skill)
        require(package["distribution"] == "PRIVATE_REVIEW", skill)
        require(goal["id"] == f"goal:skill:{skill}", skill)
        require(goal["targetParameters"]["configurable"] == ["targetLevel", "targetXp"], skill)
    def positive(value):
        return type(value) is int and value > 0

    def registered(key, action_id):
        require(key in resources, f"{action_id}: unknown resource {key}")

    for key, a in actions.items():
        require(re.fullmatch(r"[a-z][a-z0-9:_-]*", key), key)
        require(a["sourceIds"] and set(a["sourceIds"]) <= sources.keys(), f"{key}: missing sources")
        require(a["source"] == sources[a["sourceIds"][0]]["permalink"], f"{key}: source mismatch")
        req = a["requires"]
        require(req["location"] and req["access"] in {"ANY", "MEMBERS"}, f"{key}: access")
        require(req["mode"] in {"ANY", "MAIN"}, f"{key}: mode")
        require(req["inventoryScope"] == "ACTION_ACCESSIBLE_UNNOTED", key)
        require(all(type(v) is int and 1 <= v <= 99 for v in req["skillLevel"].values()), key)
        for fact in req["facts"]:
            if isinstance(fact, dict):
                registered(fact["fact"], key)
                require(positive(fact["atLeast"]), key)
            else:
                registered(fact, key)
        for resource in [*req["tools"], *req["quests"], *req["diaries"]]:
            registered(resource, key)
        require(set(req["tools"]).isdisjoint(a["consumes"]), f"{key}: reusable tool charged")
        require(all(type(v) is int and v >= 0 for v in a["successXpTenths"].values()), key)
        for resource, n in a["consumes"].items():
            registered(resource, key)
            require(positive(n), f"{key}: nonpositive consumption")
        produced = a["produces"]
        kind = produced.get("kind")
        if kind == "EXCLUSIVE_ON_SUCCESS":
            require(len(produced["entries"]) >= 2, key)
            require(len({e["resource"] for e in produced["entries"]}) == len(produced["entries"]), key)
            for entry in produced["entries"]:
                registered(entry["resource"], key)
                require(positive(entry["quantity"]) and positive(entry["weight"]), key)
        elif kind == "MINIMUM_PLUS_THRESHOLD":
            registered(produced["resource"], key)
            require(positive(produced["minimum"]) and positive(produced["pointsPerExtra"]), key)
        elif kind == "UNMODELED_SEED_TABLE":
            for resource in produced["possibleResources"]:
                registered(resource, key)
        else:
            require(kind is None, f"{key}: unknown output kind")
            for resource, qty in produced.items():
                registered(resource, key)
                require(positive(qty), f"{key}: nonpositive output")
        for state in a.get("stateEffects", []):
            registered(state.get("set", state.get("clear")), key)
        for skill, model in a.get("xpFormulaTenths", {}).items():
            require(skill not in a["successXpTenths"], f"{key}: double XP award")
            require(positive(model["factorTenths"]) and model["basis"] == "CURRENT_LEVEL_AT_XP_EVENT", key)
        duration = a["duration"]
        if duration["model"] == "FIXED_TICKS":
            require(positive(duration["ticks"]) and duration["source"] in sources, key)
        elif duration["model"] == "BATCH_TICKS":
            require(positive(duration["first"]) and positive(duration["subsequent"]), key)
            require(duration["source"] in sources, key)
        else:
            require(duration["model"] == "UNKNOWN", key)
        acquisition = a["acquisitionAlternatives"]
        require(acquisition.keys() == set(a["consumes"]) | set(req["tools"]), f"{key}: acquisition coverage")
        for resource, alternatives in acquisition.items():
            expected = [other["id"] for other in actions.values()
                        if other["id"] != key and positive(other["produces"].get(resource))]
            require(alternatives["producerActionIds"] == expected, f"{key}: producer graph mismatch")
            possible = [other["id"] for other in actions.values() if other["id"] != key and
                        (resource in other["produces"].get("possibleResources", []) or
                         any(e["resource"] == resource for e in other["produces"].get("entries", [])))]
            require(alternatives["possibleLootActionIds"] == possible, f"{key}: possible loot graph mismatch")
            require(alternatives["externalSourceReviewRequired"] == (not (expected or possible)), key)
        if key.startswith("ge:"):
            quote = req["positiveCurrentQuote"]
            registered(quote, key)
            require(req["mode"] == "MAIN" and quote == f"price:{key[3:]}", key)
            require(a["outcome"] == "OBSERVED_MARKET_FILL", key)

    # Invariants under narrow examples. This checks data semantics, not game outcomes.
    normal = actions["fm:logs"]
    maple = actions["fm:maple"]
    require(normal["consumes"] == {"item:1511": 1} and normal["successXpTenths"]["Firemaking"] == 400, "normal log")
    require(maple["consumes"] == {"item:1517": 1} and maple["successXpTenths"]["Firemaking"] == 1350, "maple log")
    require(actions["con:sawmill:960"]["consumes"]["item:1511"] == 1, "shared normal-log identity")
    require("item:592" not in normal["produces"] and actions["fm:pick-up-ashes"]["produces"] == {"item:592": 1}, "delayed ground ashes")
    need = xp_threshold(15) - 1
    require(need == 24110 - 1 and xp_threshold(45) == 615120 and xp_threshold(99) == 130344310, "OSRS target table")
    require((need + 399) // 400 == 61 and (xp_threshold(15) - 39 + 399) // 400 == 61, "log rounding")
    require(actions["fm:wintertodt-feed-kindling"]["xpFormulaTenths"]["Firemaking"]["factorTenths"] * 50 == 1900, "Wintertodt formula")
    require(actions["farm:plant-ranarr"]["successXpTenths"]["Farming"] == 0, "planting XP at harvest")
    require(actions["herb:finish:139"]["consumes"] == {"item:99":1,"item:231":1}, "dose / unfinished separation")
    require(actions["con:crude-chair"]["successXpTenths"]["Construction"] == 570, "crude chair")
    require(actions["con:crude-chair"]["outcome"] == "VARIABLE_NAIL_DEBIT", "nail bending")
    require(actions["thieve:ardougne-knight"]["produces"] == {"item:22531":1}, "pouch does not mint coins")
    require(actions["thieve:open-pouch:knight"]["produces"] == {"gp":50}, "open-pouch coin output")
    require(sum(x["weight"] for x in actions["thieve:fruit"]["produces"]["entries"]) == 100, "normalised fruit loot weights")
    require(sum(x["weight"] for x in actions["thieve:farmer"]["produces"]["entries"]) == 128, "normalised farmer loot weights")
    print("Validated", len(actions), "records,", len(resources), "resources and", len(sources), "pinned Wiki sources.")
    for skill, package in packages.items():
        print(skill, len(package["goals"][0]["actions"]))
    print("Outcome types", dict(sorted(Counter(a["outcome"] for a in actions.values()).items())))
    return sources


def verify_source_bytes(sources):
    by_revision = {s["revision"]: s["wikitextSha256"] for s in sources.values()}
    revisions = list(by_revision)

    def batch(ids):
        args = {"action":"query","format":"json","formatversion":2,"prop":"revisions",
                "revids":"|".join(map(str, ids)), "rvprop":"ids|content","rvslots":"main"}
        url = "https://oldschool.runescape.wiki/api.php?" + urllib.parse.urlencode(args)
        request = urllib.request.Request(url, headers={"User-Agent":"PathfinderKnowledgeResearch/1.0"})
        with urllib.request.urlopen(request, timeout=40) as response:
            pages = json.load(response)["query"]["pages"]
        found = {}
        for page in pages:
            for revision in page["revisions"]:
                key = revision["revid"]
                raw = revision["slots"]["main"]["content"].encode()
                require(hashlib.sha256(raw).hexdigest() == by_revision[key], f"source digest changed at {key}")
                found[key] = raw.decode()
        require(found.keys() == set(ids), f"missing source revisions {set(ids) - found.keys()}")
        return found

    with ThreadPoolExecutor(max_workers=4) as pool:
        pages = {}
        for result in pool.map(batch, [revisions[i:i+10] for i in range(0,len(revisions),10)]):
            pages.update(result)
    print("Re-fetched and verified", len(revisions), "unique pinned Wiki revisions.")
    sources_by_name = {name: pages[src["revision"]] for name, src in sources.items()}
    compare_fixed_awards(sources_by_name)


def compare_fixed_awards(wiki):
    _, actions = load_catalog()

    def wiki_field(source, key):
        match = re.search(r"^\|" + key + r"\s*=\s*([^\n]+)", wiki[source], re.M)
        require(match, f"{source}: missing {key}")
        return match[1].strip()

    burns = {a["sourceIds"][1]: a for a in actions.values()
             if a["id"] in ("fm:logs", "fm:maple") or a["id"].startswith("fm:burn:")}
    table = wiki["Firemaking"].split("!Experience", 1)[1].split("|}", 1)[0]
    log_rows = re.findall(r"\|-\s*\n\|(\d+)\s*\n\|\{\{plinkt\|([^|]+)\|[^\n]+\n\|([\d.]+)", table)
    for level, source, amount in log_rows:
        action = burns.pop(source)
        require(action["requires"]["skillLevel"]["Firemaking"] == int(level), source)
        require(action["successXpTenths"]["Firemaking"] == Decimal(amount) * 10, source)
    require(not burns, f"log rows missing from the pinned table: {list(burns)}")

    furniture = {"con:crude-chair", "con:oak-chair", "con:oak-larder", "con:oak-dining-table",
                 "con:teak-dining-bench", "con:mahogany-table", "con:teak-garden-bench",
                 "con:oak-dungeon-door", "con:gnome-bench"}
    compared = 0
    for action in actions.values():
        action_id = action["id"]
        if action_id in furniture:
            skill = "Construction"
        elif action_id.startswith(("herb:finish:", "herb:unf:")):
            skill = "Herblore"
        else:
            continue
        source = action["sourceIds"][0]
        require(action["requires"]["skillLevel"][skill] == int(wiki_field(source, "skill1lvl")), source)
        require(action["successXpTenths"][skill] == Decimal(wiki_field(source, "skill1exp")) * 10, source)
        compared += 1
    print(f"Compared {len(log_rows)} base burns and {compared} recipes directly against pinned source fields.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--verify-source-bytes", action="store_true")
    options = parser.parse_args()
    checked_sources = validate()
    if options.verify_source_bytes:
        verify_source_bytes(checked_sources)
