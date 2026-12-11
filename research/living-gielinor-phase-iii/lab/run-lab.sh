#!/bin/sh
# Builds the Living Gielinor Phase III lab against the Gradle class outputs and runs it on a display (Xvfb is fine).
# usage: research/living-gielinor-phase-iii/lab/run-lab.sh shots OUT_DIR [extra JVM flags]
set -e
ROOT=$(cd "$(dirname "$0")/../../.." && pwd)
MODE=$1; OUT=$2; shift 2
# Pinned toolchain: ./gradlew. Without it (offline lab), an installed Gradle with -PallowUnpinnedJdk.
if [ -n "$LAB_UNPINNED" ]; then (cd "$ROOT" && gradle --offline -q -PallowUnpinnedJdk compileJava compileR02Java); else (cd "$ROOT" && ./gradlew -q compileJava compileR02Java); fi
LAB=$(mktemp -d)
CP=$ROOT/build/classes/java/main:$ROOT/build/classes/java/r02
javac -nowarn -encoding UTF-8 --release 11 -cp "$CP" -d "$LAB" "$ROOT/research/living-gielinor-phase-iii/lab/LabDropOdds.java" "$ROOT"/research/living-gielinor-phase-iii/lab/Living*.java
java -Xmx256m -Dsun.java2d.xrender=false -Dsun.java2d.uiScale=1 ${LAB_JVM:-} -cp "$LAB:$CP" \
  com.feralenterprises.raccoon.playtest.r02.panel.activity.living.${LAB_MAIN:-LivingLab} "$MODE" "$OUT"
