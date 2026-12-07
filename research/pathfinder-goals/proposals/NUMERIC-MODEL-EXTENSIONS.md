# Proposal to the research engine owner: numeric methods model extensions

| | |
|---|---|
| **To** | Owner of the research engine numeric planner (`dev/pathfinder-engine`, `pf-e03`/`pf-e05`, held at `04fe81e`) |
| **From** | Pathfinder goal network (`dev/pathfinder-goals-r2`) |
| **Basis** | Owner R2 response, 2026-12-07, priority 3: *"Support secondary ingredients, shared inputs, non-monotonic rewards, optional tools and recipe chains. Do not discard legitimate training methods to accommodate the current model."* |
| **Status** | Proposal. Nothing in the engine, its contracts or the qualified Firemaking file is changed. Decisions, design and qualification belong to the engine owner. |

## Why

There must be one authoritative numeric progression engine. The goal network already defers to it for every skill it declares (`NumericAuthority`; parity 9/9 against `04fe81e`). The engine's `pathfinder.numeric-methods/1` model accepts methods that each consume **one unique item**, need **one reusable tool**, and whose **rewards never decrease** as the level gate rises.

The goal network's knowledge holds 794 legitimate banked methods (Banked Experience, BSD-2-Clause). Only 462 fit that model. The owner ruled out shrinking the knowledge to fit, so the model has to grow.

## The five extensions (with evidence from the data)

| # | Extension | Methods affected | Real example |
|---|---|---|---|
| E1 | **Secondary inputs per action**: a method consumes several items in fixed amounts | 300 | Herblore *Guam tar*: 1 guam leaf + 15 swamp tar per action; *unfinished potion*: herb + vial of water |
| E2 | **Shared inputs**: one item feeds several methods, so the plan must allocate stock between them | 59 | Herblore guam leaf feeds *Unfinished potion*, *Guam tar* and *Mox paste* |
| E3 | **Non-monotonic rewards**: a higher-level method can give less XP per action | 95 (3 in Firemaking) | Firemaking *Blisterwood logs* (lvl 62, 96 XP) < *Yew* (lvl 60, 202.5); *Ironwood* (80, 220.5) < *Magic* (75, 303.8); *Rosewood* (92, 268) < *Redwood* (90, 350) |
| E4 | **Optional tool**: many methods need no tool at all | all 12 banked skills | Prayer (bury/offer), Cooking, Farming |
| E5 | **Recipe chains**: one method's output is another's input | Herblore, Crafting, Fletching, Smithing… | herb → unfinished potion → finished potion |

## Proposed shape (opt-in `pathfinder.numeric-methods/2`; v1 stays byte-for-byte)

```json
{
  "schema": "pathfinder.numeric-methods/2",
  "skill": "herblore",
  "methods": [
    {
      "id": "hb:unf:guam", "level": 3, "xpTenths": 0,
      "inputs": [{"item": "item:249", "quantity": 1}, {"item": "item:227", "quantity": 1}],
      "outputs": [{"item": "item:91", "quantity": 1}],
      "tool": null
    },
    {
      "id": "hb:attack", "level": 3, "xpTenths": 250,
      "inputs": [{"item": "item:91", "quantity": 1}, {"item": "item:221", "quantity": 1}],
      "outputs": [{"item": "item:121", "quantity": 1}],
      "tool": null
    }
  ]
}
```

- **E1** `inputs[]` with integer quantities. The current single-item method is the one-element case.
- **E2** No uniqueness rule on input items. The planner allocates stock across methods.
- **E3** No monotonicity rule on rewards. The objective stays `FEWEST_ACTIONS`: at each level stage, the best usable method may be a lower-level one.
- **E4** `tool` nullable. A required tool keeps today's AVAILABLE / HISTORICAL_ONLY / UNKNOWN semantics.
- **E5** `outputs[]`. A chain's intermediate products count as stock for later methods within one plan; they are never double-counted with owned stock of the same item.

## Questions for the engine owner (the decisions are theirs)

1. **Objective under E2/E3.** Is exact fewest-actions with shared inputs a small integer program per plan, or would the owner accept a documented greedy-by-stage heuristic with a proven bound? The reply must state which.
2. **Evidence tiers under chains.** Intermediates made from conditional (historical) stock must stay conditional. Do confirmed and conditional chains need separate solves?
3. **Overlap rule (numeric/2).** `overlapNotSummed` and `MIXED_FORM_OVERLAP` apply per item. Confirm they extend unchanged to every input of a multi-input method.
4. **Firemaking.** The qualified v1 file (4 methods, sha256 `a62d511d…58dd`) stays untouched. Any wider Firemaking coverage (16 log types here, including the E3 cases) is a separate, qualified decision.
5. **Data custody.** Should the goal network export its Banked Experience–derived methods as v2 documents (provenance per method: source file, recipe id, BSD-2 notice), or does the engine own extraction from the same upstream?

## What the goal network does meanwhile

- It defers to the authority for every declared skill.
- Everything else is labelled `PROVISIONAL`, and every method stays listed: no method is discarded.
- When the authority declares a skill, the planner switches automatically (`declaredSkills()`); no planner change is needed.
