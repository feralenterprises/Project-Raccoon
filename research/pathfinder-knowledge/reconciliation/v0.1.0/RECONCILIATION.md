# PF-K10-RECON · Pathfinder knowledge reconciliation (v0.1.0, revision R1)

**Status: documentation and reconciliation only. HOLD for coordinator review.** This is an owner-authorized exception to the knowledge HOLD, limited to this report. No catalog, schema, engine, lab, native, playtest or `main` change accompanies it. Pathfinder stays default-disabled. Dragon Slayer I stays frozen.

| Revision | Change |
| --- | --- |
| R0 | Reconciled the material reachable in the repository. The primary recovery inputs were missing (blocker R-1). |
| R1 | R-1 cleared. Folds in the recovery report and source register, verifies the register against Git, and revises §1–§8. |

## 0. Pins and inputs

| Ref | SHA | Notes |
| --- | --- | --- |
| `engineering/queue` | `2a2f4ca08679a50037a990438f8ae1ad9b2395f4` | The binding launch scope makes Firemaking the only active slice. |
| `dev/pathfinder-knowledge` (R0 base) | `2c4c194d3412815eb69239152ff6a7d2e02d3678` | Recorded knowledge HOLD pin. No concurrent writer. |
| `dev/pathfinder-engine` | `04fe81eb3387aee2096dee512c3cbd08cf4e60d9` | Engine HOLD. |
| `dev/pathfinder-lab` | `af386abf4c536812f056741e3f13ff70d23ac606` | PF-L11. |
| `dev/pathfinder-native` | `0ff20ca7c3c9564443b979d239cbf0068fea251a` | PF-N01-C2. |
| `test/r02-windows-playtest` | `1267383da2aa98f99ff0d2da653ce65b45fd8f24` | Not touched. |
| `main` | `cd59a8cea0430b87313aed0caccd29e7d11a2116` | Not touched. |
| Burrow donor (private repository) | `eb962df3962eb56b258ee065e50c9ee1d457e479`, `f2c8f70a118a4c681c8c9ff598ea1ae8196c1415` | Main donor pins named in the register. |

The two private recovery inputs are kept outside Git and identified by digest:

- Recovery report (owner-supplied text form), SHA-256 `76d2ad61e83312b5816a250f3a6739eca7371274afefebb5b59761a55213d4c6`.
- `Pathfinder-Knowledge-Source-Register.csv`: 696 records, 14 columns. SHA-256 `092cef23f06dff9cfbda74bb62bcf200848841c0d75ea28f8051aad1522b2598`.

**Neither file is published.** The register contains local machine locations, conversation-export references and private archive names, including the restricted holdout package. The recovery report is marked as a private project review. This document reproduces neither, and reports only identifiers, counts and project-authored analysis.

## 1. Recovered research inventory

### 1.1 Register verification (this pass)

A file's existence or matching hash establishes custody only. It does not establish that the game facts inside it are correct.

| Check | Result |
| --- | --- |
| Register file rows whose `sha256` is recorded against a Git commit | **325/325 match the bytes at that commit**: Burrow 267, Raccoon 58. |
| Register rows naming a local ZIP container, not a Git path | 3 rows. Not checkable from Git. Left as recorded. |
| Recorded `git_blob_id` values | 20/20 resolve. |
| Distinct Git commits cited | 7 Burrow and 11 Raccoon, all resolved. |
| Exact-duplicate groups | 6 groups covering 14 rows. A further 17 rows are name-based duplicate *candidates* only. |
| Open-provenance rows | 2: the December 6 voice Magic details, and the "Fresh Account to Song of the Elves" RuneLite plugin artifact. |
| Inspection status distribution | Archive entry hashed: 355. Historical saved file, bytes not verified: 98. ZIP screened: 55. **Split transfer part, reconstruction not verified: 42.** Saved text or workbook rows: 29. Remaining rows: other receipt, discovery or partial-identity states. |
| Recovery-report count spot check | Burrow `diary-tasks.tsv` at `eb962df`: 12 regions, 48 tiers, 492 task rows, matching K06. The Burrow rebuild test log records 315 tests successful and 0 failed, matching K06's broader count. |

### 1.2 Recovered packages, reconciled to the existing lanes

K-IDs are those of the recovery report. Lane labels in R0 (K1–K7 and E1/L1/A1/A2/H1) are replaced by task IDs to avoid a collision with the K-IDs.

| ID | Package | Existing Raccoon counterpart | Confidence carried forward | Rights and custody |
| --- | --- | --- | --- | --- |
| K01 | Master research workbook (18 tabs, Iron Ledger → Burrow R01) | None | Discovery index. Each row's own grade governs reuse. | Compilation under release hold. Private. |
| K02 | Burrow progression donor (quest, goal, skill and resource catalogs, Ironman alternatives) | Legacy `burrow/pathfinder/*` on canonical (subset) | Code and test lineage by revision. UI strings and curated order are not facts. | Private repository, BSD-2 (aknaus). Embedded Wiki and guide material is unreviewed. |
| K03 | Burrow Skills Waves 1–4 (about 20 skills) | None in Raccoon | Pass status is per-head only and never transfers. | Private. Unreviewed. |
| K04 | Quest sequencing (35 quests, 10 journeys, Nov. 18 audit) | Engine catalog has 44 quests. Legacy `GuideQuestOrder` has 215. | Gate edges are usable. Item lists and stages are often partial. | Contains editorial order (BRUHsailer, Oziris/ironman.guide). Restricted as ordering evidence. |
| K05 | Bowfa R2 model and ENGINE-003/PF-01 references | Engine goal `item:bowfa` | Route specification. Not a live recipe validation. | Under the PF-K04 hold. |
| K06 | PATHFINDER-DIARIES-48 (492 tasks) and rebuild | None | Structural checks pass. Per-task native observation is low confidence (G03). | Wiki-derived identifiers. Rights review needed. |
| K07 | PF-KNOWLEDGE-001 v0.1.0 | PF-K01 intake (public subset), PF-K02 review, PF-K03 facts | Validated structure. Source-backed per field only for the PF-K03 slice. | Catalog **HOLD**. |
| K08 | Theoatrix-expanded gear (498 rows), Build 19, Final 06 | Outfitter (R02) | **Zero populated exact IDs** per the prior audit. Candidate list only. | Third-party guide, owner-supplied. Restricted. |
| K09 | Wiki R08 and R06 boss transcripts, P0/R08 matrix | Outfitter and Chronicle fixtures | Per-field proof varies. Unknown cells are explicit. | Wiki text transcripts. Restricted. |
| K10 | Burrow intelligence packs (activities, quarantined gear, CA references, combat tasks, pets, encounters) | Chronicle, Outfitter, Friends, Current Activity | Identity donors. Staged counts are not coverage. | Private. Mixed. |
| K11 | XP Stash / Stored Supplies (801 recipes) | #98 XP Stash (HOLD `c714ab8`) | Arithmetic parity tests. Recipe rows are gated. | Private catalogue gate. |
| K12 | PF-PREP-001, SPEC, engine and lab handbacks | `dev/pf-prep-001`, engine branch, SPEC v0.4 | Design and regression lineage. | Holdout stays with its custodian. |
| K13 | Raccoon DS1 prototype, PF-K03/K05 | DS1 branch, PF-K05 facts | Frozen comparator. | Existing holds. |
| K14 | PF-N01 and PF-L11 | Native and lab lanes | Current qualified slice. | Public. |
| K15 | Conversation archives, QA waves W01–09, packages | None | Historical guidance. QA failing cases are reusable as regressions. | **Private. Never publish.** |
| K16 | Sourcing Research 01 and Popular Goals 01 | None | Candidate route and accounting examples. Java 17 CI and Windows acceptance unverified. | Private. Unreviewed. |

**Conflicts kept open, not resolved here** (recovery §C plus R0):

- **C-1, Construction crude chair 57 versus 58.** Preserve the source-backed candidate, the older value and the open native receipt check. Variable nails cannot be modeled as a minimum count.
- **C-2, guide order versus legal eligibility.** The legacy `GuideQuestOrder`, Oziris and BRUHsailer orders are editorial. Stage gates come from the reviewed record (Nov. 18 audit). The engine's 44-quest catalog is reconciled with none of them.
- **C-3, XP units.** Settled for Firemaking only (integer client XP, nominal tenths). Burrow rate and recipe examples are partly estimates.
- **C-4, ashes, campfire and Wintertodt.** Older Burrow material credits ashes at lighting and uses a supply-crate reward model. The K07 intake records a separate pickup and a reward-cart model. The accepted four-log slice credits **no** item output, so it is unaffected.
- **C-5, quest points and 2026 quest XP.** There is a legacy quest-point observation gap, and claim and use rules differ. Keep the false-READY counterexamples from QA.
- **C-6, boss and Combat Achievement denominators.** Workbook, board, staging pack and native catalog count different objects. Never join them without stable encounter and variant identity.

## 2. Knowledge-to-engine compatibility matrix

Existing contracts:

- `pathfinder.interface/1`: catalog quest and route planner. DS1 frozen at `d929b8b`.
- `pathfinder.numeric/1`: owned-stock Firemaking.
- `numeric/2`: timed historical bank.
- Native evidence adapter C1–C3.
- `pathfinder.knowledge-intake/1`: research envelope only.

`numeric/1` and `/2` are bound to the four-log methods file and are not a general skill contract. Burrow formats (Java, JSON and TSV), workbook rows and `catalog/1` stay separate. Donor files are kept intact and translated by meaning, never imported wholesale.

| Domain | 1. Supported now | 2. Recovered research | 3. Missing | 4. Fits existing contracts | 5. Needs engineering | 6. Unverified or restricted |
| --- | --- | --- | --- | --- | --- | --- |
| Firemaking (4 logs) | `numeric/1` and `/2`, qualified adapter, default-disabled | K07, K14, PF-K03 | Activation gaps 1–4, policy windows, acceptance | Yes | Native gap closures only | Tool possession not admitted |
| Firemaking (other logs, campfire, Wintertodt) | — | K07 (16 burns), K02 | Cleared facts, C-4 | No | Stochastic and minigame outcomes | K07 HOLD. **Out of first scope.** |
| Herblore | — | K07 (115), K03 wave 3, K11, K16 | Seed, herb and secondary sourcing; boosts; decant; crop outcomes (G02) | Partly (K07 multi-input shape) | Multi-input joint ledger | K07 HOLD, K03 private |
| Construction | DS1 plank and nail debits | K07 (49), K03 wave 1, K16 repair-kit journey | Room and contract state, variable nails, Plank Make distinction | No | Mutable state, multi-input | C-1, holds |
| Thieving | — | K07 (13), K03 wave 3 | Success, damage and pouch behavior (G02) | No | Stochastic outcomes | Holds |
| Agility | Coarse `train:agility` | K03 wave 4 (course alternatives) | Cleared facts | No | Course and lap model | K03 private |
| Other skills | Coarse `train:*` rows | K03 waves 1–4, K11 | Everything numeric | No | Generalized methods data | Private |
| Magic and spellbooks | — | Fragments across K02, K06, K09 and Outfitter (spell, active book, rune substitution, pouch) | A spell, book and rune catalog (none found); the Dec. 6 voice details | No | Distinct fields for spell, active book, switch, staff substitution, runes, pouch | Open provenance |
| Combat and equipment | DS1 arena readiness | K08, K09, K10, Outfitter | Exact IDs for K08 (zero populated), variant readiness (G01) | Through Outfitter and Central Intelligence | Read-only Outfitter bridge; no new gear system | K08 third-party, K09 Wiki transcripts |
| Quests and unlocks | `interface/1` (44 quests, DS1 frozen) | K02, K04, K05, K13 | Per-goal route manifests (G04); quest-completion evidence | `interface/1` exists; its qualification is frozen | Evidence via the existing intelligence path | Guide order restricted |
| Achievement diaries | — | K06 (492 tasks, 48 tiers) | Native completion mapping per task, tier versus claim (G03) | No | Evidence first | Wiki-derived |
| Resource acquisition | DS1 alternatives | K02, K07 (284 resources), K16 | One ledger across subgoals | DS1 only | Shared ledger (D5) | Holds |
| Ironman and account mode | Mode gate (C1), 3 engine variants | K02, K04, K05 | Mode applied as a constraint across all domains | C1 observer | Stale mode row (gap 2) | Guide-derived Ironman order restricted |

**No duplicate systems.** These existing systems need one owner decision on a shared material ledger (D5) before any second skill is designed:

- the engine's joint-budget seam;
- K11 XP Stash allocation (801 recipes);
- K16 sourcing-journey accounting.

K08 to K10 gear and encounter data must flow through Outfitter and Central Intelligence, never into a Pathfinder-owned copy.

### Dependencies

```
account mode (C1) ────────┬─> every domain (Ironman is a constraint, not a domain)
skill XP and level ───────┤
inventory (INV-1/INV-4) ──┤
timed bank (numeric/2) ───┘
quest completion evidence ──> Herblore gate, skill unlocks, diaries, Bowfa (K05), spellbook unlocks
diary completion evidence ──> K06 tiers, Thieving rates, diary-gated rules
active spellbook, rune pouch, staff ──> Magic actions, Plank Make, diary spell tasks
shared material ledger (D5) ──> Herblore, Construction, K16 journeys, K11 overlap
stochastic outcome contract ──> Thieving, Wintertodt, Gauntlet, drop-based acquisition
mutable state ──> Construction rooms and contracts, farming cycles
rights clearance per source family ──> any data reuse from K01–K11, K15, K16
```

## 3. Firemaking integration gap analysis

The recovered research does not change the first slice. K07 records 16 log types, campfires and Wintertodt, but the first slice stays at four logs and a tinderbox with no item output.

| Required property | Status | Evidence |
| --- | --- | --- |
| Owned resource accounting | Preserved | PFE03-N05 to N07 |
| Skill XP and base level | Preserved | PF-K06. PFE03-N01 to N03b. |
| Level-gated actions | Preserved | PFE03-N05 and N06 |
| Mixed log inventories | Preserved | PFE03-N05; `numeric/2` mixed-form example |
| Resource conservation | Preserved | PF-K09 vectors: no 30 + 100 = 130 double count |
| Banked versus accessible | Preserved | `numeric/2` confirmed and conditional tiers |
| Unknown and stale evidence | Contract preserved; **native open** | Activation gaps 2 and 3 |
| Deterministic and honest status | Preserved | PFE05-K05; PFE03-N04 says a forecast never reports COMPLETE |

**Cross-lane fact check.** The PF-K03 facts and the engine methods file at `04fe81e` hold identical tuples: 4/4.

**Recovered-research impact.**

- C-4 does not touch the slice.
- The K15 QA false-READY patterns (lost gates, depleted stock) are worth preserving as lab regressions, through the lab owner only.

**Smallest remaining requirements.** These are existing owners and are not reassigned:

1. C3-INV owner clearance. INV-4 still withholds carried inventory.
2. Close activation gaps 1–4 (recovery G05).
3. Independent lab qualification of those closures.
4. Owner policy windows (6 s and 120 s provisional).
5. Signed-in Windows acceptance, then a separate activation decision.

## 4. Remaining native evidence requirements

| Evidence | State | Needed by |
| --- | --- | --- |
| Skill XP and real level | Qualified path | All skills |
| Current inventory | INV-1 accepted; C3-INV pending; INV-4 withholds carried stock | All |
| Timed historical bank | `numeric/2`; gap 3 open | All |
| Account mode | C1; gap 2 open | All, Ironman especially |
| World classification | `membersWorld` incomplete | Member content |
| Reusable tool possession | Not admitted | Every tool-gated method |
| Worn equipment | Exists for Outfitter; no Pathfinder mapping | Combat, gear gates |
| Quest completion | PF-N01 scope: readiness and completion only | Quests and every unlock |
| Diary completion per task and tier, and reward claim | K06 candidate task bits unvalidated (G03) | Diaries |
| Active spellbook, rune pouch contents, staff substitution | No Pathfinder evidence; K02 and Outfitter fragments only | Magic |
| POH and room state, activity and contract state | No evidence | Construction, minigames |
| Special storage and same-opening bank | Scope and identity unresolved | Stock accounting |

## 5. Provenance and rights exceptions

| Material | Exception | Action before any use |
| --- | --- | --- |
| Source register and recovery report | Local paths, conversation references, private and holdout archive names | Keep private. Cite by SHA-256 (§0). |
| K01 workbook | Compilation under release hold | Row-grade review per reuse |
| K02, K03, K10, K16 (Burrow) | Private repository, BSD-2 by aknaus, embedding Wiki and guide material | Owner confirms relicensing intent; field-level origin review |
| K04 guide orders | BRUHsailer, Oziris and ironman.guide editorial ordering | Comparison evidence only, never eligibility |
| K06 diaries | Wiki task identifiers and requirements | Rights review; independent source per field |
| K07 intake | 192 sources `PENDING_RESEARCH_B` | Per-skill review like PF-K02, then an independent subset like PF-K03 |
| K08 gear | Third-party Theoatrix guide; zero exact IDs | Do not publish. Crosswalk through Outfitter only. |
| K09 boss transcripts | Wiki text | Do not publish. Use as a source map. |
| K11 XpData | #98 catalogue gate | Existing gate |
| K12 holdout | Custodian only | Never disclose |
| K15 conversation exports | Private conversations | Never publish. Cite guidance by register row only. |
| Engine catalog | PF-K04 owner flag | Owner decision |
| Open: Dec. 6 voice details; Fresh Account to SotE plugin | Unresolved provenance | Recover and inspect. Classify on arrival. |

## 6. Prioritized progression roadmap

Firemaking is the only executable slice. All other work is preparation, dependency-ordered, and not implemented before the Firemaking activation decision.

| Priority | Domain | Strongest recovered donors | Gate before work |
| --- | --- | --- | --- |
| 0 | **Firemaking** (active) | K07, K14 | §3 items 1–5 |
| 1 | Quest, unlock and diary completion **evidence** | K04, K06, K13 | Activation decision; source-only evidence mapping like PF-K08 |
| 2 | Shared ledger decision (D5) | K11, K16, engine seam | Coordinator decision; no build |
| 3 | Herblore | K07, K03, K16 | Priorities 1 and 2; K07 Herblore rights review |
| 4 | Construction (with Plank Make as a Magic-gated alternative) | K07, K03, K16 | Priority 3's ledger; C-1; POH evidence |
| 5 | Magic requirements (book, runes, pouch, staff) as cross-cutting fields | Fragments, open voice source | Voice and plugin provenance recovered; evidence for book and pouch |
| 6 | Thieving and other stochastic activities | K07, K03 | Stochastic contract |
| 7 | Combat and equipment via Outfitter | K08–K10 | Outfitter ownership; exact-ID crosswalk (G01) |
| 8 | Agility and remaining skills | K03 waves | Rights review; generalized methods data (D4) |
| 9 | Diary planning (beyond evidence) | K06 | Priority 1 evidence per task |
| — | Resource acquisition, Ironman | K02, K05, K16 | Applied inside each domain |
| Held | DS1 (frozen); Bowfa (outside launch scope) | K05, K13 | Existing restrictions |

## 7. Exact engineering dependencies

| ID | Dependency | Owner (existing) | Blocks |
| --- | --- | --- | --- |
| D1 | C3-INV clearance and activation gaps 1–4 | Owner; Solis native | Firemaking activation |
| D2 | Independent qualification of D1 | Feral lab | Activation |
| D3 | Policy windows and signed-in acceptance | Owner | Activation |
| D4 | Generalized methods data (a new numeric version, not a new schema family) | Claude engine; design later | Priority 3 onward |
| D5 | One shared material ledger across engine, XP Stash and sourcing | Coordinator decision | Priority 3 onward |
| D6 | Quest and diary completion evidence through existing intelligence | Native and intelligence owners | Priorities 1, 3 and 9 |
| D7 | Stochastic-outcome contract | Engine design | Priority 6, Wintertodt, Gauntlet |
| D8 | Rights review per source family (§5) | Knowledge, owner | Any data reuse |
| D9 | Recover the 2 open-provenance items and verify the 42 split transfer parts | Owner and knowledge | Magic (priority 5); custody closure |

## 8. Recommended next assignments

1. **Next engineering dispatch (critical path):** D1 within existing native ownership, once PREP-T01-R2 frees the lane. No knowledge-lane dependency.
2. **Next knowledge dispatch, after coordinator review:** PF-K11-PREP, a source-only mapping of quest, unlock and diary-completion evidence through Central Intelligence. It uses K04, K06 and K13 as donors and K06's Desert Hard regressions as test lineage, in the shape of PF-K08. No data import.
3. **Owner:** D9. Recover the December 6 voice details and the Fresh Account to SotE plugin citation. Decide Burrow relicensing intent (D8).
4. **Coordinator:** the D5 ledger ownership decision before any second skill is designed.

## Verification performed

- Pinned all branch heads in §0. Knowledge head equals the HOLD pin.
- `sha256sum -c RECOVERED-SHA256SUMS.txt`: 5/5 OK.
- PF-K03 facts versus the engine methods file at `04fe81e`: 4/4 identical.
- Engine `bash build.sh test` at `04fe81e` under **OpenJDK 21.0.13.1 with `--release 11`**, not the pinned Temurin 11 gate. 312 checks passed across 14 suites, 0 failed, 1 unavailable. Informational only.
- Register checks (R1):
  - 325/325 file SHA-256 values match the Git bytes at the cited commits.
  - 20/20 blob IDs resolve, and all 18 cited commits resolve.
  - Diary counts were recomputed from Burrow `eb962df`.
- Not performed:
  - Bytes for the 98 saved files and 42 split parts, which are outside Git.
  - Any game-fact verification, validator runs on held data, lab, native, live-client or hosted CI.
