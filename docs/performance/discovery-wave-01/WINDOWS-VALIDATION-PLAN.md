# Signed-in Windows validation plan

Use an exact audited or candidate build in an isolated playtest profile. Record JVM, RuneLite version, SHA, graphics mode, UI scaling, sidebar width, hardware, Windows version and profile setting changes. Keep instrumentation configured consistently across runs. Record only opaque counter evidence. Test with TPT disabled and enabled where comparable, using a matched account and scripted human action cadence. Report sequences with at least three independent runs where practical, with warmup, sample count, p50, p95, max and classification. Use actual frame events for frame pacing; a repaint request is not frame time.

| Scenario | What to measure |
| --- | --- |
| Login screen and initial login | Startup thread spans, duplicate package reads, client collector starts, read/restore publications, first interactive paint and worker queues. |
| Stable authenticated idle | Enabled/disabled CPU on client, EDT and worker threads, allocation/GC, idle timer/event frequency, approximate frame pacing. Sample shown Home, after all routes visited, and with plugin sidebar closed. |
| Sustained XP at fixed level, then level-up | Capture event count, normalization, snapshot revisions, panel refresh and repaint counts. Verify Home rule, Chronicle row identity, Pathfinder XP-dependent progress and combat no-op. |
| Rapid route visits and open menus | Open menus in Pathfinder and the header, Quests search, and check scroll on Chronicle/Files/Bank. Track opener identity, current route, focus owner and viewport positions after unrelated evidence updates. |
| Gear swap and ongoing plan | With game focused, equip/wear while Best in Bank is pending. Count all plan submissions/cancellations and ready callbacks, preserve game chat and keyboard input, and separately test deliberate user focus actions. |
| Inventory, large bank and tabs | Record bank witness ticks, normalized copy sizes, native candidate counts, config writes and redraws while unchanged, then withdraw/deposit or change a plan. Include both bank header and rail placement. |
| Hop and switch accounts | Record raw phase/binding events, first valid state, route retention for same account, intentional Home on a different account, source-specific restore counts, listener counts and old work cancellation. |
| Extended session and close | For a representative multi-hour run, take warm and periodic heap/class histograms after comparable quiet/GC checkpoints. Compare retained roots, cache cardinality, queue depth and p95 latency. End with one controlled shutdown while writes are pending and verify terminal receipts. |

Use JFR or equivalent plugin-scoped markers with started/finished action times and the existing EDT watchdog. Capture client thread time separately from app CPU, active allocations separately from retained heap, and synchronized blocking separately from computation. Repeat a baseline without profiling overhead for comparison. The old dormant all-boss sweep benchmark is excluded from active idle results. Keep issue #123 open until independently accepted candidate and native receipts exist.
