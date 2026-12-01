# Independent acceptance register (NOT_RUN)
AFK-092 v1 | PACKAGE_CANDIDATE_UNVERIFIED | 2026-12-01 Pacific
Feature G7X2B (Group Ironman / GIM). Canonical b577f3126b5cbee1682299d0b6cca375b6aab81e. Future research only; deferred until core parity and explicit owner approval. No implementation assignment.

Use original AFK060 S01–S12 [full fixture register](https://github.com/feralenterprises/Project-Raccoon/blob/16c2cc1d4d7fb0ad5eefa8d38f2b5af8b91bd291/research/afk/results/AFK-060.md). This is a human-readable synthetic oracle; no group schema, runnable GIM test or simulation exists. All cases fictional; exact values are not game mechanics. Run existing personal regressions first, keep them unchanged:
- src/r02test/java/com/feralenterprises/raccoon/playtest/r02/panel/outfit/BestInBankSlotsTests.java 2727ba2ed8df975ba511ef46a355c30b00093323 lines13–36.
- playtest/combat/src/test/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/SharedAccountConsistencyTest.java b7a408db0e35b5bb01538e2514da2af7fb813033 lines20–53.
- existing ContainerObservation quantity/verifiedEmpty semantics and live personal historical bank contract, pinned in IMPLEMENTATION. Use actual build tasks at future authorized baseline; no fabricated command or pass claim.
|Case groups|Independent expectation|
|---|---|
|S01|2 personal + 8 group, need5: personal2; manual retrieve3 conditional on verified permission/commit|
|S02–S03|View/deposit-only, lock, kicked grace or unknown membership/access/eligibility/finality: no ready withdrawal|
|S04–S06|Historical and partial not current; complete empty vs unknown; personal witnessed2 not total when bank missing/historical|
|S07–S08|Temporary change no credit; verified commit and fresh observations 5 personal/5 group, total10 preserved; duplicate receipt no +3 again|
|S09|Potential borrow not supplied; confirmation alone not possession; receipt without confirmation not proven loan; return/correction tracked only after approval|
|S10–S11|Membership change, A/C/A, old epoch/generation and OFF/ON: invalidate group, retain personal and configuration, revalidate before display|
|S12|Competing actions require10 total; after shared8→7 only9 possible conditional, no double reservation, no forecast credit|
S02 busy/locked vs known permission restriction separately explained; unknown not denial. S05 complete CURRENT committed group empty only after valid access; not evidence from filtered or absent buffer. S06 historical bank stays historical, do not assert exact total deficit with unknown containers.
Supplementary AFK059 G04 outside group/unknown tradeability even UNRANKED_GROUP, G06 filter/null container cannot prove absence, G07 no private access on revoked consent; AFK058 REGULAR mode ON doesn't grant permission, OFF regardless of mode. These are overlapping guards, not additive test totals. Reuse originals, no new broad cases counted. Native acceptance gated: actual visible interface using consenting approved scope, verify identity/access/permission and complete commit/rollback witness, source/time/fence, no collection of private member data. Compare unchanged personal Best in Bank, Pathfinder, XP Stash and Chronicle behavior with disabled/enabled synthetic group view; UI approval separately. No external transmission, no actual trade/withdrawal performed by plugin. Negative late callback, duplicate and no-op cases mandatory before recommending group routes. No independent acceptance or test run performed.
