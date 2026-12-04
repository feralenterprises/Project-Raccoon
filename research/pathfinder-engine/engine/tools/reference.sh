#!/usr/bin/env bash
set -euo pipefail
upstream=$(cd "$1" && pwd)
cd "$(dirname "$0")/.."
jdk=${JAVA_HOME:+$JAVA_HOME/bin/}
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
root=$(pwd)
if [[ ! -f build/pathfinder-engine.jar ]]; then ./build.sh; fi
actual=$(sha256sum "$upstream/catalog/ds1-catalog.json" | cut -d ' ' -f 1)
[[ "$actual" == cb87e150099e89105fcf85882da4a0b362fc08b531005a84508ce13a646e00e4 ]]
while read -r expected file; do
    got=$(git hash-object "$upstream/$file")
    [[ "$got" == "$expected" ]] || { printf 'DS1 blob mismatch %s\n' "$file" >&2; exit 1; }
done < evidence/ds1-source-blobs.txt
cmp reference/Ds1Tests.java "$(find "$upstream/src/test" -name Ds1Tests.java -print -quit)"
(cd "$upstream" && sh build.sh)
ref="$upstream/build/pathfinder-ds1.jar"
mkdir -p build/reference
"${jdk}javac" --release 11 -encoding UTF-8 -cp "$ref" -d build/reference src/test/java/pf/MembershipGuard.java tools/MembershipRed.java
set +e
"${jdk}java" -cp "build/reference:$ref" MembershipRed "$root/fixtures/unknown-membership-preferred.json" > build/reference/red.log 2>&1
red=$?
set -e
cat build/reference/red.log
[[ "$red" == 1 ]]
grep -q 'MEM-UNKNOWN-PREFERRED: unverified membership selected' build/reference/red.log
printf 'Expected red witnessed. Green is in EngineTests.\n'
for f in fixtures/*fresh.json fixtures/unknown-everything.json fixtures/unknown-membership-preferred.json; do
    base=$(basename "$f" .json)
    "${jdk}java" -jar "$ref" plan "$f" > "build/reference/$base-original.json"
    "${jdk}java" -jar build/pathfinder-engine.jar plan quest:dragon-slayer-i < "$f" > "build/reference/$base-engine.json"
done
python3 tools/compare.py build/reference
