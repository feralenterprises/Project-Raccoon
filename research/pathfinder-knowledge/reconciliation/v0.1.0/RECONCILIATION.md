# PF-K10-RECON · Pathfinder knowledge reconciliation (v0.1.0, revision R4)

**Status: documentation and reconciliation only. HOLD for coordinator review.** This is an owner-authorized exception to the knowledge HOLD, limited to this report. No catalog, schema, engine, lab, native, playtest or `main` change accompanies it. Pathfinder stays default-disabled. Dragon Slayer I stays frozen.

| Revision | Change |
| --- | --- |
| R0 | Reconciled the material reachable in the repository. The primary recovery inputs were missing (blocker R-1). |
| R1 | R-1 cleared. Folds in the recovery report and source register, verifies the register against Git, and revises §1–§8. |
| R2 | Coordinator corrections. Adds the record-count reconciliation (696 versus 575, §1.0) and an exclusive verification-tier partition of all 696 rows (§1.1). Specifies the shared-resource architecture (§2.1). Replaces §5 with a source-specific rights classification. Adds a preserved gap register (§5.1). Softens R1 confidence wording that could read as verified game facts. |
| R3 | Final documentation correction after coordinator acceptance of R2. The register count is resolved at 696; the 575 figure came from an incomplete view of the same file (§1.0). Clarifies row positions. Closes the digest blocker. Refreshes the queue pin to `c7c117d` and the coordination state (§0.1). All other content unchanged. |
| R4 | Coordination pin refresh after PREP-T01-R2 promotion. Queue `bda4261`. Windows playtest `7347b49` (fast-forward from `1267383`). §0, §0.1, §8 and the verification record are updated. Historical evidence pins at `1267383` are kept where they describe inspection of that revision. No research content changed. |

## 0. Pins and inputs

| Ref | SHA | Notes |
| --- | --- | --- |
| `engineering/queue` | `bda426108eb0e75677701ebad6477396290d5167` | Refreshed in R4. R3 used `c7c117d11b4afd33970f57b7d78765a65581e37d`; R0–R2 used `2a2f4ca08679a50037a990438f8ae1ad9b2395f4`. The binding launch scope is unchanged. |
| `dev/pathfinder-knowledge` (R0 base) | `2c4c194d3412815eb69239152ff6a7d2e02d3678` | Recorded knowledge HOLD pin. No concurrent writer. |
| `dev/pathfinder-engine` | `04fe81eb3387aee2096dee512c3cbd08cf4e60d9` | Engine HOLD. |
| `dev/pathfinder-lab` | `af386abf4c536812f056741e3f13ff70d23ac606` | PF-L11. |
| `dev/pathfinder-native` | `0ff20ca7c3c9564443b979d239cbf0068fea251a` | PF-N01-C2. |
| `test/r02-windows-playtest` | `7347b494a59e6f25f03a8e11d7121269200b0264` | Current canonical as of R4: PREP-T01-R2 promotion, a 3-commit fast-forward from `1267383da2aa98f99ff0d2da653ce65b45fd8f24`. Not touched by this lane. **Research and code inspection in R0–R2 was performed at `1267383`; those evidence pins are kept unchanged below.** |
| `main` | `cd59a8cea0430b87313aed0caccd29e7d11a2116` | Not touched. |
| Burrow donor (private repository) | `eb962df3962eb56b258ee065e50c9ee1d457e479`, `f2c8f70a118a4c681c8c9ff598ea1ae8196c1415` | Main donor pins named in the register. |

All other pins above were re-fetched in R4 and are unchanged since R3.

### 0.1 Coordination state at `engineering/queue@bda4261`

| Item | State |
| --- | --- |
| Pathfinder Firemaking | **Only active** Pathfinder integration slice (PF-N01-B-INTEGRATION, `dev/pathfinder-native`). Default-disabled. |
| Dragon Slayer I | **Frozen** at `d929b8b240188fc76df0287921bd1cfe5dacbef7`. PF-L06 BLOCKED/INDETERMINATE. |
| PF-L11 | **Independently complete** at `af386abf4c536812f056741e3f13ff70d23ac606`: INV-1 accepted (DIRECT, SETTLED_EMPTY), C3-W mounted wiring verified. |
| C3-INV | **Owner implementation clearance pending.** INV-4 still withholds carried inventory. |
| PREP-T01-R2 | **ON_PLAYTEST.** PR #109 was promoted by an owner-authorized fast-forward of `test/r02-windows-playtest` to `7347b494a59e6f25f03a8e11d7121269200b0264`. The proof is off by default. **Native Windows acceptance pending.** |
| Signed-in Windows acceptance | **Pending**, for both PREP-T01-R2 and Pathfinder. Promotion, activation and signed-in acceptance remain separate owner gates. |
| PREP-T02 | **Blocked**, pending accepted native Pre-Pot qualification. |
| Pathfinder activation | Separate owner decision. The four activation gaps and policy windows remain open. |

The two private recovery inputs are kept outside Git and identified by digest:

- Recovery report (owner-supplied text form), SHA-256 `76d2ad61e83312b5816a250f3a6739eca7371274afefebb5b59761a55213d4c6`.
- `Pathfinder-Knowledge-Source-Register.csv`: 696 records, 14 columns. SHA-256 `092cef23f06dff9cfbda74bb62bcf200848841c0d75ea28f8051aad1522b2598`.

**Neither file is published.** The register contains local machine locations, conversation-export references and private archive names, including the restricted holdout package. The recovery report is marked as a private project review. This document reproduces neither, and reports only identifiers, counts and project-authored analysis.

## 1. Recovered research inventory

### 1.0 Record count: 696 (resolved in R3)

| Measure on the register (SHA-256 `092cef23f06dff9cfbda74bb62bcf200848841c0d75ea28f8051aad1522b2598`, 372,521 bytes) | Value |
| --- | --- |
| Physical lines | 697 CRLF-terminated lines: 1 header and 696 data lines. There is no trailing blank line. The upload metadata's "698 lines" is a display count, not a parse result. |
| Data records | **696**, each with 14 columns. Python `csv`, pandas C engine and pandas Python engine agree. No field contains an embedded newline. Every record is distinct, and (`name`, `location`) is unique. |
| Recovery report's own figure | 696. Consistent. |
| Distinct `name` values | 578 (several archive copies share a path). Distinct non-empty `sha256` values: 355. |

**Positions, not an index column.** The CSV has no index column. Ranges such as "0–695" or "0–574" in this report are **zero-based parser row positions** of data records after the header. Position *n* is physical line *n* + 2.

**Resolution.** The coordinator independently reopened and hashed the original register: identical SHA-256, 372,521 bytes, 697 physical lines, 696 data records, 14 columns. The earlier 575 count came from an **incomplete view of this same file**, not from a second register version. That matches the truncation derivation found in R2: a view ending after row position 574 (physical line 576, byte offset 314,068) shows exactly 575 records and omits positions 575–695 (121 records). The other R2 arithmetic match, which excluded the 98 saved-file and 23 branch-discovery rows, was a numerical coincidence. **The canonical count is 696.** The digest blocker raised in R2 is closed.

### 1.1 Register verification tiers (exclusive partition of all 696 rows)

A file's existence or matching hash establishes custody only. It does not establish that the game facts inside it are correct.

| Tier | Rows | Definition | Checked in this pass |
| --- | --- | --- | --- |
| **A. Git-backed, hash verified** | **325** | `sha256` recorded and the file is present at the cited Git commit. Burrow 267, Raccoon 58. | **Yes. 325/325 byte matches, 0 mismatches.** |
| B. Hash recorded, bytes outside Git | 113 | 3 local ZIP containers, 82 archive entries or ZIP screens held only locally, 14 hashes reported by prior receipts, 10 parsed conversation texts, 4 other hashed or container rows. | **No.** The bytes are not available to this session. The digests are the recorder's claim only. |
| C. Git blob ID only | 20 | Git object identity; no file SHA-256. | Existence only: 20/20 objects resolve. Content not compared. |
| D. No byte identity | 238 | **98 historical saved files (bytes not verified)**, **42 split transfer parts (reconstruction not verified)**, 29 saved text or workbook extracts, 23 discovered branches, 17 same-name companions, 15 commit or receipt pins, 10 matching exports, 2 open-provenance items, 2 other. | **No.** Nothing to hash against. |
| **Total** | **696** | | |

The 325/325 result applies to **tier A only**. It does not extend to the 98 saved files, the 42 split parts or any other tier B–D row, and it says nothing about the correctness of game facts in any tier.

Other checks:

| Check | Result |
| --- | --- |
| Distinct Git commits cited | 18 (7 Burrow, 11 Raccoon). All resolve. |
| Exact-duplicate groups | 6 groups covering 14 rows. A further 17 rows are name-based duplicate *candidates* only. |
| Open-provenance rows | 2: the December 6 voice Magic details, and the "Fresh Account to Song of the Elves" RuneLite plugin artifact. |
| Recovery-report count spot check | Burrow `diary-tasks.tsv` at `eb962df` has 12 region headers, 48 tier headers and 492 task rows, matching K06's *structural* count. The Burrow rebuild log reports 315 tests successful; this is a historical result on that build, not rerun here and not evidence of game facts. |

### 1.2 Recovered packages, reconciled to the existing lanes

K-IDs are those of the recovery report. Lane labels in R0 (K1–K7 and E1/L1/A1/A2/H1) are replaced by task IDs to avoid a collision with the K-IDs.

| ID | Package | Existing Raccoon counterpart | Confidence carried forward | Rights and custody |
| --- | --- | --- | --- | --- |
| K01 | Master research workbook (18 tabs, Iron Ledger → Burrow R01) | None | Discovery index. Each row's own grade governs reuse. | Compilation under release hold. Private. |
| K02 | Burrow progression donor (quest, goal, skill and resource catalogs, Ironman alternatives) | Legacy `burrow/pathfinder/*` on canonical (subset) | Code and test lineage by revision. UI strings and curated order are not facts. | Private repository, BSD-2 (aknaus). Embedded Wiki and guide material is unreviewed. |
| K03 | Burrow Skills Waves 1–4 (about 20 skills) | None in Raccoon | Pass status is per-head only and never transfers. | Private. Unreviewed. |
| K04 | Quest sequencing (35 quests, 10 journeys, Nov. 18 audit) | Engine catalog has 44 quests. Legacy `GuideQuestOrder` has 215. | Candidate gate edges, unverified against the game. Item lists and stages are often partial. | Contains editorial order (BRUHsailer, Oziris/ironman.guide). Restricted as ordering evidence. |
| K05 | Bowfa R2 model and ENGINE-003/PF-01 references | Engine goal `item:bowfa` | Route specification. Not a live recipe validation. | Under the PF-K04 hold. |
| K06 | PATHFINDER-DIARIES-48 (492 tasks) and rebuild | None | Structural checks reported on the historical build (not rerun). Task requirements are unverified. Per-task native observation is low confidence (G03). | Wiki-derived identifiers. Rights review needed. |
| K07 | PF-KNOWLEDGE-001 v0.1.0 | PF-K01 intake (public subset), PF-K02 review, PF-K03 facts | Producer-validated structure and source pins. Source-backed per field only for the PF-K03 slice, and that slice is code-derived, not observed in game. | Catalog **HOLD**. |
| K08 | Theoatrix-expanded gear (498 rows), Build 19, Final 06 | Outfitter (R02) | **Zero populated exact IDs** per the prior audit. Candidate list only. | Third-party guide, owner-supplied. Restricted. |
| K09 | Wiki R08 and R06 boss transcripts, P0/R08 matrix | Outfitter and Chronicle fixtures | Per-field proof varies. Unknown cells are explicit. | Wiki text transcripts. Restricted. |
| K10 | Burrow intelligence packs (activities, quarantined gear, CA references, combat tasks, pets, encounters) | Chronicle, Outfitter, Friends, Current Activity | Identity donors. Staged counts are not coverage. | Private. Mixed. |
| K11 | XP Stash / Stored Supplies (801 recipes) | #98 XP Stash (HOLD `c714ab8`) | Arithmetic parity tests. Recipe rows are gated. | Private catalogue gate. |
| K12 | PF-PREP-001, SPEC, engine and lab handbacks | `dev/pf-prep-001`, engine branch, SPEC v0.4 | Design and regression lineage. | Holdout stays with its custodian. |
| K13 | Raccoon DS1 prototype, PF-K03/K05 | DS1 branch, PF-K05 facts | Frozen comparator. | Existing holds. |
| K14 | PF-N01 and PF-L11 | Native and lab lanes | Independently qualified at the PF-L11 boundary (INV-1, C3-W) only. Activation, the four gaps and signed-in acceptance are unqualified. | Public. |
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

K08 to K10 gear and encounter data must flow through Outfitter and Central Intelligence, never into a Pathfinder-owned copy.

### 2.1 Shared-resource architecture (resolves D5 as a proposal for decision)

**Finding from source reading (canonical `1267383`, not executed).** Observed holdings are already centralized. What is duplicated is the *allocation semantics*, and the two implementations disagree:

| Consumer | Reads holdings from | Allocation behavior at the pin |
| --- | --- | --- |
| Pathfinder (`numeric/1`, `numeric/2`, engine `04fe81e`) | Shared account snapshot, through the native evidence adapter | Two tiers. **Confirmed** counts only current evidence. **Conditional** counts at most the qualified historical bank and never adds it to current stock. This was independently qualified at PF-L09 and PF-L11. |
| XP Stash (`panel/xpstash/XpEngine.java`) | The same shared snapshot (`FixtureSnapshot`), per enabled source: bank, seed vault, inventory, looting bag | One balance. It **sums** every enabled source, accepting `CURRENT`, `HISTORICAL`, and a retained earlier capture for an incomplete bank. It labels the bank "saved" but still adds it. It has no confirmed-versus-conditional split. By reading, a withdrawal of 30 from a historical bank of 100 can be counted as 130, which is the exact PF-K08 vector that `numeric/2` refuses. **Not executed. Not a tested defect claim.** |
| Sourcing journeys (K16, Burrow) | Worked examples only | Independent arithmetic rechecks in documents. No Raccoon code. |

**Proposed canonical structure.** Three layers, one owner each. There is no new store, no new planner and no new engine.

| Layer | Canonical artifact | Owner (existing) | Rule |
| --- | --- | --- | --- |
| L1. Holdings evidence | The existing scope-fenced **shared account snapshot** (`LiveSnapshots`, `AccountStore`, `AccountIntelligence`, container states `CURRENT`, `HISTORICAL`, `INCOMPLETE`, unavailable) | Existing producer owners: host and Central Intelligence, per the queue's serialized ownership | The only source of "what the account holds". Consumers never persist or re-derive holdings. Already true for both consumers. |
| L2. Allocation contract | A single **resource-allocation contract**. It specifies item and form identity; **confirmed versus conditional** tiers; one debit per unit across all simultaneously planned goals; no double counting of withdrawals or intermediates; and unknown coverage kept as a lower bound, never a shortage. Its reference semantics are the already-qualified `numeric/2` stock rules (PF-K09 option B). | **Contract:** coordinator-approved, specified by the knowledge lane and reviewed by the engine lane. **Reference implementation:** the engine lane's qualified numeric stock code. **Independent qualification:** Feral lab. | Exactly one implementation of these rules may exist in the product. Any consumer that needs allocation calls it, or is changed to match it bit for bit under its existing tests. |
| L3. Domain calculators | Pathfinder planning; XP Stash recipe and XP projection; any future sourcing view | Their existing lanes | Each owns its own demand model (which recipes, which goals) and its UI. None owns allocation arithmetic. |

**How each consumer adopts it, with no duplicated accounting:**

- **Pathfinder:** already conforms. No change.
- **XP Stash:** the existing AFK-088 step 3 ("one shared XpEngine allocation correction", #98 HOLD) is redirected. Instead of correcting XpEngine's balance logic locally, it adopts the L2 contract. Its 600 seeded parity scenarios and 15 engine tests are retained as regressions. Any intended divergence, such as a deliberate "show saved bank as available" mode, must be an explicit, labeled conditional-tier display, not a summed balance. This stays under #98's existing HOLD and catalogue gate. It is dispatched by the coordinator, not by this report.
- **Sourcing journeys (K16):** become **lab test vectors** for L2 (shared stock across goals, known versus unknown yields, optional gates). No Raccoon code is imported.

**Decisions this needs before any second skill is designed:**

1. The coordinator confirms L2's ownership split.
2. The XP Stash owner accepts the divergence finding, or rebuts it with an executed test.
3. The owner decides whether XP Stash's summed "saved" display is product intent.

Until then, D5 stays **OPEN**.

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

## 5. Source-specific rights classification

**A repository license covers only what the licensor owns.** Burrow's BSD-2 notice (copyright aknaus) can license Burrow's own code, schema, selection logic and project-authored prose. It **cannot** relicense third-party material embedded in Burrow files: Wiki text and tables, guide ordering, or third-party guide content. The same holds for Raccoon's BSD-2. Terms for the Wiki are as recorded in PF-K02: CC BY-NC-SA 3.0 by default for post-fork revisions, with compilation and database-right caveats. This report makes no legal determination; classes describe custody and required review.

| Class | Meaning |
| --- | --- |
| **P** · Project-authored | Written by the project; covered by the owning repo's BSD-2. Publishable in Raccoon if the owner holds those rights. |
| **U** · Upstream open source | RuneLite or Quest Helper code, BSD-2. Facts usable with attribution and notices (PF-K03, PF-K05 practice). |
| **W** · Wiki-derived | OSRS Wiki text, tables, identifiers or compiled selections. CC BY-NC-SA 3.0 obligations, plus compilation and database caveats. Individual facts need independent field-level origin before release. |
| **G** · Third-party guide or editorial | Theoatrix, BRUHsailer, Oziris and ironman.guide, Optimal Quest Guide, QuestCape, and similar. No license on record. Reference and comparison only. |
| **X** · Private or personal | Conversation exports, local paths, owner screenshots and account data, holdout. Never publish. |
| **M** · Mixed or undetermined | Combines classes without field-level separation. Treated as the most restrictive constituent until separated. |

| Source | Class | Basis | Reuse disposition |
| --- | --- | --- | --- |
| Source register and recovery report | **X** | Local paths, conversation references, holdout name | Private. Cited by SHA-256 only. |
| PF-K03, PF-K05 facts | **U + P** | Code-derived from pinned upstream | Public. Attribution retained. Unchanged. |
| PF-K01, K02, K04, K06–K09 documents and tooling | **P** | Project-authored | Public. Unchanged. |
| K01 workbook | **M** (P, W, G) | Rows mix checked mechanics, guide recommendations and placeholders | Hold. Per-row class from its grade before any reuse. |
| K02 Burrow progression code and catalogs | **M** (P code; W and G data) | BSD-2 covers the code; embedded quest, skill and resource values and route advice derive from Wiki and guides | Code patterns may be reused as **P** once the owner confirms Burrow relicensing into Raccoon. Data values stay **W** or **G**. |
| K03 Skills Waves 1–4 | **M** (P structure; W method data) | As K02 | As K02. Method facts need independent origin. |
| K04 quest sequencing | **M** (W gates; **G** order) | Gates from Wiki records; order from BRUHsailer, Oziris and ironman.guide | Gate candidates **W**. Ordering **G**, comparison evidence only. |
| Legacy `GuideQuestOrder` and `GuideData` (on Raccoon canonical) | **G + W** | ironman.guide v4 order and annotations; Wiki guide summaries | Already shipping as legacy reference. **Not** cleared for Pathfinder data reuse. Flag for owner review. |
| K05 Bowfa model, engine catalog | **M** | PF-K04: compiled Wiki and Burrow lineage | Existing PF-K04 hold. |
| K06 diaries (492 tasks) | **W + P** | The TSV header cites Wiki task identifiers; structure and tests are P | Tests and graph code **P** (after relicensing confirmation). Task text and requirements **W**. |
| K07 PF-KNOWLEDGE-001 | **M** (P schema; W facts) | PF-K02: 192 sources `PENDING_RESEARCH_B` | Existing HOLD. Per-skill review, then an independent subset. |
| K08 Theoatrix-expanded gear | **G + X** | Third-party guide supplied by the owner; owner screenshots | Never publish. Candidate list only. Crosswalk to Outfitter IDs (G01). |
| K09 R08 and R06 transcripts | **W** (text) **+ X** (conversation transcripts) | Wiki text captured in conversations | Never publish. Source map only. |
| K10 intelligence packs | **M** | Identity data mixed with Wiki and CA references | Use via consumer interfaces; per-field origin. |
| K11 XpData (801 rows) | **M** | Burrow Banked Experience lineage (bundles a BSD-2 notice) plus recipe data | Existing #98 catalogue gate. |
| K12 PF-PREP, SPEC, engine and lab | **P**; holdout **X** | Project-authored; holdout under custodian | SPEC and design public. Holdout never disclosed. |
| K13 DS1 prototype | **M** | PF-K04 | Frozen. |
| K14 native and lab evidence | **P** | Project-authored | Public. |
| K15 conversation archives and QA waves | **X** (conversations); **P** (QA reports, after review) | Private chats | Conversations never published. QA failing cases may be restated as project-authored test vectors. |
| K16 sourcing and popular goals | **M** (P arithmetic; W facts) | Worked examples on Wiki-sourced values | Arithmetic patterns become **P** lab vectors; values stay **W**. |
| Fresh Account to SotE plugin | **Undetermined** | Source, revision and license unknown | Hold until recovered. |
| December 6 voice details | **X** | Private conversation | Hold. Restate only as project-authored requirements after review. |

### 5.1 Preserved gap register (nothing promoted)

The following are **not** verified game facts and must not be cited as such: estimates, historical test results, simulations, structural counts, and the informal engine run in this pass.

| Kind | Gap | Status |
| --- | --- | --- |
| Provenance | December 6 voice Magic details; Fresh Account to SotE plugin | OPEN |
| Provenance | 98 saved files and 42 split transfer parts with no byte verification; 113 tier B hashes not rechecked | OPEN |
| Provenance | Register count 696 versus 575 (§1.0) | **CLOSED in R3.** Same file; 575 was an incomplete view. Canonical count 696. |
| Game fact | C-1 to C-6 conflicts | OPEN; all values preserved |
| Game fact | G01 gear IDs; G02 K07 mechanics depth; G03 diary task observation; G04 route manifests | OPEN (recovery report) |
| Game fact | Every K01–K16 value outside PF-K03 and PF-K05; Burrow rate and timing estimates | Unverified candidates |
| Game fact | PF-K03 and PF-K05 | Code-derived from upstream, **not observed in game** |
| Historical results | Burrow rebuild 306/315 checks; 2,000 simulated accounts; XP Stash 15/15 and 600 parity; Waves pass status; K16 arithmetic rechecks | Historical, per-head, **not rerun**, not fact evidence |
| Qualification | Firemaking activation gaps 1–4; C3-INV; policy windows; signed-in Windows acceptance | OPEN, existing owners |
| Qualification | DS1 PF-L06 | BLOCKED/INDETERMINATE; frozen |
| Qualification | Engine 312-check run in this pass | Informal: JDK 21 `--release 11`, not the pinned gate |
| Qualification | XP Stash allocation divergence (§2.1) | Source reading only; unexecuted |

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
| D5 | Shared-resource architecture (§2.1): L1 holdings = shared snapshot; L2 single allocation contract with `numeric/2` reference semantics; XP Stash adoption under #98 | Coordinator decision; L2 spec knowledge and engine; qualification lab; XP Stash owner | Priority 3 onward; XP Stash allocation correction |
| D6 | Quest and diary completion evidence through existing intelligence | Native and intelligence owners | Priorities 1, 3 and 9 |
| D7 | Stochastic-outcome contract | Engine design | Priority 6, Wintertodt, Gauntlet |
| D8 | Rights review per source family (§5) | Knowledge, owner | Any data reuse |
| D9 | Recover the 2 open-provenance items and verify the 42 split transfer parts | Owner and knowledge | Magic (priority 5); custody closure |

## 8. Recommended next assignments

1. **Next engineering dispatch (critical path):** D1 within existing native ownership, after the owner clears C3-INV. PREP-T01-R2 is now ON_PLAYTEST at `7347b49`, with native Windows acceptance pending under its existing owner. Sequencing between that acceptance and D1 is the coordinator's decision. No knowledge-lane dependency. R4 creates no new assignment.
2. **Next knowledge dispatch, after coordinator review:** PF-K11-PREP, a source-only mapping of quest, unlock and diary-completion evidence through Central Intelligence. It uses K04, K06 and K13 as donors and K06's Desert Hard regressions as test lineage, in the shape of PF-K08. No data import.
3. **Owner:** D9. Recover the December 6 voice details and the Fresh Account to SotE plugin citation. Decide Burrow relicensing intent (D8).
4. **Coordinator:** the D5 decision in §2.1 before any second skill is designed, and routing the XP Stash divergence finding to the #98 owner for executed confirmation or rebuttal.
5. ~~**Coordinator:** provide the digest of the 575-row register view (§1.0).~~ Closed in R3.

## Verification performed

- Pinned all branch heads in §0. Knowledge head equals the HOLD pin.
- `sha256sum -c RECOVERED-SHA256SUMS.txt`: 5/5 OK.
- PF-K03 facts versus the engine methods file at `04fe81e`: 4/4 identical.
- Engine `bash build.sh test` at `04fe81e` under **OpenJDK 21.0.13.1 with `--release 11`**, not the pinned Temurin 11 gate. 312 checks passed across 14 suites, 0 failed, 1 unavailable. Informational only.
- Register checks (R1, tier A only):
  - 325/325 file SHA-256 values match the Git bytes at the cited commits.
  - 20/20 blob IDs resolve, and all 18 cited commits resolve.
  - Diary counts were recomputed from Burrow `eb962df`.
- Register checks (R2):
  - Re-parsed the same file (digest unchanged, `092cef23…2598`) with three parsers: 696 records each.
  - Recomputed the exclusive tier partition A 325, B 113, C 20, D 238, totaling 696.
  - Found both exact 575 derivations (§1.0).
- R3:
  - Re-fetched every pin. Confirmed queue `c7c117d` and PR #109 candidate `7347b49` resolve.
  - Confirmed the queue text records the §0.1 states.
  - Confirmed the knowledge, engine, lab, native, canonical and `main` heads are unchanged.
  - The coordinator's independent register hash matches this report's input exactly.
- R4:
  - Re-fetched every head. Queue `bda4261`, playtest `7347b49`, `main` `cd59a8c` unchanged, knowledge `2c4c194`, engine `04fe81e`, lab `af386ab`, native `0ff20ca`.
  - `refs/pull/109/head`, `recovery/solis/prep-t01-saved-prepot` and `test/r02-windows-playtest` all equal `7347b49`.
  - `1267383` is an ancestor of `7347b49`, 3 commits behind it.
  - The PR's `merged` flag could not be read: the GitHub REST API is unavailable to this read-only session. The promotion is confirmed from the refs and from the queue's promotion receipt.
  - Queue text at `bda4261` confirms each §0.1 state.
  - The 9 paths changed `1267383..7347b49` are host bank-native, plugin, typecheck stubs and host tests. None is under XP Stash, `LiveSnapshots`, `AccountStore`, `AccountIntelligence` or Pathfinder. The §2.1 source reading at `1267383` therefore describes unchanged code at `7347b49`. The finding itself is unchanged and still unexecuted.
- Shared-resource finding (R2): read `XpEngine.source` and its balance merge at canonical `1267383`, and compared them to `numeric/2` tier rules. Source reading only; not executed.
- Not performed:
  - Bytes for tiers B–D, including the **98 saved files** and **42 split transfer parts**.
  - Any game-fact verification, validator runs on held data, lab, native, live-client or hosted CI.
  - Any XP Stash test.
