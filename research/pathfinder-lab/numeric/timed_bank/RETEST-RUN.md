# PF-L09-R1 · Reproduce the independent retest

Use Linux x86-64 with Temurin 11.0.33+10, Info-ZIP 3.0, Python 3.12 and `LC_ALL=C TZ=UTC`. From a checkout containing this receipt, run the unchanged [PF-L09 procedure](EVALUATION-RUN.md) with `candidate=96f3919c1443e4b0f304d54ac2a474c973d204ec`. The procedure pins the accepted numeric/1 engine (`1937d5247809ac694bf8cf9601400d540a065595`), legacy engine (`d929b8b240188fc76df0287921bd1cfe5dacbef7`) and approved facts (`449426b315dfdcb9c66935e7992a12bf811f8339`). Retain the candidate's `$scratch`, `$lab`, `$e`, `$full` and `$iso` variables.

If the original PF-L09 local trace directory is already available, use it as `$old/timed` with a fresh original isolated build in `$old/iso`. Otherwise rebuild the original and regenerate its traces as follows.

```sh
original=96f759cc026a326a003ac77d738854762fc55251
git fetch origin "$original"
old=$(mktemp -d)
mkdir -p "$old"/{iso,full}
git archive "$original" LICENSE "$e"/{build-numeric.sh,package/numeric,data/numeric} \
  "$e"/src/main/java/pf/{Json,Values,XpTable,Numeric,NumericMain}.java |
  tar -x -C "$old/iso"
(cd "$old/iso/$e" && bash build-numeric.sh)
git archive "$original" LICENSE "$e"/{build.sh,data,src,fixtures,contract,reference,tools,package/numeric} |
  tar -x -C "$old/full"
(cd "$old/full/$e" && bash build.sh)
oldjar="$old/iso/$e/build/numeric/pathfinder-numeric.jar"
PYTHONPATH="$lab" python3 -B "$lab/timed_bank/evaluate_candidate.py" \
  --java "$JAVA_HOME/bin/java" --jar "$oldjar" \
  --full "$old/full/$e/build/pathfinder-engine.jar" \
  --examples "$old/full/$e/contract/numeric/v2/examples" --out "$old/timed"

PYTHONPATH="$lab" python3 -B "$lab/timed_bank/retest_utc.py" \
  --java "$JAVA_HOME/bin/java" --jar "$iso" --full "$full/build/pathfinder-engine.jar" \
  --original-traces "$old/timed" --repaired-traces "$scratch/timed" \
  --original-jar "$oldjar" --out "$scratch/correction"
```

The correction script verifies the original trace hashes, compares whole records, checks exact wire replies across both entry points and records `utc-controls.jsonl`. Its archive comparison lists raw entry digests and compares verbose bytecode listings for changed nested classes after excluding the source-line rows and the header path and checksum. The frozen PF-L08 packaging pin is `143c6ab4ed8d2603899bb398887c171ed4b1907e`. Its existing Temurin artifact has SHA-256 `39b5bc115b8454dfdb7940c5c8518b550094c889c9b503e0463ded4ab3154f9e`. Use the same isolated archive/build command on that pin to reproduce the 17-path baseline comparison.

For the public DS1 reference and engine data digest checks:

```sh
ref=3099aceb2f3b4899b53f5f58ac6c0e00cf0b0b67
git fetch origin "$ref"
mkdir -p "$scratch/ds1"
git archive "$ref" research/pathfinder-ds1 | tar -x -C "$scratch/ds1"
git archive "$candidate" "$e/evidence/ds1-source-blobs.txt" | tar -x -C "$scratch/full"
git show "$candidate:$e/pf-e02/reference.log" > "$scratch/ds1-expected.log"
(cd "$full" && bash tools/reference.sh "$scratch/ds1/research/pathfinder-ds1") \
  > "$scratch/ds1-reference.log" 2>&1
cmp "$scratch/ds1-reference.log" "$scratch/ds1-expected.log"
(cd "$full" && java -jar build/pathfinder-engine.jar catalog-sha &&
  java -jar build/pathfinder-engine.jar action-model-sha)
```

For the deterministic directed-probe digest, remove only the `seconds` field from each element of `probes` in `audit/directed.json` and hash the UTF-8 encoding of `json.dumps(report, sort_keys=True, separators=(',', ':'))`. Keep compiled artifacts and raw reports local.
