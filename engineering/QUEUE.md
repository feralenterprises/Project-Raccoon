# TPT engineering dispatch queue
Owner direction: 2026-12-02. Initial focus: targeted UI repairs, not issue administration.
Baseline: main cd59a8cea0430b87313aed0caccd29e7d11a2116 (PR #66); playtest at creation 53eb0dbc9adf274ecf16affe09746d64d61e0073. These are historical pins; refresh on dispatch.
This is a dispatch index subordinate to [the canonical parity ledger](https://github.com/feralenterprises/Project-Raccoon/blob/test/r02-windows-playtest/docs/TPT-FUNCTIONAL-PARITY.md), not a competing product-status authority.

## One-tap engineering protocol
1. NEXT authorizes one bounded engineering assignment in the current turn. Read the current queue, canonical playtest head, relevant code, donor behavior and active PRs/ownership. Skip blocked or overlapping assignments. No GitHub issue required for each repair.
2. Claim exactly one task before implementation. Maximum three scoped requirements per task; split extra findings into a new assignment, do not expand the active task. Record owner/agent, base SHA, candidate branch and state. Refresh before editing; do not overwrite concurrent claims.
3. Repair actual code on an isolated branch from current test/r02-windows-playtest; reuse Burrow where practical. Preserve approved layouts, sprites, shared account intelligence and Java 11. No changes to main or unrelated features; no gameplay automation. Route work beyond current capabilities to the appropriate engineer with exact evidence; do not claim a handoff was accepted without confirmation.
4. Produce a small reviewable commit/PR targeting playtest, focused verification and a receipt. State tests actually run, limitations, and native acceptance steps. A useful candidate is the objective, not a new research report or issue. Never label untested code as passing. Promotion is separate and subject to owner direction; preserve today's main baseline.
5. Record the result and link in the queue, using current file SHA. Distinguish READY, CLAIMED, CANDIDATE, ON_PLAYTEST, NATIVE_ACCEPTED, BLOCKED. Reconcile with the canonical parity ledger via the designated ledger maintainer, with exact evidence. Reopen regressions under the same ID. One NEXT, one assignment; no background work or automatic main merges.

## Active queue — Workstream A
All initial rows are READY, unclaimed; dispatch still checks dependency and ownership. The three numbered items in each task define its maximum scope. Tests verify those requirements, not additional features.

| ID | Target | Three requirements maximum | Acceptance | Status |
|---|---|---|---|---|
| UI-A01 | Preference persistence | 1. Persist text size. 2. Persist text weight. 3. Restore both on client restart. | Large + Bold remains selected and applied after full native restart; existing preferences retained. | ON_PLAYTEST — [PR #67](https://github.com/feralenterprises/Project-Raccoon/pull/67) · merge `02646b4` · native acceptance pending |
| UI-A02 | Typography/scaling | 1. Restore Compact. 2. Restore Extra Large. 3. Correct typography clipping/overflow. | Exercise supported sizes and bold at 1440p, panel widths 225/263/280 px; preserve normal size and approved layout. Depends on A01 when touching persistence. | ON_PLAYTEST — [PR #68](https://github.com/feralenterprises/Project-Raccoon/pull/68) · merge `ef7c31d` · native acceptance pending |
| UI-A03 | Settings navigation | 1. Remove redundant Tools loop. 2. Provide Account Capture in Settings instead of redundant navigation section. 3. Remove redundant Open Outfitter shortcut. | Settings has meaningful controls, clear return path, reachable Capture; no circular navigation. | CANDIDATE — Codex · [PR #71](https://github.com/feralenterprises/Project-Raccoon/pull/71) · native acceptance pending |
| UI-A04 | Sidebar customization | 1. Restore individual icon reordering. 2. Persist order. 3. Restore default order on request. | Reorder Stored Supplies and Account Capture if present; restart; restore defaults; no lost routes. Coordinate A03. | READY |
| UI-A05 | Layout | 1. Improve vertical spacing. 2. Reduce horizontal compression within approved widths. 3. Anchor Home footer with overflow scrolling. | Short Home content ends at viewport bottom; longer content remains scrollable; representative panels remain readable. Limit changes to shared primitives/Home; split panel-specific fixes separately. | READY |
| UI-A06 | Glyph cleanup | 1. Identify missing-glyph rendering cause. 2. Correct affected shared controls (Pathfinder full map, Friends album/wishlist). 3. Preserve appropriate authentic sprites/supported icons. | No unintended square glyphs on named controls; verify normal and large/bold styles. | ON_PLAYTEST — [PR #70](https://github.com/feralenterprises/Project-Raccoon/pull/70) · merge `2468311` · native acceptance pending |
| UI-A07 | Themes | 1. Replace ineffective Accents control with Themes. 2. Recover Ash and Burrow themes from donor. 3. Persist selection. | Distinct existing themes apply to panels and survive restart; no arbitrary redesign. Coordinate A01/A02. | READY |

## Parallel repair batch P01 — owner requested 2026-12-02
Three independent READY assignments, not claimed or running. Each engineer refreshes playtest head, active PRs and queue before claiming. No simultaneous writes to queue or parity ledger; coordinate claims/receipts with the dispatcher. Do not merge main or auto-promote candidates. UI-A02 (PR #68) is on playtest; UI-A03 must integrate its Settings changes and rerun focused verification before promotion.

| ID | Target | Three requirements maximum | Acceptance | Status |
|---|---|---|---|---|
| CI-01 | Restore pinned test gates | 1. Repair stale OutfitCompactTests references to missing PrepSections.action using current intended behavior. 2. Preserve meaningful assertions; no test exclusions or disabled gates. 3. Verify full Windows and Linux pinned gates at candidate SHA. | Full gates compile and run; report any remaining failures without masking them. Restrict to test repair, no Outfitter feature changes. | CANDIDATE — Claude · [PR #69](https://github.com/feralenterprises/Project-Raccoon/pull/69) · gates compile and run; separate WildernessParityTests failure reported · owner confirmed readiness regression; OUT-01 candidate passes both pinned gates |
| ACT-01 | Live boss activity recognition (PAR-09) | 1. Recover evidence-backed native Spindel encounter detection, reuse donor/shared intelligence. 2. Show boss identity and active elapsed time in Current Activity. 3. Display observed session kill progress, without treating lifetime KC as session KC. | Reproduce signed-in Spindel fight, live KC increments, idle/end and account/hop isolation; unknown evidence stays unknown. No history persistence or Chronicle changes. | READY |
| OUT-01 | Outfitter Equipment readiness recovery | 1. Restore the Equipment badge, action and expandable Plan details from `fd1a3cd`. 2. Preserve later Outfitter themes and integrations. 3. Reconcile CI-01 against the restored production behavior. | OutfitCompact, WildernessParity and private CombatLane when available. Full Windows/Linux pinned gates. Widths 225/263/280 at Default + Regular and Large + Bold. | CANDIDATE — Codex (Solis) · [PR #72](https://github.com/feralenterprises/Project-Raccoon/pull/72) · `0bf5c0b` · Windows and Linux pinned gates passed |
| OUT-02 | Restore combat style buttons and swaps | 1. Restore the Melee, Ranged and Magic controls with the shared Chronicle approaches. 2. Support multi-style selection and use existing encounter swap methods. 3. Keep bank plans tied to the selected styles and evidence. | Exercise solo, hybrid, incompatible combinations and switched plans in Outfitter. | CLAIMED — Codex · `recovery/solis/out-02-style-swaps` · base `2468311` |

### Batch dispatch instructions
- CI-01: isolated test-only branch, based on current Windows playtest. CI run 187 confirms the blocker at lines 24, 34, 39 of OutfitCompactTests on both OSes. Verify production contract before adjusting tests. Stop if intended behavior requires production changes and report separately.
- UI-A03: existing READY row, Settings navigation only. Avoid shared typography primitives and UI-A02 preference changes; rebase onto accepted playtest A02 before promotion and rerun Settings tests. Keep Account Capture reachable and preserve approved layouts.
- ACT-01: isolated activity/observation branch; verify active Chronicle PR ownership before any shared seam change. Keep shared account intelligence, native client-thread safety and read-only observation. No session archive, boss access changes or loot history. Evidence: owner observed Spindel combat with Current Activity unknown; lifetime KC advanced 46 to 50 while session history absent (history repair is separate).
- Each task delivers actual code, focused regression tests, candidate PR to `test/r02-windows-playtest`, exact base/head SHA, CI evidence, native acceptance steps and queue receipt. No additional assignment. Preserve Java 11 and existing UI. No broad audit.
- Follow-up (not in this batch): custom per-account/per-boss live gear and inventory capture; Best in Bank source-switch regression; boss trip persistence; keep separately scoped. 

## Receipt format
ID, state, exact base/candidate SHA and PR, requirements changed, actual verification, native steps, residual blocker, next eligible ID. If work was only planned, state that. No new ticket needed unless separately useful.

### UI-A01 — ON_PLAYTEST

- Base `53eb0dbc9adf274ecf16affe09746d64d61e0073`. Candidate `e1d17b3ebcdead2f28825d666048097f0803ded2` on `recovery/solis/ui-a01-typography-persistence`. [PR #67 against Windows playtest](https://github.com/feralenterprises/Project-Raccoon/pull/67).
- Text size and weight use the active RuneLite profile and restore before the first panel mounts. The shared UI context applies both preferences. PLAY can inherit supported values from Burrow when the corresponding Raccoon key is unset.
- Verification on Temurin 11.0.33+10 and Gradle 8.10 passed 8,368 assertions across Host, Live, Component, Route, Hardening and Adaptive suites, with five private review-art assertions skipped. A committed two-JVM Settings and route test restored Large + Bold. A separate two-process probe verified restoration through RuneLite 1.13.8 ConfigManager after a shutdown save against the checksum-verified runtime.
- [CI run 186](https://github.com/feralenterprises/Project-Raccoon/actions/runs/46996181870) passed Windows quick launch and both platform classpath/lock jobs. Both pinned gates stopped at the base branch’s `OutfitCompactTests` compile error for the missing `PrepSections.action` field.
- Native acceptance pending. Select Large + Bold on Windows, navigate through representative TPT panels, fully exit RuneLite, then relaunch the same profile and verify text and Settings before changing a selection. Repeat with Default + Regular.
- Owner explicitly authorized promotion on Dec 2 Pacific time. PR #67 merged into Windows playtest at `02646b4aa93125f088965facc9ca51e4deb7c686`; main untouched. Existing CI compilation blocker and native acceptance remain open.
- Next eligible ID is UI-A02, building on the merged persistence implementation. UI-A02 remains unclaimed; consolidate native typography acceptance where practical.

### UI-A02 — ON_PLAYTEST

- Owner authorized conditional playtest promotion Dec 3 Pacific; merged PR #68 at `ef7c31d6486f3929786ce45adc4fc8d5e404a883`. Full CI blocker remains; native acceptance pending.

- Base `b1ec4f0baaf6b686a2c6ec7aa1f975b879a08390`. Candidate `6344c397d5b7c7ea42c2e1ac39da3296ccc651ca` on `recovery/solis/ui-a02-typography-scaling`. [PR #68 against Windows playtest](https://github.com/feralenterprises/Project-Raccoon/pull/68).
- Restored the approved Compact and Extra Large presets using the existing profile keys. Shared dropdowns, popup rows, search placeholders and tabs can grow vertically for longer text. Action buttons reserve space for their chevrons, and Bank Memory places wide exact amounts below the item name.
- Pinned Temurin 11.0.33+10 and Gradle 8.10 passed 16,270 assertions across Host, Live, Component, Route, Hardening and Adaptive suites, with five private art assertions skipped. The matrix covered four sizes and both weights at 225, 263 and 280 logical pixels, including 150% rendering on a 1440-pixel surface. Fresh JVMs verified Large, Compact and Extra Large restoration. Isolated R02 Contract, Look, P0 Live and Bank Navigation checks passed, along with the 1,400-item Bank Memory interaction checks.
- [CI run 187](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47004431582) passed Windows quick launch and both platform classpath/lock jobs. Both full gates stopped during R02 test compilation because the existing `OutfitCompactTests` references the missing `PrepSections.action` field.
- Native acceptance pending. At 2560×1440 in Windows RuneLite, exercise all presets with Regular and Bold at all three widths. Check Large + Bold closely in Settings, Home, Outfitter and Bank Memory, including open dropdowns, long labels and exact amounts. Fully exit and relaunch the same profile to confirm both selections.
- UI-A03 is in [PR #71](https://github.com/feralenterprises/Project-Raccoon/pull/71). Rebase it onto the updated playtest (`24683116265c6ab83845befff6d56e825fefd9ad` at promotion) and rerun Settings verification before promotion.

### UI-A06 — ON_PLAYTEST

- Owner authorized conditional playtest promotion Dec 3 Pacific; merged PR #70 at `24683116265c6ab83845befff6d56e825fefd9ad`. Full CI blocker remains; native acceptance pending.

- Base `c65be0f76455830196a058e365ae53accbfdb31f`. Candidate `81434f73ed46d479d125d28134777a28831c6c4e` on `recovery/solis/ui-a06-glyph-cleanup`. [PR #70 against Windows playtest](https://github.com/feralenterprises/Project-Raccoon/pull/70).
- Removed the missing-font arrow from Open Full Map and stars from the Friends album, wishlist and detail actions. Verified the missing glyphs using the checksum-matched RuneLite 1.13.8 fonts and Liberation Sans Bold. Retained Burrow's text-only control pattern and the existing sprite and icon providers.
- Temurin 11.0.33+10 and Gradle 8.10 compiled R02. Focused Java 11 runs with the approved Lane Inputs and extracted frozen review passed Pathfinder 58/58 and Friends 219/219, including Default + Regular and Large + Bold and 72 exact pet-sprite checks. Full test source compilation hit the existing `OutfitCompactTests` / `PrepSections.action` blocker tracked under CI-01. Candidate CI results were pending at handoff.
- Native acceptance pending. In Windows RuneLite, exercise Open Full Map and Friends album, wishlist and detail Save/Remove in Default + Regular and Large + Bold. Confirm labels, pet sprites, and focus.
- Next eligible queue ID is UI-A05, subject to dispatcher review for overlap with UI-A02. UI-A04 depends on coordination with the active UI-A03. No second assignment claimed.

### UI-A03 — CANDIDATE

- Base `c65be0f76455830196a058e365ae53accbfdb31f`. Candidate `1da798e924b98b76af7b24951192f746771f51cf` on `recovery/codex/ui-a03-settings-navigation`. [PR #71](https://github.com/feralenterprises/Project-Raccoon/pull/71) targets Windows playtest.
- Removed the Settings Interface shortcut to Tools and the Settings Open Outfitter button. Account Capture remains under Settings → Combat & Tracking → Account & data, with its standalone sidebar and destination-menu entry removed. Existing contextual links still open the same Capture panel.
- Temurin 11.0.33+10 passed 53 focused Settings checks on the candidate tree. They cover opening the real Capture panel, Back behavior, route visibility and layout at 225, 263 and 280 logical pixels. The candidate's full R02 test compile still stops at the existing `OutfitCompactTests` references to `PrepSections.action` in CI-01.
- A local integration of this candidate, [PR #68](https://github.com/feralenterprises/Project-Raccoon/pull/68) at `6344c397d5b7c7ea42c2e1ac39da3296ccc651ca`, and [PR #69](https://github.com/feralenterprises/Project-Raccoon/pull/69) at `ada7d6ae32e3340d5db2068413b28c1d1d3d369d` passed 12 Gradle 8.10 verification tasks. That included 71 Settings checks, R02 Contract, Look, P0 Live, Bank Capture, offscreen Bank Navigation, Outfit Compact, Host, Live, Route, Component, Hardening and Adaptive checks. Frozen-package and private-art checks were skipped. This candidate branch is outside the workflow's push filters; no hosted run was recorded.
- Before promotion, rebase onto playtest after UI-A02 lands and rerun Settings verification. On Windows RuneLite, open Settings from another panel, check that Interface has no Tools button, then open Account Capture from Combat & Tracking. Confirm coverage and observations are visible, Back returns to Combat & Tracking and then to the originating panel, and the sidebar and Settings shortcuts are cleaned up. Repeat with Compact and Extra Large in Bold.
- Next eligible Workstream A assignment is UI-A04 after this candidate is integrated and sidebar ownership is checked.

### CI-01 — CANDIDATE

- Base `c65be0f76455830196a058e365ae53accbfdb31f`. Candidate `ada7d6ae32e3340d5db2068413b28c1d1d3d369d` on `recovery/claude/ci-01-test-gates`. [PR #69 against Windows playtest](https://github.com/feralenterprises/Project-Raccoon/pull/69). Test-only; no production, Outfitter, Best in Bank or UI component changes.
- Cause: `fd1a3cd` added `PrepSections.action` and a readiness badge and action in the Equipment header, along with matching tests. `4edf6aa` ("dd") then reverted production `PrepSections` to `visible` (Blocked/Prepare/Short) plus `folded` (evidence, distinct checks) and removed the header controls. The tests were left referencing the removed contract.
- Change: `OutfitCompactTests` now asserts the live contract, with 9 checks where there were 6. It covers blocker-before-shortage visibility, a fold holding only the evidence line and checks, venom readiness staying visible with its shortage, blockers before readiness, duplicate collapse, the 1-check title and the clean plan. Nothing excluded or disabled.
- Verification: [CI run 188](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47016950235) at the candidate SHA. Windows quick launch and classpath/lock on both OSes passed. Both pinned gates now compile all R02 tests and report `OutfitCompactTests: 9 passed, 0 failed`. All earlier suites passed with 0 failures (Adaptive 7,136; Hardening 583 with 1 SKIPPED; Component 179 with 4 SKIPPED; Host 168; Live 139; Contract 148; others). Locally, OpenJDK 21 with `--release 11` (a stand-in, not pinned) compiled `src/main`, `src/r02` and `src/r02test` and passed `OutfitCompactTests`.
- Residual blocker, reported separately and not masked: both pinned gates still fail in `wildernessParityTests`, with an NPE at `WildernessParityTests.java:295`. Lines 294–307 expect the `fd1a3cd` header controls `outfit-readiness` and `outfit-readiness-action`. `CombatLaneTests:178`, which needs private Lane Inputs and is not run in CI, expects the same button. Gradle stopped there, so later gate tasks did not run.
- Owner decision needed: was the header readiness removal in `4edf6aa` intended? If not, restoring it is an Outfitter production repair outside CI-01, and `OutfitCompactTests` returns to its `fd1a3cd` form. If it was intended, a test-only follow-up updates `WildernessParityTests` and `CombatLaneTests`.
- Native steps: none; test-only.
- Next eligible ID: ACT-01 (READY), or a new Outfitter readiness-header item once the owner decides.

## Scope boundaries
Next workstreams are not dispatched here yet: activity/session accuracy, Home recurring/daily evidence, Chronicle/bounties/friends, custom loadout recovery, Pathfinder framework/lab, future Bandit/GIM. Add targeted tasks only with owner direction or clear agreed scope, reconcile with current code and canonical ledger first. Pathfinder cosmetic work is separate from its core missing planning engine. Owner reported smooth native playtest and no freezes during Dec 2 walkthrough; not blanket acceptance of all stability scenarios.

### OUT-01 — CANDIDATE

- Assignment: restore the Equipment header and Plan details from `fd1a3cd`, removed in `4edf6aa`, while preserving later Outfitter changes.
- Draft [PR #72](https://github.com/feralenterprises/Project-Raccoon/pull/72) targets `test/r02-windows-playtest`. Candidate `0bf5c0bf0ac3b5c63432801e4699e153ccced00f`, based on `24683116265c6ab83845befff6d56e825fefd9ad`. No merge.
- CI-01: `OutfitCompactTests` keeps the original readiness assertions. Keep the test-only alternative in #69 separate. WildernessParity checks the current inline objective explanation and adds the themed layout matrix. CombatLane uses new bank evidence to request Unknown and Off plans while retaining its ownership assertions.
- Full pinned Linux and Windows gates passed, including native Bank Memory navigation at 150% scale. Both RuneLite classpath lock jobs and the Windows Java 17 quick-launch job passed. [CI run](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47097529920)
- OutfitCompactTests 6/6 and WildernessParityTests 183/183. The themed layout matrix passed at 225, 263 and 280 logical px in Default + Regular and Large + Bold.
- Private CombatLaneTests 330/330 and native CombatLaneFocusTests 3/3. OutfitGlyphTests 4/4 and OutfitNativeSpriteTests 25/25. The private lane inputs remain outside the PR.

### OUT-02 — CLAIMED

- Codex · owner-dispatched supply capability and trip packing, encounter ammunition switches, and native Pre-Pot headings. Playtest base `24683116265c6ab83845befff6d56e825fefd9ad`. Planner branch `recovery/codex/out-02-bank-intelligence`.
- PR #72 owns the Equipment readiness layout. PR #65 owns the existing Pre-Pot headings candidate. Keep planner work outside those UI files and verify #65 against current playtest using its existing implementation.
