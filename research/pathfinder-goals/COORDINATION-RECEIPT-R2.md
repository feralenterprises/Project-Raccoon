# Pathfinder R2: coordination packet and dispatch receipts

**For:** the engineering coordinator (`engineering/queue`).
**Basis:** owner R2 response, 2026-12-07.
**Status:** HOLD for coordination and independent qualification. Nothing is merged, activated or promoted. `main` is unchanged.

## 1. Published development commits

| Branch | Head | Notes |
|---|---|---|
| `dev/pathfinder-goals` | `d30d8f84409d6af85bab828f8eac4c7620a95b29` | Previous delivery, published unchanged (base playtest `7347b49`) |
| `dev/pathfinder-goals-r2` | see this file's commit | R2 development line (base `9578127`) |
| `dev/pathfinder-goals-r2-candidate` | `9f903473e99481e01635dc8a9a1b85cc9b2c9d1b` | **Integration candidate:** the net R2 change as one commit on canonical `test/r02-windows-playtest` `1081b7f940b954b8bfc2749986fa67a49bb3c88b` |
| `dev/pathfinder-knowledge` | `d2b5af2` (fast-forward from `2c4c194`) | Reference maps v0.1.0 and v0.2.0, the living-map r2 render, the R2 source investigation, and the Close Goal demonstration |

All pushes were ordinary fast-forwards or new branches. No remote history was rewritten.

## 2. Reconciliation against the latest canonical playtest (request to the coordinator)

**Candidate:** `9f90347` on canonical `1081b7f`. Footprint:

- Pathfinder goal planner, knowledge and map packages;
- their tests and resources;
- `research/pathfinder-goals`;
- two test tasks in `build.gradle`.

**No** host plugin, host test, host package, `src/main` or native evidence change.

**Local verification on that exact tree** (Java 11 javac; not hosted CI):

| Check | Canonical `1081b7f` | Candidate `9f90347` |
|---|---|---|
| R02 suites (the 21 that are shared; 26 defined) | baseline | **identical results and exit codes** |
| GoalPlannerTests | — | 76/76 |
| GoalMapTests | — | 35/35 |
| HostTests | 515 passed, 2 jar-build failures | 515 passed, the same 2 failures |

**Asks:**

1. Run hosted CI on the exact candidate head.
2. Record it in the queue as a held Pathfinder development candidate.
3. Name the qualifying lane, an independent qualification as for PF-L11.

The existing Pathfinder activation hold, the Firemaking-only active slice and the Dragon Slayer I freeze are untouched.

## 3. Dispatches

Each request is published at a pinned commit in this branch. GitHub issues and pull requests could not be opened from this session (its GitHub CLI token is invalid). The coordinator is asked to relay each one to its owner and to record acknowledgement in the queue.

| # | To | Request | Document |
|---|---|---|---|
| D1 | Engineering coordinator | Reconcile and qualify the R2 candidate (section 2) | this file |
| D2 | Research engine owner (`dev/pathfinder-engine`) | Numeric model extensions E1–E5 (secondary inputs, shared inputs, non-monotonic rewards, optional tool, recipe chains); 5 questions | `proposals/NUMERIC-MODEL-EXTENSIONS.md` |
| D3 | Research engine owner | Record: the goal network's adapter now follows numeric/2 (timed bank) exactly; parity 9/9 against `04fe81e` | `reconcile/RECONCILIATION.md` |
| D4 | Shared UI asset / sprite contract owner | 24 `NativeSprite` skill entries: 23 `SOURCE_VERIFIED`; Sailing verified gameval-only (228), with a proposed `GAMEVAL_ONLY` rule for `SpriteIdCheck` | `COORDINATION.md` request 1 |
| D5 | Native Account Intelligence owner | Spellbook evidence: project `VarbitID.SPELLBOOK` (4070; 0 Normal, 1 Ancient, 2 Lunar, 3 Arceuus) as verified evidence | `COORDINATION.md` request 2 |
| D6 | Native Account Intelligence and Firemaking native (bank custody) | A qualified capture origin for saved banks (`ACCEPTED_HOST_CAPTURE` / `SAME_ACCOUNT_STORE_RESTORE`) | `COORDINATION.md` request 4 |
| D7 | Owner | Knowledge sources: drop tables have no permissive source; decision K-DROPS-0 | `dev/pathfinder-knowledge` `sources/R2-SOURCE-INVESTIGATION.md` |

**Receipt status:** all seven are dispatched by publication and **unacknowledged**. No owner has replied yet.

## 4. Unresolved blockers

| Blocker | Owner | Effect until resolved |
|---|---|---|
| Hosted CI and independent qualification of the candidate | Coordinator / qualifying lane | No promotion request |
| Numeric model extensions (D2) | Engine owner | Only Firemaking is authoritative; every other skill shows PROVISIONAL figures (all methods kept) |
| Qualified capture origin (D6) | Native Account Intelligence / bank custody | A saved bank never reaches the numeric authority (shown as "last seen", never as proof) |
| Spellbook evidence (D5) | Native Account Intelligence | Spellbook requirements show "?" |
| Skill sprite entries and the Sailing rule (D4) | Sprite contract owner | Skill nodes draw the plain medallion |
| Drop tables, monster stats (D7) | Owner | No drops or monster data in the plugin |
| Wiki-derived fact sheets in the plugin | Owner | The DT2 curated sheet stays outside the bundle; the bundled data is Quest Helper (BSD-2) only |
| Dragon Slayer I side effect of extractor fix `e1b5236` | Coordinator | DS1's extracted requirements in the shared graph changed (generic fix, no DS1 work). Review against the freeze |
| Shortest Path copyright-holder placeholder | Upstream maintainer | Attribute "Shortest Path contributors" until clarified |

## 5. Next executable assignments (proposed; dispatch is the coordinator's)

| Id | Lane | Assignment | Gate |
|---|---|---|---|
| PF-G-R2-Q | Independent qualification lane | Qualify `dev/pathfinder-goals-r2-candidate` `9f90347` on canonical `1081b7f`: hosted CI, invariants (ALT-INV, the stale and unknown rules, numeric parity) | Coordinator dispatch |
| K-TRANSPORT-1 | Pathfinder knowledge | Import Shortest Path transport tables and RuneLite transport/teleport tables as `transport` nodes with requirement edges and per-row provenance | Licence notice; no plugin activation |
| K-RATES-1 | Pathfinder knowledge | Import Wise Old Man EHP/EHB (MIT) as labelled best-case time for route comparisons | Engine owner confirms rates stay outside the numeric authority's projection |
| E-NUM-2 | Research engine owner | Respond to D2; design `numeric-methods/2` if accepted | Engine qualification |
| N-SPELL-1 / N-ORIGIN-1 | Native Account Intelligence | D5 and D6 projections | Native qualification |
| UI-SKILL-ICONS | Sprite contract owner | D4 entries and the Sailing rule | `SpriteIdCheck` |
| K-DROPS-0 | Owner | Decide W-class drop tables (citation only, runtime lookup, or clearance) | Owner |
