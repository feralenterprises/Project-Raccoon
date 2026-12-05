#!/usr/bin/env bash
# PF-E04-PREP: opt-in, isolated numeric-only artifact (pathfinder.numeric/1, planning only).
# Compiles ONLY the sources listed in package/numeric/SOURCES with no classpath (so the dependency closure is proven by
# the compiler), adds the project-authored methods file, LICENSE and NOTICE, and checks the result against
# package/numeric/ALLOWLIST. Never packages catalog.json, action-model.json, fixtures or restricted data.
# Output: build/numeric/pathfinder-numeric.jar, build/numeric/CONTENTS.sha256 (per-entry digests), build/numeric/ARTIFACT.sha256.
set -euo pipefail
cd "$(dirname "$0")"
jdk=${JAVA_HOME:+$JAVA_HOME/bin/}
out=build/numeric
rm -rf "$out"
mkdir -p "$out/classes/META-INF" "$out/classes/numeric" "$out/empty"
mapfile -t sources < package/numeric/SOURCES
"${jdk}javac" --release 11 -encoding UTF-8 -Xlint:all -Werror -implicit:none -sourcepath "$out/empty" -classpath "$out/empty" -d "$out/classes" "${sources[@]}"
cp data/numeric/firemaking-owned-stock.json "$out/classes/numeric/"
cp ../../../LICENSE "$out/classes/META-INF/LICENSE"
cp package/numeric/NOTICE "$out/classes/META-INF/NOTICE"
printf 'Manifest-Version: 1.0\r\nMain-Class: pf.NumericMain\r\nImplementation-Title: pathfinder-numeric\r\nImplementation-Version: pathfinder.numeric/1\r\n\r\n' \
  > "$out/classes/META-INF/MANIFEST.MF"
# Deterministic archive: fixed timestamps (UTC), no extra attributes, manifest first, then entries in C-locale order.
# The jar tool is not used to create it because Java 11 `jar` stamps META-INF entries with the build time.
(cd "$out/classes" && find . -mindepth 1 | sed 's|^\./||' | while read -r p; do [[ -d "$p" ]] && echo "$p/" || echo "$p"; done \
  | LC_ALL=C sort | grep -vx -e 'META-INF/' -e 'META-INF/MANIFEST.MF' > ../order.txt)
find "$out/classes" -exec touch -h -d '2000-01-01T00:00:00Z' {} +
find "$out/classes" -type d -exec chmod 755 {} + && find "$out/classes" -type f -exec chmod 644 {} +
(cd "$out/classes" && { printf 'META-INF/\nMETA-INF/MANIFEST.MF\n'; cat ../order.txt; } | TZ=UTC zip -X -q ../pathfinder-numeric.jar -@)

# Allowlist: the artifact must contain exactly these entries.
"${jdk}jar" --list --file "$out/pathfinder-numeric.jar" | LC_ALL=C sort > "$out/ENTRIES"
if ! diff -u package/numeric/ALLOWLIST "$out/ENTRIES"; then echo "numeric artifact entries differ from package/numeric/ALLOWLIST" >&2; exit 1; fi

# Per-entry content digests (toolchain-specific for .class files; MANIFEST.MF carries the jar tool's Created-By).
mkdir -p "$out/unpacked"
(cd "$out/unpacked" && "${jdk}jar" --extract --file ../pathfinder-numeric.jar)
(cd "$out/unpacked" && find . -type f | LC_ALL=C sort | sed 's|^\./||' | xargs sha256sum) > "$out/CONTENTS.sha256"
sha256sum "$out/pathfinder-numeric.jar" | sed "s|$out/||" > "$out/ARTIFACT.sha256"
cat "$out/ARTIFACT.sha256"
echo "numeric artifact: $(wc -l < "$out/ENTRIES") entries match the allowlist"
