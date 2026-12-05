# PF-L10-R1 reproduction

Use Bash, git, GNU patch, Python 3.12, Info-ZIP and Temurin 11.0.33+10 on Linux. The fixture and host source is canonical `fca4488e9fa62cb8dbd1e06f79a6afa51d16f69a`. The fixed engine is `96f3919c1443e4b0f304d54ac2a474c973d204ec`. PF-L10's independent oracle and comparison live in the lab checkout.

```sh
git fetch --no-tags origin 42c7f535ed3ddd4acac0981ef40f1434b0060dd5 \
  28129693fc770d5a92d865eb3762cbe27a30a2d3 \
  fca4488e9fa62cb8dbd1e06f79a6afa51d16f69a 96f3919c1443e4b0f304d54ac2a474c973d204ec
export JAVA_HOME=/path/to/temurin-11
scratch=$(mktemp -d)
bash research/pathfinder-lab/native/verify.sh "$scratch/original"
bash research/pathfinder-lab/native/r1/verify.sh "$scratch/repaired"
```

The original script exits 1 for the eight original failures. The repaired script exits 1 for the retained direct stale sign-out mismatch. The matching ordered sign-out passes separately in the supplemental controls. Inspect `independent.log`, `oracle.log`, and sorted `trace.json` for both arms. The repaired arm also writes `controls.log` and `controls.json`. Each arm records the author output, actual JAR entries and direct consumer class dependencies. The engine artifacts and the exact canonical fixture exports are temporary.

The original Java cases are unchanged. [delivery.patch](delivery.patch) applies to a scratch copy for the repaired run. It gives independent admission and clock trials independent adapter instances where the original reused a publication, abandons a completed goal test before starting the separate account-transition sequence, and supplies genuinely fresh world/mode observations on the new post-hop binding. It retains all checks and expected values. In particular the original generation-zero signed-out snapshot is still delivered directly in its original case to expose the observable boundary change. [CorrectionControls.java](CorrectionControls.java) supplies the additional dispatcher-accepted sign-out, raw transition, recovery, source-window, evidence and metadata cases.
