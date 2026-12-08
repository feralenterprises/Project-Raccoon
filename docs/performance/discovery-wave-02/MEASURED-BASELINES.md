# Measurement baseline and limits

Windows playtest [a58a996](https://github.com/feralenterprises/Project-Raccoon/commit/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc) · Pathfinder development [1ba7c7b](https://github.com/feralenterprises/Project-Raccoon/commit/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02) · Wave 01 [7438b7b](https://github.com/feralenterprises/Project-Raccoon/commit/7438b7b2b52045cb6bdd2503293faeecb45c981d)

| Evidence | Environment and instrumentation |
| --- | --- |
| Combat | Linux, Temurin 11.0.33, Gradle 8.10, RuneLite 1.13.8 runtime dependencies, two active processor cap and 768 MiB max heap. Timers enclose worker request through callback, separate from EDT widget work. Cold means absent prepared result; cases run sequentially in a warm shared JVM except campaign first request. CPU and allocation use ThreadMXBean for caller/worker. |
| Combat JFR | Separate JFR profile run for 1,400-type Zulrah. Execution and allocation sampling identify stack involvement; counts overlap. Notes and summary contain no account or local path information. |
| Pathfinder | Same Java/CPU cap/heap, independent JVMs on exact playtest and development application sources. Direct planner and map stages include no native UI drawing. A synthetic account with level 50 skills drives set goals and changes. Historical/unknown/completed-prerequisite variants are explicit. |
| Shared engines | ObjectiveBook.observe and XP Stash arithmetic run with synthetic archives/stock and verified lane assets. The Bank Memory, native tabs, Activity and Chronicle end-to-end evidence stays at its Wave 01 scope. No substitute signed-in timings. |
| Data integrity | Combat verified generation and ready object identity; coin-only compared verdict/gear/inventory; Pathfinder compared repeated maps for deterministic equivalence within SHA; objectives retained the same book on replay; XP Stash held equal totals. No new damage/strategy accuracy claim is inferred from timing tests. |
| Scope | All wall times are local offscreen Linux diagnostics. Allocations include transient objects. Worker CPU excludes some JVM system cost and is not client frame occupancy. Cancellation of an active solve, client thread occupancy, heap retention and realistic cache rates require native observations. |

Focused combat regression passed 24 tests across scheduling, recovery, hybrid transitions and hybrid execution. Candidate application source was checked against 991 pinned Git blobs outside the research tree.

See the [scaling tables](SCALING-BENCHMARKS.md), [candidate comparison](PATHFINDER-CANDIDATE-COMPARISON.md) and [raw receipts](raw/). Queue depth is measured only in the held candidate Pathfinder probe; combat invocation and callback totals do not prove maximum queue depth. Neither setup establishes a production latency ceiling.
