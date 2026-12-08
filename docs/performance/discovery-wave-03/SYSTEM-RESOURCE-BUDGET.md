# Whole-system resource budget

Start, idle and burst measurements are scoped to their fixtures. Blank native comparisons must be collected as paired runs of the same RuneLite build, profile settings and workload.

| Scenario | Available evidence | Native incremental budget status |
|---|---|---|
| TPT disabled | No matched client | Blocked. Required denominator for CPU, heap, GC, disk, bandwidth and frame pacing. |
| TPT enabled, signed out | Profile-neutral by source. Package verify 3.07–3.20 s and lane load 1.28 s measured separately offscreen. | Signed-out CPU, network and time to first native UI pending. |
| Enabled idle / Home visible | All routes retained after navigation, one-second quiescent sample 0.175–0.530 ms EDT CPU and 0.2–0.3 KiB EDT allocation. Changed XP batch 87.0–89.3 MiB EDT allocation per publication with hidden pages mounted. | Whole JVM/worker/client thread and Home-only increment pending. Wave 01 has separate Home-only publication receipt. |
| Chronicle visible | Equivalent redraw publication 155–160 ms median, ~63.7 MiB/op, and 13 GC count increments over 12 per authentic series. Raster paint at 1× 2.36–4.30 ms median in software. | Actual visible refresh frequency, clipping, frame pacing and thread competition pending. |
| Pathfinder visible | First candidate constructor 538 ms with worker parked in Wave 02. Separate baseline planning/model timings and 500-call worker stress. | Latest candidate and live mount, collapse and repeated goal response pending. |
| Bank Memory visible / native bank open | Native Bank Tags stub stable call 0.138 ms average, 39,122 B/call, no writes/redraws. Panel refresh evidence in Wave 01. | Bank window and Bank Memory costs are separate and both need paired timings. |
| Best in Bank calculating | 9.35–10.02 s, 2.27–2.33 GiB cumulative for large synthetic hybrid. 32 superseding requests ran two solves and delivered one callback. | Client occupancies, exact obsolete active cost and frame effects pending. |
| All routes previously visited | ~83.5 MiB aggregate post-GC, ~74.9 MiB after shell dispose with inputs held. | Incremental RuneLite heap and named-worker inventory pending. |
| Sidebar collapsed | Offscreen Home with hidden previously visited pages proves retained listeners can consume publications. | Actual collapsed hierarchy and repaint gating pending. |
| Sustained gameplay | No opportunity to run the required signed-in session. Tested XP bursts and synthetic bank, store and compute workloads. | Multi-hour peak RSS, steady post-GC trend, GC pauses, file I/O, network and frame tail distributions pending. |

Queue budgets distinguish replaceable base writes, reliable append/session receipts, the latest solver request and mandatory liveness. Disk evidence includes 4,096 file receipts at 249,856 bytes and 100 synthetic saved accounts at 1,280,900 bytes. Socket bytes, native client-thread occupancy, actual Windows queue depths and total process delta remain unavailable. [Measured baseline](MEASURED-BASELINES.md) · [Windows procedure](WINDOWS-VALIDATION-PLAN.md) · [Proposed budgets](../consolidation/PERFORMANCE-REGRESSION-CONTRACT.md)

Repeat replay preserved ~0.2 KiB EDT allocation per idle window, but the first idle-window EDT CPU was 54.591 ms (~1.081 s wall) followed by 0.141 and 0.193 ms. Use steady, repeated settling windows before proposing a numerical idle CPU gate. [Repeat receipt](raw/repeat/retention.txt)
