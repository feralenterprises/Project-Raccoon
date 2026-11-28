#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
jdk=${JAVA_HOME:+$JAVA_HOME/bin/}
mkdir -p evidence
python3 tools/measure.py "${jdk}java" -Xmx128m -cp build/classes:build/test pf.Bench 60 25 > evidence/benchmark-warm.csv 2> evidence/benchmark-memory.log
python3 tools/bench_cold.py "${jdk}java" > evidence/benchmark-cold.csv
python3 tools/bench_summary.py evidence/benchmark-warm.csv evidence/benchmark-cold.csv > evidence/benchmark-summary.csv
printf 'jar_bytes=%s\ncatalog_bytes_uncompressed=%s\n' "$(wc -c < build/pathfinder-engine.jar)" "$(wc -c < data/catalog.json)" >> evidence/benchmark-memory.log
