# PF-L10-R1 · Independent adapter correction retest

**Synthetic consumer semantics PASS. Response lifecycle and fencing PASS at the accepted dispatcher boundary, with one frozen direct-delivery mismatch. Reproduction and isolation PASS. Native admission INDETERMINATE.**

Retested PF-N01-A-R1 `28129693fc770d5a92d865eb3762cbe27a30a2d3` from [dispatch b8e83fb](https://github.com/feralenterprises/Project-Raccoon/blob/b8e83fbb80ec203ebcd19234eec08149b9b411eb/engineering/QUEUE.md) and independently reproduced [author receipt 081248c](https://github.com/feralenterprises/Project-Raccoon/blob/081248cd649eba9eb91c4335b3eba34b9c01736f/research/pathfinder-native/NEXT-RECEIPT.md). The lab base is `b55283ae811f027979002c7d772851959250c94f`. Reran the original frozen `42c7f535ed3ddd4acac0981ef40f1434b0060dd5` and preserved its [original FAIL receipt](https://github.com/feralenterprises/Project-Raccoon/blob/b55283ae811f027979002c7d772851959250c94f/research/pathfinder-lab/NEXT-RECEIPT.md). Both arms used canonical fixture and host `fca4488e9fa62cb8dbd1e06f79a6afa51d16f69a` and accepted numeric engine `96f3919c1443e4b0f304d54ac2a474c973d204ec`.

## Independent results

| Gate | Original | Repaired |
| --- | ---: | ---: |
| Frozen PF-L09-based planning oracle | 8/8 | 8/8, identical requests and replies |
| Frozen synthetic admission and semantics | 30/33 | 33/33 |
| Frozen ordinary response fences | 19/19 | **18/19**, stale direct sign-out described below |
| Frozen clock and same-publication renewal | 0/2 | 2/2 |
| Frozen direct stale-delivery boundary | 0/2 | 2/2 |
| Frozen derived goal threshold | 0/1 | 1/1 |
| Frozen FixtureDispatcher controls | 7/7 | 7/7 |
| Supplemental R1 controls | — | 41/41 |

Each frozen arm made 21 planner requests. The supplemental controls made six and exercised contradictory aliases with disjoint fuel, invalid skill and timestamp evidence, inherited deadlines for five unchanged current sources, automatic rejection below clock high-water, and recovery after genuine fresh publication and raw binding retirement. They also confirmed that invalid threshold, knowledge metadata and prerequisite type in the reply leave the pending ticket usable for exactly one valid reply. The fixture constructor itself rejects invalid base levels, so negative and above-cap XP were the executable bad skill inputs. A historical capture could be independently qualified through a new binding with its original nanosecond instant. The same capture was omitted when its new witness lacked qualification.

## Exact changed outcomes

| Frozen case | Original → repaired |
| --- | --- |
| `negative-xp-wire` | Typed `MALFORMED` → the XP cell is `UNKNOWN` and the remainder of the request produces a plan response |
| `contradictory-form-witnesses` | Disputed historical normal logs drove `CONDITIONAL_REACHABLE` → their historical group was removed, disjoint oak remained, and the reply was `UNKNOWN_COVERAGE` |
| `capture-outside-wire-calendar` | Typed `MALFORMED` → unrepresentable bank omitted, qualified current inventory still used |
| `inconsistent-derived-threshold` | Edited reply accepted → rejected. Supplemental controls confirm the genuine ticket still works |
| `direct-late-revision` | Late revision 50 replaced revision 51 → plan remains at revision 51 |
| `renew-expired-same-publication` | Renewed witness readmitted revision 51 → no request |
| `successor-resets-observed-clock` | Request before the prior high-water admitted → no request |
| `direct-replay-after-raw-hop` | Raw-retired revision 50 readmitted → no request |
| `signout-request` | Direct generation-zero sign-out cleared the active plan → stale snapshot was ignored and the generation-four plan stayed active |

The sign-out probe intentionally retains the original signed-out object with its default generation of zero. That object cannot pass the real dispatcher after generation four. The [adapter replay guard](https://github.com/feralenterprises/Project-Raccoon/blob/28129693fc770d5a92d865eb3762cbe27a30a2d3/research/pathfinder-native/src/main/java/com/feralenterprises/raccoon/pathfinder/nativebridge/NativeEvidenceAdapter.java#L299-L314) now ignores it. The independent supplemental test passed a newer signed-out generation through the actual dispatcher and observed no plan. A separate held-queue test exercised the existing `LiveDispatch` HOPPING/LOADING boundary and confirmed raw retirement before replay. The frozen sign-out mismatch stays in the denominator. The passing lifecycle verdict is scoped to the required accepted-delivery and raw-retirement contract. This finding identifies a dependency on the host wiring before native use.

## Reproduction and scope

On Temurin 11.0.33+10, the repaired author harness reproduced **214 assertions, 33 requests**, seven examples with byte-identical CLI variants, all 99 level thresholds, seven dispatcher and two LiveDispatch checks. The original author harness reproduced 82 assertions across 27 requests. The corrected candidate changes five research-only paths. Compilation against the pinned fixtures with an otherwise empty classpath and `jdeps` direct-class inspection confirmed the consumer uses fixture types and `java.base`. The isolated artifact has 17 entries, depends only on `java.base`, and reproduced SHA-256 `717e19afce9105d71cc37d20be2b1362c386e25c84588e307a879319552c090c` in both arms.

[Reproduction commands and delivery adaptation](native/r1/REPRODUCE.md). The frozen original harness, expectations and scorer keep their exact bytes. The repaired runner patches a scratch copy only. It starts separate admission trials on fresh adapter instances and supplies fresh world/mode timestamps on the genuine post-hop binding so those cases exercise admission and fencing instead of stopping at the earlier replay guard. It retains all original expected values and labels, including the stale sign-out.

| Evidence | SHA-256 |
| --- | --- |
| Original trace | `91714c7b9d62e750281965a37358e35afffda1a32d2417ba0895082f2af2fffe` |
| Repaired frozen suite trace | `305da3ab000614a9910ea85fbb1717d136b4d8683df636a172ab4a01e10e6bba` |
| Supplemental R1 controls | `46115db53f5c29b25997854a28c891781147f0459c9434dbb329b3c6beff98e1` |
| Actual sorted JAR entry list | `26a40dfaea9131b877a4fc757dc9c93f04f8bb89eaff0bb5a60476a7dd2c51b5` |

Recommend accepting the isolated correction at the dispatcher boundary. Producer-owned evidence is still required for authenticated delivery and raw retirement, per-source timestamps and form classification, ordinary world/account mode, and qualified existing BankCapture/AccountStore capture and restore context. The original bank timestamp and custody need native verification following hop, restore and clock change. Tests used public synthetic inputs. Live client, full R02, private and blind holdout evidence, and release acceptance remain outside this result. PF-L06 remains blocked and indeterminate. Lab status is **HOLD**.
