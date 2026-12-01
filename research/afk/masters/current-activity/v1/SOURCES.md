# Pinned evidence and reconciliation

Target [canonical] (https://github.com/feralenterprises/Project-Raccoon/commit/05298f3e365cd8b9288b5f0d16294e6f8dceb003); [comparison](https://github.com/feralenterprises/Project-Raccoon/compare/5c0a757964c32f84042135a24817a263f6a0fc03...05298f3e365cd8b9288b5f0d16294e6f8dceb003) returned ahead 4, behind 0, 15 changed paths: BankModel/Panel, CaptureModel, assets, LiveSnapshots, related tests/build/CI. No ActivityEngine, Activities, ProductionAdapter, ActivityFeed, BurrowActivityFeed or ActivityTotals changes. Receipts 001–003 were based on 5c0a7579 and remain applicable at source level; 004–009 already pinned current head. Current source re-read at exact head below. Donor eb962df3962eb56b258ee065e50c9ee1d457e479.

| ID | Disposition | Evidence and limits |
|---|---|---|
|001|Conditional production|Burrow #336; RuneLite 1.13.8 AnimationID 713/10624, low alch 712/10623; 65 normal Magic XP. Source constants not native event proof; no XP-only inference.|
|002|Bounded positive XP|Burrow #337; normal attack potion and clean guam seeds. Wiki IDs not cache-confirmed; fractional XP and competition must be tested. No unfinished mixing in positive-XP slice.|
|003|Deferred|Burrow #338 owner comment 7081766242 lowest priority; local crushing witness missing, ITEM-only promotion impossible under current rules; blessed bone breakdown can award Crafting XP.|
|004|Trace gated|Burrow #351; RuneLite 1.13.8 VarbitID 11345–11482, VarPlayerID 4764; eight sites; third-party interpretation not verified native transitions. No region-only classifier.|
|005|Trace/version gated|RuneLite ba34df51158d41e86365be1250ae018e62b96d14 post 1.13.8 obstacle overlay; Courses.java no lap mapping; third-party f74ca743e1ca6be905262a774dde7a6c8faf90a5 candidate IDs not authoritative. No dependency bump or invented region/finish tile.|
|006|Trace gated|Native roadmap #1 comment 7276189160; legacy NpcID 1.13.8 mapping; same IDs can occur in Echo; exact terminal witness unresolved. Donor Dawn/Dusk split unsafe as encounter key; do not conflate official KC, loot rolls, task counts.|
|007|Lifecycle gated|Existing segment clock and tests; bridge same-key early return, no pause API, discarded clear result. Host stops logical ticks outside LOGGED_IN; no wall-time inflation assertion.|
|008|First slice|Existing merged PAR-09.01 display correction; producer still emits rateWait for missing XP and strips partial coverage.|
|009|Persistence gated|Existing ActivityTotals record mutates before save, limited seen retention, partial coverage loss; no live bridge totals use. Coordinate central history worker; donor whole-session recording-date convention, not calendar split.|

## Current source witnesses (exact target)
Prefix A = playtest/combat/src/main/java/gg/feral/burrow/core/activity/.
A/Activities.java 43–67 blob c74aba042e63d5c86212d19413654637d7b176bd: only three production adapters; no GG/Vale/Raeun additions.
A/ProductionAdapter.java 18–46 blob 0880d8e34e71e20116c25dd1aa2767fd4b9c289e: enum fletching/bolts/gems.
A/ActivityEngine.java 900–949 blob e8084ac7f8c3048c6536c5c01af78535079e38e8: rated uses xp.present and falls back to rateWait; ETA uses same predicate.
playtest/combat/src/main/java/com/feralenterprises/raccoon/playtest/r02/combat/BurrowActivityFeed.java 137–205 blob d2ae246a8f18404e39347bec958dd56a903e4fe0: scope lifecycle, filtered animation, plain presenter, clear discard.
src/r02/java/com/feralenterprises/raccoon/playtest/r02/shared/ActivityFeed.java 15–40 blob ad9b4881fd5a64fbb1ddde7ed9ffa389f8af7c6a: no pause or typed encounter/spell callbacks.
playtest/combat/src/main/java/gg/feral/burrow/core/ActivityTotals.java 89–124 blob 77d9fbad9d417e83fb7117791098e120baa8d632: present() and mutation before save.
Other exact source paths/lines, upstream source URLs, tests and original limitations are pinned in receipt links in MANIFEST, not recopied.

## Rights
Wiki individual facts only, exact revisions unavailable; recheck current cache/rights before catalogue ingestion. RuneLite source constants pinned in receipts; preserve applicable upstream notices if code reused. Third-party totem and Raeun reference plugins BSD-2-Clause per respective receipts, no code copied into package. No private asset, account data, guide reproduction or generated game art. Source review does not certify legal release.
