#!/usr/bin/env bash
# Pathfinder goal planner: Java 11, java.base only. Usage: bash build.sh [test]
set -euo pipefail
cd "$(dirname "$0")"
jdk=${JAVA_HOME:+$JAVA_HOME/bin/}
rm -rf build && mkdir -p build/classes build/test
"${jdk}javac" --release 11 -encoding UTF-8 -Xlint:all -Werror -d build/classes src/main/java/pf/goals/*.java
if [[ "${1:-}" == "test" ]]; then
  "${jdk}javac" --release 11 -encoding UTF-8 -Xlint:all -Werror -cp build/classes -d build/test src/test/java/pf/goals/*.java
  "${jdk}java" -cp build/classes:build/test pf.goals.GoalPlannerTests .
fi
