# NEXT receipt · engine lane

| Field | Value |
|---|---|
| Task | **PF-E03-R1**: bounded correction pass on the public PF-L07 counterexamples (`engineering/queue@9e8edce`) |
| Lane / branch | Engine (Claude) / `dev/pathfinder-engine` |
| Base | `3d8a98850900de38ce00d9e96f3abd29ddb13589` |
| Red | `166ef666c9e4aed2466c779f58f80a71f785a5c2`: regressions only, 19 of 23 checks failing on unchanged code ([log](engine/pf-e03/r1-red.log)) |
| **Tested candidate** | **`1937d5247809ac694bf8cf9601400d540a065595`** |
| Hosted gate | [run 47498765834](https://github.com/feralenterprises/Project-Raccoon/actions/runs/47498765834) at `1937d52`: Temurin-11.0.33+10, `LC_ALL=C`, every step success |
| Failed candidate preserved | `7429ca3818110a57dbdf4408bd9929670abd77e3`, unchanged and still reachable from the branch history |
| Unchanged | DS1 catalog `f3f7a1e0…`, action model `d1e43ab3…`, `pathfinder.interface/1` and its examples, frozen outputs, holdout, methods data `a62d511d…`, the `numeric/1` examples (byte-identical); lab branch and oracle not touched; other lanes, main, playtest |

## Corrections (all in `Numeric.java`, plus the addendum)

1. **Completion evidence.**
   - Conflict is checked first.
   - `COMPLETE` and `NOT_COMPLETE` are decided only by a verified fact of the goal's own kind: whole client XP for `xpClientAtLeast` goals, base level for `baseLevel` goals.
   - Cross-kind or partial bounds give `INDETERMINATE`; no usable evidence gives `UNKNOWN`. Neither certifies completion, even when a bound meets the threshold. Their conservative projections are kept, so zero additional burns reads as `CONFIRMED_REACHABLE`, not completion.
   - Known-missing-tool precedence is unchanged.
2. **Strict admission.** Each case below is `MALFORMED`, with no projection and no completion:
   - an evidence cell with any field other than `status` or optional `value`; `boostedLevel` is now validated the same way and still ignored;
   - a `value` that is not a nonnegative integer, or one missing where `VERIFIED`/`PARTIAL` requires it;
   - a container other than `inventory`/`bank`;
   - a historical `capturedRevision` that is missing, not a nonnegative integer JSON number, or above the account revision;
   - a `capturedRevision` on a current container.

   Unknown, partial and stale cells, omitted containers and the max-not-sum overlap are unchanged.
3. **Cap classification.**
   - `unusableStock` now holds only units whose level gate is above the tier's maximum reachable XP.
   - Surplus left at the 200,000,000 XP cap is `unusedStock`.
   - The projection algorithm, conservation, minimum burns, maximum reachable and batching are untouched.

`contract/numeric/ADDENDUM-PF-E03.md` now matches the pinned gate (cell, container and revision admission; same-kind completion table; unusable versus unused). It also records the correction note.

## Tests (identical locally on OpenJDK 21 `--release 11` and hosted on Temurin 11)

- **New `Pfe03r1NumericTests` 23/23** ([green log](engine/pf-e03/r1-green.log)):
  - the four completion probes (level goal from XP, level 99 from cap XP, XP goal from level, XP goal from partial);
  - the 3 nested extra fields and an invalid boost status;
  - the unknown container, plus `worn`;
  - the four invalid historical revisions and current capture metadata;
  - cap surplus;
  - near-cap cases: one maple to the cap with the rest unused; locked maple; willow short of / crossing 45; conditional-tier cap surplus;
  - retained behaviour: same-kind complete/below, contradiction, stale, valid boost, revisions 0 and equal to the account revision, overlap.
- **Existing suites, all green:**
  - Engine 55, structural 9, planner 17, ledger 42, PF-01 12;
  - PF-01d interface 21, route 20 and guard;
  - PF-E02 10, PF-E02-R1 14, PF-E03 23.
- **Private checks:** G02 run privately, 98/98 frozen SIM-006 START cases exact.
- **Legacy and example checks:** the DS1 reference suite at `3099aceb` (56/56, expected membership red) matches `pf-e02/reference.log`. Adapter and interface conformance OK. The numeric examples replay byte-identically.
- **Note:** in the red commit, the K04 expectation was wrong: four willows from level 44 do not reach 45, so maple is genuinely locked. I corrected it in the green commit, splitting it into a locked half and a reached half.

## Development check only (not qualification)

I ran the public PF-L07 scripts from `dev/pathfinder-lab@492340a` unchanged against a local jar built from the candidate source:
- `directed.py`: 44/44 probes, deterministic, and legacy v1 identical to `d929b8b`;
- `score.py`: 3291/3291 grid cases.

The independent rerun and verdict belong to the Laboratory.

**HOLD** for the independent rerun.
