# Retained heap analysis · PERF-D07

| Checkpoint | Approximate live heap after controlled GC |
|---|---:|
| After verified inputs, before composition | 63,838 KiB |
| All routes visited and XP updates applied | 85,494–85,527 KiB |
| After switch and two new-account pages | 77,088–77,093 KiB |
| After disposal, package and lane owners retained by harness | 76,641–76,644 KiB |

The third disposed reading is 3 KiB above the first. This measures aggregate live-heap estimates after GC, with weak-reference witnesses. The harness retains source art and lane registrations. JIT/UI warmup and global UI infrastructure are included. The first disposed reading is roughly 12.5 MiB above the pre-composition reading. It cannot be attributed to individual objects from these measurements.

**Ownership established by source and probes.** Navigation caches route components and sources under the composition. A scope change drops the retired route cache, and fixture listeners reach zero on dispose. Weak references retained one of 14 old route instances after each account switch, so the evidence does not establish full collection at switch. Zero of the two newly mounted pages survived the disposal check. No increasing three-cycle trend. Use a class histogram and, only locally on a synthetic profile, dominator analysis to identify the remaining route owner and any longer-lived graphics hooks.

**Account stores.** Three 1,400-item synthetic batches at 10, 40 and 100 distinct account keys were retained deliberately in a single store lifetime. Retained growth tracked roughly 64 KiB/key and durable file payload tracked 12,809 bytes/key. The `loaded` and last-write structures are source owners. Leave pending writes and durable history out of any eviction strategy. The process-static history lock map and diagnostic list need individual cardinality evidence. The standalone 4,096-receipt workloads retained 475–526 KiB while the receipt owner was alive.

[AccountStore.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/AccountStore.java#L73-L112) · [AccountHistory.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/account-observation/src/main/java/com/feralenterprises/raccoon/playtest/r02/intelligence/AccountHistory.java#L121-L151) · [RunRecord.java](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/RunRecord.java#L24-L61) · [Lifecycle receipt](raw/retention.txt) · [Store receipt](raw/persistence.txt)
