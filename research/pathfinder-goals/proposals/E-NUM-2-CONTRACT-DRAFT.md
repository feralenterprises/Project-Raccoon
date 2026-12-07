# E-NUM-2 — numeric methods/2 contract draft (design only, for owner approval)

**Lane:** Claude, engine (`dev/pathfinder-engine`). **State:** design only. No engine code until the owner approves the contract.
This draft answers the five questions in [NUMERIC-MODEL-EXTENSIONS.md](NUMERIC-MODEL-EXTENSIONS.md) (E1 secondary inputs, E2 shared
inputs, E3 non-monotonic rewards, E4 optional tools, E5 recipe chains). It is filed on the goals branch so that nothing
under `research/pathfinder-engine/**`, which holds the frozen DS1 candidate `d929b8b`, is touched before approval.

Invariants:
- One numeric authority.
- `pathfinder.numeric-methods/1`, numeric/1 and numeric/2 stay byte-for-byte; methods/2 is opt-in, per document.
- No legitimate method is discarded: all 794 banked methods become expressible, not only the 462 that fit v1.
- Missing evidence is never zero.

## Decisions proposed

**Q1 — objective under shared inputs and chains.** Exact fewest-actions with shared stock, level gating and chains is an integer program, and the reply says which solve it used:
- `solve: "EXACT"` applies when every input item feeds exactly one usable method and there are no chains, which is the v1 shape. The existing stage-wise greedy is provably optimal there, and the v1 behaviour is unchanged.
- `solve: "BOUNDED"` applies otherwise. The engine returns a **feasible plan** (greedy by level stage: at each stage the highest-XP usable method, with shared stock allocated to the method with the best XP per unit of the scarcest input) plus an **optimistic bound** (LP relaxation without gating).
  - The reply carries `actions.feasible` and `actions.bound`. A single invented figure is never presented as exact.
  - The UI shows "at most N actions (could be as few as M)" only when M < N.
- Rejected: a silent heuristic reported as exact; any solver that needs a new runtime dependency.

**Q2 — evidence tiers under chains.** Separate solves.
- **CONFIRMED** uses current stock only.
- **CONDITIONAL** uses current plus qualified historical stock (numeric/2 `HISTORICAL`, `TIMED_BANK_CAPTURE`).
- An intermediate output takes the **weakest tier of its inputs** (taint propagation). Tiers never mix inside one projection, and the reply carries both, labelled.

**Q3 — overlap rule.** `overlapNotSummed` and `MIXED_FORM_OVERLAP` extend unchanged, **per input item**. A multi-input method is MIXED if any of its inputs is. An intermediate produced inside the plan never overlaps with owned stock of the same item: owned and produced quantities are reported separately and summed only where the item id and form match exactly.

**Q4 — Firemaking.** The qualified v1 document (4 methods, sha256 `a62d511d…58dd`) and the Firemaking qualification boundaries are untouched. The 16-log coverage, including the E3 cases (blisterwood, ironwood, rosewood), is a separate qualified decision for the Firemaking slice owner. methods/2 does not change Firemaking until that decision is made.

**Q5 — data custody.** One extractor. The goal network's Banked Experience tooling (BSD-2-Clause, notice retained) produces candidate methods/2 documents, with per-method provenance (upstream file, recipe id, commit). The engine **pins** each accepted document by sha256 and owns acceptance and validation. No second extractor is written.

## Shape (additions only)

```
methods/2 method: { id, level, xpTenths, inputs: [{item, quantity}], outputs: [{item, quantity}], tool: item | null,
                    provenance: { source, file, recipe, commit } }
reply (numeric/2 + methods/2): {
  ...numeric/2 fields unchanged...,
  solve: "EXACT" | "BOUNDED",
  tiers: { CONFIRMED: Projection, CONDITIONAL: Projection | null },
  Projection: { actions: { feasible, bound }, xpTenths, allocation: [{item, byMethod: {methodId: quantity}}],
                produced: [{item, quantity}], tool: AVAILABLE | HISTORICAL_ONLY | UNKNOWN | NOT_NEEDED }
}
```

## Acceptance (for the eventual implementation pass)

1. v1 documents and numeric/1 and numeric/2 replies are byte-identical (golden files).
2. Guam leaf is shared across unfinished potion, guam tar and mox paste, and is never allocated twice.
3. A chain (herb → unfinished → potion) counts the intermediate once; the produced quantity is separate from the owned quantity.
4. E3: at level 62 and above, the fewest-actions plan uses yew (202.5 XP) before blisterwood (96 XP) when both are owned. Blisterwood stays a valid, listed method and is used once yew stock runs out. It is never discarded.
5. With historical-only inputs, CONFIRMED shows 0 progress from them and CONDITIONAL is labelled. Missing evidence is never zero.
6. `BOUNDED` replies always satisfy `bound ≤ feasible`, and EXACT replies satisfy `bound = feasible`.
