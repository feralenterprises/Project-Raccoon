# Reproduction guide

From an isolated checkout of the discovery branch, assign a separate repository checkout for the exact Pathfinder development SHA. Keep the dependency pins from the playtest project. The candidate is test-only and must stay separate. For commands below, JDK 11.0.33 is on PATH, the Gradle wrapper provides 8.10, and native classpath comes from the pinned RuneLite 1.13.8 host build. Use the previously verified Lane Inputs ZIP for XP Stash. No private package or account data is embedded.

```bash
./gradlew r02testClasses
./gradlew -p playtest/host-plugin jar combatTestClasses playtestClasspath
wave=docs/performance/discovery-wave-02
output=$(mktemp -d)
cp_root=build/classes/java/main:build/classes/java/r02:build/resources/r02
host=playtest/host-plugin/build
cp_native="$host/classes/java/main:$host/resources/main:$host/classes/java/combatTest:$host/resources/combatTest:$RACCOON_NATIVE_CP"
javac -cp "$cp_native" -d "$output" "$wave/harness/CombatScaling.java"
combat=com.feralenterprises.raccoon.playtest.r02.combat.CombatScaling
java -Djava.awt.headless=true -XX:ActiveProcessorCount=2 -Xmx768m -cp "$output:$cp_native" "$combat"
java -Djava.awt.headless=true -XX:ActiveProcessorCount=2 -Xmx768m -cp "$output:$cp_native" "$combat" followup
java -Djava.awt.headless=true -XX:ActiveProcessorCount=2 -Xmx768m   "-XX:StartFlightRecording=settings=profile,filename=$output/combat.jfr,dumponexit=true,maxsize=64m"   -cp "$output:$cp_native" "$combat" profile
jfr print --json --stack-depth 48 --events jdk.ExecutionSample,jdk.ObjectAllocationInNewTLAB,jdk.ObjectAllocationOutsideTLAB   "$output/combat.jfr" > "$output/combat.json"
python3 "$wave/harness/SummarizeCombatJfr.py" "$output/combat.json"

javac -cp "$cp_root" -d "$output" "$wave"/harness/{PathfinderScaling,ObjectiveScaling,XpStashProbe}.java
goal=com.feralenterprises.raccoon.playtest.r02.panel.pathfinder
java -Djava.awt.headless=true -XX:ActiveProcessorCount=2 -Xmx768m -cp "$output:$cp_root" "$goal.PathfinderScaling"
java -XX:ActiveProcessorCount=2 -Xmx768m -cp "$output:$cp_root" ObjectiveScaling
java -XX:ActiveProcessorCount=2 -Xmx768m -cp "$output:$cp_root"   com.feralenterprises.raccoon.playtest.r02.panel.xpstash.XpStashProbe "$RACCOON_PERF_LANE_ZIP"

./gradlew -p "$RACCOON_CANDIDATE" pathfinderGoalPlannerTests pathfinderGoalMapTests
candidate_build="$RACCOON_CANDIDATE/build"
cp_candidate="$candidate_build/classes/java/main:$candidate_build/classes/java/r02:$candidate_build/resources/r02"
candidate_output=$(mktemp -d)
javac -cp "$cp_candidate" -d "$candidate_output" "$wave"/harness/{PathfinderScaling,CandidateQueueProbe}.java
java -Djava.awt.headless=true -XX:ActiveProcessorCount=2 -Xmx768m -cp "$candidate_output:$cp_candidate" "$goal.PathfinderScaling"
java --add-opens=java.base/java.util.concurrent=ALL-UNNAMED -Djava.awt.headless=true   -XX:ActiveProcessorCount=2 -Xmx768m -cp "$candidate_output:$cp_candidate" "$goal.CandidateQueueProbe"
```

RACCOON_NATIVE_CP is the colon-separated, absolute locked runtime classpath. Resolve it from the Gradle-produced manifest and verify against the repository's lock. QueueProbe intentionally holds the executor and requires JDK 11 to inspect the delegated queue identity. This is a fault-injected diagnostic, not production instrumentation. For original advisor and mounted Wave 01 comparisons, use [the Wave 01 reproduction guide](../discovery-wave-01/REPRODUCTION-GUIDE.md). Compare counts and outputs first; don't treat a timing range on one machine as an acceptance threshold.
