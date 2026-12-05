# PF-L07-R1 reproduction

From the repository root use Python 3.12 and Corretto `11.0.33.1+1-LTS`. The reference, adapter, scorer and directed probes are the exact files from PF-L07. The new comparator pairs their reports by frozen requests and checks the original trace digest.

```sh
candidate=1937d5247809ac694bf8cf9601400d540a065595
original=7429ca3818110a57dbdf4408bd9929670abd77e3
legacy=d929b8b240188fc76df0287921bd1cfe5dacbef7
engine=research/pathfinder-engine/engine
lab=research/pathfinder-lab/numeric
scratch=$(mktemp -d)
export LC_ALL=C
export JAVA_HOME=/absolute/path/to/corretto-11
export PATH="$JAVA_HOME/bin:$PATH"

git fetch origin "$candidate" "$original" "$legacy"
mkdir -p "$scratch"/{candidate,original,legacy}
git archive "$candidate" "$engine"/{build.sh,data,src,fixtures,contract,pf01,pf01d,reference,tools} |
  tar -x -C "$scratch/candidate"
git archive "$original" "$engine"/{build.sh,data,src/main} | tar -x -C "$scratch/original"
git archive "$legacy" "$engine"/{build.sh,data,src/main} | tar -x -C "$scratch/legacy"
(cd "$scratch/candidate/$engine" && bash build.sh test)
(cd "$scratch/candidate/$engine/tools" && python3 -B -O test_adapter.py && python3 -B -O test_interface.py)
(cd "$scratch/original/$engine" && bash build.sh)
(cd "$scratch/legacy/$engine" && bash build.sh)
python3 -B -m unittest discover -s "$lab"
python3 -B -O -m unittest discover -s research/pathfinder-lab

for arm in original candidate; do
  jar="$scratch/$arm/$engine/build/pathfinder-engine.jar"
  python3 -B "$lab/score.py" --java "$JAVA_HOME/bin/java" --jar "$jar" --out "$scratch/$arm-grid"
  python3 -B "$lab/directed.py" --java "$JAVA_HOME/bin/java" --jar "$jar" \
    --legacy-jar "$scratch/legacy/$engine/build/pathfinder-engine.jar" \
    --legacy-examples "$scratch/candidate/$engine/contract/interface/examples" \
    --out "$scratch/$arm-directed.json"
done
python3 -B "$lab/score.py" --replay-from "$scratch/candidate-grid/grid.jsonl" --out "$scratch/candidate-replay"
cmp "$scratch/candidate-grid/grid.jsonl" "$scratch/candidate-replay/grid.jsonl"
python3 -B "$lab/retest_compare.py" "$scratch"
```

Each grid JSONL row has the request, reply, expected objectives and findings. The directed reports include individual inputs and outcome flags, legacy byte comparisons and cold JVM durations. Wall-clock duration is local to each run. Keep raw reports in scratch.
