#!/usr/bin/env python3
"""Extract best-case skill training rates from Wise Old Man's efficiency configs (EHP: efficient hours played).

Reads the TypeScript configs as text (never runs them). Each skill's methods are (startExp, xp per hour, description)
from Wise Old Man's efficient-player model: best-case rates that assume optimal methods and supplies, so Pathfinder
labels every figure derived from them as a best-case estimate. Skills whose rates are modelled on bonus XP from other
activities or on late unlocks (Attack, Strength, Defence, Hitpoints, Ranged, Magic, Slayer) are excluded: a rate for
them in isolation would mislead. Bonus XP is ignored.

Usage: extract_training_rates.py <wise-old-man checkout> <commit> <output.json>
Upstream: https://github.com/wise-old-man/wise-old-man (MIT, Copyright (c) 2020 Ruben Amendoeira).
"""
import json, os, re, sys

EXCLUDED = {"ATTACK", "STRENGTH", "DEFENCE", "HITPOINTS", "RANGED", "MAGIC", "SLAYER"}
PROFILES = {"main": "main.ehp.ts", "ironman": "ironman.ehp.ts"}


def parse(path):
    src = open(path, encoding="utf-8").read()
    out = {}
    for block in re.split(r"\n  \{\n    skill: Skill\.", src)[1:]:
        skill = block.split(",")[0].strip()
        name = "RUNECRAFT" if skill == "RUNECRAFTING" else skill
        if name in EXCLUDED:
            continue
        methods_src = block.split("bonuses:")[0]
        rows = []
        for start, rate, desc in re.findall(r"startExp: ([\d_]+),\s*rate: ([\d_]+),\s*description: (?:'((?:[^'\\]|\\.)*)'|\"((?:[^\"\\]|\\.)*)\")".replace(
                r"(?:'((?:[^'\\]|\\.)*)'|\"((?:[^\"\\]|\\.)*)\")", r"['\"](.*?)['\"]"), methods_src):
            rows.append([int(start.replace("_", "")), int(rate.replace("_", "")), desc])
        if rows and all(r[1] > 0 for r in rows):
            out[name] = sorted(rows)
    return out


def main():
    root, commit, out = sys.argv[1], sys.argv[2], sys.argv[3]
    base = os.path.join(root, "server/src/api/modules/efficiency/configs/ehp")
    profiles = {p: parse(os.path.join(base, f)) for p, f in PROFILES.items()}
    licence = open(os.path.join(root, "LICENSE"), encoding="utf-8").read().strip()
    json.dump({
        "schema": "pathfinder.goals.training-rates/1",
        "upstream": {"repository": "https://github.com/wise-old-man/wise-old-man", "commit": commit,
                     "files": [f"server/src/api/modules/efficiency/configs/ehp/{f}" for f in PROFILES.values()],
                     "license": "MIT", "notice": licence},
        "meaning": "Best-case XP per hour from Wise Old Man's efficient-player model (optimal methods and supplies). "
                   "Estimates only; never a gate or a completion input.",
        "excluded": sorted(EXCLUDED),
        "profiles": profiles,
    }, open(out, "w", encoding="utf-8"), indent=1)
    print({p: len(v) for p, v in profiles.items()})


if __name__ == "__main__":
    main()
