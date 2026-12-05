# NEXT receipt · engine lane

| Field | Value |
|---|---|
| Task | **PF-E03-PREP-R1**: numeric contract **design revision only** (`engineering/queue@8bfe33c`) |
| Lane / branch | Engine (Claude) / `dev/pathfinder-engine` |
| Base | `d6510ae41bca1741f8e87daa97670bdecbd0a460` |
| Deliverable | [`engine/contract/numeric/PROPOSAL.md`](engine/contract/numeric/PROPOSAL.md) revision R1 (project-authored) and this receipt |
| Frozen | Candidate `d929b8b240188fc76df0287921bd1cfe5dacbef7` and `pathfinder.interface/1`: no Java, runtime, schema, test, golden, catalog, dependency or cross-lane change |
| Inputs read | Review `engineering/queue@037efab` (D1–D8, required corrections); PF-K06 `EVIDENCE.md` @ `eb2f9357057b8c5b98135dd120865c93e2ed1e27` (R02 `568a8c9`, RuneLite 1.13.8 `8397ec7`); prior proposal @ `d6510ae`; PF-K03 @ `449426b`; `INTERFACE.md` @ `d929b8b` |

## What R1 changes

1. **Evidence, units, goals and receipts.**
   - Observed integer client XP (`xpObserved`, unit `xp-client`) is kept separate from nominal XP tenths. The observed real (base) level is an independent authoritative fact; boosted level is never used.
   - Precision is declared, never assumed: `UNKNOWN` is the native default, `SYNTHETIC_FLOOR` is Laboratory-only and labelled, and `EXACT_TENTHS` is reserved. R0's `[10W, 10W+9]` interval is withdrawn as a native assumption.
   - Cap handling: saturating arithmetic, completion at the cap, `LIMIT` above it, and CONFLICT for out-of-range values. XP regression is fenced first, then classified as `EVIDENCE_CHANGED` or `CONFLICT`.
   - `remaining` carries only the bounds the evidence supports. A target the observation can't decide gets `optionalProgress`, conditional and labelled, never an endless evidence request.
   - Receipts keep observation and attribution apart: `MATCHES`, `EVIDENCE_CHANGED` (the XP observation is kept and no modifier is invented) or `CAPPED`.
   - Strict versions interface/2, account/2 and receipt/2; v1 stays byte-for-byte unchanged.
   - The first executable goals are whole XP and base level. Exact-tenths and count targets are design only.
2. **Owned-stock reachability and resources.**
   - Deterministic fewest burns (declared objective, action-ID tie-break) under level gates and mixed stock. Its optimality is an argument for the Laboratory to check, not a test result.
   - Stock classes: current inventory with a slot view, current bank, historical bank (estimate only), noted, unknown.
   - Reachability classes: `CONFIRMED_REACHABLE`, `CONDITIONAL_REACHABLE`, `PARTIAL_PROGRESS`, `KNOWN_SHORTAGE`, `UNKNOWN_COVERAGE`. `UNSUPPORTED` is used only for out-of-scope modes, and shortage alternatives are listed per log type.
   - Withdrawal is a manual checkpoint limited by observed free slots, with no double counting during transfers.
   - Reservations stay within each stock class, and reusable tools are never debited.
   - Spot confirmation is separate from materials readiness and is player-scoped, with an expiry and no server-legality claim. Banked-XP potential needs no tile. Nothing is automated.
3. **Traceability.**
   - 16 unexecuted synthetic design examples (X1–X16).
   - A disposition for every coordinator decision (D1–D8), every required correction (12) and every PF-K06 finding (14).
   - Independent Laboratory and native validation needs.
   - 8 remaining unresolved decisions (U1–U8).

One item is my own reasoning, flagged for validation rather than stated as fact: all four first-slice rewards are whole XP, so integer deltas allow per-burn attribution under any shift-consistent rounding.

## Verification

None claimed. This is a document-only pass, no example was executed, and there was no native observation. The changed paths are the proposal and this receipt.

## Rights

The proposal contains no held-catalog or restricted evaluator content. It cites PF-K03 (four level and XP-tenths tuples, item IDs) and PF-K06 anchors by reference, with BSD-2-Clause attribution preserved by reference. The rights hold is unchanged.

## Next

**HOLD** for coordinator review. PF-E03 implementation and PF-N01 remain gated. PF-L06 is BLOCKED on the custodian handoff.

Prior receipts: PF-E03-PREP [`d6510ae`](https://github.com/feralenterprises/Project-Raccoon/blob/d6510ae41bca1741f8e87daa97670bdecbd0a460/research/pathfinder-engine/NEXT-RECEIPT.md); PF-E02-R1 [`cf52707`](https://github.com/feralenterprises/Project-Raccoon/blob/cf527072725a63d2863ff771cd58bf7191c7610e/research/pathfinder-engine/NEXT-RECEIPT.md).
