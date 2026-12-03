"""PF-01 receipt cross-check: the independent Laboratory world versus the ENGINE-003 observed ledger.

Drives the Laboratory world with engine offers (policy CONFIRM_CHECKPOINTS, bank observed once after the
start), converts each world receipt into a pathfinder.engine.receipt/1 and submits it to `java -jar JAR receipt`
against the projected frame the engine planned from. Checks for every turn:
  V1  the ledger accepts every outcome the independent world resolved (success and failure);
  V2  the ledger's next frame agrees with the world's next observation on every touched key;
  V3  resubmitting the identical receipt is DUPLICATE and changes nothing.
The world alone decides legality and outcome; the ledger result never feeds back into the world.

usage: ledger_crosscheck.py TOOLS_DIR SCENARIO MODEL JAR [OUT_JSON]
"""
import json
import subprocess
import sys

sys.path.insert(0, sys.argv[1])
from lab_world import World  # noqa: E402
from engine003_adapter import project, translate_fact  # noqa: E402

scenario = json.load(open(sys.argv[2]))
model = json.load(open(sys.argv[3]))
jar = sys.argv[4]
goal = scenario["start"]["request"]["goal"]["id"].removeprefix("goal:")
world = World(scenario, {"questTags": {}}, model)


def java(args, payload):
    p = subprocess.run(["java", "-jar", jar, *args], input=json.dumps(payload), capture_output=True, text=True)
    if p.returncode:
        raise SystemExit(f"engine exit {p.returncode}: {p.stderr.strip()[-400:]}")
    return json.loads(p.stdout)


def engine_frame():
    return project({"frame": world.frame, "fence": world.fence, "request": scenario["start"]["request"]})


def engine_key(lab_key):
    if lab_key.startswith("item:"):
        return lab_key.partition("@")[0]
    return translate_fact(lab_key, 0)[0]


def value_of(frame, key):
    if key.startswith("item:"):
        return sum(c["items"].get(key, 0) for c in frame["containers"].values())
    cell = frame["facts"].get(key)
    return None if cell is None else cell.get("value")


def convert(lab_receipt, frame):
    """World receipt -> engine receipt. Coins are one balance: `coins` and its item:995 stack map to `gp`."""
    consumed, rewards = {}, {}
    for source, target in ((lab_receipt["consumed"], consumed), (lab_receipt["produced"], rewards)):
        for key, n in source.items():
            if key.startswith("item:995@"):
                continue
            k = engine_key(key)
            target[k] = target.get(k, 0) + n
    for key, n in lab_receipt.get("assigned", {}).items():
        rewards[engine_key(key)] = 1 if n == "COMPLETE" else n
    touched = sorted(consumed.keys() | rewards.keys())
    before = {k: value_of(frame, k) or 0 for k in touched}
    after = {k: before[k] - consumed.get(k, 0) + rewards.get(k, 0) for k in touched}
    receipt = {"schema": "pathfinder.engine.receipt/1", "source": "OBSERVED", "authority": frame["authority"],
               "account": frame["account"], "epoch": frame["epoch"], "baseRevision": frame["revision"],
               "actionId": lab_receipt["action"], "attemptId": "lab-" + lab_receipt["id"].lower(),
               "outcome": "SUCCEEDED" if lab_receipt["result"] == "SUCCESS" else "FAILED",
               "consumed": consumed, "rewards": rewards, "observedBefore": before, "observedAfter": after}
    if receipt["outcome"] == "FAILED":
        receipt["failureReason"] = lab_receipt["reason"]
    return receipt


rows, problems = [], []
bank_opened = False
for turn in range(40):
    frame = engine_frame()
    plan = java(["plan", goal], frame)
    if plan["feasibility"]["status"] == "COMPLETE" or world.reached("goal:" + goal):
        break
    action = plan["readiness"]["action"]
    if action is None:
        reasons = plan["feasibility"]["reasons"]
        if any(r.startswith("observe item:") for r in reasons) and not bank_opened:
            world.request_observation(["item:*@bank"])
            bank_opened = True
            continue
        problems.append({"turn": turn, "problem": "no offer", "feasibility": plan["feasibility"]})
        break
    lab_receipt = world.attempt(action)
    rule = model["actions"].get(action, {})
    lab_receipt["assigned"] = rule.get("assigned", {}) if lab_receipt["result"] == "SUCCESS" else {}
    receipt = convert(lab_receipt, frame)
    decision = java(["receipt"], {"frame": frame, "receipt": receipt})
    row = {"turn": turn, "action": action, "readiness": plan["readiness"]["status"],
           "world": lab_receipt["result"], "reason": lab_receipt["reason"], "ledger": decision["verdict"],
           "ledgerReason": decision["reason"]}
    if decision["verdict"] != "ACCEPTED":
        problems.append({"check": "V1", **row, "receipt": receipt})
    else:
        observed = engine_frame()
        for key in receipt["observedAfter"]:
            got, want = value_of(decision["frame"], key), value_of(observed, key)
            if got != want:
                problems.append({"check": "V2", "turn": turn, "action": action, "key": key,
                                 "ledger": got, "world": want})
        again = java(["receipt"], {"frame": decision["frame"], "receipt": receipt})
        if again["verdict"] != "DUPLICATE":
            problems.append({"check": "V3", "turn": turn, "action": action, "verdict": again["verdict"]})
    rows.append(row)

result = {"scenario": scenario["id"], "reached": world.reached("goal:" + goal), "turns": len(rows),
          "rows": rows, "problems": problems}
if len(sys.argv) > 5:
    open(sys.argv[5], "w").write(json.dumps(result, indent=1) + "\n")
print(f"{scenario['id']}: reached={result['reached']} turns={len(rows)} problems={len(problems)}")
for p in problems:
    print("  ", json.dumps(p)[:600])
sys.exit(1 if problems or not result["reached"] else 0)
