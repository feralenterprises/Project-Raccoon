"""Independent edge probes for PF-L07, outside the frozen exhaustive grid."""
import argparse
from copy import deepcopy
import json
from pathlib import Path
import time

from adapter import ITEMS, TOOL, cell, container, items, request
from reference import CAP, GATES, enumerate_projection
from score import call, decode, replay


def requires(observed, reach=None, maximum=None, tool=None):
    def check(answer):
        projection = answer.get("projection", {})
        return (answer.get("observed", {}).get("status") in observed
                and (reach is None or answer.get("reachability") == reach)
                and (maximum is None or projection.get("confirmed", {}).get("maximumReachableXpTenths") == maximum * 10)
                and (tool is None or answer.get("prerequisites", [{}])[0].get("status") == tool))
    return check


def malformed(answer):
    return answer.get("type") == "ERROR" and answer.get("code") == "MALFORMED"


def conflict(answer):
    return (answer.get("type") == "ERROR"
            or answer.get("reachability") == "CONFLICT" and "confirmed" not in answer["projection"])


def nested(message, path, value):
    copy = deepcopy(message)
    dest = copy
    for key in path[:-1]:
        dest = dest[key]
    dest[path[-1]] = value
    return copy


def directed():
    uncertain = {"UNKNOWN", "INDETERMINATE", "NEEDS_EVIDENCE"}
    verified = lambda n: cell("VERIFIED", n)
    yield request("level-cross-kind", 15, xp=verified(2411), level_goal=True), requires(uncertain, "CONFIRMED_REACHABLE", 2411)
    yield request("level-cap-cross-kind", 99, xp=verified(CAP), level_goal=True), requires(uncertain, "CONFIRMED_REACHABLE", CAP)
    yield request("xp-cross-kind", 2411, level=verified(15)), requires(uncertain, "CONFIRMED_REACHABLE", 2411)
    yield request("partial-xp-meets-goal", 40, xp=cell("PARTIAL", 40)), requires(uncertain, "CONFIRMED_REACHABLE", 40)
    yield request("verify-level-below", 15, level=verified(14), level_goal=True), requires({"NOT_COMPLETE"}, "KNOWN_SHORTAGE")
    yield request("verify-level-complete", 15, level=verified(15), level_goal=True, tool=0), requires({"COMPLETE"}, "OBSERVED_COMPLETE")
    yield request("partial-xp-planning", 81, xp=cell("PARTIAL", 40), stock=(1, 0, 0, 0)), requires(uncertain, "KNOWN_SHORTAGE", 80)
    yield request("stale-xp", 40, xp=cell("STALE", 80)), lambda a: (
        requires(uncertain, "UNKNOWN_PROGRESS")(a) and "baselineXp" not in a["projection"])
    yield request("stale-level", 15, level=cell("STALE", 30), level_goal=True), lambda a: (
        requires(uncertain, "UNKNOWN_PROGRESS")(a) and "baselineXp" not in a["projection"])
    yield request("contradictory", 15, xp=verified(0), level=verified(15), level_goal=True), conflict
    yield request("negative-xp", 40, xp=verified(-1)), conflict
    yield request("xp-over-cap", 40, xp=verified(CAP + 1)), conflict
    yield request("level-out-of-range", 40, level=verified(100)), conflict
    yield request("threshold-level-range", 30, xp=verified(13362), level=verified(29),
                  level_goal=True, stock=(1, 0, 0, 0)), requires({"NOT_COMPLETE"}, "CONFIRMED_REACHABLE", 13402)

    current = container(items((1, 0, 0, 0), 1, (2, 0, 0, 0)))
    historical = container(items((2, 0, 0, 0)), revision=3)
    overlap = request("historical-overlap", 80, xp=verified(0),
                      containers={"inventory": current, "bank": historical})
    yield overlap, lambda a: (
        requires({"NOT_COMPLETE"}, "CONDITIONAL_REACHABLE", 40, "AVAILABLE")(a)
        and a["projection"]["conditional"]["maximumReachableXpTenths"] == 800
        and a["projection"]["conditional"]["overlapNotSummed"] == [ITEMS[0]]
        and a["stock"]["notedOwned"][ITEMS[0]] == 2)
    yield request("unknown-bank", 80, xp=verified(0), containers={"inventory": current}), requires(
        {"NOT_COMPLETE"}, "UNKNOWN_COVERAGE", 40, "AVAILABLE")
    yield request("unknown-tool", 40, xp=verified(0),
                  containers={"inventory": container(items((1, 0, 0, 0)), complete=False)}), requires(
        {"NOT_COMPLETE"}, "UNKNOWN_COVERAGE", 40, "UNKNOWN")
    yield request("missing-tool", 40, xp=verified(0), stock=(1, 0, 0, 0), tool=0), requires(
        {"NOT_COMPLETE"}, "PREREQUISITE_MISSING", 40, "MISSING")
    yield request("noted-tool", 40, xp=verified(0), containers={
        "inventory": container({**items((1, 0, 0, 0)), TOOL: {"noted": 1}}), "bank": container({})}), requires(
        {"NOT_COMPLETE"}, "PREREQUISITE_MISSING", 40, "NOTED_ONLY")
    yield request("historical-tool", 40, xp=verified(0), containers={
        "inventory": container(items((1, 0, 0, 0))), "bank": container(items(tool=1), revision=3)}), requires(
        {"NOT_COMPLETE"}, "CONDITIONAL_REACHABLE", 40, "HISTORICAL_ONLY")

    skill = ("account", "skills", "firemaking")
    bank = ("account", "containers", "bank")
    for label, path, value in [
        ("xp-extra-field", (*skill, "xpObserved", "extra"), 1),
        ("level-extra-field", (*skill, "level", "extra"), True),
        ("boost-extra-field", (*skill, "boostedLevel"), {"status": "VERIFIED", "value": 99, "extra": 1}),
        ("unknown-root-field", ("scene",), "field"),
        ("unknown-container-field", (*bank, "weight"), 1),
        ("unknown-container", ("account", "containers", "unadmitted"), container(items((5, 0, 0, 0)))),
        ("history-negative-revision", (*bank, "capturedRevision"), -1),
        ("history-future-revision", (*bank, "capturedRevision"), 8),
        ("history-string-revision", (*bank, "capturedRevision"), "3"),
        ("history-fractional-revision", (*bank, "capturedRevision"), 1.5),
        ("current-capture-metadata", ("account", "containers", "inventory", "capturedRevision"), 3),
        ("unknown-item-field", (*bank, "items", ITEMS[0]), {"unnoted": 1, "extra": 1}),
        ("negative-stock", (*bank, "items", ITEMS[0]), {"unnoted": -1}),
    ]:
        valid = deepcopy(overlap)
        valid["requestId"] = label
        valid["account"]["skills"]["firemaking"]["level"] = verified(1)
        yield nested(valid, path, value), malformed
    for case, goal, allowed in [
        ("virtual-level", {"skill": "firemaking", "baseLevel": 100}, {"LIMIT"}),
        ("exact-tenths", {"skill": "firemaking", "xpTenths": 400}, {"UNSUPPORTED_MODE"}),
        ("unknown-skill", {"skill": "woodcutting", "baseLevel": 15}, {"UNKNOWN_SKILL"}),
    ]:
        yield dict(request(case, 40, xp=verified(0)), goal=goal), lambda a, codes=allowed: (
            a.get("type") == "ERROR" and a.get("code") in codes)

    for start, stock, target in [(0, (1, 0, 0, 0), 120), (2371, (1, 0, 0, 0), 2481),
                                 (13273, (0, 0, 1, 0), 13453)]:
        message = request(f"shortage-{start}", target, xp=verified(start), stock=stock)
        expected = {}
        for tier, item in enumerate(ITEMS):
            for n in range(1, 10 - sum(stock) + 1):
                extra = tuple(q + (n if i == tier else 0) for i, q in enumerate(stock))
                if enumerate_projection(start, extra, target).fewest_burns is not None:
                    expected[item] = (True, n)
                    break
            else:
                expected[item] = (False, None)
        yield message, lambda a, e=expected: {
            row["item"]: (row["sufficientAlone"], row.get("additionalQuantity")) for row in a["alternatives"]} == e

    large = (0, 0, 0, 2_147_483_647)
    start = GATES[3]
    target = CAP
    burns = (CAP - start + 134) // 135
    yield request("large-cap", target, xp=verified(start), stock=large), lambda a: (
        replay(start, large, a["projection"]["confirmed"]) == (CAP, burns)
        and a["projection"]["confirmed"]["maximumReachableXpTenths"] == CAP * 10)
    yield request("large-locked", 40, xp=verified(0), stock=large), lambda a: (
        replay(0, large, a["projection"]["confirmed"]) == (0, 0)
        and a["projection"]["confirmed"]["unusableStock"] == {ITEMS[3]: large[3]})
    mixed = (19_000, 22_000, 24_000, 38_000)
    yield request("large-mixed", start + 271, xp=verified(start), stock=mixed), lambda a: (
        replay(start, mixed, a["projection"]["confirmed"]) == (start + 405, 3)
        and a["projection"]["confirmed"]["maximumReachableXpTenths"]
        == 10 * (start + 19_000 * 40 + 22_000 * 60 + 24_000 * 90 + 38_000 * 135))
    yield request("cap-surplus", CAP, xp=verified(CAP), stock=(1, 1, 1, 1)), lambda a: (
        not a["projection"]["confirmed"]["unusableStock"]
        and a["projection"]["confirmed"]["unusedStock"] == dict.fromkeys(ITEMS, 1))
    yield request("boost-does-not-unlock", 2500, xp=verified(2400), stock=(0, 1, 0, 0)), lambda a: (
        requires({"NOT_COMPLETE"}, "KNOWN_SHORTAGE", 2400)(a))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", type=Path, required=True)
    parser.add_argument("--jar", type=Path, required=True)
    parser.add_argument("--legacy-jar", type=Path, required=True)
    parser.add_argument("--legacy-examples", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    probes = []
    for message, check in directed():
        if message["requestId"] == "boost-does-not-unlock":
            message["account"]["skills"]["firemaking"]["boostedLevel"] = cell("VERIFIED", 99)
        started = time.monotonic()
        raw = call(args.java, args.jar, message)
        actual = decode(raw, message)
        try:
            passed = bool(check(actual))
        except (KeyError, TypeError, ValueError, IndexError):
            passed = False
        probes.append({"case": message["requestId"], "pass": passed, "seconds": time.monotonic() - started,
                       "input": message, "actual": actual})
    example = request("determinism", 81, xp=cell("VERIFIED", 0), stock=(3, 0, 0, 0))
    deterministic = len({call(args.java, args.jar, example) for _ in range(3)}) == 1
    legacy = {}
    for path in sorted(args.legacy_examples.glob("*.request.json")):
        message = json.loads(path.read_text())
        legacy[path.name] = (call(args.java, args.jar, message, "interface")
                             == call(args.java, args.legacy_jar, message, "interface"))
    crossed = json.loads(call(args.java, args.jar, example, "interface"))
    legacy["numeric-rejected"] = crossed.get("code") == "SCHEMA"
    args.out.write_text(json.dumps({"probes": probes, "deterministic": deterministic, "legacy": legacy},
                                   indent=2, sort_keys=True) + "\n")


if __name__ == "__main__":
    main()
