#!/usr/bin/env bash
# run_lane.sh <scenario> <jar> <label> <outdir>
set -euo pipefail
tools=${PF_TOOLS:?set PF_TOOLS to research/pathfinder-engine/tools on dev/pf-prep-001}
lab=$(cd "$(dirname "$0")/.." && pwd)
k=$lab/ds1-knowledge.json
kh=$(PYTHONPATH=$tools python3 -I -c "import sys;sys.path.insert(0,'$tools');from canonical import sha256_file;print(sha256_file('$k'))")
csha=$(java -jar "$2" catalog-sha 2>/dev/null)
mkdir -p "$4"
cd "$tools"
python3 run_laboratory.py run "$1" --knowledge "$k" --knowledge-sha256 "$kh" --model "$lab/ds1-world.json" \
  --out "$4/$(basename "$1" .scenario.json).$3.json" --engine-id "$3" --jdk "openjdk-21.0.13 --release 11" \
  --engine python3 $lab/scripts/confirm_policy.py "$tools" --jar "$2" --catalog-sha "$csha"
