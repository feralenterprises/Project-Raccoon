# OBJ-001 — Persistent objective intelligence

Branch `recovery/claude/obj-001-objectives`, based on canonical playtest `2325462` (merge of PR #91). Target: `test/r02-windows-playtest`. `main` is untouched. Nothing here is native acceptance: every result below is from synthetic observations, headless rendering or CI.

## 1. Reconnaissance and reconciliation

| Existing system | What it already does | OBJ-001 decision |
|---|---|---|
| Central Intelligence: `FixtureSnapshot` built by `LiveSnapshots` from `AccountStore` + `AccountObservationLedger` | Account-scoped skills (level and exact XP), bank / inventory / worn containers with CURRENT / HISTORICAL / INCOMPLETE states, official KC, the session archive, all with provenance and freshness | The **only** account evidence source. No second account database, no item or XP reader of our own. |
| `AccountStore` single disk worker (`submitIntelligenceWork`), per-key files in `.raccoon-r02-playtest/accounts` | The account record and the PAR-02 history sidecar | Objectives are a **sidecar of the same store**: `<key>.objectives`, read and written only on that worker. No new thread, executor or folder. |
| ACT-02 producer (`BurrowActivityFeed`, `RaeunAdapter`, PR #91): typed `ActivityFeed.Course` (this login) and archived `prison_of_raeun-<n>-<hex>` records (`SessionRecorder.projectRaeun`) with laps, active time, Agility/Thieving XP and witnessed Sunken treasure | Qualified course observations | **Consumed, not reconstructed.** Live course → "this session"; archived record → credited once to each relevant objective by its own id. |
| Feral Files (`FilesPanel`, Journal / Sessions) | Read-only archive of completed records | Gains a third **Objectives** tab (PLAY only). Journal, Sessions, record detail, filters, Back and history unchanged. REVIEW / demo keep exactly two tabs. |
| Current Activity (`ActivityPanel`, ACT-02 sections) | Live activity and Ræun course sections | One **Objectives** card after the existing sections, only when an open objective is relevant. Existing sections untouched. Stores nothing. |
| `ActivityEngine.setGoal` / `CurrentActivitySnapshot.Goal` | A session-only count goal inside the Burrow engine; not wired in PLAY | Left as is (session-scoped). Not a persistence layer; no duplicate created. A later slice can feed it from objectives. |
| Home milestone (`HomeModel` Scurrius demo KC goal from frozen inputs) | Demo presentation | Untouched (no Home redesign). The `Objectives` contract (`board()`, `relevantTo()`) is what Home will read later. |
| Pathfinder (`dev/pathfinder-*`, PF-PREP-001 reserved) | Routes and planning | Untouched. Objectives record **what** and **actual progress**; Pathfinder decides **how**. Mark costs are listed as requirements, never as a route. |
| AFK-114 (post-merge session/trip/loot boundaries), AFK-119 (residual cross-panel tracking after ACT-02, HOLD) | Verification tasks | Not duplicated. Findings for them are listed under §6 as producer items, not fixed here. |

Ownership respected: no edits to ACT-02 producer code (`playtest/combat`), Pathfinder branches, Home, or other lanes' panels beyond the two consumer surfaces named in the directive.

## 2. Objective data contract (`src/r02/java/.../r02/objective`)

```
Objective            id (obj-<16 hex>), templateId, title, createdAt, state {ACTIVE, PAUSED, COMPLETED, ARCHIVED}, stateAt,
                     requirements[], relevantActivities{activityId}, baseline{"xp:<skill>"|"kc:<key>" → verified value at creation}
  Requirement        SKILL_XP(skill, target XP) | ITEMS(pieces[]) | COUNT(official KC key, target)
    Piece            key, label, iconItemId, acceptedIds[] (any counts), costs[]
      Cost           key, label, amount, unitIds[], exchangeIds[] (1:1 exchangeable), source
ObjectiveLedger      contributions{recordId → Contribution(activityKey, started, laps|-1, activeSeconds|-1, xp{skill}, items{id})},
                     pauses[from,to], completion(at, evidence)
ObjectiveBook        account, objectives[], ledgers{objectiveId}           — one per account, immutable
ObjectiveProgress    status {VERIFIED_COMPLETE, RECORDED_COMPLETE, LIKELY_COMPLETE, IN_PROGRESS, UNKNOWN},
                     lines[] {MET, MET_SAVED, NOT_SEEN, PARTIAL, UNKNOWN; have|null, need, source, asOf},
                     outstanding[] (needed, held|null, exchangeable|null), session|null, cumulative, eta|null + reason
Objectives (service) board(), relevantTo(activityId), templates(), create(scope, template, params), setState(scope, id, state), onChange()
```

Rules the code enforces:

- **Independent of sessions.** The book is keyed by account, not login, epoch, world or activity. Logout, banking, hopping, activity changes and restarts never reset it.
- **Single calculation.** `ObjectiveEvaluator` is pure and is the only place progress is computed; panels only format (`ObjectiveText`).
- **Evidence qualification.** A container read by the live client this login (including the bank as last opened) is *observed*; a value carried from an earlier run is *saved*: shown as "Owned · saved" / LIKELY_COMPLETE, never recorded as complete. Absence is "Not seen" only when bank, inventory and worn were all read; the POH costume room is never observed, so nothing is ever "not owned".
- **No double counting.** Bank + carried add only when read at the same moment; otherwise per-item maximum (Burrow `BankEvidence.combined()` rule). Archived sessions are credited by producer record id: repeated, restored or replayed records change nothing. A session that started before creation or inside a pause is never credited.
- **Unknown is never zero.** Missing XP, KC, containers, laps or active time stay null / -1 and block completion and estimates.
- **Completion** is set only by `observe()` from VERIFIED evidence, recorded once with its evidence text, and survives items later leaving observation.
- **Estimate** only for an Agility XP target with Ræun rate evidence: ≥ 30 min credited/live course time over ≥ 5 laps, every credited session carrying active time. Always labelled "(estimate)". Item objectives: no estimate (chest drop rates are not published).
- **Persistence**: `raccoon-objectives/1`, URL-encoded tab rows, SHA-256 trailer, temp → fsync → atomic move, `.bak` of the previous good file. Tampered/damaged → `.corrupt-<n>` + backup; a newer schema is left untouched and the board becomes read-only. Changes are refused until the account's file has been read.

Future consumers: Home reads `board()`/`relevantTo()`; Pathfinder reads `Objective` + `ObjectiveProgress.outstanding` as the "what"; a boss KC objective is `COUNT(officialKc key)` (synthetic test, not offered in UI during the pilot).

## 3. Prison of Ræun pilot — sourced game facts

| Fact | Source |
|---|---|
| Graceful ids (grey, 6 Kourend houses, skillcape, Hallowed, Trailblazer, Adventurer, Wyrm, Fremennik; item + worn; placeholders excluded) | RuneLite gameval `ItemID` at runelite master `53b7a5ec` (the pinned 1.13.8 client predates the Fremennik items) |
| Mark of grace 11849, Fremennik graceful kit 35027, Sunken treasure 35033 | same |
| First-purchase marks: hood 35, cape 40, top 55, legs 60, gloves 30, boots 40 (260) | OSRS Wiki, Grace's Graceful Clothing (stored copy 2 Dec 2026) |
| Fremennik piece = one grey piece + one kit (kit consumed, untradeable); 6 kits for the set; kit from the Prison of Ræun reward chest | OSRS Wiki, Fremennik graceful ornament kit; Graceful outfit |
| Sunken treasure → Mark of grace, one for one, Volf Olafson | OSRS Wiki, Prison of Ræun |
| XP table (level 81 = 2,192,818) | Standard formula; asserted in tests |

Nothing about the owner's account (pieces, XP, marks, kits) is hard-coded. The Agility picker starts at the next level above the verified level.

## 4. Files

New: `objective/{Objective, ObjectiveTemplates, Holdings, ObjectiveLedger, ObjectiveProgress, ObjectiveEvaluator, ObjectiveBook, ObjectiveBookFile, Objectives, ObjectiveService, ObjectiveText}.java`, `panel/activity/ObjectiveSections.java`, `r02test/.../objective/ObjectiveTests.java`, `r02test/.../panel/files/ObjectiveNativeEvidence.java`, this document.
Changed: `shared/RouteContext.java` (default `objectives()`), `assembly/R02Composition.java`, `host/PlaytestSession.java`, `host/HostLifecycle.java` (PLAY wiring), `panel/files/FilesPanel.java` (Objectives tab and detail), `panel/activity/ActivityPanel.java` (Objectives card), `build.gradle` (`objectiveTests` in `check`, owner-run `objectiveNativeEvidence`), `docs/TPT-FUNCTIONAL-PARITY.md` (PAR-10.02).

## 4a. Operation Regroup corrections (review at `73b51ac`)

Branch reconciled with canonical playtest `095348b` by merge (no history rewrite; Rogue artwork merges #95/#97 included, no conflicts). Each finding was reproduced red on the unchanged candidate before correction; the reproductions are now permanent checks in `objectiveTests`.

| Finding | Reproduced (unchanged `fa17eab`) | Correction | Now |
|---|---|---|---|
| Accepted changes lost on signout / rebind with a write pending | Auditor probe as a test: worker held, two creates, sign out → 1 of 2 on disk. A→B→A: A's pause and second create lost | Before a binding ends, its latest unsaved book is handed to the store's reserved terminal budget (`submitFinalIntelligenceWork`, ordinary budget as fallback) on the same single worker, queued behind any write in flight, bounded retries; write completions are binding-aware. `ObjectiveService.close()` does the same at shutdown; `HostLifecycle` closes it before the store. EDT never waits; no new store or thread | Signout 2/2; A→B→A both books exact; shutdown with three pending creates 3/3 (red 2 checks with the flush removed); restart restores them in order |
| A session spanning a pause gets full credit | Probe: pause 100–200 s, record starts 50 s, 600 s active → 1,000 XP credited | Conservative crossing rule in `ObjectiveLedger.creditable`: credit only when the session's whole known span lies outside every pause. Earliest end = start + active time; known end = start + elapsed wall time when recorded (live Ræun records leave it unavailable). A session that overlaps a pause, or cannot be shown not to, is not credited at all; nothing is split; record ids unchanged | Probe 0 XP; active time reaching into the pause excluded; known-elapsed session ending before the pause credited once; session from the resume instant credited; earlier credit survives a later pause |
| Live progress has no create/pause/session boundary | Live course has no session id or start time | Wording, not admission: the live course is labelled "Activity session (whole)" ("(not counted)" while paused); credited archive is "Counted sessions"; Feral Files note: the live session counts once archived, if it started after the objective and outside any pause. Never summed into credited totals | Checked in `objectiveTests` and on the rendered Files detail |
| Timing-sensitive lifecycle test | First run 99/103, second 103/103 | "changes wait until loaded" runs with the store worker held (deterministic); suite exits on an unexpected exception instead of hanging on a live store thread | 15 consecutive runs 132/132 |

Rendering: new `objectiveFilesRendering` (in `check`, public inputs): Feral Files Objectives list, Agility detail, paused Agility detail, Graceful detail and completed list × 225/263/280 px × 4 text scales × regular/bold — 120/120 layout audits, no artwork (synthetic, not native acceptance). Current Activity's card needs the private frozen package: owner-run `objectiveNativeEvidence`.

## 5. Known limitations

1. Native acceptance has not happened. All evidence is synthetic or headless.
2. Item sprites are absent in the headless evidence (no game cache); the live client draws cache sprites.
3. Marks of grace picked up on rooftop courses and Sunken treasure exchanges at Volf are reflected only through holdings (bank/inventory), not as acquisition events; "acquired since created" counts only ACT-02's witnessed Sunken treasure.
4. Fremennik kits obtained are not attributed to sessions (see §6.1); kits held are counted from containers.
5. Duplicate Graceful pieces now cost coins once the set is green-logged (1 Dec 2026 change); the objective lists first-purchase marks only and does not decide the route (Pathfinder's job).
6. POH costume room, group storage and other unobserved storage can hide owned pieces: they read "Not seen", and an objective may stay open until the piece is carried, worn or banked.
7. "This session" uses the live `ActivityFeed.Course`; it is folded into cumulative only once ACT-02 archives the session at the end of the login.
8. Course XP rate uses archived `activeSeconds` (activity session active time) plus live `courseTicks`; both come from ACT-02 as recorded.
9. The board is evaluated on the EDT on each same-scope revision (≤ 64 objectives × archive size); no profiling beyond the headless runs has been done.

- Pause rule is conservative: a Ræun session that started before a pause and is archived only after it (end unknown) is not credited, even if it actually ended before the pause. A producer-recorded end time (elapsed wall time) would let such sessions be credited.
- The ETA still uses the live course as rate evidence (a rate, not credit).
- `Holdings` all-CURRENT unequal-timestamp case (Regroup finding 4) is unchanged: canonical producers publish the bank HISTORICAL; not established as reachable live.

## 6. Upstream producer items (for the ACT-02 owner; not changed here)

1. **Kit and other chest rewards are not witnessed.** `RaeunAdapter` / `SessionRecorder.projectRaeun` record only Sunken treasure in the loot ledger. Fremennik graceful ornament kits (35027), coins, and Fremennik sail fabric from the same chest are not attributed, so "kits acquired since created" is unavailable.
2. **No typed per-skill session XP outside Ræun.** `ActivityFeed.View` carries text rows only; a skill objective for any other activity cannot show "this session" progress without a typed field.
3. **No exchange events.** Sunken treasure → Mark of grace trades are not observed as events; holdings reflect them after the next container read.
4. **Live view has no session id.** `ActivityFeed.View` does not expose `CurrentActivitySnapshot.sessionId`, so the objective service cannot link the live course to the archive record it will become; it keeps them apart instead (no overlap, but no early folding).

## 7. Independent qualification handoff (Feral)

Run on the PR head after CI is green, on Windows with the normal private inputs:

1. `gradlew objectiveTests` — expect `OBJ-001 objectives: N/N checks passed`.
2. `gradlew objectiveNativeEvidence -PlaneInputs=... -Pr02Package=... -PobjectiveEvidence=OUT` — expect 60 PASS lines and screenshots for 225/263/280 px.
3. Regression: `gradlew check`; Feral Files Journal / Sessions / record detail / Back unchanged in REVIEW (two tabs) and PLAY (three tabs).
4. Cross-account: sign in to account A, create objectives, sign in to account B (no objectives visible), back to A (restored).
5. Damage: corrupt `<key>.objectives` by hand → a `.corrupt-1` copy, backup recovered, notice shown; never silently emptied.

## 8. Owner native acceptance checklist (signed-in, candidate head)

| # | Do | Expect |
|---|---|---|
| 1 | Feral Files → Objectives. Create Full Graceful, Fremennik Graceful, Agility level 81. | Three objectives; the level list starts above your verified Agility level. |
| 2 | Open your bank once. | Graceful pieces read **Owned** (bank, inventory or worn); missing ones **Not seen**; Marks of grace needed vs held (+ Sunken treasure). |
| 3 | Fremennik detail. | Kits needed vs held; grey base pieces per slot. |
| 4 | Run Prison of Ræun laps. | Current Activity shows an Objectives card: XP left, this session +XP, earlier sessions, time left only after 30 min over 5 laps. |
| 5 | Open a chest with witnessed Sunken treasure. | Graceful/Fremennik "This session +N treasure". |
| 6 | Bank, hop, change activity, log out, close RuneLite, reopen, return. | All three objectives and earlier-session totals unchanged; this login's session added once. |
| 7 | Withdraw marks from the bank. | Marks held do not double. |
| 8 | Pause the Agility objective, run a lap, resume. | The paused lap's session is never credited. |
| 9 | When all six pieces are banked/worn and seen by the client. | Full Graceful moves to **Completed** in gold, with date; stays complete if you store pieces elsewhere. |
| 10 | Layout at 225, 263, 280 px, normal and extra-large text. | No clipping; one card per section; gold only on completed. |

Record the candidate SHA, screenshots and any value that differs from the game.
