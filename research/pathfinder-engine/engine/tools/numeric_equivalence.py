"""PF-E04-PREP: byte-for-byte equivalence of two numeric entry points on an engine-authored synthetic corpus.

Usage: python3 numeric_equivalence.py --java JAVA --left JAR[:COMMAND] --right JAR[:COMMAND] [--corpus-out FILE]
Each request goes to both entry points in fresh JVMs; stdout bytes and exit codes must be identical. The corpus is
deterministic and synthetic (no account data): exact/partial/stale/cross-kind evidence, both goal kinds, gated and
mixed stock, cap and near-cap starts, historical captures and overlap, noted and missing tools, and malformed shapes.
"""
import argparse
import copy
import hashlib
import json
import subprocess
import sys

ITEMS = ("item:1511", "item:1521", "item:1519", "item:1517")
TOOL = "item:590"
CAP = 200_000_000


def cell(status, value=None):
    return {"status": status, **({} if value is None else {"value": value})}


def box(scope, coverage, items, revision=None):
    b = {"scope": scope, "coverage": coverage, "items": items}
    if revision is not None:
        b["capturedRevision"] = revision
    return b


def stock(q, tool=1, noted=()):
    out = {i: {"unnoted": n} for i, n in zip(ITEMS, q) if n}
    for i, n in zip(ITEMS, noted):
        if n:
            out.setdefault(i, {})["noted"] = n
    if tool:
        out[TOOL] = {"unnoted": tool}
    return out


def request(rid, goal, skill, containers):
    return {"schema": "pathfinder.numeric/1", "type": "NUMERIC_PLAN_REQUEST", "requestId": rid, "xpPrecision": "UNKNOWN",
            "goal": dict(goal, skill="firemaking"),
            "account": {"schema": "pathfinder.engine.account/2", "authority": "synthetic", "account": "pf-e04-corpus",
                        "epoch": 1, "revision": 7, "skills": {"firemaking": skill}, "containers": containers}}


def corpus():
    current = lambda q, tool=1, noted=(): {"inventory": box("CURRENT", "COMPLETE", stock(q, tool, noted)),
                                           "bank": box("CURRENT", "COMPLETE", {})}
    n = 0

    def rid():
        nonlocal n
        n += 1
        return f"e04-{n:04d}"

    starts = [0, 83, 2411, 13362, 61512, 101333, 13_034_431, CAP - 100, CAP]
    stocks = [(0, 0, 0, 0), (1, 0, 0, 0), (70, 5, 0, 0), (0, 0, 4, 2), (3, 3, 3, 3), (0, 0, 0, 2_147_483_647)]
    goals = [{"xpClientAtLeast": 2411}, {"xpClientAtLeast": 101333}, {"xpClientAtLeast": CAP}, {"baseLevel": 15},
             {"baseLevel": 45}, {"baseLevel": 99}]
    for s in starts:
        for q in stocks:
            for g in goals[::2] if q[3] < 1000 else goals[:2]:
                yield request(rid(), g, {"xpObserved": cell("VERIFIED", s)}, current(q))
    for g in goals:
        yield request(rid(), g, {"xpObserved": cell("VERIFIED", 2411)}, current((1, 0, 0, 0)))  # cross-kind for level goals
        yield request(rid(), g, {"level": cell("VERIFIED", 15)}, current((1, 0, 0, 0)))
        yield request(rid(), g, {"xpObserved": cell("PARTIAL", 2411)}, current((1, 0, 0, 0)))
        yield request(rid(), g, {"xpObserved": cell("STALE", 2411), "level": cell("STALE", 15)}, current((1, 0, 0, 0)))
        yield request(rid(), g, {}, current((1, 0, 0, 0)))
        yield request(rid(), g, {"xpObserved": cell("VERIFIED", 0), "level": cell("VERIFIED", 15)}, current((0, 0, 0, 0)))
        yield request(rid(), g, {"xpObserved": cell("VERIFIED", 13362), "level": cell("VERIFIED", 29),
                                 "boostedLevel": cell("VERIFIED", 99)}, current((0, 1, 0, 0)))
    ev = {"xpObserved": cell("VERIFIED", 0), "level": cell("VERIFIED", 1)}
    hist = {"inventory": box("CURRENT", "COMPLETE", stock((1, 0, 0, 0))), "bank": box("HISTORICAL", "COMPLETE", stock((2, 0, 0, 0), 0), 3)}
    shapes = [
        hist,
        {"inventory": box("CURRENT", "COMPLETE", stock((1, 0, 0, 0)))},
        {"inventory": box("CURRENT", "PARTIAL", stock((1, 0, 0, 0), 0))},
        {"inventory": box("CURRENT", "COMPLETE", stock((1, 0, 0, 0), 0)), "bank": box("CURRENT", "COMPLETE", {})},
        {"inventory": box("CURRENT", "COMPLETE", stock((1, 0, 0, 0), 0, (0, 0, 0, 0)) | {TOOL: {"noted": 1}}), "bank": box("CURRENT", "COMPLETE", {})},
        {"inventory": box("CURRENT", "COMPLETE", stock((1, 0, 0, 0), 0)), "bank": box("HISTORICAL", "COMPLETE", stock((), 1), 7)},
        {"inventory": box("CURRENT", "COMPLETE", stock((1, 2, 0, 0), 1, (5, 0, 0, 0))), "bank": box("HISTORICAL", "PARTIAL", stock((3, 0, 1, 0), 0), 0)},
        {},
    ]
    for c in shapes:
        for g in ({"xpClientAtLeast": 80}, {"xpClientAtLeast": 400}, {"baseLevel": 2}):
            yield request(rid(), g, ev, c)
    base = request("e04-malformed", {"xpClientAtLeast": 80}, ev, hist)
    mutations = [
        (("account", "skills", "firemaking", "xpObserved", "extra"), 1),
        (("account", "skills", "firemaking", "boostedLevel"), {"status": "VERIFIED", "value": 99, "x": 1}),
        (("account", "containers", "worn"), box("CURRENT", "COMPLETE", {})),
        (("account", "containers", "bank", "capturedRevision"), 8),
        (("account", "containers", "bank", "capturedRevision"), -1),
        (("account", "containers", "bank", "capturedRevision"), "3"),
        (("account", "containers", "bank", "capturedRevision"), 1.5),
        (("account", "containers", "inventory", "capturedRevision"), 3),
        (("account", "containers", "bank", "items", ITEMS[0]), {"unnoted": -1}),
        (("account", "scene"), "x"),
        (("goal", "baseLevel"), 100),
        (("goal", "xpClientAtLeast"), CAP + 1),
        (("goal", "skill"), "woodcutting"),
        (("xpPrecision",), "EXACT_TENTHS"),
        (("schema",), "pathfinder.interface/1"),
        (("type",), "PLAN_REQUEST"),
        (("account", "schema"), "pathfinder.engine.account/1"),
        (("account", "skills", "firemaking", "xpObserved", "value"), CAP + 1),
        (("account", "skills", "firemaking", "level", "value"), 100),
    ]
    for path, value in mutations:
        m = copy.deepcopy(base)
        m["requestId"] = rid()
        d = m
        for k in path[:-1]:
            d = d[k]
        d[path[-1]] = value
        yield m
    for raw in ("", "{", "[]", "null", '{"schema":"pathfinder.numeric/1"}', "é"):
        yield raw


def run(java, target, body):
    jar, _, command = target.partition(":")
    proc = subprocess.run([java, "-jar", jar, *([command] if command else [])], input=body, capture_output=True, timeout=60)
    return proc.returncode, proc.stdout


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--java", required=True)
    p.add_argument("--left", required=True)
    p.add_argument("--right", required=True)
    p.add_argument("--corpus-out")
    a = p.parse_args()
    cases, differ, digest = 0, [], hashlib.sha256()
    lines = []
    for item in corpus():
        body = (item if isinstance(item, str) else json.dumps(item, sort_keys=True)).encode()
        lines.append(body)
        left, right = run(a.java, a.left, body), run(a.java, a.right, body)
        cases += 1
        digest.update(left[1])
        if left != right:
            differ.append((body[:120], left, right))
    if a.corpus_out:
        with open(a.corpus_out, "wb") as f:
            f.write(b"\n".join(lines) + b"\n")
    print(f"{cases} requests, {cases - len(differ)} byte-identical, {len(differ)} differ; left output sha256 {digest.hexdigest()}")
    for body, left, right in differ[:5]:
        print("DIFFER", body, left, right)
    sys.exit(1 if differ else 0)


if __name__ == "__main__":
    main()
