#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
jdk=${JAVA_HOME:+$JAVA_HOME/bin/}
rm -rf build/classes
mkdir -p build/classes
"${jdk}javac" --release 11 -encoding UTF-8 -Xlint:all -Werror -d build/classes src/main/java/pf/*.java
cp data/catalog.json build/classes/catalog.json
cp data/action-model.json build/classes/action-model.json
mkdir -p build/classes/numeric && cp data/numeric/firemaking-owned-stock.json build/classes/numeric/
"${jdk}jar" --create --file build/pathfinder-engine.jar --main-class pf.Main -C build/classes .
if [[ "${1:-}" == "test" ]]; then
  rm -rf build/test
  mkdir -p build/test
  "${jdk}javac" --release 11 -encoding UTF-8 -Xlint:all -Werror -cp build/classes -d build/test src/test/java/pf/*.java
  "${jdk}java" -cp build/classes:build/test pf.EngineTests
  "${jdk}java" -cp build/classes:build/test pf.StructureTests
  "${jdk}java" -cp build/classes:build/test pf.Engine003PlannerTests
  "${jdk}java" -cp build/classes:build/test pf.LedgerTests
  "${jdk}java" -cp build/classes:build/test pf.Pf01ProgressionTests
  "${jdk}java" -cp build/classes:build/test pf.Pf01dInterfaceTests
  "${jdk}java" -cp build/classes:build/test pf.Pf01dRouteMatrixTests
  "${jdk}java" -cp build/classes:build/test pf.Pf01dGuardTests
  "${jdk}java" -cp build/classes:build/test pf.Pfe02ShipTransportTests
  "${jdk}java" -cp build/classes:build/test pf.Pfe02r1HullTests
  "${jdk}java" -cp build/classes:build/test pf.Pfe03NumericTests
  "${jdk}java" -cp build/classes:build/test pf.Pfe03r1NumericTests
  "${jdk}java" -cp build/classes:build/test pf.Pfe05NumericV2Tests
  "${jdk}java" -cp build/classes:build/test pf.Pfe05r1UtcTests
fi
