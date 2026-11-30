# AFK Operations — dispatch queue
Owner authorized 2026-11-30. Baseline canonical 5c0a757964c32f84042135a24817a263f6a0fc03; donor eb962df3962eb56b258ee065e50c9ee1d457e479. This is a dispatch index subordinate to docs/TPT-FUNCTIONAL-PARITY.md, not a replacement parity ledger.
 
## One tap protocol
1. Read this file, current canonical ref, open PRs and relevant owner/engineering receipts. Check afk/unverified and afk/escalations for existing receipts. Use the first eligible unclaimed item in order. Skip overlaps with BIB-001, STABILITY-001, INTEL-002 or PF-PREP-001/PF-01, and any newly assigned lane. If all are blocked, report that rather than duplicate effort.
2. Execute exactly one bounded task during the current chat turn. Inspect exact donor and current code; pin refs, paths and lines. Prefer a concrete small correction or test fixture when feasible; otherwise deliver a targeted implementation handoff with exact source and acceptance test. No broad audits or speculative features. Small source/test patch candidates may be stored as text diffs only; never modify canonical, main, active developer branches or activate production code. No generated game sprites. No new navigation or UI redesign. No private account data/logs in research receipts.
3. Write one immutable receipt at research/afk/results/AFK-NNN.md on afk/unverified with exact evidence, proposed change (or patch), reproducible verification, tests actually run and limitations, dependency/conflict checks, suggested reviewer. If unsuccessful, write research/afk/escalations/AFK-NNN.md on afk/escalations with exact blocker, attempt, next concrete action and routed owner. Never label a candidate verified merely because it was written. Verify receipt by reading it back.
4. Update this index's status for that task only using current blob SHA; never overwrite concurrent changes. If a receipt exists but index update failed, reconcile next tap rather than repeat. No parallel dispatches on the same queue. If branch write fails, report failure, retain task eligible unless there is an actual receipt.
5. Return terse receipt with task ID, outcome, link, next task and one-tap dispatch. Do not promise background work. No automated promotion. Independent reviewer checks against latest canonical, integrates on isolated candidate with red/green/exact-head CI as applicable; native acceptance remains separate. Only then mark VERIFIED or DELIVERED with proof and canonical receipt. If rejected, route to escalation, retain history.

## Routing
CHATGPT: small static corrections, source comparisons, deterministic test design, documentation and narrowly scoped patch repair; never claim unrun code passes.
WORK: native UI, large file sets, profiling, packaging, multi-tool execution, private asset/local artifact work, real Windows reproduction.
CLAUDE: multi-file Java implementation, engine math, state/lifecycle, integration/regression work; do not interrupt BIB-001.
OWNER: explicit approval or native signed-in test only when necessary.
ACTIVE exclusions: BIB-001/PAR-03,05 (Claude); STABILITY-001/PAR-01,06 (Work assignment); INTEL-002/PAR-02,07 Home,08 (assignment prepared, confirm ownership before touching); PF-PREP-001/PF-01 (reserved). Tasks marked conditional may run only once independence from these is established.

## Preloaded queue
All initially QUEUED. Each row is one independently reviewable result, not permission to change UI or release software.
 
| ID | PAR | Task | Concrete deliverable / finish line | Status |
|---|---|---|---|---|
| AFK-001 | 09 | High Alchemy recognition | Pin donor issue #336 and exact recognition/event rules; identify missing R02 seam; one negative and one positive test vector | QUEUED |
| AFK-002 | 09 | Herblore recognition | Pin donor #337, verified potion activity signals; test actual production vs incidental actions | QUEUED |
| AFK-003 | 09 | Zero-XP activity | Trace donor #338, prove which activity evidence is not XP-dependent; idle/non-action counterexample | QUEUED |
| AFK-004 | 09 | Vale Totems | Trace donor #351 and pinned activity IDs, identify supported evidence and false positives | QUEUED |
| AFK-005 | 09 | Prison of Raeun | Trace donor and canonical detection catalog, provide verified mapping or explicit unavailable result | QUEUED |
| AFK-006 | 09 | Grotesque Guardians activity | Phase-specific identity/event test cases for Dawn/Dusk, transition and completion; avoid combat optimizer changes | QUEUED |
| AFK-007 | 09 | Session timer | Trace idle/resume/relog timing boundaries; deterministic event sequence with expected active time | QUEUED |
| AFK-008 | 09 | Rate display | Check warming-up/calculating/unavailable states against existing PAR-09.01 receipt; test zero duration and idle | QUEUED |
| AFK-009 | 09 | Daily vs all-time totals | Map donor aggregation keys and midnight/timezone handling; fixture expected totals | QUEUED |
| AFK-010 | 10 | Loot Tracker donor import | Exact donor import entry points, pinned API/storage contract, profile isolation and read-only preview handoff | QUEUED |
| AFK-011 | 10 | Loot deduplication | Deterministic overlap fixture: import twice, then live loot, same boss and different account; expected totals | QUEUED |
| AFK-012 | 10 | Trip history | Donor trip start/end evidence, abandonment/death cases and acceptance vectors | QUEUED |
| AFK-013 | 10 | Supply accounting | Distinguish consumption from bank movement, equipment swap and missing observation; fixture | QUEUED |
| AFK-014 | 10 | Feral Files search | Trace search scope vs archive, exact regression for missing historic record | QUEUED |
| AFK-015 | 10 | Feral Files return navigation | Trace donor #363 and current behavior; precise scroll/selection restoration test; no bank navigation modifications | QUEUED |
| AFK-016 | 11 | Fletching calculation | Pin donor calculator and recipe IDs, compare fixed input/output including shared secondaries and fractional XP | QUEUED |
| AFK-017 | 11 | Herblore allocation | Shared secondary contention fixture, expected feasible output and shortages | QUEUED |
| AFK-018 | 11 | Smithing allocation | Test bars vs ores mutually exclusive consumption, realistic recipe prerequisites | QUEUED |
| AFK-019 | 11 | Crafting allocation | Test gems/uncut gems and shared inputs; no double-counting across methods | QUEUED |
| AFK-020 | 11 | Cooking allocation | Compare raw/processed resource eligibility; failed-cook and uncertain outcomes clearly separated | QUEUED |
| AFK-021 | 11 | Prayer allocation | Bone type, method multiplier and resource constraints from pinned sources; expected fixture | QUEUED |
| AFK-022 | 11 | Unsupported banked XP | Verify Thieving/Sailing assumptions; explicit unsupported vs zero, no invented recipe | QUEUED |
| AFK-023 | 11 | XP Stash terminology | Map approved Spoons’ Stored Supplies label and actual rendered names; minimal label patch candidate only | QUEUED |
| AFK-024 | 11 | XP Stash license | Pin upstream Banked Experience license and notices; identify copied vs original code, handoff not legal certification | QUEUED |
| AFK-025 | 12 | Runtime asset inventory | Separate masters vs runtime, verify provenance metadata and size manifest schema; no packaging changes | QUEUED |
| AFK-026 | 12 | Sprite authenticity | Identify fallback text vs authentic sprite usage in one non-bank, non-Outfitter surface; bounded visual test | QUEUED |
| AFK-027 | 12 | Distribution size accounting | Define exact whole-artifact 10,000,000-byte gate with reproducible command and fixture; no release work | QUEUED |
| AFK-028 | 13 | Accessibility labels | Inspect one inactive panel for missing accessible names or keyboard controls; small patch or precise test | QUEUED |
| AFK-029 | 13 | Narrow sidebar text | Non-bank/non-Outfitter static labels at 225/263/280 widths; test cases, no redesign | QUEUED |
| AFK-030 | 13 | Native acceptance checklist | Generate three-step owner test per delivered independent checkpoint; no known bug repetition | QUEUED |
| AFK-031 | 02 | Quest coverage | CONDITIONAL: only if INTEL lane explicitly unassigned; compare 63 vs 162 mapping without inferring unknown quests | QUEUED |
| AFK-032 | 08 | Official KC identities | CONDITIONAL: only if INTEL lane unassigned; exact mappings with provenance and unknown/zero distinctions | QUEUED |
| AFK-033 | 08 | Collection identities | CONDITIONAL: only if INTEL lane unassigned; official IDs and variant handling | QUEUED |
| AFK-034 | 08 | Pet evidence | CONDITIONAL: only if INTEL lane unassigned; donor pet acquisition/ownership mappings | QUEUED |
| AFK-035 | 07 | Home demo isolation | CONDITIONAL: only if INTEL lane unassigned; exact live/demo guard and test, no new recommendation engine | QUEUED |
| AFK-036 | 00 | Ledger reconciliation | Match actual merge receipts to stale parent rows; propose status-only correction, no claims of native acceptance | QUEUED |

## Receipt status vocabulary
QUEUED; CANDIDATE_UNVERIFIED; ESCALATED; VERIFIED (independent evidence); DELIVERED (canonical receipt); SKIPPED_DUPLICATE (link existing evidence).
No task is complete for release merely because a candidate exists.
