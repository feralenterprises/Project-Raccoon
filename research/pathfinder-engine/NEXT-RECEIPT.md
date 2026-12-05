# NEXT receipt · engine lane

| Field | Value |
|---|---|
| Task | **PF-E03-PREP**: numeric target and owned-stock batching contract, **design only** (`engineering/queue@1ef6d42`) |
| Lane / branch | Engine (Claude) / `dev/pathfinder-engine` |
| Base | `cf527072725a63d2863ff771cd58bf7191c7610e` |
| Deliverable | [`engine/contract/numeric/PROPOSAL.md`](engine/contract/numeric/PROPOSAL.md) (project-authored) and this receipt |
| Frozen | Candidate `d929b8b240188fc76df0287921bd1cfe5dacbef7` and `pathfinder.interface/1` behaviour: no Java, runtime, schema, catalog, golden, interface, test, dependency or cross-lane change |
| Inputs read | `INTERFACE.md` @ `d929b8b`; knowledge `COMPATIBILITY.md` @ `6015d744c26a10df0f09999e6b15b0dcd84edc45`; PF-K03 `facts.json`/`README.md` @ `449426b315dfdcb9c66935e7992a12bf811f8339` (cited, not copied; attribution kept by reference) |

## Contents of the proposal

1. **Generic numeric targets** (proposed `pathfinder.interface/2`, mode `NUMERIC`).
   - Targets: skill XP or level, and exact amount thresholds.
   - Integer units, with XP in tenths.
   - Whole-XP observations read as tenths intervals, with levels derived only from a proven lower bound.
   - Explicit bounds, a threshold-inside-interval case that needs evidence, and goal completion **only from observation**.
2. **Owned-stock batching.**
   - Reusable tools are never consumed.
   - Readiness depends on action-local container evidence, inventory capacity and a scene witness.
   - No acquisition routing, so a shortfall is reported with exact intervals.
   - Per-step reservations conserve shared stock across the route.
   - Deterministic replanning covers partial batches, external changes, unknown, stale and conflict states, and mid-route level-ups.
   - Firemaking normal, oak, willow and maple is the only example.
3. **Receipt semantics.** Actual units, exact debits, interval-consistent XP, above-nominal gains marked EVIDENCE_CHANGED, and duplicates as in v1.
4. **Twelve synthetic examples** (X1–X12), labelled **unexecuted design examples**, each giving only the boundary an implementation must respect. They are not Laboratory fixtures and state no oracle outcomes.
5. **Eight unresolved decisions** (D1–D8): choice policy, interface version, XP modifiers, incidental consumption, whole-XP precision, scene witness, bank withdrawal, existing whole-XP thresholds. Plus independent validation needs and acceptance boundaries for a future PF-E03.

## Verification

None claimed. This is a document-only pass, and no example was executed. The only new file besides this receipt is the proposal under `engine/contract/numeric/`.

## Rights

The proposal contains no held-catalog content. It uses only the four PF-K03 level and XP-tenths tuples, item IDs 1511/1521/1519/1517/590, and the standard experience table by reference. The catalog rights hold and the existing public-history review are unchanged.

## Next

**HOLD** for coordinator review. PF-E03 implementation remains gated on DS1 qualification (PF-L06 blocked on custodian handoff) and on contract approval.

Prior receipt (PF-E02-R1, candidate `d929b8b`): [`cf52707`](https://github.com/feralenterprises/Project-Raccoon/blob/cf527072725a63d2863ff771cd58bf7191c7610e/research/pathfinder-engine/NEXT-RECEIPT.md).
