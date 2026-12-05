# PF-L07 · Independent PF-E03 public numeric evaluation

**FAIL for public numeric development validation.** The frozen candidate matches the independent Firemaking objective and maximum potential, but it reports false observed completion and accepts stock from an unrecognized container as confirmed. This result concerns the public planning slice.

Tested exact engine `7429ca3818110a57dbdf4408bd9929670abd77e3` against the frozen lab oracle `fa95fac8417aba9b33898ab46e76ae3b4e07c248`. Published the adapter and criteria on `dev/pathfinder-lab` at `966cb75a8a2563a4d1e73d0cba329c7c1a5b25eb` before scoring. This receipt adds the public grid scorer, directed probes and runner instructions under `numeric/`. The original numeric oracle, DS1 gate and prior evidence remain pinned. The [candidate's hosted Java 11 run](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47496735963) was green.

## Findings

| Severity | Public counterexample and actual result |
| --- | --- |
| High | `level-cross-kind` supplied only verified 2,411 XP for a level-15 goal. `level-cap-cross-kind` supplied only verified 200M XP for level 99. `xp-cross-kind` supplied only verified level 15 for the 2,411 XP goal. `partial-xp-meets-goal` supplied only a partial 40 XP bound for a 40 XP goal. All four returned `COMPLETE` and `OBSERVED_COMPLETE`. The gate requires the verified goal-kind fact. |
| High | `unknown-container` added five unnoted logs under an unrecognized container name. The engine counted six current logs including the legitimate inventory log, promoted a conditional case to `CONFIRMED_REACHABLE`, and returned a usable plan. The unrecognized container should be refused. |
| Medium | Unknown keys inside XP, base-level and boosted-level cells were accepted. Historical capture revisions of -1, 8 against current revision 7, string `"3"`, and fraction 1.5 were accepted. A current container also accepted historical capture metadata. |
| Medium | At 200M XP, one unit of each eligible log was placed entirely in `unusableStock`. The same classification issue affected 232 grid cases at or within one XP of the cap. No burns exceeded the cap and the stock quantities remained conserved. |

The three shortage probes matched independent minimum added-stock alternatives, including tiers whose gates could never be reached. The directed tool cases preserved stock potential with missing, noted-only, unknown and historical tools. The historical-overlap case kept one current log and used a separate max-not-sum conditional estimate. Same-item historical lots known to be disjoint and standalone conflict cells cannot be expressed on this wire. They were outside the directed transport comparison. Conflicting verified XP and level yielded conflict. No grid case required an unsupported mapping or was excluded.

## Verification

- All 3,291 whole-XP targets across 972 start/stock pairs matched the oracle for fewest burns, maximum reachable XP and level, and confirmed reachability. Grouped stock conservation and target replay passed throughout. The cap-surplus classification left 3,059 cases with every criterion satisfied.
- 30 of 44 directed probes passed. All three large-stock cases passed, including 2,147,483,647 maple logs starting at 61,512 XP, which reached the cap in one group of 1,481,026 burns. The three cold JVM calls took 0.190–0.217 seconds during a concurrent grid run.
- Three identical numeric calls produced identical response bytes. All five public v1 examples produced byte-identical replies against the pinned PF-E02-R1 engine, and the v1 endpoint refused a numeric request with `SCHEMA`.
- Corretto `11.0.33.1+1-LTS` passed the public Java suites including 23 PF-E03 checks. The 21 public Python adapter tests, seven interface tests, 12 frozen numeric self-tests and 40 DS1 lab tests passed. Restricted G02 was unavailable.

## Reproduce

[Commands, output fields and failure inspection](numeric/EVALUATION-RUN.md). Tested numeric methods SHA-256 `a62d511d8b5d0186e2ba968faf5920799755b2e044adaf45105bc2faf56b58dd`. The 102.1-second fresh run produced the same scored trace bytes as the archived-response replay, SHA-256 `452b120e5fecc3f607f2d79dc44ff4bd87e09fb9f1877a5741ecc774a25c3d35`. Legacy comparison uses `d929b8b240188fc76df0287921bd1cfe5dacbef7`.

PF-L06 remains blocked and indeterminate pending the original private custodian handoff. No blind holdout access, native evidence validation, engine edits or promotion occurred.
