# PF-E02 development cross-check against the independent Laboratory world

**Not qualifying evidence.** The engine lane ran the Laboratory's own evaluator on its public expanded development cohort. The holdout was not touched. Qualification stays with the Laboratory owner (PF-L02).

## Inputs

| Input | Pin |
|---|---|
| Laboratory | `dev/pathfinder-lab@0a4aed85ed6a54a28b1d3a451c6703f356afd038`, read-only; `world.py`, `evaluate.py`, `reference.py` and `scenarios.py` unchanged; world `ds1-world/1.1.0` |
| Cohort | `development_cohort.py` output from `paired-scenarios.json` (`21b82897…`): 191 cases, SHA-256 `c7f1e4c03b533eda213ce95d34113cd10600ddeb5ba45fe8dc08a484b3afa466`, 171 independently feasible |
| Baseline arm | PF-01d `91b2dcc` jar `e6ebbc0f…`, catalog `cc163aae…`, the Laboratory's own `interface_adapter.py` (`20ddd628…`) |
| Candidate arm | PF-E02 `c446ae4` jar `6988f15b…` (contents identical to a fresh build of `c446ae4`), catalog `8e09edad…`, the same adapter with only `ACTION_MODEL` re-pinned to `2dd3490d…` (`136cf7d6…`) |
| Runtime | OpenJDK 21.0.13 running Java 11 bytecode, Python 3.13, `--jobs 8`, limit 65 |
| Shim (both arms) | `run_lab_shim.py`. It adds the new observation cells read from world state (`stage:ds1:ship-bought`, `stage:ds1:crandor-wall`, `stage:ds1:f2p-planks`, `state:ds1:on-crandor`, `state:ds1:seaworthy`) and maps `ds1:buy-ship`, `ds1:repair-again`, `ds1:sail`, `ds1:open-wall`, `ds1:return-via-wall` and `opt:plank-sawmill:f2p` to the world's existing actions. The baseline ignores the extra cells and never emits the new IDs. |

## Results (`summary-*.json`)

| Metric | PF-01d | PF-E02 |
|---|---:|---:|
| Completions / 171 independently feasible | 137 | **154** |
| Regression / random / legacy cohorts | 23 / 22 / 92 | 28 / 26 / **100 of 100** |
| False READY offers (world rejected an unchanged-truth READY) | 12 | **0** |
| Invalid actions | 54 | 35 |
| Deadlocks (unchanged repeated advice) | 48 | 31 |
| … on F2P sawmill planks before the ship | 12 | 0 |
| … on Elvarg | 7 (no transport) | 1 (retry after setback, see below) |
| … on background-quest fixture capability (BKF, Ernest, Mudfoot, Goblin) | 25 | 26 |
| … on fixture training certificates | 4 | 4 |
| Setbacks (failed fights) | 17 | 16 |
| False COMPLETE | 0 | 0 |

Of the remaining 31 deadlocks, 30 stop on fixture background-quest or training certificates (the world returns "completion unavailable" or "no further certified training"; this is Laboratory coverage and is classified the same way in PF-01d, which has 29). The last one is worth raising with the Laboratory owner:

- `rng-20261203-012`: Elvarg killed the player, the engine routed `ds1:return-via-wall` (applied), then re-offered `ds1:elvarg` from an observation byte-identical to the previous attempt (no food in this fixture). The world accepts the attempt, and its outcome is a fresh seeded draw. The evaluator's "same frame, same advice" rule counts this as a deadlock. The engine is right to retry. The frame has no attempt counter, so the two are indistinguishable without an observed change.

## For the Laboratory owner (requests, not changes)

1. Observe the five new cells and map the six new action IDs (the shim shows one possible mapping). Without the cells the engine correctly asks for evidence after the quest starts (for example `observe stage:ds1:ship-bought`).
2. `ledger_mismatch` 135 in the candidate arm is entirely `ds1:sail` booking `state:ds1:seaworthy: 1` as spend, which the world does not list as a material debit. Exclude `state:` keys from the debit comparison, or report them separately.
3. Decide whether a retry after an observed setback is a deadlock when the observation does not change (above).
