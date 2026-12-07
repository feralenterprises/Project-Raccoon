# E-NUM-2 — Numeric methods/2 contract (complete draft v2, for implementation authorization)

**Lane:** Claude, engine (`dev/pathfinder-engine`). **State:** COMPLETE DRAFT FOR REVIEW. The direction was approved in principle on
Dec 7, 04:10. **No engine code until implementation is authorized.**

The draft is filed on the goals branch so nothing under `research/pathfinder-engine/**` changes before then. That tree holds the
frozen Dragon Slayer I candidate `d929b8b`. The qualified Firemaking contract (methods/1 file sha256 `a62d511d…58dd`) is not
modified by anything here. Supersedes the v1 draft (`b531c0c`), which is kept in history.

## 0. Scope

methods/2 extends the one numeric authority so that every legitimate training method and resource relationship can be stated:
- **E1** several inputs per action;
- **E2** inputs shared between methods;
- **E3** rewards that do not rise with level;
- **E4** optional tools;
- **E5** recipe chains.

All 794 banked methods become expressible; nothing is discarded to fit the model. methods/1, numeric/1 and numeric/2
stay byte-for-byte; methods/2 is opt-in per document.

## 1. Documents

```
pathfinder.numeric-methods/2 {
  skill, documentSha256,
  methods: [ {
    id, level ≥ 1, xpTenths ≥ 0,
    inputs:  [ { item, quantity ≥ 1, form: UNNOTED|NOTED|ANY } ],      // E1/E2: any number, any sharing
    outputs: [ { item, quantity ≥ 1 } ],                                  // E5: may feed other methods
    tool: { item, consumed: false } | null,                               // E4
    provenance: { source, file, recipe, commit, licence }
  } ]
}
```

**Validation:**
- method ids are unique;
- `level ≤ 99`;
- quantities are positive integers;
- the chain graph is acyclic, so no method produces, directly or transitively, an input it consumes;
- every referenced item id is numeric;
- the provenance licence is BSD-2-Clause or another cleared licence.

**Rejected outright:** documents that change an accepted methods/1 file.

## 2. Request and reply

The request is numeric/2 unchanged (`account/3`, CURRENT and HISTORICAL banks, provenance), plus `methods: <documentSha256>` and
`target: { level | xp }`.

```
reply {
  ...numeric/2 fields unchanged...,
  observed: { xp, level, at, evidence: CURRENT | HISTORICAL | UNKNOWN },
  solve: "EXACT" | "BOUNDED",
  tiers: {
    CONFIRMED:   Projection,          // current evidence only
    CONDITIONAL: Projection | null    // current + qualified historical; null when there is none
  }
}
Projection {
  achievable: { xpTenths, actions, reachesTarget: bool, plan: [ { methodId, actions } ] } | null,
  bound:      { xpTenths, actions } | null,          // optimistic; present only when solve = BOUNDED
  allocation: [ { item, available, byMethod: { methodId: quantity }, produced, consumedProduced } ],
  tool:       AVAILABLE | HISTORICAL_ONLY | UNKNOWN | NOT_NEEDED,
  unknown:    [ { item, reason } ]                   // inputs whose stock can't be read
}
```

## 3. Uncertainty semantics: five distinct classes, never merged

| Class | Meaning | Where | Display rule |
|---|---|---|---|
| **OBSERVED** | What the account verifiably has now: XP and level read from evidence | `observed` | "You have 1,234,567 XP (level 75)". Historical evidence is labelled with its age. |
| **EXACT** | A calculation proven optimal for the stated stock and methods | `achievable` when `solve = EXACT` | "Your stock takes you to level 82 (1,204 actions)". |
| **ACHIEVABLE** | A concrete, feasible plan that executes as written, but is not proven optimal | `achievable` when `solve = BOUNDED` | "Your stock takes you to *at least* level 80 (plan below)". |
| **OPTIMISTIC BOUND** | A best case that no plan is shown to reach | `bound` | Only as a range beside an achievable plan: "possibly up to level 81". **Never a plan, never a step list, never a target-reached claim, never the headline figure.** |
| **UNKNOWN** | Evidence missing or not qualified | `unknown`, null projections | "Can't tell: bank not current". **Never zero**, never omitted silently. |

**Rules:**
- `reachesTarget` is computed from `achievable` only, never from `bound`.
- When `achievable` is null because stock is unknown, the reply carries `unknown` entries, and `bound` is also null.
- An optimistic bound can only exist beside an achievable plan, and only as BOUNDED.
- Tier propagation: an intermediate produced in a plan takes the weakest tier of its inputs, so CONDITIONAL inputs make
  CONDITIONAL outputs. CONFIRMED projections never contain CONDITIONAL stock.

## 4. Resource-conservation invariants (checked on every reply)

For every projection and every item *i*, where *n_m* is a method's action count:

- **I1 Conservation.** `Σ_m inputQty(i,m)·n_m ≤ available_i + Σ_m outputQty(i,m)·n_m`. Nothing is used that was not owned or produced.
- **I2 Production order.** A produced item is consumed only after it is produced in the plan order (prefix-sum feasibility).
- **I3 Single allocation.** Each unit of owned stock is allocated to at most one method in at most one tier projection. Owned and
  produced quantities of the same item are reported separately (`available`, `produced`) and are never summed twice.
- **I4 Tools.** A tool is never consumed or allocated. `tool = AVAILABLE` requires CURRENT evidence; HISTORICAL_ONLY yields CONDITIONAL.
- **I5 Gating.** Each action of a method happens at or after the XP at which its level is reached in plan order, starting from
  `observed.xp`. Boosts are not assumed.
- **I6 XP accounting.** `achievable.xpTenths = observed + Σ xp_m·n_m`, in integer tenths with no rounding.
- **I7 Overlap.** `overlapNotSummed` and `MIXED_FORM_OVERLAP` apply per input item. A method is MIXED if any input is. Noted and
  unnoted forms are counted once.
- **I8 Bound validity.** `bound.xpTenths ≥ achievable.xpTenths` and `bound.actions ≤ achievable.actions` for a fixed target. EXACT
  implies `bound = achievable` (and `bound` is omitted).
- **I9 Cross-plan reservation.** When the goal network asks for several skills, stock reserved by one skill's achievable plan is
  removed from what the next skill sees, in the order requested. The same unit never counts for two skills.
- **I10 Method preservation.** Every valid method in the document stays usable. The solver may rank E3 methods lower (fewer XP per
  action) but never excludes them; once better stock runs out, they are used.

## 5. Solve

- **EXACT** applies when every input item feeds exactly one usable method and there are no chains. This is the v1 shape, and the
  existing stage-wise greedy is optimal there and is reused unchanged.
- **BOUNDED** applies otherwise:
  - *Achievable:* stage-wise greedy by level stage. At each stage, take the highest-XP usable method; contested stock goes to the method
    with the best XP per unit of the scarcest input; chains are expanded only where an intermediate is consumed later in the plan.
    The result is re-simulated step by step to verify I1–I6 before it is returned.
  - *Bound:* the LP relaxation of the same problem without gating (I5 relaxed, integrality relaxed), solved by a small dense
    simplex inside the engine with no new dependency.
  - If a numeric check fails, the reply is `error` with the failing invariant named. No figure is returned.

## 6. Qualification strategy

**Engine lane, red and green:**
1. **Golden byte-identity:** all methods/1, numeric/1 and numeric/2 replies (existing fixtures) are unchanged.
2. **Invariant checker:** an independent checker re-derives I1–I10 from each reply. It runs on every fixture and on every generated case.
3. **Brute-force oracle:** random small instances (≤ 4 methods, ≤ 3 items, stock ≤ 30, ≤ 2-step chains) are enumerated exhaustively.
   - EXACT must equal the oracle.
   - BOUNDED must give `achievable ≤ oracle ≤ bound`, which also proves the bound is never below an attainable result.
4. **Real-data cases:**
   - Herblore guam leaf is shared by unfinished potion, guam tar and mox paste.
   - A herb → unfinished → potion chain.
   - Firemaking E3 cases (blisterwood, ironwood, rosewood): methods/2 copies only; the v1 file is untouched.
   - Prayer with no tool.
5. **Evidence cases:**
   - historical-only stock: CONFIRMED lists those inputs under `unknown` (never zero), and CONDITIONAL is labelled with the capture age;
   - unknown stock gives `unknown`, with no zero and no bound.

**Goal-network parity:** the `NumericAuthority` port runs the same cases through `pf.NumericMain.reply`. The planner shows exactly
the classes in §3 and never renders `bound` as a plan.

**Independent qualification:** the lab lane (Feral, as for PF-L11) re-runs items 1–5 from source at the exact candidate. It adds
its own oracle instances, and verifies:
- frozen DS1 paths are unchanged (`git diff d929b8b -- research/pathfinder-engine` limited to new methods/2 files);
- the Firemaking v1 sha256 is unchanged.

**Activation:** HOLD; separate owner decision.

## 7. Data custody

There is one extractor: the goal network's Banked Experience tooling (BSD-2-Clause, notice retained). It emits candidate
methods/2 documents, and the engine pins each accepted document by sha256 and owns acceptance. No second extractor is written.
Restricted sources are never bundled.
