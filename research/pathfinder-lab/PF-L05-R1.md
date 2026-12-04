# PF-L05 · Independent PF-E02-R1 evaluation

The frozen public development cohort, world, scoring, reference player and PF-E02 runner retain their published bytes. The evaluation runs the old and new engines on the same 191 cases and compares exact independent witnesses, seeds, outcomes and material expenditure. The ten [frozen hull probes](PF-L05.md) use a separate denominator.

## Observation and execution

The candidate binding sends the exact current patch count only under verified observation. It omits unknown and stale counts as required by the pinned v1 interface and sends explicit conflict evidence without a value. The hidden worlds for the two unknown probes have different repair costs and identical initial evidence apart from account ID. The PF-E02 probe binding omits or marks conflicting binary seaworthiness for the same nonverified observations. It still exposes only binary seaworthiness when verified. The public development reference run uses the historical bindings.

The frozen world executes each real repair and charges only the patches that are still needed. The v1 runner logs the engine's quoted amounts and the existing evaluator compares them with independently observed debits. Sailing changes three patches to zero in both arms. The old representation books the lost seaworthiness as one state unit and the new representation books three lost patches. The paired physical-spend check removes only those two state keys; both arms retain their original ledger mismatch counters.

The candidate probe runner also emits an interface audit. It checks per-unit declarations, material balances, patch transitions and hammer retention using receipts from applied world actions. It submits wrong unit counts and missing-counter controls, checks three legacy compatibility inputs, and examines a separate plan where an account lacks the materials for exactly one remaining patch. This plan check stays outside both scored denominators.

## Reproduce

Use Python 3.12 and Corretto `11.0.33.1+1-LTS` from the repository root. Keep research inputs and raw traces local.

```sh
git fetch origin e01947624e43a96003d3d47158ec46a681da062b d929b8b240188fc76df0287921bd1cfe5dacbef7
python3 -O -m unittest discover -s research/pathfinder-lab

python3 research/pathfinder-lab/verify_e02.py --java-home /path/to/corretto-11 --out ../pf-l05-reference
python3 research/pathfinder-lab/verify_r1.py --java-home /path/to/corretto-11 --out ../pf-l05-candidate
python3 research/pathfinder-lab/compare_r1.py ../pf-l05-reference/development ../pf-l05-candidate/development

python3 research/pathfinder-lab/verify_r1.py --java-home /path/to/corretto-11 --probes --reference --out ../pf-l05-reference-probes
python3 research/pathfinder-lab/verify_r1.py --java-home /path/to/corretto-11 --probes --out ../pf-l05-candidate-probes
python3 research/pathfinder-lab/compare_r1.py --probes ../pf-l05-reference-probes/probes ../pf-l05-candidate-probes/probes
```

Each trace records the offered action, observation frame, outcome, actual debits and world receipts. The candidate probe output also contains `interface-audit.json`. Select a case by its `scenario` field in the corresponding `trace.jsonl` for the full failure or recovery sequence. The [historical diagnostic](PF-L05.md#preserve-the-historical-score) reports bounded retry classifications beside the original scores.
