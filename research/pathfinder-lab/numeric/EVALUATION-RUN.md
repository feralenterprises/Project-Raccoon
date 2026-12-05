# PF-L07 public numeric reproduction

Use Python 3.12 and pinned Amazon Corretto `11.0.33.1+1-LTS`. The scorer and directed probes leave the frozen oracle unchanged. Their outputs are local traces and contain synthetic requests only.

From the repository root:

```sh
candidate=7429ca3818110a57dbdf4408bd9929670abd77e3
baseline=d929b8b240188fc76df0287921bd1cfe5dacbef7
engine=research/pathfinder-engine/engine
scratch=$(mktemp -d)
export LC_ALL=C
export JAVA_HOME=/absolute/path/to/corretto-11
export PATH="$JAVA_HOME/bin:$PATH"

git fetch origin "$candidate" "$baseline"
mkdir -p "$scratch/candidate" "$scratch/baseline"
git archive "$candidate" "$engine"/{build.sh,data,src,fixtures,contract,pf01,pf01d,reference,tools} |
  tar -x -C "$scratch/candidate"
git archive "$baseline" "$engine"/{build.sh,data,src/main} | tar -x -C "$scratch/baseline"
(cd "$scratch/candidate/$engine" && bash build.sh test)
(cd "$scratch/baseline/$engine" && bash build.sh)

lab=research/pathfinder-lab/numeric
new_jar="$scratch/candidate/$engine/build/pathfinder-engine.jar"
old_jar="$scratch/baseline/$engine/build/pathfinder-engine.jar"
python3 -B -m unittest discover -s "$lab"
python3 -B -O -m unittest discover -s research/pathfinder-lab
python3 -B "$lab/score.py" --java "$JAVA_HOME/bin/java" --jar "$new_jar" --out "$scratch/grid"
python3 -B "$lab/score.py" --replay-from "$scratch/grid/grid.jsonl" --out "$scratch/replay"
cmp "$scratch/grid/grid.jsonl" "$scratch/replay/grid.jsonl"
python3 -B "$lab/directed.py" --java "$JAVA_HOME/bin/java" --jar "$new_jar" \
  --legacy-jar "$old_jar" --legacy-examples "$scratch/candidate/$engine/contract/interface/examples" \
  --out "$scratch/directed.json"
```

The grid records every request, response, independent objective and mismatch. The directed report records each public probe with its actual reply, pass flag and cold wall-clock duration. Timing includes JVM startup and depends on the runner. For the four false completion cases, inspect `observed.status` and `reachability`. For the container-admission case, inspect `stock.usableCurrent` alongside the request's container names. For cap surplus, inspect `unusableStock` and `unusedStock` in the confirmed and conditional projections.
