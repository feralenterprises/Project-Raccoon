#!/usr/bin/env sh
# Build and test the DS1 Pathfinder prototype. Java 11 bytecode, no runtime or test dependencies.
#   ./build.sh            compile, package, run the regression suite
#   ./build.sh walkthroughs   also regenerate docs/walkthroughs/*.txt and contract/examples/*.json
set -eu
cd "$(dirname "$0")"
rm -rf build
mkdir -p build/classes build/test-classes
javac --release 11 -Xlint:all -Werror -encoding UTF-8 -d build/classes $(find src/main/java -name '*.java')
cp catalog/ds1-catalog.json build/classes/ds1-catalog.json
javac --release 11 -Xlint:all -Werror -encoding UTF-8 -cp build/classes -d build/test-classes $(find src/test/java -name '*.java')
jar --create --file build/pathfinder-ds1.jar --main-class com.feralenterprises.raccoon.research.ds1.Cli -C build/classes .
java -cp build/classes:build/test-classes com.feralenterprises.raccoon.research.ds1.Ds1Tests
if [ "${1:-}" = "walkthroughs" ]; then
	mkdir -p docs/walkthroughs contract/examples
	for f in f2p-main-fresh f2p-ironman-fresh members-main-fresh members-ironman-fresh unknown-everything; do
		java -jar build/pathfinder-ds1.jar text "fixtures/$f.json" > "docs/walkthroughs/$f.txt"
		java -jar build/pathfinder-ds1.jar plan "fixtures/$f.json" > "contract/examples/plan-$f.json"
		java -jar build/pathfinder-ds1.jar replay "fixtures/$f.json" > "contract/examples/replay-$f.json" || true
	done
fi
