# TPT-RELEASE-001 — authoritative release tracker

Updated 2026-12-16. Feature freeze. Engineering owns qualification and integration; owner owns final signed-in acceptance. This supersedes the status portions of RECOVERY-002, FINAL-001 and WINDOWS-FINAL-001; their evidence remains valid for its stated scope.

## Decision and exact baseline

**HOLD release and canonical promotion pending qualification.** Do not modify main or Plugin Hub PR #136. No new recovery branch, no feature or visual changes, no deletion/force-push of historical refs.

| Ref / evidence | Verified state |
|---|---|
| Active integration branch | `integration/tpt-final-001` |
| Imported engineering source baseline | [`dacabd28706634ef5b1429b70af94ef550d73a5d`](https://github.com/feralenterprises/Project-Raccoon/commit/dacabd28706634ef5b1429b70af94ef550d73a5d) |
| Imported engineering source tree | `73e0cfcdfce7a737d39e6ce97ec71d9927353c4d` |
| Canonical Windows playtest (rollback baseline) | `test/r02-windows-playtest` @ `317d97b02330baec7822628ae32aa0a411d06585` |
| Main (protected) | `657df1e8021f20b5870cc8bdbead4216d00c585e` |
| Ancestry | 31 commits ahead / 0 behind canonical; cb856089 recovery and a1dce2d8 (24 recovery commits) are ancestors. No independent recovery merge required. |

The active candidate is the integration head, which includes the imported source and the narrow STABILITY-002 launcher restoration described below. The prior imported source is not a substitute for the new head. The release SHA must be an exact qualified published commit, not an attachment or reference JAR.

## Release-critical ledger

| Priority | Item | Disposition and basis |
|---|---|---|
| P0 | Launch / restart | Windows report: three starts on a copied profile (one following forced termination); 81 bank-tag settings preserved. Launcher --check passed. No crash dump for the Dec 16 interruption; prior timed launch termination likely, not established as the only possible cause. Older Windows D3D/LWJGL crashes remain intermittent risk. This audit found the earlier STABILITY-002 compatibility flag pair (Java2D D3D/OpenGL disabled) omitted by the replacement one-click launcher. Restored those same flags to both preflight and live startup, guarded at the Windows developer entry, and added a red/green source regression. Current hosted qualification and exact-head signed-in restart still pending. |
| P0 | Account data loss or cross-account leakage | Automated persistence, damaged-record, account switch and saved-bank historical-scope tests reported passing. Existing profile/authentication paths, runtime lock and Gradle build are retained; Windows launcher only receives the restored Java2D parameters. No account reset. Native final owner check required. |
| P1 | Best in Bank native tabs empty | Fixed in 2891c2ea; dacabd28 strengthens the regression through actual tab decision for three synthetic encounters. Shared physical-stock filtering removes placeholders and fillers from both readings. Red/green reported on Windows; signed-in final confirmation pending. |
| P1 | Custom loadouts, tab positions, supplies | Previous saved equipment/inventory position and per-account restart regressions included. Supplies/pouch evidence and spellbook invalidation recovered. Native custom-loadout confirmation pending. |
| P1 | Chronicle / Collection Log / RuneLite loot | Shared source-attributed acquisitions, actual vs official collection evidence, loot import identity/idempotence, encounters and roll units corrected; reported synthetic coverage. Cumulative odds limited to qualified encounters; do not present unknown rates as verified. Native synchronization final confirmation pending. |
| P1 | Current Activity / boss sessions / Home | Shared kill receipts, attributed combat XP, saved-session loot, Brutus weekly highlight fixed. Mixed foreign loot no longer suppresses qualifying highlight. Owner's saved-record replay reportedly recovered Cow slippers / six-kill session; live final confirmation pending. |
| P1 | Banked XP / Pathfinder / Bounties | Material ledger conserves stock; accepted current bank supports verified XP, restored bank historical only; objective-aware verified Bounties; edge cases include max-stack saturation and gear eligibility. Full SIM interaction scope is partial, not a claim of 71 completed native journeys. |
| P1 | Wilderness risk / locked repair fees | Exact matching native captures now usable; unknown scenarios remain partial, conflicting captures refused. Windows report: exact-capture production replay 8/8, held-out prediction 4/8, no reported known contradictions. **Strict held-out gate remains FAIL**; cannot silently turn this into PASS. Native window does not establish locked-item coin fees. Unverified fee remains marked unverified; reviewed elite Void constants source-corroborated only. No further intentional deaths requested. |
| P1 | Planner edge failures | Fixed maximum quantity integer overflow, two-handed offhand ordering, and locked-set level/quest display eligibility at a1dce2d8; regression in integrated tree. |
| P2 | Package and rendering | Exact source has 12 runtime Waystation PNGs totaling 359,847 B (limit 393,216 B; 33,369 B spare). Native Windows report ~9.24 MB package (<10 MiB), signed-in Home render on 5767df06, not latest SHA. No experimental assets. Extended native performance not certified. |
| Post-release | Cosmetic / experimental | Alternative textures, typography polish, Bandit/local AI, new planner knowledge, exhaustive catalogue kit edits, wider native instrumentation. Three incomplete Wiki kits correctly remain NOT_READY; separately review data after release. |

## Evidence register (do not conflate scopes)

* **New audit:** GitHub refs and compare checked; handoff checksums verified; restored a1dce2d8 bundle then fetched all 15 changed/added files at dacabd28, verified each Git blob hash, reconstructed the exact Git tree above. `git diff --check` clean. Counted 45 regression mains and 359,847 B Waystation artwork in exact tree. At the imported source, launcher, pin file and Gradle build were unchanged from canonical. During source audit, identified omitted STABILITY-002 flags; restored developer launch and added WindowsLaunchCompatibilityTest (46th program). Ran the dependency-free source test via Java 21 source launching: old script failed at the intended assertion, corrected script passed. This is not Java 11 or native launch qualification.
* **Historical hosted** [run 49622803363](https://github.com/feralenterprises/Project-Raccoon/actions/runs/49622803363): successful canonical baseline (317d97b), not evidence of the integration SHA.
* **Library handoff** TPT-FINAL-001-HANDOFF.zip: checksum-verified archive, 41 programs, QUAL-060 863 PASS / 117 N/A / 0 FAIL, 71 profiles + 2,130 progression events / 144 extra checks, 2,266 PASS / 8 BLOCKED / 0 FAIL (harness-only steel-arrow correction 2,274 PASS / 0 BLOCKED), 1,136 partial route-paint witnesses, 618 supplemental approach plans, 8,700 edge scenarios. Linux report clearly used compile stand-ins for unavailable RuneLite JARs: supplementary only, not a genuine pinned qualification for this source.
* **Windows handoff transcript (Dec 16, final dacabd28):** native Temurin 11.0.33+10, Gradle 8.10, 35/35 dependency hashes, 45/45 programs, QUAL-060 863 PASS / 117 N/A / 0 FAIL, launcher check PASS, restart 3/3 on a copied profile; current saved-record plan replay 303/303 no owned-item overdraw, original 305 manifest unavailable; strict held-out death replay 4/8, exact-capture production 8/8. Raw native logs are retained locally by the Windows session and were not independently available in this environment. Treat as prior reported execution, not newly executed hosted proof.
* **New hosted qualification:** use the existing `staged/windows` CI mirror of the same release commit (fast-forward only; no new candidate or branch). Run the existing push workflow without promoting the canonical playtest. Record actual run URL and results below when available.
* Missing evidence is not a failure unless a defined gate failed. Strict held-out capture prediction failed; original 305 manifest and native fee evidence are unavailable, not passes. Do not demand rare drops, deliberate deaths, manual simulation or private file uploads.

## Branch and PR disposition

223 branch names enumerated at audit time. Keep all refs, no cleanup-by-deletion, and freeze competing work. The only active engineering line is `integration/tpt-final-001`; `staged/windows` is a qualification mirror, `test/r02-windows-playtest` is canonical distribution, `main` and `release/tpt-*`/Plugin Hub work protected. `qualification/sim-017` is unchanged from the canonical baseline. `qualification/tpt-e2e-017` is supplemental evidence only. Historical backups, dev/recovery/fix/review/research/AFK refs are retained, not launch targets. Do not infer merge status from branch names.

32 open PRs reconciled against the existing handoff ledger (not automatically closed/merged). Integrated or recovered: #46 #47 #48 #49 #54 #55 #65 #85 #86 #87 #88 #89 #98 #105 #117 #119 #129. Partial donor parity / retain open: #90 #100 #102 #103 #106. Superseded by current services: #32 #34 #35 #36 #69 #78. Historical / review only #3 #51; deferred #15; protected independent Plugin Hub #136. This is disposition guidance, not a proof of each old PR's full parity.

## Release gate and rollback

- [ ] Verify exact-candidate hosted Windows and Linux jobs or document independent equivalent with actual pinned execution evidence.
- [ ] Resolve or explicitly accept **strict held-out** evidence limitation; preserve unknowns, never fabricate a pass. Original 305 plan manifest and native locked repair fee evidence must be documented as unavailable.
- [ ] Confirm no known unresolved P0/P1 (honest unknowns are not incorrect claims; a contradictory risk/recommendation is a blocker).
- [ ] Fast-forward canonical playtest to qualified integration head only after gate clearance, using expected old SHA; recheck remote ref and exact workflow result.
- [ ] Owner completes five short checks below; signed-in acceptance is separate.
- [ ] Owner explicitly authorizes release/Plugin Hub decision. No main or Hub changes before that.

Owner checks (only after qualification; normal gameplay, no grind):
1. Pull canonical in GitHub Desktop; double-click PLAY-RACCOON.cmd, sign in normally, inspect account/settings.
2. Open bank with placeholders; select Best in Bank for three bosses and ensure each tab populates/changes; restore a previously saved custom gear+inventory loadout if present.
3. Close normally and relaunch; verify bank-tab/loadout and account state persist (no need to force-kill or switch accounts).
4. Check existing Chronicle/Collection Log including imported Scurrius/Brutus loot and Home's Cow slippers highlight; never grind a drop.
5. During ordinary play verify Current Activity, Banked XP/Pathfinder and the PvP risk view make sensible claims and label unknowns honestly; no intentional death.

Rollback: close client; use GitHub Desktop to stay on last confirmed working canonical commit 317d97b or restore via a forward revert/approved rollback, never reset personal profile or bank tags. Preserve account files, settings, and every recovery commit. Engineering handles ref changes. No owner branch management.

## Hosted results

Pre-restoration run [49886259572](https://github.com/feralenterprises/Project-Raccoon/actions/runs/49886259572) was started on db087de3 (the imported source plus tracker). The newer STABILITY-002 restoration supersedes it; qualify the new head. Do not promote based solely on source reconstruction or historical reports.
