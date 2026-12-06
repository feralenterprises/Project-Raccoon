#!/usr/bin/env bash
set -euo pipefail
[[ $# == 3 ]] || { echo "Usage: $0 C3_W_SOURCE_DIR NUMERIC_JAR EXTRACTED_FROZEN_PACKAGE" >&2; exit 2; }
: "${JAVA_HOME:?use Temurin 11.0.33+10}"
here=$(cd "$(dirname "$0")" && pwd)
source_root=$(cd "$1" && pwd)
numeric=$(realpath "$2")
package=$(realpath "$3")
if [[ $("$JAVA_HOME/bin/java" -version 2>&1) != *Temurin-11.0.33+10* ]]; then
    echo "Expected Temurin 11.0.33+10" >&2
    exit 1
fi
printf '%s  %s\n' '717e19afce9105d71cc37d20be2b1362c386e25c84588e307a879319552c090c' "$numeric" | sha256sum -c -
while read -r expected relative; do
    actual=$(git hash-object "$source_root/$relative")
    [[ $actual == "$expected" ]] || { echo "Unexpected source blob: $relative" >&2; exit 1; }
done < "$here/C3-W-BLOBS"
echo "C3-W and adapter source pins verified"
classes="$source_root/build/classes/java/r02:$source_root/build/classes/java/main:$source_root/build/resources/r02"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mapfile -t adapter_sources < <(find "$source_root/research/pathfinder-native/src/main/java" -name '*.java' | sort)
"$JAVA_HOME/bin/javac" --release 11 -Xlint:all -Werror -cp "$classes:$numeric" -d "$work" \
    "${adapter_sources[@]}" "$source_root/research/pathfinder-native/src/test/java/pf/PinnedNumericReply.java" \
    "$here"/{L11BoundaryChecks,L11MountedChecks}.java
for check in L11BoundaryChecks L11MountedChecks; do
    "$JAVA_HOME/bin/java" -Djava.awt.headless=true -cp "$work:$classes:$numeric" \
        "com.feralenterprises.raccoon.pathfinder.nativebridge.$check" "$package"
done
