# PF-E02-R1 development cross-check (not qualifying)

The engine lane ran this on the Laboratory's public PF-L04 bindings: `dev/pathfinder-lab@a11d08660e17ab8cc27a5a821cb28c97ee54d844`, read-only. It used the Laboratory's `evaluate.py`, `world.py`, `e02_compat.py` (observation, translation and the run binding) and `e02_probes.py`, all unchanged. The runner is `run_r1_probes.py`. Its only edits are re-pinning the interface codec to the candidate's action model, and, in arm B only, adding an observation of `state:ds1:hull-patches` read from the world's repair count. The Laboratory's PF-L05 decides the real observation semantics; qualification is independent.

Suite (SHA-256 `ef3c71cf…`): the two public PF-L04 probes plus four public development cases (`f2p-sawmill-order`, `two-repairs-already-done`, `fight-recovery-wall`, `fight-recovery-repair`). Runtime: OpenJDK 21 running Java 11 bytecode.

| Engine | Arm | One patch left | Already wrecked, no wall | F2P sawmill order | Two repairs done | Fight recovery (wall / repair) |
|---|---|---|---|---|---|---|
| PF-E02 `e019476` | A: PF-L04 observation | deadlock (mining loop) | complete | complete | deadlock (background quest) | complete / complete |
| PF-E02 `e019476` | B: + hull progress | deadlock (mining loop) | complete | complete | deadlock (background quest) | complete / complete |
| PF-E02-R1 candidate | A: PF-L04 observation | withheld: observe hull progress | withheld | withheld | withheld | complete / complete |
| PF-E02-R1 candidate | B: + hull progress | **complete, 0 acquisitions** | complete | complete | **complete** | complete / complete |

False COMPLETE 0 and false READY 0 in every arm. `e019476` makes 2 invalid actions in both arms; the candidate makes none.

Compatibility consequence, for the Laboratory owner:

- **Withheld under binary seaworthiness.** With only binary seaworthiness observed, the candidate withholds recommendations once a bought ship is unseaworthy, because the hull could be at 0, 1 or 2 patches. This is the required "unknown stays unresolved" behaviour. `e019476` completed two of these cases only by assuming three patches were missing. An observed `state:ds1:seaworthy = 1` is still read as three patches (declared equivalence), so arm A still completes both fight-recovery cases.
- **Sail ledger mismatch.** `ledger_mismatch` 4 in arm B is entirely `ds1:sail`: the candidate books the crash as `state:ds1:hull-patches: 3`, while the PF-L04 run binding records it as `state:ds1:seaworthy: 1`. It is a state transition, not a material debit.

Observation request: report `state:ds1:hull-patches` as the count of hull patches currently applied (0–3; 0 after the crash), or omit it when unknown or stale. Values above 3, or a value contradicting an observed `state:ds1:seaworthy`, are reported by the engine as CONFLICT.
