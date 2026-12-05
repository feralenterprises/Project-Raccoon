"""Lab-owned encoding of the frozen numeric evaluation inputs."""
from reference import Status

SCHEMA = "pathfinder.numeric/1"
ITEMS = ("item:1511", "item:1521", "item:1519", "item:1517")
TOOL = "item:590"
METHODS_SHA = "a62d511d8b5d0186e2ba968faf5920799755b2e044adaf45105bc2faf56b58dd"


def cell(status, value=None):
    return {"status": status, **({"value": value} if value is not None else {})}


def observation(fact):
    if fact.status is Status.CONFLICT:
        raise ValueError("wire cannot carry a standalone conflict cell")
    return cell(fact.status.name, fact.value if fact.status is not Status.UNKNOWN else None)


def items(stock=(), tool=0, noted=()):
    entries = {key: {"unnoted": count} for key, count in zip(ITEMS, stock) if count}
    for key, count in zip(ITEMS, noted):
        if count:
            entries.setdefault(key, {})["noted"] = count
    if tool:
        entries[TOOL] = {"unnoted": tool}
    return entries


def container(entries, *, complete=True, revision=None):
    current = revision is None
    result = {"scope": "CURRENT" if current else "HISTORICAL",
              "coverage": "COMPLETE" if complete else "PARTIAL", "items": entries}
    if not current:
        result["capturedRevision"] = revision
    return result


def request(case, target, *, xp=None, level=None, stock=(), tool=1, level_goal=False, containers=None):
    if containers is None:
        containers = {"inventory": container(items(stock, tool)), "bank": container({})}
    evidence = {key: value for key, value in (("xpObserved", xp), ("level", level)) if value is not None}
    return {"schema": SCHEMA, "type": "NUMERIC_PLAN_REQUEST", "requestId": case,
            "xpPrecision": "UNKNOWN",
            "goal": {"skill": "firemaking", "baseLevel" if level_goal else "xpClientAtLeast": target},
            "account": {"schema": "pathfinder.engine.account/2", "authority": "independent-lab",
                        "account": "public-numeric-fixture", "epoch": 1, "revision": 7,
                        "skills": {"firemaking": evidence}, "containers": containers}}
