# PF-E03 addendum · planning-only numeric contract (binding for the first build)

This records the coordinator's binding scope decision (`engineering/queue@407d966`) over the R1 proposal (`PROPOSAL.md` @ `d9998de`). Where the two differ, **this addendum wins for PF-E03**.

**PF-E03-R1 correction** (`engineering/queue@9e8edce`, gate `dev/pathfinder-lab` PF-L07). The completion rule, admission rules and stock classification below were corrected to match the pinned gate; the first candidate (`7429ca3`) completed from cross-kind and lower-bound evidence, admitted arbitrary container names and unchecked capture revisions, and labelled cap surplus unusable. That candidate stays as immutable evidence. Everything in R1 about per-action legality (part C) stays design only and is deferred.

## 1. Product boundary

Pathfinder answers three questions:
- what the account can achieve;
- which resources and unlocks that needs;
- which progression options exist.

Quests are prerequisite and completion evidence, never walkthroughs. The build separates:

| Part | Content | In PF-E03 |
|---|---|---|
| A | Goal and resource projections and comparisons | **Yes** |
| B | Observed account progress | **Yes** |
| C | Optional immediate action legality: tile confirmation, per-burn READY or checkpoint, withdrawal sequencing, free slots, per-burn receipts and attribution, optional extra-burn instructions, movement and scene state | **No**, deferred to separate approval |

Nothing in C gates a projection. The planner recommends **grouped quantities** of usable stock and names a missing reusable tool. It never directs individual clicks, and nothing is automated.

## 2. Message `pathfinder.numeric/1`

The command is `java -jar pathfinder-engine.jar numeric`: one JSON request on stdin, one JSON response on stdout, UTF-8, exit 0 (also for `ERROR`). It is a separate entry point. `pathfinder.interface/1` and the `interface` command are unchanged, and they still refuse every non-v1 schema. The message name `pathfinder.numeric/1` is used rather than R1's `pathfinder.interface/2` so that the planning-only subset doesn't claim the full v2 contract (open decision P1).

### Request (`NUMERIC_PLAN_REQUEST`)

```json
{"schema": "pathfinder.numeric/1", "type": "NUMERIC_PLAN_REQUEST", "requestId": "r1",
 "xpPrecision": "UNKNOWN",
 "goal": {"skill": "firemaking", "baseLevel": 30},
 "account": {"schema": "pathfinder.engine.account/2", "authority": "…", "account": "…", "epoch": 1, "revision": 7,
   "skills": {"firemaking": {"xpObserved": {"status": "VERIFIED", "value": 0}, "level": {"status": "VERIFIED", "value": 1}}},
   "containers": {
     "inventory": {"scope": "CURRENT", "coverage": "COMPLETE", "items": {"item:590": {"unnoted": 1}}},
     "bank": {"scope": "HISTORICAL", "coverage": "COMPLETE", "capturedRevision": 3,
              "items": {"item:1511": {"unnoted": 70}, "item:1521": {"noted": 40}}}}}}
```

**Strict shape.** Unknown fields anywhere are refused with `MALFORMED`, and this includes part-C fields such as `scene`. The account is a **planning subset** of `pathfinder.engine.account/2`, which is otherwise unspecified (U8):

| Field | Allowed |
|---|---|
| Evidence cell fields | Exactly `status` and optional `value`; nothing else. `value` is a nonnegative JSON integer and is required for `VERIFIED` and `PARTIAL` |
| `xpObserved` status | `VERIFIED`, `PARTIAL` (lower bound), `STALE`, `UNKNOWN` |
| `level` status (base level) | `VERIFIED`, `STALE`, `UNKNOWN` |
| `boostedLevel` | Validated as a level cell, then ignored: a boost never unlocks a method or proves completion |
| Container names | `inventory` and `bank` only; any other name is `MALFORMED` |
| Container `scope` | `CURRENT` (no `capturedRevision` allowed), or `HISTORICAL` with `capturedRevision`: a nonnegative JSON integer not above the account `revision` |
| Container `coverage` | `COMPLETE`, `PARTIAL` |
| Container items | `{unnoted, noted}` counts |

Malformed input returns `ERROR`/`MALFORMED` only: no projection, no completion. Legitimately unknown, partial or stale cells are not malformed. An omitted container is unknown coverage.

**Goals.** Exactly one of:
- `baseLevel` 1–99 (a virtual level above 99 is `LIMIT`);
- `xpClientAtLeast` 0–200,000,000 (above the cap is `LIMIT`).

Exact-tenths and count goals, other skills, and any `xpPrecision` other than `UNKNOWN` give `UNSUPPORTED_MODE` or `UNKNOWN_SKILL`.

### Response (`NUMERIC_PLAN_RESPONSE`)

**(B) Observed progress: `observed`.** The XP bounds come only from evidence:
- verified XP is exact;
- partial XP is a lower bound;
- a verified base level gives `[threshold(L), threshold(L+1) − 1]`.

`status` is decided by the verified fact **of the goal's own kind**: verified whole client XP for an `xpClientAtLeast` goal, verified base level for a `baseLevel` goal. Conflict is checked first.

| Status | Meaning |
|---|---|
| `CONFLICT` | Out-of-range values, or XP and level that disagree. Never completion |
| `COMPLETE` | The verified same-kind value meets the goal |
| `NOT_COMPLETE` | The verified same-kind value is below the goal |
| `INDETERMINATE` | No verified same-kind value, but other evidence gives XP bounds (cross-kind or partial). Such bounds never certify completion, even when they meet the threshold |
| `UNKNOWN` | No usable evidence (stale evidence is not used) |

Completion comes **only** from this observation. A projection that reaches the target with zero additional burns is a projection, not completion.

**`remaining`.** `{atLeast?, atMost}` in whole client XP, with only the bounds the evidence supports.

**(A) Projection: `projection`.**
- It starts from the observed lower bound (`baselineBasis` = `XP_OBSERVED`, `XP_LOWER_BOUND` or `LEVEL_LOWER_BOUND`) and uses the objective `FEWEST_ACTIONS`.
- `confirmed` uses current usable unnoted stock only. `conditional` also counts historical captures.
  - A log type present both currently and in a historical capture counts as the **larger** of the two, never their sum (`overlapNotSummed`), because units may have moved.
  - `historicalUnitsRelied` lists the units taken from historical captures.
- Each tier gives:
  - `groups`: in order, `{method, item, quantity, fromLevel}`;
  - `burns`, `projectedXp`, `projectedLevel` and `reachesTarget`;
  - `maximumReachableXp`/`Level` using all of that tier's stock;
  - `unusableStock`: units whose level gate is above the tier's maximum reachable XP (genuinely inaccessible);
  - `unusedStock`: the remaining units not burned, including surplus left because the 200,000,000 XP cap was reached. Cap surplus is unused, not level-locked.
- Projected XP uses nominal tenths, labelled as such; client rounding is unknown. A projection never produces COMPLETE.

**`reachability`.** Mutually exclusive, first match wins:

| Order | Value | Condition |
|---|---|---|
| 1 | `CONFLICT` | Contradictory evidence |
| 2 | `OBSERVED_COMPLETE` | Observed status is COMPLETE (same-kind verified evidence only) |
| 3 | `UNKNOWN_PROGRESS` | No usable XP or level evidence |
| 4 | `PREREQUISITE_MISSING` | Complete current coverage and no usable tinderbox (`MISSING` or `NOTED_ONLY`) |
| 5 | `CONFIRMED_REACHABLE` | Confirmed tier reaches the target and the tool is current |
| 6 | `CONDITIONAL_REACHABLE` | Either tier reaches the target and the tool is current or historical |
| 7 | `UNKNOWN_COVERAGE` | Not reached with known stock, with a relevant container missing, partial or historical, or the tool unknown or historical |
| 8 | `KNOWN_SHORTAGE` | Not reached, with complete current coverage |

The full projection detail (partial progress, maximum reachable, unusable stock) is present for classes 4–8.

**`alternatives`.** Present when the confirmed tier does not reach the target. One entry per log type, each an **alternative**, not a joint requirement:
- the minimal extra units of that type alone that would reach the target, or
- `sufficientAlone: false` when its level gate can't be reached with the other stock.

Acquisition stays out of scope.

**`prerequisites`.** The reusable tinderbox (`item:590`) with `status` `AVAILABLE`, `HISTORICAL_ONLY`, `UNKNOWN`, `NOTED_ONLY` or `MISSING`. It is never consumed.

**`stock`.** Coverage per container, usable current and historical units, and `notedOwned` (owned noted units, reported but not counted).

**`observe`.** The facts and containers whose observation would resolve unknowns.

## 3. Data and attribution

`data/numeric/firemaking-owned-stock.json` is project-authored and holds only the four PF-K03 tuples (`dev/pathfinder-knowledge@449426b`): normal 1/400, oak 15/600, willow 30/900, maple 45/1350 XP tenths, plus the tinderbox ID. It credits RuneLite and Quest Helper contributors under BSD-2-Clause by reference. It is not part of the held DS1/Bowfa catalog, which is unchanged.

The level table is a project-authored implementation of the standard formula. Tests check it against reference thresholds (see RuneLite `Experience` @ `8397ec7`, cited in PF-K06).

**Load-time rule.** Method rewards must not decrease as the level gate rises. This is the precondition of the fewest-actions procedure, and the procedure is checked against exhaustive search in tests.

## 4. Open decisions (new or carried)

- **P1.** Name and timing of the eventual full `pathfinder.interface/2` versus this planning message.
- **P2.** Whether a stale observation should yield a labelled historical baseline instead of `UNKNOWN_PROGRESS`.
- **P3.** Overlap policy for historical captures. The current choice is max-not-sum, a conservative estimate; revision or timestamp ordering could refine it if hosts supply it.
- **Carried from R1:** U1 (rounding), U3–U5 and U7–U8. Part C (D6, scene; D7, withdrawal sequencing; receipts) is deferred.

## 5. Independent validation still required

Laboratory evaluation of `pathfinder.numeric/1` behaviour on its own synthetic accounts, with its expected outcomes. Native validation of what hosts can actually observe (PF-K06 list). The engine lane has not evaluated its own candidate beyond the focused regression tests.
