# PF-N01-A-R1 · Isolated Firemaking evidence adapter

This candidate consumes the existing immutable R02 `FixtureSnapshot`, `SkillObservation`, `Evidence` and `ContainerObservation` types. It creates a `pathfinder.numeric/2` request with an `account/3` planning snapshot or declines admission. The adapter is under research, outside the plugin source sets. It has no game client, storage, UI, worker, or transport dependency. The executable harness is the only caller. It uses synthetic snapshots made from the real fixture classes and runs the accepted numeric artifact in a separate test process.

## Admission and reply handling

| Input | Admission and mapping |
| --- | --- |
| Published account | A witness belongs to the exact immutable publication. It supplies ordinary-world eligibility, the explicitly allowed current account type and a validity window. The published account-type and world facts must be verified and timely. The members-world flag distinguishes F2P and members only. It cannot establish ordinary-world eligibility. A bare snapshot or a signed-out/demo scope yields no request. |
| Skills | Publish independently qualified integer client XP and real level. Preserve verified zero. Stale or unavailable evidence stays stale or unknown. The factory currently publishes no qualified per-skill XP lower-bound evidence, so the adapter emits no `PARTIAL` XP cell. The engine performs same-kind completion and conflict checks. |
| Inventory | A freshness witness must name the snapshot's exact inventory observation. Qualified current stock may be complete, while a partial observation emits only its qualified positives. Unknown item forms downgrade coverage. The four unnoted log IDs and the unnoted tinderbox ID are the exact PF-K03 facts. Any noted alias or unrelated-item classification requires a separate, container-specific form witness. |
| Bank Memory | A supplied bank witness names the published bank observation or its retained historical capture. It must independently establish owner, accepted-capture or trusted-restore origin, capture-world and account-mode eligibility, and clock/freshness. It admits only one historical view, preserving the source instant and origin with no invented capture revision. A qualified partial read and its earlier capture are separate choices. Historic bank restores remain estimates. Inconclusive provenance omits the bank from that request. |
| Resource overlap | Leave verified, same-form overlap and known mixed forms to the accepted numeric/2 policy. If a carried item has an unresolved form, omit the bank for that request because the missing alias could hide overlap. If a historic form is unresolved, suppress its potentially overlapping groups with known carried items and retain any independently usable historic groups as partial. Keep notes separate from usable stock. Historic stock never certifies current presence, a global shortage or goal completion. |
| Asynchronous response | The consumer must call `publish` for each admitted publication and `invalidate` on raw sign-out, hop, account transition and authority retirement. Every publication or new request abandons the prior ticket. The adapter is consumer-thread confined. A response must match the live ticket, wire authority, account, epoch, revision, request ID and goal. Binding generation is retained on the locally bound publication and a rebind retires the ticket even when the four wire fence values are unchanged. A witness expires at its deadline. An observed backward clock sample retires the publication. |

The injected witnesses are a boundary for a future producer-owned admission policy. Test witnesses explicitly assert the evidence for synthetic cases. They do not describe live RuneLite behavior.

## R1 correction boundaries

- **Evidence admission** — Two classifications for the same observed exact ID must agree. If an observed ID is marked both unrelated and noted, or linked to two noted aliases, exclude the disputed carried row and both implicated historical item groups. Mark coverage partial and keep disjoint stock. Unknown forms still use the original conservative overlap rules. Invalid skill values become unknown. A capture outside the pinned four-digit UTC wire grammar is omitted while qualified current evidence remains usable.
- **Delivery and recovery** — Feed only the exact accepted dispatcher object and its qualified witness to the consumer. Keep the publisher authority constant for that adapter instance. Older or equal same-binding revisions are ignored, and raw retirement excludes the old binding. The observed clock high-water survives publication, rollback, expiry and raw invalidation. After clock rollback or expiry, recovery needs a newer accepted delivery with world and mode observations strictly newer than the retirement boundary and a clock sample at or beyond the observed high-water. After a raw lifecycle transition it also needs a new binding generation. Current XP, level and inventory each require their own fresh evidence. An unchanged source timestamp inherits its original deadline when republished within scope. A time reset below the high-water cannot recover in place. An eligible historical bank can be separately requalified with its original capture instant. The harness exercises the existing FixtureDispatcher and LiveDispatch, and the consumer-side replay guard is local defense against a caller bypass.
- **Reply metadata** — Check the exact goal, derived threshold, accepted engine and method pins, scope fence and required response section types before consuming a ticket. Base-level thresholds are read-only values exported from the accepted engine's XpTable and tested against all 99 accepted numeric responses. Whole-XP goals use the exact requested amount. Invalid responses leave the genuine ticket available until it expires or is superseded.

## Remaining producer evidence

- **Publication and lifecycle** — Supply an authenticated publisher/run identity and the raw transition/retirement signal at the existing snapshot-consumer seam. Validate first usable publication, sign-out, same-account hop/rebind, A→B→A, and a late response. A revision bump that republishes earlier observations must preserve their freshness limits.
- **Current evidence** — Qualify ordinary world and supported mode on the current binding, plus proof of freshness for the individual XP, level and inventory observations. The public inventory shape cannot distinguish the direct read from an event-copy or settled-empty fallback. Validate those paths before issuing the current-inventory witness. Publish or resolve trusted exact-ID form evidence for relevant noted variants and coverage.
- **Historical evidence** — Supply trusted provenance for the existing BankCapture or same-account AccountStore record selected by the snapshot. Keep original capture instant, custody, clock/freshness and capture-world/mode qualification together. Current world/mode does not qualify the original bank. Stored quantities and time cannot prove capture context after a hop or restart. Verify reopen, failed and partial captures, account-keyed restores, provenance under a clock change, and noted/unnoted movement or transfer across captures. Use the existing store and publication ownership. An authenticated source witness from those owners is the missing seam.

The smallest follow-up is a producer-owned read-only qualification alongside the existing publication, with historical provenance preserved across an eligible restore. An inventory-only projection is an interim path when bank evidence is genuinely unavailable. A live bank-backed slice requires native evidence and coordinated approval.

## Reproduce

Run on Linux with Bash, git, zip, Python 3, and Eclipse Temurin 11.0.33+10. Fetch the exact engine object if the local checkout lacks it.

```sh
git fetch --no-tags origin 96f3919c1443e4b0f304d54ac2a474c973d204ec
JAVA_HOME=/path/to/temurin-11 bash research/pathfinder-native/verify.sh
```

The script exports the pinned fixture package and the admitted numeric build closure to temporary directories. It compiles the consumer against the real fixture classes, rebuilds the numeric-only JAR, checks the independently accepted SHA-256 and 17-entry allowlist, and verifies that the JAR depends only on `java.base`. Only the test uses the accepted artifact's JSON codec. The test sends synthetic evidence and validates returned plans, source deadlines, dispatcher ordering, recovery and reply metadata. The script also compares all three numeric/1 and four numeric/2 public examples against the pinned responses after the repository's JSON normalization, and matches raw output across the two numeric-only CLI forms.

## Pins and ownership

- Canonical source `fca4488e9fa62cb8dbd1e06f79a6afa51d16f69a`. Shared Chronicle/Activity producer paths in PRs #54, #55, #60, #78 and #80 stay with their owners. This branch adds only files below `research/pathfinder-native`.
- Accepted numeric source `96f3919c1443e4b0f304d54ac2a474c973d204ec` and artifact SHA-256 `717e19afce9105d71cc37d20be2b1362c386e25c84588e307a879319552c090c`. The isolated artifact includes the original project license, notices and attributed Firemaking facts. No artifact, engine source, held catalog or private input is published here. [Independent lab receipt](https://github.com/feralenterprises/Project-Raccoon/blob/22e99f95e0838d6322c0b8f4408d431a7adc1ddc/research/pathfinder-lab/NEXT-RECEIPT.md)
- Knowledge pins `5e88d57b216431ce60f130ec685637b576f132cd` and `2c4c194d3412815eb69239152ff6a7d2e02d3678`. The exact base item IDs and attribution are in [PF-K03](https://github.com/feralenterprises/Project-Raccoon/tree/449426b315dfdcb9c66935e7992a12bf811f8339/research/pathfinder-knowledge/firemaking-owned-stock/v0.1.0). The synthetic noted ID is expressly not a game-data record.


## PF-N01-B producer qualification checkpoint

See [producer qualification](producer/QUALIFICATION.md) and the opt-in [verifier](producer/verify.py). The approved blocked-seam fallback now executes actual capture/store/publication classes and pinned observe methods. It does not change this accepted adapter, issue trusted Admissions, modify shared producer paths, or connect production startup. Existing independent dispatcher/raw-retirement and native admission gates remain. The original verify.sh is unchanged.
