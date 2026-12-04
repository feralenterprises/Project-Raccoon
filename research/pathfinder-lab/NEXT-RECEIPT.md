# PF-L03 · Independent development replay

- Branch `dev/pathfinder-lab`. Parent of the runner `0ab48a07fd2e06ca080cd6b2886b7770394fd57b`. Runner `422a909745a52a01337cb688ce1c42ed5e12739e`.
- The expanded public cohort and its oracle run from lab `0a4aed85ed6a54a28b1d3a451c6703f356afd038` against engine `996d576fcf1c6695ef3059053b512123a2375889`. The build script, runtime source, catalog and action-model inputs match the exact imported PF-01d commit `66073b0455d5e8ac19c90ecf1591369ff09325b0` byte for byte.
- Changed paths are `research/pathfinder-lab/verify_development.py`, `README.md` and this receipt. The runner builds from Git and excludes private inputs. The frozen cohort and oracle are carried forward by exact Git pins.

## Actual verification

| Check | Result |
| --- | --- |
| Fresh build | Corretto `11.0.33.1+1-LTS`, Python 3.12.16, UTF-8 |
| Public cohort | 191 cases, 171 feasible unfinished, 137 completions |
| Independent replay | All 191 witnesses and traces replay exactly |
| PF-L02 comparison | Exact byte match for the regenerated development trace |
| Engine behavior | 18 world-rule blocks, 12 false READY offers, 48 deadlock observations, 0 false COMPLETE, 0 transport errors |
| World coverage | 35 fixture-capability blocks, 434 background-spend coverage differences, 0 unmapped stops |
| Lab unit tests | 26 passed under `python3 -O` |
| Pin refusal checks | A moving engine ref and a mismatched Java runtime were rejected before output was created |
| Blind holdout and restricted inputs | Outside this run |

Two fresh builds produced the same development trace digest. The fresh runner reproduced the known F2P plank ordering and post-Elvarg access failures. The 48 deadlock observations include cases limited by fixture coverage. DS1 qualification remains open.

The [existing engine CI run](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47241343145) at the exact engine SHA failed before executing the Java suites. Its `LC_ALL=C` environment selected US-ASCII for compilation and failed on Unicode source in `Interface.java`. The same failure was independently observed during runner setup. The lab runner builds with UTF-8 and consumes the engine's build script without duplicating the engine suites. This pass did not rerun the restricted G02 check or the full engine suites.

## Digests and dependency

- Public cohort SHA-256 `c7f1e4c03b533eda213ce95d34113cd10600ddeb5ba45fe8dc08a484b3afa466`. Catalog `cc163aae4f0c72c586f4c939958862a17641c0c8acea6bfaaf3455a54573da67`. Action model `6afb846e87c19098993eea51e25f8e0126a9bf01bd6dbc87d06f533704623e1f`.
- New JAR SHA-256 `cd37a5226c3ee7810ea7f70c8b49547817343a22dfe1ed25a4a5687465a54204`. Regenerated trace SHA-256 `c42d5c39dd059556f0ffb605749557e9f009beed3ec8c1845825d0a969a4ccd4`.
- Next comparison depends on a new exact PF-E02 candidate. Run the same [development verifier](README.md#repeat-the-pinned-pf-l02-development-baseline) before any separate gate review.
