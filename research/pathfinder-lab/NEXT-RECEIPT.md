# PF-L06 · Independent DS1 qualification receipt

**Execution BLOCKED. Qualification recommendation INDETERMINATE.**

The assigned branch is `dev/pathfinder-lab`. Lab base and executable oracle/scoring source is `8af2f9a52aee534c2ffacb559aea5c6aa2616204`. The project-owned [gate manifest](https://github.com/feralenterprises/Project-Raccoon/blob/37ed8164dcd11cf1c6a3ccb57a14d8e891c4eedf/research/pathfinder-lab/PF-L06-GATE.md) was committed at `37ed8164dcd11cf1c6a3ccb57a14d8e891c4eedf` before preflight execution and before any restricted outcome access. Its exact candidate is `d929b8b240188fc76df0287921bd1cfe5dacbef7`; reference is `e01947624e43a96003d3d47158ec46a681da062b`. The gate contains both catalog and both action-model digests, original scoring definitions, budget, invariants and custody requirements. The two changed paths for this pass are the gate and this receipt.

## Verification actually performed

- Checked the exact engine source revisions. All four catalog/action-model digests matched the gate both in tracked source and when read back from the rebuilt JARs.
- Built both engines with Amazon Corretto `11.0.33.1+1-LTS`, release 11, C locale and frozen JVM flags. The public Java suites passed on both pins. Each matched its seven public plan goldens and passed ten ship/transport checks. The R1 pin passed 14 focused hull checks. In-process public route checks passed in both arms. Restricted PF1D-G02 remained unavailable in both.
- Ran `LC_ALL=C python3 -O -m unittest discover -s research/pathfinder-lab` on Python 3.12.16. All 40 lab tests passed.
- No restricted fixture, seed, outcome or trace was opened. No paired qualification run or fresh matched development run was started. No qualification denominator or outcome metrics are recorded.

## Dependency and recommendation

No coordinator-authorized, independently controlled and genuinely unopened holdout with evaluator-local bytes, custody confirmation and unchanged qualification rules was available. The older dated holdout identified in metadata has already been reported and is ineligible for fresh blind evidence. The required dependency is a private handoff from the independent custodian, confirming the unopened bundle and associated frozen rules for the pinned evaluator. Restricted G02 inputs also remained unavailable.

The [prior PF-L05 receipt](https://github.com/feralenterprises/Project-Raccoon/blob/8af2f9a52aee534c2ffacb559aea5c6aa2616204/research/pathfinder-lab/NEXT-RECEIPT.md) remains development evidence: 155/171 feasible unfinished cases completed by R1 versus 154/171 by the reference, with all prior completions retained. It reports residual fixture-limited repeat stops, one suppressed legal stochastic retry after restored access, and an indeterminate missing-hammer witness. These remain open framework risks and do not substitute for qualification. Resume only with the private custody and gate prerequisites verified. PF-E03 and PF-N01 remain gated; the coordinator owns any decision to advance.

No engine, canonical playtest, main or shared queue edits. No restricted materials, private digests or binaries published. ACT-01 remains in PR #78 for separate review.
