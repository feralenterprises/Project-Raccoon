#!/usr/bin/env bash
set -euo pipefail
# Run in a private workspace produced by recover_engine.py. Inputs are immutable.
private="$(cd "$1" && pwd)"
mkdir -p "$private/pf-replay"
out="$private/pf-replay"
scripts="$private/engine003/evidence/sim006-replay/scripts"
outcomes="$private/sim006/raw/histories"
(cd "$private/behavioral_sim" && python3 replay_verify.py)
python3 "$scripts/extract_cases.py" "$outcomes" "$out/cases98.json"
cmp "$out/cases98.json" "$private/engine003/evidence/sim006-replay/cases98.json"
for version in 002 003; do
  (cd "$private/engine$version" && bash build.sh test && (cd tools && python3 -O test_adapter.py))
  python3 "$scripts/replay_cases.py" "$private/engine$version/build/pathfinder-engine.jar" \
    "$out/cases98.json" "$out/engine$version.json" "ENGINE-$version"
  python3 - "$out/engine$version.json" "$private/engine003/evidence/sim006-replay/replay98-engine$version.json" <<'PY'
import json
import sys
from pathlib import Path

actual, expected = [json.loads(Path(file).read_text())["rows"] for file in sys.argv[1:]]
if actual != expected:
    raise SystemExit("Frozen case rows differ from the pinned handback")
print("All 98 replay rows match the pinned handback")
PY
done
