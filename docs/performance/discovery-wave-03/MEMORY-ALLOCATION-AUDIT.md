# Memory allocation audit · PERF-D07

| Workload | Temporary allocation | Retained ownership and interpretation |
|---|---|---|
| Three mount, visit, XP burst, account switch and dispose cycles | About 87.0–89.3 MiB per changed XP publication on the EDT with all routes previously mounted | Legitimate current route state plus equivalent refresh work. Fourteen-route navigation itself did not grow listener counts. |
| Chronicle equivalent publication | About 63.7 MiB with approved images, 2.67 MiB with portraits ablated, 0.71 MiB with portraits and style sprites ablated | A transient Java2D scaling and construction burst. Full image pixels were still in the source fixture during ablation. |
| Large Zulrah hybrid Balanced | 2.27–2.33 GiB cumulative in repeated Wave 02 ordinary runs, across candidate enumeration and scoring | Allocated during a solve, not retained heap. Checkpoints should be timed separately from stale-publication guards. |
| Pathfinder complex goal and repeated choices | Wave 02 separates planner and node conversion; 500 requests while held exercised stale queue structure | Retain active goal/model according to route and scope. Candidate debouncing does not establish queue bounds. |
| Native bank stable and equivalent plan | 39,122 and 45,336 bytes per stub call | Maps, UI lookup and candidate layout allocation. Caller simulation, not game client occupancy. |
| Account snapshots and metadata | Wave 01 XP-only path copies bank maps, and Wave 02 identifies repeated combined holdings | Deduplicate by evidence identity, keep inventory/carry/bank proof and ownership semantics. Cache maps are distinct from durable records. |
| Diagnostics and histories | See persistence receipts and archive scaling in Wave 02 | Synchronous receipt plus separately growing in-memory list. Archive data retained for valid history and objective provenance is legitimate working state. |

Static owners include shared definitions and registries and the history path lock map. Native icon LRU and loaded sprites belong to an asset provider lifetime. Decoded frozen images belong to a package or art cache. Current page graph retention changes with the presentation lifetime; no root path from a heap dump is asserted here. Concurrent queues can retain inputs as well as work. See [retained heap](RETAINED-HEAP-ANALYSIS.md), [startup](STARTUP-LIFECYCLE-MAP.md), [Wave 02 scaling](../discovery-wave-02/SCALING-BENCHMARKS.md) and [raw receipts](raw/).
