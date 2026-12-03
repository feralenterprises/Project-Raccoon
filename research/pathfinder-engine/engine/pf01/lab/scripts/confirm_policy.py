"""Lane policy CONFIRM_CHECKPOINTS: a player who confirms every engine CHECKPOINT offer.

Runs the unmodified public engine003_adapter, then marks a CHECKPOINT first step as confirmed so the
Laboratory's FOLLOW may attempt it. The independent world still decides legality and outcome. Readiness,
feasibility and status from the engine are passed through untouched for scoring.
"""
import json, subprocess, sys
tools = sys.argv[1]
raw = sys.stdin.read()
p = subprocess.run([sys.executable, f"{tools}/engine003_adapter.py", *sys.argv[2:]], input=raw,
                   capture_output=True, text=True)
if p.returncode:
    sys.stderr.write(p.stderr); sys.exit(p.returncode)
plan = json.loads(p.stdout)
if plan["engineReadiness"]["status"] == "CHECKPOINT" and plan["steps"]:
    plan["steps"][0]["readyNow"] = True
    plan["steps"][0]["policy"] = "CONFIRMED_CHECKPOINT"
    plan["next"] = plan["steps"][0]
print(json.dumps(plan))
