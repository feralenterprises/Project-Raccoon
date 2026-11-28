"""FL-SIM-006 reference adapter for the Pathfinder DS1 planner (standard library only).

    python sim006_adapter.py ../fixtures/f2p-ironman-fresh.json

Calls the Java reference planner (build/pathfinder-ds1.jar) for one account snapshot and checks the
structural guarantees an evaluation relies on. It does not simulate outcomes: the simulation engine owns
reality (GP rates, combat, time), and turns its own state into a pathfinder.account/1 snapshot each turn.
"""
import json
import pathlib
import subprocess
import sys

HERE = pathlib.Path(__file__).resolve().parent
JAR = HERE.parent / "build" / "pathfinder-ds1.jar"
STATUSES = {"DONE", "PLANNED", "READY", "BLOCKED", "UNKNOWN"}


def plan(account: dict) -> dict:
    """Plan one snapshot. The account dict must follow pathfinder.account/1."""
    tmp = HERE / ".snapshot.json"
    tmp.write_text(json.dumps(account), encoding="utf-8")
    try:
        out = subprocess.run(["java", "-jar", str(JAR), "plan", str(tmp)], check=True, capture_output=True, text=True).stdout
    finally:
        tmp.unlink(missing_ok=True)
    p = json.loads(out)
    validate(p)
    return p


def catalog_sha() -> str:
    out = subprocess.run(["java", "-jar", str(JAR), "catalog"], check=True, capture_output=True, text=True).stdout
    return out.split()[-1]


def validate(p: dict) -> None:
    assert p["schema"] == "pathfinder.ds1.plan/1", p.get("schema")
    seen = set()
    for s in p["steps"]:
        assert s["id"] not in seen, "duplicate step " + s["id"]
        for d in s["dependsOn"]:
            assert d in seen, s["id"] + " depends on a later step " + d
        assert s["status"] in STATUSES
        if s["status"] == "BLOCKED":
            assert s["missing"], "blocked step without missing: " + s["id"]
        seen.add(s["id"])
    if p["nextStepId"] is not None:
        assert p["nextStepId"] in seen


if __name__ == "__main__":
    acct = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
    result = plan(acct)
    print("catalog", catalog_sha())
    print(result["status"], "-", result["headline"])
    print("next:", result["nextStepId"])
    f = result["summary"].get("funding", {})
    print("funding:", f.get("status"), "shortfall", f.get("shortfall"))
