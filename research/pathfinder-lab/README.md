# Independent Pathfinder Laboratory

This is a standalone Python 3.10+ evaluator for Dragon Slayer I. It needs Java 11 for the two planner JARs and no RuneLite, Gradle, live account, model endpoint or Python packages. Use the original ENGINE-003 and PF-01 ZIPs supplied with the assignment. Running a comparison only reads those inputs and writes a new output directory.

## Reproduce

From `research/pathfinder-lab`:

```sh
python3 -m unittest -v
python3 run_pair.py /path/to/FERAL-PF-ENGINE-003-Handback.zip '/path/to/PF-01-Handback (1).zip' \
  --java /path/to/java11/bin/java --out runs-reproduced
python3 verify_trace.py paired-scenarios.json runs-reproduced/engine003 runs-reproduced/pf01
```

(Windows users can run the same Python entry points from PowerShell, with `python` and their `java.exe` path.) The reference receipt used Amazon Corretto 11.0.33.1 with both original JARs, `--jobs 6 --parallel` for the development cohort and two workers per engine for the separately run holdout. Default serial arms reduce timing interference. Timing varies with JVM startup, IPC and host load.

The main cohort is checked in as `paired-scenarios.json`. To regenerate it byte-for-byte at [the import revision](https://github.com/feralenterprises/Project-Raccoon/commit/ee3be372b84815cf6cd3a5751470a2f83e88b659) using the original final SIM-005 archive, point `--legacy-checkpoint` at its `behavioral_sim/results/checkpoint.json`. The generator checks that input hash. The generated development seed is 20261203. Without the historical checkpoint, the generator emits the independent fixed and randomized cases only.

```sh
python3 scenarios.py --legacy-checkpoint /path/to/behavioral_sim/results/checkpoint.json --out regenerated.json
cmp regenerated.json paired-scenarios.json
python3 compare.py runs-reproduced/engine003 runs-reproduced/pf01 comparison-reproduced
```

Each JSON scenario carries one synthetic account, its initial world truth, seed, evidence masks and scripted exogenous changes. To evaluate a different account, add a case with `scenarios.scenario()` and write a JSON list. The CLI goal is `quest:dragon-slayer-i`; another goal requires independently authored world mechanics and witnesses. Use `run_pair.py --scenarios` for another cleared development cohort.

## How the comparison works

- `world.py` owns quest rules, eligibility, cash, materials, milestones, attempt draws and reward receipts. The engine's forecasts never update world truth. The same scenario uses the same seed and draw for the same encounter and attempt number, even if route order changes.
- `scenarios.py` separates the initial state and observation defects. `bridge.py` projects the agreed `pathfinder.engine.account/1` frame and maps action IDs to world actions. Batched purchase or crafting quantity can be requested through the forecast field. The simulator independently charges and grants each unit.
- `evaluate.py` calls the pinned, unchanged ENGINE-003/PF-01 stdin adapter. This preserves both `readiness` and `feasibility` in `pathfinder.engine.plan/2`. The next step only is attempted. The policy confirms a CHECKPOINT when immediate world prerequisites are met, then the world resolves any contingent outcome. An explicit fixture refresh can show newly observed values. Masks marked persistent remain unknown. The captain matrix withholds that field until the three pieces and a repaired ship are available to the observer.
- World actions are atomic within a mapped recommendation. Each accepted step has an outcome receipt, exact material debits and state changes. A failed encounter retains actual food use and movement and awards no quest progress. A rejected composite recommendation rolls back its provisional effects. The Java ledger is a separate intake check and was exercised in the archived source tests. Closed-loop state is rebuilt from the world, including cases where the engine catalog cannot express the true receipt.
- `reference.py` runs an independent scripted player. A successful trace supplies a constructive feasibility witness. A modeled impossibility requires an explicit bound, such as the maximum accessible certified QP below 32. Cases without either remain indeterminate. Already complete and voluntary withdrawals are reported separately. The baseline reference is a feasible route witness, with no global cheapest-route guarantee.
- The run stops on observed completion, player abandonment, a proved blocker, an unsupported action, withheld advice, unchanged repeated advice, a transport error or 65 turns. A terminal `unmapped` is a modeling limitation. A certified background-quest or training rejection tests this fixture's bounded capabilities. Neither establishes a live OSRS correctness failure without further evidence.

## Reading generated evidence

| File | Contents |
| --- | --- |
| `REPORT.md` | Main findings and comparison |
| `runs-reproduced/{engine003,pf01}/manifest.json` | Input, code, timing environment and artifact pins |
| `runs-reproduced/{engine003,pf01}/trace.jsonl` | Per case, independent feasibility witness, every request/reply, action, event, receipt, debit, progress and terminal reason |
| `runs-reproduced/comparison/pairs.csv` | Same-case outcome, planner calls and actual GP for both engines |
| `runs-reproduced/comparison/first-issues.json` | Indexed first failures and mismatches. Use case and turn to locate the full trace. |
| `runs-reproduced/comparison/comparison.json` | Counts, strata and paired results |

`false_readiness` counts a READY offer rejected at unchanged world truth. Commit-time changes are separately receipted. A resolved failed combat attempt is a setback. `ledger_mismatch` counts mismatched deterministic debits for an applied recommendation. It excludes contingent fight food and a quote changed at commit. `prefunded_earns` is a conservative surplus-earn signal. `avoidable_shield_gp` uses the narrow case where Duke already offers a free shield. The paired GP metric includes only independently feasible shared finishers with the same realized exogenous events.

The Lab retains the public [PF-PREP-001 contract and smoke tests](https://github.com/feralenterprises/Project-Raccoon/tree/4bad89ddd70b7cb8de7a7e4b174505732c603521/research/pathfinder-engine) as a separate compatible research entry point. Its draft scenario grammar and the independent population suite have different fixtures. The public runner's stale observation, price and checkpoint confirmation gaps are bypassed by this evaluator's explicit observation layer and the existing private adapter. See [source evidence and scope](SOURCES.md) and [import provenance](PROVENANCE.md).

## Expanded development suite

```sh
python3 development_cohort.py --out expanded-scenarios.json
python3 -O -m unittest -v
```

The original 185-case development fixture is unchanged. The expanded 191-case suite adds six public regressions and explicit Witch's House and Mudfoot view-of-world certificates for the legacy cohort, keeping its account IDs, original quantities and world seeds. A certificate makes the named background activity available to the player policy. It does not award anything. The independent world checks the current world, recovery state and observed item debits, and awards the rewards after turn-in. Background costs with no confirmed receipt are tracked as coverage differences.

PF-01d uses `interface_adapter.py` with the engine's public `pathfinder.interface/1` endpoint. Build the engine at a pinned GitHub ref and invoke `evaluate.py` with that source commit and independently verified executable, adapter and catalog digests. For example:

```sh
python3 evaluate.py expanded-scenarios.json --jar /path/to/engine.jar \
  --commit <engine-source-sha> --jar-sha256 <jar-digest> \
  --adapter interface_adapter.py --adapter-sha256 <adapter-digest> \
  --catalog-sha256 <catalog-digest> --java /path/to/java11/bin/java --out runs-pf01d
python3 compare.py runs-reproduced/pf01 runs-pf01d comparison-reproduced --allow-transport-change
```

Use `expanded-scenarios.json` as `--scenarios` for both runs. The comparison verifies identical world code at evaluation time, cohort hash, catalog, scenario identities, seeds, and independent witnesses. The transport option records both adapter digests. The interface's observation requests, confirmation and certainty are captured. The same independent observation and confirmation policy controls all arms, including the older plan/2 endpoint.
