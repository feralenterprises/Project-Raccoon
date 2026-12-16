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

The active candidate is the integration head, which includes the imported source and the narrow STABILITY-002 launcher restoration and captured PvP risk-headline correction described below. The prior imported source is not a substitute for the new head. The release SHA must be an exact qualified published commit, not an attachment or reference JAR.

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
| P1 | Wilderness risk / locked repair fees | Exact matching native captures now usable; unknown scenarios remain partial, conflicting captures refused. Windows report: exact-capture production replay 8/8, held-out prediction 4/8, no reported known contradictions. This sprint found a captured-risk headline could show native guide risk alone despite a downgraded untradeable's repair fee. The shared calculator now totals observed loss prices and reviewed exact repair costs only when all components are known; absent fees/prices or differing depth remain unknown. Outfitter's text distinguishes native guide risk and the repair component. Expanded ExactDeathCaptureTest covers unknown and reviewed fee cases. **Held-out gate re-specified, explicitly (TPT-FINAL-QUAL-002, below):** correctness = zero held-out contradictions and every kit answered exactly; held-out completeness (4/9) is reported as evidence coverage, not passed or hidden. Native window does not establish locked-item coin fees. Unverified fee remains marked unverified; reviewed elite Void constants source-corroborated only. No further intentional deaths requested. |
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
- [x] Resolve or explicitly accept **strict held-out** evidence limitation (accepted as coverage, TPT-FINAL-QUAL-002); preserve unknowns, never fabricate a pass. Original 305 plan manifest and native locked repair fee evidence must be documented as unavailable.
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

## TPT-FINAL-QUAL-002 — independent automated qualification (2026-12-16)

Executed, not reported: Linux, OpenJDK 21 with `--release 11` (the Temurin 11 gate fails here by design; hosted CI covers Temurin 11), compiled against the **genuine** 35 RuneLite 1.13.10 JARs from the owner machine (35/35 SHA-256 match the lock; no stand-ins), on the owner's real saved account record and death captures (temporary copies only).

| Gate | Result |
|---|---|
| Plugin JAR | 8,868,201 B, 1,689 classes, all Java 11 bytecode |
| Regression programs | 46/46 PASS |
| QUAL-060 | 980 cells: 863 PASS, 117 N/A, 0 FAIL |
| Live plan replay (saved record) | 321 plans / 60 encounters, 4,279 owned cells, 0 overdraws, 0 timeouts |
| Saved-record persistence and isolation (new, `tools/SavedRecordPersistence.java`) | 17/17: unchanged readings change no fact; one lower-XP reading never overwrites; newer bank/XP survive restart with all other skills, worn, inventory and 968 item names kept; second account starts empty, own file, A/B/A leaves A byte-identical; intelligence history own-account only, identical re-merge writes nothing; owner file untouched |
| Death-capture replay | 9 COMPLETE captures: 0 held-out contradictions, exact-capture 9/9, held-out fully predicted 4/9 |

**Defect fixed (harness, not product):** `NativeDeathCaptureReplay` required exactly eight files, so `NativeQualification --accounts` crashed once the account held a ninth capture (13 Dec). It also failed whenever a leave-one-out model could not predict an item seen in only one capture, which no held-out model can do. It now needs at least eight, fails on any contradiction or exact-capture mismatch, and prints coverage separately. Unknowns stay unknown; nothing is turned into a pass.

**Today's live failure (owner run on 5767df06, 08:37–09:07):** the client log shows no TPT exception; the run was ended manually. The reported symptom (empty Best in Bank tabs with placeholders in the bank) is fixed at 2891c2ea and covered by `BankTabStockParityTest`. A red run on the older tree is not possible because the test uses the API the fix introduced; the live confirmation is owner check 2.

**Plugin Hub:** fork branch `tpt-submission` still names `d26341c0` (release/tpt-v1-pluginhub-source); no upstream PR exists. Untouched. If the owner approves, that marker must be moved to the qualified candidate SHA, which is a release decision.

## Hosted results

Pre-restoration run [49886259572](https://github.com/feralenterprises/Project-Raccoon/actions/runs/49886259572) was started on db087de3 (the imported source plus tracker). The launcher restoration was staged on ff7ac343 ([run 49886592155](https://github.com/feralenterprises/Project-Raccoon/actions/runs/49886592155)); the captured-risk headline correction supersedes both. Qualify the new head. Do not promote based solely on source reconstruction or historical reports.


## Exact historical ref inventory

Recorded from GitHub branch-head pages on 2026-12-16. Ancestry of non-protected historical refs checked against a1dce2d8, itself an ancestor of the current candidate. Contained means commit ancestry only, not native product acceptance. 146 contained, 68 divergent or later (retain), 2 backups, 4 protected, 3 release/distribution refs. No deletion authorized.

<details><summary>223 observed branch heads</summary>

| Branch | Observed SHA | Disposition |
|---|---|---|
| `afk/escalations` | `01c024feb3aba720065ad613ee28507dbcc0ab71` | Divergent or later — retain |
| `afk/queue` | `67fb44f96a612095940d5265a7fbbd36acdad29e` | Divergent or later — retain |
| `afk/unverified` | `c99fda7625b610fb9276c711f4a08a7d817b7c4a` | Divergent or later — retain |
| `audit/release-001-plugin-hub` | `0f31cd73d315ff7a9cd81679e0cfe03259dbb530` | Contained — retire as launch target |
| `backup/main-before-playtest-promotion-2026-12-01` | `e2842611f1f6e13d84b1ce04209ff2dbeec69e14` | Backup |
| `backup/playtest-before-integration-2026-12-01` | `b577f3126b5cbee1682299d0b6cca375b6aab81e` | Backup |
| `candidate/r02-owner-repair` | `bf22e99e936939270b6d457d0aa21416a43f9de9` | Contained — retire as launch target |
| `coordination/operation-regroup-2026-12-05` | `73b51ac7918830b315842b14f675dc6115305da2` | Divergent or later — retain |
| `design/pathfinder-atlas-pass-01` | `9267c0c629731d9df60360d5f0b193bb34b2b0ca` | Divergent or later — retain |
| `dev/pathfinder-ascent` | `d2039f82f5fba5fc02cd88015a43dce05443b95e` | Contained — retire as launch target |
| `dev/pathfinder-atlas` | `1ec8a6a6786359db72158e0dffa2e4b226b912ba` | Divergent or later — retain |
| `dev/pathfinder-engine` | `04fe81eb3387aee2096dee512c3cbd08cf4e60d9` | Divergent or later — retain |
| `dev/pathfinder-goals` | `d30d8f84409d6af85bab828f8eac4c7620a95b29` | Divergent or later — retain |
| `dev/pathfinder-goals-r2-candidate` | `f6651e0c305c2dbb4017d7e069318953b9cf8d3b` | Divergent or later — retain |
| `dev/pathfinder-goals-r2` | `fa84b792f7fffea331ea666d02091ac1c01415f5` | Divergent or later — retain |
| `dev/pathfinder-goals-r3-candidate` | `9d86ee249eeb189519461fa5360cf6041b8f019d` | Divergent or later — retain |
| `dev/pathfinder-goals-r3-integration` | `84c6cafb3e239eaa024b3fe9dd6da1812630fb41` | Divergent or later — retain |
| `dev/pathfinder-knowledge` | `d2b5af20cd1e2619c4c36e9cc593cdd84d833895` | Divergent or later — retain |
| `dev/pathfinder-lab` | `af386abf4c536812f056741e3f13ff70d23ac606` | Divergent or later — retain |
| `dev/pathfinder-native` | `0ff20ca7c3c9564443b979d239cbf0068fea251a` | Divergent or later — retain |
| `dev/pathfinder-next` | `01203795d2d45acf546600b1bcca6662c034f229` | Contained — retire as launch target |
| `dev/pathfinder-ship` | `0079250c3fbe5f0607e1ce23a43c3c761480b9fe` | Contained — retire as launch target |
| `dev/pf-prep-001` | `4bad89ddd70b7cb8de7a7e4b174505732c603521` | Divergent or later — retain |
| `dev/r02-bandit-001` | `1210c8cff9dda1e86ca66654bb40eccdc2dbac0e` | Divergent or later — retain |
| `dev/r02-combat-recovery` | `9f3cd06d31edfb3a194c1b8823aa50d0aa705564` | Contained — retire as launch target |
| `dev/r02-final-assembly` | `b9711000934110d70eed4c92f388bc803abd617a` | Contained — retire as launch target |
| `dev/r02-lane-a` | `3557733585ed12ac3eeb2b53d4f19782b75cdf9c` | Contained — retire as launch target |
| `dev/r02-lane-b` | `81b024ef027ff08efd5cd05ab56b503a90556731` | Contained — retire as launch target |
| `dev/r02-lane-c` | `20ad8a16e7db1a5fe77fc538957cf65e909c9ee1` | Contained — retire as launch target |
| `dev/r02-lane-d` | `3e5b9e40d33027ca094cca36853de424464cb029` | Contained — retire as launch target |
| `dev/r02-lane-e` | `0eb88fa32deabfa83e5cb70c4a38093ebc297bc8` | Contained — retire as launch target |
| `dev/r02-mask-toolbar-icon` | `0d34b5315c008154603bba147631464b1d71a9e7` | Contained — retire as launch target |
| `dev/r02-p05-item-icon-cache` | `ca4d912070d77e8fb5f451e7630fdb66ac5ea212` | Contained — retire as launch target |
| `dev/r02-p11-account-intelligence` | `1e252ecda892f69baef9947b5877a8a739fa255c` | Contained — retire as launch target |
| `dev/r02-skins` | `8438415d145e8c80fe78c2d60ec4dc91819ae9f1` | Divergent or later — retain |
| `dev/r02-ui` | `6684228b0290f1645ba69ad6b94a3ad4374598ab` | Contained — retire as launch target |
| `engineering/queue` | `b0cd4d966bb695c198ffd2c1f27f476fa04eb7ea` | Divergent or later — retain |
| `feat/r02-pvp-panel-01` | `6ee2cc06c65c1192c52e58ffdeab26f1106ed20d` | Contained — retire as launch target |
| `feat/tpt-dynamic-bank-tab-icon` | `5a0c379d4be4c3fb74a84f091b8a2273d29297bf` | Divergent or later — retain |
| `fix/act-02-live-metric-integrity` | `a2f2739fdafd067c9acae4cf7e18f787b10d2df9` | Contained — retire as launch target |
| `fix/ascent-live-interaction` | `9a6a9df82e829fe802398348e1cb4ebd92c9dd6b` | Contained — retire as launch target |
| `fix/ascent-native-maximize` | `9576cc3fe887bf5027b7023e1e878b6e37540455` | Contained — retire as launch target |
| `fix/ascent-window-resize-persist` | `083da36ac7cb763cdaff74460aab092db3f9a19e` | Contained — retire as launch target |
| `fix/bank-header-placement-fallback` | `44114330d93fd273855bf3d6342cc246c7038245` | Contained — retire as launch target |
| `fix/chronicle-refresh` | `441e2ed544cc61ae0936564777c2553d03e884e5` | Contained — retire as launch target |
| `fix/current-activity-rogue-94` | `4b517ddc946c485a55085741ca1358cd5c864b83` | Contained — retire as launch target |
| `fix/display-hotplug-d3d` | `f9e66f5ff36ffe61e6c7fb35d72ca3d3beef2252` | Divergent or later — retain |
| `fix/display-hotplug-playtest` | `b6d1c0347b6c5a65026b8f7e5f5963666ea842ef` | Contained — retire as launch target |
| `fix/live-audit-2026-12-12` | `5ada7104a08d8a52d56e1246d7795628b7a11357` | Contained — retire as launch target |
| `fix/outfitter-owned-supply-planning` | `f2e1525c833d5d1eccb93f379cdb3224cceb7e53` | Divergent or later — retain |
| `fix/outfitter-supply-planning-playtest-port` | `976d8669d6d368aae7ee7864a72ea639633bc9e7` | Contained — retire as launch target |
| `fix/pathfinder-full-map-polish` | `afb69475014c8d276af3ff0ab57d1f11d82dd5b5` | Contained — retire as launch target |
| `fix/pathfinder-goal-picker-tree` | `bec35c251a68a543c656ce928192ef14df99eafa` | Contained — retire as launch target |
| `fix/pathfinder-map-card` | `e576e7efeedfb3dd668244cfb506361d0336294f` | Contained — retire as launch target |
| `fix/r02-live-bank` | `cdd13483be795ad4928959b3ddb9fc143ee3f6a5` | Contained — retire as launch target |
| `fix/r02-lwjgl-crash` | `67e0c7af66b7681c4b8001c44573af50a545800b` | Contained — retire as launch target |
| `fix/r02-normal-account-launch` | `7b56b1e54a61790834a05ad643fb3f54fbd56e11` | Contained — retire as launch target |
| `fix/r02-outfitter-readiness` | `fd1a3cd84e3eedf7b33777bf496cef13fff76cc6` | Contained — retire as launch target |
| `fix/r02-p0-round2` | `06c7155ea1ae29ce2768fe4ef1d3865d181f530c` | Contained — retire as launch target |
| `fix/r02-prepot-category-headings` | `9a63e1b673e7cde23db99f90aa97319b5d288264` | Divergent or later — retain |
| `fix/r02-rogue-artwork-94` | `c8a9a20b5e8467f5a0b6ab855bbeddcb8a739bad` | Contained — retire as launch target |
| `foundation` | `ef5ceafb3c108a79354198ff39dc079216a3705b` | Divergent or later — retain |
| `integration/pf-n01-c2-base` | `906ef0e78cd170f34fafe4d3faf17b13f8974bf4` | Divergent or later — retain |
| `integration/tpt-final-001` | `ff7ac343d61eb8de7d9e33fd5d9189aa363d264f` | Release / distribution |
| `main` | `657df1e8021f20b5870cc8bdbead4216d00c585e` | Protected |
| `polish/goals-001-session-objectives` | `7c4e49de12ceb28e38ab2abf00888885c33b7353` | Contained — retire as launch target |
| `polish/home-001-account-intelligence` | `ece26c1fe9022f1c22e252a008c3cba1b9e79e84` | Contained — retire as launch target |
| `polish/home-001-live-upkeep` | `3743f0337f9573744c293436211f9751a825dcae` | Divergent or later — retain |
| `polish/pol-001-account-data-integrity` | `1081b7f940b954b8bfc2749986fa67a49bb3c88b` | Contained — retire as launch target |
| `polish/settings-001-consolidation` | `9faef4ec9b7e99e7666b1e9f2e1da2f54b9f8245` | Contained — retire as launch target |
| `qual/claude-wave01` | `dcaa6ee6ca7c2bb8a77265bba9a14f3ea555c0c5` | Divergent or later — retain |
| `qualification/claude/feral-friends-act02-compat` | `99dedf80cadfb5aa7eedf8eb2b8e1582251ca4e3` | Divergent or later — retain |
| `qualification/claude/obj-001-act02-compat` | `5a9b36d8421c8293a9e8c93d576c5e1eac695b93` | Divergent or later — retain |
| `qualification/sim-017` | `317d97b02330baec7822628ae32aa0a411d06585` | Contained — retire as launch target |
| `qualification/tpt-e2e-017` | `05c84e05ca7e90986b5979901f8683f11116dbf8` | Divergent or later — retain |
| `qualification/tpt-phase1` | `16c925ebe15d02ca3dbe308726bef737259464db` | Contained — retire as launch target |
| `recovery/claude/act-02-raeun-intel` | `fbf70712ba9e48319ce872d10c002938cc4b4f93` | Contained — retire as launch target |
| `recovery/claude/act-02-raeun-native` | `746a0114677ba96db1d3ac11525a070e67b3ec44` | Contained — retire as launch target |
| `recovery/claude/act-02-raeun-pause` | `86367e89b01f42b4b7c8ec77f6d5437d5ae95ba9` | Contained — retire as launch target |
| `recovery/claude/ci-01-test-gates` | `ada7d6ae32e3340d5db2068413b28c1d1d3d369d` | Divergent or later — retain |
| `recovery/claude/obj-001-objectives` | `17e8e6e63dfa7156bcd30627514a2a97a6c32b54` | Contained — retire as launch target |
| `recovery/claude/par-11-xp-stash` | `c714ab8652e2e1f3ff3659effdbebff0ec10504c` | Divergent or later — retain |
| `recovery/claude/pf-n01-c3-host-delivery` | `2c2e28f07cbc8fbfd8efcecc7c48e11bc765e661` | Divergent or later — retain |
| `recovery/claude/ui-a03-settings-integration` | `3c7335a2a4c90f8351f8fa2569ac3e69e0ff1fcc` | Contained — retire as launch target |
| `recovery/codex/ui-a03-settings-navigation` | `1da798e924b98b76af7b24951192f746771f51cf` | Contained — retire as launch target |
| `recovery/codex/ui-a04-sidebar-customization` | `55369687594d4d3408e4cf4d5c5782e5ea0664aa` | Contained — retire as launch target |
| `recovery/feral/bank-memory-categories` | `681e9167d3cdfcddc655e311b112d543888eca6d` | Contained — retire as launch target |
| `recovery/par04-wilderness` | `35d6d137f33191bf5e12deaa69a06b461d716e6d` | Contained — retire as launch target |
| `recovery/phase2-A` | `2d1bf5ed46f0a587ced4ed3f4aa75449bffd0161` | Contained — retire as launch target |
| `recovery/phase2-D` | `054f7c795bbbc1ad970fa366adee47b99a6d0505` | Contained — retire as launch target |
| `recovery/phase2-I` | `af098a482a205990cfca467f38ad9b645e65228b` | Contained — retire as launch target |
| `recovery/phase2-K` | `e8fc3fee665353af7b1322b13c27f5b580d2a509` | Contained — retire as launch target |
| `recovery/phase2-O` | `ea4b34765b6f6fcc99e1666ccb84552c744cf9a9` | Contained — retire as launch target |
| `recovery/phase2-P` | `2b109f14d75426d91b29df459b80ae2f5f58772c` | Contained — retire as launch target |
| `recovery/phase2-checks` | `8208205bc618ab578e8108de103339ca3f61a5ce` | Divergent or later — retain |
| `recovery/sessions-feral-files` | `6c6abf1b1812db260606d15ea09853f883950725` | Contained — retire as launch target |
| `recovery/solis/act-01-spindel-activity` | `4be1644c93f280b4105dc6e72767fc3a3deb4dcf` | Divergent or later — retain |
| `recovery/solis/act-02-cave-presentation` | `b24f93315cf3a6b93033df4783443e133767b1ed` | Contained — retire as launch target |
| `recovery/solis/act-02-chest-reward` | `88f5f96dfeba00d4f2aecb39719bce71ba16c679` | Contained — retire as launch target |
| `recovery/solis/act-02-course-archive` | `127eedfbdd791ee7ffc9b70026e8c5cb6943973e` | Contained — retire as launch target |
| `recovery/solis/act-02-course-session` | `6e67dfece62ee3fab36bfae59dc638ff7cb44009` | Contained — retire as launch target |
| `recovery/solis/act-02-final-acceptance` | `d2c7d8827a25ef61daebe0b9bde0d0af27e01dc9` | Contained — retire as launch target |
| `recovery/solis/act-02-live-acceptance` | `890129315e0328f58a548511e22bbe4ac7001e08` | Contained — retire as launch target |
| `recovery/solis/act-02-raeun` | `99c6a261959f23601f2422f71182c01d3cf1f716` | Contained — retire as launch target |
| `recovery/solis/act-02-route-evidence` | `51c5b9488ced953de817ad20023b5be023e43d18` | Contained — retire as launch target |
| `recovery/solis/act-02-session-observation` | `3a787c64f53c8055084ed9f431afbd02e78d18c9` | Contained — retire as launch target |
| `recovery/solis/act-02-transition-fence` | `a15f42e66a7f938aa5777865004c7cce6e3c5bcf` | Contained — retire as launch target |
| `recovery/solis/afk-h1-stored-supplies` | `e3760ddf47b1cfc5a5845a32f3668345273ebd40` | Contained — retire as launch target |
| `recovery/solis/afk-h2-files-filter` | `f4feb4265e1a007d1e0db9032b80678646c4b166` | Contained — retire as launch target |
| `recovery/solis/afk-h3-activity-evidence` | `d2b8e216d6a0e64f7064062f1fec10f3ee11fb20` | Contained — retire as launch target |
| `recovery/solis/afk-h4-files-return` | `330fe624df2bbbd7851f5b7d546b84fcfc978843` | Contained — retire as launch target |
| `recovery/solis/bandits-bounties-playtest` | `b16a13faf14273db1d3ba828e5f2178d7f1aef82` | Contained — retire as launch target |
| `recovery/solis/bank-centered-dividers` | `11dcef858e3aaae7c99bb54453e509499c10c1eb` | Contained — retire as launch target |
| `recovery/solis/bank-memory-integration` | `44c3efa3b42778f6deb2ac9b1e21d2f2176fb38e` | Contained — retire as launch target |
| `recovery/solis/bank-prep-header-pair` | `89281bd2eeebf3d68c9d316296caa442f7e004bb` | Contained — retire as launch target |
| `recovery/solis/bib-001-2b` | `4a7f284b6bcaddf637611369da8c4b8c8328126f` | Contained — retire as launch target |
| `recovery/solis/bib-001-2` | `ca367384bc08601103211f4e8b0065bc4c8a648f` | Contained — retire as launch target |
| `recovery/solis/bib-001-3b` | `e92694f39a053a7b210f9d92dbd277a2ab1bd90e` | Contained — retire as launch target |
| `recovery/solis/bib-001-3` | `637836a370a365d6d54c85b753b6bb4cf0c6fe2c` | Contained — retire as launch target |
| `recovery/solis/bib-001-4` | `b098ec0a9002c77f0c41eb6a9cec506800aab78f` | Contained — retire as launch target |
| `recovery/solis/bib-001` | `b672e5eab2fb0e9bc5a88bec90898bee6aec15d3` | Contained — retire as launch target |
| `recovery/solis/bib-002-candidate` | `34bcbade87d7ea1966e06ad2d196b12da6bec103` | Contained — retire as launch target |
| `recovery/solis/bib-003-1-red` | `caa2868db437d3e62d6cc90c45b82361627c3c50` | Contained — retire as launch target |
| `recovery/solis/bib-003-1` | `b9e81842ce723a0a310f4136e0783ab4784118bd` | Contained — retire as launch target |
| `recovery/solis/bib-003-2-red` | `04dec9675c631bb427e180e62e156bc85bb7294e` | Divergent or later — retain |
| `recovery/solis/bib-003-2` | `abc073b0314c0482783b31077a5a203bdac57e08` | Contained — retire as launch target |
| `recovery/solis/bib-003-3-red` | `003ffa309fb198289051db352d1d926197f2bd5f` | Divergent or later — retain |
| `recovery/solis/bib-003-3` | `43bd05d6168aa884414f3efe1734c46badbdcfba` | Contained — retire as launch target |
| `recovery/solis/bib-003-4` | `e88725b6f2d55abc8ae88c866f5a80f302414c23` | Contained — retire as launch target |
| `recovery/solis/bounties-gear-fit` | `693f4125f1211371e62ce7dbffc05558129383d8` | Contained — retire as launch target |
| `recovery/solis/bounties-grapple` | `2c967d57ec7fe0e39fa8ff561d6111f4d4133f4e` | Contained — retire as launch target |
| `recovery/solis/bounties-live-path-probe` | `355061411ab322759974cd1ea780cac32623b928` | Contained — retire as launch target |
| `recovery/solis/bounties-progression-pass` | `7e473e507557c7081737e5f59709a0a1dae7129d` | Contained — retire as launch target |
| `recovery/solis/bounties-queue` | `421fb4ffc23a655d879b314c4893e1f4ae471325` | Contained — retire as launch target |
| `recovery/solis/bounties-session-snapshot` | `b4853778250c933b1caa7c64ab7bb42788a0fcfd` | Contained — retire as launch target |
| `recovery/solis/bounties-slayer-access` | `d44be0b8bba0a3ef54ddbf7f42f05d56d2788ed5` | Contained — retire as launch target |
| `recovery/solis/chronicle-sessions-integration` | `303c9ccba1f3d9d180034fac1c2ca10477ea8a3d` | Contained — retire as launch target |
| `recovery/solis/ci/pathfinder-atlas` | `1ec8a6a6786359db72158e0dffa2e4b226b912ba` | Divergent or later — retain |
| `recovery/solis/ci/pathfinder-next` | `01203795d2d45acf546600b1bcca6662c034f229` | Contained — retire as launch target |
| `recovery/solis/ci/pathfinder-ship` | `0079250c3fbe5f0607e1ce23a43c3c761480b9fe` | Contained — retire as launch target |
| `recovery/solis/ci/pf-g-r2-q` | `f6651e0c305c2dbb4017d7e069318953b9cf8d3b` | Divergent or later — retain |
| `recovery/solis/ci/pf-g-r3-int` | `84c6cafb3e239eaa024b3fe9dd6da1812630fb41` | Divergent or later — retain |
| `recovery/solis/ci/pf-g-r3-q` | `9d86ee249eeb189519461fa5360cf6041b8f019d` | Divergent or later — retain |
| `recovery/solis/ci/pf-n01-c2-collector` | `0ff20ca7c3c9564443b979d239cbf0068fea251a` | Divergent or later — retain |
| `recovery/solis/ci/pf-n01-c2-packaging` | `cd5374c70695647ef80e94574b63b57f24382daf` | Divergent or later — retain |
| `recovery/solis/ci/pol-001-account-data-integrity` | `1081b7f940b954b8bfc2749986fa67a49bb3c88b` | Contained — retire as launch target |
| `recovery/solis/ci/prep-l02-i-work-exact-head` | `de88da185b43f66d68f8f3cf3c1e10fb8b1c2bb1` | Divergent or later — retain |
| `recovery/solis/ci/prep-l03-composition` | `1267383da2aa98f99ff0d2da653ce65b45fd8f24` | Contained — retire as launch target |
| `recovery/solis/ci/ui-a04-codex-exact-head` | `55369687594d4d3408e4cf4d5c5782e5ea0664aa` | Contained — retire as launch target |
| `recovery/solis/ci/ui-a04-w-combined` | `2302e36bb84ecc8d53bd6bbee0cefd70a9b39ad1` | Divergent or later — retain |
| `recovery/solis/ci/ui-a04-w-wired` | `f6d9c3d9b6eba7209280b76b34fad30f0593a5f0` | Divergent or later — retain |
| `recovery/solis/feral-files-friends-visuals` | `0374eb5715e1b97df91d0c0845e8fadc585144cb` | Divergent or later — retain |
| `recovery/solis/feral-friends` | `a9ec2413d79718067deb22ae8bcea07071e638ee` | Contained — retire as launch target |
| `recovery/solis/home-live-row-state` | `4d7ef5c62003f4b873083b5383c7611000db3821` | Contained — retire as launch target |
| `recovery/solis/hybrid-swap-01` | `b979fada6d12eeb5cc340318d973450711253144` | Contained — retire as launch target |
| `recovery/solis/native-audit-002-bank-capture` | `15b5a69bc975af4ecf171ba044e164b476f415a8` | Contained — retire as launch target |
| `recovery/solis/native-audit-002-outfitter` | `de37dfa5f0b6da98cc0799030e312862c5fba3c1` | Contained — retire as launch target |
| `recovery/solis/out-01-equipment-readiness` | `0bf5c0bf0ac3b5c63432801e4699e153ccced00f` | Contained — retire as launch target |
| `recovery/solis/out-02-bank-intelligence` | `7142b4dd29620299b4463ce7380dd5f27b6ce7b4` | Contained — retire as launch target |
| `recovery/solis/out-02-prepot-headings` | `b616735ffeef47d6eae118f694802adeb65015f9` | Contained — retire as launch target |
| `recovery/solis/out-02-style-swaps` | `6e2509ecd392603055d7094ecf4d49bbb3e93457` | Contained — retire as launch target |
| `recovery/solis/par01-stall-evidence` | `e4cad92b6498381e8c71d5e655dc9337218c230d` | Contained — retire as launch target |
| `recovery/solis/par01-watchdog-delivery` | `5cc80ee7ce8448ed92bf2559397eff21c849bc81` | Contained — retire as launch target |
| `recovery/solis/par02-log-projection` | `fb84e1b08238e30eafdc2f278f51c643244f5d0b` | Contained — retire as launch target |
| `recovery/solis/par02-mode-slayer` | `6e72505714cd0d46d93d4c5f0e8d6e83730a59e7` | Contained — retire as launch target |
| `recovery/solis/par02-persistence` | `5c0a757964c32f84042135a24817a263f6a0fc03` | Contained — retire as launch target |
| `recovery/solis/par02-projection` | `bfbc77b97991efff08d063dc8d60e7707675a362` | Contained — retire as launch target |
| `recovery/solis/par02-publication` | `e56482294d1eafa3edd269ad9531a6d36c08f138` | Contained — retire as launch target |
| `recovery/solis/par02-quest-evidence` | `91bf644afc781c590e536541a39a7cdfdfea0de3` | Contained — retire as launch target |
| `recovery/solis/parity-pilot` | `15107c01ff5402a9658dcf06ef33caf7c2cfeb8e` | Contained — retire as launch target |
| `recovery/solis/perf-wave-02-best-in-bank` | `67559d3ae332c58734ce6bea6c344c2acd34f7cd` | Contained — retire as launch target |
| `recovery/solis/perf-wave-03-best-in-bank-cancellation` | `406545ebddbfcb630d0f9724ff9987529f253ba1` | Contained — retire as launch target |
| `recovery/solis/playtest-six-fixes` | `b67128984bada0d7dd966604a8e062886db66ea4` | Contained — retire as launch target |
| `recovery/solis/prep-l01-live-prepot` | `890aa218194cbf49c050b62eb3f767b7055f04d8` | Divergent or later — retain |
| `recovery/solis/prep-l03-stable-bank-header` | `41ea781adf43f41408f812409597b766b0d5cf02` | Contained — retire as launch target |
| `recovery/solis/prep-t01-r3-native-bank-tags` | `c5bb4e855303f02b8d88a8fffc98256faa2664f2` | Contained — retire as launch target |
| `recovery/solis/prep-t01-saved-prepot` | `7347b494a59e6f25f03a8e11d7121269200b0264` | Contained — retire as launch target |
| `recovery/solis/sidebar-settings-playtest` | `767ba4661b39c15faa8112e45bfe1b7f73c50208` | Contained — retire as launch target |
| `recovery/solis/stability-001` | `05298f3e365cd8b9288b5f0d16294e6f8dceb003` | Contained — retire as launch target |
| `recovery/solis/stability-002-candidate` | `d6448517ab0a57591c75c390dfd4bc10311841c5` | Contained — retire as launch target |
| `recovery/solis/stability-002-candidate-stress` | `42714b8fbbc36728290346e8af6f41b3ae84c76c` | Divergent or later — retain |
| `recovery/solis/stability-002-diagnostics` | `199b52de93a1af6342e8189f729b73e1c395d794` | Contained — retire as launch target |
| `recovery/solis/stability-002b` | `9efd2f154ee7534d6d486799dd387a4b150448da` | Contained — retire as launch target |
| `recovery/solis/stability-002b-verify` | `3714f5609187d768f1db3a93703f82d06258d7ba` | Divergent or later — retain |
| `recovery/solis/stability-002` | `05c5ea5dccb98682bb6377cbaa7f84dbea78ff63` | Divergent or later — retain |
| `recovery/solis/ui-a01-typography-persistence` | `e1d17b3ebcdead2f28825d666048097f0803ded2` | Contained — retire as launch target |
| `recovery/solis/ui-a02-typography-scaling` | `6344c397d5b7c7ea42c2e1ac39da3296ccc651ca` | Contained — retire as launch target |
| `recovery/solis/ui-a06-glyph-cleanup` | `81434f73ed46d479d125d28134777a28831c6c4e` | Contained — retire as launch target |
| `recovery/solis/watchdog-hardening` | `7f3f35753d4220c19e8450028f4e1f805ba74b7e` | Divergent or later — retain |
| `recovery/solis/width-p1-sidebar` | `957812754b0ef140c0e53cdbe9294e4fd9a2c6dc` | Contained — retire as launch target |
| `recovery/solis/wild-001-1-red` | `fa22f81c67b006641d828c78bb24f30c316fdf0a` | Contained — retire as launch target |
| `recovery/solis/wild-001-1` | `6cdbec8dabd86bc3122b9605cbd999680c72ca04` | Contained — retire as launch target |
| `recovery/solis/wild-001-2-red` | `65b4b31b9767a3453e4c71573dac66d309237b67` | Contained — retire as launch target |
| `recovery/solis/wild-001-2` | `fe9b49f135ff73156cbdf165103b445cf9d1954c` | Contained — retire as launch target |
| `recovery/soulless/feral-files-friends-visuals` | `1081b7f940b954b8bfc2749986fa67a49bb3c88b` | Contained — retire as launch target |
| `recovery/work/chronicle-calibration` | `f353c1624fdcdd43bb3b58804e9fb4450b5790b7` | Contained — retire as launch target |
| `recovery/work/pf-n01-c1-mode-witness` | `f6f05044feda0c0d1a281f0b03f1c048891fefbc` | Divergent or later — retain |
| `recovery/work/prep-l02-retention-contract` | `de88da185b43f66d68f8f3cf3c1e10fb8b1c2bb1` | Divergent or later — retain |
| `release/r02-production-shell` | `f5409be2585cb751af2de3cffaa0951bb32f2ae1` | Protected |
| `release/tpt-plugin-hub-integration` | `265920944e728a6f151631febfb8165578a3fdb5` | Protected |
| `release/tpt-v1-pluginhub-source` | `d26341c0cd275f6dbbb817fb4a7e914aab102628` | Protected |
| `repair/r02-lane-c-retained-bank` | `b27e06c736a2831a157ae93f3937749a852a2e3b` | Contained — retire as launch target |
| `research/living-gielinor` | `92d5982fbe06291fbc3d567021c795eb7a350866` | Divergent or later — retain |
| `research/living-gielinor-phase-iii` | `b7f1e7d89532627d0671c882a73ffe9a09ae2119` | Divergent or later — retain |
| `research/pathfinder-ds1-001` | `3099aceb2f3b4899b53f5f58ac6c0e00cf0b0b67` | Divergent or later — retain |
| `research/pathfinder-engine-spec-001` | `433fd50482e61532cb8c4593bd629c32c3b8a874` | Divergent or later — retain |
| `research/performance-discovery-wave-01` | `7438b7b2b52045cb6bdd2503293faeecb45c981d` | Divergent or later — retain |
| `research/performance-discovery-wave-02` | `7382a12c43f9ccb15b3d3f40be34b6c25d1f4c39` | Divergent or later — retain |
| `research/performance-discovery-wave-03` | `1c91ddcf4cd04a6b0dc17d474b2e069e989e5763` | Divergent or later — retain |
| `review/burrow-rare-drop-odds` | `ac3be73dd91f98d4b38c59e248499a9c5dec5402` | Divergent or later — retain |
| `review/native-audit-001-05-awt-diagnostic` | `70820a1721e6c34e1b4345845dc1a15bd60802c1` | Divergent or later — retain |
| `review/operation-sharp-raccoon` | `745a9f973fd226047838c4a33b4df44f1a8c3cc3` | Divergent or later — retain |
| `review/r02-root-launcher` | `696f10945a010cff32da978c96511d48e13ace6d` | Contained — retire as launch target |
| `review/solis-chronicle-collection-evidence` | `1d5e540ae1fc3a902f313e91316a02a10a93e915` | Contained — retire as launch target |
| `review/solis-chronicle-combat-achievements` | `1252ff08d3f973dc42de91e2fcf096d228630cf2` | Contained — retire as launch target |
| `review/solis-chronicle-full-collection` | `a1527833be0feed3e7b822fbe3ebc45da8ac5c9b` | Contained — retire as launch target |
| `review/solis-chronicle-live-kc` | `5581e0ffb4212f4108f0d82d3c3116d90ed2aa31` | Contained — retire as launch target |
| `scratch/work/pf-n01-c1-red` | `92878be8231ca5df06e5dc6eb86e626bdd55b659` | Divergent or later — retain |
| `staged/windows` | `ff7ac343d61eb8de7d9e33fd5d9189aa363d264f` | Release / distribution |
| `test/fr-windows-playtest` | `6fde39619942e2b330f96872c826949ed04c81db` | Divergent or later — retain |
| `test/r02-windows-playtest` | `317d97b02330baec7822628ae32aa0a411d06585` | Release / distribution |
| `tools/tpt-hub-test-harness` | `d5cad4ffed84d1f55b08878f497dbef97572afe6` | Divergent or later — retain |
| `ui/ingame-look` | `f9e66f5ff36ffe61e6c7fb35d72ca3d3beef2252` | Divergent or later — retain |

</details>
