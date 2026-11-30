"""Goal-only transport from a Laboratory observation to the private ENGINE-003 CLI."""
import argparse
import json
import subprocess
import sys

from validate_scenarios import Invalid

CURRENT = {"VERIFIED", "VERIFIED_ZERO"}
CONTAINERS = {"bank", "inventory", "equipment"}
SUPPORTED_PREFERENCES = {"choices", "allowWilderness", "avoidMarket", "avoidPartner"}


def translate_fact(name, value):
    if name.startswith("quest:"):
        return name, int(value == "COMPLETE")
    if name.startswith("questStage:"):
        return name.replace("questStage:", "stage:", 1), value
    if name.startswith("skill:"):
        return "xp:" + name.split(":", 1)[1].lower(), value
    if name == "questPoints":
        return "qp", value
    if name == "coins":
        return "gp", value
    if name == "membership":
        return name, "MEMBERS" if value else "F2P"
    return name, value


def project(query):
    account = query["frame"]
    fence = query["fence"]
    if account["accountKey"] != fence["account"]:
        raise Invalid("SCOPE", "account frame and fence disagree")
    permissions = {"membership", "world", "accountType"}
    coverage = account.get("coverage", {})
    containers = {key: {"coverage": coverage.get(key, "UNKNOWN").replace("NONE", "UNKNOWN"), "items": {}}
                  for key in sorted(CONTAINERS)}
    facts = {}
    result = {"schema": "pathfinder.engine.account/1", "authority": "pathfinder-laboratory", **fence,
              "facts": facts, "containers": containers,
              "questCoverage": coverage.get("quests", "UNKNOWN").replace("NONE", "UNKNOWN")}
    preferences = query["request"].get("preferences", {})
    if preferences.keys() - SUPPORTED_PREFERENCES or query["request"]["goal"].get("constraints"):
        raise Invalid("ENGINE_UNSUPPORTED", "preferences or constraints outside ENGINE-003 transport")
    if preferences:
        result["preferences"] = preferences
    for name, cell in account["facts"].items():
        status = cell["status"]
        if name.startswith("item:"):
            item, _, location = name.partition("@")
            if location in CONTAINERS and status in CURRENT:
                containers[location]["items"][item] = cell["value"]
                if containers[location]["coverage"] == "UNKNOWN":
                    containers[location]["coverage"] = "PARTIAL"
            elif location in CONTAINERS and status != "VERIFIED_ABSENT":
                scrubbed = containers[location]
                if scrubbed["coverage"] == "COMPLETE":
                    scrubbed["coverage"] = "PARTIAL"
            continue
        if status == "VERIFIED_ABSENT" and name not in permissions:
            key, _ = translate_fact(name, 0)
            facts[key] = {"status": "ABSENT"}
            continue
        if status not in CURRENT:
            if name.startswith("quest:") and result["questCoverage"] == "COMPLETE":
                result["questCoverage"] = "PARTIAL"
            continue
        key, value = translate_fact(name, cell["value"])
        if name in permissions:
            if name == "accountType" and value not in ("MAIN", "IRONMAN"):
                continue
            if name == "world" and value not in ("MEMBERS", "F2P"):
                continue
            result[key] = {"status": "VERIFIED", "value": value}
        else:
            facts[key] = {"status": "VERIFIED", "value": value}
    return result


def normalize(plan, fence, goal):
    readiness = plan["readiness"]["status"]
    feasibility = plan["feasibility"]["status"]
    steps = [{**step, "action": step["id"], "readyNow": index == 0 and readiness == "READY",
              "status": {"CHECKPOINT": "UNKNOWN", "FORECAST": "PLANNED"}.get(step["status"], step["status"])}
             for index, step in enumerate(plan["steps"])]
    status = ("COMPLETE" if feasibility == "COMPLETE" else "IN_PROGRESS" if readiness == "READY"
              else "PREPARING" if readiness == "CHECKPOINT" else "NEEDS_OBSERVATION")
    feasibility_label = {"COMPLETE": "GUARANTEED", "FEASIBLE": "CONDITIONAL", "UNSUPPORTED": "INCOMPLETE"}
    return {"fence": fence, "goal": goal, "status": status, "feasibility": feasibility_label.get(feasibility, "INCOMPLETE"),
            "next": next(iter(steps), None), "steps": steps, "nodes": plan["expansions"],
            "engineReadiness": plan["readiness"], "engineFeasibility": plan["feasibility"],
            "engineAlternatives": plan["alternatives"]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", required=True)
    parser.add_argument("--catalog-sha", required=True)
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    try:
        query = json.load(sys.stdin)
        request = query["request"]
        if request["mode"] != "GOAL":
            raise Invalid("ENGINE_UNSUPPORTED", "ENGINE-003 supports GOAL only")
        goal = request["goal"]["id"].removeprefix("goal:")
        snapshot = project(query)
        process = subprocess.run([args.java, "-jar", args.jar, "plan", goal],
                                 input=json.dumps(snapshot), capture_output=True, text=True, timeout=10, check=True)
        plan = json.loads(process.stdout)
        expected_fence = {key: value for key, value in snapshot.items()
                          if key in ("authority", "account", "epoch", "revision")}
        if (plan["schema"] != "pathfinder.engine.plan/2" or plan["fence"] != expected_fence
                or plan["goal"] != goal or plan["catalogSha256"] != args.catalog_sha):
            raise Invalid("ENGINE", "planner response schema, scope, goal or catalog disagrees")
        print(json.dumps(normalize(plan, query["fence"], goal)))
    except (Invalid, KeyError, TypeError, ValueError, OSError, subprocess.SubprocessError) as error:
        parser.exit(1, f"{error}\n")


if __name__ == "__main__":
    main()
