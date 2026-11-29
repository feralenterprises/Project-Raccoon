# TPT / Project Raccoon — Functional Parity Recovery Plan

**Date:** 2026-11-29  
**Status:** Active owner-authorized recovery ledger; implementation and promotion remain subject to existing approvals.  
**Functional reference:** Burrow `eb962df3962eb56b258ee065e50c9ee1d457e479`  
**Raccoon audit baseline:** `0d34b5315c008154603bba147631464b1d71a9e7`  
**Owner test branch:** `test/r02-windows-playtest`

## 1. Mission

Finish migrating TrashPanda Tracker (TPT) into Project Raccoon. Burrow supplies the functional baseline; Raccoon supplies the modular architecture, evidence contracts and approved UI. Preserve working domain engines rather than rewriting them. A source port, passing CI run, completed-looking panel or merged PR is not functional acceptance.

Freeze discretionary expansion until core parity is demonstrated. Bandit AI, GIM Hub and standalone Studio work remain outside the immediate release scope. Do not silently remove or defer any other established capability. Keep `main` untouched until explicit release authorization. Preserve the complete distributable limit of 10,000,000 bytes; measure the actual packaged plugin, not the source archive or generated runtime cache.

## 2. Evidence and limits

The attached blind audit independently compared the two pinned snapshots (sections 4–16 and 18–19). It identifies 73 byte-identical Gear Lab Java files, a partial combat/activity migration, and six account observation categories disconnected from the active host. It did not verify either project in a signed-in client; private Raccoon assets were absent and the bank performance suite timed out. Its numerical scores are judgments, not release measurements. The current owner observations below supplement the audit rather than being findings of that audit. Verify Burrow's exact original behavior when establishing each detailed acceptance criterion; source presence alone is not proof that the donor feature worked.

## 3. Non-negotiable acceptance process

For every capability, record: stable ID; exact donor path/commit; donor behavior and evidence; destination path/commit; live inputs; output/UI/controls; persistence and account scope; missing/unknown/stale behavior; regression tests; CI receipt; native acceptance; residual gaps; owner disposition. Use one authoritative ledger instead of competing status documents.

Allowed states: NOT INVENTORIED, MISSING, PORTED, WIRED, AUTOMATED VERIFIED, NATIVE VERIFIED, BLOCKED, OWNER DEFERRED. A feature can be partially implemented; separate each distinct sub-capability rather than marking the entire feature done. Only mark NATIVE VERIFIED for the specific behavior demonstrated in a real client. Record whether owner acceptance is required. Reopen an accepted checkpoint if new evidence invalidates it.

Every confirmed defect gets a permanent red/green regression, or an explicitly documented blocker and owner disposition. Independently review account boundaries, lifecycle, concurrency, game interface interaction and release changes. Keep unrelated changes out. Preserve existing UI visual decisions and authentic OSRS sprites wherever appropriate. Use bounded, event-driven client observations and off-EDT computation; no game automation. Test on the canonical playtest branch, not a separate owner checkout. Promote exact reviewed revisions with clear CI and blocker receipts; no release claims from native playtest alone.


## Living ledger maintenance (owner-authorized 2026-11-29)

This file is the authoritative TPT parity backlog, linked from roadmap issue #1. Read the latest canonical playtest revision before starting or handing back any work. Solis is the single canonical ledger/status writer; implementation agents must include their proposed row updates and exact evidence in the same PR/handoff as the code fix. Do not maintain competing authoritative lists or silently advance a dependency.

- Keep stable PAR IDs; split broad rows into numbered child IDs (e.g. PAR-02.01) with exact donor/target paths, workflow, current state, dependency and acceptance evidence. New confirmed defects get a row or child ID immediately. Record unknown scope as NOT INVENTORIED, not passed.
- Update the affected row at each handoff: current status, implementation SHA/PR, independent review and red/green regression evidence, CI run at the tested SHA, actual native acceptance (or explicit blocker), remaining work and owner disposition. Do not call a fix complete merely because it compiles, merges or passes isolated tests.
- The active ledger must show unresolved work only once. Once a specific workflow is fully accepted, move its complete entry and evidence receipt to the Completed / accepted archive below; remove it from the active backlog, not from project history. Keep a partially accepted parent active until all required children are accepted or explicitly owner-deferred. Preserve historical native observations and label them superseded/resolved with the relevant ID rather than erasing evidence.
- Owner-deferred items belong in the Deferred archive, with explicit owner decision, reason and resumption condition. No silent scope reductions. A regression reopens the same ID immediately, retains the prior receipt and blocks dependent acceptance until reverified. Never delete permanent regression tests because a row was closed.
- The active freeze, incomplete account intelligence and other owner observations are outstanding until evidence demonstrates otherwise. For native gates use the canonical test/r02-windows-playtest branch and PLAY-RACCOON.cmd; no separate owner checkout. Risk-based independent review and FERAL-VERIFY-001 remain mandatory. Keep main untouched absent explicit owner authorization. Documentation-only changes do not authorize merges, releases or code changes.
- Reconcile the ledger and roadmap #1 at every canonical promotion and owner test report. Report compact counts, changed IDs, blockers and next dependencies, not another general audit. If concurrent work changed the branch, refresh/reconcile before updating; do not force-push or overwrite others' changes.

## 4. Ordered recovery ledger (active)

| ID | State (initial triage) | Capability | Current baseline | Required result / acceptance |
|---|---|---|---|---|
| PAR-00 | NOT INVENTORIED | Authoritative feature inventory | Blind audit gives broad comparison, not exhaustive workflow inventory | Convert every relevant Burrow sub-capability into a row with source mapping, dependencies and explicit disposition. Do not repeat the general comparison. |
| PAR-01 | BLOCKED | Navigation/input responsiveness | Owner reports inputs froze when navigating Bank Memory → Quests; bank performance audit inconclusive | Capture exact run logs and thread diagnostics; identify root cause; add red/green transition regression; test cold/warm bank, category/search/scroll, Quests and Settings, with normal gameplay responsive. No assertion of fixed without native proof. |
| PAR-01.01 | WIRED | Persistent freeze evidence | Source-confirmed: EdtWatchdog only reports after recovery; RunRecord can reject stack text with unsafe characters | Candidate records a bounded in-flight sample before recovery and normalizes code-frame characters. Target `src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/EdtWatchdog.java`; regression in `LiveTests.watchdog`. Root cause of owner freeze remains BLOCKED; red/green, independent review, CI and native evidence pending. |
| PAR-02 | PORTED | Account intelligence | Four integrated categories; six isolated adapters from #13 not wired | Include and connect account type, quest/QP, diaries, Slayer, collection and official KC. Test each real evidence acquisition path and saved/unknown states, including account switch/relog. Never invent completion or count unsupported data as verified. |
| PAR-02.01 | PORTED | Exact quest-point observation | Adapter watches QP changes but does not capture the counter | Donor `Project-Burrow/src/main/java/gg/feral/burrow/runelite/BurrowPlugin.java` reads VarPlayerID.QP (0–500) after the same-login survey. Target `playtest/account-observation/src/main/java/com/feralenterprises/raccoon/playtest/r02/intelligence/RuneLiteAccountObserver.java`; capture typed counter with own provenance, stale on rescan and invalid input, no inferred zero. Seven isolated regression assertions and CI task; execution and review pending. Not wired to host, persistence or panels; activation blocked by PAR-01. |
| PAR-02.02 | PORTED | Typed quest and diary projection | Isolated ledger not connected to canonical snapshot; rescans could leave unvisited rows marked current | Candidate `QuestDiaryProjection.java` projects same-scope quest state, separate QP and diary-tier evidence into `FixtureSnapshot`. Rescan invalidates unvisited rows; no inference from missing flags/counts. Twelve new isolated assertions. Stacked on PAR-02.01; host activation, persistence, account mode, Slayer, Collection Log and KC remain open; CI and independent/native evidence pending. |
| PAR-02.03 | PORTED | Typed account mode and Slayer projection | Existing observer captures facts but shared snapshot has no typed consumer | `ModeSlayerProjection` adds scoped account type and coherent Slayer fields to `FixtureSnapshot`. Matching observation time, provenance and freshness required; ended/unresolved tasks cannot inherit earlier targets; raw master ID retained, no guessed name. Twelve new isolated assertions. Stacked on PAR-02.02. Host activation, persistence, panel consumers and independent/native review pending. |
| PAR-02.04 | PORTED | Collection and official count projection | Native reader retains exact namespaces and positive collection evidence, no shared consumer | `LogProjection` retains raw long counts, positive item IDs, name notices and page totals; only explicitly reviewed identities can reach legacy KC/pet fields; completion/chest/slayer counts remain separate. Fourteen synthetic assertions (including latest-count conflict tests). Full private catalogue identity mapping, conflict review, host activation, persistence and native verification remain open; no claim of full coverage. |
| PAR-02.05 | PORTED | Scoped bounded publication bridge | Isolated observers and projections need safe handoff to the shared host | `AccountPublication` authenticates batches, fences by exact scope and binding generation, requires one consumer, refuses replay via ledger, retires on overflow, and rejects old-login deliveries. Optional `LiveSnapshots.build` overload discards refused projections; default path unchanged. Thirteen isolated assertions; no activation or persistence. CI, critical review and native evidence pending. |
| PAR-02.06 | PORTED | Versioned per-account history | Intelligence observations need historical restore without replacing live evidence | `AccountHistory` bounded typed codec, opaque account header, atomic sidecar write on existing store worker, identical-byte skip, malformed/foreign refusal, scope/generation-fenced restore via `AccountPublication`. Fifteen synthetic checks. No production scheduling, cache-worker hookup or live activation yet. Storage format is candidate-only; independent review, CI and native receipts pending. |
| PAR-03 | WIRED | Gear Lab / Best in Bank | Shared calculation engine ported; owner Vorkath Ranged shows no usable kit; Zulrah behavior also questioned | Recover full donor configuration and planning workflow. Separate known owned gear from encounter readiness; keep missing requirements visible, never falsely mark ready. Validate styles, methods, hybrid swaps, item variants, supplies, quantities, quest/level/boost inputs, and same-account freshness. Use Vorkath, Rex, KQ, Zulrah and representative encounters. |
| PAR-04 | MISSING | Wilderness safety | Restricted planner exists; owner reports missing warning | Recover donor warning and risk-policy presentation. Validate representative Wilderness bosses and activities, restrictions, protected items and budget controls as applicable; never expose an unsafe owned-gear recommendation. Do not change the existing owner policy without approval. |
| PAR-05 | PORTED | Loadouts and native bank preparation | Named setups/sidebar pre-pot partial; currently worn positions and native buttons absent | Preserve exact equipment slot positions; recover save/select/delete/restart workflows and donor user-driven bank equipment and pre-pot UI. Restore relevant stock and boost checks. Review RuneLite policy/API and lifecycle before enabling any bank widget integration. No automated withdrawals, equipping or consumption. |
| PAR-06 | PORTED | Bank Memory/item art | Partial valuation; #12 cache source merged but live wiring pending; owner reports raw IDs and clipping in drops | Connect cache safely, preserve quantity variants and authentic sprites; no invented names/prices. Validate cold/warm cache, bounded native reads and cleanup, stale bank labels, partial valuation and rare-drop art scale/bounds. Confirm exact affected visual surface before fixing. |
| PAR-07 | MISSING | Pathfinder and Home guidance | Narrow Elf/Bowfa progression; broad Burrow engine not recovered | Map and port donor goal registry, quest/diary dependencies, skill/resource requirements, stockpiles, action budgets, recipes, progression graphs, and relevant Home suggestions. Offer multiple feasible methods with tradeoffs and player choice, never recommend completed goals as next steps. Validate across account stages/modes with verified evidence and unknown states. |
| PAR-08 | PORTED | Chronicle / Bounties / Friends | Reference/partial UI; live observation coverage lacking | Wire verified KC, collection, quest and Slayer evidence into panels; recover donor pet tracking and progress, milestone notifications and Bounties verification. Distinguish actual acquisition from preview or unsupported data. No invented weaknesses or drops. |
| PAR-09 | WIRED | Current Activity | Owner verified Woodcutting detection, logs, XP and active timer; Prison of Raeun missing; other signals/history incomplete | Recover missing activities based on verified donor or RuneLite signals, including Raeun if supported by current client; restore menu-action and Slayer signals where permissible, daily/all-time totals, session lifecycle. Native test supported and unsupported activities, idle/resume, rates, relog. Show “Warming up…” while valid rate samples accumulate; “Calculating…” for pending ETA; reserve unavailable for genuinely absent evidence. Fix title wrapping and misleading signed-in “Account unavailable” wording. |
| PAR-09.01 | WIRED | Current Activity pending evidence and signed-in heading | Source-confirmed: ActivityModel discards Burrow's warming-up tag and labels a live account without activity as unavailable | Candidate changes only the display mapping; donor `Project-Burrow/src/main/java/gg/feral/burrow/core/activity/CurrentActivityText.java` at pinned donor; target `src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/activity/ActivityModel.java`. Public regression `activityParityTests`; red/green and pinned CI pending, independent review and owner native check outstanding. Not accepted. |
| PAR-10 | MISSING | Feral Files / historical loot and trips | Broader donor services; no equivalent live import found | Recover loot intake, encounter/session history, supply use, trip debrief, death-risk evidence and historical persistence. Optional RuneLite Loot Tracker import is user-triggered, read-only, profile-aware, previewed and deduplicated; no continuous sync. |
| PAR-11 | PORTED | XP Stash | Reimplemented calculator; parity not established | Compare recipes, quantities, secondary inputs, skill/quest constraints, bank data and outputs against donor Banked Experience integration; test edge cases and actual account results. Preserve source license notices. |
| PAR-12 | BLOCKED | Assets and production assembly | External art dependencies, development host and production shell separate | Integrate approved runtime assets and actual core/panels into compliant production package; preserve high-res masters separately; validate resources, licenses, classpath, normal-client startup and official Hub checks. Enforce 10 MB whole artifact cap. No feature removal to meet cap without owner approval. |
| PAR-13 | BLOCKED | Final parity and release gate | Neither archive certified production-ready | Full row-level evidence, native side-by-side workflows, no unresolved critical regressions, exact SHA CI, private asset checks, packaging/size and explicit owner release approval. Document any accepted deviations. |

## 5. Native observations already available

These are scoped observations from the owner, not claims that an entire panel passed:

- Toolbar raccoon mask visible in actual RuneLite; accepted visual check.
- Account Capture 4/10, with 3 verified and 1 saved in screenshot; six unavailable. Verify each category after live wiring. Do not confuse saved bank with current bank evidence.
- Woodcutting detected; displayed 21 seconds active time, nine oak logs, 338 XP and a level-progress value. Rate warm-up and idle/resume not accepted yet. The screenshot is evidence of displayed values, not a full numerical accuracy benchmark.
- Prison of Raeun displayed Activity unknown; recovered agility table lacks that course. Source-backed coverage addition needed.
- Vorkath Ranged Best in Bank withheld the kit with a venom protection blocker. Reviewed adapter suppresses INVALID plan gear and pre-pot. Preserve safety warning while separating valid owned equipment from readiness. Native verification outstanding.
- In-game bank/pre-pot buttons missing (known unimplemented workflow). Sidebar preparation notes are not equivalent to native controls.
- Zulrah and Wilderness boss behavior questioned by owner; establish exact reproduction and compare donor behavior. Missing Wilderness warning is an owner-reported defect.
- Rare-drop/art clipping reported; determine renderer bounds and verify actual images before assigning cause.
- Bank Memory → Quests froze inputs. Do not downgrade or treat as fixed from passing synthetic tests.
- Quest data remains unavailable pending live observation integration.

## 6. Execution and handoff

First, refresh canonical SHA and check active PRs/assignments to avoid duplicate work. Use the blind audit and existing recovery reports as inputs, not a reason to commission another general audit. Solis maintains the single ledger; agents submit exact evidence and do not independently promote or close dependent work. Assign independent bounded lanes where dependencies permit. Prioritize the freeze diagnosis, live account intelligence, and complete combat workflows. Progression migration can be inventoried in parallel but must consume the same shared account truth. Integrate in small verified checkpoints rather than one giant merge.

Every handoff must provide: changed capability IDs; what changed; exact commit/PR; source and target mapping; red/green checks and actual CI results; screenshot/recording or explicit blocker; at most three owner actions; remaining defects; next dependency. Distinguish local tests, synthetic harnesses, native owner observations, private checks and production qualification.

## 7. Instructions for the next agent

Use this plan and the original blind technical audit to populate and maintain an executable, feature-level migration ledger. Expand the broad rows into distinct donor workflows from the actual repositories, not generic descriptions. Identify already-working features, disconnected engines, partial ports, missing capabilities, and intentional owner-approved deviations. Do not redo the general audit or polish its prose instead of recovering functionality. Return a prioritized implementation dispatch with clear dependencies, acceptance criteria, and existing source locations. Do not claim code has been changed unless you actually changed and verified it. Do not merge or change main without owner authorization.

**Source:** Project_Raccoon_vs_Burrow_Blind_Technical_Audit(1).md, especially sections 4–10, 11–16, 18–19; subsequent owner native playtest observations and prior repository integration receipts. This plan proposes prioritization and acceptance criteria; it is not an independently reproduced full source audit or verified completion report.

## Completed / accepted archive

No full PAR checkpoint accepted at initialization. Scoped native observations above do not close entire checkpoints.

| ID | Accepted workflow | Commit / PR | Regression / CI / native evidence | Accepted date / reviewer | Residual caveats |
|---|---|---|---|---|---|

## Deferred archive

Bandit AI, GIM Hub and standalone Studio remain explicitly outside immediate core parity scope; no other donor capability is implicitly deferred.

| ID | Deferred workflow | Owner decision / date | Reason | Resumption condition |
|---|---|---|---|---|


### Consolidated recovery candidate (2026-11-29)

Draft PR #26 is the integration review target for PAR-01.01, PAR-02.01–06, and PAR-09.01. Earlier drafts #19–25 retain component receipts, not separate promotion targets. Component CI: #19–23 all five jobs passed; #24 Linux observation suite 111 assertions passed; #25–26 checks pending at consolidation. Component receipts do not qualify the combined tree. Independent review, executed red baseline, native acceptance and full parity remain outstanding. PAR-01 remains blocked pending native freeze diagnosis; account observers are not active. Before worker hookup: load-before-write or same-account merge, write coalescing on existing worker, bounded scheduling, lifecycle cancellation, and no blocking disk work on EDT or game thread. Before activation: reviewed catalogue mappings, scope fences and independent lifecycle/performance review. Main and canonical playtest unchanged; no promotion authorization.
