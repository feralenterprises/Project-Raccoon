# PF-L07-R1 · Independent corrective numeric retest

**PASS for public numeric development validation.**

Frozen candidate `1937d5247809ac694bf8cf9601400d540a065595`, original failed candidate `7429ca3818110a57dbdf4408bd9929670abd77e3`, and legacy v1 reference `d929b8b240188fc76df0287921bd1cfe5dacbef7`. The baseline for these lab changes is `492340a5359cc88a4b35a0c550a989144957dc01`. The [original FAIL receipt](https://github.com/feralenterprises/Project-Raccoon/blob/492340a5359cc88a4b35a0c550a989144957dc01/research/pathfinder-lab/NEXT-RECEIPT.md) remains the result for the original candidate.

The oracle remains at `fa95fac8417aba9b33898ab46e76ae3b4e07c248`, with adapter and evaluation gate from `966cb75a8a2563a4d1e73d0cba329c7c1a5b25eb`. The scorer and directed probes are byte-identical to the original lab evaluation. This commit adds only the paired report comparator, [reproduction commands](numeric/EVALUATION-R1.md) and this receipt.

## Matched results

| Measure | Original PF-E03 | Corrected PF-E03-R1 |
| --- | ---: | ---: |
| Fewest burns and maximum XP/level match | 3,291/3,291 | 3,291/3,291 |
| All scored grid criteria pass | 3,059/3,291 | 3,291/3,291 |
| Prior cap-classification cases pass | 0/232 | 232/232 |
| Directed probes pass | 30/44 | 44/44 |
| Legacy v1 responses match | 5/5 | 5/5 |

Both runs covered 972 start/stock pairs with zero exclusions or transport failures. All 6,582 confirmed and conditional projections preserved their group sequences, quantities, outcomes and summaries apart from the corrected unused and unusable stock records. All 14 previously failing directed probes passed. These included the four false completion cases, unrecognized container, invalid evidence fields and capture revisions, and cap surplus. There were zero candidate regressions.

The fresh original trace matched the published PF-L07 SHA-256 `452b120e5fecc3f607f2d79dc44ff4bd87e09fb9f1877a5741ecc774a25c3d35`. The candidate trace replayed byte for byte against frozen scoring, SHA-256 `5a85021abd9421b87fc01cbbf1c6b680cf5ec20da4c63bd65633a6810e47c8d9`.

## Independent verification

- Fresh builds used Amazon Corretto `11.0.33.1+1-LTS`, Java release 11 and the C locale. The candidate passed all public Java suites, including 23 original and 23 corrective numeric checks. The 21 engine adapter tests, seven interface tests, 12 frozen numeric self-tests and 40 Dragon Slayer I lab tests passed under Python 3.12.16. Restricted G02 was unavailable. The [exact hosted candidate run](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47498765834) also passed.
- The numeric method file is byte-identical across the two candidates, SHA-256 `a62d511d8b5d0186e2ba968faf5920799755b2e044adaf45105bc2faf56b58dd`. The engine data directory is unchanged between them. The tested corrective JAR SHA-256 was `2abfb1c8a37ed91e9d39f188b43ded109ec395e81c8defde11c018efae444140`.
- The repaired candidate passed the three shortage probes and all three large-stock cases. The cap probe grouped 1,481,026 burns from a 2,147,483,647-log stock into one group. Cold call times were 0.566–0.782 seconds during the concurrent retest and include JVM startup.
- Three repeated candidate calls were byte-identical. All five public interface v1 examples matched the legacy engine byte for byte and v1 still rejected a numeric request with `SCHEMA`.

The public evaluation uses only synthetic planning evidence. PF-L06 remains blocked and indeterminate pending the original private custodian handoff. The blind holdout remains unopened. The lab lane returns to HOLD. No engine, native, playtest or promotion changes occurred.
