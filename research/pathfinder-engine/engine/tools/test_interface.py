"""PF-01d: process-level conformance of `java -jar pathfinder-engine.jar interface` against pathfinder.interface/1.

Run from tools/:  python3 -O test_interface.py  (expects ../build/pathfinder-engine.jar)
"""
import concurrent.futures
import json
import pathlib
import subprocess
import unittest

import jsonschema

ROOT = pathlib.Path(__file__).resolve().parent.parent
JAR = ROOT / "build" / "pathfinder-engine.jar"
SCHEMA = json.loads((ROOT / "contract" / "interface" / "pathfinder.interface-1.schema.json").read_text())
VALIDATOR = jsonschema.Draft202012Validator(SCHEMA)
DS1 = "quest:dragon-slayer-i"


def call(message):
    raw = message if isinstance(message, (bytes, str)) else json.dumps(message)
    p = subprocess.run(["java", "-jar", str(JAR), "interface"], input=raw, capture_output=True, text=True, timeout=120)
    if p.returncode != 0:
        raise AssertionError(p.stderr)
    return p.stdout


def reply(message):
    out = json.loads(call(message))
    VALIDATOR.validate(out)
    return out


def fixture(name):
    return json.loads((ROOT / "fixtures" / f"{name}.json").read_text())


def plan(account, **extra):
    m = {"schema": "pathfinder.interface/1", "type": "PLAN_REQUEST", "requestId": "c-1", "account": account,
         "goal": {"mode": "GOAL", "id": DS1}}
    m.update(extra)
    return m


class InterfaceConformance(unittest.TestCase):
    def test_requests_conform(self):
        for m in [{"schema": "pathfinder.interface/1", "type": "DESCRIBE", "requestId": "d"}, plan(fixture("f2p-main-fresh"))]:
            VALIDATOR.validate(m)

    def test_describe(self):
        d = reply({"schema": "pathfinder.interface/1", "type": "DESCRIBE", "requestId": "d"})
        self.assertEqual(d["type"], "DESCRIPTION")
        ids = {a["id"] for a in d["actions"]}
        for stage in ("ds1:start", "ds1:melzar", "ds1:thalzar", "opt:lozar-pay", "opt:lozar-telegrab", "ds1:ship", "ds1:captain",
                      "ds1:elvarg", "ds1:finish"):
            self.assertIn(stage, ids)

    def test_every_fixture_plans_and_conforms(self):
        for f in sorted((ROOT / "fixtures").glob("*.json")):
            goal = "item:bowfa" if "bowfa" in f.name else DS1
            m = plan(json.loads(f.read_text()))
            m["goal"]["id"] = goal
            r = reply(m)
            self.assertEqual(r["type"], "PLAN_RESPONSE", f.name)
            self.assertNotEqual(r["certainty"], "GUARANTEED")
            if r["route"]:
                self.assertEqual(r["route"][0]["projection"], "RECOMMENDED")
                self.assertTrue(all(s["projection"] == "FORECAST" for s in r["route"][1:]))

    def test_deterministic_bytes(self):
        m = plan(fixture("members-ironman-fresh"))
        self.assertEqual(call(m), call(m))

    def test_errors_conform(self):
        cases = {"SCHEMA": {"schema": "pathfinder.interface/0", "type": "DESCRIBE"},
                 "UNSUPPORTED_TYPE": {"schema": "pathfinder.interface/1", "type": "SIMULATE"},
                 "UNSUPPORTED_MODE": plan(fixture("f2p-main-fresh"), goal={"mode": "DISCOVERY"}),
                 "UNKNOWN_GOAL": plan(fixture("f2p-main-fresh"), goal={"mode": "GOAL", "id": "quest:nope"}),
                 "LIMIT": plan(fixture("f2p-main-fresh"), limits={"maxExpansions": 5000})}
        for code, m in cases.items():
            self.assertEqual(reply(m)["code"], code)
        self.assertEqual(reply("{not json")["code"], "MALFORMED")

    def test_utf8_output_under_c_locale(self):
        # PF01D-F2: stdout used the platform charset, so a C/POSIX locale turned labels such as "Champions’ Guild"
        # into "?" in both plan/2 and interface output. The transport is UTF-8 regardless of locale.
        env = {"PATH": __import__("os").environ["PATH"], "LANG": "C", "LC_ALL": "C"}
        m = json.dumps(plan(fixture("f2p-main-fresh")))
        for args in (["interface"], ["plan", DS1]):
            raw = subprocess.run(["java", "-jar", str(JAR), *args], input=m.encode() if args[0] == "interface"
                                 else (ROOT / "fixtures" / "f2p-main-fresh.json").read_bytes(), capture_output=True, env=env).stdout
            self.assertIn("Champions’ Guild", raw.decode("utf-8"), args[0])

    def test_parallel_processes_are_isolated(self):
        names = ["f2p-main-fresh", "f2p-ironman-fresh", "members-main-fresh", "members-ironman-fresh"] * 3
        with concurrent.futures.ThreadPoolExecutor(12) as pool:
            outs = list(pool.map(lambda n: call(plan(fixture(n))), names))
        for i, n in enumerate(names):
            self.assertEqual(outs[i], outs[i % 4], n)


if __name__ == "__main__":
    unittest.main(verbosity=2)
