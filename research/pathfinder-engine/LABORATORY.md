# Pathfinder Intelligence Laboratory

This tooling lives outside all Gradle production source sets and runs without RuneLite or a model endpoint. Commands below assume Bash, Git, Python 3.10+ and Temurin 11.0.33+10 for Java work. Run the first Raccoon commands from the repository root.

```sh
java -version
./gradlew --no-daemon --version
./gradlew --no-daemon compileR02testJava r02ContractTests jar -PnoReviewAssets
jar tf build/libs/raccoon-ui-framework.jar
```

The existing full public gate also uses the foundation source pin and the checked-out RuneLite source pin, on Linux with the display and font setup in `.github/workflows/r02-candidate.yml`. Private Pathfinder rendering and entry tests use the existing [Lane D instructions](../../src/r02test/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/README.md). Those checks need approved Lane Inputs and frozen design assets.

## Public scenario tools

```sh
cd research/pathfinder-engine
python3 -m venv .venv
. .venv/bin/activate
python -m pip install -r requirements.txt
python tools/validate_scenarios.py
python -O -m unittest discover -s tools/test -v
```

The validator runs schema acceptance, must-fail fixtures and run-record guards. The executable smoke scenario exercises independent transitions, hidden membership lapse, explicit observation, account switching, GOAL and DISCOVERY request changes, death, depletion, a paired stochastic drop and quest completion. The smoke planner is a test double. Its pass qualifies the Laboratory plumbing and test contract.

```sh
mkdir -p runs
knowledge_hash=$(PYTHONPATH=tools python -c 'from canonical import sha256_file; print(sha256_file("scenarios/lab/knowledge.json"))')
for arm in baseline candidate; do
  python tools/run_laboratory.py run scenarios/lab/world-replay.scenario.json \
    --knowledge scenarios/lab/knowledge.json --knowledge-sha256 "$knowledge_hash" \
    --model scenarios/lab/world.json --out "runs/$arm.json" --engine-id "test-double-$arm" \
    --engine python tools/test/stub_planner.py default
done
python tools/run_laboratory.py compare runs/baseline.json runs/candidate.json
```

### Add scenarios

Keep `pathfinder.scenario/1` and `pathfinder.scenario-run/1` as defined in the [scenario specification](SCENARIO.md). Use arbitrary synthetic account bases or pinned fixture files, account ops, GOAL IDs, DISCOVERY and an ordered timeline. The world owns hidden facts. Only automatic or requested observation and explicit observation injection affect what the planner sees. Timelines can change resources, XP, quests, membership, scope, knowledge and goals, and model failure, death and drops. A paired world model pins `id`, `version` and canonical JSON SHA-256. See [the independent example model](scenarios/lab/world.json) for separate action requirements, consumption, success and failure effects, and seeded drops.

The planner process reads a single `pathfinder.lab-query/1` JSON object from stdin containing `frame`, `fence`, `request`, `knowledge` and `limits`. It writes one normalized plan containing the same fence, scenario-spec `status` and `feasibility`, `next`, `steps`, optional `alternatives` (array of step arrays), ordered `observe` keys, and `nodes` when a node cap is requested. DISCOVERY also returns `discovery.readyNow` and `discovery.worthWorkingToward` as goal ID arrays. A projected step may not set `readyNow`. The oracle model is a different input and is withheld from the planner process.

Every turn receipt records before and after values, attempts, exact deltas, current fence, and failure reason. Independent assertions come from scenario authors. Unreached MUSTs fail the run. The runner reports unsupported assertions as errors and unsupported optional metrics by name. Current unsupported assertions include general invented-fact detection, oscillation and search-cut semantics, which need richer engine output and independent oracles. The recovered files in `scenarios/examples` illustrate the wider spec and still need their own independent outcome model and those assertions for runtime qualification.

Use `compare` for paired runs with the same scenario, dependencies, seeds and execution environment. Event and ledger digests allow deterministic replay checks. Wall-clock p50/p95/p99 include engine process startup and IPC. Use the private pinned in-process benchmark as well for Java planner timing. Neither timing qualifies the native plugin.

## Recover and run the private baseline

Get the original ENGINE-003, ENGINE-002, FL-SIM-005 (final behavioral) and FL-SIM-006 archives from the owner handback. The [inventory](BASELINE.md) gives exact names and hashes. Use a fresh output directory outside the repository. The recovery program verifies original bytes and Git commit IDs.

```sh
python tools/recover_engine.py \
  --engine003 "/path/to/FERAL-PF-ENGINE-003-Handback.zip" \
  --engine002 "/path/to/FERAL-PF-ENGINE-002-Handback (1).zip" \
  --sim005 "/path/to/FL-SIM-005-behavioral-policy-simulation(1).zip" \
  --sim006 "/path/to/FL-SIM-006-Evaluation.zip" \
  --out /path/to/pf-private
bash tools/replay_frozen.sh /path/to/pf-private
```

The replay runs all 200 frozen SIM-005 histories and 98 exact SIM-006 input frames against rebuilt ENGINE-002 and ENGINE-003. A new paired run can take a few minutes. Private full population scripts and historical reports are in `pf-private/sim006`. Rerun archived report generation from pristine raw files. For the next evaluation, preregister comparability and richer outcome lanes in Research B before changing protocol or policy.

For the pinned DS1 comparison, fetch its research branch in Raccoon and extract just the pinned folder into an external directory.

```sh
git -C ../.. fetch origin research/pathfinder-ds1-001
mkdir -p /path/to/pf-private/ds1
git -C ../.. archive 3099aceb2f3b4899b53f5f58ac6c0e00cf0b0b67 research/pathfinder-ds1 |
  tar xf - -C /path/to/pf-private/ds1
(cd /path/to/pf-private/engine003 &&
  bash tools/reference.sh /path/to/pf-private/ds1/research/pathfinder-ds1)
```

Run the paired performance tools after both engine tests have built their JARs. The benchmark puts local CSV files in each private checkout.

```sh
for version in 002 003; do
  (cd "/path/to/pf-private/engine$version" && bash tools/bench.sh)
done
```

`tools/engine003_adapter.py` connects the public scenario transport to the private Java CLI for GOAL requests. Point `--engine` to `python tools/engine003_adapter.py --jar PATH --catalog-sha HASH`. Pass the engine's raw catalog SHA printed by `java -jar PATH catalog-sha`. The adapter preserves raw readiness and feasibility in the normalized output and refuses DISCOVERY, which is an engine implementation checkpoint.
