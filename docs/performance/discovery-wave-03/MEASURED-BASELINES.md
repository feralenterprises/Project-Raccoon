# Measured baselines

Production measurements use Windows playtest source `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc` in Linux, with pinned Java 11 and verified frozen/lane inputs. The baseline build uses RuneLite 1.13.8. Native seam tests are signature doubles. The exact control surface is in the reproduction guide.

| Receipt | Samples and metric definition |
|---|---|
| [retention.txt](raw/retention.txt) | Three fresh offscreen compositions in one JVM. Each loads 14 routes over three navigation rounds, eight changed XP revisions, ~1 s idle, then swaps scope and disposes. Live heap estimates after controlled GC. Weak references plus actual listener count. |
| [assets.txt](raw/assets.txt) | Four series of 12 equivalent revisions, authenticated frozen art, repeated authentic bookends. Median and nearest-rank p95 of EDT wall, thread CPU, cumulative allocated bytes per publication and JVM GC count delta. 12 separate width/scale combinations, eight paints each. |
| [persistence.txt](raw/persistence.txt) | 60 pending restore callbacks in each of two paths, held via latch. Post-GC store series at 10, 40, 100 keys. Two 4,096-entry receipt traces; EDT call timing and actual disposable file size. |
| [bank.txt](raw/bank.txt) | 161 signed API fixture assertions, then warmup, 1,000 stable, 1,000 equivalent preparations, one quantity change and 1,000 closed refreshes. Wall mean plus worker simulation allocated bytes and counted calls. |
| [icon-variants.txt](raw/icon-variants.txt) | Same key and sequential quantities on one item; backend always returns a shared image to isolate TPT key behavior. |

The two prior packages contain before baselines and their own environments. [Wave 01](../discovery-wave-01/MEASURED-BASELINES.md) · [Wave 02](../discovery-wave-02/MEASURED-BASELINES.md) · [Wave 02 candidate comparison](../discovery-wave-02/PATHFINDER-CANDIDATE-COMPARISON.md)

Live branch provenance: playtest was unchanged at both checks. Wave 03 opened with Pathfinder `d410e2fb4dfba390fcb0155533fe99442848e7a9` (tested separately during Wave 02; original candidate `1ba7c7bb10d59eb4c23fe45512318fb53cd9ed02`). During this audit `dev/pathfinder-native` moved to `0ff20ca7c3c9564443b979d239cbf0068fea251a`. GitHub shows divergence (12 ahead, 62 behind) from the earlier tip, and its side of the merge base includes bank custody, trust, AccountStore/HostLifecycle, plugin and evidence adapter changes. This is a read-only GitHub comparison. Benchmarks and prior queue findings cannot be carried over to that head without rerunning there. [GitHub comparison](https://github.com/feralenterprises/Project-Raccoon/compare/d410e2fb4dfba390fcb0155533fe99442848e7a9...0ff20ca7c3c9564443b979d239cbf0068fea251a)

A second JVM run recompiled and executed all five published harness modes. The counts, cache slopes and per-publication allocation reproduced. Elapsed times varied, including a 54.591 ms first idle-window EDT sample at 1.081 s and much lower subsequent idle readings. EDT quiet-window occupancy is not a whole-process idle baseline. [Repeat receipts](raw/repeat/)
