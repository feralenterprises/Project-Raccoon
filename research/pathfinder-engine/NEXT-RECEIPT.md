# NEXT receipt · engine lane

| Field | Value |
|---|---|
| Task | **PF-E05**: opt-in `numeric/2` timed-bank admission and historical estimate (`engineering/queue@f5dbf93`; design PF-K09 option B `dev/pathfinder-knowledge@2c4c194`) |
| Lane / branch | Engine (Claude) / `dev/pathfinder-engine` |
| Base | `ef6cdf6f59a09604e27e4d489ed80568f16d473f`, the receipt-only successor of packaging candidate `143c6ab` |
| Red | `aebad632`: regressions only. 40 of 42 checks fail on the base ([log](engine/pf-e05/red.log)); the 2 that pass are retained `numeric/1` refusal and determinism |
| **Tested candidate** | **`96f759cc026a326a003ac77d738854762fc55251`** |
| Hosted gate | [run 47504346686](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47504346686), Temurin-11.0.33+10, `LC_ALL=C`, every step success |
| Numeric-only artifact (hosted, not uploaded) | `pathfinder-numeric.jar` SHA-256 `e8e4c5bb686bfa3e8f04ad1e1d884f8b4714650d159e88b0c1e5f7d201204b79`. Same 17 allowlisted entries, `java.base` only. The digest differs from `143c6ab` because the `Numeric` class changed |
| Frozen and unchanged | `numeric/1` and `account/2` behaviour and bytes; `pathfinder.interface/1`; DS1 catalog `f3f7a1e0…`; action model `d1e43ab3…`; methods `a62d511d…`; PF-L08's pinned source `143c6ab`; lab fixtures; other lanes; R02; main; playtest |

## Changed paths

- `engine/src/main/java/pf/Numeric.java`: the `numeric/2` branch, `stock2`, the overlap/mixed-form step and the schema-aware errors.
- `engine/src/test/java/pf/Pfe05NumericV2Tests.java` (new) and `engine/build.sh` (one registration line).
- `engine/contract/numeric/ADDENDUM-PF-E05.md` (new) and `engine/contract/numeric/v2/examples/` (4 request/response pairs).
- `engine/contract/numeric/PACKAGING.md` (one note).
- `engine/tools/verify_numeric_package.sh` (now also replays the `numeric/2` examples).
- `engine/pf-e05/` (red, green and verification logs).

## Semantics, as bound by the dispatch ([addendum](engine/contract/numeric/ADDENDUM-PF-E05.md))

- **Opt-in and admission.**
  - Opt-in is by `schema: pathfinder.numeric/2` with `account.schema: pathfinder.engine.account/3`. Errors carry the `numeric/2` schema.
  - Containers are an optional CURRENT inventory and an optional HISTORICAL bank whose `provenance` is exactly `{kind: TIMED_BANK_CAPTURE, capturedAtUtc, origin}`. The time is a strict ISO-8601 UTC instant, echoed verbatim. The origin is `ACCEPTED_HOST_CAPTURE` or `SAME_ACCOUNT_STORE_RESTORE`.
  - `MALFORMED`: no `capturedRevision`, current bank, historical inventory, other containers, unknown fields or duplicate keys. Mismatched version pairs are `SCHEMA`.
- **Trust boundary.** The engine reads no wall clock and applies no TTL; the host owns trust.
- **Bank is never current.**
  - It never confirms stock, tool availability, shortage or completion.
  - `KNOWN_SHORTAGE` and `PREREQUISITE_MISSING` cannot occur.
  - A tool absent from the inventory is `UNKNOWN`, and a historical tinderbox is at most `HISTORICAL_ONLY` (so at most `CONDITIONAL_REACHABLE`).
- **Overlap and forms.**
  - The same unnoted item in both sources counts at its maximum, never the sum.
  - Noted units of the same base item on either side exclude that item's whole historical group, listed as `MIXED_FORM_OVERLAP`.
  - Historical noted units are reported separately from current `notedOwned` and are never summed with them.
- **Output.**
  - The planner, objective, method data, same-kind completion, conflict and cap rules are reused unchanged.
  - The conditional tier is labelled `CONDITIONAL_ESTIMATE`.
  - The original time and origin are reported in `stock.historicalSource`.

## Tests actually run (identical locally on OpenJDK 21 `--release 11` and hosted on Temurin 11)

- **`Pfe05NumericV2Tests` 42/42:**
  - PF-K09 vectors V1–V7, plus V1b (no tool proof), V1c (`numeric/1` still refuses the timed bank), V3b (either-side notes, non-overlapping historical notes) and V7b (complete empty bank is not a shortage);
  - 12 invalid times;
  - 12 admission errors, plus missing provenance or origin and the version pairing;
  - historical and noted-historical tool;
  - same-kind completion and conflict;
  - cap surplus;
  - estimate labelling;
  - determinism.
- **Existing suites, all green:** Engine 55, structural 9, planner 17, ledger 42, PF-01 12, PF-01d interface 21, route 20 and guard, PF-E02 10, PF-E02-R1 14, PF-E03 23, PF-E03-R1 23. Also the catalog and action-model digests, the numeric/1 examples, adapter and interface conformance, and DS1 reference 56/56 identical to the recorded log.
- **Package verification** ([log](engine/pf-e05/verify-numeric-package.log)):
  - allowlist equality, `java.base` only, exclusion scan;
  - 7 examples (3 `numeric/1`, 4 `numeric/2`) where the artifact equals the legacy entry point and the committed responses;
  - error exits;
  - **the 244-request `numeric/1` corpus is byte-identical to accepted `1937d52`**. Output hash `1e36e49a…`, unchanged from PF-E04-PREP.
- **Local only:** the 5 v1 interface examples are byte-identical to `1937d52`, and G02 run privately is 98/98.
- **Development check, not qualification.** The public PF-L07 scripts (`492340a`) against the new artifact give 3291/3291, trace `5a85021a…` (the same as the accepted pass), and 44/44 directed probe checks.

## Not tested (native obligations)

These are unexecuted host obligations, not engine tests:
- account custody across sign-out, A→B→A account switches and hops;
- world and mode at capture;
- clock discontinuities and future times;
- restore authenticity;
- stale asynchronous results.

No host adapter, shared contract, R02 change, new catalog, binary or release.

**HOLD** for separate independent evaluation. PF-L08 stays pinned to `143c6ab` and is unaffected.
