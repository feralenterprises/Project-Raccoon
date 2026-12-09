#!/usr/bin/env python3
"""Resolve item names the goal-network knowledge states without ids, using RuneLite's gameval ItemID display names.

Reads RuneLite's runelite-api gameval/ItemID.java as text (each constant carries its in-game display name in its
javadoc). For every item name in the bundled quest-helper graph that has no item id, an exact, case-insensitive display
name match yields every id with that name (unnoted, noted and placeholder variants alike: any of them counts as owning
the item). Names with no exact match are left unresolved; nothing is guessed.

Usage: resolve_item_names.py <graph.json> <runelite checkout ItemID.java> <runelite commit> <output.json>
Upstream: https://github.com/runelite/runelite (BSD 2-Clause).
"""
import json, re, sys


def names_without_ids(graph):
    out = set()
    nodes = graph["nodes"] if isinstance(graph, dict) else graph

    def walk(it):
        if not isinstance(it, dict):
            return
        if it.get("kind") == "item" and not it.get("itemIds") and it.get("name"):
            out.add(it["name"].strip())
        for o in it.get("of") or []:
            walk(o)

    for n in nodes:
        for key in ("items", "recommended", "requires"):
            for it in n.get(key) or []:
                walk(it)
    return out


def display_names(src):
    table = {}
    for name, ident in re.findall(r"/\*\*\s*\n\s*\*\s*([^\n*][^\n]*?)\s*\n\s*\*/\s*\n\s*public static final int [A-Z0-9_]+ = (\d+);", src):
        table.setdefault(name.strip().lower(), set()).add(int(ident))
    return table


def main():
    graph = json.load(open(sys.argv[1], encoding="utf-8"))
    table = display_names(open(sys.argv[2], encoding="utf-8").read())
    resolved = {}
    for name in sorted(names_without_ids(graph)):
        ids = table.get(name.lower())
        if ids:
            resolved[name.lower()] = sorted(ids)
    json.dump({
        "schema": "pathfinder.goals.item-names/1",
        "upstream": {"repository": "https://github.com/runelite/runelite", "commit": sys.argv[3],
                     "file": "runelite-api/src/main/java/net/runelite/api/gameval/ItemID.java", "license": "BSD-2-Clause"},
        "method": "Exact, case-insensitive match of item names stated without ids against gameval display names.",
        "items": resolved,
    }, open(sys.argv[4], "w", encoding="utf-8"), indent=1, sort_keys=False)
    print(f"{len(resolved)} names resolved of {len(names_without_ids(graph))} without ids; {len(table)} display names")


if __name__ == "__main__":
    main()
