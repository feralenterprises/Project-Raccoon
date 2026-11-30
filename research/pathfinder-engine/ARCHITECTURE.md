# ADR · Pathfinder planning and outcome authority

**Decision for development.** Continue from the generic ENGINE-003 planner in isolated development. Keep the DS1 prototype and Burrow as comparison sources and retain the existing v0.2 Laboratory scenario contract. Research B covers eventual adoption and production integration.

## Interfaces

| Boundary | Contract |
| --- | --- |
| Account authority | Native RuneLite observations go through `NativeAccountIntelligence`, the host `AccountIntelligence` projection and `LiveSnapshots` into immutable `FixtureSnapshot`. Use that shared snapshot and its existing plain Java adapters. |
| Planning input | Immutable account key, epoch, binding generation and revision; membership entitlement and current world separately; evidence cells with freshness, source and container coverage; one typed GOAL or DISCOVERY request, preferences, knowledge hash, search budget. Cache by the full set and discard results when the fence no longer matches. |
| Planning output | Echo the input fence. Return immediate readiness and full-route feasibility separately, with first action, ranked alternatives, resource/time/risk trade-offs, provenance, missing evidence and cut-off reason. Outcomes are labeled as guaranteed, conditional, probabilistic, estimated or unknown. |
| Domain services | Reuse shared quest/diary status, current and retained container evidence, XP and skill calculations, resource and recipe budgets, and combat eligibility. Outfitter supplies approved combat capabilities through read-only queries. Pathfinder supplies acquisition and progression routes. Resolve dependencies with IDs and cycle checks. |
| State and outcomes | Only scoped observations change actual account facts. Route forecasts use a temporary ledger and cannot unlock, award or debit the account. Independently observed action receipts are idempotent and fenced by authority, account, epoch and revision. |
| Presentation | Keep `ProgressionPanels.registrations`, `PathfinderPanels.registration`, `PathfinderPanel.onSnapshot`, typed `RouteRequest.Param.MILESTONE`, Back, focus, and the existing compact route context. Project results through `PathfinderModel`. Where authorized later, `HomeModel` consumes the same read-only opportunities. The native full-map pop-out is explicitly deferred at canonical head. The approved map design is its future acceptance reference. |

`FixtureSnapshot.scope()`, `generation()` and `revision()` form the host fence. Use `verifiedQuest` only for current quest truth and retain typed stale/raw observations separately. Project verified QP independently of quest-list coverage. An incomplete bank permits verified positive holdings from appropriate sources and leaves missing quantities unknown. Establish native authoritative membership, world, DS1 stage, coins and price mappings field by field. GIM and UIM need explicit capability evidence. The host adapter must preserve distinctions across snapshot and engine schemas and must never fill gaps from game state assumptions. See `docs/P1.1-ACCOUNT-INTELLIGENCE.md` and the private ENGINE-003 SIM contract.

## Planning rules

Index data-defined producers and prerequisites. Build a feasible ordered route and validate every prefix against a projected consumable ledger. Use bounded improvement for shared resources and competing paths. Expansion and time limits yield an explicit incomplete search and leave verified local actions available. Keep search in a coalescing bounded worker, reduce avoidable work during gameplay, and replan on material evidence, goal, preferences or knowledge changes. Publication of late results requires the same full fence. Stable determinism comes from the same immutable inputs, knowledge and deterministic node cap. Timeouts stay distinguishable.

GOAL moves toward a requested target, including named blockers and next evidence to obtain. DISCOVERY uses the same eligibility and planning services to offer Ready Now and Worth Working Toward. Completed goals never appear as next actions. Prefer evidence recovery over filler when the current facts support no offer. Users can retain an eligible slower method. Data defines new goals, prerequisites, variants, grants and costs. The generic search has no per-goal branch.

## Known seams at the baseline

ENGINE-003 supports a narrow GOAL CLI. DISCOVERY, numeric goal shape, coverage for other skills, broad normalized alternatives and planner-to-UI wiring are backlog work. ENGINE-003's research intake retains unbounded attempt IDs, aggregates inventory/bank/equipment debits, and uses simplified observed market costs and incidental consumables. Live integration needs per-location balances and bounded receipt lifetime consistent with idempotency. Keep release eligibility, catalog rights, native semantics and runtime performance as explicit evidence gates.
