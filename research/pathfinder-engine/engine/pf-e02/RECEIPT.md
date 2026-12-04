# PF-E02 receipt · engine lane (Claude)

Assignment: `engineering/PATHFINDER.md` at `engineering/queue@985616de996f3c390d8caaa829c9ff4432c79182`. Branch `dev/pathfinder-engine`. Base at claim `4bad89ddd70b7cb8de7a7e4b174505732c603521`. No change to `main`, the canonical playtest or another lane's branch. The coordinator reconciles this receipt; the engine lane does not edit `engineering/queue`.

## Commits

| SHA | Content |
|---|---|
| `edd3e65` … `66073b0` | 12 imported engine commits, ENGINE-001 → PF-01d, with `Original-Commit` trailers (`IMPORT.md`) |
| `996d576` | Import provenance and publication record; public-tree G02 handling; pinned Temurin 11 workflow |
| `96f07a6` | PF-E02 red: 9 of 10 `PFE02` checks fail on the imported PF-01d head |
| `c446ae4` | PF-E02 green: ship purchase vs repair, F2P sawmill after purchase, Crandor transport after failure |
| `5e31084` | Laboratory development cross-check results and this receipt |
| `89f2b12` | javac `-encoding UTF-8` (the pinned Temurin 11 gate was red on `c446ae4`/`5e31084`; source unchanged) |

Interface version unchanged: `pathfinder.interface/1`. Catalog `8e09edadef10377cb05330f21318cd2024b779e13e3a6eb887e1c687cba7d96d`. Action model `2dd3490d884260ae3478f79ce7980083e9993f91912f3e62d21b97aa6e59004c`.

## Changed paths

`research/pathfinder-engine/engine/**` (import, then `src/main/java/pf/{Catalog,Ledger,Interface}.java`, the catalog generator and regenerated `data/`, tests, goldens and `pf-e02/`) and `.github/workflows/pathfinder-engine.yml`.

## Verification actually run (`pf-e02/*.log`)

OpenJDK 21.0.13 with `--release 11` (class major 55): 55 engine, 9 structural, 17 planner, 42 ledger, 12 PF-01, 21 PF-01d interface, 20 PF-01d route (744 closed loops), 10 PF-E02. Guard: G01 passes in the public tree; G02 is UNAVAILABLE there and PASS with the private evaluator copy (`guard-private.log`). Adapter 21 OK; interface conformance 7 OK. DS1 reference `3099aceb`: 56/56 with the expected membership red (`reference.log`). Laboratory development cross-check: see `labcheck/RESULTS.md` (completions 137 → 154 of 171, false READY 12 → 0).

## Blockers and open items

- **Pinned Java 11 hosted gate: green at `89f2b12`** ([run 47247546753](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47247546753), Temurin-11.0.33+10, `LC_ALL=C`). It runs all engine suites (G02 UNAVAILABLE by design), adapter 21, interface conformance 7, and the DS1 reference 56/56 with the expected red and an identical comparison log. Earlier runs were red at `996d576`, `c446ae4` and `5e31084` on the source-encoding defect (fixed in `89f2b12`). Push-triggered runs start after a delay of several minutes; the draft carrier PR #76 was unnecessary and is closed.
- **Laboratory coverage:** the new observation cells and action IDs need the Laboratory's adoption before an official evaluation (requests in `labcheck/RESULTS.md`).
- **Not rerun:** the PF-01 post-start comparison over 1,441 SIM-006 requests needs the FL-SIM-006 histories, which are restricted evaluator material.
- **Post-start frames without the new cells** now ask for `stage:ds1:ship-bought` or `state:ds1:*` instead of assuming them. This is sound but less permissive for older frame producers. The immediate local offers (for example Melzar) are unaffected.
- **Owner review flag:** the publication of project-normalized catalog facts (`IMPORT.md`).

## License and publication exclusions

Seven FL-SIM-006 evaluator files, absent from all public history (`IMPORT.md`, `IMPORT-EXCLUDED.sha256`). Not imported in any form: private archives, compiled jars, SIM histories, donor payloads, artwork, account data, holdout material.
