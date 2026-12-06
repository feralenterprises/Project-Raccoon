# PF-K10-RECON · Pathfinder knowledge reconciliation (v0.1.0)

**Status: documentation and reconciliation only. HOLD for coordinator review.** This is an owner-authorized exception to the knowledge HOLD, limited to this report. No catalog, schema, engine, lab, native, playtest or `main` change accompanies it. Pathfinder stays default-disabled.

## 0. Pins and the input blocker

| Ref | SHA | Notes |
| --- | --- | --- |
| `engineering/queue` | `2a2f4ca08679a50037a990438f8ae1ad9b2395f4` | 2026-12-06 09:51 PT. The binding launch scope makes Firemaking the only active Pathfinder slice and freezes DS1. |
| `dev/pathfinder-knowledge` (base) | `2c4c194d3412815eb69239152ff6a7d2e02d3678` | Same as the recorded knowledge HOLD pin, so no concurrent writer. |
| `dev/pathfinder-engine` | `04fe81eb3387aee2096dee512c3cbd08cf4e60d9` | Engine HOLD pin. |
| `dev/pathfinder-lab` | `af386abf4c536812f056741e3f13ff70d23ac606` | PF-L11 receipt. |
| `dev/pathfinder-native` | `0ff20ca7c3c9564443b979d239cbf0068fea251a` | PF-N01-C2 Firemaking collector and bank custody. |
| `test/r02-windows-playtest` | `1267383da2aa98f99ff0d2da653ce65b45fd8f24` | Canonical. Not touched. |
| `main` | `cd59a8cea0430b87313aed0caccd29e7d11a2116` | Not touched. |

**Blocker R-1 (primary inputs missing).** The brief names `Pathfinder-Knowledge-Recovery.md` and `Pathfinder-Knowledge-Source-Register.csv` as required reading 1 and 2. Neither exists on any of the 149 remote branches, and neither was supplied with the dispatch. This report therefore reconciles **all Pathfinder knowledge that is reachable in the repository**. The "recovered research" columns below describe that material. Re-run §1 and §2 when those two files are supplied. Nothing in them has been assumed, inferred or discarded.

## 1. Research inventory

A file's existence or matching hash establishes custody only. It does not establish that the game facts inside it are correct. Each confidence label below comes from the evidence recorded for that item.

| # | Item and location | Content | Confidence | Rights disposition |
| --- | --- | --- | --- | --- |
| K1 | PF-KNOWLEDGE-001 v0.1.0 intake. Five public files under `knowledge/v0.1.0/`. Catalog held privately (ZIP `26a0ab43…`). | 251 actions: 74 Firemaking, 115 Herblore, 49 Construction, 13 Thieving. 284 resources, 192 Wiki source pins. Validator and 11 PF-01 compatibility probes. | Validator re-run at intake: 251/284/192. Probes ran only against the PF-01 binary. No live game check. | Catalog **HOLD**. Every source carries `PENDING_RESEARCH_B` (PF-K02). Tooling and evidence are public under BSD-2. |
| K2 | PF-K03 `firemaking-owned-stock/v0.1.0/facts.json` | Four records (normal, oak, willow and maple logs, tinderbox): level, XP in tenths, one log consumed, reusable tool. | Source-backed from RuneLite and Quest Helper code with 28 field-origin checks. The single-log debit and reusable tool are code-backed inferences, not observations. | Public. Attribution to RuneLite and Quest Helper retained by reference. |
| K3 | PF-K05 `dragon-slayer-i/facts/v0.1.0` | Quest-point gate and awards, price, per-patch materials, reusable hammer. | Source-backed, code-derived. | Public. **Frozen** under launch scope. |
| K4 | PF-K04 `dragon-slayer-i/RIGHTS-REVIEW.md` | Field dispositions for the engine DS1 catalog and its donor lineage (Wiki and Burrow). | Review only. | Engine catalog **flagged for owner review**. Not cleared. |
| K5 | PF-K06 `numeric-evidence/v0.1.0` | RuneLite observation evidence: integer XP, real level, XP cap, containers, bank capture, scene. | Source-pinned API evidence. No live client. | Public. |
| K6 | PF-K07 `progression-compatibility/v0.1.0` | Six generic data-shape seams beyond single-input Firemaking. | Documentation. | Public. |
| K7 | PF-K08 and PF-K09 `native-readiness/v0.1.0` | Firemaking account-evidence mapping and historical bank provenance (option B adopted as `numeric/2`). | Source-traced design, then implemented and qualified downstream. | Public. |
| E1 | Engine `data/catalog.json` (`pathfinder.engine.catalog/1`, `feral-pf-engine-002.1`) | 112 actions: 49 QUEST, 47 EXACT, 12 TRAIN, 3 ATTEMPT, 1 EARN. Goals: DS1 and Bowfa. 44 quest IDs, 90 external resources, 3 Ironman-variant actions. | Qualified only for DS1 starts. PF-L06 is BLOCKED/INDETERMINATE. The 12 TRAIN rows are coarse, one per skill, with no numeric content. | **Restricted** pending the PF-K04 owner decision. |
| E2 | Engine `data/numeric/firemaking-owned-stock.json` | The same four tuples as K2. | Matched against K2 in this pass (§3). | Project-authored. Shipped in the numeric artifact with NOTICE. |
| L1 | Legacy Burrow `gg/feral/burrow/pathfinder/*`, on canonical and `main` (16 files) | `GuideData`: a rule registry sourced from ironman.guide v4, Wiki Ironman and AFK guides at pinned revisions, and Outfitter FINAL-06. Includes 17 encounters, AFK and money tables, and diary-gated rules. `GuideQuestOrder`: 215 quests in ironman.guide order with that page's level annotations; QP notes marked UNVERIFIED. `ProductionRecipes`: C02 first-action recipes in XP tenths. | Self-described as compact summaries. Quest prerequisites come from page annotations, not full recursive requirements. Diary completion is marked not observable. | **Restricted or unreviewed for Pathfinder reuse.** It already ships in the plugin, but ironman.guide ordering and annotations are a third-party compilation and have no rights review. Legacy reference only, per launch scope. |
| A1 | `afk/unverified` · `masters/pathfinder/v1` (AFK-091) | Future-research master. Discovery scenarios (15 MUST definitions), knowledge-version maintenance fixtures, newcomer explanation evidence. | `PACKAGE_CANDIDATE_UNVERIFIED`. Never executed against an engine. | Project-authored. Not reviewed. |
| A2 | `afk/unverified` · `masters/banked-xp/v1` (AFK-088, XP Stash) | Shared material-ledger allocation design. An 801-row `XpData` catalogue is hard-coded. | Unverified. Catalogue gate open (#98 HOLD). | Private catalogue gate. |
| H1 | `research/pathfinder-ds1-001`, `research/pathfinder-engine-spec-001` | DS1 donor catalog and contract. SPEC v0.4, scenario schemas, 20 scenarios. | Historical. | DS1 donor lineage is covered by K4. |

**Conflicts kept open, not resolved here:**

- **C-1.** AFK-091 records Construction crude-chair XP as `57 vs 58 HOLD_CONFLICT`. The held K1 Construction catalog is the likely source. The conflict stays open until a cleared Construction review.
- **C-2.** Legacy `GuideQuestOrder` skill levels are page annotations, not a full requirement graph. The engine catalog carries 44 quests independently. The two are not reconciled, and neither is authoritative for Ironman ordering.
- **C-3.** The XP-tenths versus integer-XP question raised in AFK-091 is resolved for Firemaking only, by PF-K06 and `numeric/1`. Client XP is an integer and nominal awards are kept in tenths. That resolution does not yet cover fractional-XP skills.

### Domain coverage by source

| Domain | K1 held | K2–K7 public | E1 engine | L1 legacy | A1/A2 |
| --- | --- | --- | --- | --- | --- |
| Firemaking | 74 actions | 4 cleared records and evidence | `TRAIN` absent; numeric file present | Rules mention it | AFK-054 burn rows |
| Herblore | 115 | — | `train:herblore` only | 1 rule | XpData rows (gated) |
| Construction | 49 | Shapes only (K6) | `train:construction`, DS1 planks and nails | Recipes | C-1 conflict |
| Thieving | 13 | Shapes only | `train:thieving` | Rules | — |
| Agility | — | — | `train:agility` | Rules | — |
| Combat and equipment | — | — | DS1 arena readiness | 17 Outfitter encounters, ammunition rules | — |
| Quests and unlocks | Requirement fields | K3 (DS1), shapes | 49 QUEST actions | 215-entry order | Discovery scenarios |
| Achievement diaries | Requirement kind recognized | — | — | 7 diary-gated rules | — |
| Resource acquisition | 284 resources | — | DS1 acquisition alternatives, EARN | Money tables | — |
| Ironman | Account-mode requirement kind | Mode evidence (K7) | 3 Ironman variants | Ironman ordering | — |

## 2. Knowledge-to-engine compatibility matrix

Existing contracts: `pathfinder.interface/1` (catalog quest and route planner, DS1 frozen at `d929b8b`), `pathfinder.numeric/1` (owned-stock Firemaking), `numeric/2` (timed historical bank), the native evidence adapter (C1–C3), and `pathfinder.knowledge-intake/1` (research envelope, not runtime). `numeric/1` and `/2` are bound to the four-log methods file. They are **not** a general skill contract.

| Domain | 1. Supported now | 2. Research provides | 3. Missing | 4. Fits existing contracts | 5. Needs engineering | 6. Unverified or restricted |
| --- | --- | --- | --- | --- | --- | --- |
| Firemaking (4 logs, tinderbox) | `numeric/1` and `/2` planning, qualified adapter, default-disabled | K2, K5, K7 | Activation gaps 1–4, policy windows, signed-in acceptance (§3) | Yes, fully | Gap closures in the native lane only | Tool proof is not yet in the native admission path |
| Firemaking (other methods, Wintertodt) | — | K1 (held), L1 | Cleared facts, variable-outcome model | No | Stochastic and minigame contract | K1 HOLD. **Out of first scope.** |
| Herblore | — | K1 (held, 115) | Cleared facts, multi-input joint budget, quest-gate evidence | Partially: the K6 multi-input shape exists in the validator only | Generalized methods file or new numeric version | K1 HOLD |
| Construction | DS1 plank and nail debits in E1 | K1 (held, 49), L1 recipes | POH and room mutable state, multi-input, C-1 | No | Mutable-state model | K1 HOLD, C-1 |
| Thieving | — | K1 (held, 13) | Variable loot, stun and damage, diary-dependent rates | No | Stochastic outcomes; projections must never credit expected loot as observed | K1 HOLD |
| Agility | Coarse `train:agility` | L1 only | Any cleared facts | No | Course or lap model | L1 unreviewed |
| Combat and equipment | DS1 arena readiness | L1 Outfitter metadata | Combat-stat goals, gear progression | Consume the existing Outfitter and Best in Bank systems; do not rebuild | Read-only bridge to Outfitter | L1 unreviewed |
| Quests and unlocks | `interface/1` plans 44 quests (DS1 frozen) | K3, E1, L1 order | Native quest-completion evidence (PF-N01: readiness and completion only), cleared requirement graph | `interface/1` exists but its qualification is frozen | Quest evidence via the existing intelligence path | E1 restricted (K4), L1 unreviewed |
| Achievement diaries | — | L1 marks completion as not observable | Observability evidence, cleared requirements | No | Evidence research first | Unknown |
| Resource acquisition | DS1 acquisition alternatives | E1, K1 resources | Cleared resource and source graph | `interface/1` for DS1 only | Shared stock ledger across routes (K6 seam) | E1 and K1 restricted |
| Ironman | Account-mode gate in adapter, 3 variants in E1 | K7 mode evidence, L1 ordering | Mode as a constraint applied across every domain | Mode evidence exists (C1 observer) | Gap 2 (stale mode row) | L1 ironman.guide material is restricted |

**Rule for all future domains:** extend the existing engine, account intelligence and native evidence path. Do not add a second planner, a second ledger, or a parallel catalog to XP Stash's 801-row `XpData`. The material-ledger allocation designed in A2 and the engine's joint-budget seam (K6) should converge on one ledger. That requires an explicit ownership decision before either is built.

### Dependencies

```
account mode (C1) ─┬─> every domain
skill XP and level ┤
inventory (INV-1) ─┤
timed bank (numeric/2)
quest completion evidence ──> Herblore gate, Construction/Thieving/Agility unlocks, diaries
diary evidence ──> Thieving rates, L1 diary-gated rules
multi-input joint ledger ──> Herblore, Construction (and DS1 planks/nails already)
stochastic outcome contract ──> Thieving, Wintertodt, Gauntlet (E1 ATTEMPT)
mutable state ──> Construction rooms, farming cycles
rights clearance per held catalog ──> any data from K1, E1 or L1
```

## 3. Firemaking integration gap analysis

The existing four-log owned-stock planner already preserves every property the brief lists. Nothing new is required at the knowledge or engine level.

| Required property | Status | Evidence |
| --- | --- | --- |
| Owned resource accounting | Preserved | PFE03-N05 to N07: grouped quantities and per-type shortage alternatives |
| Skill XP and base level | Preserved | Client integer XP and real level (K5). PFE03-N01 to N03b: thresholds, cap, above-cap is CONFLICT |
| Level-gated actions | Preserved | PFE03-N05 and N06: maple is unusable when other stock cannot reach 45 |
| Mixed log inventories | Preserved | PFE03-N05 (61 normal, then oak); `numeric/2` mixed-form overlap example |
| Resource conservation | Preserved | K7 vectors: 30 current plus 100 historical is never counted as 130; ambiguous noted groups excluded |
| Banked versus accessible | Preserved | `numeric/2` confirmed and conditional tiers; bank contributes zero to confirmed stock |
| Unknown and stale evidence | Preserved in contract; **open in native** | Adapter omits unqualified evidence. Activation gaps 2 and 3 remain (below). |
| Deterministic and honest status | Preserved | PFE05-K05 deterministic output; PFE03-N04 says a forecast never reports COMPLETE |

**Cross-lane fact check (this pass).** All four item, level and XP-tenths tuples in K2 are identical to the engine methods file `data/numeric/firemaking-owned-stock.json` at `04fe81e`. They also match the coordinator-accepted values: normal 1/400, oak 15/600, willow 30/900, maple 45/1350.

**Smallest remaining requirements.** All are already owned and recorded in the queue. None is reassigned here.

1. Owner implementation clearance for C3-INV, the one-hunk inventory admission. INV-4 still withholds carried inventory.
2. Close the four activation gaps: same-generation recovery after a hop, stale account-mode row, historical-bank deadline at request and reply, and the producer clock watermark.
3. Independent lab qualification of those closures. No engine-author self-qualification.
4. Owner policy values. PF-L11 provisionally recommends 6 s current-source validity and 120 s historical-bank age.
5. Signed-in Windows acceptance, then a separate activation decision.

Not required, and out of scope: further Firemaking methods, Wintertodt, a planner rewrite, or new knowledge records.

## 4. Remaining native evidence requirements

| Evidence | State | Needed by |
| --- | --- | --- |
| Skill XP and real level | Qualified path exists | All skills |
| Current inventory | INV-1 accepted (DIRECT, SETTLED_EMPTY); C3-INV pending | Firemaking, then all |
| Timed historical bank | `numeric/2`; deadline gap 3 open | Firemaking, then all |
| Account mode | C1 observer; stale-row gap 2 open | All, and Ironman especially |
| World classification | `membersWorld` is nullable and incomplete (K7) | Member-only content |
| Reusable tool possession | Not proven in admission (K7: missing tool proof limits the result) | Firemaking tinderbox, and every tool-gated method |
| Quest completion | PF-N01 scope defined: readiness and completion only, no stages | Quests and every unlock |
| Diary completion | **No evidence in repo.** L1 treats it as not observable | Diaries, Thieving, L1 rules |
| Equipment worn | Exists for Outfitter; no Pathfinder mapping | Combat and equipment |
| POH and room state | No evidence | Construction |

## 5. Provenance and rights exceptions

| Material | Exception | Required action before any use |
| --- | --- | --- |
| K1 held catalog (all four skill files, resources, sources) | Mixed provenance; 192 Wiki sources pending review | Per-skill review like PF-K02, then a fresh independently sourced subset like PF-K03. Do not strip notes from the held files. |
| E1 engine catalog | Owner review flag (K4); compiled Wiki and Burrow lineage | Owner decision. Do not redistribute further. |
| L1 legacy Burrow rules | ironman.guide v4 order and annotations, Wiki guide summaries; no rights review for Pathfinder reuse | Rights review before Pathfinder consumes any of it. Treat as reference, not data. |
| A2 XpData (801 rows) | Private catalogue gate (#98) | Keep under the existing gate. |
| Recovered research (R-1) | **Unknown.** Not available for review. | Classify on arrival. |

Nothing restricted is reproduced in this report. It contains counts, paths, digests already public in the repo, and project-authored analysis.

## 6. Prioritized progression roadmap

Firemaking is the only executable slice. Everything below is preparation, dependency-ordered, and should not start implementation until Firemaking activation is decided.

| Priority | Domain | Why here | Gate before work |
| --- | --- | --- | --- |
| 0 | **Firemaking** (active) | Proven planner, qualified adapter | §3 items 1–5 |
| 1 | Quest and unlock completion **evidence** | It gates nearly every other domain. Reuses the existing intelligence path and PF-N01 readiness and completion scope. | Firemaking activation decision; evidence mapping like PF-K08 |
| 2 | Herblore | Deterministic conversions. First real multi-input joint-budget case. Largest held dataset. | Priority 1; K1 Herblore rights review; one-ledger ownership decision |
| 3 | Construction | Multi-input plus mutable POH state. DS1 already exercises planks and nails. | Priority 2's joint ledger; C-1 resolved; POH evidence |
| 4 | Thieving | Requires the stochastic-outcome contract | Stochastic contract design; diary evidence |
| 5 | Combat and equipment | Bridge to existing Outfitter and Best in Bank; no new gear system | Ownership agreement with the Outfitter lane |
| 6 | Agility | No cleared or held facts anywhere | Fresh source-backed research |
| 7 | Achievement diaries | Observability unproven | Evidence research first |
| — | Resource acquisition and Ironman | Cross-cutting constraints, not standalone domains | Applied within each domain via the shared ledger and the mode gate |

DS1 and Bowfa stay frozen at `d929b8b` under existing restrictions.

## 7. Exact engineering dependencies

| ID | Dependency | Owner (existing) | Blocks |
| --- | --- | --- | --- |
| D1 | C3-INV clearance and activation gaps 1–4 | Owner; Solis native | Firemaking activation |
| D2 | Independent qualification of D1 | Feral lab | Firemaking activation |
| D3 | Policy windows and signed-in acceptance | Owner | Firemaking activation |
| D4 | Generalized methods data beyond the four-log file (new numeric version, not a new schema family) | Claude engine; design only, later | Priorities 2–4 |
| D5 | One shared material ledger: engine joint budget and XP Stash allocation | Coordinator decision | Priority 2 onward; avoids duplicate systems |
| D6 | Quest-completion evidence through existing intelligence | Native and intelligence owners | Priority 1 onward |
| D7 | Stochastic-outcome contract | Engine design | Thieving, Wintertodt, E1 ATTEMPT rows |
| D8 | Per-catalog rights reviews (K1 by skill, E1, L1) | Knowledge, owner | Any data reuse |
| D9 | Missing recovery inputs (R-1) | Owner | Completing this report's §1 |

## 8. Recommended next assignments

1. **Owner:** supply the two recovery files or confirm they don't exist. Then a single re-run of §1 and §2 on this branch (PF-K10-R1, documentation only).
2. **Next engineering dispatch (critical path):** D1, within existing native ownership, once PREP-T01-R2 frees the lane. This is the only work that moves Firemaking toward activation. The knowledge lane adds nothing to it.
3. **Knowledge, after coordinator review and only if Firemaking activation is decided:** PF-K11-PREP, a quest and unlock completion evidence mapping (source-only, like PF-K08). After that, PF-K12-PREP, a Herblore rights and provenance review of the held K1 file (like PF-K02).
4. **Coordinator decision (no implementation):** D5 ownership of the shared ledger, before any second skill is designed.

## Verification performed in this pass

- Fetched all remote branch tips and pinned the heads in §0. Confirmed the knowledge head equals the recorded HOLD pin.
- `sha256sum -c RECOVERED-SHA256SUMS.txt` on the knowledge branch: 5/5 OK.
- Compared the K2 facts against the engine methods file at `04fe81e`: four of four tuples identical.
- `bash build.sh test` at engine `04fe81e`, using **OpenJDK 21.0.13.1 with `--release 11`**, **not** the pinned Temurin 11 gate. 312 checks passed across 14 suites, 0 failed, and 1 PF-01d guard check was reported unavailable. This is informational only. It is not a qualification and does not replace lab or hosted gates.
- Not performed: the knowledge validator against the held catalog (no authorized copy), any lab replay, any native or live-client check, and hosted CI.
