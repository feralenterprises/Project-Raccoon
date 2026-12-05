# PF-L09 · Reproduction

Use Temurin `11.0.33+10` on Linux x86-64 with Info-ZIP 3.0 for the hosted artifact comparison. The lab independently used Corretto `11.0.33.1+1-LTS` as a second toolchain. Use Python 3.12. The pre-scoring transport mapping is pinned at `bb9047236f0b8036ce51a21ea3be5d64621798a1`.

From the repository root:

```sh
candidate=96f759cc026a326a003ac77d738854762fc55251
accepted=1937d5247809ac694bf8cf9601400d540a065595
legacy=d929b8b240188fc76df0287921bd1cfe5dacbef7
facts=449426b315dfdcb9c66935e7992a12bf811f8339
e=research/pathfinder-engine/engine
lab=research/pathfinder-lab/numeric
scratch=$(mktemp -d)
export LC_ALL=C TZ=UTC
export JAVA_HOME=/absolute/path/to/java-11
export PATH="$JAVA_HOME/bin:$PATH"

git fetch origin "$candidate" "$accepted" "$legacy" "$facts"
mkdir -p "$scratch"/{iso-a,iso-b,full,accepted,legacy}
for arm in iso-a iso-b; do
  git archive "$candidate" LICENSE "$e"/{build-numeric.sh,package/numeric,data/numeric} \
    "$e"/src/main/java/pf/{Json,Values,XpTable,Numeric,NumericMain}.java |
    tar -x -C "$scratch/$arm"
  (cd "$scratch/$arm/$e" && bash build-numeric.sh)
done
iso="$scratch/iso-a/$e/build/numeric/pathfinder-numeric.jar"
cmp "$iso" "$scratch/iso-b/$e/build/numeric/pathfinder-numeric.jar"
sha256sum "$iso"

git archive "$candidate" LICENSE "$e"/{build.sh,data,src,fixtures,contract,pf01,pf01d,reference,tools,package/numeric} |
  tar -x -C "$scratch/full"
full="$scratch/full/$e"
(cd "$full" && bash build.sh test)
(cd "$full/tools" && python3 -B -O test_adapter.py && python3 -B -O test_interface.py)
git archive "$accepted" "$e"/{build.sh,data,src/main} | tar -x -C "$scratch/accepted"
git archive "$legacy" "$e"/{build.sh,data,src/main} | tar -x -C "$scratch/legacy"
(cd "$scratch/accepted/$e" && bash build.sh)
(cd "$scratch/legacy/$e" && bash build.sh)
git show "$facts:research/pathfinder-knowledge/firemaking-owned-stock/v0.1.0/facts.json" > "$scratch/facts.json"

PYTHONPATH="$lab" python3 -B -m unittest discover -s "$lab/timed_bank"
python3 -B -m unittest discover -s "$lab"
python3 -B -O -m unittest discover -s research/pathfinder-lab

PYTHONPATH="$lab" python3 -B "$lab/timed_bank/evaluate_candidate.py" \
  --java "$JAVA_HOME/bin/java" --jar "$iso" --full "$full/build/pathfinder-engine.jar" \
  --examples "$full/contract/numeric/v2/examples" --out "$scratch/timed"

python3 -B "$lab/score.py" --java "$JAVA_HOME/bin/java" --jar "$iso" --out "$scratch/grid"
python3 -B "$lab/score.py" --replay-from "$scratch/grid/grid.jsonl" --out "$scratch/replay"
cmp "$scratch/grid/grid.jsonl" "$scratch/replay/grid.jsonl"
sha256sum "$scratch/grid/grid.jsonl"

python3 -B "$lab/package_audit.py" --java "$JAVA_HOME/bin/java" --jar "$iso" \
  --full "$full/build/pathfinder-engine.jar" --engine "$full" --facts "$scratch/facts.json" \
  --accepted "$scratch/accepted/$e/build/pathfinder-engine.jar" \
  --legacy "$scratch/legacy/$e/build/pathfinder-engine.jar" --out "$scratch/audit"
```

The timed runner records every request and reply in `semantic.jsonl`, `wire.jsonl` and `zero-offset.jsonl`. It compares isolated and full research replies for the scored cases, checks all four committed v2 examples and records the two raw parse probes and the nine-digit fractional precision control separately. The host-only future-clock vector is not sent. The numeric/1 audit uses the unchanged PF-L08 tool. Its hosted hash field still refers to the old `143c6ab` baseline. The new candidate artifact hash is reported independently. Keep JARs and raw reports local.
