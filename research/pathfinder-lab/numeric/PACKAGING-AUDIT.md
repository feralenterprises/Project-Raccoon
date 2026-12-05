# PF-L08 · Reproduce the numeric package audit

Use Java 11, Python 3.12 and Info-ZIP 3.0. The hosted package pin uses Temurin `11.0.33+10`. The independent audit also rebuilt under Corretto `11.0.33.1+1-LTS`. From the repository root:

```sh
candidate=143c6ab4ed8d2603899bb398887c171ed4b1907e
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

git archive "$candidate" LICENSE "$e"/{build.sh,data,src,fixtures,contract,pf01,pf01d,reference,tools,package/numeric} |
  tar -x -C "$scratch/full"
full_root="$scratch/full/$e"
(cd "$full_root" && bash build.sh test)
(cd "$full_root/tools" && python3 -B -O test_adapter.py && python3 -B -O test_interface.py)
git archive "$accepted" "$e"/{build.sh,data,src/main} | tar -x -C "$scratch/accepted"
git archive "$legacy" "$e"/{build.sh,data,src/main} | tar -x -C "$scratch/legacy"
(cd "$scratch/accepted/$e" && bash build.sh)
(cd "$scratch/legacy/$e" && bash build.sh)
git show "$facts:research/pathfinder-knowledge/firemaking-owned-stock/v0.1.0/facts.json" > "$scratch/facts.json"

python3 -B -m unittest discover -s "$lab"
python3 -B -O -m unittest discover -s research/pathfinder-lab
python3 -B "$lab/score.py" --java "$JAVA_HOME/bin/java" --jar "$iso" --out "$scratch/grid"
python3 -B "$lab/score.py" --replay-from "$scratch/grid/grid.jsonl" --out "$scratch/replay"
cmp "$scratch/grid/grid.jsonl" "$scratch/replay/grid.jsonl"

python3 -B "$lab/package_audit.py" --java "$JAVA_HOME/bin/java" --jar "$iso" \
  --full "$full_root/build/pathfinder-engine.jar" \
  --accepted "$scratch/accepted/$e/build/pathfinder-engine.jar" \
  --legacy "$scratch/legacy/$e/build/pathfinder-engine.jar" \
  --engine "$full_root" --facts "$scratch/facts.json" --out "$scratch/audit"
```

The isolated builds are extracted without the DS1 catalog, fixtures or full engine sources. The full research build runs locally for regression checks. The package audit writes its actual entry digests to `archive.json`, the frozen probes to `directed.json`, and the byte comparisons and protocol checks to `protocol.json`. The frozen directed test's numeric calls target the isolated JAR. Only its legacy segment uses the full research JAR. The separate protocol audit checks that the isolated entry point refuses legacy command arguments. The 244-request corpus is engine-authored supplemental comparison evidence. Keep all artifacts and raw reports local.
