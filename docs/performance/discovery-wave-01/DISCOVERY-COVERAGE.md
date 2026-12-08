# Discovery coverage and limits

| Package | Completed investigation | Remaining evidence |
| --- | --- | --- |
| PERF-D01 Central Intelligence | Traced collectors, base/bridge/history stores, authenticated scope, data semantics, bank/carry copies, projection, comparison, serialization and cache authority. Tested live scope and persistence. | Native event-fan-out frequencies, slow-Windows-store backlog, slice versioning design review. |
| PERF-D02 UI Refresh | Examined all 14 route factories, separate PLAY/preview Home and Settings, and Objectives tab/Activity board. Recorded mounted page effects and owner symptoms. | Displayable popup/scroll/focus measurements, Objectives with a populated real board, modal/detail states and alternate layouts. |
| PERF-D03 Threading | Mapped EDT/client/worker ownership and JFR attribution. Measured EDT wall/CPU and allocations, worker persistence regression, bounded observer tick and prior planner. | Actual RuneLite render/client thread instrumentation, Windows lock/disk durations, per-thread GC and GPU frame pacing. |
| PERF-D06 Hidden activity | Proved hidden route mutation and Chronicle ablation; traced timers, feed and worker lifetime. | Native peer/sidebar-collapsed timer activity, render suppression and after-GC retention. |
| PERF-D09 Subscriptions | Inventoried runtime listeners and forwarding, checked scope/disposal and 280 cached route visits. | EventBus registration counts across repeated native plugin start/stop and exact user event arrival frequency. |
| PERF-D13 Queues | Traced planner, shared persistence, diagnostic, archive and art work. Fault-injected FIFO and exercised native observer/persistence suites. | Actual native queue high-water marks and stale solver execution time. |

| Mandatory scenario | Receipt |
| --- | --- |
| Logged out | Source traced guards; isolated planner no-evidence and real advisor idle checks. Whole client signed-out background measurement remains unavailable. |
| Initial login | Verified package load, first scope mount and account observation/authentication test doubles. No signed-in login CPU measurement. |
| Stable idle | 12-second advisor CPU/allocation sample from #123; no whole-client enabled/disabled A/B. |
| XP-only and equivalent snapshots | 30 per fixture scenario in Wave 01 plus issue #123 probes; mounted, cold and lean comparisons. |
| Equipment and inventory changes | Alternating synthetic inputs, 30 each, and store backlog trial. Native focus remains blocked. |
| Bank opening | Source and existing bank capture regression distinguish stable witnesses and false evidence. No native opening timing. |
| Bank unchanged / changed / large | Equivalent and changed UI series, #123 1,400-item interactions and allocation. Real Bank Tags polling/scale timing remains blocked. |
| Hidden panels and rapid navigation | All 14 mounted, structural/repaint requests counted and Chronicle ablated. Twenty cycles, stable listener and mount counts. |
| World hopping | Source trace and same-account synthetic reconnect. Actual world-hop lifecycle, animation and script timing require signed-in native client. |
| Account switching | A to B synthetic route/scope with cleanup, existing native observer doubles and persistence stress. Actual game session unavailable. |
| Extended session and A/B | Persistence stress exercised concurrent stores, prolonged writer/reader, process and account switching scenarios. No multi-hour retained-client-heap or plugin-disabled baseline. |

No native foreground Windows session was available. Case gaps remain visible in the permanent registry and Windows plan. This wave introduced no production corrections.
