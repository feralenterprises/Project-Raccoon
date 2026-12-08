# Calculation scaling

## Best in Bank worker

| Encounter / style / bank types / focus / swap cap | Wall ms | Worker CPU ms | Caller + worker allocated MiB | Verdict |
| --- | ---: | ---: | ---: | --- |
| Vorkath/ranged/100/DPS/limit=4 | 552.8 | 453.5 | 52.96 | NOT_READY |
| Zulrah/hybrid/100/BALANCED/limit=4 | 316.6 | 255.2 | 50.87 | NOT_READY |
| Vorkath/ranged/400/DPS/limit=4 | 60.8 | 47.9 | 8.42 | NOT_READY |
| Zulrah/hybrid/400/BALANCED/limit=4 | 1027.5 | 1021.5 | 221.87 | NOT_READY |
| Vorkath/ranged/800/DPS/limit=4 | 98.5 | 97.0 | 15.54 | NOT_READY |
| Zulrah/hybrid/800/BALANCED/limit=4 | 2005.8 | 1986.8 | 697.25 | NOT_READY |
| Vorkath/ranged/1400/DPS/limit=4 | 285.0 | 278.4 | 104.04 | NOT_READY |
| Zulrah/hybrid/1400/BALANCED/limit=4 | 9348.9 | 9136.1 | 2329.43 | NOT_READY |
| Zulrah/hybrid/800/DPS/limit=1 | 793.9 | 769.4 | 288.82 | NOT_READY |
| Grotesque Guardians/hybrid/800/DPS/limit=2 | 1556.2 | 1524.6 | 372.42 | NOT_READY |
| Dagannoth Kings/magic/400/BALANCED/limit=4 | 2037.5 | 2017.4 | 373.36 | NOT_READY |
| Scurrius/melee/100/DPS/limit=4 | 44.6 | 33.6 | 9.27 | VERIFY |

Uncached prepared request, one sample per cell and one JVM with cases run in the order printed. Vorkath 100 includes the first combat request and initialization/JIT, so judge the later 400–1,400 results separately. Total item types grow by adding recognized catalog gear. This changes candidate composition as well as size. Do not infer a universal complexity exponent or a live-bank upper bound. Two ordinary 1,400-item hybrid runs were 9.35 and 10.02 seconds, and a third JFR profile is separate. Cap 1 and cap 4 under DPS use different constraints; neither measurement supports reducing the swap limit as an optimization.

| Isolated case | Result |
| --- | --- |
| Vorkath warm equivalent | All seven calls in each cell hit prepared identity, zero computations, typically 2–3 μs median at the worker boundary. |
| All 12 combat cases warm equivalent | 84/84 identity hits with zero new computations. The separate memo hit counts are deltas recorded in raw logs; total memo lookups unmeasured. |
| 800-type Zulrah, coins only | 1,869 ms, 695 MiB allocated, one recompute with unchanged verdict, gear and inventory output. |
| 800-type Zulrah, gear mutation | 1,269 ms, one computation; a true gear change has legitimate dependencies. |
| 32 mixed rapid requests | 2 computations, 0 earlier callbacks, newest Vorkath callback in 1,028 ms after selection. The discarded solve remained on the worker long enough to delay the newest job. Per-job cancellation timestamp was not instrumented. |
| Wilderness, 800 stock types | Callisto/Venenatis/Vet’ion each returned NOT_AVAILABLE_WILDERNESS in all 100 calls per boss. Mean direct planner policy/reference response was 5.1–7.0 ms. These are restricted paths, with no owned solve authorized. |
| BankEvidence normalization, n=400 per size | 100/400/800/1,400 item types allocated **12.0 / 46.6 / 92.8 / 156.1 KiB per call**, respectively. Means **0.030 / 0.073 / 0.217 / 0.405 ms** include equality to a control output. |
| Pre-Pot shelf, n=50 per size | 0.052–0.108 ms mean across 100–1,400 item types, 12.2–14.7 KiB/op. Repeated shelf item IDs matched. Native widget layout is excluded. |

The JFR worker stack summary for large Zulrah contained 418 execution records. All contained HybridBankPlanner and FeralGearLabBestBank, and 404 contained TptOptimizerBridge. The first application frames frequently included monster attributes, DPS and spell/equipment rules. Counts overlap. This prioritizes search/rule evaluation over ownership map copies as the dominant heavy solve, while still making copy reuse a bounded correction. [Stack summary](raw/combat-jfr-stacks.txt)

## Goal and archive scaling

Desert Treasure II plan size stayed 1,038 nodes from 100 through 1,400 dummy bank item types. Later warm medians on both versions were mostly in the tens of milliseconds. Grandmaster variants at 2,182 and 2,238 nodes used 22.3 and 24.3 MiB per call. Dragon Slayer II had 2,089 and 2,117 nodes with materially different route/candidate work; workload does not scale with node count alone. The direct timing table in [candidate comparison](PATHFINDER-CANDIDATE-COMPARISON.md) separates goal computation and map-model conversion.

With unchanged ObjectiveBook input, 64 active objectives scanned 0, 100 and 1,000 irrelevant archive rows at 0.069, 0.168 and 0.531 ms median. At 100 already-credited relevant rows, 1, 16 and 64 objectives took 0.072, 0.402 and 2.399 ms medians. The growing cost is tied to objective × archive work in this workload. Each run returned the identical book instance.

XP Stash's frozen recipes use chosen skill, source options, work groups, cascading quantities, modifiers and secondaries. Under the 102–1,402 item synthetic series, Fletching grew from 111.7 to 234.3 KiB per calculation and Herblore from 103.2 to 225.8 KiB. Whole-case time was sensitive to warmup/order, with medians under 1.2 ms for all cases. Output XP projections matched within each case. This isolates arithmetic and projection from UI rebuild cost.
