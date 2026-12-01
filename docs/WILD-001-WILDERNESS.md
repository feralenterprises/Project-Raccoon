# WILD-001 — Wilderness safety and risk intelligence: implementation and owner decision package

Source of decisions: `afk/queue` `research/afk/decisions/OUTFITTER-2026-11-30.md`. The register is AFK-065: settled at line 21, open at line 43. Feature ID (`research/afk/FEATURE-INDEX.md`): W8C4J Wilderness / Never Risk.

The related research tasks have no receipts yet:
- AFK-102: death loss mechanics.
- AFK-103: Never Risk fixtures.
- AFK-106.

They are queued, so nothing here repeats or replaces them. Where they could change a rule, this document says so.

Base: BIB-003 integration head `e88725b` (PR #45). Nothing in BIB-003 or its checkpoints is changed.

## What is implemented (settled owner decisions only)

| Settled decision | Implementation | Checkpoint |
|---|---|---|
| Never Risk is account-wide and absolute, across all Wilderness activities, gear, inventory, switches and objectives | Covered items are removed from bank, inventory and worn evidence before any Wilderness plan, so no objective, switch or inventory slot can choose them. `NeverRisk.exclude` and `BurrowCombatAdvisor.wildernessPlanningEvidence` do this. Tested for DPS, Balanced, Defensive, hybrid switches and inventory. | WILD-001.1 |
| Never Risk cannot be bypassed by anticipated protection | The conflict check runs first and does not depend on the budget, Protect Item, kept slots or scenario. It is tested with an unlimited budget. | 001.1, 001.2 |
| A new account starts empty (unless migrated) | `wilderness_risk_<account>` does not exist until the account saves. An empty list is reported as empty. | 001.1 |
| Unknown is never safe | An unread or damaged Never Risk file means the list is **unknown**, not empty. While it is unknown, Wilderness planning refuses the evidence (`IllegalStateException`) and the check reads "Risk unknown". | 001.1 |
| Conflicting custom setups are flagged, not changed | Under Wilderness rules, the saved-setup card shows a read-only check. The check names the Never Risk items (switches included), stale items and the loss estimate. Nothing is saved, removed or replaced. | 001.1, 001.2 |
| The GP budget is estimated loss, not carried value | `WildernessLoss` estimates the GP lost in each death scenario. It never uses the total carried value, except in the skulled, no-prayer scenario, where that is the actual loss. | 001.2 |
| Unknowns are handled conservatively | Any of these makes the highest loss unknown, so the setup is never "Within budget": a missing price, an untradeable item, an unread tradeable flag, or an unverified death outcome. The lower bound stays valid, so a setup can still be proven over budget. | 001.2 |
| Non-Wilderness behaviour is unaffected | No check appears for saved setups at normal bosses, and standard-rules planning never sees Never Risk. Tested in `WildernessParityTests.wildernessChecks` and the existing BIB suites. | 001.1 |
| Wilderness Best in Bank stays off | It is unchanged (`wildernessBlocked`) and remains off until the conditions in D9 are met. | — |

### Death mechanics used, and only these

The engine uses the shared `WildernessDeathRisk.Scenario` set (donor port) and nothing else.

Kept items:
- Unskulled: the 3 most valuable items are kept.
- Skulled: 0 items are kept.
- Protect Item: 1 more item is kept.

The five scenarios:

| Scenario | Kept |
|---|---|
| Killed by boss | 3 |
| PKed, not skulled | 3 |
| PKed, not skulled, Protect Item | 4 |
| PKed, skulled, Protect Item | 1 |
| PKed, skulled, no prayer | 0 |

Everything else is treated as uncertain. It is bounded, never assumed:

| Uncertainty | Treatment |
|---|---|
| Whether one unit of a stack can fill a kept slot | Unverified. The highest-loss bound lets only single items be kept; the lowest-loss bound lets any unit be kept. |
| Price | Each price is a range `[low, high]`. The engine keeps the most valuable items as the game values them, and the range brackets that value. |
| Untradeable, degrading, charged or transforming items, and items whose tradeable flag is unread | Their death outcome is unverified, so the highest loss is unknown. They are left out of the lower bound, because an always-kept item must not raise it. |

Bounds for kept count `k`:
- `high = Σ qty·high − top_k(low over single units)`
- `low = max(0, Σ qty·low − top_k(high over all units))`

`low` is computed over verified, priced items only.

Both bounds are proven to contain the true loss under every allowed reading:
- the true kept value is at least the `k` best lows among the items that are surely keepable;
- the kept verified value is at most the `k` best highs.

### Verdict

The verdict is the most severe that applies, in this order:

1. **Never Risk item in this setup.**
2. **Over your GP-loss budget**: some counted scenario's *lowest* loss is above the budget.
3. **Risk unknown: not treated as safe**: any of these:
   - the Never Risk list is unread;
   - an item is unknown;
   - no scenario is counted;
   - the range straddles the budget.
4. **No GP-loss budget set.** There is no default.
5. **Within your GP-loss budget**: every counted scenario's *highest* loss is at or below the budget. Equal to the budget counts as within.

### Independent fixtures

`docs/wild-001/risk_fixtures.py` simulates the keep rule by brute force: over a grid of true prices and both stack readings, it reports the true minimum and maximum loss. It does not reuse the Java formula.

`WildernessLossTest` asserts the following:
- F1 (point prices) and F2 (stack ambiguity) are exact;
- for F3 (price ranges), the engine's range contains the true range.

| Fixture | Boss | PKed | PKed + Protect Item | Skulled + Protect Item | Skulled |
|---|---|---|---|---|---|
| F1: five singles and two stacks, 7,490,000 carried | 490,000 | 490,000 | 190,000 | 2,490,000 | 7,490,000 |
| F2: 100,000 single and 10 × 200,000 stack | 1.5M–2.0M | 1.5M–2.0M | 1.3M–2.0M | 1.9M–2.0M | 2,100,000 |
| F3: price ranges (true range) | 50k–60k | 50k–60k | 0 | 1.35M–1.56M | 2.35M–2.66M |

The F3 bounds are wider than the true range. That is the price of soundness without a verified valuation model; see D5.

## Secondary objectives

| Objective | Result |
|---|---|
| Stale or unavailable items in saved setups | Under Wilderness rules, the check lists setup items the account no longer has in its bank, inventory or worn items, or has fewer of ("have N of M"). It does this only when that evidence is read; nothing is reported missing on a guess. Outside the Wilderness, stale items are still checked by Best in Bank's ownership check. Showing them on the normal saved-setup card is D7. |
| Independent numerical fixtures | Above. |
| Account isolation | Lists and budgets are stored per account. One account's list and budget never apply to another account, including within one advisor instance. |
| Evidence invalidation | The check is recomputed from each snapshot. When a price disappears the setup reads unknown; when the price arrives it is restored. Prices and tradeable flags are never persisted, so a restored, not-yet-live snapshot is unknown. |
| Equipment transitions | Adding one item as a switch moves the same setup from within budget to over budget. Switches are part of the carried set. |
| Budget boundaries | Equal is within, one GP over is over, a straddling range is unknown, and an unset budget is "no budget". |

## Open owner decisions

None of these is invented in code. Each one is isolated behind a single seam, so deciding it is a small change.

| # | Decision | Current conservative behaviour | Seam |
|---|---|---|---|
| D1 | **Where the Never Risk list and the GP budget are edited** (AFK-065 line 43: control placement) | Storage and API exist: `CombatAdvisor.setNeverRisk` and `setRiskBudget`. There is no editor, because a new control would be an unapproved UI change. Until D1 is made, every account's list is empty and its budget unset, so every check reads "No GP-loss budget set" or "Risk unknown". | `CombatAdvisor` |
| D2 | **Budget scope, default and migration** | Scope is per account, with no default. Nothing is migrated: donor `WildernessDeathRisk.DEFAULT_BUDGET` (100,000 per item) is a different, per-item measure and is not used. | `wilderness_risk_<account>` |
| D3 | **Variant identity** | A chosen item also covers every variant RuneLite groups with it (`ItemVariationMapping`): charges, ornament kits, (l)/(u) forms. This may cover more than the owner intended; it never covers less. | `NeverRisk.covers` |
| D4 | **Which scenarios count, and whether a planned skull status may drop the skulled ones** | All five count. Because the skulled, no-prayer scenario loses everything, the budget is effectively total carried value until D4 is decided. Each scenario's own estimate is still shown. A test shows that counting only unskulled scenarios is a one-line change, and that Protect Item still cannot lower the verdict. | `WildernessChecks.COUNTED` |
| D5 | **Price uncertainty margin** | The RuneLite guide price is used as a point price. A missing price is unknown. The engine already accepts ranges. | `WildernessChecks.lossItems` |
| D6 | **Verified fates for untradeable, charged and transforming items** (AFK-102) | They are unknown, so most real Wilderness setups (fire cape, defenders, degradables) read "Risk unknown" with a valid lower bound. The donor's native death-keep capture pipeline (`deathkeep`) exists in the port but is not wired in R02. Wiring it is the evidence route. | `Fate.UNVERIFIED` |
| D7 | **Stale-item display outside the Wilderness** | Not shown there; Best in Bank's ownership check covers it. | `OutfitPanel.customSetups` |
| D8 | **Stack protection semantics** (AFK-102) | Treated as a range. | `WildernessLoss.estimate` |
| D9 | **Conditions for enabling Wilderness Best in Bank** | It stays off. Proposed conditions: D1 decided, D6 wired for kept/lost fates, AFK-102 receipt, and a Never-Risk-excluded plan that is re-checked by `WildernessChecks` before it is shown. | `BurrowCombatAdvisor.bestInBank` |
| D10 | **Manual override behaviour** (AFK-065 line 43) | There is none. The check only reports, and Never Risk cannot be overridden. | — |

## Known limits

- **The tradeable flag is read from the cache in PLAY only** (`R02PlaytestPlugin.describe`). Fixture and demo items have no flag, so they read unknown.
- **No skull, Protect Item or Wilderness-level observation.** Scenarios are hypothetical, as listed.
- **The ordering of kept items assumes the game ranks by value.** The bounds cover any ordering for items with priced ranges, but not a rule that keeps a specific item regardless of value. That case is D6.
- **Native acceptance needs D1.** Without an editor, an owner can see the check and its "No budget" or "Unknown" readings, but cannot set a list or budget in the client.
