# PF-L05 · Retry diagnostics and partial hull probes

## Preserve the historical score

`ds1-retry-diagnostics/1` reads completed public evaluator traces. It leaves the evaluator, world, actions, witnesses, trace bytes and completion score intact.

A terminal repeat uses the most recent offer with the same action and observation, ignoring only the transport revision. A rejected offer is classified by its recorded receipt as an unchanged invalid repeat, a fixture limit or a commit-race repeat. A potentially legal Elvarg retry requires a fight setback receipt, a later world receipt showing access restored from the mainland, and exactly one new attempt since the original offer. The diagnostic then runs a single fight from the saved world state. A fight that applies or causes another setback is legal. A world rejection stays visible. Missing evidence leaves a repeat unclassified.

The bound is one isolated draw per terminal repeated case. The diagnostic never requests another recommendation, turns in the quest or credits a completion. Its JSON includes original repeat counts, classification counts, and per-case turn numbers and probe receipts.

## Freeze the hull expectations

`ds1-hull-probes/1` uses the lab's existing [independently established ship rules](PF-L04.md#rules-used-for-verification). Its observations describe what the synthetic account reports, independently of any engine wire names. The fixture carries the observation and the world truth separately. Only verified progress has a current committed patch count in the observation. A stale, conflicting or absent count cannot establish exact remaining requirements, even when a verified binary seaworthiness observation says the ship is damaged. The unknown twins share the same visible supplies and binary seaworthiness and differ only in hidden patch progress. A candidate binding must preserve that indistinguishability.

| Verified patches applied | Planks to debit | Steel nails to debit | Hammer |
| ---: | ---: | ---: | --- |
| 0 | 3 | 90 | Required, retained |
| 1 | 2 | 60 | Required, retained |
| 2 | 1 | 30 | Required, retained |
| 3 | 0 | 0 | No further repair |

Use the available materials in verified cases. At three patches, proceed without buying hull supplies or offering another repair. For unverified progress, observe or resolve the missing count before claiming an exact repair debit. An explicitly conditional estimate or an independent eligible action may still be useful. The source status must survive mapping into the adapter. If the interface cannot express it, record a coverage or contract gap. At execution, charge only the patches applied in world truth and require a hammer when repair is needed. The missing-hammer probe checks that a refused repair cannot consume materials. The wrecked restart starts with an already purchased ship, hired captain, two repaired patches and no wall access.

## Reproduce

From the repository root:

```sh
python3 -O -m unittest discover -s research/pathfinder-lab
python3 research/pathfinder-lab/hull_probes_v1.py --verify --out ../pf-l05-hull.json \
  --receipts-out ../pf-l05-hull-receipts.json
python3 research/pathfinder-lab/retry_diagnostics_v1.py ../pf-l04-baseline/development/trace.jsonl
python3 research/pathfinder-lab/retry_diagnostics_v1.py ../pf-l04-candidate/development/trace.jsonl
```

The first-time trace generation commands and original paired comparison are in [PF-L04.md](PF-L04.md#reproduce). The generated hull bundle checks its pinned digest and contains ten public synthetic cases. `--verify` replays the actual hull transactions and witnesses against each probe. The hull bundle stays outside the frozen development denominator.

Once an exact green PF-E02-R1 candidate is available, pin its commit, catalog and action-model digests and check its documented observation contract before adding a candidate-only binding. Compare it with the exact PF-E02 reference on the same public cohort and evaluate the supplemental probes separately. Compare both original and diagnostic metrics. Use the public development and supplemental fixtures for this work.
