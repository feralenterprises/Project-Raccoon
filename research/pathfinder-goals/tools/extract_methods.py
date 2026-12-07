#!/usr/bin/env python3
"""Extract skill training methods, banked-XP recipes and boost ceilings from pinned upstream open-source code.

Sources (all BSD 2-Clause; attribution is written into the output):
  * RuneLite skill calculator actions (runelite-client .../plugins/skillcalculator/skills/*Action.java)
  * RuneLite item identifiers (runelite-api .../api/gameval/ItemID.java)
  * Banked Experience plugin (TheStonedTurtle): ExperienceItem, Activity, Secondaries
  * Quest Helper Boosts (highest boost per skill)

Reads source as text only. Entries that cannot be parsed are counted and listed, never guessed.

Usage: extract_methods.py <runelite> <runelite-commit> <banked-experience> <be-commit> <quest-helper> <qh-commit> <out.json>
"""
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(__file__))
from extract_quest_helper import strip_comments, match_paren, split_args  # noqa: E402


def enum_entries(src, enum_name):
    m = re.search(r"enum\s+" + enum_name + r"\b[^{]*\{", src)
    body = src[m.end():]
    out = []
    for em in re.finditer(r"^\s*([A-Z][A-Z0-9_]*)\s*\(", body, re.M):
        start = em.end() - 1
        end = match_paren(body, start)
        if end < 0:
            continue
        out.append((em.group(1), split_args(body[start + 1:end]), src.count("\n", 0, m.end() + start) + 1))
        if body[end + 1:].lstrip().startswith(";"):
            break
    return out


def num(s):
    s = s.strip().rstrip("fFdD")
    try:
        return float(s)
    except ValueError:
        return None


def main():
    rl, rl_commit, be, be_commit, qh, qh_commit, out = sys.argv[1:8]
    ids = {}
    item_src = open(os.path.join(rl, "runelite-api/src/main/java/net/runelite/api/gameval/ItemID.java"), encoding="utf-8").read()
    for m in re.finditer(r"public static final int (\w+)\s*=\s*(\d+);", item_src):
        ids.setdefault(m.group(1), int(m.group(2)))

    def item_id(expr):
        m = re.match(r"\s*ItemID\.(\w+)\s*$", expr)
        return ids.get(m.group(1)) if m else None

    skipped = []
    # RuneLite skill calculator actions: training methods for every skill.
    calc_dir = os.path.join(rl, "runelite-client/src/main/java/net/runelite/client/plugins/skillcalculator/skills")
    methods = []
    for f in sorted(os.listdir(calc_dir)):
        if not f.endswith("Action.java") or f in ("SkillAction.java", "ItemSkillAction.java", "NamedSkillAction.java"):
            continue
        skill = f[:-len("Action.java")].upper()
        src = strip_comments(open(os.path.join(calc_dir, f), encoding="utf-8").read())
        rel = "runelite-client/src/main/java/net/runelite/client/plugins/skillcalculator/skills/" + f
        for const, args, line in enum_entries(src, f[:-5]):
            name, item, nums = None, None, []
            for a in args:
                if a.startswith('"') and name is None:
                    name = a.strip('"')
                elif a.startswith("ItemID.") and item is None:
                    item = a
                elif num(a) is not None:
                    nums.append(num(a))
            if len(nums) < 2:
                skipped.append(rel + ":" + str(line)); continue
            if name is None:
                name = const.replace("_", " ").capitalize()
            methods.append({"skill": skill, "id": skill.lower() + ":" + const.lower(), "name": name,
                            "level": int(nums[0]), "xp": nums[1], "itemId": item_id(item) if item else None,
                            "source": {"file": rel, "line": line}})

    # Banked Experience: bank items -> XP.
    be_dir = os.path.join(be, "src/main/java/thestonedturtle/bankedexperience/data")
    be_rel = "src/main/java/thestonedturtle/bankedexperience/data/"
    exp_items = {}
    src = strip_comments(open(os.path.join(be_dir, "ExperienceItem.java"), encoding="utf-8").read())
    for const, args, line in enum_entries(src, "ExperienceItem"):
        skill = next((re.match(r"Skill\.(\w+)", a).group(1) for a in args if re.match(r"Skill\.\w+$", a)), None)
        item_ids = [item_id(a) for a in args if a.startswith("ItemID.")]
        by_dose = "true" in args
        if not skill or not item_ids or None in item_ids:
            skipped.append(be_rel + "ExperienceItem.java:" + str(line)); continue
        exp_items[const] = {"skill": skill, "itemIds": item_ids, "byDose": by_dose}
    secondaries = {}
    src = strip_comments(open(os.path.join(be_dir, "Secondaries.java"), encoding="utf-8").read())
    for const, args, line in enum_entries(src, "Secondaries"):
        stacks = []
        for a in args:
            m = re.match(r"new\s+ItemStack\s*\(\s*(ItemID\.\w+)\s*,\s*([\d.]+)\s*\)", a)
            if m and item_id(m.group(1)) is not None:
                stacks.append({"itemId": item_id(m.group(1)), "quantity": float(m.group(2))})
        secondaries[const] = {"items": stacks, "custom": not stacks}
    recipes = []
    src = strip_comments(open(os.path.join(be_dir, "Activity.java"), encoding="utf-8").read())
    for const, args, line in enum_entries(src, "Activity"):
        strs = [a for a in args if a.startswith('"')]
        nums = [num(a) for a in args if num(a) is not None]
        exp = next((a.split(".")[1] for a in args if a.startswith("ExperienceItem.")), None)
        linked = [a.split(".")[1] for a in args if a.startswith("ExperienceItem.")][1:2]
        sec = next((a.split(".")[1] for a in args if a.startswith("Secondaries.")), None)
        outp = next((a for a in args if a.startswith("new ItemStack")), None)
        if not strs or len(nums) < 2 or exp not in exp_items:
            skipped.append(be_rel + "Activity.java:" + str(line)); continue
        output = None
        if outp:
            m = re.match(r"new\s+ItemStack\s*\(\s*(ItemID\.\w+)\s*,\s*([\d.]+)\s*\)", outp)
            if m:
                output = {"itemId": item_id(m.group(1)), "quantity": float(m.group(2))}
        ei = exp_items[exp]
        recipes.append({"id": "banked:" + const.lower(), "name": strs[0].strip('"'), "skill": ei["skill"],
                        "level": int(nums[0]), "xp": nums[1], "rng": "true" in args,
                        "inputItemIds": ei["itemIds"], "byDose": ei["byDose"], "inputGroup": exp,
                        "secondaries": secondaries.get(sec, {"items": [], "custom": False})["items"] if sec else [],
                        "secondariesCustom": bool(sec and secondaries.get(sec, {}).get("custom")),
                        "output": output, "linkedInputGroup": linked[0] if linked else None,
                        "source": {"file": be_rel + "Activity.java", "line": line}})

    # Quest Helper boost ceilings.
    bsrc = strip_comments(open(os.path.join(qh, "src/main/java/com/questhelper/requirements/player/Boosts.java"), encoding="utf-8").read())
    boosts = {}
    for const, args, line in enum_entries(bsrc, "Boosts"):
        if len(args) >= 2 and num(args[1]) is not None:
            boosts[const] = int(num(args[1]))
    doc = {
        "schema": "pathfinder.goals.methods/1",
        "upstream": [
            {"name": "RuneLite", "repository": "https://github.com/runelite/runelite", "commit": rl_commit,
             "license": "BSD-2-Clause", "copyright": "Copyright (c) Adam <Adam@sigterm.info> and RuneLite contributors",
             "used": "skill calculator actions (method level and XP per action), item identifiers, experience table"},
            {"name": "Banked Experience", "repository": "https://github.com/TheStonedTurtle/banked-experience",
             "commit": be_commit, "license": "BSD-2-Clause", "copyright": "Copyright (c) 2019, TheStonedTurtle",
             "used": "bank item to XP recipes, secondaries and outputs"},
            {"name": "Quest Helper", "repository": "https://github.com/Zoinkwiz/quest-helper", "commit": qh_commit,
             "license": "BSD-2-Clause", "copyright": "Copyright (c) 2020, Zoinkwiz",
             "used": "highest listed boost per skill (Boosts.java); Thieving and spicy stew special cases are noted, not modeled"},
        ],
        "methods": methods,
        "bankedRecipes": recipes,
        "boosts": boosts,
        "notes": {
            "boosts": "Upstream lists one highest boost per skill. Upstream also lowers Thieving below 65 (1 below 45, 2 below 65) and allows spicy stew up to 5; both are applied by the planner exactly as upstream codes them.",
            "methods": "XP per action and level as declared by the RuneLite calculator. Rates per hour are not provided by this source.",
        },
        "skipped": skipped,
    }
    with open(out, "w", encoding="utf-8") as f:
        json.dump(doc, f, indent=1, ensure_ascii=False)
        f.write("\n")
    per = {}
    for m in methods:
        per[m["skill"]] = per.get(m["skill"], 0) + 1
    print(json.dumps({"methods": len(methods), "perSkill": per, "bankedRecipes": len(recipes),
                      "recipeSkills": sorted({r["skill"] for r in recipes}), "boosts": len(boosts),
                      "itemIds": len(ids), "skipped": len(skipped)}, indent=1))


if __name__ == "__main__":
    main()
