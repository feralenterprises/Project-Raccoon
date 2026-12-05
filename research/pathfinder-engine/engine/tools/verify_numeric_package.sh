#!/usr/bin/env bash
# PF-E04-PREP verification of the numeric-only artifact. Run from the engine directory after `bash build.sh`.
#   1. build-numeric.sh: closure-only compile, allowlist equality, digests.
#   2. jdeps: the artifact depends on java.base only, and contains no class outside the numeric closure.
#   3. Content exclusions: no held catalog, action model, fixtures, legacy engine classes or restricted data.
#   4. Public examples (numeric/1, and numeric/2 from PF-E05): artifact output == legacy `pathfinder-engine.jar numeric`
#      output (raw bytes), and == the committed responses (CI normalisation).
#   5. Usage error and oversized request behave as the legacy entry point.
#   6. Optional: ACCEPTED_JAR=path (accepted candidate 1937d52 build) -> synthetic-corpus byte equality, both ways.
set -euo pipefail
cd "$(dirname "$0")/.."
jdk=${JAVA_HOME:+$JAVA_HOME/bin/}
py=${PYTHON:-python3}
bash build-numeric.sh
jar=build/numeric/pathfinder-numeric.jar
legacy=build/pathfinder-engine.jar

deps=$("${jdk}jdeps" -summary "$jar" | grep -v "Picked up")
echo "$deps"
if echo "$deps" | grep -v -- "-> java.base" | grep -q .; then echo "numeric artifact depends on more than java.base" >&2; exit 1; fi

if grep -E -i 'catalog|action-model|fixture|sim006|holdout|pf/(Catalog|Planner|Ledger|Interface|ActionModel|Snapshot|LegacySnapshot|Main)\.class' build/numeric/ENTRIES; then
  echo "excluded material in numeric artifact" >&2; exit 1
fi
for f in build/numeric/unpacked/META-INF/NOTICE build/numeric/unpacked/META-INF/LICENSE; do test -s "$f"; done
grep -q "BSD 2-Clause" build/numeric/unpacked/META-INF/LICENSE
cmp build/numeric/unpacked/numeric/firemaking-owned-stock.json data/numeric/firemaking-owned-stock.json

n=0
for r in contract/numeric/examples/*.request.json contract/numeric/v2/examples/*.request.json; do
  "${jdk}java" -jar "$jar" < "$r" > build/numeric/out.json
  "${jdk}java" -jar "$legacy" numeric < "$r" > build/numeric/legacy.json
  cmp build/numeric/out.json build/numeric/legacy.json
  diff <("$py" -c 'import json,sys; print(json.dumps(json.load(sys.stdin), indent=1, ensure_ascii=False))' < build/numeric/out.json) "${r%.request.json}.response.json"
  "${jdk}java" -jar "$jar" numeric < "$r" | cmp - build/numeric/out.json
  n=$((n + 1))
done
echo "$n public examples (numeric/1 and PF-E05 numeric/2): artifact == legacy entry point == committed responses"

set +e
"${jdk}java" -jar "$jar" catalog-sha < /dev/null > /dev/null 2>&1; usage=$?
head -c 2000001 /dev/zero | tr '\0' ' ' | "${jdk}java" -jar "$jar" > /dev/null 2>&1; big=$?
head -c 2000001 /dev/zero | tr '\0' ' ' | "${jdk}java" -jar "$legacy" numeric > /dev/null 2>&1; bigLegacy=$?
set -e
test "$usage" = 2 && test "$big" = 2 && test "$bigLegacy" = 2
echo "usage error exit 2; oversized request exit 2 (legacy exit $bigLegacy)"

if [[ -n "${ACCEPTED_JAR:-}" ]]; then
  "$py" -B tools/numeric_equivalence.py --java "${jdk}java" --left "$jar" --right "$ACCEPTED_JAR:numeric" \
    --corpus-out build/numeric/corpus.jsonl
fi
echo "numeric artifact verified"
