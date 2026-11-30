#!/usr/bin/env python3
"""Replay a scenario against a read-only planner process and its independent oracle."""
import argparse
from copy import deepcopy
import json
from math import ceil
from pathlib import Path
import platform
import subprocess
import sys
from time import perf_counter

from canonical import sha256_file, sha256_of
from lab_world import World, change
from validate_scenarios import Invalid, RUN_VALIDATOR, validate_scenario


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def dump(path, value):
    path.write_text(json.dumps(value, indent=2, sort_keys=True, allow_nan=False) + "\n", encoding="utf-8")


def matching(record, where):
    return isinstance(record, dict) and all(key in record and record[key] == value for key, value in where.items())


def within(value, bounds):
    return bounds.get("min", 0) <= value <= bounds.get("max", value)


def assess(assertion, plan, lab):
    key, value = next(iter(assertion.items()))
    if key == "status":
        return plan["status"] == value
    if key == "next":
        return plan.get("next") is None if value == {"none": True} else matching(plan.get("next"), value)
    if key in ("contains", "notContains", "count"):
        steps = [*plan["steps"], *(step for route in plan.get("alternatives", []) for step in route)]
        count = sum(matching(step, value["where"]) for step in steps)
        return within(count, value) if key == "count" else (count > 0) == (key == "contains")
    if key in ("feasibility", "feasibilityNot"):
        return (plan["feasibility"] == value) == (key == "feasibility")
    if key == "discovery":
        for lane, bounds in value.items():
            goals = plan["discovery"][lane]
            if not within(len(goals), bounds) or bounds.get("notContains") in goals:
                return False
            if "contains" in bounds and bounds["contains"] not in goals:
                return False
        return True
    if key == "observation":
        keys = plan.get("observe", [])
        return value["requests"] in keys and ("rank" not in value or keys.index(value["requests"]) + 1 == value["rank"])
    if key == "switch":
        reason = plan.get("switchReason")
        return bool(reason) == value["occurred"] and ("reasonIncludes" not in value or value["reasonIncludes"] in (reason or ""))
    if key == "reaches":
        goal = lab.request.get("goal", {}).get("id")
        return (lab.world.reached(goal) == value["goal"] and lab.turns <= value.get("withinTurns", lab.turns))
    if key in ("all", "any"):
        checks = [assess(part, plan, lab) for part in value]
        return all(checks) if key == "all" else any(checks)
    if key == "not":
        return not assess(value, plan, lab)
    if key == "never" and value in ("OVERDRAW", "CROSS_ACCOUNT_LEAK", "FORECAST_IN_OBSERVED_LEDGER"):
        return value not in lab.world.violations
    raise Invalid("ASSERTION_UNSUPPORTED", f"{key}={value}")


def plan_call(command, request, timeout):
    begin = perf_counter()
    process = subprocess.run(command, input=json.dumps(request), text=True, capture_output=True, timeout=timeout)
    elapsed = (perf_counter() - begin) * 1000
    if process.returncode or len(process.stdout) > 2_000_000:
        raise Invalid("ENGINE", f"exit {process.returncode}: {process.stderr.strip()[-1000:]}")
    plan = json.loads(process.stdout)
    allowed_status = {"COMPLETE", "IN_PROGRESS", "READY_TO_START", "PREPARING", "NEEDS_OBSERVATION"}
    allowed_feasibility = {"GUARANTEED", "PROBABILISTIC", "CONDITIONAL", "INFEASIBLE", "INCOMPLETE"}
    if (plan["status"] not in allowed_status or plan["feasibility"] not in allowed_feasibility
            or not isinstance(plan["steps"], list) or any(not isinstance(step, dict) for step in plan["steps"])
            or (plan.get("next") is not None and not isinstance(plan["next"], dict))
            or not isinstance(plan.get("observe", []), list)
            or any(not isinstance(key, str) for key in plan.get("observe", []))):
        raise Invalid("ENGINE", "invalid normalized plan")
    alternatives = plan.get("alternatives", [])
    if (not isinstance(alternatives, list) or any(not isinstance(route, list)
            or any(not isinstance(step, dict) for step in route) for route in alternatives)):
        raise Invalid("ENGINE", "invalid alternative routes")
    if request["request"]["mode"] == "DISCOVERY":
        for lane in ("readyNow", "worthWorkingToward"):
            goals = plan["discovery"][lane]
            if not isinstance(goals, list) or any(not isinstance(goal, str) or not goal.startswith("goal:") for goal in goals):
                raise Invalid("ENGINE", f"invalid discovery lane {lane}")
    return plan, elapsed


def drop_script(event):
    return {"result": "SUCCESS", "produced": {event["resource"]: 1} if event["occurred"] else {}}


class Laboratory:
    def __init__(self, scenario, engine, catalogs, initial, model):
        self.scenario = scenario
        self.engine = engine
        self.catalogs = catalogs
        self.knowledge = initial
        self.request = scenario["start"]["request"]
        self.limits = {"maxTurns": 120, **scenario.get("limits", {})}
        self.world = World(scenario, catalogs[initial], model)
        self.turns = 0
        self.rows = []
        self.outcomes = {item["id"]: [] for item in scenario["expectations"]}
        self.plan = None
        self.check_knowledge()

    def check_knowledge(self):
        required = self.scenario.get("requires", {})
        catalog = self.catalogs[self.knowledge]
        if (required.get("minSchema", 1) > catalog["schemaVersion"]
                or set(required.get("knowledge", [])) - set(catalog["ids"])):
            raise Invalid("KNOWLEDGE", "active knowledge does not satisfy scenario prerequisites")

    def capture(self, index, event, receipt=None):
        frame = self.world.frame
        frame_hash = sha256_of(frame)
        world_hash = sha256_of(self.world.truth)
        request = {"schema": "pathfinder.lab-query/1", "request": self.request, "frame": frame,
                   "fence": self.world.fence, "limits": self.limits,
                   "knowledge": {"version": self.knowledge[0], "sha256": self.knowledge[1]}}
        budget = self.limits.get("maxMsPerPlan")
        self.plan, elapsed = plan_call(self.engine, request, 15 if budget is None else min(15, budget / 1000))
        if self.plan["fence"] != request["fence"]:
            self.world.violations.add("CROSS_ACCOUNT_LEAK")
            raise Invalid("SCOPE", "planner reply did not echo account, epoch and revision")
        node_limit = self.limits.get("maxNodesPerPlan")
        nodes = self.plan.get("nodes")
        if node_limit is not None and (type(nodes) is not int or not 0 <= nodes <= node_limit):
            raise Invalid("SEARCH_BUDGET", "missing or out-of-budget node count")
        if sha256_of(self.world.frame) != frame_hash or sha256_of(self.world.truth) != world_hash:
            self.world.violations.add("FORECAST_IN_OBSERVED_LEDGER")
            raise Invalid("FORECAST", "planning mutated state")
        self.rows.append({"index": index, "event": event["type"], "turn": self.turns,
                          "planSha256": sha256_of(self.plan), "observedLedgerSha256": frame_hash,
                          "worldLedgerSha256": world_hash, "status": self.plan["status"],
                          "feasibility": self.plan["feasibility"], "next": self.plan.get("next"),
                          "fence": request["fence"], "knowledge": request["knowledge"],
                          **({"nodes": nodes} if nodes is not None else {}), "ms": elapsed, "receipt": receipt})

    def expectations(self, targets):
        for item in self.scenario["expectations"]:
            if item["at"] in targets and "metric" not in item["assert"]:
                self.outcomes[item["id"]].append(assess(item["assert"], self.plan, self))

    def perform(self, action, script=None):
        if self.turns >= self.limits["maxTurns"]:
            raise Invalid("TURN_BUDGET", "independent gameplay limit reached")
        self.turns += 1
        return self.world.attempt(action, script)

    def follow(self, index, event):
        pick = event["pick"]
        repeat = event.get("repeat", 1)
        goal = self.request.get("goal", {}).get("id")
        remaining = self.limits["maxTurns"] - self.turns
        for attempt in range(remaining if repeat == "UNTIL_GOAL" else repeat):
            if repeat == "UNTIL_GOAL" and self.world.reached(goal):
                break
            if pick == "NEXT":
                chosen = self.plan.get("next")
            elif pick.startswith("ALTERNATIVE:"):
                route = int(pick.partition(":")[2])
                alternatives = self.plan.get("alternatives", [])
                chosen = next(iter(alternatives[route]), None) if route < len(alternatives) else None
            else:
                ready = {step["action"]: step for step in self.plan["steps"]
                         if step.get("readyNow") is True and step.get("action")}
                if pick == "RANDOM_READY" and ready:
                    roll = self.world.roll(["policy", index, attempt, 0], "policy")
                    chosen = ready[sorted(ready)[roll * len(ready) // (1 << 53)]]
                else:
                    chosen = ready.get(pick.partition(":")[2])
            if not chosen or chosen.get("readyNow") is not True or not chosen.get("action"):
                raise Invalid("FOLLOW_NOT_READY", f"{pick} has no executable action")
            receipt = self.perform(chosen["action"])
            self.capture(index, event, receipt)
            self.expectations({"every"})
            if receipt["result"] == "FAIL":
                return
        if repeat == "UNTIL_GOAL" and not self.world.reached(goal):
            raise Invalid("TURN_BUDGET", "UNTIL_GOAL exhausted without an independently observed goal")

    def event(self, index, event):
        kind = event["type"]
        receipt = None
        if kind == "FOLLOW":
            self.follow(index, event)
        elif kind == "CHANGE":
            updated = deepcopy(self.world.state)
            change(updated, event["ops"], self.world.quest_tags)
            self.world.truth[self.world.account] = updated
            if event.get("observed", "AUTO") == "AUTO":
                self.world.observe(self.world.auto)
        elif kind == "OBSERVE":
            keys = self.plan.get("observe", []) if event["keys"] == "FROM_RECOMMENDATION" else event["keys"]
            self.world.request_observation(keys)
        elif kind == "INJECT_OBSERVATION":
            self.world.seen[self.world.account]["facts"].update(deepcopy(event["facts"]))
            self.world.revision += 1
        elif kind == "SWITCH_ACCOUNT":
            self.world.switch(event["account"])
        elif kind == "GOAL":
            self.request = event["request"]
        elif kind == "KNOWLEDGE":
            self.knowledge = event["version"], event["sha256"]
            self.check_knowledge()
            self.world.quest_tags = self.catalogs[self.knowledge].get("questTags", {})
        elif kind == "RECEIPT":
            receipt = {"verdict": self.world.check_receipt(event["receipt"])}
        elif kind in ("PERFORM", "FAIL", "DROP"):
            script = event if kind == "PERFORM" else drop_script(event) if kind == "DROP" else {
                "result": "FAIL", "reason": event["reason"]}
            for _ in range(event.get("attempts", 1)):
                receipt = self.perform(event["action"], script)
                self.capture(index, event, receipt)
                self.expectations({"every"})
        if kind not in ("FOLLOW", "PERFORM", "FAIL", "DROP"):
            self.capture(index, event, receipt)
            self.expectations({"every"})
        targets = {"after:" + event["label"]} if "label" in event else set()
        if kind == "CHECKPOINT":
            targets.add("checkpoint:" + event["name"])
        self.expectations(targets)

    def run(self):
        self.capture(-1, {"type": "START"})
        self.expectations({"every"})
        for index, event in enumerate(self.scenario["timeline"]):
            self.event(index, event)
        self.expectations({"end"})

    def metrics(self):
        times = sorted(row["ms"] for row in self.rows)
        data = {"perf.planCalls": len(times), "quality.turns": self.turns,
                "quality.actionableRate": (sum(bool(row.get("next", {})) and row["next"].get("readyNow") is True
                                               for row in self.rows) / len(self.rows)) if self.rows else 0}
        if times:
            for p in (50, 95, 99):
                data[f"perf.planMs.p{p}"] = times[ceil(p * len(times) / 100) - 1]
        return data


def run_command(args):
    scenario = read(args.scenario)
    validate_scenario(scenario, args.scenario.name)
    dependencies = [{"kind": "fixture", "ref": account["base"]["ref"], "sha256": account["base"]["sha256"]}
                    for account in scenario["accounts"].values() if "ref" in account["base"]]
    catalogs = {}
    for path in args.knowledge:
        catalog = read(path)
        pin = catalog["version"], sha256_file(path)
        catalogs[pin] = catalog
        dependencies.append({"kind": "knowledge", "ref": pin[0], "sha256": pin[1]})
    initial = next(iter(catalogs))
    if initial[1] != args.knowledge_sha256:
        raise Invalid("KNOWLEDGE", "initial knowledge digest mismatch")
    outcomes = scenario["world"]["outcomes"]
    model = {}
    if outcomes["resolver"] == "MODEL":
        if args.model is None:
            raise Invalid("WORLD_MODEL", "scenario requires its independent model")
        model = read(args.model)
        pin = outcomes["model"]
        if ({key: model[key] for key in ("id", "version")} != {key: pin[key] for key in ("id", "version")}
                or sha256_file(args.model) != pin["sha256"]):
            raise Invalid("WORLD_MODEL", "model pin mismatch")
        dependencies.append({"kind": "worldModel", "ref": pin["id"], "sha256": pin["sha256"]})
    error = None
    lab = None
    try:
        lab = Laboratory(scenario, args.engine, catalogs, initial, model)
        lab.run()
    except (Invalid, subprocess.TimeoutExpired, KeyError, TypeError, ValueError, OSError) as exception:
        error = str(exception)
    metrics = lab.metrics() if lab else {}
    expectations = []
    for item in scenario["expectations"]:
        values = lab.outcomes[item["id"]] if lab else []
        metric = item["assert"].get("metric")
        result = "PASS" if values and all(values) else "FAIL" if values else "NOT_REACHED"
        if metric in metrics:
            result = "MEASURED"
        expectations.append({"id": item["id"], "level": item["level"], "result": result,
                             "detail": metrics.get(metric) if metric else {"evaluations": len(values)}})
    failed = any(row["level"] == "MUST" and row["result"] != "PASS" for row in expectations)
    missing_metrics = sorted(set(scenario.get("metrics", [])) - metrics.keys())
    if missing_metrics:
        metrics["unsupported"] = missing_metrics
    record = {"schema": "pathfinder.scenario-run/1",
              "scenario": {"id": scenario["id"], "revision": scenario["revision"], "sha256": sha256_of(scenario)},
              "dependencies": dependencies,
              "engine": {"commit": args.engine_id},
              "knowledge": {"version": initial[0], "sha256": initial[1]},
              "seed": outcomes["seed"], "environment": {"jdk": args.jdk, "os": platform.system(),
                                                       "cpuClass": platform.machine(), "python": platform.python_version()},
              "result": "ERROR" if error else "FAIL" if failed else "PASS",
              "events": lab.rows if lab else [], "expectations": expectations,
              "draws": lab.world.draws if lab else [], "metrics": metrics}
    if error:
        metrics["error"] = error
    RUN_VALIDATOR.validate(record)
    dump(args.out, record)
    print(f"{record['result']} {scenario['id']} {len(record['events'])} frames -> {args.out}")
    if error:
        print(error, file=sys.stderr)
    return 0 if record["result"] == "PASS" else 1


def compare_command(args):
    baseline, candidate = map(read, (args.baseline, args.candidate))
    for record in (baseline, candidate):
        RUN_VALIDATOR.validate(record)
    for key in ("scenario", "dependencies", "seed", "environment"):
        if baseline[key] != candidate[key]:
            raise Invalid("COMPARISON", f"unpaired {key}")
    results = {}
    for key in sorted(baseline["metrics"].keys() & candidate["metrics"].keys()):
        before, after = baseline["metrics"][key], candidate["metrics"][key]
        if type(before) in (int, float) and type(after) in (int, float):
            results[key] = {"baseline": before, "candidate": after, "delta": after - before}
    print(json.dumps({"baseline": baseline["engine"], "candidate": candidate["engine"],
                      "result": [baseline["result"], candidate["result"]], "metrics": results}, indent=2))
    return 0 if baseline["result"] == candidate["result"] == "PASS" else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    run = commands.add_parser("run")
    run.add_argument("scenario", type=Path)
    run.add_argument("--knowledge", type=Path, action="append", required=True)
    run.add_argument("--knowledge-sha256", required=True)
    run.add_argument("--model", type=Path)
    run.add_argument("--out", type=Path, required=True)
    run.add_argument("--engine-id", required=True)
    run.add_argument("--jdk", default="none")
    run.add_argument("--engine", nargs=argparse.REMAINDER, required=True)
    compare = commands.add_parser("compare")
    compare.add_argument("baseline", type=Path)
    compare.add_argument("candidate", type=Path)
    args = parser.parse_args()
    try:
        return run_command(args) if args.command == "run" else compare_command(args)
    except (Invalid, OSError, ValueError, KeyError, TypeError) as exception:
        parser.exit(1, f"{exception}\n")


if __name__ == "__main__":
    sys.exit(main())
