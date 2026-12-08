# Measured baselines

Linux 6.18.64, Temurin 11.0.33, Gradle 8.10, pinned RuneLite 1.13.8. The new probe used a capped 768 MiB heap, ActiveProcessorCount=2, one EDT and the verified package inputs. The fixture contains 1,401 bank item types including coins. This probe drives 30 increasing revisions per series and supplies synthetic current worn/inventory/skills evidence. It omits native EventBus, network, signed-in gameplay, real client sprites, and window paint. The counts run attaches recursive container listeners and instruments RepaintManager calls. Lean retains RepaintManager counting and removes the recursive listeners. The JFR run adds profile overhead. These runs use separate JVMs and share an executor, so timings are comparative rather than a native performance budget.

| Series | Median ms | P95 ms | Max ms | EDT CPU ms total | EDT KiB/revision |
| --- | ---: | ---: | ---: | ---: | ---: |
| Home only, equivalent, counts | 0.003 | 0.005 | 0.034 | 0.59 | 0.1 |
| All routes visited, equivalent, counts | 149.074 | 173.906 | 176.320 | 4,207 | 66,466 |
| All routes visited, XP, counts | 313.299 | 411.355 | 415.201 | 7,509 | 89,367 |
| All routes visited, equipment, counts | 170.335 | 194.738 | 224.153 | 4,995 | 88,727 |
| All routes visited, inventory, counts | 172.921 | 219.875 | 251.067 | 5,009 | 87,687 |
| All routes visited, changed bank, counts | 198.010 | 341.198 | 510.749 | 6,181 | 88,433 |
| All routes visited, equivalent, lean | 156.778 | 217.783 | 308.281 | 4,891 | 66,386 |
| All routes visited, XP, lean | 197.940 | 221.037 | 226.842 | 5,781 | 89,848 |
| Chronicle unmounted, equivalent | 10.693 | 24.613 | 34.061 | 326 | 1,230 |
| Chronicle unmounted, XP | 56.872 | 236.706 | 252.629 | 2,412 | 24,767 |

Totals include the batch loop, timing/array work and listener instrumentation where enabled. Wall timing samples surround FixtureDispatcher publication, after snapshots are built. JFR lean equivalent median 169.134 ms and XP median 345.535 ms. Run-to-run variance is particularly high for XP and cannot be assigned solely to instrumentation. No threshold or Windows projection is inferred.

The equivalent measured series delivered 30 publications. With all pages visited, it caused 93,180 dirty-region requests and 300 invalidation requests, versus 18,690 and 270 with Chronicle unmounted. Dirty-region calls are requests, not completed paints. The structural probe counted 1,890 additions and removals in Chronicle, 180 in Capture, 120 each in Friends and XP Stash, 90 in Files, 60 each in Activity, Quests and Tools, and 30 in Pathfinder. Live Home, Bank Memory, default Outfitter, Bounties and Settings added none under equivalent inputs. There were zero listener failures.

JFR attribution for the lean fixture run found 1,079 EDT execution samples, 869 with ChroniclePanel.renderRows and 847 with CombatUi.icon on stack. Of 14,529 EDT new-TLAB allocation records, 11,677 contained ChroniclePanel.renderRows and 11,547 contained CombatUi.icon. Counts overlap and are stack-sampling evidence, not exact method call counts or retained heap. JFR recorded no EDT JavaMonitorWait in this isolated fixture; game/client, slow disk and popup monitors were not present. See [sanitized stack summary](raw/jfr-stacks.txt).

The first verified package+lane load was 4.23–4.96 s across ordinary runs. First factory timings in the counts run include 361 ms Pathfinder, 304 ms Chronicle, 136 ms Outfitter, 48 ms Bank Memory. These are startup measurements under different instrumentation than #123 and do not include rendered first paint.

With a held account worker, 80 alternating carry updates queued 80 disk writes that completed after release. This is an induced backlog. The repository's independent persistence suite ran 2,858 operations, 2,258 accepted worker submissions and zero failures or integrity violations at stress scale 1. The native observer's synthetic 500-row kill-log tick test measured 1.405 ms p95 and 1.640 ms max, with at most 12 quest scripts per tick. Bounded atomic replacement checks reported EDT close at 0 ms and six permanently refused writes draining in 907 ms. These durations do not define a native CPU budget.

| Comparable #123 finding | Prior baseline on the same SHA |
| --- | --- |
| Pathfinder cold and XP | 520–637 ms cold, 16.0–20.5 ms p95 for XP-only, 2.56–2.70 MiB per update, two sidebar replacements per changed fixture revision. |
| Best in Bank advisor and worker | 2.54 s cold Zulrah / 2.4 ms cached, 174 ms uncached Vorkath, 3.26 s direct worker under deliberate evidence churn. |
| Active planner idle | Zero plans, 10 ms CPU and less than 0.01 MiB allocated in 12 seconds. Donor preload isolation is separately labeled in the raw logs. |
| Snapshot materialization | 519.3 KiB per 1,400-item observation versus 8 KiB without, 0.322 ms p95. |
| Offscreen Bank Memory | 1,400 items at 2×. 197 ms initial paint, 49–64 ms warm, 4 ms for five unchanged publications and zero row rebuilds. |

Raw logs are in [raw](raw/). Current verification also includes 241 observation checks, 92 history-replace checks (16 cases), six stress harness self-tests. #123 results retained as baseline evidence include 641 frozen-package host checks, 140 live glue checks on doubles, 744 combat tests and 22 Bank Memory performance interactions.
