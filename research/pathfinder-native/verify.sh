#!/usr/bin/env bash
# Opt-in PF-N01-A verification. No client, plugin, private inputs, or artifact publication.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(git -C "$here" rev-parse --show-toplevel)
engine_pin=96f3919c1443e4b0f304d54ac2a474c973d204ec
native_pin=fca4488e9fa62cb8dbd1e06f79a6afa51d16f69a
expected_jar=717e19afce9105d71cc37d20be2b1362c386e25c84588e307a879319552c090c
engine_dir=research/pathfinder-engine/engine
jdk=${JAVA_HOME:?Set JAVA_HOME to Eclipse Temurin 11.0.33+10}
version=$("$jdk/bin/java" -version 2>&1)
if [[ "$version" != *"Temurin-11.0.33+10"* ]]; then
    echo "Expected Eclipse Temurin 11.0.33+10 for a byte-exact artifact rebuild" >&2
    exit 1
fi
printf '%s\n' "$version"

git -C "$root" cat-file -e "$engine_pin^{commit}"
git -C "$root" cat-file -e "$native_pin^{commit}"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/engine-source" "$work/native-source" "$work/classes"
fixture_path=src/r02/java/com/feralenterprises/raccoon/playtest/r02/fixture
host_path=src/r02/java/com/feralenterprises/raccoon/playtest/r02/host
git -C "$root" archive "$native_pin" "$fixture_path" "$host_path"/{ClientPhase,LiveDispatch,LiveObservation}.java \
    | tar -x -C "$work/native-source"

# Export only the independently reviewed numeric closure and public example files.
mapfile -t engine_sources < <(git -C "$root" show "$engine_pin:$engine_dir/package/numeric/SOURCES")
sources=()
for source in "${engine_sources[@]}"; do sources+=("$engine_dir/$source"); done
git -C "$root" archive "$engine_pin" LICENSE "$engine_dir/build-numeric.sh" \
    "$engine_dir/package/numeric/SOURCES" "$engine_dir/package/numeric/ALLOWLIST" "$engine_dir/package/numeric/NOTICE" \
    "$engine_dir/data/numeric/firemaking-owned-stock.json" "$engine_dir/contract/numeric/examples" \
    "$engine_dir/contract/numeric/v2/examples" "${sources[@]}" | tar -x -C "$work/engine-source"
export JAVA_HOME="$jdk"
engine="$work/engine-source/$engine_dir"
bash "$engine/build-numeric.sh"
jar="$engine/build/numeric/pathfinder-numeric.jar"
printf '%s  %s\n' "$expected_jar" "$jar" | sha256sum -c -
[[ "$("$jdk/bin/jdeps" --print-module-deps "$jar")" == java.base ]]

mapfile -d '' -t adapter_sources < <(find "$here/src/main" -type f -name '*.java' -print0)
mapfile -d '' -t test_sources < <(find "$here/src/test" -type f -name '*.java' -print0)
"$jdk/bin/javac" --release 11 -encoding UTF-8 -Xlint:all -Werror -classpath "$work/classes" \
    -sourcepath "$work/native-source/src/r02/java" -d "$work/classes" "${adapter_sources[@]}"
"$jdk/bin/javac" --release 11 -encoding UTF-8 -Xlint:all -Werror -classpath "$work/classes:$jar" \
    -sourcepath "$work/native-source/src/r02/java" -d "$work/classes" "${test_sources[@]}"
"$jdk/bin/java" -Djava.awt.headless=true -cp "$work/classes:$jar" com.feralenterprises.raccoon.pathfinder.nativebridge.NativeEvidenceAdapterTests "$jar"

count=0
for dir in "$engine/contract/numeric/examples" "$engine/contract/numeric/v2/examples"; do
    for request in "$dir"/*.request.json; do
        "$jdk/bin/java" -jar "$jar" < "$request" > "$work/example.response.json"
        python3 -c 'import json,sys; print(json.dumps(json.load(sys.stdin), indent=1, ensure_ascii=False))' \
            < "$work/example.response.json" > "$work/example.normalized.json"
        cmp "$work/example.normalized.json" "${request%.request.json}.response.json"
        "$jdk/bin/java" -jar "$jar" numeric < "$request" | cmp - "$work/example.response.json"
        count=$((count + 1))
    done
done
printf 'Pinned public numeric/1 and numeric/2 examples: %d matched after repository JSON formatting, byte-identical CLI variants\n' "$count"
