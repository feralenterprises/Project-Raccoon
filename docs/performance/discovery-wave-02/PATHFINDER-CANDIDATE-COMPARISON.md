# Pathfinder candidate comparison

Windows playtest [a58a996](https://github.com/feralenterprises/Project-Raccoon/commit/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc) · Pathfinder development [1ba7c7b](https://github.com/feralenterprises/Project-Raccoon/commit/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02) · Wave 01 [7438b7b](https://github.com/feralenterprises/Project-Raccoon/commit/7438b7b2b52045cb6bdd2503293faeecb45c981d)

Development head is eight commits ahead of playtest. The benchmark was compiled and executed independently against each exact source set. Candidate changes include spellbook observation and snapshot propagation, item-name/training reference resources, planning differences and lazy enrichments, asynchronous rebuilds, and map/sidebar UI changes. Some graphs and completion denominators differ, so times do not compare identical outputs across SHAs.

| Goal, 400-type current stock | Playtest plan median/p95 ms | Playtest plan MiB/op | Playtest map median ms | Dev plan median/p95 ms | Dev plan MiB/op | Dev map median ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| DESERT_TREASURE_II | 36.92 / 102.99 | 7.33 | 15.30 | 31.68 / 79.14 | 7.70 | 7.87 |
| DRAGON_SLAYER_II | 106.53 / 172.80 | 13.46 | 30.38 | 76.64 / 115.13 | 15.25 | 22.49 |
| SONG_OF_THE_ELVES | 8.90 / 60.07 | 2.11 | 1.19 | 5.59 / 10.74 | 2.30 | 1.07 |
| MONKEY_MADNESS_II | 3.56 / 7.91 | 1.28 | 0.88 | 3.55 / 4.62 | 1.43 | 1.12 |
| ARDOUGNE_HARD | 14.94 / 18.76 | 6.33 | 2.83 | 18.62 / 22.98 | 6.97 | 2.73 |
| skill:FIREMAKING:75 | 0.51 / 1.20 | 0.13 | 0.01 | 0.44 / 0.74 | 0.13 | 0.02 |
| GOAL:GRANDMASTER_QUESTS | 45.01 / 100.31 | 22.30 | 7.82 | 51.17 / 106.24 | 24.32 | 8.57 |

Twelve samples after a first/repeated correctness check, per goal and per stage, in one JVM per branch. Planner samples reuse immutable Account input and rebuild graph. Model samples reuse the completed plan and rebuild its UI model without drawing. P95 at n=12 is the largest sample; retain raw samples and JIT ordering when comparing. Knowledge first load was 175.9 ms baseline and 155.4 ms candidate in these runs. Both returned the same Knowledge instance on a repeat. Candidate lazy enrichments are not all included in the initial load.

Candidate preserved latest-result authority in the induced executor test. Initial GoalSession construction on EDT was **538.5 ms while the worker was parked**. The later 500-job burst queued all 500 jobs, used **350.9 ms on EDT** for submission/adaptation and published exactly one latest Dragon Slayer II callback after release (**37.5 ms**). This establishes admission behavior, not an ordinary production event rate. Candidate disposal risk is source evidence and should be checked using an attached account/panel before any fix is accepted. [GoalSession](https://github.com/feralenterprises/Project-Raccoon/blob/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/GoalSession.java#L37-L78) · [GoalSession](https://github.com/feralenterprises/Project-Raccoon/blob/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/GoalSession.java#L94-L169) · [PathfinderPanel](https://github.com/feralenterprises/Project-Raccoon/blob/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/PathfinderPanel.java#L75-L129)

Candidate planner/map suites **99 + 42 passed** locally; original playtest suites **89 + 37 passed** in the issue #123 receipt. Included identities and dependency readiness checks. Branch feature outcomes differ as illustrated in [raw plan receipts](raw/). Numeric Firemaking uses the local fallback in the benchmark; no active external authority or authenticated bank-provider change was benchmarked. Unknown and historical evidence paths are exercised in isolated fixtures, not a signed-in client.

## Development head advanced during discovery

The branch moved from [`1ba7c7b`](https://github.com/feralenterprises/Project-Raccoon/commit/1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02) to [`d410e2f`](https://github.com/feralenterprises/Project-Raccoon/commit/d410e2fb4dfba390fcb0155533fe99442848e7a9) before publication. The two-commit delta touched only GoalPlanner and its test. I ran the same direct suite in a third, separately pinned source tree. Both historical measurements above and the earlier queue receipt retain their original SHA.

| Goal with 400-type stock | Later head median / p95 ms | Allocated KiB/op |
| --- | ---: | ---: |
| Desert Treasure II | 39.03 / 88.21 | 8,162.4 |
| Dragon Slayer II | 54.52 / 125.58 | 15,961.1 |
| All grandmaster quests | 51.61 / 96.70 | 25,286.8 |

The later candidate passed **101 planner and 42 map checks**. Route ordering now places quest items near first use, schedules milestone chapters, and treats items obtained during the quest as informational where appropriate. This changes output semantics, so timing differences do not isolate a single optimization. The new item-order path scans the route for each item to find the first consumer. A reverse dependency index is a candidate only if stage profiling shows that pass is material. GoalSession and executor code did not change in this delta. [Route ordering source](https://github.com/feralenterprises/Project-Raccoon/blob/d410e2fb4dfba390fcb0155533fe99442848e7a9/src/r02/java/com/feralenterprises/raccoon/playtest/r02/pathfinder/goals/GoalPlanner.java#L2212-L2345) · [Raw benchmark](raw/pathfinder-late.txt) · [Test output](raw/pathfinder-late-tests.txt)
