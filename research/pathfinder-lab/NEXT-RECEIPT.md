# PF-L05 · Preparatory work complete, candidate evaluation waiting

Branch `dev/pathfinder-lab`, based on `a11d08660e17ab8cc27a5a821cb28c97ee54d844`. Added `retry_diagnostics_v1.py`, `hull_probes_v1.py`, `test_pfl05.py` and `PF-L05.md`, and updated this receipt. The [PF-L04 receipt](https://github.com/feralenterprises/Project-Raccoon/blob/a11d08660e17ab8cc27a5a821cb28c97ee54d844/research/pathfinder-lab/NEXT-RECEIPT.md) holds the original scored results. The historical world, cohort, witness, scoring and runners remain at their published bytes.

## Executed verification

- Python 3.12.16 under `python3 -O` passed 37 laboratory tests, including six new tests for retry bounds, receipt requirements, existing invalid-repeat classification, hull material accounting and hidden observation handling.
- The ten frozen hull probes replayed against the historical world and independent reference. Nine had completion witnesses. The missing-hammer case refused repair without any debit and was indeterminate under the reference. Two generations of the bundle matched exactly. Bundle SHA-256 `4b1bdb7872d7b8e4a3c3c184e310f988036000b74e92a6d48869737d2d0336ae`.
- The original PF-L04 comparison regenerated exactly from the archived public traces. Ran the new diagnostics over both traces. Inputs were engine baseline `996d576fcf1c6695ef3059053b512123a2375889` and PF-E02 `e01947624e43a96003d3d47158ec46a681da062b`, with the cohort and world pinned in PF-L04. Baseline trace SHA-256 `c42d5c39dd059556f0ffb605749557e9f009beed3ec8c1845825d0a969a4ccd4`. PF-E02 trace SHA-256 `29c30bd847b04c83a0ee2693d2256111eb2eb219554098f6dca3a47afddc9566`. These were trace diagnostics on existing runs.

| Classification | Baseline | PF-E02 |
| --- | ---: | ---: |
| Original unchanged-repeat count | 48 | 31 |
| Repeated fixture limit | 29 | 30 |
| Unchanged invalid repeat | 18 | 0 |
| Legal stochastic retry | 0 | 1 |
| Unclassified repeat | 1 | 0 |

PF-E02's single bounded diagnostic draw in `rng-20261203-012` followed recorded wall access restoration. It defeated Elvarg without a debit. The baseline version of the case lacked a separate recorded access restoration after the setback, so its repeat remains unclassified. The isolated draw did not change either historical score.

## Exact dependency

The engine branch remained at PF-E02 `e01947624e43a96003d3d47158ec46a681da062b` at the final check. Waiting for the exact green PF-E02-R1 commit and its pinned observation contract, catalog and action model before running the next matched public cohort and the supplemental probes. Reproduction commands and required hull evidence are in [PF-L05.md](PF-L05.md). No candidate qualification, engine edits, blind holdout access or restricted material publication occurred.
