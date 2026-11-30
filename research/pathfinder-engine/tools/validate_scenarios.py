"""Reference validator for pathfinder.scenario/1 (SCENARIO.md section 12).

    python tools/validate_scenarios.py            # validate scenarios/**, run the must-fail corpus and run-record checks
    python tools/validate_scenarios.py FILE...    # validate specific scenario files

Needs the `jsonschema` package (Draft 2020-12). Exit code 0 only if every valid scenario passes AND every
must-fail case fails for its declared reason.
"""
import glob
import json
import math
from pathlib import Path
import os
import sys

import jsonschema

sys.path.insert(0, os.path.dirname(__file__))
from canonical import sha256_file  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCEN = os.path.join(ROOT, "scenarios")
SCHEMA = json.load(open(os.path.join(ROOT, "scenario.schema.json")))
RUN_SCHEMA = json.load(open(os.path.join(ROOT, "run.schema.json")))
VALIDATOR = jsonschema.Draft202012Validator(SCHEMA)
RUN_VALIDATOR = jsonschema.Draft202012Validator(RUN_SCHEMA)

GAMEPLAY = {"FOLLOW", "PERFORM", "FAIL", "DROP", "RECEIPT"}
VALUED = {"VERIFIED", "VERIFIED_ZERO", "STALE"}
QUEST_STATES = {"NOT_STARTED", "IN_PROGRESS", "COMPLETE"}
ACCOUNT_TYPES = {"MAIN", "IRONMAN", "HARDCORE_IRONMAN", "ULTIMATE_IRONMAN", "GROUP_IRONMAN"}


class Invalid(Exception):
    def __init__(self, code, msg):
        super().__init__(f"{code}: {msg}")
        self.code = code


def xp_for(level):
    pts = 0.0
    for lvl in range(1, level):
        pts += math.floor(lvl + 300 * 2 ** (lvl / 7))
    return int(math.floor(pts / 4))


def check_value(key, ev):
    st = ev["status"]
    if st not in VALUED:
        return
    v = ev["value"]
    if key.startswith("item:") or key in ("coins", "questPoints"):
        if not isinstance(v, int) or isinstance(v, bool) or v < 0:
            raise Invalid("EVIDENCE_VALUE", f"{key} must be a non-negative integer, got {v!r}")
    elif key.startswith("skill:"):
        if not isinstance(v, int) or isinstance(v, bool) or not 0 <= v <= 200_000_000:
            raise Invalid("EVIDENCE_VALUE", f"{key} must be XP 0..200000000, got {v!r}")
    elif key.startswith("quest:"):
        if v not in QUEST_STATES:
            raise Invalid("EVIDENCE_VALUE", f"{key} invalid quest state {v!r}")
    elif key == "accountType":
        if v not in ACCOUNT_TYPES:
            raise Invalid("EVIDENCE_VALUE", f"accountType {v!r}")
    elif key == "membership":
        if not isinstance(v, bool):
            raise Invalid("EVIDENCE_VALUE", "membership must be boolean")


def resolve_base(base, where):
    if "ref" in base:
        path = (Path(SCEN) / base["ref"]).resolve()
        if not path.is_relative_to(Path(SCEN).resolve()) or not path.is_file():
            raise Invalid("FIXTURE_MISSING", f"{where}: {base['ref']}")
        actual = sha256_file(path)
        if actual != base["sha256"]:
            raise Invalid("FIXTURE_HASH", f"{where}: {base['ref']} pinned {base['sha256'][:12]} actual {actual[:12]}")
        acct = json.load(open(path, encoding="utf-8"))
        errs = sorted(jsonschema.Draft202012Validator(
            {"$schema": SCHEMA["$schema"], "$defs": SCHEMA["$defs"], "$ref": "#/$defs/account2"}).iter_errors(acct), key=str)
        if errs:
            raise Invalid("SCHEMA", f"{where}: fixture {base['ref']}: {errs[0].message}")
        return acct
    return base


def evq(facts, key):
    """Known quantity for an item/coins fact, None if unknown."""
    ev = facts.get(key)
    if ev is None:
        return None
    if ev["status"] in ("VERIFIED", "VERIFIED_ZERO"):
        return ev["value"]
    if ev["status"] == "VERIFIED_ABSENT":
        return 0
    return None


def apply_ops(facts, coverage, ops, where, strict_arith):
    for op in ops:
        o = op["op"]
        if o == "setLevel":
            facts[f"skill:{op['skill']}"] = {"status": "VERIFIED", "value": xp_for(op["level"])}
        elif o == "setXp":
            facts[f"skill:{op['skill']}"] = {"status": "VERIFIED", "value": op["xp"]}
        elif o == "setItem":
            loc = op.get("location", "bank")
            facts[f"item:{op['item']}@{loc}"] = ({"status": "VERIFIED", "value": op["qty"]} if op["qty"] > 0
                                                else {"status": "VERIFIED_ABSENT"})
        elif o in ("addItem", "addCoins"):
            key = f"item:{op['item']}@{op.get('location', 'bank')}" if o == "addItem" else "coins"
            delta = op["qty"] if o == "addItem" else op["value"]
            cur = evq(facts, key)
            if cur is None:
                if key.startswith("item:") and coverage.get(key.split("@")[1]) == "COMPLETE":
                    cur = 0
                elif strict_arith:
                    raise Invalid("UNKNOWN_BASE", f"{where}: {o} on unknown {key}")
                else:
                    continue
            if cur + delta < 0:
                raise Invalid("NEGATIVE_QUANTITY", f"{where}: {key} would become {cur + delta}")
            facts[key] = {"status": "VERIFIED", "value": cur + delta} if cur + delta > 0 else (
                {"status": "VERIFIED_ZERO", "value": 0} if key == "coins" else {"status": "VERIFIED_ABSENT"})
        elif o == "setCoins":
            facts["coins"] = {"status": "VERIFIED", "value": op["value"]} if op["value"] else {"status": "VERIFIED_ZERO", "value": 0}
        elif o == "setFact":
            facts[op["key"]] = op["evidence"]
        elif o == "setCoverage":
            coverage[op["scope"]] = op["coverage"]
        elif o == "markStale":
            for k in op["keys"]:
                for fk in [x for x in facts if x == k or x.startswith(k + ":") or x.endswith("@" + k)]:
                    if facts[fk]["status"] in VALUED:
                        facts[fk] = {"status": "STALE", "value": facts[fk]["value"], "observedAt": op["observedAt"]}
        elif o == "forget":
            for k in op["keys"]:
                facts[k] = {"status": "UNKNOWN"}
        elif o == "setQuest":
            facts[op["id"]] = {"status": "VERIFIED", "value": op["state"]}
        elif o == "completeQuests":
            for q in op["ids"]:
                facts[q] = {"status": "VERIFIED", "value": "COMPLETE"}
        # completeQuestsWhere / setLevelsAtLeast need knowledge or the full skill list; resolved by the Laboratory.


def check_account_state(facts, coverage, where):
    for k, ev in facts.items():
        check_value(k, ev)
    for scope, cov in coverage.items():
        if cov != "COMPLETE":
            continue
        for k, ev in facts.items():
            in_scope = (k.endswith("@" + scope) if scope in ("bank", "inventory", "equipment") else
                        k.startswith("quest:") if scope == "quests" else k.startswith("skill:") if scope == "skills" else False)
            if in_scope and ev["status"] == "UNKNOWN":
                raise Invalid("COVERAGE_UNKNOWN", f"{where}: {k} is UNKNOWN inside COMPLETE {scope} coverage")
    # coins vs coin stacks: when every location is COMPLETE and both are fresh-verified, they must agree.
    coins = facts.get("coins")
    locs = ("bank", "inventory", "equipment")
    if coins and coins["status"] in ("VERIFIED", "VERIFIED_ZERO") and all(coverage.get(l) == "COMPLETE" for l in locs):
        stack = sum(evq(facts, f"item:995@{l}") or 0 for l in locs)
        if all(f"item:995@{l}" not in facts or evq(facts, f"item:995@{l}") is not None for l in locs) and stack != coins["value"]:
            raise Invalid("CONTRADICTION", f"{where}: coins={coins['value']} but coin stacks total {stack}")


def validate_scenario(doc, name="<doc>"):
    errs = sorted(VALIDATOR.iter_errors(doc), key=lambda e: list(e.path))
    if errs:
        e = errs[0]
        raise Invalid("SCHEMA", f"{name}: {'/'.join(map(str, e.path))}: {e.message[:160]}")
    accounts = {}
    for acct_id, a in doc["accounts"].items():
        where = f"{name}:{acct_id}"
        base = resolve_base(a["base"], where)
        facts = json.loads(json.dumps(base.get("facts", {})))
        coverage = dict(base.get("coverage", {}))
        check_account_state(facts, coverage, where + ":base")
        apply_ops(facts, coverage, a.get("ops", []), where, strict_arith=True)
        check_account_state(facts, coverage, where + ":after-ops")
        accounts[acct_id] = (facts, coverage)
    # timeline: references, labels, world-change arithmetic before any gameplay
    labels, checkpoints = set(), set()
    gameplay_seen = False
    start_acct = doc["start"]["account"]
    if start_acct not in doc["accounts"]:
        raise Invalid("BAD_REFERENCE", f"{name}: start.account {start_acct}")
    active = start_acct
    world_is_overlaid = bool(doc["world"].get("truth"))
    for i, ev in enumerate(doc["timeline"]):
        lab = ev.get("label")
        if lab:
            if lab in labels:
                raise Invalid("DUPLICATE_LABEL", f"{name}: event label {lab}")
            labels.add(lab)
        if ev["type"] == "CHECKPOINT":
            if ev["name"] in checkpoints:
                raise Invalid("DUPLICATE_LABEL", f"{name}: checkpoint {ev['name']}")
            checkpoints.add(ev["name"])
        if ev["type"] == "SWITCH_ACCOUNT" and ev["account"] not in doc["accounts"]:
            raise Invalid("BAD_REFERENCE", f"{name}: event {i} switches to undefined {ev['account']}")
        if ev["type"] == "SWITCH_ACCOUNT":
            active = ev["account"]
        if ev["type"] in GAMEPLAY:
            gameplay_seen = True
        if ev["type"] == "INJECT_OBSERVATION":
            for k, e in ev["facts"].items():
                check_value(k, e)
        if ev["type"] == "CHANGE" and not gameplay_seen and not world_is_overlaid:
            facts, cov = accounts[active]
            apply_ops(facts, cov, ev["ops"], f"{name}:event{i}", strict_arith=False)
            check_account_state(facts, cov, f"{name}:event{i}")
    ids = set()
    for x in doc["expectations"]:
        if x["id"] in ids:
            raise Invalid("DUPLICATE_LABEL", f"{name}: expectation {x['id']}")
        ids.add(x["id"])
        at = x["at"]
        if at.startswith("after:") and at[6:] not in labels:
            raise Invalid("BAD_REFERENCE", f"{name}: expectation {x['id']} targets missing event label {at[6:]}")
        if at.startswith("checkpoint:") and at[11:] not in checkpoints:
            raise Invalid("BAD_REFERENCE", f"{name}: expectation {x['id']} targets missing checkpoint {at[11:]}")


def run_record_checks():
    """S9 at the record level: PASS cannot hide a failed or unreached MUST."""
    sha = "0" * 64
    base = {"schema": "pathfinder.scenario-run/1", "scenario": {"id": "x.y", "revision": 1, "sha256": sha},
            "dependencies": [], "engine": {"commit": "abc"}, "knowledge": {"version": "k1", "sha256": sha},
            "seed": 1, "environment": {"jdk": "11", "os": "linux", "cpuClass": "ref"},
            "events": [{"index": 0, "event": "CHECKPOINT", "planSha256": sha, "worldLedgerSha256": sha, "observedLedgerSha256": sha}],
            "metrics": {}}
    cases = [("PASS", [{"id": "a", "level": "MUST", "result": "PASS"}], True),
             ("PASS", [{"id": "a", "level": "MUST", "result": "NOT_REACHED"}], False),
             ("PASS", [{"id": "a", "level": "MUST", "result": "FAIL"}], False),
             ("PASS", [], False),
             ("FAIL", [{"id": "a", "level": "MUST", "result": "NOT_REACHED"}], True)]
    bad = 0
    for result, exps, should_validate in cases:
        rec = dict(base, result=result, expectations=exps)
        ok = RUN_VALIDATOR.is_valid(rec)
        status = "ok  " if ok == should_validate else "FAIL"
        bad += ok != should_validate
        print(f"{status} run-record result={result} expectations={[e['result'] for e in exps]} -> {'valid' if ok else 'rejected'}")
    return bad


def main(argv):
    files = argv or sorted(f for f in glob.glob(os.path.join(SCEN, "**", "*.scenario.json"), recursive=True)
                           if os.sep + "invalid" + os.sep not in f)
    bad = 0
    for f in files:
        try:
            validate_scenario(json.load(open(f, encoding="utf-8")), os.path.relpath(f, ROOT))
            print("ok   valid    " + os.path.relpath(f, ROOT))
        except Invalid as e:
            bad += 1
            print("FAIL valid    " + str(e))
    if not argv:
        for f in sorted(glob.glob(os.path.join(SCEN, "invalid", "*.json"))):
            doc = json.load(open(f, encoding="utf-8"))
            want = doc.pop("_expectError")
            try:
                validate_scenario(doc, os.path.basename(f))
                bad += 1
                print(f"FAIL must-fail {os.path.basename(f)} validated (expected {want})")
            except Invalid as e:
                if e.code == want:
                    print(f"ok   must-fail {os.path.basename(f)} -> {e.code}")
                else:
                    bad += 1
                    print(f"FAIL must-fail {os.path.basename(f)} -> {e} (expected {want})")
        bad += run_record_checks()
    print(f"\n{'PASS' if bad == 0 else 'FAIL'}: {bad} problem(s)")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
