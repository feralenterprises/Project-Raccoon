# PAR-11 — XP Stash (Spoons' Stored Supplies) functional recovery

Branch `recovery/claude/par-11-xp-stash` from canonical playtest `095348b`. Donor: Burrow `67b7d84`, `Project-Burrow/src/main/java/thestonedturtle/bankedexperience` (embedded Banked Experience, BSD-2-Clause). Prior research reused, not repeated: AFK-088 v1 package (`afk/unverified`, `research/afk/masters/banked-xp/v1`) and the AFK-120 escalation, which named the exact seams fixed here. No overlap: no open PR or branch touched `panel/xpstash` (H1 Stored Supplies naming is already merged; #92 Bank Memory does not touch the engine). The route name, icon, layout and tabs of Spoons' Stored Supplies are unchanged.

## Audit (approved catalogue: Lane Inputs `C/xp-recipes.json`, 801 recipes, 12 skills)

| Area | Before | Finding | Now |
|---|---|---|---|
| Engine vs frozen reference | `XpEngine` ports `C/reference-xp.js` | 800/800 seeded scenarios matched the frozen engine, including its defects | 563 still identical; 237 differ, each classified as a PAR-11 correction (below) |
| Shared materials | Primaries counted from the original bank; secondaries from a separate copy, debited only with "limit" on and complete evidence | **Double counting**: e.g. 100 gold bars counted by gold jewellery (primary) *and* by sapphire jewellery (secondary): 5,500 XP from 100 bars with limit on. Catalogue has 7 such primary/secondary items (gold bar, silver bar, energy potions, pot of butter) and 43 shared secondaries | One material ledger: each method takes primaries and secondaries from what earlier methods left; nothing is counted twice; leftover stock is returned and never negative |
| Generated secondaries | Outputs only piped to a method that uses them as its primary | Spun wool (ball of wool) and similar outputs never reached methods needing them as a secondary | With "Include linked output items", an output no method takes as primary is credited once to the ledger, ordered before its consumers |
| Bank ↔ inventory | Selected sources summed | Saved bank + current inventory double-counts withdrawn items | Bank captured earlier than the inventory read is merged by maximum per item (Burrow `BankEvidence.combined()` rule); bank open (same moment) still adds |
| Source relevance | Seed vault included by default and never observed in PLAY | Every non-Farming estimate in PLAY was "partial", so "Limit by observed secondaries" could never apply | Seed vault counts only for Farming, potion storage only for Herblore |
| Potion storage | Missing | Donor `grabFromPotionStorage` default on | New "Potion storage" source (default on, Herblore only); reports unavailable until a producer observes it |
| Level gates | Verified level + explicit boost; unknown level → no gate (page note) | Correct for known levels; unknown level cannot be enforced | Unchanged behaviour, now a typed `levelUnknown` flag for every consumer; the page note remains |
| Invalidation | Page recalculates on every snapshot revision; scope change discards the page | No cached result exists | Asserted by test (10 logs → 3 logs: 400 → 120 XP) |
| Reuse | Package-private engine | Pathfinder/Bandit could not call it without copying arithmetic | `XpEngine` public typed API (`calculate`, `Result.total/leftover/entries/levelUnknown`, `Entry.method/runs/xp/free`, `Need.available`); one calculation |
| CI coverage | `XpEngineTests` and `XpStashLaneTests` were registered in no Gradle task | Never ran in CI or by `check` | Owner-run tasks registered (private catalogue); `ContractTests` still covers retained-bank semantics in `check` |

## Allocation order (owner decision requested)

Methods take stock in the existing processing order (methods fed by another method's output run after it; otherwise catalogue order). That order is deterministic but not an optimizer: with 100 gold bars and 40 sapphires, gold rings (processed first, because the sapphire method waits for gem cutting) take all bars, and sapphire rings then show "0 left" for gold bars. Ignoring a method frees its stock for the others. An alternative rule ("an item goes first to methods that need it as a secondary") would change allocation policy and is not implemented; AFK-088 C requires review for that.

## Tests (private catalogue, owner-run)

| Task | Result |
|---|---|
| `xpStashAllocationTests` | 21/21: shared primary/secondary, ignored method, conservation, generated secondary with cascade on/off and owned stock first, saved bank + inventory, bank open, source relevance (Firemaking, Farming, Herblore), level lock and boost, unknown level flag, invalidation. Red on the unchanged engine: 8/22. |
| `xpStashEngineTests` (+ `-PxpReference`) | 16/16: three frozen arithmetic vectors, semantics, 800-scenario differential (563 identical, 237 classified: 190 source relevance, 47 shared material with every non-sharing method unchanged and no negative stock) |
| `xpStashLaneTests` | 44/44 (Fletching 25,800 and Firemaking 51,600 vectors unchanged; the Fletching partial-source note correctly gone) |
| `xpStashConsumerCheck` | 1/1 from a different package through the public API |
| `xpStashNativeEvidence` | 36/36 PASS: Calc, Items, Options tabs × 225/263/280 px × 4 text scales |

## Remaining limitations

1. Seed vault, looting bag and potion storage have no live producer in this build; they read "unavailable" and keep Farming/Herblore estimates partial. Fossil chest (donor) has no container at all.
2. Allocation order as above; no optimizer.
3. Catalogue rows are the approved frozen rows; AFK-088 D items are not implemented: quest/access gates (Dwarf Cannon, Blast Furnace, Thorough cooking), burn rates, stochastic Prayer altars. Unknown stays unknown; no rates invented.
4. "Limit off" remains the donor's hypothetical estimate (secondaries do not cap XP); shortages now show the stock actually left for each method.
5. Tests need the private Lane Inputs, so they cannot run in public CI; CI compiles them and runs `ContractTests`.
6. Not native-accepted: rendering evidence is headless with an evidence fixture account.
