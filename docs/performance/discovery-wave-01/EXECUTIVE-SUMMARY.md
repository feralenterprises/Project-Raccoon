# Operation Lean Raccoon — Discovery Wave 01

Baseline [`a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`](https://github.com/feralenterprises/Project-Raccoon/commit/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc), pinned from `test/r02-windows-playtest`. Evidence starts at [#123](https://github.com/feralenterprises/Project-Raccoon/issues/123).


The largest verified source of delay is Swing updating previously opened pages that the player cannot see. Boss Chronicle is the largest equivalent-refresh contributor in the mounted probe. Pathfinder adds synchronous goal planning alongside duplicate rendering, and cold hybrid planning still delays results through a separate worker path. This branch contains discovery evidence and diagnostics only.

| Priority | Finding | Evidence |
| --- | --- | --- |
| 1 | PERF-F001 Hidden presentation fan-out | 156.8 ms median / 217.8 ms p95 per equivalent revision with all pages visited and Home selected. Mean allocation 64.8 MiB per revision in that lean offscreen run. |
| 2 | PERF-F002 Boss Chronicle | 63 component additions and 63 removals per equivalent revision. Leaving Chronicle unmounted cut the equivalent-series median to 10.7 ms and average allocation to 1.20 MiB. JFR supports repeated icon scaling as a major contributor. |
| 3 | PERF-F003 Pathfinder | Issue #123 cold first open 520–637 ms. XP changes rebuild twice; confirmed again in mounted Wave 01. |
| 4 | PERF-F004 Best in Bank | Cold Zulrah hybrid 2.54 seconds and cached 2.4 ms. Controlled churn reached 3.26 seconds, measured separately from the UI. |
| 5 | PERF-F006 Shared persistence FIFO | A held worker queued 80 whole base saves from 80 carrying changes. The stress run completed 2,858 persistence operations with no integrity violation; routine Windows backlog remains unknown. |

Severity: High 5, Medium 13, Low 3. Verification: VERIFIED 6, SOURCE CONFIRMED 7, SUSPECTED 1, NOT REPRODUCED 4, ENVIRONMENT BLOCKED 3.

Start with narrow Chronicle rendering and hidden-route catch-up, then remove duplicate Pathfinder planning/rendering in coordination with its owner. Independently, coalesce base persistence and reuse unchanged bank slices. Profile planner cancellation and native tab work with controlled evidence before changing timing. Read [Correction candidates](CORRECTION-CANDIDATES.md) for ordering, dependencies and regression gates.

The Wave 01 build and tests were Linux offscreen and pinned to Java 11. Signed-in native frame pacing, exact game focus/popup behavior, enabled/disabled CPU and long-session retained client heap require Windows. The same-account reconnect and navigation cleanup passed in the synthetic probe. The protected live Home Dashboard did not rebuild during steady snapshot updates. Idle PLAY planner did not run the dormant all-boss sweep.

## Package index

| Evidence | Design and follow-up |
| --- | --- |
| [Finding registry](FINDING-REGISTRY.md) | [Account intelligence map](ACCOUNT-INTELLIGENCE-MAP.md) |
| [Measured baselines](MEASURED-BASELINES.md) | [Event dependency map](EVENT-DEPENDENCY-MAP.md) |
| [Reproduction guide](REPRODUCTION-GUIDE.md) | [Panel refresh matrix](PANEL-REFRESH-MATRIX.md) |
| [Discovery coverage](DISCOVERY-COVERAGE.md) | [Threading map](THREADING-MAP.md) |
| [Raw receipts](raw/) | [Background worker map](BACKGROUND-WORKER-MAP.md) |
| [Diagnostic source](harness/) | [Cache ownership map](CACHE-OWNERSHIP-MAP.md) |
| [Windows validation plan](WINDOWS-VALIDATION-PLAN.md) | [Correction candidates](CORRECTION-CANDIDATES.md) |
