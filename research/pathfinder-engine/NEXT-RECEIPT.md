# NEXT receipt · engine lane

| Field | Value |
|---|---|
| Task | **PF-E02-R1**, partial hull repair (`engineering/queue@2abd92f`, dispatched in `70de2c1`) |
| Lane / branch | Engine (Claude) / `dev/pathfinder-engine` |
| Base | `e01947624e43a96003d3d47158ec46a681da062b` |
| Red | `2a0e3f9` (10 of 14 `PFE02R1` checks fail at base) |
| **Tested candidate** | **`d929b8b`** (code, data, tests) |
| Hosted gate | [run 47443547638](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47443547638) at `d929b8b`: Temurin-11.0.33+10, `LC_ALL=C`, success |
| Catalog / action model | `f3f7a1e0e5643b155dc5f67140de7c2be8501ff1b376c13eb4bfd36af2b67091` / `d1e43ab340b23c077192f8f61ab0e5efc2678d9a0879e624b2bc330cae1f50f1` |
| Interface | `pathfinder.interface/1`, shapes unchanged (semantics added in `engine/contract/interface/INTERFACE.md`) |
| Dependency pins | Laboratory `a11d08660e17ab8cc27a5a821cb28c97ee54d844` (read-only: probe shape and PF-L04 rules); DS1 reference `3099aceb` |

## Change

- **Hull counter.** `state:ds1:hull-patches` (bounded 0–3) replaces binary seaworthiness.
- **Repairs charge the remainder.** `ds1:ship` and `ds1:repair-again` charge one plank and 30 steel nails per remaining patch. The hammer is required and never consumed. `ds1:sail` consumes the three patches.
- **Preserved.** Purchase, sailing, wall and failed-fight recovery are unchanged.
- **Unknown, stale and contradictory evidence.**
  - Unknown or stale progress produces `observe state:ds1:hull-patches` and no repair offer.
  - Values above 3, or a contradiction with an observed `seaworthy`, are CONFLICT.
  - An observed `seaworthy = 1` is still read as three patches (compatibility).
- **Ledger.** It charges exactly the remaining patches and needs evidence when progress is unobserved.
- **Generic engine capabilities:** catalog `progress`, `bounds` and `aliases`. No DS1 branch in the engine code.

## Tests run

Engine suites at `d929b8b`, identical locally (OpenJDK 21, `--release 11`) and on hosted Temurin 11:

| Suite | Result |
|---|---|
| Engine / structural | 55 / 9 |
| ENGINE-003 planner / ledger | 17 / 42 |
| PF-01 progression | 12 |
| PF-01d interface | 21 |
| PF-01d route | 20, including 816 of 816 closed loops with partial hulls |
| PF-01d guard | G01 pass; G02 UNAVAILABLE in public CI |
| PF-E02 ship and transport | 10 |
| **PF-E02-R1 hull** | **14 of 14**: one-patch-left, 0/1/2/3 patches, unknown, stale, out-of-range, contradiction, compatibility input, wreck recovery with partial re-repair, ledger remainder/overcharge/overfill/unknown, closed loops with no extra materials |

- Adapter 21 OK; interface conformance 7 OK.
- DS1 reference: 56 of 56 with the expected membership red; log identical.
- **G02 (98 frozen START cases), run privately:** decisions identical on 98 of 98, and every pinned reason retained.
- **Development cross-check** (`engine/pf-e02/labcheck/R1-RESULTS.md`, not qualifying): with hull progress observed, all 6 targeted cases complete, and one-patch-left needs zero acquisitions (`e019476`: mining-loop deadlock). With the Laboratory's current binary observation, 4 cases are withheld pending the hull observation instead of guessed.

## Compatibility and migrations

- **Goldens (G01):** regenerated after review. Routes, statuses, first actions and GP/plank/nail totals are identical; only the hull representation changed (`engine/pf-e02/GOLDEN-MIGRATION.md`).
- **Test frames:** three ledger fixtures and one transport fixture now observe the hull counter.
- **H04 wording:** relaxed to account for method lot sizes before green.
- **Consumers that observe only `seaworthy = 0`:** they now receive an observation request after the purchase.
- **Laboratory crash booking:** the Laboratory's PF-L04 binding records the crash as `seaworthy: 1`, while the engine books `hull-patches: 3`.

## Exclusions and rights

- The restricted FL-SIM-006 evaluator data stays out of the public tree (`engine/IMPORT.md`).
- Catalog and action-model bytes changed only by restructuring the existing hull row into per-patch quantities with the same totals (one plank and 30 nails × 3, as in the Laboratory's public PF-L04 rules), removing `seaworthy`, and adding the bound and equivalence. The duration notes are project prose. No new external source material.
- The catalog release hold is unchanged; this is flagged for the provenance reviewer.

## Unresolved blockers and next action

- Independent re-evaluation (PF-L05) needs the hull-progress observation semantics frozen on the Laboratory side.
- The 1,441-case post-start SIM-006 comparison is still not rerun (restricted data).

**Recommendation:** WAITING on PF-L05 independent evaluation of `d929b8b`. No further engine work under this pass.
