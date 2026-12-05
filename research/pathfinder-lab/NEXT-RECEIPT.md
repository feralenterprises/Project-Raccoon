# PF-L09 · Independent timed-bank evaluation

**Timed-bank semantics PASS. Wire contract FAIL. Numeric/1 compatibility PASS. Isolated packaging PASS.**

Tested PF-E05 `96f759cc026a326a003ac77d738854762fc55251` from [dispatch 5af84ef](https://github.com/feralenterprises/Project-Raccoon/blob/5af84efab38c9b5083b8ab2816546430149c366a/engineering/QUEUE.md), with engine receipt `136b8f26495554411ed771dc11368b714a05ec59`. The lab base is frozen preparation `e6cf0dda8ee8030572915dc371d9e90420a09dff`. Published the [adapter and mapping](numeric/timed_bank/EVALUATION-MAPPING.md) at `bb9047236f0b8036ce51a21ea3be5d64621798a1` before candidate scoring. The follow-on commit adds the evaluator, reproducible commands and this receipt. The frozen timed-bank oracle and vectors, numeric/1 scorer and package audit, and Dragon Slayer I gates retain their exact bytes.

## Timed-bank results

| Set | Pass | Scope |
| --- | ---: | --- |
| Frozen bounded and larger semantic cases | 33/33 | Current and conditional projections, both objectives, replay and conservation, mixed-form exclusion, noted counts, tool scope, coverage, provenance, completion and cap |
| Frozen decisive wire cases | 29/29 | Five admissions and 24 refusals with identified-schema rules |
| Additional coordinator-bound UTC case | 0/1 | Equivalent explicit `+00:00` spelling was refused |
| Committed numeric/2 examples | 4/4 | Archived responses and raw bytes from both entry points |

The required additional case `capture-time-zero-offset` sends `2026-11-24T12:30:45+00:00`. Both entry points returned a typed numeric/2 `MALFORMED` error with the message `capturedAtUtc must be an ISO-8601 UTC instant ending in Z`. The [coordinator dispatch](https://github.com/feralenterprises/Project-Raccoon/blob/5af84efab38c9b5083b8ab2816546430149c366a/engineering/QUEUE.md) requires admission of the equivalent UTC instant. This fails the wire contract outside the unchanged 29-case denominator. A minimal correction would admit explicit `+00:00` while preserving the original UTC instant and existing malformed and nonzero-offset refusals.

The two raw parse probes, a duplicate account key and a truncated envelope, both returned generic numeric/1 `MALFORMED` before schema identification. Neither produced a usable plan. All parsed refusals followed the identified protocol. A separate valid nine-digit fraction control retained all digits. Three repeat calls agreed byte for byte. The 63 scored requests matched across the isolated and full research entry points, and the frozen case traces matched across the two Java 11 runtimes. No scored cases were excluded. The future-clock case remains host-only and was not sent. No native producer or bank custody test ran.

## Compatibility and package

- The unchanged numeric/1 grid passed **3,291/3,291** across 972 pairs. Its trace matched the accepted numeric engine `1937d5247809ac694bf8cf9601400d540a065595` and the frozen packaging baseline byte for byte, including replay. All 44 numeric/1 directed probes matched the accepted requests, replies and verdicts. Three old examples and all 244 engine-authored supplemental requests matched across isolated, full and accepted builds.
- The five legacy interface examples matched across the full candidate, accepted numeric engine and legacy `d929b8b240188fc76df0287921bd1cfe5dacbef7`. Full research v1 still refuses numeric messages and the isolated artifact refuses legacy arguments. Exact and one-byte-over request limits, malformed input and repeated calls passed the prior package boundary checks.
- Two fresh Temurin `11.0.33+10` builds and two Corretto `11.0.33.1+1-LTS` builds produced the same 28,382-byte JAR, matching the [exact hosted gate](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47504346686). It has the same 17 unique entries as PF-L08's `143c6ab4ed8d2603899bb398887c171ed4b1907e` baseline. Only six `Numeric` class payloads differ. All ten Java 11 class files matched an independent empty-classpath compile. `jdeps` found only `java.base` with no missing dependencies.
- The archive license, notice and method data remained byte-identical to PF-L08. The five compiler inputs contain no held data, and the methods matched the four [pinned PF-K03 tuples](https://github.com/feralenterprises/Project-Raccoon/blob/449426b315dfdcb9c66935e7992a12bf811f8339/research/pathfinder-knowledge/firemaking-owned-stock/v0.1.0/facts.json). No held catalog, action model, fixtures, test classes, evaluator artifacts or private inputs entered the isolated JAR.
- Eight timed-bank prep self-tests, 12 numeric/1 lab tests, 40 Dragon Slayer I lab tests and all public Java 11 engine suites, including 42 PF-E05 checks, passed. The 21 public adapter tests and seven interface tests also passed. Restricted G02 remained unavailable.

## Pins and reproduction

[Commands and trace locations](numeric/timed_bank/EVALUATION-RUN.md). Frozen bundle SHA-256 `3bc7475b917a2497ccd700d5a50bb8925ecfd47f86c94aa1ad33050469041535`. Packaged method data SHA-256 `a62d511d8b5d0186e2ba968faf5920799755b2e044adaf45105bc2faf56b58dd`.

| Evidence | SHA-256 |
| --- | --- |
| PF-E05 isolated JAR | `e8e4c5bb686bfa3e8f04ad1e1d884f8b4714650d159e88b0c1e5f7d201204b79` |
| PF-L08 isolated baseline JAR | `39b5bc115b8454dfdb7940c5c8518b550094c889c9b503e0463ded4ab3154f9e` |
| Numeric/2 semantic trace | `ed32597d47785208d6c4f97a6616bfef087d9b391566cb5b01ff1f5a98693378` |
| Numeric/2 wire trace | `aad38edce8f2aca0fc1a35924f9c8d5efdaa3ab9bd062de49b8deef7735c300e` |
| Additional UTC case trace | `71f06f565d6bebadd5932b8a3251760563050de04920783b306b0609b56a3534` |
| Numeric/1 grid and replay | `5a85021abd9421b87fc01cbbf1c6b680cf5ec20da4c63bd65633a6810e47c8d9` |
| 244 supplemental concatenated replies | `1e36e49a3ace5c8ac548076a54b207b907c27cc5a297a52f94f0eda6ad1f953a` |

PF-L06 remains blocked and indeterminate pending the private custodian handoff. No binaries or raw reports were published. The blind holdout stayed unopened. The lab returns to HOLD for coordinator review.
