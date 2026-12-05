# Feral Labs — feature retrieval and consolidation index
Owner drive discussion, 2026-11-30; operationalized as an AFK research navigation index. Not a second parity ledger, production authorization, or new runtime infrastructure.

## Permanent identifiers
Opaque alphanumeric identifiers below are assigned once, never recycled or removed. They identify capabilities, not Git commits, versions, or task completion. Existing PAR and AFK identifiers remain authoritative in their respective scopes. Associations may be many-to-many; one receipt can satisfy different obligations for different consumers. Ranges below are inclusive AFK IDs; explicit cross-links denote relevant inputs, not proof that every receipt contains actionable work.

| Feature ID | Feature / retrieval aliases | Primary AFK inputs / master | Cross-feature inputs |
|---|---|---|---|
| F7Q2M | Current Activity / tracker | 001–009, 086, 114 | 012–013, 032, 036 |
| K4V8R | Feral Files / history / loot | 010–015, 087, 114 | 007–009, 086 |
| X9J3T | XP Stash / banked XP / Spoons’ Stored Supplies | 016–024, 088 | 013, 041, 084 |
| C6N2W | Central account intelligence | 031–035, 036, 108, 111, 114 | 007–015, 016–024, 041, 043, 103 |
| B8L5Q | Bank Memory / bank evidence | 025–030 where relevant, 036, 112 | 013, 016–024, 031–035, 041, 103, 105, 107, 109 |
| O3H7Z | Outfitter | 096–106, 107, 109–110 | 013, 032, 041 |
| D5P9K | Best in Bank / Gear Lab | 096–106, 107, 109–110, 112 | 013, 041, 036 |
| U2R6X | Pre-pot / restocking | 107, 110, 112 | 013, 099, 100, 105, 036; inspect donor and PR #34 |
| W8C4J | Wilderness / Never Risk | 102–103, 106 | 101, 105, 107 |
| P9M4S | Pathfinder / progression | 053–057, 082–085, 091, 094 | 031, 016–024, 041, 067–081 |
| H2T7N | Home / opportunity | 035, 085 | 031–034, 053–057, 082–084 |
| A6Y3V | Bandit / OSRS companion | 037–047, 089 | 016–024, 053–057, 096–106 |
| S4G8L | Studio | 048–052, 090 | 025–029, 062 |
| G7X2B | Group Ironman / GIM | 058–060, 092 | 031–034 |
| E5W9H | Feral Friends / pet hunts | 034, 067–081, 093 | 053–057, 082–085, 108 |
| J3K6F | Boss Chronicle / bestiary | 032–033, 108 | 006, 010–013 |
| R8N4D | Release / assets / stability / support | 025–030, 036, 062–066, 095, 113 | all native acceptance and distribution dependencies |
| V6Z2A | Bandit’s Bounties / deferred | 061 | 066 |

## Pull up a feature
1. Resolve its alias to the permanent ID; read current QUEUE.md, MASTER-INDEX.md, immutable receipts, escalation records, relevant canonical PAR rows and current ownership/PRs.
2. Filter out duplicate/superseded/already accepted evidence; distinguish queued research, candidate evidence needing review, actual implementation obligations, owner decisions, and native verification. Do not hand off unrelated queued research or reassign active work. Include additional cross-links only where actual content supports relevance.
3. Return prioritized outstanding obligations, with source IDs, current target pin, actual integration seams, dependencies, test/acceptance criteria and proposed owner. Prioritize already useful master packages and release-critical functional parity. A request to prepare a Claude package is not authorization to merge or activate production. Use existing master package format and versioned immutable links; do not fork feature-specific copies of the same research.
4. Each closure references the particular feature ID + receipt/task + specific obligation, with canonical acceptance/rejection/defer evidence. If needed add a dated closure note to the existing queue/master or PAR receipt, not a competing status table. Delivery or assignment alone does not close obligations. Clear resolved work from the active retrieval result, not the permanent ID, research history or regression tests. One consumer's closure does not automatically close another's.
5. New queue tasks and receipts identify applicable feature IDs (multiple permitted); add associations as evidence warrants. Historical receipts stay immutable. This initial mapping is a navigational backfill; exact per-finding applicability must be reconciled when retrieved.

## Drive decisions carried forward
- Product success means playable Burrow-equivalent Best in Bank, standalone Pre-pot, Current Activity, banked XP and functional Pathfinder. Outfitter and Pathfinder high-impact; trusted central bank/account evidence is a prerequisite, not a second datastore. Preserve UI. Pathfinder active PF-01/DS1 work stays isolated.
- Best in Bank uses actually owned items and supplies. Optional boss-specific combo food suggestions must not block an otherwise viable setup; explain why, suggest substitutions within inventory capacity rather than adding slots, use supported burst-risk evidence and adjustable quantities. Example only: 12 sharks + 3 karambwans replacing 15 sharks; not a universal recommendation or approved scoring formula. Capture missing evidence in AFK-107; defer implementation to existing BIB owner.
- Preserve the existing Outfitter decision index: Balanced default per account/boss, DPS/Balanced/Defensive, switch feasibility, absolute global per-account Never Risk. Protected-only Never Lose and replacement-effort estimation are future ideas; no implicit approval or relaxation of Never Risk.
- Bandit is bounded OSRS and Raccoon product assistance, uses read-only shared services, no release dependency. Studio/GIM/Bounties remain deferred.
- AFK is intake, not storage: capture → research → filter → consolidate → route → implement → verify. Quality and usable engineering outcomes outrank volume.

## Immediate consolidation
AFK-086 (Current Activity) and AFK-087 (History and Loot) both published candidate v1 packages during the November 30 consolidation; AFK-087 includes shared persistence coordination with AFK-086. Both await independent review. AFK-088 (016–024) is the next release-relevant compilation when eligible. Always read MASTER-INDEX.md for current state, not this historical note. Refresh queue and index before dispatch; if another dispatcher already published a package reconcile instead of duplicating. Current observed ownership: BIB PRs #30, #32, #34, #35, #36; confirm supersession/current ownership before dispatch. Do not interrupt implementation. No main, playtest or active engineering branch writes from AFK.

## December 1 live audit intake
[NATIVE-AUDIT-001](decisions/NATIVE-AUDIT-2026-12-01.md) coordinates owner-assisted local acceptance and current screenshot findings. AFK-108–111 are conditional source-only tasks; check actual Claude/INTEL/BIB ownership before dispatch. Reuse AFK-010/032–034/087/102–103/106; do not duplicate local audit or treat observed symptoms as proven causes.


## Current retrieval and dispatch filter — 2026-12-05 Pacific
See [queue cleanup](https://github.com/feralenterprises/Project-Raccoon/commit/48d60be906a0910421dd1f7c9eec1132dc184022) and [updated master index](https://github.com/feralenterprises/Project-Raccoon/commit/e79a0ba7845c54b770360b0ebdc06a93d692a287). Permanent mappings above remain intact; use current dispositions to exclude redundant implementation from active retrieval. The following are bounded delivered or routed obligations, not whole-feature closure:
- F7Q2M: AFK-008 rate evidence delivered #39. AFK-007/009 and K4V8R AFK-011–013 residuals use AFK-114. ACT-01 #78 owns the existing Spindel candidate; do not duplicate it.
- K4V8R: AFK-014/015 typed archive filtering and local return delivered #38/#40, AFK-010 explicit retained aggregate import delivered #56/#57. Native acceptance remains open; actual trip lifecycle and broader supply/dedup semantics not inferred from login archives.
- X9J3T: AFK-023 name delivered #37; numerical allocation still requires approved data, independent verification and shared resource ownership.
- U2R6X/D5P9K/O3H7Z/B8L5Q: AFK-112 header placement delivered #59/#64; #72–75 merged readiness, headings, supplies/ammo and combat style recovery. AFK-110 routed to existing engineering/native acceptance; AFK-109 held for actual residual sprite evidence. AFK-107 optional combo-food only if still uncovered.
- C6N2W/J3K6F/E5W9H: AFK-032/033/108/111 routed to existing #57/#59 and open #60 review; no duplicate capture or identity producer. AFK-031/034/035 held for actual evidence and ownership. AFK-093 retained for its bounded pet pilot; #77 shared boss odds already merged. No independent pilot approval.
- A6Y3V, S4G8L, G7X2B and archived progression research: deferred from active AFK dispatch. P9M4S active implementation controlled solely by engineering/queue. R8N4D retains private asset escalation AFK-025, actual release package gate and native acceptance; launcher diagnostic AFK-113 requires recurrence. V6Z2A remains deferred.
- Current AFK task priority is AFK-114 (F7Q2M/K4V8R/C6N2W) if ownership permits, then eligible review of residual numerical/pet/recognition packages. Preserve historical receipts; no new tests or production edits claimed in this cleanup.

## December 5 follow-up intake

See [AFK-115–120](QUEUE.md#owner-live-playtest-intake--2026-12-05-pacific). Use these existing permanent feature IDs with the added task associations; queue statuses remain authoritative.

- O3H7Z/D5P9K/B8L5Q: 115–117 readiness, hybrid and owned-kit follow-up; U2R6X also 117. AFK-115 is routed, not assigned.
- J3K6F: 116 and 118; C6N2W also 118–120. F7Q2M/H2T7N/K4V8R: 119 after ACT-02, not a duplicate dispatch. X9J3T/B8L5Q: 120 only if uncovered after AFK-088.
- B8L5Q/E5W9H: Bank Memory classification and Feral Friends pet recovery have separate owner handoffs; do not duplicate. No new Bounties dispatch.
