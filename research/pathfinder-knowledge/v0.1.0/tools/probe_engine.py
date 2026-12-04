#!/usr/bin/env python3
"""Exercise the unchanged PF-01 bytecode with temporary, probe-only catalog resources."""
import argparse
from copy import deepcopy
import hashlib
import json
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile

from validate import load_catalog, require, xp_threshold

PF01_JAR_SHA256 = "0e9b4ff4ef226ab88fedcf71e85497470c3773106d48bb9c9cbd7faeb80babc8"


def make_catalog(actions):
    # No attempt to encode transient fire/room state or location-specific stock.
    # Test witnesses carry already-verified local state, per README.
    rows = []
    for action_id in ("fm:logs", "fm:maple", "con:sawmill:960", "con:oak-chair"):
        action = actions[action_id]
        rewards = dict(action["produces"])
        rewards = {k:v for k,v in rewards.items() if k.startswith("item:")}
        for skill, n in action["successXpTenths"].items():
            require(n % 10 == 0, "probe can only use whole XP")
            if n:
                rewards[f"xp:{skill.lower()}"] = n // 10
        req = action["requires"]
        needs = {k:1 for k in (*req["tools"], *req["facts"])}
        needs.update({f"xp:{k.lower()}":xp_threshold(level)//10
                      for k,level in req["skillLevel"].items() if level > 1})
        rows.append({"id":action_id,"label":action["label"],"source":action["source"],
                     "access":req["access"],"mode":req["mode"],"kind":"EXACT",
                     "effort":1,"batch":True,"needs":needs,"spend":action["consumes"],"grants":rewards})
    return {"schema":"pathfinder.engine.catalog/1","version":"pf-knowledge-001-probe",
            "goals":{"probe:firemaking":["xp:firemaking"],"probe:plank":["item:960"]},
            "questNames":{},"external":sorted({k for a in rows for group in ("needs","spend","grants") for k in a[group]}),
            "actions":rows}


def cell(value):
    return {"status":"VERIFIED","value":value}


def frame(inventory, *, xp=0, membership="F2P", kind="IRONMAN", tile=1, world=None):
    return {"schema":"pathfinder.engine.account/1","authority":"pf-knowledge-001","account":"probe",
            "epoch":1,"revision":1,"membership":cell(membership),"world":cell(world or membership),
            "accountType":cell(kind),"facts":{"xp:firemaking":cell(xp),"access:fire-tile":cell(tile),
                                            "access:sawmill":cell(1)},
            "containers":{"bank":{"coverage":"COMPLETE","items":{}},
                          "inventory":{"coverage":"COMPLETE","items":inventory},
                          "equipment":{"coverage":"COMPLETE","items":{}}}}


def write_probe_jar(original, output, catalog):
    with ZipFile(original) as src, ZipFile(output, "w") as dst:
        for entry in src.infolist():
            content = (json.dumps(catalog).encode() if entry.filename == "catalog.json" else src.read(entry))
            dst.writestr(entry, content)
    with ZipFile(original) as src, ZipFile(output) as dst:
        require(src.namelist() == dst.namelist(), "JAR entries changed")
        require([n for n in src.namelist() if src.read(n) != dst.read(n)] == ["catalog.json"],
                "only the data resource may differ")


def run(original):
    require(hashlib.sha256(original.read_bytes()).hexdigest() == PF01_JAR_SHA256, "PF-01 JAR pin mismatch")
    _, actions = load_catalog()
    results = {}

    def record(name, condition, outcome):
        require(condition, f"{name}: {outcome!r}")
        results[name] = outcome

    with TemporaryDirectory() as directory:
        jar = Path(directory) / "probe.jar"
        catalog = make_catalog(actions)
        write_probe_jar(original, jar, catalog)

        def call(args, request, *, reject=False):
            proc = subprocess.run(["java","-jar",str(jar),*args],input=json.dumps(request),
                                  text=True,capture_output=True,timeout=15)
            if reject:
                require(proc.returncode == 2, f"unexpected Java result {proc.stdout!r} {proc.stderr!r}")
                return proc.stderr.strip()
            require(proc.returncode == 0, proc.stderr)
            return json.loads(proc.stdout)

        good = frame({"item:1511":2,"item:590":1})
        plan = call(["plan","probe:firemaking"],good)
        record("whole-XP fixed row parsed and offered", plan["status"]=="READY" and
               plan["readiness"]["action"]=="fm:logs", plan["readiness"])
        bad = frame({"item:1511":2},tile=0)
        plan = call(["plan","probe:firemaking"],bad)
        record("missing tool and tile prevent READY", plan["readiness"]["status"]=="NONE", plan["feasibility"])
        parity = frame({"item:1511":1,"item:995":100},membership="MEMBERS")
        plan = call(["plan","probe:plank"],parity)
        record("funded members sawmill row offered", plan["status"]=="READY" and
               plan["readiness"]["action"]=="con:sawmill:960", plan["readiness"])
        f2p = frame({"item:1511":1,"item:995":100})
        plan = call(["plan","probe:plank"],f2p)
        record("ordinary bulk sawmill gated off in F2P", plan["readiness"]["status"]=="NONE", plan["feasibility"])

        receipt={"schema":"pathfinder.engine.receipt/1","source":"OBSERVED","authority":good["authority"],
                 "account":good["account"],"epoch":1,"baseRevision":1,"actionId":"fm:logs","attemptId":"probe-fire-1",
                 "outcome":"SUCCEEDED","units":1,"consumed":{"item:1511":1},"rewards":{"xp:firemaking":40},
                 "observedBefore":{"item:1511":2,"xp:firemaking":0},
                 "observedAfter":{"item:1511":1,"xp:firemaking":40}}
        checked=call(["receipt"],{"frame":good,"receipt":receipt})
        record("whole-XP receipt accepts one log and 40 XP", checked["verdict"]=="ACCEPTED", checked["verdict"])
        dupe=call(["receipt"],{"frame":checked["frame"],"receipt":receipt})
        record("duplicate receipt grants nothing", dupe["verdict"]=="DUPLICATE" and dupe["frame"]==checked["frame"],
               dupe["verdict"])
        wrong=deepcopy(receipt)
        wrong["rewards"]["xp:firemaking"]=400
        wrong["observedAfter"]["xp:firemaking"]=400
        rejected=call(["receipt"],{"frame":good,"receipt":wrong})
        record("raw XP tenths are incompatible",rejected["verdict"]=="REJECTED",rejected["verdict"])

        plan=call(["plan","probe:firemaking"],frame({"item:1511":2,"item:590":1},xp=1))
        record("numeric target unsupported: existing one-XP predicate reports complete",plan["status"]=="COMPLETE",
               plan["status"])
        result=call(["plan","goal:skill:firemaking"],good,reject=True)
        record("actual numeric skill goal rejected", "unknown goal" in result, result)
        result=call(["plan","probe:firemaking"],frame({"item:1511":2,"item:590":1},xp=0.1),reject=True)
        record("fractional observed XP rejected", "expected integer" in result, result)

        catalog["actions"][0]["grants"]["xp:firemaking"] = 40.1
        fractional = Path(directory) / "fractional.jar"
        write_probe_jar(original, fractional, catalog)
        jar=fractional
        result=call(["plan","probe:firemaking"],good,reject=True)
        record("fractional catalog XP rejected","expected integer" in result,result)

    return {"implementation":"shipped PF-01 Java bytecode with a probe-only catalog resource",
            "jarSha256":PF01_JAR_SHA256,"javaVersion":subprocess.run(["java","-version"],text=True,capture_output=True,check=True).stderr.splitlines()[0],
            "checks":results,"numericGoalCompatibility":"BLOCKED",
            "independence":"Producer compatibility check only. This is neither OSRS outcome validation nor a Laboratory scenario."}


if __name__ == "__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("pf01_jar",type=Path)
    args=parser.parse_args()
    print(json.dumps(run(args.pf01_jar),indent=2))
