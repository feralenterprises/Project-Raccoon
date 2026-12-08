# Permanent finding registry

Baseline [`a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc`](https://github.com/feralenterprises/Project-Raccoon/commit/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc), pinned from `test/r02-windows-playtest`. Evidence starts at [#123](https://github.com/feralenterprises/Project-Raccoon/issues/123). Every ID below is investigated at that exact commit. Status applies to the stated workload. Preserve IDs if later evidence disproves or supersedes the result.

Severity: High 5, Medium 13, Low 3. Verification: VERIFIED 6, SOURCE CONFIRMED 7, SUSPECTED 1, NOT REPRODUCED 4, ENVIRONMENT BLOCKED 3.

## PERF-F001 — Hidden pages rebuild on equivalent live revisions

**High · VERIFIED**

**Reproduction and impact**

Run RefreshProbe counts, then lean. Visit all routes, select Home and publish 30 equivalent revisions. The lean run used 156.8 ms median, 217.8 ms p95 and 64.8 MiB allocated per revision. Activity, Files, Capture, XP Stash, Quests, Friends, Tools, Chronicle and Pathfinder changed components while detached from the viewport.

**Trigger, thread and cause**

Every accepted same-scope revision can notify every cached route. EDT. Scope subscriptions are working as written. The dispatch lacks visibility and dependency gating for presentation.

**Candidate, dependencies and acceptance**

Add a per-page displayed evidence version and a deferred latest-only refresh on show. Preserve account isolation, scroll/focus and continuous collectors. Depends on shell visibility semantics and scope fencing. Accept when unchanged hidden revisions create zero view components and catch-up renders the latest evidence once.

[FixtureDispatcher](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/fixture/FixtureDispatcher.java#L109-L128) · [R02Composition](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/assembly/R02Composition.java#L195-L280) · [RaccoonShell](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/main/java/com/feralenterprises/raccoon/ui/shell/RaccoonShell.java#L452-L488)

## PERF-F002 — Boss Chronicle dominates equivalent refresh cost

**High · VERIFIED**

**Reproduction and impact**

Run RefreshProbe lean and without-chronicle. With all routes mounted, one equivalent revision added and removed 63 Chronicle components counted per fixture revision. The ablation lowers median 156.8 → 10.7 ms and average allocation 64.8 → 1.20 MiB per equivalent revision. Separate JVMs and mixed workload limits apply.

**Trigger, thread and cause**

Each snapshot rebuilds totals and all matching index rows, or active detail, on EDT. The row path recreates scaled portrait and style icons.

**Candidate, dependencies and acceptance**

Gate on displayed KC/access/record versions, retain row identity and share scaled icon variants where safe. Keep search, detail, modal and accessibility behavior. Depends on asset/theme identity and F001. Accept no index rebuild on XP-only changes and targeted updates on KC/access changes.

[ChroniclePanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/chronicle/ChroniclePanel.java#L127-L138) · [ChroniclePanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/chronicle/ChroniclePanel.java#L216-L280) · [CombatUi](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/outfit/CombatUi.java#L89-L96) · [CombatUi](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/outfit/CombatUi.java#L128-L136)

## PERF-F003 — Pathfinder first open and duplicate refresh

**High · VERIFIED**

**Reproduction and impact**

Run PathfinderProbe with the pinned lane ZIP, Song of the Elves, 800 bank item types. Issue #123 measured 520–637 ms cold first open. Fifty XP-only revisions rebuilt 100 sidebars and allocated 2.56–2.70 MiB per revision. Wave 01 confirmed 60 adds on 30 XP revisions.

**Trigger, thread and cause**

Every same-scope publication builds planner evidence; relevant change can plan synchronously and render through both goal and snapshot callbacks on EDT.

**Candidate, dependencies and acceptance**

Reuse prepared knowledge, move planning off Swing and unify render callbacks. Coordinate with Pathfinder owner before edits. Preserve XP-sensitive gates and latest account/goal authority. Accept one render for one relevant revision and zero for equivalent evidence, with no stale map publication.

[PathfinderPanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/PathfinderPanel.java#L75-L129) · [GoalSession](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/pathfinder/GoalSession.java#L74-L125)

## PERF-F004 — Cold hybrid solver and Best in Bank retries

**High · VERIFIED**

**Reproduction and impact**

Run AdvisorProbe with the built RuneLite 1.13.8 host and synthetic 800-item bank. Issue #123 measured cold Zulrah hybrid 2.54 s, cached 2.4 ms, uncached Vorkath ranged 174 ms. Run BankPlannerProbe for 2 seconds of artificial 25 ms evidence churn, 3.26 s end-to-end in the worker.

**Trigger, thread and cause**

On-demand shared planner, per changed evidence/selection. Tokens prevent stale delivery but an active solve can outlive supersession. Retry backoff uses the same worker. Test fixture outcomes were NOT_READY.

**Candidate, dependencies and acceptance**

Reuse equivalent solver stages and add cancellation boundaries that preserve correctness and stale-plan fencing. Depends on evidence key correctness and solver parity. Accept lower p95 for fresh/changed hybrid output in fixture and actual play while current plan output remains correct.

[BurrowCombatAdvisor](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/com/feralenterprises/raccoon/playtest/r02/combat/BurrowCombatAdvisor.java#L579-L668) · [BestBankPreloader](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/gg/feral/burrow/core/BestBankPreloader.java#L309-L407)

## PERF-F005 — XP-only event copies the unchanged bank

**Medium · VERIFIED**

**Reproduction and impact**

Run SnapshotBench with zero versus 1,400 bank entries/descriptions, 1,000 warm samples each. Issue #123 measured 8.0 versus 519.3 KiB per observation/projection and 0.322 ms p95 with bank.

**Trigger, thread and cause**

Every XP or eligible carried event rebuilds an immutable account reading on client thread and projects the bank on EDT. EDT slot coalescing is downstream.

**Candidate, dependencies and acceptance**

Reuse account-bound bank and metadata slices; revision changes only when evidence/custody changes. Depends on capture and historical provenance. Accept materially reduced allocation and immediate valid equipment/inventory evidence.

[R02PlaytestPlugin](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02PlaytestPlugin.java#L359-L364) · [R02PlaytestPlugin](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02PlaytestPlugin.java#L862-L899) · [LiveObservation](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/LiveObservation.java#L33-L48) · [LiveSnapshots](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/LiveSnapshots.java#L100-L119)

## PERF-F006 — Base saves can fill the shared persistence FIFO

**High · VERIFIED**

**Reproduction and impact**

Run RefreshProbe. Park the store worker with a latch, submit 80 alternated carrying changes with a 1,400-item bank, then release. Zero writes while parked and 80 writes after release verify queued amplification. The probe is fault-injected.

**Trigger, thread and cause**

On changed base evidence, EDT formats Properties and enqueues each save; the worker shares the FIFO with bounded intelligence, session and final writes. Normal burst duration on Windows unknown.

**Candidate, dependencies and acceptance**

Coalesce replaceable base checkpoint saves per account, preserve final admission and durable latest evidence. Test stalled worker, A/B switches, disposal and disk fault recovery. Accept bounded queue depth with final records drained in order.

[AccountStore](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/AccountStore.java#L194-L257) · [AccountStore](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/AccountStore.java#L280-L358)

## PERF-F007 — Pending initial restore can publish more than once

**Medium · SOURCE CONFIRMED**

**Reproduction and impact**

Hold cold AccountStore read and inspect request callers and its callback list while sending repeated LiveFrame.publish calls for one scope. One disk read is shared. A waiter is appended on each pending request.

**Trigger, thread and cause**

While cold record pending, EDT enqueues callback; completion runs all, and same-scope callbacks can project/publish repeatedly. Impact counts on the live host remain unmeasured.

**Candidate, dependencies and acceptance**

Deduplicate by binding epoch/generation, preserving A→B→A restoration. Depends on distinct scope tokens. Accept one restore publication per live binding under bursts.

[LiveFrame](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/LiveFrame.java#L126-L151) · [AccountStore](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/AccountStore.java#L118-L150)

## PERF-F008 — Diagnostic file appends occur on callers

**Medium · SOURCE CONFIRMED**

**Reproduction and impact**

Follow RunRecord.event/file for game phase, bank capture receipt and lazy name audit. Reproduce with a sandbox slow filesystem and compare Swing dispatch, without injecting slowdown into the game account.

**Trigger, thread and cause**

Per logged receipt. Synchronized open/append/close on the caller, including EDT paths. Logs also retain lines for the host run. Windows file latency unmeasured.

**Candidate, dependencies and acceptance**

Route frequent receipts through bounded asynchronous logging, preserving terminal diagnostic evidence and privacy. Depends on event ordering and stop drain. Accept no ordinary file append on EDT and bounded memory under stress.

[RunRecord](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/RunRecord.java#L24-L76) · [R02PlaytestPlugin](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02PlaytestPlugin.java#L655-L662) · [R02PlaytestPlugin](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02PlaytestPlugin.java#L914-L930) · [HostLifecycle](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/HostLifecycle.java#L147-L168)

## PERF-F009 — Open native bank repeatedly builds unchanged layout candidates

**Medium · SOURCE CONFIRMED**

**Reproduction and impact**

Inspect R02SavedBankTabs.refresh and writeLayouts while a bank remains open and stock/plan is constant. Compare tick and qualifying script entry points. Actual CPU and native redraw behavior are unmeasured.

**Trigger, thread and cause**

GameTick client thread plus bank script callbacks. Existing equality guards skip unchanged writes and redraws after candidate work.

**Candidate, dependencies and acceptance**

Use independent stock/plan/layout versions, keeping real Bank Tags opening/scroll/search/interaction rules. Depends on retention and native acceptance. Accept no candidate rebuild on stable open ticks, preserve exact layouts and protections.

[R02PlaytestPlugin](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02PlaytestPlugin.java#L558-L620) · [R02SavedBankTabs](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02SavedBankTabs.java#L358-L387) · [R02SavedBankTabs](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02SavedBankTabs.java#L456-L499)

## PERF-F010 — Startup verifies shared archive through multiple readers

**Medium · SOURCE CONFIRMED**

**Reproduction and impact**

Run RefreshProbe first-start phase. Verified package plus lane load 4.23–4.96 s across the non-JFR runs. Trace LaneDiscovery and lane-specific readers to separate file reads, hash verification and decode.

**Trigger, thread and cause**

Per host startup off EDT. Multiple readers open and hash overlapping archive bytes. Total sample covers other package work and does not attribute time to the repeated reads alone.

**Candidate, dependencies and acceptance**

Share one immutable verified entry index across compatible consumers. Preserve all pin checks and lane failure behavior. Accept same verified artifacts with fewer full archive reads and a measured first-mount improvement.

[LaneDiscovery](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/LaneDiscovery.java#L81-L121) · [HomeInputs](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/home/HomeInputs.java#L80-L100) · [PlaytestSession](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/PlaytestSession.java#L50-L74)

## PERF-F011 — Refused native projection repeats base snapshot construction

**Medium · SOURCE CONFIRMED**

**Reproduction and impact**

Invoke LiveSnapshots.build with a projection predicate that returns false. Review authenticated binding gaps during login/hop. The first partial base projection is discarded and build runs again.

**Trigger, thread and cause**

Each refused projection in EDT. No attributable application timing; exact path is clear. A refusal cannot safely preserve partially written evidence.

**Candidate, dependencies and acceptance**

Determine binding availability before constructing projected data, or commit an isolated typed projection atomically. Depends on scope/generation invariants. Accept one base build on refusal and no foreign evidence.

[LiveSnapshots](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/LiveSnapshots.java#L60-L114) · [NativeAccountIntelligence](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/account-observation/src/main/java/com/feralenterprises/raccoon/playtest/r02/intelligence/NativeAccountIntelligence.java#L180-L190)

## PERF-F012 — Steady live updates unexpectedly return to Home

**Medium · NOT REPRODUCED**

**Reproduction and impact**

Run RefreshProbe counts through same-scope revisions and a synthetic reconnect while Bank Memory is selected. Same-account Bank remained Bank through neutral scope and recovery; other-account switch intentionally opened Home. No same-scope navigation reset observed.

**Trigger, thread and cause**

Navigation resets at scope changes, with special reconnect route retention. Native transitions may vary in phase sequences. No signed-in reproduction.

**Candidate, dependencies and acceptance**

Capture actual raw phases, account continuity and selected route. Depend on signed-in Windows. Accept keeping intended route on same-account reconnect with full disposal of stale page state.

[R02Composition](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/assembly/R02Composition.java#L149-L169) · [PlaytestSession](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/PlaytestSession.java#L245-L275)

## PERF-F013 — Equipment updates take keyboard focus from RuneLite

**Medium · ENVIRONMENT BLOCKED**

**Reproduction and impact**

Windows peer required. Start a Best in Bank plan, focus the game, swap gear and record focus owner before and after both publication and plan completion.

**Trigger, thread and cause**

Game-driven Outfitter body refresh has no explicit focus request at the audited callback. User-invoked detail paths and shell Back do. Offscreen cannot distinguish indirect focus migration after component removal.

**Candidate, dependencies and acceptance**

Capture client input and Swing focus transitions. Preserve user-initiated keyboard accessibility. Depends on real display/client. Accept game focus preserved across equipment/plan updates.

[OutfitPanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/outfit/OutfitPanel.java#L155-L176) · [OutfitPanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/outfit/OutfitPanel.java#L568-L581) · [OutfitPanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/outfit/OutfitPanel.java#L1385-L1420) · [RaccoonShell](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/main/java/com/feralenterprises/raccoon/ui/shell/RaccoonShell.java#L475-L488)

## PERF-F014 — Menus close or scroll resets during live updates

**Medium · ENVIRONMENT BLOCKED**

**Reproduction and impact**

Windows peer required. Open a Pathfinder action or sidebar menu and Quests search, scroll Chronicle and Bank, then send XP, bank and equipment changes. Record opener identity, selected route and viewport coordinates.

**Trigger, thread and cause**

Several views replace anchor components on EDT. Shell scope discard clears stored viewport; same-scope replacement and native popup closure have not been measured.

**Candidate, dependencies and acceptance**

Retain anchors on equivalent data and restore scroll only when a valid previous view remains. Depends on F001/F002/F003 and native reproduction. Accept an open menu retaining anchor and stable scroll across unrelated refresh.

[RaccoonShell](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/main/java/com/feralenterprises/raccoon/ui/shell/RaccoonShell.java#L432-L488) · [ChroniclePanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/chronicle/ChroniclePanel.java#L247-L268) · [QuestsPanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/quests/QuestsPanel.java#L96-L111) · [BankPanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/bank/BankPanel.java#L150-L180)

## PERF-F015 — Navigation accumulates listeners or old account pages after disposal

**Low · NOT REPRODUCED**

**Reproduction and impact**

Run 20 cycles across all 14 routes, then reconnect, change to B and dispose in RefreshProbe. Counts remained 14 mounts, 13 snapshot/appearance subscriptions and 11 UI listeners across navigation. Zero fixture/UI listeners after disposal.

**Trigger, thread and cause**

One initial subscription per route consumer, plus intentional hidden lifetime in F001. Native EventBus registration accumulation still requires repeated host starts in client.

**Candidate, dependencies and acceptance**

Preserve existing teardown and measure repeat enable/disable for native helper registrations. Depends on platform. Accept unchanged counts over navigation and no A subscriber firing in B.

[RaccoonShell](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/main/java/com/feralenterprises/raccoon/ui/shell/RaccoonShell.java#L532-L566) · [R02Composition](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/assembly/R02Composition.java#L193-L218) · [HostLifecycle](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/HostLifecycle.java#L355-L382)

## PERF-F016 — Dormant all-boss preload consumes idle PLAY resources

**Low · NOT REPRODUCED**

**Reproduction and impact**

Compare AdvisorProbe with PreloadProbe. Active advisor generated zero background plans, used 10 ms CPU in 12 seconds and allocated under 0.01 MiB. Explicitly enabling donor sweep in isolation consumed 5.85–6.44 CPU seconds and allocated 1.29–1.37 GiB per 12 seconds.

**Trigger, thread and cause**

Production advisor pauses the sweep on construction. Periodic no-op wakeups and dormant component behavior must remain distinguished.

**Candidate, dependencies and acceptance**

Keep the production guard and active fixture coverage. Depends on advisor ownership. Re-evaluate only if preload is explicitly enabled, and set a plan/work budget at that point.

[BurrowCombatAdvisor](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/com/feralenterprises/raccoon/playtest/r02/combat/BurrowCombatAdvisor.java#L73-L85) · [BestBankPreloader](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/gg/feral/burrow/core/BestBankPreloader.java#L169-L177) · [BestBankPreloader](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/combat/src/main/java/gg/feral/burrow/core/BestBankPreloader.java#L336-L345)

## PERF-F017 — Extended play heap retention and client-wide CPU

**Medium · ENVIRONMENT BLOCKED**

**Reproduction and impact**

Use the signed-in Windows validation plan with enabled/disabled runs, matched workload, and post-GC plateau sampling. Persistence stress covered 2,858 operations on Linux with zero integrity violations. That run measures neither retained client heap nor extended frame pacing.

**Trigger, thread and cause**

Session/scope lifetime. Cache maps and retained pages need real cardinalities and GC roots. Offscreen allocations or JFR heap observations from a short test cannot establish a leak.

**Candidate, dependencies and acceptance**

Compare retained dominators, allocation rate and client/EDT latency over long sessions before adding evictions. Depends on a real client and repeatable accounts. Accept bounded settled retention over repeated cycles.

[AccountStore](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/AccountStore.java#L73-L96) · [RaccoonShell](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/main/java/com/feralenterprises/raccoon/ui/shell/RaccoonShell.java#L397-L445) · [RunRecord](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/RunRecord.java#L24-L61)

## PERF-F018 — Objectives reevaluates boards on independent render paths

**Medium · SOURCE CONFIRMED**

**Reproduction and impact**

Review or mount Feral Files Objectives and Current Activity with a populated objective book; count Board/evaluator invocations per publication and render. Current runtime route probe used default objective service. No workload timings.

**Trigger, thread and cause**

Host sync runs after publications, board calls sync and then reevaluates every entry; relevantTo calls board again. EDT. Same-revision sync guard protects book observation but does not memoize rendered board.

**Candidate, dependencies and acceptance**

Cache view projection by objective/book revision and relevant evidence/timer boundary while continuing authoritative ledger sync. Depends on objective completion and five-minute relevance period. Accept deterministic progress with no duplicate board evaluation for identical display inputs.

[HostLifecycle](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/HostLifecycle.java#L425-L441) · [ObjectiveService](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/objective/ObjectiveService.java#L65-L76) · [ObjectiveService](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/objective/ObjectiveService.java#L137-L159)

## PERF-F019 — Inventory event rereads carried data for separate consumers

**Medium · SOURCE CONFIRMED**

**Reproduction and impact**

Trace one inventory event through fallback read, readLive, supply witness when pending, and activityInventory. Compare sampled normalized input counts with a RuneLite event-thread tracer.

**Trigger, thread and cause**

Per accepted inventory event on the client thread. Event fallback, live observed input and supply witnesses have distinct priority and temporal meaning. Source shows repeat reads; duration is unmeasured.

**Candidate, dependencies and acceptance**

Share immutable normalized evidence for the same phase/tick while preserving pre-action/post-action order. Depends on activity consumption and account-switch tests. Accept fewer full container enumerations with identical supply/key signals.

[R02PlaytestPlugin](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02PlaytestPlugin.java#L473-L502) · [R02PlaytestPlugin](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02PlaytestPlugin.java#L529-L550) · [R02PlaytestPlugin](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/host-plugin/src/main/java/com/feralenterprises/raccoon/playtest/r02/runelite/R02PlaytestPlugin.java#L879-L910)

## PERF-F020 — Live Home dashboard refreshes on every account update

**Low · NOT REPRODUCED**

**Reproduction and impact**

Use home-only equivalent and all-probed batches with Home selected. Zero structural replacements in the live Home Dashboard. Inspect demo HomePanel separately.

**Trigger, thread and cause**

Live HomeDashboard refreshes on route shown/sidebar showing, not via a snapshot callback. Demo HomePanel has snapshot/activity subscriptions. Scope transitions can create a fresh view.

**Candidate, dependencies and acceptance**

Keep visibility/route guard. If owner still observes refresh, record route/showing events, game phase and mode. Accept no dashboard render on steady snapshots while preserving updated evidence on return.

[HomePanels](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/home/HomePanels.java#L17-L26) · [HomeDashboard](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/home/HomeDashboard.java#L54-L119) · [HomePanel](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/panel/home/HomePanel.java#L193-L203)

## PERF-F021 — Long-running retention may grow across distinct account keys

**Medium · SUSPECTED**

**Reproduction and impact**

Drive many distinct synthetic accounts and compare after-GC retained account maps, history path locks and log entries with a real client long-session sample. Not measured in this wave.

**Trigger, thread and cause**

AccountStore loaded/lastWrite, history path lock map and RunRecord receipts have host/process lifetime. Source permits growth but real key cardinality and retained impact are unknown.

**Candidate, dependencies and acceptance**

Measure dominators and cardinality before proposing eviction. Preserve pending/held/final records and file-lock ownership. Depends on F017. Accept documented cap or measured safe bounded profile under representative use.

[AccountStore](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/AccountStore.java#L73-L97) · [AccountHistory](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/playtest/account-observation/src/main/java/com/feralenterprises/raccoon/playtest/r02/intelligence/AccountHistory.java#L121-L151) · [RunRecord](https://github.com/feralenterprises/Project-Raccoon/blob/a58a99607dc925d3355d7cd38f4ba2e09c1fa2cc/src/r02/java/com/feralenterprises/raccoon/playtest/r02/host/RunRecord.java#L24-L61)
