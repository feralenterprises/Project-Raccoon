# PF-L06 · Frozen independent DS1 qualification gate

## Immutable pins

| Input | Revision or SHA-256 |
| --- | --- |
| Lab oracle, original scorer, transport bindings and historical evaluator | `8af2f9a52aee534c2ffacb559aea5c6aa2616204` |
| Candidate PF-E02-R1 engine | `d929b8b240188fc76df0287921bd1cfe5dacbef7` |
| Candidate catalog | `f3f7a1e0e5643b155dc5f67140de7c2be8501ff1b376c13eb4bfd36af2b67091` |
| Candidate action model | `d1e43ab340b23c077192f8f61ab0e5efc2678d9a0879e624b2bc330cae1f50f1` |
| Reference PF-E02 engine | `e01947624e43a96003d3d47158ec46a681da062b` |
| Reference catalog | `8e09edadef10377cb05330f21318cd2024b779e13e3a6eb887e1c687cba7d96d` |
| Reference action model | `2dd3490d884260ae3478f79ce7980083e9993f91912f3e62d21b97aa6e59004c` |

The lab-owned reference and candidate bindings are those documented in [PF-L05-R1.md](PF-L05-R1.md). The reference and candidate use the same independent world, observations, witnesses, action semantics, scoring and matched seeds. Pin the executable build locally with Corretto Java 11.0.33.1+1-LTS, the original C locale and JVM settings, and Python 3.12. Pin and verify any approved restricted binding and input privately before executing it. No changes to the oracle, scored policy, case eligibility or feasibility classification.

## Budget and interpretation frozen before outcome access

One paired restricted qualification run, one scored attempt per fixture per arm, 65 recommendation turns per fixture and a 12-second timeout for each planner call. Use two workers per arm from the original holdout procedure. Replays verify recorded transitions and independent witnesses without further scored engine requests. Report bounded retry diagnostics beside original metrics. A diagnostic may make at most one isolated, previously specified retry draw per eligible repeated case. It cannot credit a completion or change the denominator. A failed, inaccessible or incompatible run remains incomplete. Do not replace fixtures or extend budgets after inspection.

Apply the existing evaluator definitions for false READY, false COMPLETE, deterministic ledger mismatches, verified completion, and independent feasibility. A successful finish must carry the correct quest reward receipt. Preserve the original counts and publish these separately from world fixture-capability limits, unknown or conflicting observations, commit-time repricing and legal stochastic retries. An unchanged invalid repeat and a legitimate stochastic retry following observed restored access must be distinguished through the frozen diagnostic. No false READY or COMPLETE, unaccounted deterministic spend or confirmed unchanged invalid repeat is acceptable. Every jointly pinned frozen development completion retained by the reference must remain completed by the candidate. Preserve any additional pre-existing qualification criteria from the authorized restricted gate, including its original denominator. Stop before outcome access if the complete criteria cannot be established. There is no new success-rate threshold.

Return PASS only on complete qualifying evidence for all frozen criteria. Return FAIL for a verified breach of a qualifying criterion. Return INDETERMINATE when qualifying evidence is missing, including a blocked run. An indeterminate fixture is reported in its original stratum. No transfer or promotion to PF-E03 or PF-N01 follows automatically.

## Input availability at freeze

No genuinely unopened, independently controlled holdout with authorized local bytes, custody confirmation and complete frozen gate materials is available to this run. The older reported holdout is ineligible for a fresh blind qualification. Metadata and local file inventory were checked without opening a restricted payload or inspecting any restricted outcome. Restricted G02 availability remains unconfirmed. Do not start the paired run until the coordinator provides the evaluator with the independently held unopened bundle, authority to use it locally and the existing scoring/gate materials. No holdout rows, seeds, private digests, detailed traces or restricted third-party bytes belong in Git.
