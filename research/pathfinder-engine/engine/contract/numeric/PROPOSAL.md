# PF-E03-PREP · numeric targets and owned-stock batching · design proposal (revision R1)

**Status: DRAFT revision R1 for coordinator review. Design only.**
- No Java, runtime, schema, test, golden, catalog or interface change accompanies this document.
- Nothing here has been executed, and no test or native verification is claimed.
- PF-E03 implementation and PF-N01 stay gated, and there is no DS1 qualification waiver (PF-L06 BLOCKED/INDETERMINATE).
- The frozen candidate `d929b8b` and `pathfinder.interface/1` behaviour are unchanged.

| Revision | Commit | Change |
|---|---|---|
| R0 | `d6510ae` | First draft |
| R1 | this commit | Applies the coordinator review (`engineering/queue@037efab`: D1–D8 and required corrections) and the PF-K06 source evidence (`eb2f935`, `numeric-evidence/v0.1.0/EVIDENCE.md`); dispositions in §11 |

Inputs:
- `INTERFACE.md` @ `d929b8b`;
- knowledge `COMPATIBILITY.md` @ `6015d74`;
- PF-K03 Firemaking facts @ `449426b`: normal 1/400, oak 15/600, willow 30/900, maple 45/1350 XP tenths; one unnoted log consumed; reusable tinderbox. Attribution to RuneLite and Quest Helper contributors, BSD-2-Clause, kept by reference.
- PF-K06 evidence @ `eb2f935`: R02 pin `568a8c9`, RuneLite 1.13.8 `8397ec7`, BSD-2-Clause, cited by anchor.

The held catalog and restricted evaluator data are not used.

## 1. Scope

**First executable scope (when PF-E03 is ungated):** Firemaking owned stock (normal, oak, willow, maple logs with a tinderbox). Goals are skill whole XP or base level only.

**Contract design only, not a production promise:** exact-tenths XP targets and generic count targets (§4.4).

**Out of scope:**
- acquisition routing, unnoting and other lighting methods;
- XP modifiers;
- other skills or quests;
- multi-goal scheduling;
- any automation (walking, withdrawing, lighting, input);
- server legality of tiles;
- native implementation.

## 2. Principles

Accepted at review and kept:
1. **Observed completion only.** A forecast can never produce COMPLETE.
2. **Exact integer units, no floating point, no silent unit migration.**
3. **Owned-stock conservation**, with reusable tools that are never consumed.
4. **Explicit evidence uncertainty.** Unknown, stale and conflicting evidence stays unresolved. No uncertainty radius is invented where rounding is unproven (PF-K06).
5. **Deterministic replanning:** the same input gives the same output.
6. **Data-declared skills.** No skill-specific code.
7. **Independent observations beat nominal models.** A new authoritative observation is never discarded because a nominal reward disagrees. Disagreement affects only *attribution* (§6).

## 3. Evidence model

### 3.1 Observed facts and units (account/2)

| Fact | Unit / meaning | Source status (PF-K06) |
|---|---|---|
| `xpObserved:<skill>` | Integer client XP total (`xp-client`) as received, with observation time and revision | Integer type proven (`Client`, `StatChanged`). Rounding direction and relation to server tenths **not proven** |
| `level:<skill>` | Observed **real (base)** level, 1–99, independently observed | Separate real and boosted accessors proven |
| `boostedLevel:<skill>` | Observed modified level | Recorded only; **never** used for goals, unlocks or completion |
| Nominal action rewards | `xp-tenths`, exact integer (PF-K03) | Catalog data, not observation |

`xpObserved` and `level` are kept as independent facts. An unavailable XP reading does not erase an observed level (R02 `LiveSnapshots`). A level reading is not derived from XP, and XP is not derived from a level.

### 3.2 Precision model (declared, never assumed)

Every v2 request carries `xpPrecision`:

| Value | Meaning | Allowed where |
|---|---|---|
| `UNKNOWN` | Default and the only native value today. The integer total is the observation; no relation to server tenths is asserted. | Everywhere |
| `SYNTHETIC_FLOOR` | Labelled assumption: true tenths ∈ [10·W, 10·W+9] | Laboratory design and evaluation only; the response echoes it, and it is never set from native input |
| `EXACT_TENTHS` | Reserved for a future proven observation model | Not available in the first slice |

Under `UNKNOWN`:
- whole-XP and base-level targets are decided on the observed integer and level;
- exact-tenths targets cannot complete (§4.4);
- projections use the observed integer as a **planning baseline**, labelled as such, never as a bound (§4.3).

**Reasoning to validate, not a source fact.** Every first-slice reward is a whole number of XP: 400, 600, 900 and 1350 tenths. For any rounding that commutes with whole-XP shifts (floor, ceiling or nearest), one burn changes the observed integer by exactly its nominal whole XP, away from the cap. This makes per-burn attribution checkable in this slice without knowing the rounding direction. It does **not** extend to fractional rewards, and the native lane must validate it (§9).

### 3.3 Cap, bounds and regression

- **Base level targets:** 1–99. Virtual levels (100–126) are display-only and refused as targets.
- **Whole-XP targets:** 0–200,000,000. Anything above is refused with `LIMIT`.
- **Thresholds:** levels map to whole-XP thresholds through a pinned, reviewed table checked against RuneLite `Experience` @ `8397ec7`. The table is not embedded here.
- **Arithmetic saturates** at 200,000,000 whole XP (2,000,000,000 tenths). Projected rewards beyond the cap are clipped, never fabricated.
- **At the observed cap** (`xpObserved` = 200,000,000), whole-XP targets up to the cap and any base-level target up to 99 are complete. An *exact-tenths* cap claim stays conditional (§4.4).
- **Out-of-range observations** (negative, above the cap, level outside 1–99) are CONFLICT.
- **Regression:** fence account, world and epoch first (a fence mismatch is a different account or session). An unexplained XP decrease within the same fence is `EVIDENCE_CHANGED`: it rebases the observation and is never a negative reward. A decrease that contradicts an accepted receipt in the same revision chain is `CONFLICT`.

### 3.4 Stock evidence classes

| Class | Definition (PF-K06) | Counts as |
|---|---|---|
| `INVENTORY_CURRENT` | Fresh, complete, same-fence inventory with a **slot view**: per-slot item, quantity and noted state | Usable now (if unnoted) |
| `BANK_CURRENT` | Fresh accepted bank read meeting the gate: visible root and list, no PIN, same account, readable definitions, stable over distinct ticks; access still open | Owned stock, confirmed |
| `BANK_HISTORICAL` | Earlier accepted bank capture, including earlier in the same session (R02 projects it as HISTORICAL) | **Estimate**, with timestamp; never upgraded by age or session alone |
| `NOTED` | Owned noted units | Owned, not usable (unnoting out of scope) |
| `UNKNOWN` | Missing or partial container, absent item in a partial or historical view, unknown note state or missing definitions | Unknown, **not zero** |

- **Bank access** is its own witness. It expires on bank close, PIN, logout, world hop or account change. Historical ownership stays historical.
- **Transfers.** When one container changes in a transfer (an `ItemContainerChanged` withdrawal can touch both), units are counted once, in the last jointly consistent view. Until both containers are re-observed at a compatible revision, the moved units are `UNKNOWN`. They are never counted twice and never treated as an acquisition.

### 3.5 Scene evidence

Materials readiness and spot readiness are separate.
- No generic "fire-eligible tile" predicate exists in the inspected sources, and the engine never claims one.
- A spot is `PLAYER_CONFIRMED` only when the player confirms it, scoped to world, plane, scene and location.
- The confirmation expires on movement, world, plane or scene change, a relevant object change, logout, or lost or stale evidence. This invalidation set is design, not validated behaviour (U3).
- Absent confirmation, the burn step is a `CHECKPOINT` ("confirm a spot"), never READY.
- A player confirmation is scoped player evidence, not server verification.

## 4. Goals and evaluation (interface/2)

### 4.1 Goal shapes

```json
{"mode": "NUMERIC", "skill": "firemaking", "baseLevel": 30}
{"mode": "NUMERIC", "skill": "firemaking", "xpClientAtLeast": 13363}
```

- Exactly one of `baseLevel` or `xpClientAtLeast`.
- `baseLevel` is normalized to its whole-XP threshold, and both are echoed back.
- Reserved and refused with `UNSUPPORTED_MODE` in the first slice: `xpTenthsAtLeast` (§4.4) and `{fact, unit, atLeast}` count targets (§4.5).

### 4.2 Completion

| Target | COMPLETE when (all observed, fresh, same fence) |
|---|---|
| `baseLevel` L | observed `level:<skill>` ≥ L. This may complete even if XP is unknown, as an independently authoritative fact. |
| `xpClientAtLeast` X | observed `xpObserved:<skill>` ≥ X |

A forecast crossing never yields COMPLETE. A stale or missing observation of the target fact gives `NEEDS_EVIDENCE`. A partial (lower-bound-only) XP observation can complete only if the lower bound meets X.

### 4.3 Remaining amount and projection

- `remaining` is reported in `xp-client` as `{atLeast, atMost}`. Each bound is present only when the evidence supports it, so an unknown upper observation gives `atMost` only and no lower bound. Clamped at 0, saturating at the cap.
- **Base-level goals:** the projection uses the XP threshold for L from the planning baseline. A conflict between observed level and observed XP (an XP value outside the observed level's range) is `CONFLICT`, not resolved either way.
- **Projected unlocks:** a higher log type becomes eligible in the projection only when the projected baseline reaches its required level's threshold. The observed real level counts only for the present, never for projected levels. Boosted levels never unlock anything.
- Under `UNKNOWN` precision every projected count is an **estimate** (`basis: "observed-integer-baseline"`). The next observation decides.

### 4.4 Target inside the observation's uncertainty

This only arises for exact-tenths targets, or for whole-XP targets under `SYNTHETIC_FLOOR`.
- If the target can't be decided from the available observation and no finer observation exists, the response is **not** an endless evidence request.
- Status stays non-COMPLETE.
- `optionalProgress` offers one conditional step: "one more burn guarantees the target under the declared model". It is labelled conditional, with the model named.
- The goal completes only when a later observation proves it, or the target is restated as a whole-XP or base-level goal.

Exact-tenths targets stay design-only until an `EXACT_TENTHS` observation model exists.

### 4.5 Count targets

Generic `{fact, unit: "count", atLeast}` targets share the evaluation rules. They are a contract design, not a promise in the first slice.

## 5. Owned-stock reachability and planning

### 5.1 Objective (D1)

The objective is **deterministic fewest burn actions**, subject to level unlocks and stock.
- It is declared in the response as `objective: "FEWEST_ACTIONS"`.
- It is not a claim of fastest elapsed time or best resource value.
- Ties break by action ID.
- Preserving higher-value stock is a future objective, not implemented.

Procedure, with stock taken from the usable classes in §5.2:
1. At each projected step, choose the highest-XP-per-burn eligible log type that has unreserved stock.
2. Eligibility is re-evaluated after each projected burn.
3. Stop when the target is projected reached or no eligible stock remains.

*Claim to validate:* rewards are monotone in tier and eligibility is monotone in XP. Burning the highest eligible type first therefore maximizes cumulative projected XP after every number of burns, and so minimizes burns to any reachable target. The Laboratory should check this independently on mixed-stock cases (§9). This is an argument, not a test result.

### 5.2 Reachability classes

The response field `reachability` takes exactly one value:

| Value | When |
|---|---|
| `CONFIRMED_REACHABLE` | Using only `INVENTORY_CURRENT` and `BANK_CURRENT` unnoted stock, the procedure reaches the target |
| `CONDITIONAL_REACHABLE` | The target is reached only by also counting `BANK_HISTORICAL` units. The result shows the capture timestamp and the units relied on, and requires a fresh bank read before any withdrawal checkpoint |
| `PARTIAL_PROGRESS` | Current (or historical, labelled) stock gives useful progress but not the target. The result reports the maximum reachable projected total, the logs that stay unusable because their level gate is never reached, and the gap |
| `KNOWN_SHORTAGE` | Coverage of every relevant container is current and complete, and the stock provably cannot reach the target. Same detail as `PARTIAL_PROGRESS`, with stock that is `known`, not estimated |
| `UNKNOWN_COVERAGE` | A relevant container or note state is unknown, so neither reachability nor shortage can be stated. The response lists the containers to observe |

`UNSUPPORTED` is reserved for goals or modes outside scope: acquisition, other skills, exact-tenths or count targets in the first slice. It is never used for a shortage.

**Alternatives (D7 review).** For `PARTIAL_PROGRESS` and `KNOWN_SHORTAGE`, the response lists, per log type, the extra units that would close the gap on its own. Each type's figure accounts for its level gate. For example, "either *a* more oak or *b* more willow (willow usable only after level 30 is projected)". These are **alternatives**, not simultaneous requirements, and acquisition is out of scope.

### 5.3 Steps and readiness

| Step | Status rules |
|---|---|
| `burn:<log>` × units | READY only if all of these hold: the log is unnoted in `INVENTORY_CURRENT` (slot view); a tinderbox is in `INVENTORY_CURRENT`; the projected level is proven for the first burn by the observed real level, and for later burns by the projection; the spot is `PLAYER_CONFIRMED` and unexpired; the world and fence are current. Materials ready but no spot gives `CHECKPOINT` (confirm a spot). Otherwise the step is `NEEDS_EVIDENCE` for the missing fact. |
| `bank:withdraw` (manual) | Always a `CHECKPOINT`: "withdraw *n* of *x* (and the tinderbox if banked)". Requires `BANK_CURRENT` and live access; *n* is limited by the free slots in a fresh slot view. Never automatic, never READY. Reservations are re-derived only after fresh observations of both containers confirm the debit and credit. |

**Capacity.** The free slots of a fresh complete slot view decide the withdrawal size. The number of distinct item IDs or the total quantity never do. Normal planning capacity is 28, but only an actual observation counts. Unnoted logs occupy one slot each.

**Reusable tools.** A tool is a requirement in the action's container and is never reserved as a consumable or debited. A banked tinderbox needs a withdrawal checkpoint.

**Banked-XP potential.** The total projected XP of usable stock is reported regardless of spot evidence. It does not need a valid tile.

### 5.4 Reservation and conservation

- Each step carries `reserved` per item and stock class. Within one class the sum over the route never exceeds the available lower bound.
- Historical units are reserved separately, are labelled, and are never mixed with current units.
- Reservations are recomputed from the latest frame on every replan, never carried forward as facts.
- Units committed to one step are not available to another step in the same route, including a second consumer of the same log type. Shared stock is allocated explicitly.

## 6. Receipts and attribution (receipt/2)

A receipt carries two things kept apart: **observations** (fresh before and after containers, `xpObserved` and `level`, all fenced) and an **attribution claim** (`actionId`, `units`).

| Check | Rule |
|---|---|
| Item debit | Before minus after, for the log type, equals `units` exactly. Tools are unchanged; a tool debit is refused (D4). Unrelated inventory changes are recorded as observations and **not** attributed to the burn. |
| XP delta | Under `UNKNOWN` precision in this slice, attribution is `MATCHES` when the observed integer delta equals `units ×` nominal whole XP (see §3.2 reasoning). Otherwise `EVIDENCE_CHANGED` (D3): the new XP observation is **kept**, and only the attribution is rejected. No modifier is invented to explain the difference. |
| Cap | If the after-observation is at the cap, a smaller delta is `CAPPED`: accepted, with the reward recorded as observed and not nominal. |
| Partial batch | `units` is the actual count. The next plan starts from observed stock; the unexecuted units are never assumed. |
| Duplicates | Same `attemptId` and same content gives `DUPLICATE`; same `attemptId` with different content gives `REJECTED` (as in v1). |

**Interface versioning (D2).** `pathfinder.interface/2`, `pathfinder.engine.account/2` and `pathfinder.engine.receipt/2` are strict new versions. v1 requests, account/1 frames and receipt/1 receipts behave byte-for-byte as today. There is no units migration: whole-XP catalog thresholds are converted only at the v2 boundary (D8), and the catalog is not migrated.

## 7. Replanning

| Event | Behaviour |
|---|---|
| Partial batch | Replan from the observed remainder. |
| External change (trade, drop, bank elsewhere) | The newest observation wins; reservations are recomputed; reachability is reclassified. |
| Transfer in progress | Units moved are `UNKNOWN` until both containers are re-observed (§3.4). |
| Bank closed, PIN, hop, logout, account change | The access witness expires; bank stock becomes `BANK_HISTORICAL`. |
| Movement or scene change | The spot confirmation expires; burns become CHECKPOINT. |
| Level reached | A new type is eligible only when the observed real level or the projected baseline proves it. |
| Stale inventory | No READY burn. |
| XP regression | Fence check, then `EVIDENCE_CHANGED` or `CONFLICT` per §3.3. |

## 8. Unresolved decisions (remaining)

| ID | Decision |
|---|---|
| U1 | The actual client and server XP rounding model. Until it is proven, `UNKNOWN` is the only native precision. |
| U2 | Whether exact-tenths targets are ever exposed to players. |
| U3 | The scene-confirmation invalidation event set and its encoding. Shared with PF-N01. |
| U4 | Whether the native snapshot can publish a full, fresh slot view with note state. R02 currently aggregates by ID. |
| U5 | The age policy for showing historical bank estimates. There is never an upgrade to current. |
| U6 | Whether to expose the "first slice whole-XP deltas" attribution shortcut (§3.2) before native validation. |
| U7 | A second objective: preserve higher-value stock. |
| U8 | The concrete JSON schema for account/2 and receipt/2. That is implementation work, not part of this design. |

## 9. Independent validation needs

**Laboratory** (expected outcomes are theirs to author):
- observed base-level completion with XP unknown;
- whole-XP targets at, below and above the observed value and at the cap;
- `SYNTHETIC_FLOOR` straddling cases with `optionalProgress`;
- mixed stock with level gates (fewest-burns claim, unusable stock);
- current versus historical bank, noted stock, unknown coverage, known shortage, alternatives;
- full inventory and withdrawal capacity;
- transfers mid-observation;
- spot unconfirmed or expired;
- partial batches, an unrelated item change, a tool debit attempt;
- an above-nominal delta, a capped delta, XP regression within and across fences.

**Native (PF-N01):**
- controlled fractional and whole-reward burn sequences against recorded integer totals, across login, reload and the cap boundary, with modifiers ruled out or labelled;
- bank freshness across open, close, reopen, PIN and hop, and partial reads;
- noted, unnoted and full inventory;
- manual withdrawal with concurrent container changes;
- ordinary scene changes.

No live test can expose hidden server precision or every prohibited tile.

## 10. Synthetic design examples (unexecuted)

These are illustrative only and were **not executed**. They are not Laboratory fixtures and give no expected oracle outcomes. Each lists only the boundary an implementation must respect. Precision is `UNKNOWN` unless stated.

| # | Situation | Boundary |
|---|---|---|
| X1 | Goal `baseLevel 15`; observed real level 15; XP unavailable | COMPLETE (observed level), no XP needed |
| X2 | Goal `baseLevel 15`; level 14 observed; XP observed 2400 | Not COMPLETE; plan from the baseline, as an estimate; first burn level-gated by the observed level |
| X3 | Goal `xpClientAtLeast` = 200,000,000; observed 200,000,000 | COMPLETE; nothing projected beyond the cap |
| X4 | Goal `xpClientAtLeast` above 200,000,000 | `LIMIT` |
| X5 | `SYNTHETIC_FLOOR` (Laboratory only), a tenths target strictly inside [10W, 10W+9] | Non-COMPLETE; `optionalProgress` with one labelled conditional burn; no endless request |
| X6 | 10 normal logs and a tinderbox in a fresh inventory; no spot confirmation | Materials ready; burns are CHECKPOINT (confirm a spot); banked-XP potential reported |
| X7 | Inventory has 0 logs; `BANK_HISTORICAL` shows 50 oak from earlier in the session | At best `CONDITIONAL_REACHABLE` with the capture timestamp; no withdrawal checkpoint before a fresh bank read |
| X8 | Bank current: 20 normal, 30 oak; level 1; target level 30 | Fewest-burns order: normal logs until the projection proves level 15, then oak; oak unusable before; per-type alternatives if short |
| X9 | Complete current coverage, too few logs | `KNOWN_SHORTAGE` with maximum reachable, unusable stock and gap, and per-type alternatives (not simultaneous) |
| X10 | Bank container absent from the frame | `UNKNOWN_COVERAGE`, not a shortage |
| X11 | 27 free slots observed; 40 oak in a current bank | Withdrawal CHECKPOINT for at most 27; reservations re-derived after both containers are re-observed |
| X12 | Receipt: units 2, debit 2 normal logs, XP delta +80 | `MATCHES`, accepted; next plan from observed stock |
| X13 | Receipt: units 1, XP delta +41 | XP observation kept; attribution `EVIDENCE_CHANGED`; no modifier invented |
| X14 | Receipt at the cap with delta < nominal | `CAPPED`, accepted as observed |
| X15 | Receipt debits the tinderbox | Refused |
| X16 | Observed XP lower than an accepted receipt in the same fence | `CONFLICT`; a different fence is a new account or session context |

## 11. Disposition of review corrections and PF-K06 findings

### 11.1 Coordinator provisional decisions (`037efab`)

| Item | Disposition | Where |
|---|---|---|
| D1 fewest burns, stable tie-break, explicit objective | Adopted | §5.1 |
| D2 strict interface/2 with explicit account/receipt versions; v1 unchanged | Adopted | §6 (versioning) |
| D3 mismatched attribution → EVIDENCE_CHANGED; never discard authoritative XP; no invented modifiers | Adopted | §2 principle 7, §6 |
| D4 strict per-action consumption; unrelated changes observed separately | Adopted | §6 |
| D5 rounding is unresolved evidence | Adopted: `xpPrecision` with `UNKNOWN` default; `SYNTHETIC_FLOOR` Laboratory-only | §3.2, U1 |
| D6 no unsourced fire-ready tile; confirmation/checkpoint | Adopted | §3.5, §5.3 |
| D7 banked supplies count; inventory READY separate; manual withdrawal checkpoint; no automation | Adopted with PF-K06 refinement: only *current* bank stock is confirmed; historical gives an estimate | §3.4, §5.2–5.3 |
| D8 legacy whole-XP converted only at boundaries; no catalog migration | Adopted | §6 (versioning) |

### 11.2 Coordinator required corrections (`037efab`)

| Correction | Disposition | Where |
|---|---|---|
| Clamp/validate at XP cap, including exact cap | Saturating arithmetic, cap completion, `LIMIT` above the cap, out-of-range is CONFLICT | §3.3, X3–X4 |
| Distinguish unknown upper from exact lower; remaining without false precision | `remaining {atLeast, atMost}` with only supported bounds; R0's interval is no longer a native assumption | §4.3, §3.2 |
| Target straddling with no finer observation | `optionalProgress`, conditional and labelled, non-COMPLETE, no endless request | §4.4, X5 |
| Observed skill level vs projected unlocks vs boosted | Three distinct roles; boosted never used | §3.1, §4.3 |
| Version the interval-bearing account schema | account/2 and receipt/2, strict; account/1 unchanged | §6 |
| Maximum useful reachability with level gates and mixed stock; separate shortage/partial from unsupported | Five reachability classes; `UNSUPPORTED` only for scope | §5.1–5.2 |
| Per-type additional stock as alternatives | Explicit alternatives | §5.2, X9 |
| Reserve at most available; preserve actual consumption across partial batches | Per-class reservation bound; receipts record actual units | §5.4, §6 |
| XP cap saturation and receipt treatment | `CAPPED` attribution | §6, X14 |
| Independently observed vs attributed rewards | Observation/attribution split | §6 |
| First executable goal = skill XP / base level; count targets design only | Adopted | §1, §4.5 |
| No native observations claimed | Adopted | Status, §9 |

### 11.3 PF-K06 findings (`eb2f935`)

| Finding | Disposition | Where |
|---|---|---|
| Integer client XP; rounding and server tenths unproven; don't assert [10W, 10W+9] | `xpObserved` unit `xp-client`; `UNKNOWN` precision; interval only as labelled synthetic | §3.1–3.2 |
| Separate real and boosted level accessors | Base level is authoritative for completion; boosted never used | §3.1, §4.2 |
| `Experience` constants: max 99, virtual 126, cap 200M | Base 1–99, virtual refused, cap rules, pinned reviewed table | §3.3 |
| R02 records XP and level independently; stale evidence; unavailable XP doesn't erase level | Independent facts; base-level completion without XP | §3.1, §4.2, X1 |
| Tracker reinitializes on XP decline | Fence first; EVIDENCE_CHANGED or CONFLICT; never a negative reward | §3.3, X16 |
| Absence of container ≠ empty; transfers touch two containers | `UNKNOWN` class; no double counting or acquisition during transfers | §3.4, §7, X10 |
| R02 aggregates by ID; need slot view for capacity | Slot view required for withdrawal and READY | §3.4, §5.3, U4, X11 |
| Note and stackability metadata; noted stock not usable | `NOTED` class; unknown note state prevents READY | §3.4 |
| Bank gate conditions; root visible alone insufficient | `BANK_CURRENT` definition | §3.4 |
| R02 projects bank as HISTORICAL even in the same session; historical absence is UNKNOWN | `BANK_HISTORICAL` estimate class; never upgraded; absence is UNKNOWN | §3.4, §5.2, X7 |
| Fence by identity, world, epoch, freshness, revision; expire access | Access witness expiry; fenced receipts | §3.4, §6–7 |
| No generic fire-eligible predicate; prior burn not a guarantee; invalidation events | Player-confirmed scoped witness; CHECKPOINT; invalidation set as design (U3) | §3.5, §5.3, X6 |
| Banked-XP potential needs no tile | Reported independently of spot | §5.3, X6 |
| No automation; manual withdrawal checkpoint | Adopted | §1, §5.3 |
| Native validation list | Adopted | §9 |
