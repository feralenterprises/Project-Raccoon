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
| AFK-001 | 09 | High Alchemy recognition | Pin donor issue #336 and exact recognition/event rules; identify missing R02 seam; one negative and one positive test vector | CANDIDATE_UNVERIFIED ([receipt](https://github.com/feralenterprises/Project-Raccoon/blob/11311d68abc9383a1b67406e72d1981faf263647/research/afk/results/AFK-001.md)) |
| AFK-002 | 09 | Herblore recognition | Pin donor #337, verified potion activity signals; test actual production vs incidental actions | CANDIDATE_UNVERIFIED ([receipt](https://github.com/feralenterprises/Project-Raccoon/blob/dd967d29bc3ca1d02d72acdff619d84fa1033556/research/afk/results/AFK-002.md)) |
| AFK-003 | 09 | Zero-XP activity | Trace donor #338, prove which activity evidence is not XP-dependent; idle/non-action counterexample | CANDIDATE_UNVERIFIED ([receipt](https://github.com/feralenterprises/Project-Raccoon/blob/6fdf1f8fcc15ce5653a3c2bb9db321903ef3e2df/research/afk/results/AFK-003.md)) |
| AFK-004 | 09 | Vale Totems | Trace donor #351 and pinned activity IDs, identify supported evidence and false positives | CANDIDATE_UNVERIFIED ([receipt](https://github.com/feralenterprises/Project-Raccoon/blob/4d3c27a61c348e809e56d60e8dab049ecc93ab8e/research/afk/results/AFK-004.md)) |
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

## Future and archival tier (non-release-blocking)
These are real research/preparation tasks, not authorization to activate deferred features. Select after eligible recovery tasks, or when those are blocked/assigned. Preserve existing artifacts first; do not rerun a completed experiment merely to create a new receipt. Archive pointers, pins, results and unresolved questions; private bundles stay private. If an exact source is inaccessible, record that explicitly. Proposed new features remain owner-approved before implementation. The queue is open-ended; append only tasks with a concrete useful deliverable, unique ID and no duplicated scope. There is no target assignment count.

| ID | PAR | Task | Concrete deliverable / finish line | Status |
|---|---|---|---|---|
| AFK-037 | FUT-BANDIT | Research archive inventory | Locate FL-001, R03, R04.1 and model qualification artifacts; index verified paths/hashes, outcomes and missing originals; do not publish private bundles | QUEUED |
| AFK-038 | FUT-BANDIT | Model qualification findings | Recover exact qwen and Gemma experiment configs/results; compare like-for-like tasks, failures and limitations; preserve the decision not to gate release on local AI | QUEUED |
| AFK-039 | FUT-BANDIT | Existing deterministic prototype | Inspect PR #15 at 1210c8cff9dda1e86ca66654bb40eccdc2dbac0e and docs/BANDIT-001.md; map reusable implementation and integration dependencies against current canonical | QUEUED |
| AFK-040 | FUT-BANDIT | OSRS-only companion contract | Define supported questions, scope boundaries, abstentions and examples; shared intelligence is sole authority, no unrelated assistant features | QUEUED |
| AFK-041 | FUT-BANDIT | Typed read-only service access | Map existing account/combat/progression/XP/history query interfaces and missing fields; no duplicate calculators or database | QUEUED |
| AFK-042 | FUT-BANDIT | Evidence-grounded answer fixtures | Create independent questions and expected evidence for unknown, stale, verified zero, contradictory and current facts | QUEUED |
| AFK-043 | FUT-BANDIT | Account isolation and conversation | Design cross-account switch/logout/goal memory tests, redaction and local history lifecycle; no real user data | QUEUED |
| AFK-044 | FUT-BANDIT | Self-contained delivery feasibility | Compare deterministic baseline with optional local model packaging/resource/licensing constraints; reconcile 10 MB plugin cap, distinguish bundled model from optional external service; no deployment | QUEUED |
| AFK-045 | FUT-BANDIT | Resource and latency budget | Recover measured harness results, define realistic concurrent RuneLite acceptance and pause/cancel criteria; escalate real profiling to Work | QUEUED |
| AFK-046 | FUT-BANDIT | Trust and action boundaries | Document untrusted knowledge/prompt handling, read-only tools, no gameplay automation, no unsupported advice; test examples | QUEUED |
| AFK-047 | FUT-BANDIT | Handoff and roadmap | After 037–046, consolidate reusable evidence, decisions, blockers and smallest future vertical slice; no model reselection or active implementation | QUEUED |
| AFK-048 | FUT-STUDIO | Existing Studio archive | Locate R01 and later owner handoffs; inventory verified editor functionality, exports and remaining issues without redesign | QUEUED |
| AFK-049 | FUT-STUDIO | Protected LEGO contract | Map editable visual properties vs protected data/functional controls; propose schema-validation fixtures | QUEUED |
| AFK-050 | FUT-STUDIO | Design roundtrip | Define save/export/import roundtrip scenarios, version compatibility and undo/redo acceptance; reuse actual formats | QUEUED |
| AFK-051 | FUT-STUDIO | Asset authoring workflow | Index approved master/runtime art, provenance, sprite restrictions and skin preview validation; no generated replacement art | QUEUED |
| AFK-052 | FUT-STUDIO | Studio usability research | Archive existing design decisions and identify independently testable desktop editor issues; no changes to approved plugin panels | QUEUED |
| AFK-053 | FUT-PF | Pathfinder research archive | Index verified dev/pf-prep-001 @ 4bad89ddd70b7cb8de7a7e4b174505732c603521, ENGINE/SIM handbacks and known results, without touching PF-01 | QUEUED |
| AFK-054 | FUT-PF | Future goal inventory | Extract existing proposed goals from prior research; prioritize by player value, dependency and knowledge availability; avoid current DS1/Bowfa/skill catalog implementation | QUEUED |
| AFK-055 | FUT-PF | Discovery evaluation design | Define independent future discovery examples for novice/advanced/iron accounts, completed goals and uncertain evidence; no changes to active engine | QUEUED |
| AFK-056 | FUT-PF | New-player research synthesis | Index existing newcomer research and actionable findings, distinguish anecdotes from verified facts; reuse sources rather than repeat daily searches | QUEUED |
| AFK-057 | FUT-PF | Knowledge maintenance | Define source provenance, change detection, license evidence and stale catalog review requirements using current spec; no new infrastructure | QUEUED |
| AFK-058 | FUT-GIM | Group Ironman scope | Recover prior GIM decisions, distinguish personal from group-owned evidence and unsupported visibility; proposed scope only | QUEUED |
| AFK-059 | FUT-GIM | Group privacy and eligibility | Research read-only supported group evidence, consent/account isolation, trade/storage constraints and negative tests; no speculative live access | QUEUED |
| AFK-060 | FUT-GIM | Shared-resource scenarios | Design synthetic individual vs group availability and unavailable-group-evidence cases; no duplicate shared account engine | QUEUED |
| AFK-061 | FUT-BOUNTIES | Deferred Bounties archive | Preserve approved concept and donor feature map; note deliberate exclusion from initial release and criteria for reconsideration | QUEUED |
| AFK-062 | FUT-RELEASE | Production shell archive | Inspect PR #16 at f5409be2585cb751af2de3cffaa0951bb32f2ae1; preserve actual gate results and remaining integration requirements; no shell activation | QUEUED |
| AFK-063 | FUT-RELEASE | Support and diagnostics readiness | Map existing support/diagnostic workflow and safe redacted reporting; propose owner-facing troubleshooting checklist | QUEUED |
| AFK-064 | FUT-RELEASE | Future release documentation | Inventory existing license, notices, user instructions and feature availability evidence; identify missing docs without declaring release ready | QUEUED |
| AFK-065 | FUT-ARCHIVE | Project decision register | Index actual owner-approved UI, asset, navigation and architecture decisions from source artifacts; mark inaccessible references rather than recreating them | QUEUED |
| AFK-066 | FUT-ARCHIVE | Deferred ideas register | Recover documented experimental ideas and decisions, record why deferred, dependencies and criteria for reconsideration; no invention of features to inflate queue | QUEUED |

## Gameplay knowledge tier — shared intelligence research
Use pinned existing donor research first, then current official game updates, OSRS Wiki mechanics and reputable player strategies. Research online when the assigned task is dispatched. Capture source URL/revision, retrieval date, actual requirements, unlocks, account/world eligibility, gear and supplies, costs, throughput ranges and assumptions, uncertainty, risk, alternatives, and recommendation rationale. Community throughput is an estimate, not universal truth. Do not copy entire guides or distribute uncleared content; preserve provenance and license status. Candidate facts should be machine-readable where appropriate, not merely prose. Reuse shared calculators and knowledge contracts; no parallel pet/gear/progression engine. Distinguish level recommendations from hard eligibility. For pets, distinguish per-roll rate, rolls/hour, expected time and probability by time; no guaranteed drop or invented throughput. Wilderness risk must be explicit. These are research-only and non-release-blocking; skip overlap with active engineering.

| ID | PAR | Task | Concrete deliverable / finish line | Status |
|---|---|---|---|---|
| AFK-067 | KNOW-PETS | Pet method evidence contract | Map existing donor and Feral Friends knowledge; define reusable method facts and one sourced example | QUEUED |
| AFK-068 | KNOW-PETS | Rocky | Compare stalls, pickpocketing and other eligible methods by unlock, level, intensity, throughput and training value | QUEUED |
| AFK-069 | KNOW-PETS | Beaver | Compare Woodcutting methods by level, axe, access, banking and pet efficiency | QUEUED |
| AFK-070 | KNOW-PETS | Heron | Compare Fishing methods by level, equipment, intensity and pet rolls, including Ironman utility | QUEUED |
| AFK-071 | KNOW-PETS | Rock golem | Compare Mining methods by level, access, gear, intensity and pet rolls | QUEUED |
| AFK-072 | KNOW-PETS | Giant squirrel | Compare Agility methods by access, lap time and pet chance; separate XP and marks tradeoffs | QUEUED |
| AFK-073 | KNOW-PETS | Rift guardian | Compare Runecraft methods, level/altar access, essence logistics and rolls | QUEUED |
| AFK-074 | KNOW-PETS | Tangleroot | Compare eligible Farming methods, seed cost and growth cycles; active vs calendar time | QUEUED |
| AFK-075 | KNOW-PETS | Baby chinchompa | Compare Hunter methods by unlocks, equipment, risk, variants and pet rolls | QUEUED |
| AFK-076 | KNOW-PETS | Other skilling and minigame pets | Inventory verified remaining methods; split further tasks only for material gaps | QUEUED |
| AFK-077 | KNOW-PETS | Early-account boss pets | Compare accessible hunts and actual requirements, cost and realistic encounter throughput | QUEUED |
| AFK-078 | KNOW-PETS | Mid-progression boss pets | Compare unlocked hunts, learning overhead, gear and quest bottlenecks | QUEUED |
| AFK-079 | KNOW-PETS | Advanced boss pets | Compare higher-requirement solo/group hunts, phase mechanics, supply and risk tradeoffs | QUEUED |
| AFK-080 | KNOW-PETS | Pet recommendations | From sourced records, design account-aware ranking examples for fastest chance, passive training, low cost and low intensity | QUEUED |
| AFK-081 | KNOW-PETS | Probability verification | Independently check donor chance formulas and time estimates; verify independent-roll assumptions and variable rates | QUEUED |
| AFK-082 | KNOW-PROG | Early Ironman strategies | Research practical resource/unlock routes and alternatives outside active Pathfinder catalog scope | QUEUED |
| AFK-083 | KNOW-PROG | Main-account strategies | Compare buying, gathering and unlock routes with realistic requirements and cost assumptions | QUEUED |
| AFK-084 | KNOW-PROG | Training method research | Inventory useful gaps in existing skill knowledge; prioritize distinct sourced methods by account stage, costs and intensity | QUEUED |
| AFK-085 | KNOW-PROG | Recurring activities | Source eligible recurring activities, reset mechanics, account benefit and opportunity costs; avoid duplicate Home implementation | QUEUED |

## Master compilation and engineering handoff
Individual receipts are inputs, not a deliverable by themselves. When a coherent domain has enough relevant evidence to implement an independently useful vertical slice, dispatch a MASTER compilation task before accumulating more unrelated research in that domain. Read all associated receipts across the inboxes; reconcile contradictions, duplicates, stale facts, source/rights gaps and failures. A master package may include unresolved items only if explicitly separated and not required for the proposed implementation.

Publish each versioned master package on afk/unverified under research/afk/masters/<domain>/<version>/ with START-HERE.md (scope and readiness), SOURCES.md (pinned provenance and rights), KNOWLEDGE.json or appropriate existing schema-compatible data (if applicable), IMPLEMENTATION.md (actual current code paths, integration steps, existing shared services to reuse, dependency/conflict check, non-goals), ACCEPTANCE.md (independent expected outcomes and reproducible tests), and MANIFEST.md (receipt IDs, exact source pins, known gaps, recommended engineer). Use existing schemas and formats rather than inventing infrastructure. Do not duplicate raw reports: link immutable receipts and extract the useful facts. If a domain is archival rather than implementation-oriented, publish an indexed decision/result register and a concrete continuation point instead. Keep private archives private.

Readiness gate: coherent scope, sufficient verified or independently reviewable facts, source/rights status, current target baseline, no unresolved critical dependency, actionable acceptance cases. Label PACKAGE_CANDIDATE_UNVERIFIED until independent review. Then label READY_FOR_IMPLEMENTATION only with a reviewer receipt. A reviewed package is not shipped code. Route implementation to normal ChatGPT for bounded static patches, Work Mode for native/executable work, Claude for complex Java/integration, preserving active ownership. If insufficient evidence, enumerate precise missing inputs, add only useful follow-up tasks or escalate. No arbitrary receipt count; completeness and usefulness decide. Queue master tasks are conditional and become eligible as their required inputs accumulate; a dispatch can choose a ready master before more individual research, with an explicit reason. Retain historical versions and supersession links. Keep a master index on afk/queue (research/afk/MASTER-INDEX.md), recording domain, receipt coverage, readiness, latest package link and reviewer/implementation assignment. Update index only with actual evidence.

| ID | PAR | Task | Concrete deliverable / finish line | Status |
|---|---|---|---|---|
| AFK-086 | MASTER | Activity recognition package | Compile AFK-001–009 or a coherent verified subset into exact event mappings, regression vectors and integration handoff | QUEUED |
| AFK-087 | MASTER | History and loot package | Compile AFK-010–015 into import, dedup, session/trip and search implementation slices | QUEUED |
| AFK-088 | MASTER | Banked XP package | Compile AFK-016–024 into sourced calculation parity cases and concrete integration handoff | QUEUED |
| AFK-089 | MASTER | Bandit companion package | Compile AFK-037–047 into archived evidence, typed query contract and recommended deferred vertical slice | QUEUED |
| AFK-090 | MASTER | Studio package | Compile AFK-048–052 into verified editor contracts and next implementation scope | QUEUED |
| AFK-091 | MASTER | Pathfinder future research package | Compile AFK-053–057 and relevant progression research without changing active PF-01 | QUEUED |
| AFK-092 | MASTER | GIM package | Compile AFK-058–060 into scoped evidence/requirements and acceptance examples, pending approval | QUEUED |
| AFK-093 | MASTER | Pet hunting knowledge package | Compile AFK-067–081 into source-backed methods and account-aware recommendation cases usable by Feral Friends, Pathfinder and Bandit | QUEUED |
| AFK-094 | MASTER | Gameplay progression knowledge package | Compile AFK-082–085 and existing relevant research into reusable knowledge records and implementation-ready slices | QUEUED |
| AFK-095 | MASTER | Project archive and release preparation | Compile relevant AFK-025–030 and 061–066 into decisions, provenance and pending gates, not release certification | QUEUED |

## Receipt status vocabulary
QUEUED; CANDIDATE_UNVERIFIED; ESCALATED; VERIFIED (independent evidence); DELIVERED (canonical receipt); SKIPPED_DUPLICATE (link existing evidence).
Package-specific states: PACKAGE_CANDIDATE_UNVERIFIED; READY_FOR_IMPLEMENTATION (independent review receipt required). No task is complete for release merely because a candidate exists.
