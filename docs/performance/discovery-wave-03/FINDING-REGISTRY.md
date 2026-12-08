# Wave 03 permanent finding registry

The [consolidated registry](../consolidation/MASTER-FINDING-REGISTRY.md) preserves every original record. This wave registers two new findings and supplements seven earlier findings. New evidence uses playtest `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`.

## Supplements to existing findings

| ID | Wave 03 evidence | Current classification |
|---|---|---|
| PERF-F002 | Authentic Chronicle equivalent publication 155–160 ms median and about 63.7 MiB allocated. Portrait ablation 10.664 ms and 2.67 MiB, with a further decrease to 4.603 ms when style images are also ablated. Same approved content stays required. [Receipt](raw/assets.txt) | VERIFIED |
| PERF-F007 | With the writer parked, 60 same-scope observations produced 60 delayed publications on release. With an intervening account switch, all 60 were fenced and only the new scope's restore published. [Receipt](raw/persistence.txt) | VERIFIED |
| PERF-F008 | Across 4,096 synthetic caller-side entries each, memory median/p95 6.35/26.64 µs, file 32.89/156.22 µs, file size 249,856 bytes. Single local process and filesystem. [Receipt](raw/persistence.txt) | VERIFIED |
| PERF-F009 | In the mounted native bank signature fixture, stable ticks perform 4 configuration reads and 19 widget lookups per call, allocate 39,122 bytes/call and produce zero mutations, shelf recomputes or redraws. A one-count stock change recomputed the shelf once. [Receipt](raw/bank.txt) | VERIFIED in fixture, native timing pending |
| PERF-F010 | Whole-package verification took 3.07–3.20 s in two process-first probes. Lane load after that took 1.28 s in lifecycle probe. These stages are composite costs and do not isolate time recoverable by eliminating duplicate verification. [Receipt](raw/retention.txt) | SOURCE CONFIRMED |
| PERF-F015 | Three fresh shell compositions each mounted 14 routes, traversed them three times, changed accounts and disposed. After retirement, 13/14 old pages were collected per cycle. One remained reachable after the switch in each cycle. Both newly mounted pages cleared after disposal and zero listener registrations remained. No positive retention slope was observed. Root for the single outstanding weak reference and native plugin reenable stay open. [Receipt](raw/retention.txt) | NOT REPRODUCED as accumulating leak |
| PERF-F021 | 10/40/100 synthetic account keys retained 651/2,564/6,386 KiB above the post-GC starting point, for approximately 64 KiB per key with 1,400 bank types. 100 durable records occupied 1,280,900 bytes. This qualifies the host-lifetime AccountStore cache path only. History locks and normal owner key cardinality remain unmeasured. [Receipt](raw/persistence.txt) | VERIFIED for synthetic AccountStore growth, native relevance unresolved |

## PERF-F031 — Plain item icon cache pressure follows exact quantities

**Low · VERIFIED · `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`**

The Bank Memory paint path supplies quantity to the unannotated icon interface. XP Stash and Pathfinder also pass sprite quantities. NativeAssets keys that interface by exact positive quantity and item ID, and bounds it at 4,096 entries. Reproduce with `IconVariantProbe`: 5,000 equal requests delegate once, while 5,000 different quantities for one ID delegate 5,000 times even when the backend supplies the very same image. The original entry then misses. This is a TPT cache and delegate-call measurement with a synthetic backend. Live hit rate, distinct decoded image count and native cost remain unmeasured.

Trigger is a paint asking for a newly observed quantity. Key lookup and cache bookkeeping run on the caller, commonly the EDT. Actual image acquisition and notification are owned by RuneLite. Inventory number decoration and authentic quantity-dependent item appearance are both correctness constraints. Investigate only equivalence classes validated against the pinned client, or request a canonical plain icon in contexts that explicitly want it. Depends on native item semantics. Accept one delegate call for proven equivalent variants, retain distinct calls for true appearance changes, maintain the bound and preserve single load-triggered repaint without restarting the paint loop.

[NativeAssets.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/NativeAssets.java#L52-L104) · [BankPanel.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/bank/BankPanel.java#L303-L328) · [XpStashPanel.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/xpstash/XpStashPanel.java#L332-L343) · [PathfinderGoalMap.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/PathfinderGoalMap.java#L556-L570) · [Raw receipt](raw/icon-variants.txt)

## PERF-F032 — Calibration retirement fences publication without owning transport cancellation

**Low · SOURCE CONFIRMED · `a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`**

Read `lookup` and `calibrate` and then the retirement path. To reproduce the boundary in a signed-in controlled environment, delay the authorized test response, retire the scope by logout or plugin disable, and record dispatch/completion/cancellation with no player identifiers. No packets or transport lifetimes were measured here. TPT admits one attempt per authenticated eligible scope after three calibration ticks. Dispatch starts on the client event path, while the response uses the asynchronous injected client. A 15 s deadline applies to the dependent result. Scope retirement fences evidence publication. There is no retained transport handle in this path to cancel the upstream request, so upstream lifetime after retirement depends on RuneLite. A new scope can attempt again.

A possible correction needs a supported cancellation or detachable callback contract. Preserve successful current-account calibration, reviewed-only counts, native authority, offline behavior and current attempt limits. Accept no retired-scope publication, no duplicate attempts per scope, correct behavior on a slow reply, and a measured bound on resources remaining after teardown. Avoid cancelling shared work without transport ownership.

[NativeAccountIntelligence.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/account-observation/src/main/java/com/feralenterprises/raccoon/playtest/r02/intelligence/NativeAccountIntelligence.java#L301-L345) · [Network review and offline evidence](NETWORK-ACTIVITY-AUDIT.md)
