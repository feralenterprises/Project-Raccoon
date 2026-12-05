# NEXT receipt · engine lane

| Field | Value |
|---|---|
| Task | **PF-E03**: isolated numeric progression build, planning only (`engineering/queue@407d966`) |
| Lane / branch | Engine (Claude) / `dev/pathfinder-engine` |
| Base | `d9998dece8be4b9e5c3f6188483e7bce6a37f108` |
| **Tested candidate** | **`7429ca3818110a57dbdf4408bd9929670abd77e3`** |
| Hosted gate | [run 47496735963](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47496735963) at `7429ca3`: Temurin-11.0.33+10, `LC_ALL=C`, every step success |
| Entry point | `java -jar pathfinder-engine.jar numeric` with `pathfinder.numeric/1`; strict `pathfinder.engine.account/2` planning subset |
| Methods data | `engine/data/numeric/firemaking-owned-stock.json` SHA-256 `a62d511d8b5d0186e2ba968faf5920799755b2e044adaf45105bc2faf56b58dd` (four PF-K03 tuples @ `449426b`) |
| Unchanged | Catalog `f3f7a1e0…`, action model `d1e43ab3…`, goldens, `pathfinder.interface/1`, Planner, Ledger, Catalog, Interface; frozen DS1 candidate `d929b8b`; PF-L06 gate; other lanes, main, playtest |

## Change

**Contract.** [`engine/contract/numeric/ADDENDUM-PF-E03.md`](engine/contract/numeric/ADDENDUM-PF-E03.md) is the binding planning-only addendum:
- only (A) projections and (B) observed progress;
- part C (scene, slots, withdrawal steps, per-burn readiness, receipts, extra-burn instructions) deferred;
- grouped quantities only, no automation.

**Code**, all new (`XpTable.java`, `Numeric.java`) apart from one added command in `Main.java` and the data copy in `build.sh`:

- **Observed progress.** Comes only from evidence bounds: verified XP is exact; partial XP is a lower bound; a verified base level gives its XP range. Stale evidence is not used. Out-of-range values or inconsistent XP and level are CONFLICT and never complete. `remaining` carries only the supported bounds.
- **Projection.** Starts from the observed lower bound. The declared `FEWEST_ACTIONS` objective respects level gates and mixed stock, and returns grouped quantities, the projected XP and level, the maximum reachable, unusable and unused stock, and saturation at the cap.
  - Confirmed tier: current stock only.
  - Conditional tier: also historical captures, counting the larger of current and historical units of a type, never their sum, and listing the units relied on.
- **Stock and tools.** Noted stock is reported as owned but not counted. The reusable tinderbox has its own prerequisite status. Per-type shortage alternatives are listed as alternatives, each alone sufficient.
- **Reachability.** Mutually exclusive: `CONFLICT` > `OBSERVED_COMPLETE` > `UNKNOWN_PROGRESS` > `PREREQUISITE_MISSING` > `CONFIRMED_REACHABLE` > `CONDITIONAL_REACHABLE` > `UNKNOWN_COVERAGE` > `KNOWN_SHORTAGE`. Partial-progress detail is kept for the last five.
- **Never COMPLETE from a forecast.**

## Tests run (identical locally on OpenJDK 21 `--release 11` and hosted on Temurin 11)

`Pfe03NumericTests` **23/23**:
- XP table against reference thresholds and level boundaries;
- one XP short versus exact;
- cap: completion at the cap, `LIMIT` above it, saturation, CONFLICT above the cap;
- a forecast never completes;
- mixed-stock gating (61 normal logs to level 15, then oak);
- unusable gated stock;
- minimal per-type alternatives;
- missing, stale and contradictory evidence, level-only completion, INDETERMINATE and PARTIAL;
- noted stock;
- historical overlap not summed, and conditional reach;
- unknown coverage versus known shortage;
- missing, historical and present tool;
- no slot, scene or withdrawal dependency, and part-C fields refused;
- strict versions (interface/1 untouched);
- determinism;
- fewest burns equal to the **exhaustive minimum on 600 small-stock cases** (432 reachable, 86 using more than one type), on real and synthetic monotone methods;
- non-monotone method sets rejected.

**Mutations** (`engine/pf-e03/mutations.log`): **13/13 caught**. Twelve by a named check and one (removing the cap clamp) by the suite crashing.

**Unchanged suites:** 55 / 9 / 17 / 42 / 12 / 21 / 20 / 10 / 14. Guard G01 passes in public CI; G02 is UNAVAILABLE there and 98/98 privately (`engine/pf-e03/guard-private.log`). Adapter 21 and interface 7 are OK. The DS1 reference log is identical. Every plan/2 fixture output and every interface/1 example response is byte-identical to `d9998de`. The numeric examples replay byte-identically in a separate JVM (CI step).

Fixed in the test harness before green, with no planner change:
- the exhaustive reference used the gates before their alignment to real level thresholds;
- the exhaustive generator now draws most targets within reach, so that check doesn't pass trivially.

## Changed files

`.github/workflows/pathfinder-engine.yml` (numeric example replay step); under `research/pathfinder-engine/engine/`:
- `src/main/java/pf/{XpTable,Numeric}.java` (new) and `Main.java` (`numeric` command);
- `src/test/java/pf/Pfe03NumericTests.java` (new);
- `build.sh` (data copy, suite);
- `data/numeric/firemaking-owned-stock.json` (new);
- `contract/numeric/ADDENDUM-PF-E03.md` and `contract/numeric/examples/` (new);
- `pf-e03/*.log` (new).

## Rights

The only facts used are the four PF-K03 tuples (cleared research candidate), with BSD-2-Clause attribution to RuneLite and Quest Helper by reference, plus a project-authored implementation of the level formula. No held-catalog or restricted material, and no new dependencies. The catalog rights hold is unchanged.

## Not done

- No native observation and no part C.
- No acquisition routes, exact-tenths or count goals, or other skills.
- No promotion or integration.
- I have not evaluated my own candidate as qualification.

The open decisions P1–P3 are in the addendum, and the R1 decisions U1, U3–U5, U7 and U8 are carried.

## Next

**HOLD** for independent review and Laboratory validation of `7429ca3`.

Prior receipts: PF-E03-PREP-R1 [`d9998de`](https://github.com/feralenterprises/Project-Raccoon/blob/d9998dece8be4b9e5c3f6188483e7bce6a37f108/research/pathfinder-engine/NEXT-RECEIPT.md); PF-E02-R1 [`cf52707`](https://github.com/feralenterprises/Project-Raccoon/blob/cf527072725a63d2863ff771cd58bf7191c7610e/research/pathfinder-engine/NEXT-RECEIPT.md).
