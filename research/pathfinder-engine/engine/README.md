# PF-01d (current head)

Start with [PF-01d.md](PF-01d.md). Laboratory interface: [contract/interface/INTERFACE.md](contract/interface/INTERFACE.md). New commands: `interface` (pathfinder.interface/1) and `action-model-sha`. `plan` and `receipt` are unchanged apart from UTF-8 output.

# FERAL-PF-ENGINE-003 | Readiness, feasibility and observed outcomes

ENGINE-003 builds on ENGINE-002 (`870a5ae1`). Start with [ENGINE-003.md](ENGINE-003.md) (verification receipt and handback) and [contract/SIM-CONTRACT.md](contract/SIM-CONTRACT.md) (simulator contract). Plan responses are now `pathfinder.engine.plan/2`: separate `readiness` (immediate action) and `feasibility` (full route), plus `derived` progression facts. `java -jar build/pathfinder-engine.jar receipt < request.json` checks one observed action receipt through `pf.Ledger`. The ENGINE-002 text below is kept as written; where it says READY requires a full route, plan/2 replaces that.

## ENGINE-002 baseline description

An isolated Java 11 planner for Dragon Slayer I completion and Bow of Faerdhinen ownership. Both goals are declarative in `data/catalog.json`. The planner and numeric ledger carry no goal-specific branches. A separate legacy input adapter translates Claude's DS1 account schema. The executable uses only the Java standard library.

## Run the prototype

From the extracted source directory with a JDK 11 on PATH, or with JAVA_HOME set to it:

```sh
./build.sh test
java -jar build/pathfinder-engine.jar catalog-sha
java -jar build/pathfinder-engine.jar plan quest:dragon-slayer-i < fixtures/unknown-membership-preferred.json
java -jar build/pathfinder-engine.jar plan item:bowfa < fixtures/bowfa-singer.json
python3 -O tools/test_adapter.py
./tools/bench.sh
```

The review package also contains a prebuilt JAR. A `READY` result identifies an eligible next action from the current frame. A `CHECKPOINT` asks for preparation, an explicit training or earning choice, or a contingent attempt. Subsequent rows are `FORECAST`, with costs and projected effects. `NEEDS_EVIDENCE`, `CONFLICT`, `UNSUPPORTED`, and `SEARCH_BUDGET` identify why the engine withheld a route. `COMPLETE` requires a verified goal predicate or a sufficient current lower bound, such as a Bowfa in a partially observed equipment container.

## Code map

| File | Responsibility |
|---|---|
| Catalog.java | Strict typed action, producer, goal and provenance validation |
| Snapshot.java | Immutable account-scoped evidence, quantities and preference gating. Session rejects foreign authority/account, older epochs and non-increasing revisions. |
| Planner.java | Goal-directed construction, ordered spending and reward projection, bounded alternative exploration and checked first action |
| LegacySnapshot.java | Read-side normalization for `pathfinder.account/1`. Retains unknown, partial, conflict and stale evidence. |
| Main.java | Side-effect-free command line via stdin with scope- and digest-tagged JSON response; `plan`, `receipt`, `catalog-sha` |
| Ledger.java | ENGINE-003 observed-outcome intake: receipts, attempt IDs, overdraw/duplicate protection, EVIDENCE_CHANGED |
| tools/compile_catalog.py | Deterministic normalization of the pinned DS1 facts plus authored Bowfa and support rows |
| src/test/java/pf | Migrated engine assertions, independent transition interpreter, modeled replay and benchmark |
| reference/Ds1Tests.java | Byte-for-byte original 56-case suite, kept separate from the engine runtime |
| tools/sim006_adapter.py | Strict, parallel-safe Python transport under normal and optimized execution |

See [the structural evaluation](STRUCTURAL-EVALUATION.md), [migration and evidence](MIGRATION.md), [Feral Labs contract](SIM-006.md), and [catalog provenance](data/PROVENANCE.md).

## Search policy

1. Check for contradictory observations before considering goal completion. Catalog progression rules describe permanent relationships separately from action gates. Quantities distinguish exact observed counts from known lower bounds. A positive partial stack can satisfy a threshold. A missing row becomes zero only for its complete evidence domain.
2. Work backward through goal predicates and action producers. Bind eligible member and account-type rules and player exclusions before attempting a producer. Visit shared prerequisites once when their projected state still suffices. Recursively obtain materials and check every cost against the current ordered forecast. Spend only after all gates are satisfied in the projection.
3. Retain a valid route while testing alternate producer commitments. If the first route fails, retry another requirement order and explore selected branch deviations. This recovers the shared-cash case where a cheap input consumes the only GP needed for a later fee. Rank by catalog effort, preference and GP tie-break. Ranking weights are synthetic. Default bounds are 2,400 expansions, depth 28, 96 projected actions and ten alternate trials. Known positive projections still require current observations before later steps can become ready. `alternatives` lists eligible candidate method IDs under account filters, with feasibility still subject to reported gates and resource state.
4. Replan from a new accepted frame rather than mutating the old one. Monotonic quest or stock projections cannot enter live observations through this API. `Session` checks the scope, authority, epoch and revision. An asynchronous caller must discard responses if either the request fence or selected goal has changed.

The search is bounded and can miss a route. The prototype does not prove global optimality. It does not contain a RuneLite client adapter, real-time observations, UI changes or gameplay actions. Combined Plugin Hub distribution size remains a future integration gate.
