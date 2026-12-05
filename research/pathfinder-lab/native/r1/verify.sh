#!/usr/bin/env bash
# Builds pinned research inputs in scratch and retains only requested lab output.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(git -C "$here" rev-parse --show-toplevel)
out=$(mkdir -p "$1" && cd "$1" && pwd)
export LC_ALL=C TZ=UTC
export JAVA_HOME="${JAVA_HOME:?Set JAVA_HOME to Eclipse Temurin 11.0.33+10}"
export PATH="$JAVA_HOME/bin:$PATH"
native=28129693fc770d5a92d865eb3762cbe27a30a2d3
parent=80d5224c4ac290f46de32184bce9c761504624c4
fixture=fca4488e9fa62cb8dbd1e06f79a6afa51d16f69a
engine=96f3919c1443e4b0f304d54ac2a474c973d204ec
expected=717e19afce9105d71cc37d20be2b1362c386e25c84588e307a879319552c090c
bridge=research/pathfinder-native
fixtures=src/r02/java/com/feralenterprises/raccoon/playtest/r02/fixture
host=src/r02/java/com/feralenterprises/raccoon/playtest/r02/host
e=research/pathfinder-engine/engine

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work"/{engine,fixture,adapter,consumer,tests}
test "$(git -C "$root" rev-parse "$native^")" = "$parent"
test "$(git -C "$root" rev-parse "$parent^^")" = "$fixture"
git -C "$root" diff --name-status "$parent" "$native" > "$out/candidate-paths.txt"
test "$(wc -l < "$out/candidate-paths.txt")" -eq 5
if grep -v $'\tresearch/pathfinder-native/' "$out/candidate-paths.txt"; then
    exit 1
fi
git -C "$root" archive "$native" "$bridge" | tar -x -C "$work/adapter"
git -C "$root" archive "$fixture" "$fixtures" "$host"/{ClientPhase,LiveDispatch,LiveObservation}.java | tar -x -C "$work/fixture"
git -C "$root" archive "$engine" LICENSE "$e"/{build-numeric.sh,package/numeric,data/numeric} \
    "$e"/src/main/java/pf/{Json,Values,XpTable,Numeric,NumericMain}.java | tar -x -C "$work/engine"

native_root="$work/adapter/$bridge"
# The author script locates the pinned objects from its own directory.
printf 'gitdir: %s\n' "$(git -C "$root" rev-parse --absolute-git-dir)" > "$work/adapter/.git"
GIT_WORK_TREE="$work/adapter" bash "$native_root/verify.sh" | tee "$out/author.log"

(cd "$work/engine/$e" && bash build-numeric.sh) | tee "$out/build.log"
jar="$work/engine/$e/build/numeric/pathfinder-numeric.jar"
printf '%s  %s\n' "$expected" "$jar" | sha256sum -c -
test "$(jdeps --print-module-deps "$jar")" = java.base
unzip -Z1 "$jar" | LC_ALL=C sort > "$out/entries.txt"
test "$(wc -l < "$out/entries.txt")" -eq 17

package=com/feralenterprises/raccoon/pathfinder/nativebridge
fixture_root="$work/fixture/src/r02/java"
javac --release 11 -Xlint:all -Werror -encoding UTF-8 -classpath "$work/consumer" \
    -sourcepath "$fixture_root" -d "$work/consumer" "$native_root/src/main/java/$package/NativeEvidenceAdapter.java"
jdeps -verbose:class -filter:none -cp "$work/consumer" "$work/consumer/$package/" > "$out/consumer-dependencies.txt"
review="$work/NativeAdapterReview.java"
patch --silent --fuzz=0 -o "$review" "$here/../NativeAdapterReview.java" < "$here/delivery.patch"
javac --release 11 -Xlint:all -Werror -encoding UTF-8 -classpath "$work/consumer:$jar" \
    -sourcepath "$fixture_root" -d "$work/tests" "$review"

result=0
java -Djava.awt.headless=true -cp "$work/tests:$work/consumer:$jar" "${package//\//.}.NativeAdapterReview" \
    "$jar" "$out/trace.json" | tee "$out/independent.log" || result=1
test -s "$out/trace.json"
python3 -m json.tool --sort-keys "$out/trace.json" "$out/trace-sorted.json"
mv "$out/trace-sorted.json" "$out/trace.json"
lab="$here/../../numeric"
PYTHONPATH="$lab/timed_bank:$lab" python3 -B "$here/../score_oracle.py" "$out/trace.json" | tee "$out/oracle.log" || result=1
sha256sum "$out/trace.json"
javac --release 11 -Xlint:all -Werror -encoding UTF-8 -classpath "$work/tests:$work/consumer:$jar" \
    -sourcepath "$fixture_root" -d "$work/tests" "$here/CorrectionControls.java"
java -Djava.awt.headless=true -cp "$work/tests:$work/consumer:$jar" "${package//\//.}.CorrectionControls" \
    "$jar" "$out/controls.json" | tee "$out/controls.log" || result=1
test -s "$out/controls.json"
sha256sum "$out/controls.json"
exit "$result"
