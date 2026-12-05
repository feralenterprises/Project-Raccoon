# PF-L09-R1 · Independent correction retest

**Timed-bank semantics PASS. Wire contract PASS. Numeric/1 and legacy compatibility PASS. Isolated packaging PASS.**

Retested frozen engine candidate `96f3919c1443e4b0f304d54ac2a474c973d204ec` on `dev/pathfinder-lab` from base `6320471b4c2cf9588b4f4a47349451994ab01c48`. GitHub resolved [dispatch 94bd5f2](https://github.com/feralenterprises/Project-Raccoon/blob/94bd5f2ce541e6f1966a66e178e59480a0145cf8/engineering/QUEUE.md) and [engine receipt 04fe81e](https://github.com/feralenterprises/Project-Raccoon/blob/04fe81eb3387aee2096dee512c3cbd08cf4e60d9/research/pathfinder-engine/NEXT-RECEIPT.md). The [original PF-L09 wire failure](https://github.com/feralenterprises/Project-Raccoon/blob/6320471b4c2cf9588b4f4a47349451994ab01c48/research/pathfinder-lab/NEXT-RECEIPT.md) on `96f759cc026a326a003ac77d738854762fc55251` is preserved. The timed-bank bundle SHA-256 is `3bc7475b917a2497ccd700d5a50bb8925ecfd47f86c94aa1ad33050469041535`, with pre-scoring mapping `bb9047236f0b8036ce51a21ea3be5d64621798a1` and UTC decision `a7e1ed48`.

## Independent results

| Gate | Result | Comparison with PF-L09 |
| --- | --- | --- |
| Timed-bank semantic oracle | 33/33 | Entire trace byte-identical, including both objectives, overlap handling, accounting, and plan replay |
| Frozen decisive wire cases | 29/29 | Only the diagnostic text for `capture-time-local` and `capture-time-nonzero-offset` changed. Both still return numeric/2 `MALFORMED` |
| Separate binding UTC vector | 1/1, previously 0/1 | `2026-11-24T12:30:45+00:00` now returns a plan and echoes the source timestamp exactly |
| Additional independent controls | 17/17 | Three pairs of equivalent UTC spellings produced identical replies apart from the echoed timestamp. Whole seconds, one fraction digit and nine fraction digits all survived intact. Eleven invalid spellings were refused |
| Raw parser boundary | 2/2 | Duplicate account key and truncated envelope still return generic numeric/1 `MALFORMED` without a projection. Both replies are byte-identical |
| Committed examples | 7/7 | Three numeric/1 and four numeric/2 examples match the committed responses and both entry points |
| Numeric/1 compatibility | 3,291/3,291 grid, 44/44 directed, 244/244 supplemental | Grid and replay identical to the frozen trace. All directed records match once elapsed seconds are dropped. The 244 engine-authored requests match across isolated, full and accepted builds |
| Legacy protocol | 5/5 examples, numeric rejection passed | Full candidate, accepted numeric engine and legacy replies match byte for byte. Full legacy v1 refuses numeric input |
| Isolated package | 17/17 paths, only `java.base` | Two clean builds match each other and the hosted SHA. The audit confirmed actual archive entries, an independent compile, dependency closure, license, notice, vetted methods and exclusion of held/private inputs |

The original binding trace recorded a typed numeric/2 `MALFORMED` refusal at exit 0. The repaired trace records a numeric/2 plan at exit 0 with `CONDITIONAL_REACHABLE`, zero confirmed burns and two conditional burns. The isolated and full entry points agreed throughout. Three repeats also matched byte for byte. No new behavioral counterexample appeared in the exercised cases.

## Package and public suites

The 28,477-byte corrected JAR reproduced the SHA from [hosted run 47524604049](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47524604049) with Temurin 11.0.33+10 and Info-ZIP 3.0. Compared with PF-E05, executable changes are confined to `pf/Numeric.class`. The engine receipt reports one changed class, but **six raw class payloads differ**. Verbose `javap` output shows that the five nested classes (`Evidence`, `Group`, `Method`, `Projection`, `Stock`) differ only in line-number metadata. The archive still has the same 17 paths as PF-L08's `143c6ab4ed8d2603899bb398887c171ed4b1907e` baseline, with only the six Numeric class payloads differing against that baseline. Library notices and vetted method data are byte-identical in all three archives.

The eight timed-bank prep tests, 12 numeric/1 lab tests and 40 public DS1 lab tests passed. The public Java 11 engine build passed the engine, structural, planner, ledger, PF-01, interface, route, public guard, PF-E02, PF-E02-R1, PF-E03, PF-E03-R1, PF-E05 (42) and PF-E05-R1 (23) suites. The 21 adapter and seven interface tests passed. The public DS1 reference suite passed 56/56 and reproduced its expected historical membership regression and fixture comparison log. The catalog, action-model and methods digests matched their recorded pins. Private G02 was unavailable.

## Reproduction and trace digests

[Commands and input pins](numeric/timed_bank/RETEST-RUN.md) and the independent [trace and UTC comparison script](numeric/timed_bank/retest_utc.py) are the only additions besides this receipt. The frozen gate, original evaluator, mapping and earlier results remain in Git history.

| Evidence | Original SHA-256 | Corrected SHA-256 |
| --- | --- | --- |
| Isolated JAR | `e8e4c5bb686bfa3e8f04ad1e1d884f8b4714650d159e88b0c1e5f7d201204b79` | `717e19afce9105d71cc37d20be2b1362c386e25c84588e307a879319552c090c` |
| 33 semantic cases | `ed32597d47785208d6c4f97a6616bfef087d9b391566cb5b01ff1f5a98693378` | Same |
| 29 decisive wire cases | `aad38edce8f2aca0fc1a35924f9c8d5efdaa3ab9bd062de49b8deef7735c300e` | `4db8217bf4d1484380802b1d64ca3f372223d9105188bc002083cdd63d8229d8` |
| Binding UTC case | `71f06f565d6bebadd5932b8a3251760563050de04920783b306b0609b56a3534` | `a16053a4905b1b3475177d5d874532d9bfe3e494c88955b7d019442adcd53d5d` |
| Original supplemental raw and fractional controls | `bd559f30efe6fc522a15390c0b06cd48643168f03d8b48e0abfdaad4cbfc6b42` | Same |
| 17 correction control replies | | `8d62c44d6a57cac1ab0b9f635af1ae266fa4d428e299d97b77f997440bfe488c` |
| Numeric/1 grid and replay | `5a85021abd9421b87fc01cbbf1c6b680cf5ec20da4c63bd65633a6810e47c8d9` | Same |
| 44 directed records without elapsed seconds | `f9e4850c6afa7c012b26b023b886eac00f9a2bbd99f8530c17eda8b456b422b2` | Same |
| 244 concatenated supplemental responses | `1e36e49a3ace5c8ac548076a54b207b907c27cc5a297a52f94f0eda6ad1f953a` | Same |

Recommend accepting the precise numeric/2 wire correction. Native timed-bank admission, account and world identity, capture custody, lifecycle and producer ownership remain separate gates. The one future-clock vector is host-only and remained unexecuted. PF-L06 is still blocked and indeterminate pending the private custodian handoff. The blind holdout remained unopened. The lab returns to **HOLD**.
