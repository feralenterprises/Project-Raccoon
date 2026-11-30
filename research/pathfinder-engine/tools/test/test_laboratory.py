"""Integration checks for the Laboratory. The stub never decides a game outcome."""
from copy import deepcopy
import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from canonical import sha256_file  # noqa: E402
from lab_world import World  # noqa: E402
from run_laboratory import dump, read  # noqa: E402
from validate_scenarios import Invalid, resolve_base, validate_scenario  # noqa: E402

LAB = ROOT / "scenarios" / "lab"


class LaboratoryTest(unittest.TestCase):
    def setUp(self):
        self.scenario = read(LAB / "world-replay.scenario.json")
        self.temp = TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.work = Path(self.temp.name)

    def run_case(self, scenario, mode="default"):
        path = self.work / "scenario.json"
        dump(path, scenario)
        out = self.work / "record.json"
        process = subprocess.run(
            [sys.executable, str(ROOT / "tools" / "run_laboratory.py"), "run", str(path),
             "--knowledge", str(LAB / "knowledge.json"), "--knowledge-sha256", sha256_file(LAB / "knowledge.json"),
             "--model", str(LAB / "world.json"), "--out", str(out), "--engine-id", mode,
             "--engine", sys.executable, str(Path(__file__).with_name("stub_planner.py")), mode],
            capture_output=True, text=True, timeout=45)
        return process, read(out)

    def test_replay_lifecycle_and_independent_receipts(self):
        first_process, first = self.run_case(self.scenario)
        self.assertEqual(first_process.returncode, 0, first_process.stderr)
        second_process, second = self.run_case(self.scenario)
        self.assertEqual(second_process.returncode, 0, second_process.stderr)
        for record in (first, second):
            for row in record["events"]:
                del row["ms"]
            for key in list(record["metrics"]):
                if key.startswith("perf.planMs"):
                    del record["metrics"][key]
        self.assertEqual(first, second)
        self.assertEqual(len(first["draws"]), 1)
        self.assertEqual(first["draws"][0]["key"], ["acct-a", "action:lab:try", 2, 1])
        receipts = [row["receipt"] for row in first["events"] if row["receipt"]]
        self.assertEqual(receipts[0]["reason"], "DIED")
        self.assertEqual(receipts[0]["after"]["item:10@inventory"], 1)
        self.assertEqual(receipts[-2]["verdict"], "REJECTED")
        self.assertEqual(receipts[-1]["after"]["coins"], 10)

    def test_negative_expectation_fails_even_with_valid_output(self):
        self.scenario["expectations"][0]["assert"] = {"next": {"action": "wrong"}}
        process, record = self.run_case(self.scenario)
        self.assertEqual(process.returncode, 1)
        self.assertEqual(record["result"], "FAIL")

    def test_scope_error_marks_unreached_expectations(self):
        process, record = self.run_case(self.scenario, "foreign")
        self.assertEqual(process.returncode, 1)
        self.assertEqual(record["result"], "ERROR")
        self.assertIn("SCOPE", record["metrics"]["error"])
        self.assertTrue(all(row["result"] == "NOT_REACHED" for row in record["expectations"]))

    def test_failure_cannot_award_and_overdraw_is_atomic(self):
        world = World(self.scenario, read(LAB / "knowledge.json"), read(LAB / "world.json"))
        before = deepcopy(world.truth)
        for script, error in [
            ({"result": "FAIL", "reason": "DIED", "produced": {"coins": 5}}, "OUTCOME"),
            ({"result": "SUCCESS", "consumed": {"coins": 21}}, "OVERDRAW"),
        ]:
            with self.assertRaisesRegex(Invalid, error):
                world.attempt("action:lab:elsewhere", script)
            self.assertEqual(world.truth, before)
            self.assertEqual(world.attempts, {})

    def test_duplicate_and_foreign_receipts_never_write(self):
        world = World(self.scenario, read(LAB / "knowledge.json"), read(LAB / "world.json"))
        receipt = world.attempt("action:lab:try")
        state = deepcopy(world.truth)
        self.assertEqual(world.check_receipt(receipt), "DUPLICATE")
        self.assertEqual(world.check_receipt({**receipt, "action": "different"}), "REJECTED")
        world.switch("acct-b")
        self.assertEqual(world.check_receipt(receipt), "REJECTED")
        world.switch("acct-a")
        self.assertEqual(world.check_receipt(receipt), "REJECTED")
        self.assertEqual(world.truth, state)

    def test_validator_uses_order_and_switched_account_currency(self):
        self.scenario["timeline"] = [
            {"type": "SWITCH_ACCOUNT", "account": "acct-b"},
            {"type": "CHANGE", "ops": [{"op": "addCoins", "value": 18}]},
            {"type": "CHANGE", "ops": [{"op": "addCoins", "value": -19}]},
        ]
        self.scenario["expectations"] = [{"id": "x", "at": "end", "level": "MUST",
                                          "assert": {"status": "COMPLETE"}, "why": "test"}]
        validate_scenario(self.scenario)
        self.scenario["timeline"][-1]["ops"][0]["value"] = -20
        with self.assertRaisesRegex(Invalid, "NEGATIVE_QUANTITY"):
            validate_scenario(self.scenario)

    def test_fixture_must_live_inside_scenarios(self):
        with self.assertRaisesRegex(Invalid, "FIXTURE_MISSING"):
            resolve_base({"ref": "../scenario.schema.json", "sha256": "0" * 64}, "test")


if __name__ == "__main__":
    unittest.main()
