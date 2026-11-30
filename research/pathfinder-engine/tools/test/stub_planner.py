"""Test-only plan process. All outcomes are computed by the independent world."""
import json
import sys

query = json.load(sys.stdin)
fence = query["fence"]
facts = query["frame"]["facts"]
mode = query["request"]["mode"]
quest = facts.get("quest:lab-journey", {}).get("value")
member = facts.get("membership", {}).get("value")
xp = facts.get("skill:Firemaking", {}).get("value", 0)
if sys.argv[1] == "foreign":
    fence["account"] = "foreign"
step = None
if mode == "GOAL" and quest == "COMPLETE":
    status, feasibility = "COMPLETE", "GUARANTEED"
elif mode == "GOAL" and member is True:
    action = "action:lab:finish" if xp >= 25 else "action:lab:try"
    step = {"kind": "ACTION", "action": action, "readyNow": True, "status": "READY", "membersOnly": True}
    status, feasibility = "IN_PROGRESS", "CONDITIONAL"
else:
    status, feasibility = "NEEDS_OBSERVATION", "INCOMPLETE"
print(json.dumps({"fence": fence, "status": status, "feasibility": feasibility, "next": step,
                  "steps": [step] if step else [], "observe": ["quest:lab-journey"],
                  "discovery": {"readyNow": [], "worthWorkingToward": []}, "nodes": 1}))
