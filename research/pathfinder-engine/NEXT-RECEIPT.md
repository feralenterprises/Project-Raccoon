# NEXT receipt · engine lane

| Field | Value |
|---|---|
| Task | **PF-E05-R1**: narrow UTC correction (`engineering/queue@63bd942`; binding pre-scoring decision `a7e1ed48`; PF-L09 wire FAIL on `96f759c`) |
| Lane / branch | Engine (Claude) / `dev/pathfinder-engine` |
| Base | `136b8f26495554411ed771dc11368b714a05ec59` |
| Red | `41505c87`: tests only. 4 admission checks fail on the base; the 19 refusal checks already pass ([log](engine/pf-e05/r1-red.log)) |
| **Tested candidate** | **`96f3919c1443e4b0f304d54ac2a474c973d204ec`** |
| Hosted gate | [run 47524604049](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47524604049), Temurin-11.0.33+10, `LC_ALL=C`, every step success |
| Numeric-only artifact (hosted, not uploaded) | `pathfinder-numeric.jar` SHA-256 `717e19afce9105d71cc37d20be2b1362c386e25c84588e307a879319552c090c`. Same 17 allowlisted entries, `java.base` only. Only `Numeric.class` changed |
| Original candidate | `96f759c` is unchanged and stays as the evidence of the independent wire FAIL |
| Unchanged | Planning, resource arithmetic, stock/tool/coverage logic; `numeric/1` bytes; all frozen and committed examples; `interface/1`; catalog `f3f7a1e0…`; action model `d1e43ab3…`; methods `a62d511d…`; package isolation; other lanes; R02; main; playtest |

## Change

**`Numeric.java`.**
- `capturedAtUtc` now accepts an explicit UTC designator `Z` **or `+00:00`**.
- Strict calendar and time validation runs on the `Z` spelling of the same instant, because Java 11's `ISO_INSTANT` parses only `Z`.
- The original string, including every fraction digit, is echoed unchanged in `stock.historicalSource.capturedAtUtc`. Both spellings of one instant plan identically.
- Still refused:
  - `-00:00`, nonzero offsets, and other spellings (`+0000`, `+00`, `+00:00Z`, a space before the offset);
  - a missing designator and lowercase `z`;
  - hour 24, second 60, invalid dates (Feb 30);
  - no seconds, an empty or ten-digit fraction, a signed year;
  - unknown fields.

**`ADDENDUM-PF-E05.md`.**
- The timestamp grammar and its refusals.
- The error wording: a raw body with no reliable schema (truncated, unparsable, duplicate keys) gets the generic `numeric/1` `MALFORMED`, never a plan. This is the behaviour accepted at PF-L09; the codec is unchanged.

**Tests.** The new `Pfe05r1UtcTests` (23/23) cover:
- the exact PF-L09 vector `2026-11-24T12:30:45+00:00`, admitted and echoed;
- equality with its `Z` form;
- nine-digit and one-digit fractional `+00:00`;
- 19 refusals.

One PF-E05 refusal vector migrated from `+00:00` to `+01:00`, per the coordinator decision.

## Tests actually run (identical locally on OpenJDK 21 `--release 11` and hosted on Temurin 11)

- **Suites, all green:**
  - PF-E05-R1 23/23 and PF-E05 42/42;
  - Engine 55, structural 9, planner 17, ledger 42, PF-01 12, PF-01d interface 21, route 20 and guard;
  - PF-E02 10, PF-E02-R1 14, PF-E03 23, PF-E03-R1 23.
- **Digests and legacy checks:** the catalog and action-model digests, the numeric/1 examples, adapter and interface conformance, and DS1 reference 56/56 identical to the recorded log.
- **Package verification** ([log](engine/pf-e05/r1-verify-numeric-package.log)):
  - allowlist and `java.base` only;
  - the exclusion scan;
  - 7 committed examples, where the artifact equals the legacy entry point and the committed responses (unchanged);
  - the error exits;
  - **the 244-request `numeric/1` corpus is byte-identical to accepted `1937d52`**, with output hash `1e36e49a…` unchanged.
- **Local only:**
  - the 5 v1 interface examples are byte-identical to `1937d52`;
  - G02 run privately, 98/98;
  - raw duplicate-key and truncated bodies return the generic `numeric/1` `MALFORMED`.

## Not tested

Unchanged native obligations: no wall clock or TTL, no trust claims, no host admission, lifecycle or future-clock handling.

**HOLD** for the independent targeted correction retest.
