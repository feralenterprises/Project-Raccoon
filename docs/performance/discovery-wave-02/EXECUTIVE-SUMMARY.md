# Operation Lean Raccoon — Discovery Wave 02

Windows playtest [a58a996](https://github.com/feralenterprises/Project-Raccoon/commit/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc) · Pathfinder development [1ba7c7b](https://github.com/feralenterprises/Project-Raccoon/commit/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02) · Wave 01 [7438b7b](https://github.com/feralenterprises/Project-Raccoon/commit/7438b7b2b52045cb6bdd2503293faeecb45c981d)

**The biggest avoidable solve was a coin-only change to bank stock.** It produced the same Zulrah hybrid outcome, but invalidated prepared and selection work and consumed another 1.87 seconds and about 695 MiB of transient allocation. Large hybrid cost itself is distinct, at 9.35–10.02 seconds on the 1,400-type fixture. JFR attribution points mainly to Gear Lab combat evaluation.

| Highest-impact discovery | Evidence |
| --- | --- |
| Coin-only stock invalidation | **1,869 ms** and **695 MiB**, matching verdict, gear and inventory output after recalculation. PERF-F022. |
| Large hybrid solve and supersession | **9.35–10.02 s**, **2.27–2.33 GiB** allocated. A started obsolete solve delayed the latest request to **1.03 s**, with zero older callbacks in the burst. PERF-F004 supplement. |
| Candidate async work queues duplicates | Held worker accumulated **500** pending requests; only the final goal delivered after release. Initial model still blocked EDT for **538 ms**. PERF-F024 / F003 supplement. |
| Repeated ownership normalization | A fresh merge on the same 1,400-type observation allocated **156 KiB** per call. PERF-F023. |
| Large Pathfinder planning and layout | Grandmaster planner allocated **22.3–24.3 MiB** per run across baseline and candidate, plus separate map-model work. PERF-F027. |

**Nine new findings, four existing findings supplemented.** New severity counts are 2 high, 4 medium and 3 low. Status counts are 5 verified, 1 source confirmed, 1 suspected and 2 not reproduced. No production code changed. Candidate planner/map suites passed **99 + 42** checks and the focused combat regression run passed **24** tests. Fulfilled equivalent warm combat calls completed with zero further solver invocations. Real Windows game/client timing, long-session retained memory, and live planner/authority results are still unmeasured.

## Package index

| Evidence | Maps and follow-up |
| --- | --- |
| [Finding registry](FINDING-REGISTRY.md) | [Outfitter computation](OUTFITTER-COMPUTATION-MAP.md) |
| [Scaling benchmarks](SCALING-BENCHMARKS.md) | [Pathfinder computation](PATHFINDER-COMPUTATION-MAP.md) |
| [Measured baselines](MEASURED-BASELINES.md) | [Shared computation](SHARED-COMPUTATION-MAP.md) |
| [Reproduction guide](REPRODUCTION-GUIDE.md) | [Cache invalidation](CACHE-INVALIDATION-MATRIX.md) |
| [Pathfinder candidate comparison](PATHFINDER-CANDIDATE-COMPARISON.md) | [Calculation dependencies](CALCULATION-DEPENDENCY-MATRIX.md) |
| [Discovery coverage](DISCOVERY-COVERAGE.md) | [Correction candidates](CORRECTION-CANDIDATES.md) |
| [Raw evidence](raw/) | [Diagnostic harnesses](harness/) |
